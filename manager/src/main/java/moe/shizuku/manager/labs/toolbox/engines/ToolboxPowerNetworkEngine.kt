package moe.shizuku.manager.labs.toolbox.engines

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import moe.shizuku.manager.labs.common.LabsShellHelper
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt
import kotlin.system.measureNanoTime

/**
 * Native backend engine for Power & Network Labs:
 * Processor (live CPU clocks + thermals), Battery eaters, Who is awake (wakelocks),
 * Little benchmark (CPU/RAM/Storage), Steady speed, Live connections (/proc/net/tcp),
 * Data eaters (NetworkStatsManager), Radio desk, and Gentle airplane.
 */
object ToolboxPowerNetworkEngine {

    data class CoreReading(val coreIndex: Int, val freqMhz: Int)
    data class BenchmarkResult(
        val singleCoreScore: Int,
        val multiCoreScore: Int,
        val memoryGbPerSec: Double,
        val storageMbPerSec: Double,
    )
    data class SocketEntry(val packageName: String, val remoteEndpoint: String)

    fun readCpuCoreFrequencies(): List<CoreReading> {
        val count = Runtime.getRuntime().availableProcessors()
        return (0 until count).map { i ->
            val path = File("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")
            val khz = runCatching { path.readText().trim().toInt() }.getOrDefault(0)
            CoreReading(i, khz / 1000)
        }
    }

    fun readThermalZones(): List<Pair<String, Double>> {
        val dir = File("/sys/class/thermal")
        val zones = dir.listFiles { f -> f.name.startsWith("thermal_zone") } ?: return emptyList()
        return zones.sortedBy { it.name }.mapNotNull { z ->
            val type = runCatching { File(z, "type").readText().trim() }.getOrNull() ?: return@mapNotNull null
            val raw = runCatching { File(z, "temp").readText().trim().toDouble() }.getOrNull() ?: return@mapNotNull null
            val c = if (raw > 1000.0) raw / 1000.0 else raw
            if (c in -10.0..125.0) type to c else null
        }.take(16)
    }

    fun getBatteryEatersSummary(): List<String> {
        val out = LabsShellHelper.execShell("dumpsys batterystats --charged | grep -E '^\\s+Uid ' | head -n 15").stdout
        return out.lines().map { it.trim() }.filter { it.isNotBlank() }
    }

    fun getActiveWakelocks(): List<String> {
        val out = LabsShellHelper.execShell("dumpsys power | grep -A 20 'Wake Locks:'").stdout
        return out.lines().map { it.trim() }.filter { it.contains("PARTIAL_WAKE_LOCK") || it.contains("FULL_WAKE_LOCK") }.take(20)
    }

    fun setSteadySpeedMode(enabled: Boolean): Boolean =
        LabsShellHelper.runShizukuShell("cmd power set-fixed-performance-mode-enabled $enabled")

    fun runLittleBenchmark(context: Context): BenchmarkResult {
        // Single-core math score
        var sink = 0.0
        val singleNs = measureNanoTime {
            for (i in 1..600_000) sink += sqrt(i.toDouble())
        }
        val singleScore = (200_000_000_000.0 / singleNs.coerceAtLeast(1L)).toInt().coerceAtLeast(100)

        // Memory bandwidth (8 MB copy x 8)
        val sizeBytes = 8 * 1024 * 1024
        val src = ByteArray(sizeBytes) { (it % 127).toByte() }
        val dst = ByteArray(sizeBytes)
        val memNs = measureNanoTime {
            repeat(8) { System.arraycopy(src, 0, dst, 0, sizeBytes) }
        }
        val memGbPerSec = ((sizeBytes * 8.0) / 1e9) / (memNs.coerceAtLeast(1L) / 1e9)

        // Storage write/read speed (4 MB temp file)
        val tmp = File(context.cacheDir, "toolbox_bench.tmp")
        val chunk = ByteArray(4 * 1024 * 1024) { 42 }
        val ioNs = measureNanoTime {
            runCatching {
                tmp.writeBytes(chunk)
                tmp.readBytes()
                tmp.delete()
            }
        }
        val storageMbPerSec = (8.0) / (ioNs.coerceAtLeast(1L) / 1e9)
        if (sink == -1.0) println(sink)

        return BenchmarkResult(
            singleCoreScore = singleScore,
            multiCoreScore = (singleScore * Runtime.getRuntime().availableProcessors() * 0.72).toInt(),
            memoryGbPerSec = memGbPerSec,
            storageMbPerSec = storageMbPerSec,
        )
    }

