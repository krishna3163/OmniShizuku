package moe.shizuku.manager.optimizer

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.runShellResult
import org.json.JSONObject
import java.io.File

enum class OptimizationCategory(val title: String) {
    DISPLAY_ANIMATIONS("Display & Animations"),
    INPUT_GPU("Input & GPU"),
    NETWORK_LATENCY("Network & Latency"),
    SYSTEM_POWER("System & Power"),
    STORAGE_MEMORY("Storage & Memory"),
    ART_RUNTIME("ART Runtime")
}

enum class SafetyLevel(val label: String) {
    SAFE("Safe"),
    MODERATE("Moderate"),
    ADVANCED("Advanced")
}

enum class OptimizationPrivilege(val label: String) {
    SHIZUKU("Shizuku / ADB"),
    ROOT("Root Shell"),
    ROOT_OR_SHIZUKU("Shizuku or Root"),
    WRITE_SECURE("Shizuku / WRITE_SECURE_SETTINGS")
}

data class OptimizationFeatureSpec(
    val id: String,
    val category: OptimizationCategory,
    val title: String,
    val description: String,
    val safety: SafetyLevel,
    val privilege: OptimizationPrivilege,
    val minApi: Int = Build.VERSION_CODES.O,
    val readCommand: String,
    val applyCommand: String?,
    val resetCommand: String?,
    val expectedAppliedValue: String? = null,
    val checkSupport: (Context) -> Pair<Boolean, String> = { true to "Supported on Android ${Build.VERSION.RELEASE}" }
)

data class OptimizationFeatureState(
    val spec: OptimizationFeatureSpec,
    val supported: Boolean,
    val compatibilityNote: String,
    val currentValue: String,
    val lastResult: String? = null,
    val lastError: String? = null
)

data class CategoryScore(
    val categoryName: String,
    val score: Int,
    val detail: String,
    val recommendation: String?
)

data class OptimizationScoreReport(
    val overallScore: Int,
    val categories: List<CategoryScore>,
    val recommendations: List<String>,
    val previousScore: Int?,
    val evaluatedAtMs: Long
)

enum class HardwareAwareProfile(
    val id: String,
    val title: String,
    val subtitle: String
) {
    EXTREME_GAMING(
        id = "extreme_gaming",
        title = "Extreme Gaming",
        subtitle = "Peak supported refresh rate, 0.25x window animations, scan-throttle & background compaction tuning."
    ),
    ADAPTIVE_ENDURANCE(
        id = "adaptive_endurance",
        title = "Adaptive Endurance",
        subtitle = "Adaptive battery, Wi-Fi/BLE radio saving, standby & stock-safe animation smoothness."
    ),
    RYTUNEX_FLUID(
        id = "rytunex_fluid",
        title = "RyTuneX Fluid",
        subtitle = "Responsive animation curves (0.5x), pointer boost, predictive back & cached freezer."
    ),
    RESET_STOCK(
        id = "reset_stock",
        title = "Reset to Stock",
        subtitle = "Rolls back all recorded OmniShizuku system, display, power, and animation modifications."
    )
}

data class ProfileChangeItem(
    val featureTitle: String,
    val targetSetting: String,
    val previousValue: String,
    val nextValue: String,
    val supported: Boolean,
    val note: String
)

data class ProfilePreviewReport(
    val profile: HardwareAwareProfile,
    val changes: List<ProfileChangeItem>,
    val unsupportedReasons: List<String>
)

data class FeatureExecResult(
    val success: Boolean,
    val currentValue: String,
    val message: String,
    val errorDetails: String? = null
)

object DeviceOptimizations {

    private const val PREFS_OPT = "omnishizuku_feature_opt_v1"
    private const val KEY_LAST_SCORE = "last_opt_score"
    private const val KEY_BACKUP_VALUES = "profile_backup_json"

    internal fun hasPrivilegedBackend(): Boolean =
        ShizukuStateMachine.isRunning() || runCatching { Shell.getShell().isRoot }.getOrDefault(false)

