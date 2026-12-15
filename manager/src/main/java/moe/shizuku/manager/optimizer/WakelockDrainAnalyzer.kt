package moe.shizuku.manager.optimizer

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.runShellResult

enum class MeasurementSource(val label: String) {
    ACTUAL("Actual measurement"),
    ESTIMATE("Estimate"),
    UNAVAILABLE("Unavailable")
}

data class WakelockEntry(
    val tag: String,
    val type: String,
    val uid: String,
    val packageName: String?
)

data class WakeupAlarmEntry(
    val packageName: String,
    val wakeups: Int
)

data class BackgroundProcessSummary(
    val processName: String,
    val detail: String,
    val suspicious: Boolean
)

data class WakelockDrainReport(
    val batteryLevel: Int,
    val charging: Boolean,
    val currentMa: Int?,
    val currentSource: MeasurementSource,
    val temperatureC: Float?,
    val wakelocks: List<WakelockEntry>,
    val wakelockSource: MeasurementSource,
    val wakelockNote: String,
    val wakeupAlarms: List<WakeupAlarmEntry>,
    val alarmSource: MeasurementSource,
    val alarmNote: String,
    val backgroundProcesses: List<BackgroundProcessSummary>,
    val processSource: MeasurementSource,
    val recommendations: List<String>,
    val analyzedAtMs: Long
)

object WakelockDrainAnalyzer {

