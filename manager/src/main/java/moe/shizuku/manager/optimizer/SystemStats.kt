package moe.shizuku.manager.optimizer

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One core's clock, as the kernel reports it. */
data class CoreClock(val index: Int, val currentMhz: Int, val maxMhz: Int?)

data class CpuState(
    /** Busy time as a share of all CPU time since the previous reading. */
    val usagePercent: Int,
    val cores: List<CoreClock>,
    val governor: String?
) {
    val minMhz: Int? get() = cores.minOfOrNull { it.currentMhz }
    val maxMhz: Int? get() = cores.maxOfOrNull { it.currentMhz }
    val peakMhz: Int? get() = cores.mapNotNull { it.maxMhz }.maxOrNull()
}

data class GpuState(
    val currentMhz: Int?,
    val maxMhz: Int?,
    val governor: String?,
    /** Only some Adreno kernels publish a busy percentage. */
    val busyPercent: Int?
)

data class MemoryState(
    val totalKb: Long,
    val availableKb: Long,
    val swapTotalKb: Long,
    val swapFreeKb: Long,
    val zramUsedKb: Long?,
    val zramOriginalKb: Long?,
    /** Memory stall time over the last 10 seconds, from /proc/pressure/memory. */
    val pressurePercent: Float?
) {
    val usedKb: Long get() = (totalKb - availableKb).coerceAtLeast(0)
    val usedPercent: Int get() = if (totalKb > 0) ((usedKb * 100) / totalKb).toInt() else 0
}

data class ThermalState(
    val hottestC: Float?,
    val zones: List<Pair<String, Float>>,
    /** PowerManager thermal status: 0 none ... 6 shutdown. */
    val status: Int
)

data class BatteryState(
    val level: Int,
    val temperatureC: Float?,
    val charging: Boolean,
    val health: Int,
    val currentMa: Int?
)

data class SystemSnapshot(
    val cpu: CpuState,
    val gpu: GpuState,
    val memory: MemoryState,
    val thermal: ThermalState,
    val battery: BatteryState,
    val uptimeMillis: Long
)

/**
 * What the phone is doing right now, read from the files the kernel publishes.
 *
 * Everything here is world-readable on a stock Android - `/proc/stat`, `/proc/meminfo`, the
 * cpufreq and thermal sysfs trees - so the dashboard needs neither Shizuku nor root. That is also
 * the limit of it: things the kernel does not publish (per-process GPU use, real frames per
 * second) are simply not shown rather than guessed at.
 */
object SystemStats {

    private const val CPU_ROOT = "/sys/devices/system/cpu"

    /** The previous /proc/stat totals, so usage is a difference rather than a lifetime average. */
    @Volatile private var lastTotal = 0L
    @Volatile private var lastIdle = 0L

    suspend fun snapshot(context: Context): SystemSnapshot = withContext(Dispatchers.IO) {
        val battery = readBattery(context)
        SystemSnapshot(
            cpu = readCpu(),
            gpu = readGpu(),
            memory = readMemory(),
            thermal = readThermal(context, battery.temperatureC),
            battery = battery,
            uptimeMillis = SystemClock.elapsedRealtime()
        )
    }

    private fun readCpu(): CpuState {
        val (total, idle) = readCpuTimes()
        val usage = if (lastTotal > 0 && total > lastTotal) {
            val totalDelta = total - lastTotal
            val idleDelta = idle - lastIdle
            (((totalDelta - idleDelta) * 100) / totalDelta).toInt().coerceIn(0, 100)
        } else {
            0
        }
        lastTotal = total
        lastIdle = idle

        val cores = ArrayList<CoreClock>()
        File(CPU_ROOT).listFiles()?.forEach { dir ->
            val index = dir.name.removePrefix("cpu").toIntOrNull() ?: return@forEach
            val base = "$CPU_ROOT/${dir.name}/cpufreq"
            val current = readLong("$base/scaling_cur_freq")?.div(1000)?.toInt()
                ?: return@forEach
            val max = readLong("$base/cpuinfo_max_freq")?.div(1000)?.toInt()
            cores.add(CoreClock(index, current, max))
        }

        // On Android 8+ SELinux blocks /proc/stat for untrusted_app, so readCpuTimes() returns 0.
        // Fall back to live cpufreq utilization across cores so CPU telemetry still updates.
        val effectiveUsage = if (total > 0L) {
            usage
        } else {
            val ratios = cores.mapNotNull { c ->
                val max = c.maxMhz?.takeIf { it > 0 } ?: return@mapNotNull null
                ((c.currentMhz.toFloat() / max.toFloat()) * 100f).coerceIn(0f, 100f)
            }
            if (ratios.isNotEmpty()) ratios.average().toInt().coerceIn(0, 100) else 0
        }

        return CpuState(
            usagePercent = effectiveUsage,
            cores = cores.sortedBy { it.index },
            governor = readText("$CPU_ROOT/cpu0/cpufreq/scaling_governor")
        )
    }