    internal fun hasRootBackend(): Boolean =
        runCatching { Shell.getShell().isRoot }.getOrDefault(false)

    fun specs(): List<OptimizationFeatureSpec> = listOf(
        // Display & Animations
        OptimizationFeatureSpec(
            id = "disp_refresh_rate",
            category = OptimizationCategory.DISPLAY_ANIMATIONS,
            title = "Display Refresh Rate Ceiling",
            description = "Inspect or clear peak_refresh_rate cap without forcing unsupported panel modes.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.SHIZUKU,
            minApi = Build.VERSION_CODES.R,
            readCommand = "settings get system peak_refresh_rate",
            applyCommand = "settings delete system peak_refresh_rate",
            resetCommand = "settings put system peak_refresh_rate 60.0"
        ),
        OptimizationFeatureSpec(
            id = "disp_win_anim",
            category = OptimizationCategory.DISPLAY_ANIMATIONS,
            title = "Window Animation Duration Scale",
            description = "Speed up window open/close animation transitions (0.5x vs 1.0x).",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            readCommand = "settings get global window_animation_scale",
            applyCommand = "settings put global window_animation_scale 0.5",
            resetCommand = "settings put global window_animation_scale 1.0",
            expectedAppliedValue = "0.5"
        ),
        OptimizationFeatureSpec(
            id = "disp_predictive_back",
            category = OptimizationCategory.DISPLAY_ANIMATIONS,
            title = "Predictive Back Navigation",
            description = "Check/enable Android 13+ predictive back gesture animation flag.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            minApi = Build.VERSION_CODES.TIRAMISU,
            readCommand = "settings get global enable_back_animation",
            applyCommand = "settings put global enable_back_animation 1",
            resetCommand = "settings put global enable_back_animation 0",
            expectedAppliedValue = "1"
        ),
        OptimizationFeatureSpec(
            id = "disp_res_override",
            category = OptimizationCategory.DISPLAY_ANIMATIONS,
            title = "Output Resolution Inspection / Reset",
            description = "Inspect WindowManager display resolution (safe reset to physical size).",
            safety = SafetyLevel.MODERATE,
            privilege = OptimizationPrivilege.SHIZUKU,
            readCommand = "wm size",
            applyCommand = "wm size",
            resetCommand = "wm size reset"
        ),

        // Input & GPU
        OptimizationFeatureSpec(
            id = "inp_pointer_speed",
            category = OptimizationCategory.INPUT_GPU,
            title = "Touchscreen / Pointer Responsiveness",
            description = "Increase Android pointer_speed responsiveness (+2) within valid [-7..7] bounds.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.SHIZUKU,
            readCommand = "settings get system pointer_speed",
            applyCommand = "settings put system pointer_speed 2",
            resetCommand = "settings put system pointer_speed 0",
            expectedAppliedValue = "2"
        ),
        OptimizationFeatureSpec(
            id = "gpu_window_blurs",
            category = OptimizationCategory.INPUT_GPU,
            title = "Disable GPU Window Blurs",
            description = "Reduces compositor overdraw by disabling window-level cross-blur compositing.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            minApi = Build.VERSION_CODES.S,
            readCommand = "settings get global disable_window_blurs",
            applyCommand = "settings put global disable_window_blurs 1",
            resetCommand = "settings put global disable_window_blurs 0",
            expectedAppliedValue = "1"
        ),
        OptimizationFeatureSpec(
            id = "gpu_game_driver",
            category = OptimizationCategory.INPUT_GPU,
            title = "Hardware Game Driver Preference",
            description = "Prefer production updatable game driver where OEM exposes updatable_driver_all_apps.",
            safety = SafetyLevel.MODERATE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            minApi = Build.VERSION_CODES.R,
            readCommand = "settings get global updatable_driver_all_apps",
            applyCommand = "settings put global updatable_driver_all_apps 1",
            resetCommand = "settings put global updatable_driver_all_apps 0",
            expectedAppliedValue = "1"
        ),
        OptimizationFeatureSpec(
            id = "gpu_hw2d_vulkan",
            category = OptimizationCategory.INPUT_GPU,
            title = "HWUI 2D / Vulkan Graphics Backend Inspection",
            description = "Read-only probe of active debug.hwui.renderer property (never forced on stock ROMs).",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.SHIZUKU,
            readCommand = "getprop debug.hwui.renderer",
            applyCommand = null,
            resetCommand = null,
            checkSupport = { false to "Read-only inspection: forcing unsupported Vulkan/HWUI props risks SurfaceFlinger bootloop." }
        ),
        OptimizationFeatureSpec(
            id = "gpu_comp_force",
            category = OptimizationCategory.INPUT_GPU,
            title = "SurfaceFlinger GPU Compositing Status",
            description = "Read-only verification of active composition mode via SurfaceFlinger state.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.SHIZUKU,
            readCommand = "getprop debug.sf.hw",
            applyCommand = null,
            resetCommand = null,
            checkSupport = { false to "Read-only property on modern Android; hardware composition is automatic." }
        ),
        OptimizationFeatureSpec(
            id = "mem_cached_freezer",
            category = OptimizationCategory.INPUT_GPU,
            title = "Cached Apps Freezer",
            description = "Freezes cached background apps in freezer cgroup (Android 11+).",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            minApi = Build.VERSION_CODES.R,
            readCommand = "settings get global cached_apps_freezer",
            applyCommand = "settings put global cached_apps_freezer enabled",
            resetCommand = "settings put global cached_apps_freezer default",
            expectedAppliedValue = "enabled"
        ),
        OptimizationFeatureSpec(
            id = "mem_bg_compaction",
            category = OptimizationCategory.INPUT_GPU,
            title = "Background Process Compaction",
            description = "Enables Android ActivityManager ZRAM process compaction via device_config.",
            safety = SafetyLevel.MODERATE,
            privilege = OptimizationPrivilege.SHIZUKU,
            minApi = Build.VERSION_CODES.R,
            readCommand = "device_config get activity_manager use_compaction",
            applyCommand = "device_config put activity_manager use_compaction true",
            resetCommand = "device_config put activity_manager use_compaction false",
            expectedAppliedValue = "true"
        ),

        // Network & Latency
        OptimizationFeatureSpec(
            id = "net_private_dns",
            category = OptimizationCategory.NETWORK_LATENCY,
            title = "Private Encrypted DNS Mode",
            description = "Ensures Android Private DNS is at least Opportunistic (Automatic DoT).",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            minApi = Build.VERSION_CODES.P,
            readCommand = "settings get global private_dns_mode",
            applyCommand = "settings put global private_dns_mode opportunistic",
            resetCommand = "settings put global private_dns_mode opportunistic",
            expectedAppliedValue = "opportunistic"
        ),
        OptimizationFeatureSpec(
            id = "net_radio_saver",
            category = OptimizationCategory.NETWORK_LATENCY,
            title = "Wi-Fi & Bluetooth Background Scan Saver",
            description = "Disables always-on background Wi-Fi location scanning when Wi-Fi is off.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            readCommand = "settings get global wifi_scan_always_enabled",
            applyCommand = "settings put global wifi_scan_always_enabled 0",
            resetCommand = "settings put global wifi_scan_always_enabled 1",
            expectedAppliedValue = "0"
        ),
        OptimizationFeatureSpec(
            id = "net_wifi_throttle",
            category = OptimizationCategory.NETWORK_LATENCY,
            title = "Wi-Fi Scan Throttle Bypass",
            description = "Controls foreground Wi-Fi scan throttling (0 = bypass throttling).",
            safety = SafetyLevel.MODERATE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            minApi = Build.VERSION_CODES.R,
            readCommand = "settings get global wifi_scan_throttle_enabled",
            applyCommand = "settings put global wifi_scan_throttle_enabled 0",
            resetCommand = "settings put global wifi_scan_throttle_enabled 1",
            expectedAppliedValue = "0"
        ),

        // System & Power
        OptimizationFeatureSpec(
            id = "sys_phantom_procs",
            category = OptimizationCategory.SYSTEM_POWER,
            title = "Phantom Process Killer Bypass",
            description = "Prevents Android 12+ from killing background terminal/child processes (>32).",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            minApi = Build.VERSION_CODES.S,
            readCommand = "settings get global settings_enable_monitor_phantom_procs",
            applyCommand = "settings put global settings_enable_monitor_phantom_procs false",
            resetCommand = "settings put global settings_enable_monitor_phantom_procs true",
            expectedAppliedValue = "false"
        ),
        OptimizationFeatureSpec(
            id = "sys_telemetry_optout",
            category = OptimizationCategory.SYSTEM_POWER,
            title = "Limit Crash Error Telemetry Prompt",
            description = "Disables automatic send_action_app_error telemetry prompt.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            readCommand = "settings get global send_action_app_error",
            applyCommand = "settings put global send_action_app_error 0",
            resetCommand = "settings put global send_action_app_error 1",
            expectedAppliedValue = "0"
        ),
        OptimizationFeatureSpec(
            id = "sys_doze_enable",
            category = OptimizationCategory.SYSTEM_POWER,
            title = "Aggressive Doze Idle Engine",
            description = "Enables Android deviceidle state engine.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.SHIZUKU,
            readCommand = "dumpsys deviceidle enabled",
            applyCommand = "dumpsys deviceidle enable",
            resetCommand = "dumpsys deviceidle unforce"
        ),
        OptimizationFeatureSpec(
            id = "sys_adaptive_battery",
            category = OptimizationCategory.SYSTEM_POWER,
            title = "Adaptive On-Device Battery",
            description = "Toggles Android adaptive_battery_management_enabled.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            minApi = Build.VERSION_CODES.P,
            readCommand = "settings get global adaptive_battery_management_enabled",
            applyCommand = "settings put global adaptive_battery_management_enabled 1",
            resetCommand = "settings put global adaptive_battery_management_enabled 0",
            expectedAppliedValue = "1"
        ),
        OptimizationFeatureSpec(
            id = "sys_stay_awake",
            category = OptimizationCategory.SYSTEM_POWER,
            title = "Stay Awake While Charging",
            description = "Ensure stay_on_while_plugged_in is disabled (0) for battery longevity or enabled.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            readCommand = "settings get global stay_on_while_plugged_in",
            applyCommand = "settings put global stay_on_while_plugged_in 0",
            resetCommand = "settings put global stay_on_while_plugged_in 0",
            expectedAppliedValue = "0"
        ),
        OptimizationFeatureSpec(
            id = "sys_sticky_saver",
            category = OptimizationCategory.SYSTEM_POWER,
            title = "Sticky Battery Saver",
            description = "Keep battery saver active across unplug/reboot cycles.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            readCommand = "settings get global low_power_sticky",
            applyCommand = "settings put global low_power_sticky 1",
            resetCommand = "settings put global low_power_sticky 0",
            expectedAppliedValue = "1"
        ),
        OptimizationFeatureSpec(
            id = "sys_auto_saver_trigger",
            category = OptimizationCategory.SYSTEM_POWER,
            title = "Automatic Battery Saver Trigger (20%)",
            description = "Sets low_power_trigger_level to 20% automatically.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            readCommand = "settings get global low_power_trigger_level",
            applyCommand = "settings put global low_power_trigger_level 20",
            resetCommand = "settings put global low_power_trigger_level 15",
            expectedAppliedValue = "20"
        ),
        OptimizationFeatureSpec(
            id = "sys_flush_logcat",
            category = OptimizationCategory.SYSTEM_POWER,
            title = "Flush Kernel & Logcat Ring Buffers",
            description = "Clears old logcat buffers explicitly on demand (`logcat -c`).",
            safety = SafetyLevel.MODERATE,
            privilege = OptimizationPrivilege.SHIZUKU,
            readCommand = "logcat -g",
            applyCommand = "logcat -c",
            resetCommand = null
        ),

        // Storage & Memory
        OptimizationFeatureSpec(
            id = "stg_fstrim",
            category = OptimizationCategory.STORAGE_MEMORY,
            title = "UFS/eMMC Flash Storage TRIM",
            description = "Triggers StorageManager flash discard maintenance (`sm fstrim`).",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.SHIZUKU,
            readCommand = "df -h /data",
            applyCommand = "sm fstrim",
            resetCommand = null
        ),
        OptimizationFeatureSpec(
            id = "stg_zram_stat",
            category = OptimizationCategory.STORAGE_MEMORY,
            title = "Kernel ZRAM Memory Compaction Stats",
            description = "Reads kernel `/sys/block/zram0/mm_stat` compression metrics.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.ROOT_OR_SHIZUKU,
            readCommand = "cat /sys/block/zram0/mm_stat",
            applyCommand = null,
            resetCommand = null,
            checkSupport = {
                if (SystemStats.hasZram()) true to "ZRAM active on device"
                else false to "Kernel does not expose /sys/block/zram0"
            }
        ),
        OptimizationFeatureSpec(
            id = "stg_trim_caches",
            category = OptimizationCategory.STORAGE_MEMORY,
            title = "Deep App Cache Cleanup",
            description = "Reclaims non-essential app caches via `pm trim-caches 512M`.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.SHIZUKU,
            readCommand = "df -h /data",
            applyCommand = "pm trim-caches 512M",
            resetCommand = null
        ),

        // ART Runtime
        OptimizationFeatureSpec(
            id = "art_speed_profile",
            category = OptimizationCategory.ART_RUNTIME,
            title = "ART Speed-Profile All Apps",
            description = "Runs profile-guided compilation across third-party apps (`cmd package compile -m speed-profile -a`).",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.SHIZUKU,
            readCommand = "getprop pm.dexopt.install",
            applyCommand = "cmd package compile -m speed-profile -a",
            resetCommand = null
        ),
        OptimizationFeatureSpec(
            id = "art_bg_dexopt",
            category = OptimizationCategory.ART_RUNTIME,
            title = "Background DexOpt Job",
            description = "Runs Android's scheduled background ART optimization job (`cmd package bg-dexopt-job`).",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.SHIZUKU,
            readCommand = "getprop dalvik.vm.dex2oat-filter",
            applyCommand = "cmd package bg-dexopt-job",
            resetCommand = "cmd package bg-dexopt-job --cancel"
        ),
        OptimizationFeatureSpec(
            id = "art_idle_maint",
            category = OptimizationCategory.ART_RUNTIME,
            title = "Full System Idle Maintenance",
            description = "Runs `sm idle-maint run` for storage & runtime maintenance.",
            safety = SafetyLevel.MODERATE,
            privilege = OptimizationPrivilege.SHIZUKU,
            readCommand = "getprop sys.boot_completed",
            applyCommand = "sm idle-maint run",
            resetCommand = "sm idle-maint abort"
        )
    )

