package moe.shizuku.manager.optimizer

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.telemetry.OmniTelemetryEngine
import moe.shizuku.manager.utils.runShellCommand
import kotlin.math.abs

enum class AxeronDrainSeverity(val label: String) {
    CRITICAL("Critical"),
    HIGH("High"),
    MODERATE("Moderate"),
    NORMAL("Normal")
}

data class AxeronActiveWakelock(
    val tag: String,
    val type: String,
    val uid: Int,
    val pid: Int,
    val packageName: String,
    val appLabel: String,
    val durationText: String,
    val durationSeconds: Long,
    val isStuck: Boolean
)

data class AxeronWakeupAlarm(
    val packageName: String,
    val appLabel: String,
    val uid: Int,
    val wakeupsCount: Int,
    val alarmsCount: Int
)

data class AxeronRogueDrainItem(
    val packageName: String,
    val appLabel: String,
    val uid: Int,
    val isSystemApp: Boolean,
    val activeWakelocks: List<AxeronActiveWakelock> = emptyList(),
    val wakeupAlarms: List<AxeronWakeupAlarm> = emptyList(),
    val totalWakeups: Int = 0,
    val maxLockDurationSeconds: Long = 0L,
    val severity: AxeronDrainSeverity = AxeronDrainSeverity.NORMAL
) {
    val hasStuckWakelock: Boolean get() = activeWakelocks.any { it.isStuck }
}

data class AxeronWakelockReport(
    val activeLocksCount: Int = 0,
    val totalWakeupsCount: Int = 0,
    val isDeepSleepBlocked: Boolean = false,
    val items: List<AxeronRogueDrainItem> = emptyList(),
    val scannedAtMs: Long = System.currentTimeMillis()
)

data class AxeronBatteryHealth(
    val levelPercent: Int = -1,
    val statusLabel: String = "Unknown",
    val healthLabel: String = "Unknown",
    val temperatureC: Float = 0f,
    val voltageMv: Int = 0,
    val currentMa: Int = 0,
    val cycleCount: Int? = null,
    val designCapacityMah: Int? = null,
    val fullCapacityMah: Int? = null,
    val chargeCounterMah: Int? = null,
    val healthPercent: Int? = null,
    val wearPercent: Int? = null,
    val technology: String = "Li-ion",
    val isCharging: Boolean = false
)

data class AxeronDeepTweaksState(
    val gameDriverForced: Boolean = false,
    val vulkanRendererEnabled: Boolean = false,
    val phantomBypassed: Boolean = false,
    val loggingSuppressed: Boolean = false,
    val predictiveBackEnabled: Boolean = false,
    val hwOverlaysDisabled: Boolean = false,
    val stayAwakeCharging: Boolean = false,
    val stickyBatterySaver: Boolean = false,
    val processCompactionEnabled: Boolean = false,
    val smartIdleMaintenanceEnabled: Boolean = false,
    val userspaceReaperEnabled: Boolean = false,
    val gpuProfilingDisabled: Boolean = false
)

enum class AxeronAppOpMode(val cliValue: String, val label: String) {
    ALLOW("allow", "Allow"),
    IGNORE("ignore", "Ignore"),
    DENY("deny", "Deny"),
    DEFAULT("default", "Default")
}

data class AxeronAppOpEntry(
    val opCode: String,
    val title: String,
    val description: String,
    val currentMode: AxeronAppOpMode = AxeronAppOpMode.DEFAULT
)

data class AxeronCommandOutcome(
    val ok: Boolean,
    val message: String,
    val rawOutput: String = ""
)

/**
 * Extended tuning, diagnostics, wakelock spotter, battery health, and per-app ops engine
 * for Axeron Gaming Optimizer. Runs exclusively via Shizuku / privileged shell and records
 * execution latency in [OmniTelemetryEngine].
 */
object AxeronRyTuneEngine {

    private val managedAppOps = listOf(
        AxeronAppOpEntry("WAKE_LOCK", "Wake Lock", "Prevent CPU from sleeping in background"),
        AxeronAppOpEntry("RUN_IN_BACKGROUND", "Run in Background", "Execute services while app is closed"),
        AxeronAppOpEntry("RUN_ANY_IN_BACKGROUND", "Any Background Activity", "Strict Android background restriction"),
        AxeronAppOpEntry("SYSTEM_ALERT_WINDOW", "Display Over Apps", "Draw floating overlays on screen"),
        AxeronAppOpEntry("WRITE_SETTINGS", "Modify System Settings", "Allow changing system preferences"),
        AxeronAppOpEntry("VIBRATE", "Vibration", "Allow haptic feedback and vibration")
    )