    /** Total and idle jiffies from the first line of /proc/stat. */
    private fun readCpuTimes(): Pair<Long, Long> {
        val line = runCatching {
            File("/proc/stat").useLines { lines -> lines.firstOrNull { it.startsWith("cpu ") } }
        }.getOrNull() ?: return 0L to 0L

        val parts = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
        if (parts.size < 4) return 0L to 0L
        // Fields: user nice system idle iowait irq softirq steal. Idle is idle + iowait; a core
        // waiting on IO is not doing work, and counting it as busy is how a phone at rest reports
        // 40% CPU.
        val idle = parts[3] + (parts.getOrNull(4) ?: 0)
        return parts.sum() to idle
    }

    private fun readGpu(): GpuState {
        // Mali and most modern kernels: a devfreq node whose name says it is the GPU.
        val devfreq = File("/sys/class/devfreq")
        devfreq.listFiles()?.forEach { node ->
            val name = node.name.lowercase()
            if (!name.contains("gpu") && !name.contains("mali") && !name.contains("kgsl")) {
                return@forEach
            }
            val current = readLong("${node.path}/cur_freq")?.div(1_000_000)?.toInt()
            if (current == null) return@forEach
            return GpuState(
                currentMhz = current,
                maxMhz = readLong("${node.path}/max_freq")?.div(1_000_000)?.toInt(),
                governor = readText("${node.path}/governor"),
                busyPercent = null
            )
        }

        // Adreno: the clock is published in Hz and the load as "12 %".
        val clock = readLong("/sys/class/kgsl/kgsl-3d0/gpuclk")?.div(1_000_000)?.toInt()
            ?: return GpuState(null, null, null, null)
        return GpuState(
            currentMhz = clock,
            maxMhz = readLong("/sys/class/kgsl/kgsl-3d0/max_gpuclk")?.div(1_000_000)?.toInt(),
            governor = readText("/sys/class/kgsl/kgsl-3d0/devfreq/governor")
                ?: readText("/sys/class/kgsl/kgsl-3d0/pwrscale/trustzone/governor"),
            busyPercent = readText("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage")
                ?.filter { it.isDigit() }
                ?.toIntOrNull()
        )
    }

    private fun readMemory(): MemoryState {
        val meminfo = runCatching {
            File("/proc/meminfo").useLines { lines ->
                lines.mapNotNull { line ->
                    val parts = line.split(':')
                    if (parts.size != 2) null else parts[0].trim() to
                        parts[1].trim().removeSuffix("kB").trim().toLongOrNull()
                }.toMap()
            }
        }.getOrDefault(emptyMap())

        val zram = readZram()
        return MemoryState(
            totalKb = meminfo["MemTotal"] ?: 0,
            availableKb = meminfo["MemAvailable"] ?: meminfo["MemFree"] ?: 0,
            swapTotalKb = meminfo["SwapTotal"] ?: 0,
            swapFreeKb = meminfo["SwapFree"] ?: 0,
            zramUsedKb = zram?.first,
            zramOriginalKb = zram?.second,
            pressurePercent = readPressure()
        )
    }

    /** (used, original) from zram's mm_stat, in kilobytes, when zram is in use. */
    private fun readZram(): Pair<Long, Long>? {
        val fields = readText("/sys/block/zram0/mm_stat")
            ?.split(Regex("\\s+"))
            ?.mapNotNull { it.toLongOrNull() }
            ?: return null
        // orig_data_size compr_data_size mem_used_total: bytes.
        if (fields.size < 3) return null
        val original = fields[0] / 1024
        val used = fields[2] / 1024
        return used to original
    }

