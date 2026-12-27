package moe.shizuku.manager.telemetry

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

enum class TelemetryHealth(val label: String) {
    OPTIMAL("Optimal"),
    WARM("Warm"),
    HIGH("High Load")
}

data class TelemetryEvent(
    val timestampMs: Long,
    val source: String,
    val message: String,
    val exitCode: Int = 0,
    val durationMs: Long? = null
)

data class TelemetrySensors(
    val lightLux: Float? = null,
    val accelMagnitude: Float? = null,
    val proximityCm: Float? = null,
    val pressureHpa: Float? = null
)

data class TelemetrySnapshot(
    val ramPercent: Float = 0f,
    val ramUsedMb: Long = 0L,
    val ramTotalMb: Long = 0L,
    val storagePercent: Float = 0f,
    val storageUsedGb: Float = 0f,
    val storageTotalGb: Float = 0f,
    val batteryPercent: Int = 0,
    val batteryTempC: Float = 0f,
    val batteryVoltageMv: Int = 0,
    val batteryCurrentMa: Int = 0,
    val batteryWatts: Float = 0f,
    val chargingSource: String = "Battery",
    val isCharging: Boolean = false,
    val thermalStatusLabel: String = "Normal",
    val networkType: String = "Offline",
    val cpuCores: Int = 1,
    val uptimeMs: Long = 0L,
    val refreshRateHz: Int = 60,
    val shizukuRunning: Boolean = false,
    val binderLatencyMs: Long = 0L,
    val binderLatencyMsFloat: Float = 0f,
    val health: TelemetryHealth = TelemetryHealth.OPTIMAL,
    val activeContext: String = "Home",
    val ramHistory: List<Float> = emptyList(),
    val tempHistory: List<Float> = emptyList(),
    val latencyHistory: List<Float> = emptyList(),
    val activityBuckets: List<Int> = List(7) { 0 },
    val sampledAtMs: Long = System.currentTimeMillis()
)

/**
 * 100% local, on-device telemetry collector and redacted event log store for OmniShizuku.
 * Nothing is ever uploaded off-device; all data stays in memory / local SharedPreferences
 * unless the user explicitly copies a redacted report.
 */
object OmniTelemetryEngine {

    private const val PREFS_NAME = "omni_telemetry_prefs"
    private const val KEY_STRIP_ENABLED = "telemetry_strip_enabled"
    private const val MAX_HISTORY = 24
    private const val MAX_EVENTS = 80

    private val phoneRegex = Regex("""(?<!\d)\+?\d[\d\s\-()]{7,}\d(?!\d)""")
    private val emailRegex = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val ipv4Regex = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")

    private val _snapshot = MutableStateFlow(TelemetrySnapshot())
    val snapshot: StateFlow<TelemetrySnapshot> = _snapshot.asStateFlow()

