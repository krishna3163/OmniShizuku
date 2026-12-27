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
import java.util.Calendar
import java.util.UUID

enum class GhostNetworkTab(val label: String) {
    HOME("Home"),
    PRESETS("Presets"),
    SETTINGS("Settings")
}

enum class GhostSubScreen {
    NONE,
    DIAGNOSTICS,
    COMMAND_LOG,
    STATISTICS,
    SCHEDULE
}

data class GhostDailyStat(
    val dayLabel: String,
    val minutes: Long
)

data class GhostNetworkUiState(
    val selectedTab: GhostNetworkTab = GhostNetworkTab.HOME,
    val subScreen: GhostSubScreen = GhostSubScreen.NONE,
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val isGhostOn: Boolean = false,
    val providerLabel: String = "Disconnected",
    val activeSinceMs: Long = 0L,
    val autoOffAtMs: Long = 0L,
    val modeState: GhostModeState = GhostModeState.INACTIVE,
    val activeMode: ExecutionMode? = null,
    val capability: LabCapability? = null,
    val environment: EnvironmentSnapshot? = null,
    val oemFamily: GhostOemFamily = GhostOemFamily.OTHER_AOSP,
    val manufacturer: String = Build.MANUFACTURER.orEmpty(),
    val model: String = Build.MODEL.orEmpty(),
    val androidApiLevel: Int = Build.VERSION.SDK_INT,
    val selectedPresetId: String = "stock-pixel",
    val selectedPreset: GhostPreset = GhostNetworkPresetCatalog.builtInPresets.first(),
    val commandPresets: List<GhostCommandPreset> = GhostBuiltInCommandPresets.ALL,
    val simSlotMode: GhostSimSlotMode = GhostSimSlotMode.ALL,
    val simCards: List<GhostSimCardInfo> = listOf(
        GhostSimCardInfo(0, null, false),
        GhostSimCardInfo(1, null, false)
    ),
    val pendingConsentPreset: GhostPreset? = null,
    val snapshot: GhostSnapshot? = null,
    val diagnostics: GhostDiagnosticsReport? = null,
    val isRunningDiagnostics: Boolean = false,
    val commandLogs: List<GhostCommandLogItem> = emptyList(),
    val todayMinutes: Long = 0L,
    val last7DaysMinutes: Long = 0L,
    val allTimeMinutes: Long = 0L,
    val totalSessions: Int = 0,
    val dailyStats: List<GhostDailyStat> = emptyList(),
    val schedules: List<GhostScheduleWindow> = emptyList(),
    val scheduleConflictCount: Int = 0,
    val statusNotificationEnabled: Boolean = true,
    val automationEnabled: Boolean = false,
    val logRetentionDays: Int = 7,
    val emergencyWarning: String = GhostNetworkManager.EMERGENCY_WARNING,
    val lastStatusMessage: String? = null,
    val errorMessage: String? = null
) {
    val activeCommandPreset: GhostCommandPreset
        get() = commandPresets.firstOrNull { it.id == selectedPresetId }
            ?: commandPresets.first()

    val activeSimLabel: String
        get() = when (simSlotMode) {
            GhostSimSlotMode.ALL -> "All SIMs"
            GhostSimSlotMode.SIM_1 -> simCards.getOrNull(0)?.displayName ?: "SIM 1"
            GhostSimSlotMode.SIM_2 -> simCards.getOrNull(1)?.displayName ?: "SIM 2"
        }
}

class GhostNetworkViewModel {

    private val _uiState = MutableStateFlow(GhostNetworkUiState())
    val uiState: StateFlow<GhostNetworkUiState> = _uiState.asStateFlow()

    fun selectTab(tab: GhostNetworkTab) {
        _uiState.update { it.copy(selectedTab = tab, subScreen = GhostSubScreen.NONE) }
    }

    fun openSubScreen(sub: GhostSubScreen) {
        _uiState.update { it.copy(subScreen = sub) }
    }

    fun closeSubScreen() {
        _uiState.update { it.copy(subScreen = GhostSubScreen.NONE) }
    }

