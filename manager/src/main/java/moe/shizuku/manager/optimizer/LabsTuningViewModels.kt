package moe.shizuku.manager.optimizer

import android.content.Context
import android.os.Process
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.LogRedactor
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.runShellResult
import rikka.shizuku.Shizuku
import java.util.UUID

data class DashboardUiState(
    val loading: Boolean = true,
    val hardware: DeviceHardwareProfile? = null,
    val telemetry: SystemSnapshot? = null,
    val score: OptimizationScoreReport? = null,
    val wakelockReport: WakelockDrainReport? = null,
    val quickActionMessage: String? = null,
    val quickActionBusy: Boolean = false
)

class DashboardViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    fun refreshAll(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true) }
            val hw = DeviceHardwareInfo.collect(context)
            val snap = SystemStats.snapshot(context)
            val score = DeviceOptimizations.evaluateOptimizationScore(context)
            val wake = WakelockDrainAnalyzer.analyze(context)
            _uiState.update {
                it.copy(
                    loading = false,
                    hardware = hw,
                    telemetry = snap,
                    score = score,
                    wakelockReport = wake
                )
            }
        }
    }

    suspend fun pollTelemetryTick(context: Context) {
        val snap = SystemStats.snapshot(context)
        _uiState.update { it.copy(telemetry = snap) }
    }

    fun runBatteryAnalysis(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(quickActionBusy = true) }
            val wake = WakelockDrainAnalyzer.analyze(context)
            _uiState.update {
                it.copy(
                    quickActionBusy = false,
                    wakelockReport = wake,
                    quickActionMessage = "Battery & Wakelock analysis updated (${wake.wakelocks.size} wakelocks, ${wake.wakeupAlarms.size} alarm sources)."
                )
            }
        }
    }

    fun runQuickAction(context: Context, actionId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(quickActionBusy = true, quickActionMessage = null) }
            val msg = withContext(Dispatchers.IO) {
                when (actionId) {
                    "cache_clean" -> DeviceOptimizations.cleanCachesAndDiagnostics(context).message
                    "trim_ram" -> DeviceOptimizations.runZramCompaction(context).message
                    "fstrim" -> {
                        val spec = DeviceOptimizations.specs().firstOrNull { it.id == "stg_fstrim" }
                        if (spec != null) {
                            DeviceOptimizations.executeFeature(context, spec, reset = false).message
                        } else {
                            "Storage TRIM action is unavailable on this build."
                        }
                    }
                    "memory_analysis" -> {
                        val mem = SystemStats.snapshot(context).memory
                        val availMb = mem.availableKb / 1024
                        val totalMb = mem.totalKb / 1024
                        val zramStr = if (mem.zramUsedKb != null && mem.zramOriginalKb != null) {
                            " · ZRAM ${mem.zramUsedKb / 1024} MB / ${mem.zramOriginalKb / 1024} MB orig"
                        } else ""
                        "Memory: $availMb MB free / $totalMb MB total (${mem.usedPercent}% used)$zramStr"
                    }
                    "optimize_device" -> {
                        val preview = DeviceOptimizations.previewHardwareProfile(context, HardwareAwareProfile.OMNISHIZUKU_FLUID)
                        val res = DeviceOptimizations.applyHardwareProfileDetailed(context, preview)
                        "Fluid optimization: ${res.appliedCount}/${res.totalAttempted} settings applied."
                    }
                    else -> "Completed."
                }
            }
            val score = DeviceOptimizations.evaluateOptimizationScore(context)
            val snap = SystemStats.snapshot(context)
            _uiState.update {
                it.copy(
                    quickActionBusy = false,
                    quickActionMessage = msg,
                    score = score,
                    telemetry = snap
                )
            }
        }
    }

    fun clearQuickActionMessage() {
        _uiState.update { it.copy(quickActionMessage = null) }
    }
}

data class OptimizeUiState(
    val loading: Boolean = true,
    val busy: Boolean = false,
    val selectedCategory: OptimizationCategory = OptimizationCategory.DISPLAY_ANIMATIONS,
    val featureStates: List<OptimizationFeatureState> = emptyList(),
    val featureFeedback: Map<String, FeatureExecResult> = emptyMap(),
    val previewProfile: ProfilePreviewReport? = null,
    val lastProfileResult: ProfileApplyResult? = null,
    val supportedRefreshRates: List<Int> = emptyList(),
    val nativeResolution: Pair<Int, Int> = 1080 to 2400,
    val cleanableStorage: CleanableStorageReport? = null,
    val zramResult: ZramCompactionResult? = null,
    val thirdPartyPackages: List<Pair<String, String>> = emptyList(),
    val compileResult: String? = null,
    val statusMessage: String? = null
)

class OptimizeViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(OptimizeUiState())
    val uiState: StateFlow<OptimizeUiState> = _uiState.asStateFlow()

    fun loadAll(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true) }
            val states = DeviceOptimizations.loadStates(context)
            val display = DeviceHardwareInfo.readDisplayInfo(context)
            val cleanable = DeviceOptimizations.inspectCleanableStorage(context)
            val pkgs = withContext(Dispatchers.IO) { DeviceOptimizations.listThirdPartyPackages(context) }
            _uiState.update {
                it.copy(
                    loading = false,
                    featureStates = states,
                    supportedRefreshRates = display.supportedRefreshRatesHz,
                    nativeResolution = display.widthPx to display.heightPx,
                    cleanableStorage = cleanable,
                    thirdPartyPackages = pkgs
                )
            }
        }
    }

    fun selectCategory(category: OptimizationCategory) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun previewProfile(context: Context, profile: HardwareAwareProfile) {
        viewModelScope.launch {
            val preview = DeviceOptimizations.previewHardwareProfile(context, profile)
            _uiState.update { it.copy(previewProfile = preview) }
        }
    }

    fun dismissPreview() {
        _uiState.update { it.copy(previewProfile = null) }
    }

    fun applyPreviewedProfile(context: Context) {
        val preview = _uiState.value.previewProfile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, previewProfile = null) }
            val res = DeviceOptimizations.applyHardwareProfileDetailed(context, preview)
            val states = DeviceOptimizations.loadStates(context)
            _uiState.update {
                it.copy(
                    busy = false,
                    lastProfileResult = res,
                    featureStates = states,
                    statusMessage = "${res.profile.title}: ${res.appliedCount}/${res.totalAttempted} succeeded."
                )
            }
        }
    }

    fun executeFeature(context: Context, spec: OptimizationFeatureSpec, reset: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val res = DeviceOptimizations.executeFeature(context, spec, reset)
            val states = DeviceOptimizations.loadStates(context)
            _uiState.update {
                it.copy(
                    busy = false,
                    featureStates = states,
                    featureFeedback = it.featureFeedback + (spec.id to res),
                    statusMessage = res.message
                )
            }
        }
    }

    fun setRefreshRate(context: Context, hz: Int?) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val res = DeviceOptimizations.applyRefreshRateHz(hz)
            val states = DeviceOptimizations.loadStates(context)
            _uiState.update { it.copy(busy = false, featureStates = states, statusMessage = res.message) }
        }
    }

    fun setAnimationScale(context: Context, scale: Float) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val res = DeviceOptimizations.applyAllAnimationScales(scale)
            val states = DeviceOptimizations.loadStates(context)
            _uiState.update { it.copy(busy = false, featureStates = states, statusMessage = res.message) }
        }
    }

    fun setResolutionScale(context: Context, percent: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val res = DeviceOptimizations.applyResolutionScale(context, percent)
            val states = DeviceOptimizations.loadStates(context)
            _uiState.update { it.copy(busy = false, featureStates = states, statusMessage = res.message) }
        }
    }

    fun setDnsPreset(context: Context, preset: DnsPresetOption) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val res = DeviceOptimizations.applyDnsPreset(preset)
            val states = DeviceOptimizations.loadStates(context)
            _uiState.update { it.copy(busy = false, featureStates = states, statusMessage = res.message) }
        }
    }

    fun setBatterySaverTrigger(context: Context, percent: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val res = DeviceOptimizations.applyBatterySaverTrigger(percent)
            val states = DeviceOptimizations.loadStates(context)
            _uiState.update { it.copy(busy = false, featureStates = states, statusMessage = res.message) }
        }
    }

    fun compactZram(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val res = DeviceOptimizations.runZramCompaction(context)
            _uiState.update { it.copy(busy = false, zramResult = res, statusMessage = res.message) }
        }
    }

    fun cleanCaches(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val res = DeviceOptimizations.cleanCachesAndDiagnostics(context)
            val cleanable = DeviceOptimizations.inspectCleanableStorage(context)
            _uiState.update { it.copy(busy = false, cleanableStorage = cleanable, statusMessage = res.message) }
        }
    }

    fun compilePackage(packageName: String, mode: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val res = DeviceOptimizations.compilePackageArt(packageName, mode)
            _uiState.update {
                it.copy(
                    busy = false,
                    compileResult = res.message,
                    statusMessage = res.message
                )
            }
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}

