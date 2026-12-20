// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * Copyright (C) 2026 OmniShizuku Contributors
 */

package moe.shizuku.manager.labs.freezer

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.delay

/**
 * Outcome of executing a single package freeze/unfreeze command against the device.
 */
data class FreezerGatewayOutcome(
    val commandSucceeded: Boolean,
    val executionModeLabel: String,
    val errorMessage: String? = null
)

/**
 * Minimal gateway abstracting platform package operations so [FreezerBatchExecutor]
 * can be wired to the existing [FreezerRepository] / `LabOperationEngine` in production
 * and verified with deterministic test doubles in unit/integration tests.
 */
interface FreezerPackageGateway {
    suspend fun hasPermission(): Boolean
    suspend fun currentExecutionModeLabel(): String
    suspend fun queryPackageFrozenState(packageName: String): Boolean?
    suspend fun setPackageFrozen(packageName: String, frozen: Boolean): FreezerGatewayOutcome
}

@Immutable
data class FreezerSingleExecutionResult(
    val packageName: String,
    val action: FreezerOperationAction,
    val succeeded: Boolean,
    val verifiedFrozenState: Boolean?,
    val executionModeLabel: String,
    val errorSummary: String? = null,
    val historyEntry: FreezerHistoryEntry? = null
)

@Immutable
data class FreezerBatchProgress(
    val currentPackage: String?,
    val completedCount: Int,
    val failedCount: Int,
    val skippedCount: Int,
    val totalCount: Int
)

@Immutable
data class FreezerStateDiscrepancy(
    val packageName: String,
    val recordedFrozen: Boolean,
    val actualFrozen: Boolean
)

/**
 * Read-only reconciliation snapshot comparing persisted managed state against
 * authoritative Android package state without modifying packages or preferences.
 */
@Immutable
data class FreezerReconciliationReport(
    val checkedCount: Int,
    val discrepancies: List<FreezerStateDiscrepancy>,
    val missingManagedPackages: List<String>,
    val capabilityAvailable: Boolean,
    val checkedAtMs: Long
) {
    val hasIssues: Boolean
        get() = discrepancies.isNotEmpty() || missingManagedPackages.isNotEmpty()
}

/**
 * Executes single, batch, reconciliation, and emergency-restore operations safely:
 * - Rechecks existence, state, permission, and protection immediately before each call.
 * - Verifies actual resulting package state after every command (never fakes success).
 * - Prevents duplicate/conflicting in-flight operations on the same package.
 * - Supports safe cancellation between sequential batch commands.
 */
