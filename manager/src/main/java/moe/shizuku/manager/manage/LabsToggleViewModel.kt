package moe.shizuku.manager.manage

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.screen.AppToggleFeature

data class LabsToggleAppItem(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean
)

data class LabsToggleUiState(
    val isLoading: Boolean = true,
    val isGateEnabled: Boolean = true,
    val isPartialState: Boolean = false,
    val transitionState: String? = null,
    val installedApps: List<LabsToggleAppItem> = emptyList(),
    val blockedPackages: Set<String> = emptySet(),
    val filteredApps: List<LabsToggleAppItem> = emptyList(),
    val query: String = "",
    val showSystemApps: Boolean = false,
    val onlyBlockedFilter: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Pure abstraction over gate state and platform reads/writes for [LabsToggleController],
 * enabling deterministic JVM tests without Android services.
 */
internal interface LabsToggleGateway {
    fun isGateEnabled(featureKey: String): Boolean
    fun setGateEnabled(featureKey: String, enabled: Boolean)
    fun keptPackages(featureKey: String): Set<String>
    fun setKeptPackages(featureKey: String, packages: Set<String>)
    fun transitionState(featureKey: String): String? = null
    fun setTransitionState(featureKey: String, state: String?) {}
    fun readPlatformBlocked(featureKey: String): Set<String>
    fun writePlatformBlocked(featureKey: String, packageName: String, blocked: Boolean): Boolean

    fun writePlatformBlockedWithOutcome(
        featureKey: String,
        packageName: String,
        blocked: Boolean
    ): PackageTools.OpApplyOutcome =
        if (writePlatformBlocked(featureKey, packageName, blocked)) {
            PackageTools.OpApplyOutcome.APPLIED
        } else {
            PackageTools.OpApplyOutcome.FAILED_UNCHANGED
        }
}

internal data class GateChangeResult(
    val gateEnabled: Boolean,
    val partialState: Boolean,
    val blockedPackages: Set<String>,
    val failedPackages: List<String>,
    val uncertainPackages: List<String> = emptyList(),
    val rollbackFailedPackages: List<String> = emptyList(),
    val errorMessage: String? = null
)

/**
 * Coordinates gate-paused vs. gate-enabled state for AppOp-backed Labs toggle lists.
 *
 * Master-gate transitions use a transactional marker + best-effort rollback:
 * - Before mutating platform AppOps, persists a transition marker (`"enabling"` / `"disabling"`).
 * - If any package operation fails, rolls back already-modified packages in reverse order using
 *   their captured original modes (without overwriting original-mode metadata).
 * - If rollback succeeds cleanly, clears the transition marker and keeps the previous gate state.
 * - If rollback fails or the process is interrupted mid-transition, marks `transitionState` as
 *   `"partial"` (or leaves the in-progress marker) so reload surfaces explicit partial state
 *   instead of presenting a misleading binary gate switch.
 */
internal class LabsToggleController(private val gateway: LabsToggleGateway) {

    fun loadBlocked(featureKey: String): Triple<Boolean, Set<String>, String?> {
        val gateEnabled = gateway.isGateEnabled(featureKey)
        val transition = gateway.transitionState(featureKey)
        val blocked = if (gateEnabled || transition != null) {
            // When interrupted or in partial state, read actual platform state so UI never hides
            // packages that are already restricted/unrestricted on the device.
            if (gateEnabled) gateway.readPlatformBlocked(featureKey)
            else gateway.keptPackages(featureKey)
        } else {
            gateway.keptPackages(featureKey)
        }
        return Triple(gateEnabled, blocked, transition)
    }

    /**
     * Toggles [packageName]. When the gate is paused (and not in partial state), updates the
     * persisted local kept list without querying or mutating Android AppOps.
     */
    /**
     * Toggles [packageName] using the outcome-aware gateway.
     *
     * When the gate is paused (and not in partial/interrupted state), updates the persisted local
     * kept list without querying or mutating Android AppOps.
     */
    fun toggleBlockedWithOutcome(
        featureKey: String,
        packageName: String,
        currentBlocked: Set<String>,
        targetBlocked: Boolean = !currentBlocked.contains(packageName)
    ): Pair<PackageTools.OpApplyOutcome, Set<String>> {
        if (!gateway.isGateEnabled(featureKey) && gateway.transitionState(featureKey) == null) {
            val updated = if (targetBlocked) {
                gateway.keptPackages(featureKey) + packageName
            } else {
                gateway.keptPackages(featureKey) - packageName
            }
            gateway.setKeptPackages(featureKey, updated)
            return PackageTools.OpApplyOutcome.APPLIED to updated
        }
        val outcome = gateway.writePlatformBlockedWithOutcome(featureKey, packageName, targetBlocked)
        if (outcome != PackageTools.OpApplyOutcome.APPLIED) {
            return outcome to currentBlocked
        }
        val updated = if (targetBlocked) {
            currentBlocked + packageName
        } else {
            currentBlocked - packageName
        }
        return PackageTools.OpApplyOutcome.APPLIED to updated
    }

    fun toggleBlocked(
        featureKey: String,
        packageName: String,
        currentBlocked: Set<String>
    ): Pair<Boolean, Set<String>> {
        val (outcome, updated) = toggleBlockedWithOutcome(featureKey, packageName, currentBlocked)
        return (outcome == PackageTools.OpApplyOutcome.APPLIED) to updated
    }

    /**
     * Enables or pauses the master gate for [featureKey] with rollback on failure.
     */
    fun setGateEnabled(
        featureKey: String,
        enabled: Boolean,
        currentBlocked: Set<String>
    ): GateChangeResult {
        val targets = if (enabled) gateway.keptPackages(featureKey) else currentBlocked
        val marker = if (enabled) TRANSITION_ENABLING else TRANSITION_DISABLING
        gateway.setTransitionState(featureKey, marker)

        val succeeded = mutableListOf<String>()
        val failed = mutableListOf<String>()
        val uncertain = mutableListOf<String>()

        for (pkg in targets) {
            when (gateway.writePlatformBlockedWithOutcome(featureKey, pkg, enabled)) {
                PackageTools.OpApplyOutcome.APPLIED -> succeeded.add(pkg)
                PackageTools.OpApplyOutcome.FAILED_UNCHANGED -> failed.add(pkg)
                PackageTools.OpApplyOutcome.UNCERTAIN -> uncertain.add(pkg)
            }
        }

        if (failed.isEmpty() && uncertain.isEmpty()) {
            if (!enabled) {
                gateway.setKeptPackages(featureKey, currentBlocked)
            }
            gateway.setGateEnabled(featureKey, enabled)
            gateway.setTransitionState(featureKey, null)
            return GateChangeResult(
                gateEnabled = enabled,
                partialState = false,
                blockedPackages = if (enabled) gateway.readPlatformBlocked(featureKey) else currentBlocked.toSet(),
                failedPackages = emptyList()
            )
        }

        // Roll back BOTH confirmed-applied AND uncertain packages in reverse order so a write
        // whose read-back failed is never silently left behind.
        val rollbackCandidates = (succeeded + uncertain).asReversed()
        val rollbackFailed = rollbackCandidates.filter { pkg ->
            gateway.writePlatformBlockedWithOutcome(featureKey, pkg, !enabled) !=
                PackageTools.OpApplyOutcome.APPLIED
        }

        val rollbackGate = !enabled
        gateway.setGateEnabled(featureKey, rollbackGate)
        val cleanRollback = rollbackFailed.isEmpty()
        gateway.setTransitionState(featureKey, if (cleanRollback) null else TRANSITION_PARTIAL)

        val blockedSnapshot = if (rollbackGate) {
            gateway.readPlatformBlocked(featureKey)
        } else {
            gateway.keptPackages(featureKey)
        }
        val summaryParts = buildList {
            if (failed.isNotEmpty()) add("failed: ${failed.joinToString(", ")}")
            if (uncertain.isNotEmpty()) add("uncertain: ${uncertain.joinToString(", ")}")
            if (rollbackFailed.isNotEmpty()) add("rollback failed: ${rollbackFailed.joinToString(", ")}")
        }.joinToString("; ")
        val action = if (enabled) "re-enable" else "pause"
        val message = if (cleanRollback) {
            "Could not $action ($summaryParts). Rolled back and verified."
        } else {
            "Partial $action ($summaryParts). Retry to restore consistency."
        }
        return GateChangeResult(
            gateEnabled = rollbackGate,
            partialState = !cleanRollback,
            blockedPackages = blockedSnapshot,
            failedPackages = failed,
            uncertainPackages = uncertain,
            rollbackFailedPackages = rollbackFailed,
            errorMessage = message
        )
    }

    companion object {
        const val TRANSITION_ENABLING = "enabling"
        const val TRANSITION_DISABLING = "disabling"
        const val TRANSITION_PARTIAL = "partial"

        /** Shared production controller factory used by both [LabsToggleViewModel] and [LabsToggleScreen]. */
        fun forFeature(context: Context, feature: AppToggleFeature): LabsToggleController =
            LabsToggleController(object : LabsToggleGateway {
                override fun isGateEnabled(featureKey: String): Boolean =
                    if (feature.signal != null) Hiding.isSignalEnabled(feature.signal)
                    else BlockedGates.isEnabled(featureKey)

                override fun setGateEnabled(featureKey: String, enabled: Boolean) {
                    if (feature.signal != null) Hiding.setSignalEnabled(feature.signal, enabled)
                    else BlockedGates.setEnabled(featureKey, enabled)
                }

                override fun keptPackages(featureKey: String): Set<String> =
                    if (feature.signal != null) Hiding.appsFor(feature.signal)
                    else BlockedGates.kept(featureKey)

                override fun setKeptPackages(featureKey: String, packages: Set<String>) {
                    if (feature.signal == null) BlockedGates.setKept(featureKey, packages)
                }

                override fun transitionState(featureKey: String): String? =
                    if (feature.signal == null) BlockedGates.transitionState(featureKey) else null

                override fun setTransitionState(featureKey: String, state: String?) {
                    if (feature.signal == null) BlockedGates.setTransitionState(featureKey, state)
                }

                override fun readPlatformBlocked(featureKey: String): Set<String> = when {
                    feature.signal != null -> Hiding.appsFor(feature.signal)
                    feature == AppToggleFeature.AUTOSTART -> PackageTools.readOpRestrictedInstalled(feature.op)
                    else -> PackageTools.readFirewallBlocked(context)
                }

                override fun writePlatformBlocked(
                    featureKey: String,
                    packageName: String,
                    blocked: Boolean
                ): Boolean = writePlatformBlockedWithOutcome(featureKey, packageName, blocked) ==
                    PackageTools.OpApplyOutcome.APPLIED

                override fun writePlatformBlockedWithOutcome(
                    featureKey: String,
                    packageName: String,
                    blocked: Boolean
                ): PackageTools.OpApplyOutcome = when {
                    feature.signal != null ->
                        if (Hiding.setOnList(feature.signal, packageName, blocked)) {
                            PackageTools.OpApplyOutcome.APPLIED
                        } else {
                            PackageTools.OpApplyOutcome.FAILED_UNCHANGED
                        }
                    feature == AppToggleFeature.AUTOSTART ->
                        PackageTools.setOpBlockedWithOutcome(context, packageName, feature.op, blocked, gateKey = featureKey)
                    else ->
                        if (PackageTools.setNetworkBlocked(context, packageName, blocked)) {
                            PackageTools.OpApplyOutcome.APPLIED
                        } else {
                            PackageTools.OpApplyOutcome.FAILED_UNCHANGED
                        }
                }
            })
    }
}

class LabsToggleViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(LabsToggleUiState())
    val uiState: StateFlow<LabsToggleUiState> = _uiState.asStateFlow()

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    private fun createController(context: Context, feature: AppToggleFeature): LabsToggleController =
        LabsToggleController.forFeature(context, feature)

    fun load(context: Context, feature: AppToggleFeature) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val controller = createController(context, feature)
            val installed = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                InstalledPackages.all(context, 0).map { pi ->
                    val isSys = (pi.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM != 0
                    val lbl = pi.applicationInfo?.loadLabel(pm)?.toString() ?: pi.packageName
                    LabsToggleAppItem(
                        packageName = pi.packageName,
                        label = lbl,
                        isSystemApp = isSys
                    )
                }
            }
            val (isGate, blocked, transition) = withContext(Dispatchers.IO) {
                controller.loadBlocked(feature.name)
            }
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                isGateEnabled = isGate,
                isPartialState = transition != null,
                transitionState = transition,
                installedApps = installed,
                blockedPackages = blocked,
                errorMessage = if (transition != null) {
                    "Previous transition was incomplete ($transition). Review apps and retry."
                } else {
                    null
                }
            )
            applyFilters()
        }
    }

    fun setQuery(q: String) {
        _uiState.value = _uiState.value.copy(query = q)
        applyFilters()
    }

    fun setShowSystemApps(show: Boolean) {
        _uiState.value = _uiState.value.copy(showSystemApps = show)
        applyFilters()
    }

    fun setOnlyBlockedFilter(onlyBlocked: Boolean) {
        _uiState.value = _uiState.value.copy(onlyBlockedFilter = onlyBlocked)
        applyFilters()
    }

    fun toggleAppBlocked(context: Context, feature: AppToggleFeature, pkg: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val controller = createController(context, feature)
            val (success, updatedSet) = controller.toggleBlocked(
                featureKey = feature.name,
                packageName = pkg,
                currentBlocked = _uiState.value.blockedPackages
            )
            if (success) {
                _uiState.value = _uiState.value.copy(
                    blockedPackages = updatedSet,
                    errorMessage = null
                )
                applyFilters()
            } else {
                _uiState.value = _uiState.value.copy(
                    errorMessage = if (feature == AppToggleFeature.AUTOSTART) {
                        "Could not change background restriction for $pkg"
                    } else {
                        "Could not update $pkg"
                    }
                )
            }
        }
    }

    private fun applyFilters() {
        val state = _uiState.value
        val filtered = filterAndSortApps(
            apps = state.installedApps,
            blockedPackages = state.blockedPackages,
            query = state.query,
            showSystemApps = state.showSystemApps,
            onlyBlocked = state.onlyBlockedFilter
        )
        _uiState.value = state.copy(filteredApps = filtered)
    }

    companion object {
        fun filterAndSortApps(
            apps: List<LabsToggleAppItem>,
            blockedPackages: Set<String>,
            query: String,
            showSystemApps: Boolean,
            onlyBlocked: Boolean
        ): List<LabsToggleAppItem> {
            val normalizedQuery = query.trim().lowercase()
            return apps
                .filter { app ->
                    if (!showSystemApps && app.isSystemApp) false
                    else true
                }
                .filter { app ->
                    if (onlyBlocked && !blockedPackages.contains(app.packageName)) false
                    else true
                }
                .filter { app ->
                    if (normalizedQuery.isEmpty()) true
                    else app.label.lowercase().contains(normalizedQuery) ||
                            app.packageName.lowercase().contains(normalizedQuery)
                }
                .sortedWith(
                    compareByDescending<LabsToggleAppItem> { blockedPackages.contains(it.packageName) }
                        .thenBy { it.label.lowercase() }
                )
        }
    }
}