    fun getLiveTcpConnections(context: Context): List<SocketEntry> {
        val pm = context.packageManager
        val out = LabsShellHelper.execShell("cat /proc/net/tcp /proc/net/tcp6").stdout
        if (out.isBlank()) return emptyList()
        val results = mutableListOf<SocketEntry>()
        out.lines().drop(1).forEach { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 8) return@forEach
            val state = parts[3]
            if (state != "01") return@forEach // ESTABLISHED
            val uid = parts[7].toIntOrNull() ?: return@forEach
            val rem = parts[2]
            val pkg = pm.getPackagesForUid(uid)?.firstOrNull() ?: "uid:$uid"
            results += SocketEntry(pkg, decodeHexEndpoint(rem))
        }
        return results.distinct().take(30)
    }

    private fun decodeHexEndpoint(raw: String): String {
        val parts = raw.split(":")
        if (parts.size != 2) return raw
        val port = parts[1].toIntOrNull(16) ?: 0
        val ipHex = parts[0]
        return if (ipHex.length == 8) {
            val octets = (6 downTo 0 step 2).map { ipHex.substring(it, it + 2).toInt(16) }
            "${octets.joinToString(".")}:$port"
        } else {
            "ipv6:$port"
        }
    }

    fun getDataUsageTopApps(context: Context, mobile: Boolean, days: Int = 7): List<Pair<String, Long>> {
        if (Build.VERSION.SDK_INT < 23) return emptyList()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        val pm = context.packageManager
        val end = System.currentTimeMillis()
        val start = end - TimeUnit.DAYS.toMillis(days.toLong().coerceIn(1L, 30L))
        @Suppress("DEPRECATION")
        val type = if (mobile) ConnectivityManager.TYPE_MOBILE else ConnectivityManager.TYPE_WIFI
        val totals = mutableMapOf<Int, Long>()
        runCatching {
            val stats = nsm.querySummary(type, null, start, end)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val bytes = bucket.rxBytes + bucket.txBytes
                totals[bucket.uid] = (totals[bucket.uid] ?: 0L) + bytes
            }
            stats.close()
        }
        return totals.entries
            .sortedByDescending { it.value }
            .take(25)
            .map { (uid, bytes) ->
                val pkg = pm.getPackagesForUid(uid)?.firstOrNull() ?: "UID $uid"
                val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
                label to bytes
            }
    }

    fun setRadio(radio: String, enabled: Boolean): Boolean = when (radio) {
        "wifi" -> LabsShellHelper.runShizukuShell("svc wifi ${if (enabled) "enable" else "disable"}")
        "data" -> LabsShellHelper.runShizukuShell("svc data ${if (enabled) "enable" else "disable"}")
        "bluetooth" -> LabsShellHelper.runShizukuShell("svc bluetooth ${if (enabled) "enable" else "disable"}")
        "airplane" -> LabsShellHelper.runShizukuShell("cmd connectivity airplane-mode ${if (enabled) "enable" else "disable"}")
        "location" -> LabsShellHelper.runShizukuShell("settings put secure location_mode ${if (enabled) "3" else "0"}")
        else -> false
    }

    fun setGentleAirplaneRadios(keepWifi: Boolean, keepBluetooth: Boolean, keepNfc: Boolean): Boolean {
        val radios = buildList {
            add("cell")
            if (!keepWifi) add("wifi")
            if (!keepBluetooth) add("bluetooth")
            if (!keepNfc) add("nfc")
            add("wimax")
        }.joinToString(",")
        return LabsShellHelper.runShizukuShell("settings put global airplane_mode_radios $radios")
    }

    data class BatteryFacts(
        val levelPct: Int,
        val statusLabel: String,
        val temperatureC: Float,
        val voltageMv: Int,
    )

    fun setPrivateDns(modeOrHost: String): Boolean {
        return when (modeOrHost) {
            "off" -> LabsShellHelper.runShizukuShell("settings put global private_dns_mode off")
            "opportunistic" -> LabsShellHelper.runShizukuShell("settings put global private_dns_mode opportunistic")
            else -> LabsShellHelper.runShizukuShell(
                "settings put global private_dns_mode hostname && " +
                    "settings put global private_dns_specifier $modeOrHost"
            )
        }
    }

    fun forceDeepDozeNow(): Boolean =
        LabsShellHelper.runShizukuShell("dumpsys deviceidle force-idle")

    fun readBatteryInfo(context: Context): BatteryFacts {
        val intent = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = intent?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, android.os.BatteryManager.BATTERY_STATUS_UNKNOWN)
        val statusLabel = when (status) {
            android.os.BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            android.os.BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            android.os.BatteryManager.BATTERY_STATUS_FULL -> "Full"
            else -> "Not charging"
        }
        val tempTenths = intent?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val voltage = intent?.getIntExtra(android.os.BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        return BatteryFacts(pct, statusLabel, tempTenths / 10f, voltage)
    }
}
