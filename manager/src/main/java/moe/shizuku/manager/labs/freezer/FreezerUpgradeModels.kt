// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * Copyright (C) 2026 OmniShizuku Contributors
 */

package moe.shizuku.manager.labs.freezer

import androidx.compose.runtime.Immutable
import moe.shizuku.manager.labs.common.components.LabSliderSpec

/**
 * Immutable snapshot representing an installed package for the upgraded App Freezer UI.
 *
 * [isFrozen] must always reflect the verified Android package state rather than an
 * optimistic cached flag.
 */
@Immutable
data class FreezerAppSnapshot(
    val packageName: String,
    val label: String,
    val isFrozen: Boolean,
    val isSystemApp: Boolean,
    val isUserProtected: Boolean = false,
    val isSystemProtected: Boolean = false,
    val isFavorite: Boolean = false,
    val versionName: String? = null,
    val installerPackageName: String? = null,
    val lastManagedTimestampMs: Long? = null
) {
    val isProtected: Boolean
        get() = isUserProtected || isSystemProtected
}

enum class FreezerDashboardFilter(val label: String) {
    ALL("All"),
    FROZEN("Frozen"),
    UNFROZEN("Unfrozen"),
    USER("User"),
    SYSTEM("System"),
    PROTECTED("Protected"),
    FAVORITES("Favorites")
}

enum class FreezerUpgradeSortOrder(val label: String) {
    NAME_ASC("Name A–Z"),
    NAME_DESC("Name Z–A"),
    RECENTLY_MANAGED("Recent"),
    FROZEN_FIRST("Frozen first"),
    UNFROZEN_FIRST("Unfrozen first")
}

enum class FreezerPresetType(val label: String, val description: String) {
    BATTERY_SAVER("Battery", "Freeze explicitly selected eligible user apps."),
    GAMING("Gaming", "Pause selected nonessential apps during gaming sessions."),
    MINIMAL("Minimal", "Apply a user-configured minimal app set."),
    CUSTOM("Custom", "User-defined preset with explicit package review.")
}

/**
 * Versioned user-managed freeze preset. Presets never auto-freeze without review.
 */