    private val _events = MutableStateFlow<List<TelemetryEvent>>(emptyList())
    val events: StateFlow<List<TelemetryEvent>> = _events.asStateFlow()

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val eventBuffer = CopyOnWriteArrayList<TelemetryEvent>()
    private val ramRing = ArrayDeque<Float>()
    private val tempRing = ArrayDeque<Float>()
    private val latencyRing = ArrayDeque<Float>()
    private val bucketCounts = IntArray(7) { 0 }
    private var lastBucketMinute: Long = System.currentTimeMillis() / 60_000L
    private val ringLock = Any()
    private val eventLock = Any()
    @Volatile
    private var lastContext: String = "Home"

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean(KEY_STRIP_ENABLED, false)
    }

    fun isEnabled(context: Context): Boolean {
        init(context)
        return _enabled.value
    }

    fun setEnabled(context: Context, value: Boolean) {
        init(context)
        _enabled.value = value
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_STRIP_ENABLED, value)
            .apply()
        recordEvent("Telemetry", if (value) "Local telemetry strip enabled" else "Local telemetry strip hidden")
    }

    fun setActiveContext(label: String) {
        if (label.isNotBlank() && label != lastContext) {
            lastContext = label
            synchronized(ringLock) {
                rotateBucketsIfNeededLocked()
                bucketCounts[6] = (bucketCounts[6] + 1).coerceAtMost(99)
            }
            recordEvent("Nav", "Opened $label")
        }
    }

    fun recordEvent(
        source: String,
        message: String,
        exitCode: Int = 0,
        durationMs: Long? = null
    ) {
        val redacted = redact(message)
        val entry = TelemetryEvent(
            timestampMs = System.currentTimeMillis(),
            source = source.take(20),
            message = redacted.take(260),
            exitCode = exitCode,
            durationMs = durationMs
        )
        val snapshotEvents = synchronized(eventLock) {
            eventBuffer.add(0, entry)
            while (eventBuffer.size > MAX_EVENTS) {
                eventBuffer.removeAt(eventBuffer.lastIndex)
            }
            eventBuffer.toList()
        }
        synchronized(ringLock) {
            rotateBucketsIfNeededLocked()
            bucketCounts[6] = (bucketCounts[6] + 1).coerceAtMost(99)
        }
        _events.value = snapshotEvents
    }

    fun recordTrace(source: String, action: String, durationMs: Long, success: Boolean) {
        recordEvent(
            source = source,
            message = "$action (${if (success) "ok" else "failed"})",
            exitCode = if (success) 0 else 1,
            durationMs = durationMs
        )
    }

    fun clearEvents() {
        synchronized(eventLock) {
            eventBuffer.clear()
        }
        synchronized(ringLock) {
            for (i in bucketCounts.indices) bucketCounts[i] = 0
        }
        _events.value = emptyList()
    }

    private fun rotateBucketsIfNeededLocked(nowMs: Long = System.currentTimeMillis()) {
        val currentMinute = nowMs / 60_000L
        val elapsedMinutes = (currentMinute - lastBucketMinute).toInt()
        if (elapsedMinutes <= 0) return
        if (elapsedMinutes >= bucketCounts.size) {
            for (i in bucketCounts.indices) bucketCounts[i] = 0
        } else {
            for (i in 0 until bucketCounts.size - elapsedMinutes) {
                bucketCounts[i] = bucketCounts[i + elapsedMinutes]
            }
            for (i in bucketCounts.size - elapsedMinutes until bucketCounts.size) {
                bucketCounts[i] = 0
            }
        }
        lastBucketMinute = currentMinute
    }

    fun sample(context: Context, activeContext: String = lastContext): TelemetrySnapshot {
        init(context)
        lastContext = activeContext
        val app = context.applicationContext

        // 1. RAM
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        if (am != null) runCatching { am.getMemoryInfo(mi) }
        val totalRam = mi.totalMem.coerceAtLeast(1L)
        val usedRam = (totalRam - mi.availMem).coerceAtLeast(0L)
        val ramPct = (usedRam.toFloat() / totalRam.toFloat()).coerceIn(0f, 1f)

        // 2. Storage
        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val totalStorage = stat?.totalBytes?.coerceAtLeast(1L) ?: 1L
        val availStorage = stat?.availableBytes?.coerceAtLeast(0L) ?: 0L
        val usedStorage = (totalStorage - availStorage).coerceAtLeast(0L)
        val storagePct = (usedStorage.toFloat() / totalStorage.toFloat()).coerceIn(0f, 1f)

        // 3. Battery, Power & Thermal
        val batIntent = runCatching {
            app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val batteryPct = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 0
        val tempTenths = batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10f
        val voltageMv = (batIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0).coerceAtLeast(0)
        val status = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = batIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargingSource = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> if (charging) "Charging" else "Battery"
        }
        val bm = app.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val rawCurrent = runCatching {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        }.getOrDefault(0)
        val currentMa = if (abs(rawCurrent) > 15_000) rawCurrent / 1000 else rawCurrent
        val watts = (abs(currentMa) * voltageMv) / 1_000_000f

        // 4. Platform thermal status (API 29+)
        val thermalStatusLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
            when (runCatching { pm?.currentThermalStatus }.getOrNull()) {
                PowerManager.THERMAL_STATUS_NONE -> "Normal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Emergency"
                else -> "Normal"
            }
        } else {
            when {
                tempC >= 42f -> "Severe"
                tempC >= 37f -> "Moderate"
                else -> "Normal"
            }
        }

        // 5. Network transport (local only — never collects IP/SSID)
        val networkType = runCatching {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val active = cm?.activeNetwork
            val caps = active?.let { cm.getNetworkCapabilities(it) }
            when {
                caps == null -> "Offline"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                else -> "Connected"
            }
        }.getOrDefault("Offline")

        // 6. Refresh rate (Hz), CPU cores, uptime
        val hz = runCatching {
            val wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            @Suppress("DEPRECATION")
            val display = wm?.defaultDisplay
            display?.refreshRate?.toInt()?.coerceAtLeast(30) ?: 60
        }.getOrDefault(60)
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val uptimeMs = SystemClock.elapsedRealtime().coerceAtLeast(0L)

        // 7. Shizuku binder ping latency (sub-millisecond precision)
        val t0 = SystemClock.elapsedRealtimeNanos()
        val shizukuAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val latencyNanos = (SystemClock.elapsedRealtimeNanos() - t0).coerceAtLeast(0L)
        val latencyMsFloat = latencyNanos / 1_000_000f
        val latencyMs = (latencyNanos / 1_000_000L).coerceAtLeast(0L)

        // 8. Health verdict
        val health = when {
            tempC >= 42f || ramPct >= 0.90f || thermalStatusLabel in setOf("Severe", "Critical", "Emergency") ->
                TelemetryHealth.HIGH
            tempC >= 37f || ramPct >= 0.78f || thermalStatusLabel in setOf("Light", "Moderate") ->
                TelemetryHealth.WARM
            else -> TelemetryHealth.OPTIMAL
        }

        // Rolling history rings (synchronized: multiple collectors can sample on Dispatchers.IO)
        val (ramHist, tempHist, latencyHist, buckets) = synchronized(ringLock) {
            rotateBucketsIfNeededLocked()
            pushRing(ramRing, ramPct)
            pushRing(tempRing, tempC, clampUnit = false)
            pushRing(latencyRing, latencyMsFloat, clampUnit = false)
            arrayOf(
                ramRing.toList(),
                tempRing.toList(),
                latencyRing.toList(),
                bucketCounts.toList()
            )
        }

        val snap = TelemetrySnapshot(
            ramPercent = ramPct,
            ramUsedMb = usedRam / (1024L * 1024L),
            ramTotalMb = totalRam / (1024L * 1024L),
            storagePercent = storagePct,
            storageUsedGb = usedStorage / (1024f * 1024f * 1024f),
            storageTotalGb = totalStorage / (1024f * 1024f * 1024f),
            batteryPercent = batteryPct,
            batteryTempC = tempC,
            batteryVoltageMv = voltageMv,
            batteryCurrentMa = currentMa,
            batteryWatts = watts,
            chargingSource = chargingSource,
            isCharging = charging,
            thermalStatusLabel = thermalStatusLabel,
            networkType = networkType,
            cpuCores = cpuCores,
            uptimeMs = uptimeMs,
            refreshRateHz = hz,
            shizukuRunning = shizukuAlive,
            binderLatencyMs = latencyMs,
            binderLatencyMsFloat = latencyMsFloat,
            health = health,
            activeContext = activeContext,
            ramHistory = ramHist.filterIsInstance<Float>(),
            tempHistory = tempHist.filterIsInstance<Float>(),
            latencyHistory = latencyHist.filterIsInstance<Float>(),
            activityBuckets = buckets.filterIsInstance<Int>(),
            sampledAtMs = System.currentTimeMillis()
        )
        _snapshot.value = snap
        return snap
    }

    private fun pushRing(ring: ArrayDeque<Float>, value: Float, clampUnit: Boolean = true) {
        val stored = if (clampUnit) value.coerceIn(0f, 1f) else value
        ring.addLast(stored)
        while (ring.size > MAX_HISTORY) {
            ring.removeFirst()
        }
    }

    fun formatLatency(ms: Float): String = when {
        ms < 10f -> "%.2f ms".format(Locale.ROOT, ms)
        else -> "%.0f ms".format(Locale.ROOT, ms)
    }

    fun formatUptime(uptimeMs: Long): String {
        val totalMin = (uptimeMs / 60_000L).coerceAtLeast(0L)
        val hours = totalMin / 60L
        val mins = totalMin % 60L
        return if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
    }

    fun redact(raw: String): String = raw
        .replace(emailRegex, "[email]")
        .replace(ipv4Regex, "[ip]")
        .replace(phoneRegex, "[redacted]")

    fun buildRedactedReport(context: Context): String {
        val snap = _snapshot.value
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.ROOT)
        return buildString {
            appendLine("OmniShizuku Local Telemetry Report")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT})")
            appendLine("Active Screen: ${snap.activeContext}")
            appendLine("Health: ${snap.health.label} (Thermal: ${snap.thermalStatusLabel})")
            appendLine("Shizuku: ${if (snap.shizukuRunning) "Running (${formatLatency(snap.binderLatencyMsFloat)} ping)" else "Stopped"}")
            appendLine("RAM: ${(snap.ramPercent * 100).toInt()}% (${snap.ramUsedMb} / ${snap.ramTotalMb} MB)")
            appendLine("Storage: ${(snap.storagePercent * 100).toInt()}% (${"%.1f".format(Locale.ROOT, snap.storageUsedGb)} / ${"%.1f".format(Locale.ROOT, snap.storageTotalGb)} GB)")
            appendLine(
                "Battery: ${snap.batteryPercent}% · ${"%.1f".format(Locale.ROOT, snap.batteryTempC)}°C · " +
                    "${snap.batteryVoltageMv} mV · ${snap.batteryCurrentMa} mA (${"%.1f".format(Locale.ROOT, snap.batteryWatts)} W, ${snap.chargingSource})"
            )
            appendLine("Display: ${snap.refreshRateHz} Hz · CPU: ${snap.cpuCores} cores · Network: ${snap.networkType} · Uptime: ${formatUptime(snap.uptimeMs)}")
            appendLine()
            appendLine("Recent Redacted Events (${eventBuffer.size}):")
            eventBuffer.take(25).forEach { ev ->
                val dur = ev.durationMs?.let { " [${it}ms]" } ?: ""
                appendLine("${fmt.format(Date(ev.timestampMs))} [exit ${ev.exitCode}] ${ev.source}: ${ev.message}$dur")
            }
        }.trim()
    }

    fun copyReportToClipboard(context: Context) {
        val report = buildRedactedReport(context)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("OmniShizuku Telemetry", report))
    }
}
