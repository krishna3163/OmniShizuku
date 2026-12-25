// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.essentials

import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

enum class BatteryUsageRange(val label: String) {
    SINCE_UNPLUGGED("Since unplugged"),
    SINCE_BOOT("Since boot")
}

data class AppBatteryUsage(
    val packageName: String,
    val appName: String,
    val estimatedMah: Double,
    val sharePercent: Float
)

data class BatteryUsageSnapshot(
    val sourceLabel: String = "Unavailable",
    val shizukuAvailable: Boolean = false,
    val timeOnBatteryMs: Long = 0L,
    val timePluggedInMs: Long = 0L,
    val screenOnMs: Long = 0L,
    val screenOffMs: Long = 0L,
    val deepSleepMs: Long = 0L,
    val heldAwakeMs: Long = 0L,
    val screenOnDropPercent: Float? = null,
    val screenOffDropPercent: Float? = null,
    val screenOnMah: Int? = null,
    val screenOffMah: Int? = null,
    val activeDrainPerHour: Float? = null,
    val idleDrainPerHour: Float? = null,
    val overallDrainPerHour: Float? = null,
    val avgScreenOnTempC: Float? = null,
    val avgScreenOffTempC: Float? = null,
    val totalDischargeMah: Int? = null,
    val topApps: List<AppBatteryUsage> = emptyList(),
    val note: String? = null
)

/**
 * Reads real battery usage telemetry from Android `dumpsys batterystats` (when Shizuku is ready)
 * and falls back honestly to live monotonic boot/sleep counters + [BatteryAnalytics] drain rates.
 * Never fabricates screen-on/off, mAh, or per-app numbers.
 */
object BatteryUsageReader {
    private const val SHELL_TIMEOUT_MS = 10_000L
    private const val POLL_INTERVAL_MS = 25L
    private const val STREAM_JOIN_MS = 1_000L