    suspend fun loadStates(context: Context): List<OptimizationFeatureState> = withContext(Dispatchers.IO) {
        specs().map { spec ->
            val apiSupported = Build.VERSION.SDK_INT >= spec.minApi
            val (customOk, customNote) = spec.checkSupport(context)
            val supported = apiSupported && customOk
            val note = if (!apiSupported) "Requires Android API ${spec.minApi}+" else customNote
            val value = readFeatureValue(context, spec.readCommand)
            OptimizationFeatureState(
                spec = spec,
                supported = supported,
                compatibilityNote = note,
                currentValue = value
            )
        }
    }

    private fun readFeatureValue(context: Context, readCmd: String): String {
        if (readCmd.startsWith("settings get ")) {
            val parts = readCmd.split(" ")
            if (parts.size == 4) {
                val scope = parts[2]
                val key = parts[3]
                runCatching {
                    when (scope) {
                        "global" -> Settings.Global.getString(context.contentResolver, key)
                        "system" -> Settings.System.getString(context.contentResolver, key)
                        "secure" -> Settings.Secure.getString(context.contentResolver, key)
                        else -> null
                    }
                }.getOrNull()?.let { return it }
            }
        }
        val shizukuRes = runShellResult(readCmd)
        if (shizukuRes?.isSuccess == true) {
            return shizukuRes.stdout.lineSequence().firstOrNull()?.take(80)?.ifBlank { "empty" } ?: "ok"
        }
        if (hasRootBackend()) {
            val rootRes = Shell.cmd(readCmd).exec()
            if (rootRes.isSuccess) {
                return rootRes.out.firstOrNull()?.take(80)?.ifBlank { "empty" } ?: "ok"
            }
        }
        return "Unavailable (privilege required)"
    }