    private fun readPressure(): Float? {
        val line = readText("/proc/pressure/memory") ?: return null
        val avg10 = line.substringAfter("avg10=", "").substringBefore(' ')
        return avg10.toFloatOrNull()
    }

    private val IGNORED_THERMAL_TOKENS = listOf(
        "dummy", "virtual", "stub", "test", "trip", "invalid", "unknown"
    )

    internal fun normalizeThermalReading(raw: Long): Float? {
        if (raw <= 0L) return null
        val celsius = when {
            raw >= 1000L -> raw / 1000f   // millidegree Celsius (standard Linux/Android sysfs)
            raw >= 110L -> raw / 10f      // decidegree Celsius (e.g. MTK/Exynos/PMIC zones)
            else -> raw.toFloat()         // whole-degree Celsius
        }
        // Reject sentinel/absent/outlier readings outside realistic smartphone bounds.
        return if (celsius <= 0f || celsius > 105f) null else celsius
    }

    private fun isIgnoredThermalZone(zoneType: String): Boolean {
        val lower = zoneType.lowercase()
        return IGNORED_THERMAL_TOKENS.any { lower.contains(it) }
    }

    private fun readThermal(context: Context, batteryTempC: Float? = null): ThermalState {
        val zones = ArrayList<Pair<String, Float>>()
        File("/sys/class/thermal").listFiles()?.forEach { dir ->
            if (!dir.name.startsWith("thermal_zone")) return@forEach
            val name = readText("${dir.path}/type") ?: dir.name
            if (isIgnoredThermalZone(name)) return@forEach
            val value = readLong("${dir.path}/temp") ?: return@forEach
            val celsius = normalizeThermalReading(value) ?: return@forEach
            zones.add(name to celsius)
        }

        // Fall back to BatteryManager temperature when sysfs thermal zones are blocked or empty.
        if (zones.isEmpty() && batteryTempC != null && batteryTempC > 0f && batteryTempC <= 105f) {
            zones.add("battery" to batteryTempC)
        }

        val status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
                    ?.currentThermalStatus ?: 0
            }.getOrDefault(0)
        } else {
            0
        }

        val hottest = zones.maxByOrNull { it.second }?.second
        return ThermalState(
            hottestC = hottest,
            zones = zones.sortedByDescending { it.second }.take(6),
            status = status
        )
    }

    private fun readBattery(context: Context): BatteryState {
        val sticky = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = (sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val rawTemp = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?: Int.MIN_VALUE

        val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val currentMa = runCatching {
            battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        }.getOrNull()?.takeIf { it != Int.MIN_VALUE && it != 0 }?.div(1000)

        return BatteryState(
            level = if (level >= 0) (level * 100) / scale else -1,
            temperatureC = if (rawTemp == Int.MIN_VALUE) null else rawTemp / 10f,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                plugged != 0,
            health = sticky?.getIntExtra(
                BatteryManager.EXTRA_HEALTH,
                BatteryManager.BATTERY_HEALTH_UNKNOWN
            ) ?: BatteryManager.BATTERY_HEALTH_UNKNOWN,
            currentMa = currentMa
        )
    }

    /** The governors this kernel offers for the CPU, from cpufreq's own list. */
    fun availableCpuGovernors(): List<String> =
        readText("$CPU_ROOT/cpu0/cpufreq/scaling_available_governors")
            ?.split(Regex("\\s+"))
            ?.filter { it.isNotBlank() }
            ?: emptyList()

    fun currentCpuGovernor(): String? = readText("$CPU_ROOT/cpu0/cpufreq/scaling_governor")

    fun hasGpuDevfreq(): Boolean = readGpu().currentMhz != null

    fun hasPressure(): Boolean = readPressure() != null

    fun hasZram(): Boolean = readZram() != null

    fun thermalZoneCount(): Int = runCatching {
        File("/sys/class/thermal").listFiles()?.count { it.name.startsWith("thermal_zone") } ?: 0
    }.getOrDefault(0)

    private fun readText(path: String): String? = runCatching {
        val text = File(path).readText().trim()
        text.ifEmpty { null }
    }.getOrNull()

    private fun readLong(path: String): Long? = readText(path)?.toLongOrNull()
}