    suspend fun refresh(context: Context) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        try {
            LabOperationHistoryStore.ensureLoaded(context)
            val env = withContext(Dispatchers.IO) { GhostNetworkManager.inspectEnvironment(context) }
            val simCards = withContext(Dispatchers.IO) { GhostShellEngine.readSimCards() }
            val providerLabel = withContext(Dispatchers.IO) { GhostShellEngine.detectProviderLabel() }
            val isOn = GhostShellEngine.getIsOn(context)
            val snap = GhostShellEngine.getSnapshot(context)
            val presets = GhostShellEngine.allPresets(context)
            val activePresetId = GhostShellEngine.getActivePresetId(context)
            val simMode = GhostShellEngine.getSimMode(context)
            val schedules = GhostShellEngine.getSchedules(context)
            val logs = GhostShellEngine.getCommandLogs(context)
            val stats = computeStats(GhostShellEngine.getSessions(context))
            val oem = GhostNetworkManager.classifyOem(Build.MANUFACTURER.orEmpty(), env.sdkInt)
            val activeMode = GhostNetworkManager.selectBestExecutionMode(env)
            val capability = LabCapabilityDetector.evaluate(
                toolId = LabToolId.GHOST_NETWORK_CONTROLLER,
                env = env,
                preferredModes = listOf(ExecutionMode.SHIZUKU, ExecutionMode.ROOT)
            )
            val modeState = when {
                isOn -> GhostModeState.ACTIVE
                activeMode == null -> GhostModeState.UNKNOWN
                else -> GhostModeState.INACTIVE
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    isGhostOn = isOn,
                    providerLabel = providerLabel,
                    activeSinceMs = snap?.appliedAtMs ?: 0L,
                    autoOffAtMs = GhostShellEngine.getAutoOffAtMs(context),
                    environment = env,
                    activeMode = activeMode,
                    capability = capability,
                    oemFamily = oem,
                    modeState = modeState,
                    commandPresets = presets,
                    selectedPresetId = activePresetId,
                    simSlotMode = simMode,
                    simCards = simCards,
                    commandLogs = logs,
                    schedules = schedules,
                    scheduleConflictCount = countScheduleConflicts(schedules),
                    statusNotificationEnabled = GhostShellEngine.isStatusNotifEnabled(context),
                    automationEnabled = GhostShellEngine.isAutomationEnabled(context),
                    todayMinutes = stats.todayMin,
                    last7DaysMinutes = stats.last7Min,
                    allTimeMinutes = stats.allTimeMin,
                    totalSessions = stats.sessionsCount,
                    dailyStats = stats.daily
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    providerLabel = "Disconnected",
                    errorMessage = GhostNetworkManager.redactTelephonyLog(t.message ?: "Unable to inspect environment.")
                )
            }
        }
    }

    suspend fun toggleGhostMode(context: Context) {
        if (_uiState.value.isBusy) return
        val turningOn = !_uiState.value.isGhostOn
        _uiState.update { it.copy(isBusy = true, modeState = GhostModeState.TRANSITIONING, errorMessage = null) }
        try {
            val outcome = if (turningOn) {
                GhostShellEngine.turnOn(context, _uiState.value.activeCommandPreset, _uiState.value.simSlotMode)
            } else {
                GhostShellEngine.turnOff(context)
            }

            val isNowOn = GhostShellEngine.getIsOn(context)
            if (!isNowOn) GhostBackgroundController.cancelAutoOff(context)
            GhostBackgroundController.notifyStateChanged(context)
            val snap = GhostShellEngine.getSnapshot(context)
            val logs = GhostShellEngine.getCommandLogs(context)
            val stats = computeStats(GhostShellEngine.getSessions(context))

            val message = when (outcome) {
                is GhostTurnOutcome.Success -> if (isNowOn) "Ghost Mode turned on." else "Ghost Mode turned off and settings restored."
                is GhostTurnOutcome.Partial -> when {
                    outcome.volteForcedOn -> "VoLTE was forced back on by carrier. Check Diagnostics."
                    outcome.imsStillActive -> "Switched, but IMS service is still active — calls may come through."
                    else -> "Completed with warnings. Check Command log."
                }
                is GhostTurnOutcome.Failure -> outcome.reason
            }

            recordHistory(
                context = context,
                mode = _uiState.value.activeMode ?: ExecutionMode.SHIZUKU,
                action = if (turningOn) "Turn On" else "Turn Off",
                target = _uiState.value.activeCommandPreset.id,
                success = outcome !is GhostTurnOutcome.Failure,
                summary = message
            )

            _uiState.update {
                it.copy(
                    isBusy = false,
                    isGhostOn = isNowOn,
                    activeSinceMs = snap?.appliedAtMs ?: 0L,
                    autoOffAtMs = GhostShellEngine.getAutoOffAtMs(context),
                    modeState = if (isNowOn) GhostModeState.ACTIVE else GhostModeState.INACTIVE,
                    commandLogs = logs,
                    todayMinutes = stats.todayMin,
                    last7DaysMinutes = stats.last7Min,
                    allTimeMinutes = stats.allTimeMin,
                    totalSessions = stats.sessionsCount,
                    dailyStats = stats.daily,
                    lastStatusMessage = message,
                    errorMessage = if (outcome is GhostTurnOutcome.Failure) outcome.reason else null
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    modeState = if (it.isGhostOn) GhostModeState.ACTIVE else GhostModeState.INACTIVE,
                    errorMessage = GhostNetworkManager.redactTelephonyLog(t.message ?: "Operation failed.")
                )
            }
        }
    }

    fun selectCommandPreset(context: Context, presetId: String) {
        if (_uiState.value.isGhostOn) {
            _uiState.update { it.copy(errorMessage = "Turn Ghost Mode off before changing the preset.") }
            return
        }
        GhostShellEngine.setActivePresetId(context, presetId)
        _uiState.update {
            it.copy(
                selectedPresetId = presetId,
                errorMessage = null,
                lastStatusMessage = "Preset selected."
            )
        }
    }

    fun saveCustomPreset(context: Context, title: String, description: String, onCmds: String, offCmds: String) {
        val cleanTitle = title.trim().ifEmpty { "Custom Preset" }
        val onList = onCmds.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val offList = offCmds.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (onList.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Add at least one Turn on command.") }
            return
        }
        for (cmd in onList + offList) {
            val err = GhostNetworkPresetCatalog.validateCustomCommand(cmd)
            if (err != null) {
                _uiState.update { it.copy(errorMessage = "$err ($cmd)") }
                return
            }
        }
        val preset = GhostCommandPreset(
            id = "custom_${System.currentTimeMillis()}",
            title = cleanTitle,
            description = description.trim(),
            onCommands = onList,
            offCommands = offList,
            maskCaptureCommand = if (onList.any { it.contains("set-allowed-network-types") }) GhostBuiltInCommandPresets.MASK_CAPTURE else null,
            isBuiltIn = false
        )
        GhostShellEngine.saveCustomPreset(context, preset)
        _uiState.update { it.copy(commandPresets = GhostShellEngine.allPresets(context), errorMessage = null) }
    }

    fun deleteCustomPreset(context: Context, presetId: String) {
        GhostShellEngine.deleteCustomPreset(context, presetId)
        val presets = GhostShellEngine.allPresets(context)
        val nextId = if (_uiState.value.selectedPresetId == presetId) "universal-android" else _uiState.value.selectedPresetId
        GhostShellEngine.setActivePresetId(context, nextId)
        _uiState.update { it.copy(commandPresets = presets, selectedPresetId = nextId) }
    }

    fun selectSimMode(context: Context, mode: GhostSimSlotMode) {
        GhostShellEngine.setSimMode(context, mode)
        _uiState.update { it.copy(simSlotMode = mode) }
    }

    fun setAutoTurnOffMinutes(context: Context, minutes: Int) {
        val targetMs = if (minutes <= 0) 0L else System.currentTimeMillis() + minutes * 60_000L
        GhostShellEngine.setAutoOffAtMs(context, targetMs)
        if (targetMs > 0L) GhostBackgroundController.scheduleAutoOff(context, targetMs)
        else GhostBackgroundController.cancelAutoOff(context)
        _uiState.update { it.copy(autoOffAtMs = targetMs) }
    }

    fun setAutoTurnOffUntilMorning(context: Context, hour: Int = 8, minute: Int = 0) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        GhostShellEngine.setAutoOffAtMs(context, cal.timeInMillis)
        GhostBackgroundController.scheduleAutoOff(context, cal.timeInMillis)
        _uiState.update { it.copy(autoOffAtMs = cal.timeInMillis) }
    }

    suspend fun runDiagnostics(context: Context) {
        _uiState.update { it.copy(isRunningDiagnostics = true) }
        try {
            val report = GhostShellEngine.runDiagnostics(context)
            _uiState.update {
                it.copy(
                    isRunningDiagnostics = false,
                    diagnostics = report,
                    commandLogs = GhostShellEngine.getCommandLogs(context)
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _uiState.update {
                it.copy(
                    isRunningDiagnostics = false,
                    errorMessage = GhostNetworkManager.redactTelephonyLog(t.message ?: "Diagnostics failed.")
                )
            }
        }
    }

    fun clearCommandLogs(context: Context) {
        GhostShellEngine.clearLogs(context)
        _uiState.update { it.copy(commandLogs = emptyList()) }
    }

    fun addScheduleWindow(context: Context, window: GhostScheduleWindow) {
        val updated = (_uiState.value.schedules.filterNot { it.id == window.id } + window)
        GhostShellEngine.saveSchedules(context, updated)
        GhostBackgroundController.scheduleNextWindowAlarm(context)
        _uiState.update { it.copy(schedules = updated, scheduleConflictCount = countScheduleConflicts(updated)) }
    }

    fun removeScheduleWindow(context: Context, id: String) {
        val updated = _uiState.value.schedules.filterNot { it.id == id }
        GhostShellEngine.saveSchedules(context, updated)
        GhostBackgroundController.scheduleNextWindowAlarm(context)
        _uiState.update { it.copy(schedules = updated, scheduleConflictCount = countScheduleConflicts(updated)) }
    }

    fun toggleStatusNotification(context: Context, enabled: Boolean) {
        GhostShellEngine.setStatusNotifEnabled(context, enabled)
        GhostBackgroundController.updateStatusNotification(context)
        _uiState.update { it.copy(statusNotificationEnabled = enabled) }
    }

    fun toggleAutomation(context: Context, enabled: Boolean) {
        GhostShellEngine.setAutomationEnabled(context, enabled)
        _uiState.update { it.copy(automationEnabled = enabled) }
    }

    // --- Existing compatibility methods required by GhostNetworkControllerTest.kt ---
    fun selectPreset(preset: GhostPreset) {
        val validationError = GhostNetworkPresetCatalog.validatePreset(preset)
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }
        _uiState.update { it.copy(selectedPreset = preset, selectedPresetId = preset.id, errorMessage = null) }
    }

    fun requestApplyWithConsent(preset: GhostPreset) {
        _uiState.update { it.copy(pendingConsentPreset = preset, errorMessage = null) }
    }

    fun dismissConsentDialog() {
        _uiState.update { it.copy(pendingConsentPreset = null) }
    }

    fun addOrToggleSchedule(window: GhostScheduleWindow) {
        val updated = (_uiState.value.schedules.filterNot { it.id == window.id } + window)
        _uiState.update { it.copy(schedules = updated, scheduleConflictCount = countScheduleConflicts(updated)) }
    }

    fun setAutomationEnabled(enabled: Boolean) {
        _uiState.update { it.copy(automationEnabled = enabled) }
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

    internal fun countScheduleConflicts(windows: List<GhostScheduleWindow>): Int {
        val active = windows.filter { it.enabled }
        val expanded = active.map { expandWeeklyIntervals(it) }
        var count = 0
        for (i in expanded.indices) {
            for (j in i + 1 until expanded.size) {
                if (intervalsOverlap(expanded[i], expanded[j])) count++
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
                if (startMin < endMin) intervals.add((dayOffset + startMin) until (dayOffset + endMin))
            } else {
                val absStart = dayOffset + startMin
                val absEnd = dayOffset + 1440 + endMin
                if (absEnd <= weekMinutes) intervals.add(absStart until absEnd)
                else {
                    intervals.add(absStart until weekMinutes)
                    val wrappedEnd = absEnd - weekMinutes
                    if (wrappedEnd > 0) intervals.add(0 until wrappedEnd)
                }
            }
        }
        return intervals
    }

    private fun intervalsOverlap(aList: List<IntRange>, bList: List<IntRange>): Boolean {
        for (a in aList) for (b in bList) if (a.first <= b.last && b.first <= a.last) return true
        return false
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

    private data class ComputedStats(
        val todayMin: Long,
        val last7Min: Long,
        val allTimeMin: Long,
        val sessionsCount: Int,
        val daily: List<GhostDailyStat>
    )

    private fun computeStats(sessions: List<Pair<Long, Long>>): ComputedStats {
        val now = System.currentTimeMillis()
        val dayLabels = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        val dayBucketsMs = LongArray(7)
        val todayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val todayStart = todayCal.timeInMillis
        val sevenDaysStart = todayStart - 6L * 86_400_000L

        var todayMs = 0L
        var last7Ms = 0L
        var allMs = 0L
        var sessionCount = 0

        for ((start, endRaw) in sessions) {
            if (start <= 0L) continue
            val end = if (endRaw <= 0L) now else endRaw
            if (end < start) continue
            sessionCount++
            val dur = end - start
            allMs += dur
            if (end >= todayStart) todayMs += (end - maxOf(start, todayStart)).coerceAtLeast(0L)
            if (end >= sevenDaysStart) {
                last7Ms += (end - maxOf(start, sevenDaysStart)).coerceAtLeast(0L)
                for (i in 0..6) {
                    val bucketStart = sevenDaysStart + i * 86_400_000L
                    val bucketEnd = bucketStart + 86_400_000L
                    val overlapStart = maxOf(start, bucketStart)
                    val overlapEnd = minOf(end, bucketEnd)
                    if (overlapEnd > overlapStart) {
                        dayBucketsMs[i] += overlapEnd - overlapStart
                    }
                }
            }
        }

        val dailyList = (0..6).map { i ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = sevenDaysStart + i * 86_400_000L
            }
            GhostDailyStat(dayLabels[cal.get(Calendar.DAY_OF_WEEK) - 1], dayBucketsMs[i] / 60_000L)
        }

        return ComputedStats(
            todayMin = todayMs / 60_000L,
            last7Min = last7Ms / 60_000L,
            allTimeMin = allMs / 60_000L,
            sessionsCount = sessionCount,
            daily = dailyList
        )
    }
}