    suspend fun analyze(context: Context): WakelockDrainReport = withContext(Dispatchers.IO) {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) ((level * 100) / scale).coerceIn(0, 100) else 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempC = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?.takeIf { it != Int.MIN_VALUE }?.div(10f)

        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val currentUa = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }.getOrNull()
        val currentMa = currentUa?.takeIf { it != Int.MIN_VALUE && it != 0 }?.let { raw ->
            // Some kernels report uA, some report mA; values > 10_000 in magnitude are uA
            if (kotlin.math.abs(raw) > 10_000) raw / 1000 else raw
        }
        val currentSource = if (currentMa != null) MeasurementSource.ACTUAL else MeasurementSource.UNAVAILABLE

        val hasPriv = ShizukuStateMachine.isRunning() || runCatching { Shell.getShell().isRoot }.getOrDefault(false)

        val wakelocks: List<WakelockEntry>
        val wakelockSource: MeasurementSource
        val wakelockNote: String

        val wakeupAlarms: List<WakeupAlarmEntry>
        val alarmSource: MeasurementSource
        val alarmNote: String

        val bgProcesses: List<BackgroundProcessSummary>
        val processSource: MeasurementSource

        if (hasPriv) {
            val powerDump = runPrivilegedText("dumpsys power")
            if (powerDump != null) {
                wakelocks = parsePowerWakelocks(powerDump)
                wakelockSource = MeasurementSource.ACTUAL
                wakelockNote = if (wakelocks.isEmpty()) {
                    "No active kernel/partial wakelocks reported by PowerManagerService."
                } else {
                    "${wakelocks.size} active wake lock(s) inspected from PowerManagerService."
                }
            } else {
                wakelocks = emptyList()
                wakelockSource = MeasurementSource.UNAVAILABLE
                wakelockNote = "PowerManagerService dump was denied or empty."
            }

            val alarmDump = runPrivilegedText("dumpsys alarm")
            if (alarmDump != null) {
                wakeupAlarms = parseAlarmWakeups(alarmDump)
                alarmSource = MeasurementSource.ACTUAL
                alarmNote = if (wakeupAlarms.isEmpty()) {
                    "No wakeup alarm stats matched in AlarmManagerService."
                } else {
                    "Top ${wakeupAlarms.size} wakeup alarm sources from AlarmManagerService."
                }
            } else {
                wakeupAlarms = emptyList()
                alarmSource = MeasurementSource.UNAVAILABLE
                alarmNote = "AlarmManagerService dump was denied or empty."
            }

            val psOut = runPrivilegedText("ps -A -o RSS,NAME")
            if (psOut != null) {
                val activeWakePkgs = wakelocks.mapNotNull { it.packageName }.toSet()
                val highWakePkgs = wakeupAlarms.filter { it.wakeups >= 50 }.map { it.packageName }.toSet()
                bgProcesses = parseTopProcesses(psOut, activeWakePkgs + highWakePkgs)
                processSource = MeasurementSource.ACTUAL
            } else {
                bgProcesses = emptyList()
                processSource = MeasurementSource.UNAVAILABLE
            }
        } else {
            wakelocks = emptyList()
            wakelockSource = MeasurementSource.UNAVAILABLE
            wakelockNote = "Requires Shizuku or Root to inspect `dumpsys power` wake locks."

            wakeupAlarms = emptyList()
            alarmSource = MeasurementSource.UNAVAILABLE
            alarmNote = "Requires Shizuku or Root to inspect `dumpsys alarm` wakeup triggers."

            bgProcesses = emptyList()
            processSource = MeasurementSource.UNAVAILABLE
        }

        val recommendations = buildList {
            if (!hasPriv) {
                add("Start Shizuku or grant Root to inspect live wakelocks, wakeup alarms, and background processes.")
            }
            if (tempC != null && tempC >= 40f) {
                add("Battery temperature is ${tempC}°C; reduce sustained load or background sync.")
            }
            if (!charging && currentMa != null && kotlin.math.abs(currentMa) > 800) {
                add("High discharge current (${currentMa} mA) detected; check active screen/radio/wakelock load.")
            }
            if (wakelocks.any { it.type.contains("PARTIAL_WAKE_LOCK", ignoreCase = true) }) {
                add("Active PARTIAL_WAKE_LOCK(s) detected; verify background apps in App Freezer or Standby Buckets.")
            }
            val topWake = wakeupAlarms.firstOrNull()
            if (topWake != null && topWake.wakeups >= 100) {
                add("${topWake.packageName} recorded ${topWake.wakeups} wakeups; consider restricting background activity.")
            }
            if (isEmpty()) {
                add("No abnormal battery drain indicators detected.")
            }
        }

        WakelockDrainReport(
            batteryLevel = pct,
            charging = charging,
            currentMa = currentMa,
            currentSource = currentSource,
            temperatureC = tempC,
            wakelocks = wakelocks,
            wakelockSource = wakelockSource,
            wakelockNote = wakelockNote,
            wakeupAlarms = wakeupAlarms,
            alarmSource = alarmSource,
            alarmNote = alarmNote,
            backgroundProcesses = bgProcesses,
            processSource = processSource,
            recommendations = recommendations,
            analyzedAtMs = System.currentTimeMillis()
        )
    }

    internal fun parsePowerWakelocks(dump: String): List<WakelockEntry> {
        val result = mutableListOf<WakelockEntry>()
        var inWakeLocks = false
        val lineRegex = Regex("""^\s*(PARTIAL_WAKE_LOCK|FULL_WAKE_LOCK|SCREEN_DIM_WAKE_LOCK|SCREEN_BRIGHT_WAKE_LOCK|PROXIMITY_SCREEN_OFF_WAKE_LOCK|DOZE_WAKE_LOCK|DRAW_WAKE_LOCK)\s+'([^']+)'(?:\s+.*)?\buid=(\d+).*?(?:pkg=(\S+))?""")
        for (line in dump.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("Wake Locks:")) {
                inWakeLocks = true
                continue
            }
            if (inWakeLocks) {
                if (trimmed.isEmpty() || (trimmed.endsWith(":") && !trimmed.contains("WAKE_LOCK"))) {
                    if (result.isNotEmpty()) break
                    if (trimmed.isNotEmpty() && !trimmed.startsWith("m")) continue
                }
                val match = lineRegex.find(line)
                if (match != null) {
                    val type = match.groupValues[1]
                    val tag = match.groupValues[2]
                    val uid = match.groupValues[3]
                    val pkg = match.groupValues.getOrNull(4)?.takeIf { it.isNotBlank() }
                    result += WakelockEntry(tag = tag, type = type, uid = uid, packageName = pkg)
                }
            }
        }
        return result.take(30)
    }

    internal fun parseAlarmWakeups(dump: String): List<WakeupAlarmEntry> {
        val counts = linkedMapOf<String, Int>()
        var currentPkg: String? = null
        val pkgRegex = Regex("""\bu\d+a\d+:([a-zA-Z0-9._]+)""")
        val wakeupRegex = Regex("""(\d+)\s+wakeups?""")
        for (line in dump.lineSequence()) {
            val pkgMatch = pkgRegex.find(line)
            if (pkgMatch != null) {
                currentPkg = pkgMatch.groupValues[1]
            }
            val pkg = currentPkg ?: continue
            val wakeupMatch = wakeupRegex.find(line) ?: continue
            val wakeups = wakeupMatch.groupValues[1].toIntOrNull() ?: continue
            if (wakeups > 0) {
                counts[pkg] = maxOf(counts[pkg] ?: 0, wakeups)
            }
        }
        return counts.entries
            .map { WakeupAlarmEntry(it.key, it.value) }
            .sortedByDescending { it.wakeups }
            .take(20)
    }

    internal fun parseTopProcesses(psOutput: String, flaggedPackages: Set<String>): List<BackgroundProcessSummary> {
        val entries = mutableListOf<Pair<Long, BackgroundProcessSummary>>()
        for (line in psOutput.lineSequence().drop(1)) {
            val parts = line.trim().split(Regex("\\s+"), limit = 2)
            if (parts.size < 2) continue
            val rssKb = parts[0].toLongOrNull() ?: continue
            val name = parts[1].trim()
            if (name.startsWith("[") || name == "ps") continue
            val suspicious = flaggedPackages.any { name.contains(it, ignoreCase = true) }
            val rssMb = rssKb / 1024
            entries += rssKb to BackgroundProcessSummary(
                processName = name,
                detail = "${rssMb} MB RSS" + if (suspicious) " · Wake/Alarm active" else "",
                suspicious = suspicious
            )
        }
        return entries
            .sortedWith(compareByDescending<Pair<Long, BackgroundProcessSummary>> { it.second.suspicious }.thenByDescending { it.first })
            .map { it.second }
            .take(25)
    }

    private fun runPrivilegedText(cmd: String): String? {
        if (ShizukuStateMachine.isRunning()) {
            val res = runShellResult(cmd)
            if (res?.isSuccess == true && res.stdout.isNotBlank()) return res.stdout
        }
        if (runCatching { Shell.getShell().isRoot }.getOrDefault(false)) {
            val res = Shell.cmd(cmd).exec()
            if (res.isSuccess) return res.out.joinToString("\n")
        }
        return null
    }
}
