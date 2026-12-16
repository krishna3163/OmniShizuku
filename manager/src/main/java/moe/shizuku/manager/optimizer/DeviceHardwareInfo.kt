package moe.shizuku.manager.optimizer

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.view.Display
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.ShizukuStateMachine
import rikka.shizuku.Shizuku
import java.io.File
import kotlin.math.roundToInt

data class DisplayModeInfo(
    val widthPx: Int,
    val heightPx: Int,
    val supportedRefreshRatesHz: List<Int>,
    val currentRefreshRateHz: Int,
    val densityDpi: Int
)

data class StorageInfo(
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long
) {
    val usedPercent: Int
        get() = if (totalBytes > 0) ((usedBytes * 100) / totalBytes).toInt().coerceIn(0, 100) else 0
}

data class DeviceHardwareProfile(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val apiLevel: Int,
    val securityPatch: String,
    val kernelVersion: String,
    val cpuInfo: String,
    val gpuInfo: String,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val storage: StorageInfo,
    val display: DisplayModeInfo,
    val batteryHealthLabel: String,
    val batteryCycleCount: Int?,
    val authorizationStatus: String,
    val appUid: Int,
    val shizukuUid: Int?
)

object DeviceHardwareInfo {

    suspend fun collect(context: Context): DeviceHardwareProfile = withContext(Dispatchers.IO) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)

        val storage = readStorageInfo()
        val display = readDisplayInfo(context)
        val (batHealth, batCycles) = readBatteryDetails(context)

        val shizukuRunning = runCatching { ShizukuStateMachine.isRunning() || Shizuku.pingBinder() }.getOrDefault(false)
        val shizukuUid = if (shizukuRunning) runCatching { Shizuku.getUid() }.getOrNull() else null
        val rootActive = runCatching { Shell.getShell().isRoot }.getOrDefault(false)
        val authStatus = when {
            rootActive -> "Root (su)"
            shizukuRunning && shizukuUid == 0 -> "Shizuku (Root UID 0)"
            shizukuRunning && shizukuUid == 2000 -> "Shizuku (ADB Shell UID 2000)"
            shizukuRunning -> "Shizuku (UID ${shizukuUid ?: "?"})"
            else -> "Unprivileged (Standard App)"
        }

        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
        } else null
        val abis = Build.SUPPORTED_ABIS.joinToString(", ")
        val cores = Runtime.getRuntime().availableProcessors()
        val cpuSummary = buildString {
            if (soc != null) append("$soc · ")
            append("$cores cores ($abis)")
        }

        val gpuSummary = readGpuName() ?: "Hardware GPU (OpenGL ES)"

        DeviceHardwareProfile(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercaseChar() },
            model = Build.MODEL,
            androidVersion = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH.ifBlank { "Unknown" },
            kernelVersion = readKernelVersion(),
            cpuInfo = cpuSummary,
            gpuInfo = gpuSummary,
            totalRamBytes = mi.totalMem,
            availableRamBytes = mi.availMem,
            storage = storage,
            display = display,
            batteryHealthLabel = batHealth,
            batteryCycleCount = batCycles,
            authorizationStatus = authStatus,
            appUid = Process.myUid(),
            shizukuUid = shizukuUid
        )
    }

    fun readStorageInfo(): StorageInfo {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.totalBytes
            val free = stat.availableBytes
            StorageInfo(
                totalBytes = total,
                freeBytes = free,
                usedBytes = (total - free).coerceAtLeast(0L)
            )
        }.getOrDefault(StorageInfo(0L, 0L, 0L))
    }

    fun readDisplayInfo(context: Context): DisplayModeInfo {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display: Display? = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val metrics = context.resources.displayMetrics
        val mode = display?.mode
        val width = mode?.physicalWidth ?: metrics.widthPixels
        val height = mode?.physicalHeight ?: metrics.heightPixels
        val currentHz = display?.refreshRate?.roundToInt() ?: 60
        val supportedRates = display?.supportedModes
            ?.map { it.refreshRate.roundToInt() }
            ?.distinct()
            ?.sorted()
            ?: listOf(currentHz)

        return DisplayModeInfo(
            widthPx = width,
            heightPx = height,
            supportedRefreshRatesHz = supportedRates,
            currentRefreshRateHz = currentHz,
            densityDpi = metrics.densityDpi
        )
    }

    private fun readBatteryDetails(context: Context): Pair<String, Int?> {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val healthInt = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthLabel = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Unspecified Failure"
            else -> "Unknown"
        }

        var cycles: Int? = null
        if (Build.VERSION.SDK_INT >= 34) {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val prop = runCatching { bm?.getIntProperty(8) }.getOrNull() // BATTERY_PROPERTY_CYCLE_COUNT = 8
            if (prop != null && prop >= 0 && prop != Int.MIN_VALUE) {
                cycles = prop
            }
        }
        if (cycles == null) {
            cycles = runCatching {
                File("/sys/class/power_supply/battery/cycle_count")
                    .takeIf { it.isFile && it.canRead() }
                    ?.readText()?.trim()?.toIntOrNull()
            }.getOrNull()
        }
        return healthLabel to cycles
    }

    private fun readKernelVersion(): String {
        val proc = runCatching {
            File("/proc/version").takeIf { it.canRead() }?.readText()?.trim()
        }.getOrNull()
        if (!proc.isNullOrBlank()) {
            val match = Regex("Linux version (\\S+)").find(proc)
            if (match != null) return match.groupValues[1]
        }
        return System.getProperty("os.version") ?: "Unknown"
    }

    private fun readGpuName(): String? {
        val kgsl = runCatching {
            File("/sys/class/kgsl/kgsl-3d0/gpu_model").takeIf { it.canRead() }?.readText()?.trim()
        }.getOrNull()
        if (!kgsl.isNullOrBlank()) return kgsl

        val devfreq = File("/sys/class/devfreq").listFiles()?.firstOrNull {
            val n = it.name.lowercase()
            n.contains("gpu") || n.contains("mali") || n.contains("kgsl")
        }
        return devfreq?.name
    }

    /** Computes scaled width/height pairs (e.g., 90%, 85%, 75%) from native resolution. */
    fun computeScaledResolution(nativeWidth: Int, nativeHeight: Int, scalePercent: Int): Pair<Int, Int> {
        val factor = scalePercent.coerceIn(50, 100) / 100f
        val w = ((nativeWidth * factor).roundToInt() / 2) * 2
        val h = ((nativeHeight * factor).roundToInt() / 2) * 2
        return w.coerceAtLeast(360) to h.coerceAtLeast(640)
    }
}
