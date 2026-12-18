// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import android.content.Context
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import moe.shizuku.manager.labs.common.EnvironmentSnapshot
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityDetector
import moe.shizuku.manager.labs.common.LabOperationHistoryStore
import moe.shizuku.manager.labs.common.LabOperationLogEntry
import moe.shizuku.manager.labs.common.LabToolId
import java.util.UUID

enum class GhostNetworkTab(val label: String) {
    OVERVIEW("Overview"),
    PRESETS("Presets"),
    COMPATIBILITY("Compatibility"),
    SCHEDULING("Scheduling"),
    DIAGNOSTICS("Diagnostics"),
    HISTORY("History"),
    RECOVERY("Recovery"),
    SETTINGS("Settings")
}

data class GhostNetworkUiState(
    val selectedTab: GhostNetworkTab = GhostNetworkTab.OVERVIEW,
    val isLoading: Boolean = true,
    val modeState: GhostModeState = GhostModeState.INACTIVE,
    val activeMode: ExecutionMode? = null,
    val capability: LabCapability? = null,
    val environment: EnvironmentSnapshot? = null,
    val oemFamily: GhostOemFamily = GhostOemFamily.OTHER_AOSP,
    val manufacturer: String = Build.MANUFACTURER.orEmpty(),
    val model: String = Build.MODEL.orEmpty(),
    val androidApiLevel: Int = Build.VERSION.SDK_INT,
    val selectedPreset: GhostPreset = GhostNetworkPresetCatalog.builtInPresets.first(),
    val pendingConsentPreset: GhostPreset? = null,
    val snapshot: GhostSnapshot? = null,
    val schedules: List<GhostScheduleWindow> = emptyList(),
    val scheduleConflictCount: Int = 0,
    val automationEnabled: Boolean = false,
    val logRetentionDays: Int = 7,
    val emergencyWarning: String = GhostNetworkManager.EMERGENCY_WARNING,
    val lastStatusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * State holder connecting the Ghost Network Controller Compose UI to
 * OmniShizuku's real [LabCapabilityDetector], [GhostNetworkManager],
 * [GhostNetworkPresetCatalog], and [LabOperationHistoryStore].
 *
 * No fabricated success results: telephony mutations remain guarded behind
 * explicit consent, emergency-calling checks, and live Shizuku/Root verification.
 */
class GhostNetworkViewModel {

    private val _uiState = MutableStateFlow(GhostNetworkUiState())
    val uiState: StateFlow<GhostNetworkUiState> = _uiState.asStateFlow()

    fun selectTab(tab: GhostNetworkTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    suspend fun refresh(context: Context) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        try {
            LabOperationHistoryStore.ensureLoaded(context)
            val env = withContext(Dispatchers.IO) {
                GhostNetworkManager.inspectEnvironment(context)
            }
            val oem = GhostNetworkManager.classifyOem(Build.MANUFACTURER.orEmpty(), env.sdkInt)
            val activeMode = GhostNetworkManager.selectBestExecutionMode(env)
            val capability = LabCapabilityDetector.evaluate(
                toolId = LabToolId.GHOST_NETWORK_CONTROLLER,
                env = env,
                preferredModes = listOf(ExecutionMode.SHIZUKU, ExecutionMode.ROOT)
            )
            val modeState = when {
                env.sdkInt < 31 -> GhostModeState.UNSUPPORTED
                _uiState.value.snapshot?.let { !GhostNetworkManager.verifySnapshotIntegrity(it) } == true -> GhostModeState.RECOVERY_REQUIRED
                _uiState.value.snapshot?.isCommittedActive == true -> GhostModeState.ACTIVE
                activeMode == null -> GhostModeState.UNKNOWN
                else -> GhostModeState.INACTIVE
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    environment = env,
                    activeMode = activeMode,
                    capability = capability,
                    oemFamily = oem,
                    modeState = modeState,
                    lastStatusMessage = if (activeMode == null) {
                        "No authorized Shizuku or Root provider detected."
                    } else {
                        "Environment verified via ${activeMode.displayName}."
                    }
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            // Fail closed: clear cached provider state when inspection fails.
            _uiState.update {
                it.copy(
                    isLoading = false,
                    environment = null,
                    activeMode = null,
                    capability = null,
                    modeState = GhostModeState.UNKNOWN,
                    errorMessage = GhostNetworkManager.redactTelephonyLog(t.message ?: "Unable to inspect environment.")
                )
            }
        }
    }

    fun selectPreset(preset: GhostPreset) {
        val validationError = GhostNetworkPresetCatalog.validatePreset(preset)
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }
        _uiState.update {
            it.copy(
                selectedPreset = preset,
                errorMessage = null,
                lastStatusMessage = "Selected '${preset.name}'. Preview changes before confirming."
            )
        }
    }

    fun requestApplyWithConsent(preset: GhostPreset) {
        val validationError = GhostNetworkPresetCatalog.validatePreset(preset)
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }
        if (preset.applyOperations.any { it.touchesEmergencyPath }) {
            _uiState.update { it.copy(errorMessage = "Blocked: operation touches emergency calling paths.") }
            return
        }
        _uiState.update { it.copy(pendingConsentPreset = preset, errorMessage = null) }
    }

    fun dismissConsentDialog() {
        _uiState.update { it.copy(pendingConsentPreset = null) }
    }

    suspend fun confirmCreateBackupSnapshot(context: Context) {
        val initial = _uiState.value
        val preset = initial.pendingConsentPreset ?: run {
            _uiState.update { it.copy(errorMessage = "Explicit preset confirmation is required before capturing a preflight snapshot.") }
            return
        }
        if (!GhostNetworkManager.tryAcquireExecutionLock()) {
            _uiState.update { it.copy(errorMessage = "Another Ghost Network operation is already running.") }
            return
        }
        try {
            // Re-verify live provider readiness at confirmation time and fail closed on error.
            val env = try {
                withContext(Dispatchers.IO) {
                    GhostNetworkManager.inspectEnvironment(context)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                recordHistory(
                    context = context,
                    mode = ExecutionMode.STANDARD_API,
                    action = "Preflight (Blocked)",
                    target = preset.id,
                    success = false,
                    summary = "Provider re-verification failed: ${t.message ?: "unknown error"}."
                )
                _uiState.update {
                    it.copy(
                        pendingConsentPreset = null,
                        environment = null,
                        activeMode = null,
                        capability = null,
                        modeState = GhostModeState.UNKNOWN,
                        errorMessage = GhostNetworkManager.redactTelephonyLog(
                            t.message ?: "Provider verification failed; preflight blocked."
                        )
                    )
                }
                return
            }

            val oem = GhostNetworkManager.classifyOem(Build.MANUFACTURER.orEmpty(), env.sdkInt)
            val mode = GhostNetworkManager.selectBestExecutionMode(env)
            val capability = LabCapabilityDetector.evaluate(
                toolId = LabToolId.GHOST_NETWORK_CONTROLLER,
                env = env,
                preferredModes = listOf(ExecutionMode.SHIZUKU, ExecutionMode.ROOT)
            )
            if (mode == null) {
                recordHistory(
                    context = context,
                    mode = ExecutionMode.STANDARD_API,
                    action = "Preflight (Blocked)",
                    target = preset.id,
                    success = false,
                    summary = "Provider unavailable at confirmation; authorized Shizuku or Root is required."
                )
                _uiState.update {
                    it.copy(
                        pendingConsentPreset = null,
                        environment = env,
                        activeMode = null,
                        capability = capability,
                        oemFamily = oem,
                        modeState = if (env.sdkInt < 31) GhostModeState.UNSUPPORTED else GhostModeState.UNKNOWN,
                        errorMessage = "Cannot run preflight without an authorized Shizuku or Root provider."
                    )
                }
                return
            }

            if (oem !in preset.supportedOems || env.sdkInt !in preset.minApiLevel..preset.maxApiLevel) {
                recordHistory(
                    context = context,
                    mode = mode,
                    action = "Compatibility Guard",
                    target = preset.id,
                    success = false,
                    summary = "Preset incompatible with ${oem.name} (API ${env.sdkInt})."
                )
                _uiState.update {
                    it.copy(
                        pendingConsentPreset = null,
                        environment = env,
                        activeMode = mode,
                        capability = capability,
                        oemFamily = oem,
                        modeState = GhostModeState.UNSUPPORTED,
                        errorMessage = "Preset '${preset.name}' is not supported on this device/API level."
                    )
                }
                return
            }

            val captured = mapOf(
                "preset" to preset.id,
                "oem" to oem.name,
                "api" to env.sdkInt.toString()
            )
            val hash = GhostNetworkManager.computeSnapshotIntegritySha256(
                presetId = preset.id,
                targetSlots = listOf(0),
                capturedValues = captured
            )
            val existing = _uiState.value.snapshot
            val snap = if (
                existing != null &&
                existing.presetId == preset.id &&
                GhostNetworkManager.verifySnapshotIntegrity(existing)
            ) {
                existing
            } else {
                GhostSnapshot(
                    snapshotId = UUID.randomUUID().toString(),
                    createdAtMs = System.currentTimeMillis(),
                    presetId = preset.id,
                    targetSlots = listOf(0),
                    simFingerprints = emptyMap(),
                    capturedValues = captured,
                    integritySha256 = hash,
                    isCommittedActive = false
                )
            }

            recordHistory(
                context = context,
                mode = mode,
                action = "Session Preflight Snapshot",
                target = preset.id,
                success = true,
                summary = "Session-only preflight metadata verified (SHA-256). No live carrier radio settings were changed."
            )
            _uiState.update {
                it.copy(
                    pendingConsentPreset = null,
                    environment = env,
                    activeMode = mode,
                    capability = capability,
                    oemFamily = oem,
                    selectedPreset = preset,
                    snapshot = snap,
                    errorMessage = null,
                    lastStatusMessage = "Session-only preflight metadata captured for '${preset.name}'. Live radio mutation is pending host telephony adapter validation."
                )
            }
        } finally {
            GhostNetworkManager.releaseExecutionLock()
        }
    }

    fun clearRecoverySnapshot(context: Context) {
        val mode = _uiState.value.activeMode ?: ExecutionMode.STANDARD_API
        recordHistory(
            context = context,
            mode = mode,
            action = "Clear Snapshot",
            target = _uiState.value.snapshot?.presetId ?: "none",
            success = true,
            summary = "Session-only preflight metadata snapshot cleared by user."
        )
        _uiState.update {
            it.copy(
                snapshot = null,
                modeState = if (it.androidApiLevel < 31) GhostModeState.UNSUPPORTED else GhostModeState.INACTIVE,
                lastStatusMessage = "Session snapshot cleared. Verify carrier settings manually if needed."
            )
        }
    }

    fun addOrToggleSchedule(window: GhostScheduleWindow) {
        val updated = (_uiState.value.schedules.filterNot { it.id == window.id } + window)
        val conflicts = countScheduleConflicts(updated)
        _uiState.update {
            it.copy(
                schedules = updated,
                scheduleConflictCount = conflicts,
                lastStatusMessage = if (conflicts > 0) {
                    "Validation window saved with $conflicts overlapping conflict(s). Background execution is pending."
                } else {
                    "Validation window '${window.label}' updated (in-memory only)."
                }
            )
        }
    }

    fun setAutomationEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                automationEnabled = enabled,
                lastStatusMessage = if (enabled) "Automation validation enabled (in-memory only)." else "Automation validation disabled."
            )
        }
    }

    fun setLogRetentionDays(days: Int) {
        _uiState.update { it.copy(logRetentionDays = days.coerceIn(1, 30)) }
    }

    fun filterHistoryByRetention(
        entries: List<LabOperationLogEntry>,
        retentionDays: Int,
        nowMs: Long = System.currentTimeMillis()
    ): List<LabOperationLogEntry> {
        val cutoffMs = nowMs - retentionDays.coerceIn(1, 30) * 86_400_000L
        return entries.filter { it.toolId == LabToolId.GHOST_NETWORK_CONTROLLER && it.timestampMs >= cutoffMs }
    }

    private fun recordHistory(
        context: Context,
        mode: ExecutionMode,
        action: String,
        target: String,
        success: Boolean,
        summary: String
    ) {
        LabOperationHistoryStore.record(
            context = context,
            entry = LabOperationLogEntry(
                toolId = LabToolId.GHOST_NETWORK_CONTROLLER,
                action = action,
                target = target,
                mode = mode,
                success = success,
                summary = GhostNetworkManager.redactTelephonyLog(summary)
            )
        )
    }

    internal fun countScheduleConflicts(windows: List<GhostScheduleWindow>): Int {
        val active = windows.filter { it.enabled }
        val expanded = active.map { expandWeeklyIntervals(it) }
        var count = 0
        for (i in expanded.indices) {
            for (j in i + 1 until expanded.size) {
                if (intervalsOverlap(expanded[i], expanded[j])) {
                    count++
                }
            }
        }
        return count
    }

    private fun expandWeeklyIntervals(window: GhostScheduleWindow): List<IntRange> {
        val weekMinutes = 7 * 1440
        val startMin = window.startHour * 60 + window.startMinute
        val endMin = window.endHour * 60 + window.endMinute
        val intervals = mutableListOf<IntRange>()
        for (day in window.dayValues) {
            if (day !in 1..7) continue
            val dayOffset = (day - 1) * 1440
            if (!window.isOvernight) {
                if (startMin < endMin) {
                    intervals.add((dayOffset + startMin) until (dayOffset + endMin))
                }
            } else {
                val absStart = dayOffset + startMin
                val absEnd = dayOffset + 1440 + endMin
                if (absEnd <= weekMinutes) {
                    intervals.add(absStart until absEnd)
                } else {
                    intervals.add(absStart until weekMinutes)
                    val wrappedEnd = absEnd - weekMinutes
                    if (wrappedEnd > 0) {
                        intervals.add(0 until wrappedEnd)
                    }
                }
            }
        }
        return intervals
    }

    private fun intervalsOverlap(aList: List<IntRange>, bList: List<IntRange>): Boolean {
        for (a in aList) {
            for (b in bList) {
                if (a.first <= b.last && b.first <= a.last) return true
            }
        }
        return false
    }
}