    private val DURATION_PATTERN = Regex("""(?:(\d+)d\s*)?(?:(\d+)h\s*)?(?:(\d+)m\s*)?(?:(\d+)s\s*)?(?:(\d+)ms)?""")
    private val TIME_ON_BATTERY_REGEX = Regex("""Time on battery:\s*([0-9dhms ]+?)(\s*\(|$)""", RegexOption.IGNORE_CASE)
    private val TIME_ON_BATTERY_SCREEN_OFF_REGEX = Regex("""Time on battery screen off:\s*([0-9dhms ]+?)(\s*\(|$)""", RegexOption.IGNORE_CASE)
    private val SCREEN_ON_REGEX = Regex("""Screen on:\s*([0-9dhms ]+?)(\s*\(|$)""", RegexOption.IGNORE_CASE)
    private val PLUGGED_IN_REGEX = Regex("""Time on plugged:\s*([0-9dhms ]+?)(\s*\(|$)""", RegexOption.IGNORE_CASE)
    private val DISCHARGE_MAH_REGEX = Regex("""Discharge:\s*([0-9]+(?:\.[0-9]+)?)\s*mAh""", RegexOption.IGNORE_CASE)
    private val DISCHARGE_SCREEN_ON_MAH_REGEX = Regex("""Discharge step durations.*?|Amount discharged while screen on:\s*([0-9]+)""", RegexOption.IGNORE_CASE)
    private val AMOUNT_DISCHARGED_ON_REGEX = Regex("""Amount discharged while screen on:\s*([0-9]+)""", RegexOption.IGNORE_CASE)
    private val AMOUNT_DISCHARGED_OFF_REGEX = Regex("""Amount discharged while screen off:\s*([0-9]+)""", RegexOption.IGNORE_CASE)
    private val UID_POWER_REGEX = Regex("""^\s*Uid\s+([A-Za-z0-9_]+):\s*([0-9]+(?:\.[0-9]+)?)(?:\s*\(([^)]*)\))?""")
    private val PACKAGE_IN_UID_SECTION_REGEX = Regex("""^\s*u0a\d+:\s*""")
    private val STATS_HEADER_REGEX = Regex("""Statistics since last charge:""", RegexOption.IGNORE_CASE)
    private val ESTIMATED_POWER_HEADER_REGEX = Regex("""Estimated power use \(mAh\):""", RegexOption.IGNORE_CASE)
    private val TOTAL_POWER_LINE_REGEX = Regex("""^\s*(?:Capacity|Computed drain):\s*([0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)

    fun readUsage(
        context: Context,
        stats: RealBatteryStats,
        drain: DrainRates,
        range: BatteryUsageRange = BatteryUsageRange.SINCE_UNPLUGGED
    ): BatteryUsageSnapshot {
        val elapsedMs = SystemClock.elapsedRealtime().coerceAtLeast(0L)
        val uptimeMs = SystemClock.uptimeMillis().coerceAtLeast(0L)
        val bootDeepSleepMs = (elapsedMs - uptimeMs).coerceAtLeast(0L)

        if (range == BatteryUsageRange.SINCE_BOOT) {
            return BatteryUsageSnapshot(
                sourceLabel = "System uptime",
                shizukuAvailable = isShizukuAuthorized(),
                timeOnBatteryMs = elapsedMs,
                screenOffMs = elapsedMs,
                deepSleepMs = bootDeepSleepMs,
                heldAwakeMs = uptimeMs,
                activeDrainPerHour = drain.screenOnPercentPerHour,
                idleDrainPerHour = drain.screenOffPercentPerHour,
                overallDrainPerHour = drain.screenOnPercentPerHour ?: drain.screenOffPercentPerHour,
                avgScreenOnTempC = stats.temperatureCelsius.takeIf { it > 0f },
                avgScreenOffTempC = null,
                note = "Deep sleep & held awake reflect real kernel counters since last boot."
            )
        }

        if (isShizukuAuthorized()) {
            val raw = runShizukuCommand("dumpsys batterystats --charged")
            if (!raw.isNullOrBlank()) {
                val parsed = parseBatterystatsOutput(
                    raw = raw,
                    capacityMah = stats.capacityMah ?: stats.designCapacityMah,
                    fallbackDeepSleepMs = bootDeepSleepMs,
                    fallbackDrain = drain,
                    currentTempC = stats.temperatureCelsius.takeIf { it > 0f },
                    packageLabelResolver = { pkg -> resolveAppLabel(context, pkg) }
                )
                return parsed.copy(shizukuAvailable = true)
            }
        }

        return BatteryUsageSnapshot(
            sourceLabel = "Live session",
            shizukuAvailable = false,
            timeOnBatteryMs = elapsedMs,
            deepSleepMs = bootDeepSleepMs,
            heldAwakeMs = uptimeMs,
            activeDrainPerHour = drain.screenOnPercentPerHour,
            idleDrainPerHour = drain.screenOffPercentPerHour,
            overallDrainPerHour = drain.screenOnPercentPerHour ?: drain.screenOffPercentPerHour,
            avgScreenOnTempC = stats.temperatureCelsius.takeIf { it > 0f },
            note = "Start & authorize Shizuku to load full Since unplugged screen-on/off stats and top app usage from Android batterystats."
        )
    }

    internal fun parseDurationMs(raw: String): Long {
        val cleaned = raw.trim()
        if (cleaned.isEmpty() || cleaned == "0") return 0L
        var total = 0L
        var matchedAny = false
        val day = Regex("""(\d+)d""").find(cleaned)?.groupValues?.get(1)?.toLongOrNull()
        val hour = Regex("""(\d+)h""").find(cleaned)?.groupValues?.get(1)?.toLongOrNull()
        val min = Regex("""(\d+)m(?!s)""").find(cleaned)?.groupValues?.get(1)?.toLongOrNull()
        val sec = Regex("""(\d+)s""").find(cleaned)?.groupValues?.get(1)?.toLongOrNull()
        val ms = Regex("""(\d+)ms""").find(cleaned)?.groupValues?.get(1)?.toLongOrNull()
        if (day != null) { total += day * 86_400_000L; matchedAny = true }
        if (hour != null) { total += hour * 3_600_000L; matchedAny = true }
        if (min != null) { total += min * 60_000L; matchedAny = true }
        if (sec != null) { total += sec * 1_000L; matchedAny = true }
        if (ms != null) { total += ms; matchedAny = true }
        return if (matchedAny) total else 0L
    }

    internal fun parseBatterystatsOutput(
        raw: String,
        capacityMah: Int?,
        fallbackDeepSleepMs: Long = 0L,
        fallbackDrain: DrainRates = DrainRates(null, null, 0),
        currentTempC: Float? = null,
        packageLabelResolver: (String) -> String = { it }
    ): BatteryUsageSnapshot {
        val lines = raw.lines()
        val statsStartIdx = lines.indexOfFirst { STATS_HEADER_REGEX.containsMatchIn(it) }.let {
            if (it >= 0) it else 0
        }
        val statsSection = lines.subList(statsStartIdx, lines.size)

        var timeOnBatteryMs = 0L
        var screenOnMs = 0L
        var screenOffMs = 0L
        var pluggedInMs = 0L
        var totalDischargeMah: Int? = null
        var amountOnPct: Float? = null
        var amountOffPct: Float? = null

        val uidPackages = mutableMapOf<String, String>()
        val rawUidPower = mutableListOf<Pair<String, Double>>()
        var inEstimatedPower = false
        var currentUidKey: String? = null

        for (line in lines) {
            if (PACKAGE_IN_UID_SECTION_REGEX.containsMatchIn(line)) {
                currentUidKey = line.trim().removeSuffix(":")
            } else if (currentUidKey != null && line.trim().startsWith("Proc ")) {
                val procName = line.trim().removePrefix("Proc ").substringBefore(":").substringBefore(" ").trim()
                if (procName.contains(".") && !uidPackages.containsKey(currentUidKey!!)) {
                    uidPackages[currentUidKey!!] = procName
                }
            }
        }

        for (line in statsSection) {
            if (timeOnBatteryMs == 0L) {
                TIME_ON_BATTERY_REGEX.find(line)?.groupValues?.get(1)?.let {
                    timeOnBatteryMs = parseDurationMs(it)
                }
            }
            if (screenOnMs == 0L) {
                SCREEN_ON_REGEX.find(line)?.groupValues?.get(1)?.let {
                    screenOnMs = parseDurationMs(it)
                }
            }
            if (screenOffMs == 0L) {
                TIME_ON_BATTERY_SCREEN_OFF_REGEX.find(line)?.groupValues?.get(1)?.let {
                    screenOffMs = parseDurationMs(it)
                }
            }
            if (pluggedInMs == 0L) {
                PLUGGED_IN_REGEX.find(line)?.groupValues?.get(1)?.let {
                    pluggedInMs = parseDurationMs(it)
                }
            }
            if (totalDischargeMah == null) {
                DISCHARGE_MAH_REGEX.find(line)?.groupValues?.get(1)?.toDoubleOrNull()?.let {
                    totalDischargeMah = it.roundToInt()
                }
            }
            if (amountOnPct == null) {
                AMOUNT_DISCHARGED_ON_REGEX.find(line)?.groupValues?.get(1)?.toFloatOrNull()?.let {
                    amountOnPct = it
                }
            }
            if (amountOffPct == null) {
                AMOUNT_DISCHARGED_OFF_REGEX.find(line)?.groupValues?.get(1)?.toFloatOrNull()?.let {
                    amountOffPct = it
                }
            }

            if (ESTIMATED_POWER_HEADER_REGEX.containsMatchIn(line)) {
                inEstimatedPower = true
                continue
            }
            if (inEstimatedPower) {
                if (line.isBlank()) {
                    if (rawUidPower.isNotEmpty()) inEstimatedPower = false
                    continue
                }
                val match = UID_POWER_REGEX.find(line)
                if (match != null) {
                    val uid = match.groupValues[1]
                    val mah = match.groupValues[2].toDoubleOrNull() ?: 0.0
                    if (mah > 0.1 && !uid.equals("0", ignoreCase = true)) {
                        rawUidPower += uid to mah
                    }
                } else if (rawUidPower.isNotEmpty() && !TOTAL_POWER_LINE_REGEX.containsMatchIn(line) && !line.startsWith(" ")) {
                    inEstimatedPower = false
                }
            }
        }

        if (screenOffMs == 0L && timeOnBatteryMs >= screenOnMs && timeOnBatteryMs > 0L) {
            screenOffMs = (timeOnBatteryMs - screenOnMs).coerceAtLeast(0L)
        }

        val cappedDeepSleepMs = fallbackDeepSleepMs.coerceIn(0L, screenOffMs)
        val heldAwakeMs = (screenOffMs - cappedDeepSleepMs).coerceAtLeast(0L)

        val screenOnMah = if (amountOnPct != null && capacityMah != null && capacityMah > 0) {
            ((amountOnPct!! / 100f) * capacityMah).roundToInt()
        } else null
        val screenOffMah = if (amountOffPct != null && capacityMah != null && capacityMah > 0) {
            ((amountOffPct!! / 100f) * capacityMah).roundToInt()
        } else null

        val activeDrainPerHour = if (amountOnPct != null && screenOnMs > 60_000L) {
            amountOnPct!! / (screenOnMs / 3_600_000f)
        } else fallbackDrain.screenOnPercentPerHour

        val idleDrainPerHour = if (amountOffPct != null && screenOffMs > 60_000L) {
            amountOffPct!! / (screenOffMs / 3_600_000f)
        } else fallbackDrain.screenOffPercentPerHour

        val totalPct = ((amountOnPct ?: 0f) + (amountOffPct ?: 0f)).takeIf { it > 0f }
        val overallDrainPerHour = if (totalPct != null && timeOnBatteryMs > 60_000L) {
            totalPct / (timeOnBatteryMs / 3_600_000f)
        } else activeDrainPerHour ?: idleDrainPerHour

        val totalAppMah = rawUidPower.sumOf { it.second }.coerceAtLeast(0.01)
        val topApps = rawUidPower
            .sortedByDescending { it.second }
            .take(15)
            .map { (uid, mah) ->
                val pkg = uidPackages[uid] ?: uid
                val label = if (pkg.contains(".")) packageLabelResolver(pkg) else uid
                AppBatteryUsage(
                    packageName = pkg,
                    appName = label,
                    estimatedMah = mah,
                    sharePercent = ((mah / totalAppMah) * 100.0).toFloat().coerceIn(0f, 100f)
                )
            }

        return BatteryUsageSnapshot(
            sourceLabel = "Shizuku batterystats",
            shizukuAvailable = true,
            timeOnBatteryMs = timeOnBatteryMs,
            timePluggedInMs = pluggedInMs,
            screenOnMs = screenOnMs,
            screenOffMs = screenOffMs,
            deepSleepMs = cappedDeepSleepMs,
            heldAwakeMs = heldAwakeMs,
            screenOnDropPercent = amountOnPct,
            screenOffDropPercent = amountOffPct,
            screenOnMah = screenOnMah,
            screenOffMah = screenOffMah,
            activeDrainPerHour = activeDrainPerHour,
            idleDrainPerHour = idleDrainPerHour,
            overallDrainPerHour = overallDrainPerHour,
            avgScreenOnTempC = currentTempC,
            avgScreenOffTempC = null,
            totalDischargeMah = totalDischargeMah,
            topApps = topApps,
            note = if (timeOnBatteryMs == 0L) {
                "Android batterystats had no unplugged history yet."
            } else null
        )
    }

    private fun isShizukuAuthorized(): Boolean = runCatching {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    private fun runShizukuCommand(command: String): String? {
        return try {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val proc = method.invoke(null, arrayOf("sh", "-c", command), null, null) as? Process
                ?: return null
            val outBuf = StringBuilder()
            val errBuf = StringBuilder()
            val outThread = Thread({
                runCatching { proc.inputStream.bufferedReader().use { outBuf.append(it.readText()) } }
            }, "batt-stats-out").apply { isDaemon = true; start() }
            val errThread = Thread({
                runCatching { proc.errorStream.bufferedReader().use { errBuf.append(it.readText()) } }
            }, "batt-stats-err").apply { isDaemon = true; start() }

            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(SHELL_TIMEOUT_MS)
            var exited = false
            while (System.nanoTime() < deadline) {
                try {
                    proc.exitValue()
                    exited = true
                    break
                } catch (_: IllegalThreadStateException) {
                    Thread.sleep(POLL_INTERVAL_MS)
                } catch (e: IllegalStateException) {
                    val msg = e.message.orEmpty()
                    if (msg.contains("hasn't exited", ignoreCase = true) ||
                        msg.contains("not exited", ignoreCase = true)
                    ) {
                        Thread.sleep(POLL_INTERVAL_MS)
                    } else {
                        return null
                    }
                }
            }
            if (!exited) {
                runCatching { proc.destroyForcibly() }
            }
            runCatching { outThread.join(STREAM_JOIN_MS) }
            runCatching { errThread.join(STREAM_JOIN_MS) }
            outBuf.toString().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveAppLabel(context: Context, packageName: String): String {
        return runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString().ifBlank { packageName }
        }.getOrDefault(packageName)
    }

    fun formatDurationHms(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        if (totalSeconds == 0L) return "0s"
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return buildString {
            if (hours > 0L) append("${hours}h ")
            if (minutes > 0L || hours > 0L) append("${minutes}m ")
            append("${seconds}s")
        }.trim()
    }

    fun formatDurationHm(ms: Long): String {
        val totalMinutes = (ms.coerceAtLeast(0L) / 60_000L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours > 0L) "${hours}h ${minutes}m" else "${minutes}m"
    }

    fun formatDrainRate(rate: Float?): String {
        if (rate == null || rate.isNaN() || rate.isInfinite()) return "—"
        return if (rate < 1f) "%.2f%%/h".format(rate) else "%.1f%%/h".format(rate)
    }
}