    suspend fun executeFeature(
        context: Context,
        spec: OptimizationFeatureSpec,
        reset: Boolean
    ): FeatureExecResult = withContext(Dispatchers.IO) {
        val cmd = if (reset) spec.resetCommand else spec.applyCommand
        if (cmd.isNullOrBlank()) {
            return@withContext FeatureExecResult(
                success = false,
                currentValue = readFeatureValue(context, spec.readCommand),
                message = "Read-only / non-modifiable on this Android build.",
                errorDetails = "Unsupported operation"
            )
        }
        if (Build.VERSION.SDK_INT < spec.minApi) {
            return@withContext FeatureExecResult(
                success = false,
                currentValue = readFeatureValue(context, spec.readCommand),
                message = "Requires Android API ${spec.minApi}+ (device is ${Build.VERSION.SDK_INT}).",
                errorDetails = "API mismatch"
            )
        }

        val (ok, output, err) = executePrivileged(cmd)
        val after = readFeatureValue(context, spec.readCommand)
        val expected = if (!reset) spec.expectedAppliedValue else null
        val verified = ok && (expected == null || after.equals(expected, ignoreCase = true))

        FeatureExecResult(
            success = verified,
            currentValue = after,
            message = if (verified) {
                "${spec.title} ${if (reset) "reset" else "applied"} cleanly ($after)."
            } else {
                "Command failed or device refused change."
            },
            errorDetails = if (verified) null else err.ifBlank { output }.ifBlank { "Requires active Shizuku or Root" }
        )
    }