@Immutable
data class FreezerPreset(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val id: String,
    val name: String,
    val type: FreezerPresetType,
    val description: String = type.description,
    val targetPackages: Set<String> = emptySet(),
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

enum class FreezerOperationAction(val label: String) {
    FREEZE("Freeze"),
    UNFREEZE("Unfreeze"),
    RESTORE("Restore"),
    PROTECT("Protect"),
    UNPROTECT("Unprotect"),
    DEFROST_AND_LAUNCH("Defrost & Launch"),
    RESTORE_PREVIOUS("Restore State"),
    FREEZE_AND_LOCK("Freeze & Lock")
}

@Immutable
data class FreezerOverviewStats(
    val totalCount: Int,
    val frozenCount: Int,
    val unfrozenCount: Int,
    val protectedCount: Int,
    val selectedCount: Int
)

/**
 * Verified execution plan returned before a batch freeze/unfreeze runs.
 */
@Immutable
data class FreezerBatchPlan(
    val targetFrozen: Boolean,
    val totalRequested: Int,
    val eligiblePackages: List<String>,
    val skippedProtectedPackages: List<String>,
    val skippedAlreadyInTargetState: List<String>
) {
    val skippedCount: Int
        get() = skippedProtectedPackages.size + skippedAlreadyInTargetState.size
}

/**
 * Accurate outcome summary emitted when a batch operation finishes or is cancelled.
 */
@Immutable
data class FreezerBatchResult(
    val completedPackages: List<String>,
    val failedPackages: Map<String, String>,
    val skippedPackages: List<String>,
    val cancelled: Boolean,
    val executionModeLabel: String
) {
    val completedCount: Int get() = completedPackages.size
    val failedCount: Int get() = failedPackages.size
    val skippedCount: Int get() = skippedPackages.size
}

@Immutable
data class FreezerHistoryEntry(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val action: FreezerOperationAction,
    val timestampMs: Long,
    val executionMode: String,
    val succeeded: Boolean,
    val isAutomated: Boolean = false,
    val errorSummary: String? = null
)

sealed interface FreezerToggleGuardResult {
    data object Allowed : FreezerToggleGuardResult
    data class Blocked(val reason: String) : FreezerToggleGuardResult
}

/**
 * Pure Kotlin domain helpers for filtering, sorting, batch safety planning,
 * duplicate-operation guards, and slider specs.
 */
object FreezerLogic {

    /**
     * Delay between screen-off and optional automated freeze trigger.
     */
    val SCREEN_OFF_DELAY_SPEC = LabSliderSpec(
        min = 0f,
        max = 300f,
        step = 15f,
        defaultValue = 30f,
        unit = "s",
        decimals = 0
    )

    /**
     * Bounded delay between sequential batch freeze/unfreeze commands.
     */
    val BATCH_COOLDOWN_SPEC = LabSliderSpec(
        min = 0f,
        max = 1000f,
        step = 50f,
        defaultValue = 150f,
        unit = "ms",
        decimals = 0
    )

    fun computeStats(
        apps: List<FreezerAppSnapshot>,
        selectedPackages: Set<String>
    ): FreezerOverviewStats {
        val availablePackages = apps.asSequence().map { it.packageName }.toSet()
        return FreezerOverviewStats(
            totalCount = apps.size,
            frozenCount = apps.count { it.isFrozen },
            unfrozenCount = apps.count { !it.isFrozen },
            protectedCount = apps.count { it.isProtected },
            selectedCount = selectedPackages.count { it in availablePackages }
        )
    }

    fun filterAndSort(
        apps: List<FreezerAppSnapshot>,
        query: String,
        filter: FreezerDashboardFilter,
        sortOrder: FreezerUpgradeSortOrder
    ): List<FreezerAppSnapshot> {
        val normalizedQuery = query.trim().lowercase()

        val filtered = apps.filter { app ->
            val matchesFilter = when (filter) {
                FreezerDashboardFilter.ALL -> true
                FreezerDashboardFilter.FROZEN -> app.isFrozen
                FreezerDashboardFilter.UNFROZEN -> !app.isFrozen
                FreezerDashboardFilter.USER -> !app.isSystemApp
                FreezerDashboardFilter.SYSTEM -> app.isSystemApp
                FreezerDashboardFilter.PROTECTED -> app.isProtected
                FreezerDashboardFilter.FAVORITES -> app.isFavorite
            }
            if (!matchesFilter) return@filter false
            if (normalizedQuery.isEmpty()) return@filter true

            app.label.lowercase().contains(normalizedQuery) ||
                app.packageName.lowercase().contains(normalizedQuery) ||
                (app.versionName?.lowercase()?.contains(normalizedQuery) == true)
        }

        return when (sortOrder) {
            FreezerUpgradeSortOrder.NAME_ASC -> filtered.sortedWith(
                compareBy({ it.label.lowercase() }, { it.packageName })
            )
            FreezerUpgradeSortOrder.NAME_DESC -> filtered.sortedWith(
                compareByDescending<FreezerAppSnapshot> { it.label.lowercase() }
                    .thenBy { it.packageName }
            )
            FreezerUpgradeSortOrder.RECENTLY_MANAGED -> filtered.sortedWith(
                compareByDescending<FreezerAppSnapshot> { it.lastManagedTimestampMs ?: Long.MIN_VALUE }
                    .thenBy { it.label.lowercase() }
            )
            FreezerUpgradeSortOrder.FROZEN_FIRST -> filtered.sortedWith(
                compareByDescending<FreezerAppSnapshot> { it.isFrozen }
                    .thenBy { it.label.lowercase() }
            )
            FreezerUpgradeSortOrder.UNFROZEN_FIRST -> filtered.sortedWith(
                compareBy<FreezerAppSnapshot> { it.isFrozen }
                    .thenBy { it.label.lowercase() }
            )
        }
    }

    /**
     * Prevents duplicate/conflicting toggles and blocks freezing protected apps.
     */
    fun canTogglePackage(
        app: FreezerAppSnapshot,
        targetFrozen: Boolean,
        inFlightPackages: Set<String>
    ): FreezerToggleGuardResult {
        if (app.packageName in inFlightPackages) {
            return FreezerToggleGuardResult.Blocked("Operation already running for ${app.label}.")
        }
        if (targetFrozen && app.isSystemProtected) {
            return FreezerToggleGuardResult.Blocked("Protected system app — cannot be frozen.")
        }
        if (targetFrozen && app.isUserProtected) {
            return FreezerToggleGuardResult.Blocked("Marked as protected by user. Unprotect first.")
        }
        return FreezerToggleGuardResult.Allowed
    }

    /**
     * Builds a safe batch freeze/unfreeze execution plan.
     *
     * Protected apps (both system-protected and user-protected) are ALWAYS excluded from
     * batch freeze operations and reported explicitly in [FreezerBatchPlan.skippedProtectedPackages].
     */
    fun planBatchOperation(
        apps: List<FreezerAppSnapshot>,
        selectedPackages: Set<String>,
        targetFrozen: Boolean
    ): FreezerBatchPlan {
        val byPackage = apps.associateBy { it.packageName }
        val eligible = mutableListOf<String>()
        val skippedProtected = mutableListOf<String>()
        val skippedSameState = mutableListOf<String>()

        selectedPackages.sorted().forEach { pkg ->
            val app = byPackage[pkg] ?: return@forEach
            if (targetFrozen && app.isProtected) {
                skippedProtected += pkg
                return@forEach
            }
            if (app.isFrozen == targetFrozen) {
                skippedSameState += pkg
                return@forEach
            }
            eligible += pkg
        }

        return FreezerBatchPlan(
            targetFrozen = targetFrozen,
            totalRequested = selectedPackages.size,
            eligiblePackages = eligible,
            skippedProtectedPackages = skippedProtected,
            skippedAlreadyInTargetState = skippedSameState
        )
    }

    fun validatePresetName(name: String): Boolean {
        val trimmed = name.trim()
        return trimmed.isNotEmpty() && trimmed.length <= 48
    }

    /**
     * Returns a sanitized copy of [preset] removing blank package IDs and any
     * system- or user-protected apps from the target set.
     */
    fun sanitizePreset(
        preset: FreezerPreset,
        protectedPackages: Set<String>
    ): FreezerPreset {
        val cleanedName = preset.name.trim().take(48)
        val cleanedTargets = preset.targetPackages
            .map { it.trim() }
            .filter { it.isNotEmpty() && it !in protectedPackages }
            .toSet()
        return preset.copy(
            schemaVersion = FreezerPreset.CURRENT_SCHEMA_VERSION,
            name = cleanedName,
            targetPackages = cleanedTargets
        )
    }

    /**
     * Checks whether [candidateName] collides with an existing preset name
     * using case-insensitive trimmed comparison.
     */
    fun hasDuplicatePresetName(
        presets: List<FreezerPreset>,
        candidateName: String,
        excludingId: String? = null
    ): Boolean {
        val normalized = candidateName.trim().lowercase()
        if (normalized.isEmpty()) return false
        return presets.any { preset ->
            preset.id != excludingId && preset.name.trim().lowercase() == normalized
        }
    }

    /**
     * Builds a sanitized new [FreezerPreset], or returns null when [name] is invalid
     * or duplicates an existing preset name. Never executes package operations.
     */
    fun createPreset(
        id: String,
        name: String,
        type: FreezerPresetType,
        targetPackages: Set<String>,
        protectedPackages: Set<String>,
        existingPresets: List<FreezerPreset>,
        nowMs: Long
    ): FreezerPreset? {
        if (!validatePresetName(name)) return null
        if (hasDuplicatePresetName(existingPresets, name)) return null
        return sanitizePreset(
            preset = FreezerPreset(
                schemaVersion = FreezerPreset.CURRENT_SCHEMA_VERSION,
                id = id,
                name = name,
                type = type,
                description = type.description,
                targetPackages = targetPackages,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            ),
            protectedPackages = protectedPackages
        )
    }

    /**
     * Updates an existing [FreezerPreset] safely, preserving its ID and creation timestamp.
     * Returns null when [name] is invalid or conflicts with another preset.
     */
    fun updatePreset(
        existing: FreezerPreset,
        name: String,
        type: FreezerPresetType,
        targetPackages: Set<String>,
        protectedPackages: Set<String>,
        existingPresets: List<FreezerPreset>,
        nowMs: Long
    ): FreezerPreset? {
        if (!validatePresetName(name)) return null
        if (hasDuplicatePresetName(existingPresets, name, excludingId = existing.id)) return null
        return sanitizePreset(
            preset = existing.copy(
                schemaVersion = FreezerPreset.CURRENT_SCHEMA_VERSION,
                name = name,
                type = type,
                description = type.description,
                targetPackages = targetPackages,
                updatedAtMs = nowMs
            ),
            protectedPackages = protectedPackages
        )
    }
}