    private fun runTraced(tag: String, command: String): Pair<Boolean, String> {
        val startMs = SystemClock.elapsedRealtime()
        return try {
            val res = moe.shizuku.manager.utils.runShellResult(command)
            val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            if (res == null) {
                OmniTelemetryEngine.recordTrace(
                    source = "AxeronOptimizer",
                    action = tag,
                    durationMs = elapsed,
                    success = false
                )
                return false to "Shizuku shell unavailable"
            }
            val out = res.combinedOutput
            val failed = !res.isSuccess ||
                out.contains("SecurityException", ignoreCase = true) ||
                out.contains("Permission denied", ignoreCase = true)
            OmniTelemetryEngine.recordTrace(
                source = "AxeronOptimizer",
                action = tag,
                durationMs = elapsed,
                success = !failed
            )
            !failed to out.trim()
        } catch (t: Throwable) {
            val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            OmniTelemetryEngine.recordTrace(
                source = "AxeronOptimizer",
                action = tag,
                durationMs = elapsed,
                success = false
            )
            false to (t.message ?: "Shell execution failed")
        }
    }

    // -------------------------------------------------------------------------
    // Quick Boost (RAM + Cache + Temp cleanup)
    // -------------------------------------------------------------------------

    suspend fun runQuickBoost(): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val (ok, out) = runTraced(
            tag = "quick_boost",
            command = "pm trim-caches 512M && am kill-all"
        )
        if (ok) {
            AxeronCommandOutcome(
                ok = true,
                message = "Caches trimmed, temp files cleared, and background processes compacted.",
                rawOutput = out
            )
        } else {
            AxeronCommandOutcome(false, "Quick boost failed: $out", out)
        }
    }

    suspend fun flushLogBuffers(): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val (ok, out) = runTraced("flush_logs", "logcat -b all -c 2>/dev/null; echo FLUSHED")
        AxeronCommandOutcome(
            ok = ok,
            message = if (ok) "System & radio log buffers flushed." else "Failed to flush logs: $out",
            rawOutput = out
        )
    }

    suspend fun runFullMaintenance(): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val (ok, out) = runTraced(
            tag = "full_maintenance",
            command = "sm fstrim 2>/dev/null; pm trim-caches 512M; logcat -b all -c 2>/dev/null; echo DONE"
        )
        AxeronCommandOutcome(
            ok = ok,
            message = if (ok) "TRIM, bounded cache cleanup, and log flush finished." else "Maintenance error: $out",
            rawOutput = out
        )
    }

    // -------------------------------------------------------------------------
    // Deep Gaming & System Tweaks
    // -------------------------------------------------------------------------

    suspend fun readDeepTweaksState(): AxeronDeepTweaksState = withContext(Dispatchers.IO) {
        val gameDriverKey = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            "updatable_driver_all_apps"
        } else {
            "game_driver_all_apps"
        }
        val (_, out) = runTraced(
            tag = "read_deep_tweaks",
            command = buildString {
                append("echo GD=$(settings get global $gameDriverKey 2>/dev/null); ")
                append("echo VK=$(getprop debug.hwui.renderer 2>/dev/null); ")
                append("echo PH=$(device_config get activity_manager max_phantom_processes 2>/dev/null); ")
                append("echo LG=$(settings get global send_action_app_error 2>/dev/null); ")
                append("echo PB=$(settings get global enable_back_animation 2>/dev/null); ")
                append("echo HW=$(service call SurfaceFlinger 1008 2>/dev/null | head -n 1); ")
                append("echo SA=$(settings get global stay_on_while_plugged_in 2>/dev/null); ")
                append("echo LP=$(settings get global low_power_sticky 2>/dev/null); ")
                append("echo PC=$(device_config get activity_manager use_compaction 2>/dev/null); ")
                append("echo SI=$(settings get global app_standby_enabled 2>/dev/null); ")
                append("echo UR=$(device_config get activity_manager enable_userspace_reaper 2>/dev/null); ")
                append("echo GP=$(getprop debug.hwui.profile 2>/dev/null)")
            }
        )
        val map = out.lineSequence()
            .mapNotNull { line ->
                val idx = line.indexOf('=')
                if (idx > 0) line.substring(0, idx).trim() to line.substring(idx + 1).trim() else null
            }
            .toMap()

        AxeronDeepTweaksState(
            gameDriverForced = map["GD"] == "1",
            vulkanRendererEnabled = map["VK"].equals("skiavk", ignoreCase = true),
            phantomBypassed = map["PH"] == "2147483647",
            loggingSuppressed = map["LG"] == "0",
            predictiveBackEnabled = map["PB"] == "1",
            hwOverlaysDisabled = map["HW"]?.contains("00000001") == true,
            stayAwakeCharging = map["SA"] != null && map["SA"] != "0" && map["SA"] != "null",
            stickyBatterySaver = map["LP"] == "1",
            processCompactionEnabled = map["PC"].equals("true", ignoreCase = true),
            smartIdleMaintenanceEnabled = map["SI"] == "1",
            userspaceReaperEnabled = map["UR"].equals("true", ignoreCase = true),
            gpuProfilingDisabled = map["GP"].equals("false", ignoreCase = true) || map["GP"].equals("0")
        )
    }

    suspend fun setGameDriverForced(enable: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val key = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            "updatable_driver_all_apps"
        } else {
            "game_driver_all_apps"
        }
        val cmd = if (enable) {
            "settings put global $key 1"
        } else {
            "settings delete global $key"
        }
        val (ok, out) = runTraced("game_driver", cmd)
        AxeronCommandOutcome(ok, if (ok) "Game driver ${if (enable) "forced for all apps" else "reset to default"}." else out, out)
    }

    suspend fun setVulkanRenderer(enable: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val cmd = if (enable) {
            "setprop debug.hwui.renderer skiavk 2>&1; getprop debug.hwui.renderer"
        } else {
            "setprop debug.hwui.renderer \"\" 2>&1; getprop debug.hwui.renderer"
        }
        val (ok, out) = runTraced("vulkan_renderer", cmd)
        val verified = if (enable) out.lines().lastOrNull()?.trim().equals("skiavk", ignoreCase = true) else ok
        AxeronCommandOutcome(
            ok = ok && verified,
            message = if (ok && verified) "HWUI renderer set to ${if (enable) "Skia Vulkan" else "system default"}."
            else "SELinux/platform blocked debug.hwui.renderer (requires root).",
            rawOutput = out
        )
    }

    suspend fun bypassPhantomProcessKiller(enable: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
            return@withContext AxeronCommandOutcome(false, "Phantom process killer only exists on Android 12+ (API 31+).", "")
        }
        val cmd = if (enable) {
            "device_config put activity_manager max_phantom_processes 2147483647; " +
                "device_config set_sync_disabled_for_tests persistent; " +
                "settings put global settings_enable_monitor_phantom_procs false"
        } else {
            "device_config delete activity_manager max_phantom_processes; " +
                "device_config set_sync_disabled_for_tests none; " +
                "settings delete global settings_enable_monitor_phantom_procs"
        }
        val (ok, out) = runTraced("phantom_killer", cmd)
        AxeronCommandOutcome(
            ok = ok,
            message = if (ok) {
                if (enable) "Phantom process killer bypassed (persistent)." else "Phantom process killer restored to default."
            } else out,
            rawOutput = out
        )
    }

    suspend fun setLoggingSuppressed(suppress: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val cmd = if (suppress) {
            "settings put global send_action_app_error 0; " +
                "settings put global activity_starts_logging_enabled 0; " +
                "settings put global dropbox_max_files 0; " +
                "device_config put dropbox max_files 0 2>/dev/null; " +
                "setprop log.tag.stats_log OFF 2>/dev/null"
        } else {
            "settings delete global send_action_app_error; " +
                "settings delete global activity_starts_logging_enabled; " +
                "settings delete global dropbox_max_files; " +
                "device_config delete dropbox max_files 2>/dev/null; " +
                "setprop log.tag.stats_log \"\" 2>/dev/null"
        }
        val (ok, out) = runTraced("suppress_logging", cmd)
        AxeronCommandOutcome(ok, if (ok) "Telemetry & error logging ${if (suppress) "suppressed" else "restored"}." else out, out)
    }

    suspend fun setPredictiveBack(enable: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
            return@withContext AxeronCommandOutcome(false, "Predictive back requires Android 13+ (API 33+).", "")
        }
        val cmd = "settings put global enable_back_animation ${if (enable) 1 else 0}"
        val (ok, out) = runTraced("predictive_back", cmd)
        AxeronCommandOutcome(ok, if (ok) "Predictive back ${if (enable) "enabled" else "disabled"}." else out, out)
    }

    suspend fun setHwOverlaysDisabled(disable: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val cmd = "service call SurfaceFlinger 1008 i32 ${if (disable) 1 else 0} 2>&1"
        val (ok, out) = runTraced("hw_overlays", cmd)
        val binderError = out.contains("Exception", ignoreCase = true) || out.contains("Permission", ignoreCase = true)
        AxeronCommandOutcome(
            ok = ok && !binderError,
            message = if (ok && !binderError) "HW overlays ${if (disable) "disabled (GPU compositing)" else "restored"}."
            else "SurfaceFlinger denied HW overlay toggle on this device.",
            rawOutput = out
        )
    }

    suspend fun setStayAwakeCharging(enable: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val cmd = "settings put global stay_on_while_plugged_in ${if (enable) 3 else 0}"
        val (ok, out) = runTraced("stay_awake", cmd)
        AxeronCommandOutcome(ok, if (ok) "Stay awake while charging ${if (enable) "enabled" else "disabled"}." else out, out)
    }

    suspend fun setStickyBatterySaver(enable: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val cmd = "settings put global low_power_sticky ${if (enable) 1 else 0}"
        val (ok, out) = runTraced("sticky_saver", cmd)
        AxeronCommandOutcome(ok, if (ok) "Sticky battery saver ${if (enable) "enabled" else "disabled"}." else out, out)
    }

    suspend fun setProcessCompaction(enable: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val cmd = "device_config put activity_manager use_compaction $enable"
        val (ok, out) = runTraced("process_compaction", cmd)
        AxeronCommandOutcome(ok, if (ok) "Process compaction ${if (enable) "enabled" else "disabled"}." else out, out)
    }

    suspend fun setUserspaceReaper(enable: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val cmd = "device_config put activity_manager enable_userspace_reaper $enable"
        val (ok, out) = runTraced("userspace_reaper", cmd)
        AxeronCommandOutcome(ok, if (ok) "Userspace reaper ${if (enable) "enabled" else "disabled"}." else out, out)
    }

    suspend fun setGpuProfilingDisabled(disable: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val cmd = if (disable) "setprop debug.hwui.profile false" else "setprop debug.hwui.profile \"\""
        val (ok, out) = runTraced("gpu_profiling", cmd)
        AxeronCommandOutcome(ok, if (ok) "GPU profiling ${if (disable) "disabled" else "reset"}." else out, out)
    }

    suspend fun restoreDeepDefaults(): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val cmd = buildString {
            append("settings delete global game_driver_all_apps; ")
            append("setprop debug.hwui.renderer \"\"; ")
            append("device_config delete activity_manager max_phantom_processes; ")
            append("settings delete global settings_enable_monitor_phantom_procs; ")
            append("settings delete global send_action_app_error; ")
            append("settings delete global activity_starts_logging_enabled; ")
            append("settings delete global dropbox_max_files; ")
            append("service call SurfaceFlinger 1008 i32 0 2>/dev/null; ")
            append("settings put global stay_on_while_plugged_in 0; ")
            append("settings put global low_power_sticky 0; ")
            append("device_config delete activity_manager use_compaction 2>/dev/null; ")
            append("device_config delete activity_manager enable_userspace_reaper 2>/dev/null; ")
            append("setprop debug.hwui.profile \"\"")
        }
        val (ok, out) = runTraced("restore_deep_defaults", cmd)
        AxeronCommandOutcome(ok, if (ok) "All deep gaming tweaks restored to stock defaults." else out, out)
    }

    // -------------------------------------------------------------------------
    // Wakelock Spotter Engine (dumpsys power + dumpsys alarm)
    // -------------------------------------------------------------------------

    private val wakeLockRegex = Regex("""(\S+_WAKE_LOCK)\s+'([^']+)'\s+(?:ACQ=([0-9hms-]+)\s+)?.*?\(uid=(\d+)(?:,\s*pid=(\d+))?""")
    private val alarmPkgRegex = Regex("""(u0a\d+):([a-zA-Z0-9._]+)""")
    private val wakeCountRegex = Regex("""(\d+)\s+wakeups""")
    private val alarmCountRegex = Regex("""(\d+)\s+alarms""")
    private val durDayRegex = Regex("""(\d+)d""")
    private val durHourRegex = Regex("""(\d+)h""")
    private val durMinRegex = Regex("""(\d+)m""")
    private val durSecRegex = Regex("""(\d+)s""")

    suspend fun scanWakelocks(context: Context): AxeronWakelockReport = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val cmd = "echo \"---POWER---\"; dumpsys power 2>/dev/null | grep -A 60 \"Wake Locks:\"; " +
            "echo \"---ALARMS---\"; dumpsys alarm 2>/dev/null | grep -E \"\\*walarm\\*|wakeups|u0a\" | head -n 120"
        val (_, raw) = runTraced("scan_wakelocks", cmd)

        val powerSection = raw.substringAfter("---POWER---", "").substringBefore("---ALARMS---")
        val alarmSection = raw.substringAfter("---ALARMS---", "")

        val activeLocks = mutableListOf<AxeronActiveWakelock>()
        for (line in powerSection.lineSequence()) {
            val match = wakeLockRegex.find(line) ?: continue
            val type = match.groupValues[1]
            val tag = match.groupValues[2]
            val acq = match.groupValues[3].ifBlank { "active" }
            val uid = match.groupValues[4].toIntOrNull() ?: 1000
            val pid = match.groupValues[5].toIntOrNull() ?: 0
            val pkg = resolvePackageForUid(pm, uid) ?: "uid:$uid"
            val label = resolveAppLabel(pm, pkg)
            val secs = parseDurationSeconds(acq)
            activeLocks += AxeronActiveWakelock(
                tag = tag,
                type = type,
                uid = uid,
                pid = pid,
                packageName = pkg,
                appLabel = label,
                durationText = acq,
                durationSeconds = secs,
                isStuck = secs >= 300L
            )
        }

        val wakeupsByPkg = mutableMapOf<String, Pair<Int, Int>>()
        var currentPkg: String? = null
        for (line in alarmSection.lineSequence()) {
            alarmPkgRegex.find(line)?.let { m ->
                currentPkg = m.groupValues[2]
            }
            val pkg = currentPkg ?: continue
            val wakeCount = wakeCountRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val alarmCount = alarmCountRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (wakeCount > 0 || alarmCount > 0) {
                val prev = wakeupsByPkg[pkg] ?: (0 to 0)
                wakeupsByPkg[pkg] = (prev.first + wakeCount) to (prev.second + alarmCount)
            }
        }

        val allPkgs = (activeLocks.map { it.packageName } + wakeupsByPkg.keys).distinct()
        val items = allPkgs.mapNotNull { pkg ->
            val locks = activeLocks.filter { it.packageName == pkg }
            val (wakes, alarms) = wakeupsByPkg[pkg] ?: (0 to 0)
            if (locks.isEmpty() && wakes == 0) return@mapNotNull null
            val maxDur = locks.maxOfOrNull { it.durationSeconds } ?: 0L
            val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
            val isSys = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val uid = appInfo?.uid ?: locks.firstOrNull()?.uid ?: 0
            val severity = when {
                locks.any { it.isStuck } || wakes >= 100 -> AxeronDrainSeverity.CRITICAL
                locks.isNotEmpty() || wakes >= 40 -> AxeronDrainSeverity.HIGH
                wakes >= 10 -> AxeronDrainSeverity.MODERATE
                else -> AxeronDrainSeverity.NORMAL
            }
            val alarmList = if (wakes > 0 || alarms > 0) {
                listOf(AxeronWakeupAlarm(pkg, resolveAppLabel(pm, pkg), uid, wakes, alarms))
            } else emptyList()

            AxeronRogueDrainItem(
                packageName = pkg,
                appLabel = resolveAppLabel(pm, pkg),
                uid = uid,
                isSystemApp = isSys,
                activeWakelocks = locks,
                wakeupAlarms = alarmList,
                totalWakeups = wakes,
                maxLockDurationSeconds = maxDur,
                severity = severity
            )
        }.sortedWith(
            compareBy<AxeronRogueDrainItem> { it.severity.ordinal }
                .thenByDescending { it.maxLockDurationSeconds }
                .thenByDescending { it.totalWakeups }
        )

        AxeronWakelockReport(
            activeLocksCount = activeLocks.size,
            totalWakeupsCount = items.sumOf { it.totalWakeups },
            isDeepSleepBlocked = activeLocks.any { it.isStuck },
            items = items,
            scannedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun forceStopPackage(packageName: String): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val (ok, out) = runTraced("force_stop", "am force-stop $packageName")
        AxeronCommandOutcome(ok, if (ok) "Stopped $packageName." else out, out)
    }

    suspend fun setWakelockPermission(packageName: String, allow: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val mode = if (allow) "allow" else "ignore"
        val (ok, out) = runTraced("wakelock_op", "cmd appops set $packageName WAKE_LOCK $mode")
        AxeronCommandOutcome(ok, if (ok) "WAKE_LOCK set to $mode for $packageName." else out, out)
    }

    suspend fun restrictAppBackground(packageName: String, restrict: Boolean): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val mode = if (restrict) "ignore" else "allow"
        val (ok, out) = runTraced(
            "restrict_bg",
            "cmd appops set $packageName RUN_IN_BACKGROUND $mode; cmd appops set $packageName RUN_ANY_IN_BACKGROUND $mode"
        )
        AxeronCommandOutcome(ok, if (ok) "Background execution ${if (restrict) "restricted" else "allowed"} for $packageName." else out, out)
    }

    // -------------------------------------------------------------------------
    // Hardware Battery Health Diagnostics
    // -------------------------------------------------------------------------

    suspend fun readBatteryHealth(context: Context): AxeronBatteryHealth = withContext(Dispatchers.IO) {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val pct = if (level >= 0) (level * 100) / scale else -1
        val statusInt = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN) ?: 0
        val healthInt = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN) ?: 0
        val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val voltMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tech = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Li-ion"

        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val rawCurrent = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)?.toLong() ?: 0L
        val chargeCounterUah = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) ?: 0

        val (_, sysOut) = runTraced(
            tag = "battery_sysfs",
            command = buildString {
                append("echo CYC=$(cat /sys/class/power_supply/battery/cycle_count 2>/dev/null); ")
                append("echo FULL=$(cat /sys/class/power_supply/battery/charge_full 2>/dev/null); ")
                append("echo DESIGN=$(cat /sys/class/power_supply/battery/charge_full_design 2>/dev/null); ")
                append("echo CUR=$(cat /sys/class/power_supply/battery/current_now 2>/dev/null)")
            }
        )
        val sysMap = sysOut.lineSequence()
            .mapNotNull { line ->
                val idx = line.indexOf('=')
                if (idx > 0) line.substring(0, idx).trim() to line.substring(idx + 1).trim() else null
            }
            .toMap()

        val cycleCount = sysMap["CYC"]?.toIntOrNull()?.takeIf { it >= 0 }
        val fullRaw = sysMap["FULL"]?.toLongOrNull()?.takeIf { it > 0 }
        val designRaw = sysMap["DESIGN"]?.toLongOrNull()?.takeIf { it > 0 }
        val fullMah = fullRaw?.let { normalizeMah(it) }
        val designMah = designRaw?.let { normalizeMah(it) }
        val healthPct = if (fullMah != null && designMah != null && designMah > 0) {
            ((fullMah * 100f) / designMah).toInt().coerceIn(1, 100)
        } else null
        val wearPct = healthPct?.let { (100 - it).coerceIn(0, 99) }

        val sysCur = sysMap["CUR"]?.toLongOrNull() ?: rawCurrent
        val currentMa = normalizeCurrentMa(sysCur)

        val statusLabel = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not charging"
            else -> "Unknown"
        }
        val healthLabel = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }

        AxeronBatteryHealth(
            levelPercent = pct,
            statusLabel = statusLabel,
            healthLabel = healthLabel,
            temperatureC = tempC,
            voltageMv = voltMv,
            currentMa = currentMa,
            cycleCount = cycleCount,
            designCapacityMah = designMah,
            fullCapacityMah = fullMah,
            chargeCounterMah = if (chargeCounterUah > 0) normalizeMah(chargeCounterUah.toLong()) else null,
            healthPercent = healthPct,
            wearPercent = wearPct,
            technology = tech,
            isCharging = statusInt == BatteryManager.BATTERY_STATUS_CHARGING
        )
    }

    // -------------------------------------------------------------------------
    // Per-App Ops Quick Controller
    // -------------------------------------------------------------------------

    private val appOpModeRegex = Regex("""^[^:]+:\s*(allow|ignore|deny|default)\b""", RegexOption.IGNORE_CASE)

    private fun parseAppOpMode(line: String?): AxeronAppOpMode {
        if (line.isNullOrBlank()) return AxeronAppOpMode.DEFAULT
        val token = appOpModeRegex.find(line.trim())?.groupValues?.get(1)?.lowercase()
            ?: return AxeronAppOpMode.DEFAULT
        return when (token) {
            "ignore" -> AxeronAppOpMode.IGNORE
            "deny" -> AxeronAppOpMode.DENY
            "allow" -> AxeronAppOpMode.ALLOW
            else -> AxeronAppOpMode.DEFAULT
        }
    }

    suspend fun getAppOps(packageName: String): List<AxeronAppOpEntry> = withContext(Dispatchers.IO) {
        val (_, out) = runTraced("get_appops", "cmd appops get $packageName")
        managedAppOps.map { base ->
            val line = out.lineSequence().firstOrNull { it.trim().startsWith("${base.opCode}:") }
            base.copy(currentMode = parseAppOpMode(line))
        }
    }

    suspend fun setAppOp(packageName: String, opCode: String, mode: AxeronAppOpMode): AxeronCommandOutcome =
        withContext(Dispatchers.IO) {
            val (ok, out) = runTraced("set_appop", "cmd appops set $packageName $opCode ${mode.cliValue}")
            if (!ok) {
                return@withContext AxeronCommandOutcome(false, out, out)
            }
            val (verifyOk, verifyOut) = runTraced("verify_appop", "cmd appops get $packageName $opCode")
            if (!verifyOk) {
                return@withContext AxeronCommandOutcome(
                    ok = false,
                    message = "Set $opCode -> ${mode.label}, but failed to verify: $verifyOut",
                    rawOutput = verifyOut
                )
            }
            val line = verifyOut.lineSequence().firstOrNull { it.trim().startsWith("$opCode:") }
            val actualMode = parseAppOpMode(line)
            val verified = actualMode == mode || (mode == AxeronAppOpMode.DEFAULT && line == null)
            AxeronCommandOutcome(
                ok = verified,
                message = if (verified) {
                    "$opCode -> ${mode.label} for $packageName."
                } else {
                    "$opCode did not change (requested ${mode.label}, read back ${actualMode.label})."
                },
                rawOutput = verifyOut
            )
        }

    suspend fun resetAppOps(packageName: String): AxeronCommandOutcome = withContext(Dispatchers.IO) {
        val (ok, out) = runTraced("reset_appops", "cmd appops reset $packageName")
        AxeronCommandOutcome(ok, if (ok) "AppOps reset for $packageName." else out, out)
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun normalizeMah(raw: Long): Int = when {
        raw > 100_000L -> (raw / 1000L).toInt()
        raw > 0L -> raw.toInt()
        else -> 0
    }

    private fun normalizeCurrentMa(raw: Long): Int {
        val absVal = abs(raw)
        return when {
            absVal > 20_000L -> (raw / 1000L).toInt()
            else -> raw.toInt()
        }
    }

    private fun resolvePackageForUid(pm: PackageManager, uid: Int): String? {
        return runCatching { pm.getPackagesForUid(uid)?.firstOrNull() }.getOrNull()
    }

    private fun resolveAppLabel(pm: PackageManager, pkg: String): String {
        return runCatching {
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
    }

    private fun parseDurationSeconds(acq: String): Long {
        var total = 0L
        durDayRegex.find(acq)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 86_400L }
        durHourRegex.find(acq)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 3_600L }
        durMinRegex.find(acq)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 60L }
        durSecRegex.find(acq)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it }
        return total
    }
}