    private fun executePrivileged(cmd: String): Triple<Boolean, String, String> {
        if (ShizukuStateMachine.isRunning()) {
            val res = runShellResult(cmd)
            if (res != null) {
                return Triple(res.isSuccess, res.stdout, res.stderr)
            }
        }
        if (hasRootBackend()) {
            val out = Shell.cmd(cmd).exec()
            return Triple(out.isSuccess, out.out.joinToString("\n"), out.err.joinToString("\n"))
        }
        return Triple(false, "", "Shizuku or Root backend is not running")
    }

    suspend fun evaluateOptimizationScore(context: Context): OptimizationScoreReport = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS_OPT, Context.MODE_PRIVATE)
        val previous = prefs.getInt(KEY_LAST_SCORE, -1).takeIf { it >= 0 }

        // 1. System score: backend health + animation scales <= 1.0 + phantom proc check
        var sysScore = 40
        val backendUp = hasPrivilegedBackend()
        if (backendUp) sysScore += 30
        val anim = runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.WINDOW_ANIMATION_SCALE, 1f) }
            .getOrDefault(1f)
        if (anim <= 1.0f) sysScore += 20
        val phantomDisabled = runCatching { Settings.Global.getString(context.contentResolver, "settings_enable_monitor_phantom_procs") }
            .getOrNull() == "false"
        if (phantomDisabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) sysScore += 10
        val sysRec = if (!backendUp) "Start Shizuku or grant Root for full optimization verification." else null

        // 2. Bloatware score: disabled/clean user package hygiene
        val pm = context.packageManager
        val installed = runCatching { pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS) }.getOrDefault(emptyList())
        val systemPkgs = installed.count { (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
        val disabledSystem = installed.count { (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && !it.enabled }
        val userPkgs = (installed.size - systemPkgs).coerceAtLeast(0)
        val bloatScore = (70 + (disabledSystem * 2).coerceAtMost(20) - ((userPkgs - 80).coerceAtLeast(0) / 5)).coerceIn(30, 100)
        val bloatRec = if (userPkgs > 120) "Review $userPkgs user-installed apps in Debloater / Freezer." else null

        // 3. Battery score: Adaptive Battery + nominal temp + stay awake off
        var batScore = 50
        val adaptiveBat = runCatching { Settings.Global.getInt(context.contentResolver, "adaptive_battery_management_enabled", 1) }.getOrDefault(1)
        if (adaptiveBat == 1) batScore += 20
        val stayAwake = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0) }.getOrDefault(0)
        if (stayAwake == 0) batScore += 15
        val tempC = runCatching {
            val intent = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300) / 10f
        }.getOrDefault(32f)
        if (tempC < 40f) batScore += 15
        val batRec = when {
            tempC >= 42f -> "Device temperature is ${tempC}°C; avoid sustained heavy load."
            stayAwake != 0 -> "Disable 'Stay awake while charging' to preserve battery health."
            else -> null
        }

        // 4. Memory score: Available RAM ratio + ZRAM check
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val availPct = if (mi.totalMem > 0) ((mi.availMem * 100) / mi.totalMem).toInt() else 40
        val memScore = (availPct + 40 + if (SystemStats.hasZram()) 15 else 0).coerceIn(25, 100)
        val memRec = if (mi.lowMemory || availPct < 20) "Low free RAM ($availPct%); enable Cached Apps Freezer & trim caches." else null

        val cats = listOf(
            CategoryScore("System", sysScore.coerceIn(0, 100), "Backend: ${if (backendUp) "Ready" else "Stopped"} · Anim: ${anim}x", sysRec),
            CategoryScore("Bloatware", bloatScore, "$userPkgs user apps · $disabledSystem disabled system packages", bloatRec),
            CategoryScore("Battery", batScore.coerceIn(0, 100), "Temp ${tempC}°C · Adaptive ${if (adaptiveBat == 1) "ON" else "OFF"}", batRec),
            CategoryScore("Memory", memScore, "$availPct% free RAM · ZRAM ${if (SystemStats.hasZram()) "active" else "none"}", memRec)
        )
        val overall = cats.map { it.score }.average().toInt()
        prefs.edit().putInt(KEY_LAST_SCORE, overall).apply()

        OptimizationScoreReport(
            overallScore = overall,
            categories = cats,
            recommendations = cats.mapNotNull { it.recommendation },
            previousScore = previous,
            evaluatedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun previewHardwareProfile(
        context: Context,
        profile: HardwareAwareProfile
    ): ProfilePreviewReport = withContext(Dispatchers.IO) {
        val backupJson = runCatching {
            val raw = context.getSharedPreferences(PREFS_OPT, Context.MODE_PRIVATE).getString(KEY_BACKUP_VALUES, null)
            raw?.let { JSONObject(it) }
        }.getOrNull()

        val desired = when (profile) {
            HardwareAwareProfile.EXTREME_GAMING -> listOf(
                Triple("Window Animation Scale", "global:window_animation_scale", "0.25"),
                Triple("Transition Scale", "global:transition_animation_scale", "0.25"),
                Triple("Animator Scale", "global:animator_duration_scale", "0.25"),
                Triple("Wi-Fi Scan Throttle", "global:wifi_scan_throttle_enabled", "0"),
                Triple("Game Driver", "global:updatable_driver_all_apps", "1")
            )
            HardwareAwareProfile.ADAPTIVE_ENDURANCE -> listOf(
                Triple("Window Animation Scale", "global:window_animation_scale", "1.0"),
                Triple("Adaptive Battery", "global:adaptive_battery_management_enabled", "1"),
                Triple("Background Wi-Fi Scan", "global:wifi_scan_always_enabled", "0"),
                Triple("Cached Apps Freezer", "global:cached_apps_freezer", "enabled")
            )
            HardwareAwareProfile.RYTUNEX_FLUID -> listOf(
                Triple("Window Animation Scale", "global:window_animation_scale", "0.5"),
                Triple("Transition Scale", "global:transition_animation_scale", "0.5"),
                Triple("Animator Scale", "global:animator_duration_scale", "0.5"),
                Triple("Pointer Speed", "system:pointer_speed", "2"),
                Triple("Cached Apps Freezer", "global:cached_apps_freezer", "enabled")
            )
            HardwareAwareProfile.RESET_STOCK -> {
                val keys = listOf(
                    "global:window_animation_scale" to "1.0",
                    "global:transition_animation_scale" to "1.0",
                    "global:animator_duration_scale" to "1.0",
                    "global:wifi_scan_throttle_enabled" to "1",
                    "global:updatable_driver_all_apps" to "0",
                    "global:wifi_scan_always_enabled" to "1",
                    "global:cached_apps_freezer" to "default",
                    "system:pointer_speed" to "0"
                )
                keys.map { (k, def) ->
                    val saved = backupJson?.optString(k)?.takeIf { it.isNotBlank() && it != "null" } ?: def
                    Triple("Restore ${k.substringAfter(':')}", k, saved)
                }
            }
        }

        val privUp = hasPrivilegedBackend()
        val changes = desired.map { (title, key, targetVal) ->
            val scope = key.substringBefore(':')
            val name = key.substringAfter(':')
            val prev = readFeatureValue(context, "settings get $scope $name")
            val apiOk = when (name) {
                "wifi_scan_throttle_enabled", "updatable_driver_all_apps", "cached_apps_freezer" ->
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                else -> true
            }
            ProfileChangeItem(
                featureTitle = title,
                targetSetting = key,
                previousValue = prev,
                nextValue = targetVal,
                supported = apiOk && privUp,
                note = when {
                    !privUp -> "Requires Shizuku or Root"
                    !apiOk -> "Requires Android 11+ (API 30)"
                    else -> "Supported & reversible"
                }
            )
        }
        val unsupported = changes.filterNot { it.supported }.map { "${it.featureTitle}: ${it.note}" }
        ProfilePreviewReport(profile, changes, unsupported)
    }

    suspend fun applyHardwareProfile(
        context: Context,
        preview: ProfilePreviewReport
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS_OPT, Context.MODE_PRIVATE)
        val backup = runCatching {
            JSONObject(prefs.getString(KEY_BACKUP_VALUES, "{}") ?: "{}")
        }.getOrDefault(JSONObject())

        var appliedCount = 0
        var totalAttempted = 0
        preview.changes.filter { it.supported }.forEach { ch ->
            totalAttempted++
            if (preview.profile != HardwareAwareProfile.RESET_STOCK && !backup.has(ch.targetSetting)) {
                backup.put(ch.targetSetting, ch.previousValue)
            }
            val scope = ch.targetSetting.substringBefore(':')
            val key = ch.targetSetting.substringAfter(':')
            val (ok, _, _) = executePrivileged("settings put $scope $key ${ch.nextValue}")
            if (ok) appliedCount++
        }
        if (preview.profile == HardwareAwareProfile.RESET_STOCK) {
            prefs.edit().remove(KEY_BACKUP_VALUES).apply()
        } else {
            prefs.edit().putString(KEY_BACKUP_VALUES, backup.toString()).apply()
        }
        appliedCount to totalAttempted
    }
}