data class TerminalOutputEntry(
    val id: String = UUID.randomUUID().toString(),
    val command: String,
    val output: String,
    val exitCode: Int,
    val durationMs: Long,
    val backendLabel: String
)

data class LabsTerminalUiState(
    val commandInput: String = "",
    val history: List<String> = emptyList(),
    val entries: List<TerminalOutputEntry> = emptyList(),
    val running: Boolean = false,
    val shizukuRunning: Boolean = false,
    val rootAvailable: Boolean = false,
    val appUid: Int = Process.myUid(),
    val shizukuUid: Int? = null,
    val warningAcknowledged: Boolean = false
)

class LabsTerminalViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(LabsTerminalUiState())
    val uiState: StateFlow<LabsTerminalUiState> = _uiState.asStateFlow()

    fun refreshStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            val shizukuOk = runCatching { ShizukuStateMachine.isRunning() || Shizuku.pingBinder() }.getOrDefault(false)
            val shizukuUid = if (shizukuOk) runCatching { Shizuku.getUid() }.getOrNull() else null
            val rootOk = runCatching { Shell.getShell().isRoot }.getOrDefault(false)
            _uiState.update {
                it.copy(
                    shizukuRunning = shizukuOk,
                    shizukuUid = shizukuUid,
                    rootAvailable = rootOk,
                    appUid = Process.myUid()
                )
            }
        }
    }

    fun updateInput(text: String) {
        _uiState.update { it.copy(commandInput = text) }
    }

    fun acknowledgeWarning() {
        _uiState.update { it.copy(warningAcknowledged = true) }
    }

    fun clearTerminal() {
        _uiState.update { it.copy(entries = emptyList()) }
    }

    fun executeCommand(rawCommand: String = _uiState.value.commandInput) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty() || _uiState.value.running) return
        if (cmd.contains('\u0000') || cmd.contains('\n') || cmd.contains('\r')) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    running = true,
                    commandInput = "",
                    history = (listOf(cmd) + it.history.filterNot { h -> h == cmd }).take(40)
                )
            }
            val started = System.currentTimeMillis()
            val entry = withContext(Dispatchers.IO) {
                val shizukuOk = runCatching { ShizukuStateMachine.isRunning() || Shizuku.pingBinder() }.getOrDefault(false)
                val rootOk = runCatching { Shell.getShell().isRoot }.getOrDefault(false)
                when {
                    shizukuOk -> {
                        val res = runShellResult(cmd)
                        val duration = System.currentTimeMillis() - started
                        val rawOut = res?.combinedOutput?.ifBlank { "(no output)" } ?: "Shizuku shell timed out or returned null."
                        TerminalOutputEntry(
                            command = cmd,
                            output = LogRedactor.redact(rawOut),
                            exitCode = res?.exitCode ?: -1,
                            durationMs = duration,
                            backendLabel = "Shizuku"
                        )
                    }
                    rootOk -> {
                        val res = Shell.cmd(cmd).exec()
                        val duration = System.currentTimeMillis() - started
                        val rawOut = (res.out + res.err).joinToString("\n").trim().ifBlank { "(no output)" }
                        TerminalOutputEntry(
                            command = cmd,
                            output = LogRedactor.redact(rawOut),
                            exitCode = res.code,
                            durationMs = duration,
                            backendLabel = "Root (su)"
                        )
                    }
                    else -> {
                        val duration = System.currentTimeMillis() - started
                        TerminalOutputEntry(
                            command = cmd,
                            output = "No authorized shell backend active. Start Shizuku or grant Root access.",
                            exitCode = -1,
                            durationMs = duration,
                            backendLabel = "Unavailable"
                        )
                    }
                }
            }
            _uiState.update {
                it.copy(
                    running = false,
                    entries = it.entries + entry
                )
            }
        }
    }

    fun combinedOutputText(): String = _uiState.value.entries.joinToString("\n\n") { entry ->
        "$ ${entry.command} [${entry.backendLabel} · exit ${entry.exitCode} · ${entry.durationMs}ms]\n${entry.output}"
    }
}