class FreezerBatchExecutor(
    private val gateway: FreezerPackageGateway,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { "freezer-${System.nanoTime()}" }
) {
    private val inFlightPackages = mutableSetOf<String>()

    fun activePackages(): Set<String> = inFlightPackages.toSet()

    suspend fun executeSingle(
        app: FreezerAppSnapshot,
        targetFrozen: Boolean,
        isAutomated: Boolean = false
    ): FreezerSingleExecutionResult {
        val action = if (targetFrozen) FreezerOperationAction.FREEZE else FreezerOperationAction.UNFREEZE
        val guard = FreezerLogic.canTogglePackage(app, targetFrozen, inFlightPackages)
        if (guard is FreezerToggleGuardResult.Blocked) {
            return FreezerSingleExecutionResult(
                packageName = app.packageName,
                action = action,
                succeeded = false,
                verifiedFrozenState = app.isFrozen,
                executionModeLabel = "Blocked",
                errorSummary = guard.reason
            )
        }

        if (!gateway.hasPermission()) {
            val mode = gateway.currentExecutionModeLabel()
            val error = "Required permission is not available ($mode)."
            return FreezerSingleExecutionResult(
                packageName = app.packageName,
                action = action,
                succeeded = false,
                verifiedFrozenState = app.isFrozen,
                executionModeLabel = mode,
                errorSummary = error,
                historyEntry = buildHistory(app, action, mode, false, isAutomated, error)
            )
        }

        inFlightPackages.add(app.packageName)
        return try {
            val currentState = gateway.queryPackageFrozenState(app.packageName)
            if (currentState == null) {
                val mode = gateway.currentExecutionModeLabel()
                val error = "Package is no longer installed."
                return FreezerSingleExecutionResult(
                    packageName = app.packageName,
                    action = action,
                    succeeded = false,
                    verifiedFrozenState = null,
                    executionModeLabel = mode,
                    errorSummary = error,
                    historyEntry = buildHistory(app, action, mode, false, isAutomated, error)
                )
            }

            if (currentState == targetFrozen) {
                val mode = gateway.currentExecutionModeLabel()
                return FreezerSingleExecutionResult(
                    packageName = app.packageName,
                    action = action,
                    succeeded = true,
                    verifiedFrozenState = currentState,
                    executionModeLabel = mode,
                    historyEntry = buildHistory(app, action, mode, true, isAutomated, null)
                )
            }

            val outcome = gateway.setPackageFrozen(app.packageName, targetFrozen)
            val verifiedState = gateway.queryPackageFrozenState(app.packageName)
            val verifiedMatch = outcome.commandSucceeded && verifiedState == targetFrozen

            val error = when {
                !outcome.commandSucceeded -> outcome.errorMessage ?: "Operation failed."
                verifiedState == null -> "Package disappeared before verification completed."
                verifiedState != targetFrozen -> "State verification mismatch (actual frozen=$verifiedState)."
                else -> null
            }

            FreezerSingleExecutionResult(
                packageName = app.packageName,
                action = action,
                succeeded = verifiedMatch,
                verifiedFrozenState = verifiedState,
                executionModeLabel = outcome.executionModeLabel,
                errorSummary = error,
                historyEntry = buildHistory(
                    app = app,
                    action = action,
                    executionMode = outcome.executionModeLabel,
                    succeeded = verifiedMatch,
                    isAutomated = isAutomated,
                    errorSummary = error
                )
            )
        } finally {
            inFlightPackages.remove(app.packageName)
        }
    }

    /**
     * Executes a sequential, bounded, cancellable batch freeze/unfreeze operation.
     */
    suspend fun executeBatch(
        apps: List<FreezerAppSnapshot>,
        selectedPackages: Set<String>,
        targetFrozen: Boolean,
        cooldownMs: Long = FreezerLogic.BATCH_COOLDOWN_SPEC.clampedDefault.toLong(),
        isAutomated: Boolean = false,
        isCancelled: () -> Boolean = { false },
        onProgress: (FreezerBatchProgress) -> Unit = {}
    ): Pair<FreezerBatchResult, List<FreezerHistoryEntry>> {
        val plan = FreezerLogic.planBatchOperation(apps, selectedPackages, targetFrozen)
        val byPackage = apps.associateBy { it.packageName }
        val completed = mutableListOf<String>()
        val failed = linkedMapOf<String, String>()
        val skipped = (plan.skippedProtectedPackages + plan.skippedAlreadyInTargetState).toMutableList()
        val historyEntries = mutableListOf<FreezerHistoryEntry>()
        var cancelled = false
        var lastMode = gateway.currentExecutionModeLabel()

        val total = plan.eligiblePackages.size + skipped.size
        onProgress(
            FreezerBatchProgress(
                currentPackage = null,
                completedCount = 0,
                failedCount = 0,
                skippedCount = skipped.size,
                totalCount = total
            )
        )

        for ((index, pkg) in plan.eligiblePackages.withIndex()) {
            if (isCancelled()) {
                cancelled = true
                break
            }

            val app = byPackage[pkg]
            if (app == null) {
                failed[pkg] = "Package no longer present."
                continue
            }

            onProgress(
                FreezerBatchProgress(
                    currentPackage = pkg,
                    completedCount = completed.size,
                    failedCount = failed.size,
                    skippedCount = skipped.size,
                    totalCount = total
                )
            )

            val result = executeSingle(app = app, targetFrozen = targetFrozen, isAutomated = isAutomated)
            lastMode = result.executionModeLabel
            result.historyEntry?.let { historyEntries += it }

            if (result.succeeded) {
                completed += pkg
            } else {
                failed[pkg] = result.errorSummary ?: "Unknown failure."
            }

            if (cooldownMs > 0L && index < plan.eligiblePackages.lastIndex && !isCancelled()) {
                delay(cooldownMs)
            }
        }

        onProgress(
            FreezerBatchProgress(
                currentPackage = null,
                completedCount = completed.size,
                failedCount = failed.size,
                skippedCount = skipped.size,
                totalCount = total
            )
        )

        val batchResult = FreezerBatchResult(
            completedPackages = completed,
            failedPackages = failed,
            skippedPackages = skipped,
            cancelled = cancelled,
            executionModeLabel = lastMode
        )
        return batchResult to historyEntries
    }

    /**
     * Records a history entry for a specialized repository operation (such as
     * defrost-and-launch, restore-previous-state, or freeze-and-lock) without
     * executing a duplicate privileged command.
     */
    fun recordSpecialOperation(
        packageName: String,
        appLabel: String,
        action: FreezerOperationAction,
        executionMode: String,
        succeeded: Boolean,
        errorSummary: String? = null,
        isAutomated: Boolean = false
    ): FreezerHistoryEntry {
        return FreezerHistoryEntry(
            id = idGenerator(),
            packageName = packageName,
            appLabel = appLabel,
            action = action,
            timestampMs = clockMs(),
            executionMode = executionMode,
            succeeded = succeeded,
            isAutomated = isAutomated,
            errorSummary = errorSummary?.let { FreezerUpgradeStore.sanitizeErrorSummary(it) }
        )
    }

    private fun buildHistory(
        app: FreezerAppSnapshot,
        action: FreezerOperationAction,
        executionMode: String,
        succeeded: Boolean,
        isAutomated: Boolean,
        errorSummary: String?
    ): FreezerHistoryEntry {
        return FreezerHistoryEntry(
            id = idGenerator(),
            packageName = app.packageName,
            appLabel = app.label,
            action = action,
            timestampMs = clockMs(),
            executionMode = executionMode,
            succeeded = succeeded,
            isAutomated = isAutomated,
            errorSummary = errorSummary?.let { FreezerUpgradeStore.sanitizeErrorSummary(it) }
        )
    }

    companion object {
        /**
         * Returns only user-managed, non-system frozen packages eligible for emergency restore.
         * Never blindly unfreezes critical system packages.
         */
        fun planEmergencyRestore(
            apps: List<FreezerAppSnapshot>,
            managedFrozenPackages: Set<String>
        ): Set<String> {
            return apps.asSequence()
                .filter { it.isFrozen && !it.isSystemApp && !it.isSystemProtected }
                .filter { it.packageName in managedFrozenPackages }
                .map { it.packageName }
                .toSet()
        }

        /**
         * Compares last saved freeze/unfreeze expectations against authoritative device state.
         */
        fun reconcileWithDevice(
            apps: List<FreezerAppSnapshot>,
            managedFrozenPackages: Set<String>
        ): List<FreezerStateDiscrepancy> {
            return apps.mapNotNull { app ->
                val expectedFrozen = app.packageName in managedFrozenPackages
                if (expectedFrozen != app.isFrozen) {
                    FreezerStateDiscrepancy(
                        packageName = app.packageName,
                        recordedFrozen = expectedFrozen,
                        actualFrozen = app.isFrozen
                    )
                } else {
                    null
                }
            }
        }

        /**
         * Produces a read-only reconciliation report including both frozen-state
         * mismatches and managed packages that are no longer installed on the device.
         */
        fun reconcileReport(
            apps: List<FreezerAppSnapshot>,
            managedFrozenPackages: Set<String>,
            capabilityAvailable: Boolean,
            checkedAtMs: Long
        ): FreezerReconciliationReport {
            val installedSet = apps.asSequence().map { it.packageName }.toSet()
            val discrepancies = reconcileWithDevice(apps, managedFrozenPackages)
            val missing = managedFrozenPackages.filter { it !in installedSet }.sorted()
            return FreezerReconciliationReport(
                checkedCount = apps.size,
                discrepancies = discrepancies,
                missingManagedPackages = missing,
                capabilityAvailable = capabilityAvailable,
                checkedAtMs = checkedAtMs
            )
        }
    }
}
