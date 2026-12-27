package moe.shizuku.manager.utils

import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.adb.AdbKey
import moe.shizuku.manager.adb.AdbPairingClient
import moe.shizuku.manager.adb.PreferenceAdbKeyStore
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.Collections
import java.util.UUID

/**
 * Manages multiple Shizuku server connections across devices.
 * Supports local device, USB-connected devices, and wireless ADB devices.
 */
object MultiDeviceShizukuManager {

    @Serializable
    data class ShizukuDevice(
        val id: String = UUID.randomUUID().toString(),
        val name: String,
        val host: String,
        val port: Int,
        val transport: TransportType,
        val lastConnected: Long = 0,
        val isActive: Boolean = false,
        val paired: Boolean = false,
        val authToken: String? = null,
    ) {
        val address: String get() = "$host:$port"
        val displayName: String get() = if (name.isNotBlank()) name else address
    }

    enum class PairingMode(val label: String) {
        AUTO("Auto (mDNS)"),
        MANUAL("Manual")
    }

    enum class TransportType {
        LOCAL("Local (Root)"),
        USB("USB Debugging"),
        WIRELESS("Wireless ADB"),
        TCP("TCP/IP"),
        UNKNOWN("Unknown");

        val label: String
        private constructor(label: String) { this.label = label }
    }

    private const val PREFS_NAME = "multi_device_shizuku"
    private const val KEY_DEVICES = "devices"
    private const val KEY_ACTIVE_DEVICE = "active_device_id"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = kotlinx.serialization.builtins.ListSerializer(ShizukuDevice.serializer())

    fun loadDevices(context: Context): List<ShizukuDevice> {
        val raw = prefs(context).getString(KEY_DEVICES, null) ?: return emptyList()
        return runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
    }

    fun saveDevices(context: Context, devices: List<ShizukuDevice>) {
        prefs(context).edit().putString(KEY_DEVICES, json.encodeToString(serializer, devices)).apply()
    }

    fun addDevice(context: Context, device: ShizukuDevice): List<ShizukuDevice> {
        val devices = loadDevices(context).filterNot { it.address == device.address } + device
        saveDevices(context, devices)
        return devices
    }

    fun removeDevice(context: Context, deviceId: String): List<ShizukuDevice> {
        val devices = loadDevices(context).filterNot { it.id == deviceId }
        saveDevices(context, devices)
        if (getActiveDeviceId(context) == deviceId) {
            setActiveDevice(context, null)
        }
        return devices
    }

    fun updateDevice(context: Context, deviceId: String, block: (ShizukuDevice) -> ShizukuDevice): List<ShizukuDevice> {
        val devices = loadDevices(context).map { if (it.id == deviceId) block(it) else it }
        saveDevices(context, devices)
        return devices
    }

    fun getActiveDeviceId(context: Context): String? {
        return prefs(context).getString(KEY_ACTIVE_DEVICE, null)
    }

    fun setActiveDevice(context: Context, deviceId: String?) {
        prefs(context).edit().putString(KEY_ACTIVE_DEVICE, deviceId).apply()
    }

    fun getActiveDevice(context: Context): ShizukuDevice? {
        val activeId = getActiveDeviceId(context)
        return activeId?.let { id -> loadDevices(context).firstOrNull { it.id == id } }
    }

    /**
     * Discovers Shizuku servers on the local network via mDNS/broadcast.
     * This is a simplified implementation - in production you'd use NSD or similar.
     */
    suspend fun discoverDevices(context: Context): List<ShizukuDevice> = withContext(Dispatchers.IO) {
        val discovered = mutableListOf<ShizukuDevice>()
        
        // Try to find local device
        val localDevice = getLocalDevice(context)
        if (localDevice != null) discovered.add(localDevice)

        // Scan local network concurrently with a bounded semaphore so discovery completes quickly
        val networkPrefix = getLocalNetworkPrefix(context)
        if (networkPrefix != null) {
            val commonPorts = listOf(5555, 5556, 5557, 5558, 5559, 5560, 5561, 5562, 5563, 5564, 5565)
            val semaphore = Semaphore(64)
            val found = coroutineScope {
                (1..254).flatMap { i ->
                    val ip = "$networkPrefix.$i"
                    commonPorts.map { port ->
                        async {
                            semaphore.withPermit {
                                if (isPortOpen(ip, port, 150)) {
                                    ShizukuDevice(
                                        name = "Device at $ip",
                                        host = ip,
                                        port = port,
                                        transport = TransportType.WIRELESS,
                                        paired = false,
                                    )
                                } else {
                                    null
                                }
                            }
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            discovered.addAll(found)
        }

        discovered
    }

    private fun getLocalDevice(context: Context): ShizukuDevice? {
        val shizukuRunning = ShizukuStateMachine.isRunning()
        val uid = try { rikka.shizuku.Shizuku.getUid() } catch (e: Exception) { -1 }
        
        if (shizukuRunning) {
            val transport = when {
                uid == 0 -> TransportType.LOCAL
                uid == 2000 -> TransportType.USB
                else -> TransportType.UNKNOWN
            }
            return ShizukuDevice(
                name = "This Device",
                host = "localhost",
                port = getLocalShizukuPort(context),
                transport = transport,
                paired = true,
                isActive = true,
            )
        }
        return null
    }

    private fun getLocalShizukuPort(context: Context): Int {
        // Try to get the port from settings
        val port = try {
            Settings.Global.getInt(context.contentResolver, "shizuku_port")
        } catch (e: Exception) {
            0
        }
        return if (port > 0) port else 12345 // Default Shizuku port
    }

    private fun getLocalNetworkPrefix(context: Context): String? {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
        val ipAddress = wifiManager.connectionInfo.ipAddress
        if (ipAddress == 0) return null
        
        val ipString = Formatter.formatIpAddress(ipAddress)
        val parts = ipString.split(".")
        return if (parts.size == 4) parts.take(3).joinToString(".") else null
    }

    private fun isPortOpen(host: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            java.net.Socket().use { socket ->
                socket.connect(java.net.InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    private val ADB_ADDRESS_REGEX = Regex("""^[a-zA-Z0-9.\-:\[\]]+:\d{1,5}$""")

    internal fun isValidAdbAddress(address: String): Boolean {
        val trimmed = address.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("-") || !ADB_ADDRESS_REGEX.matches(trimmed)) {
            return false
        }
        val port = trimmed.substringAfterLast(':').toIntOrNull() ?: return false
        return port in 1..65535
    }

    private fun runAdbCommand(action: String, address: String): Pair<Boolean, String> {
        if (!isValidAdbAddress(address)) return false to ""
        val process = ProcessBuilder("adb", action, address.trim())
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val finished = process.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            return false to output
        }
        return (process.exitValue() == 0) to output
    }

    /**
     * Attempts to connect to a remote Shizuku device via ADB TCP/IP.
     */
    suspend fun connectToDevice(context: Context, device: ShizukuDevice): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val (_, output) = runAdbCommand("connect", device.address)
            val success = "connected to" in output.lowercase() || "already connected" in output.lowercase()
            if (success) {
                updateDevice(context, device.id) { it.copy(paired = true, lastConnected = System.currentTimeMillis()) }
            }
            success
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Pairs with a Wireless Debugging device using OmniShizuku's built-in [AdbPairingClient]
     * (works with both auto-detected mDNS pairing ports and manually entered host/port).
     */
    suspend fun pairDevice(
        context: Context,
        host: String,
        port: Int,
        pairCode: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return@withContext false to "Wireless pairing requires Android 11+"
        }
        val cleanHost = host.trim()
        val cleanCode = pairCode.trim()
        if (!isValidAdbAddress("$cleanHost:$port")) {
            return@withContext false to "Invalid host or pairing port"
        }
        if (cleanCode.length != 6 || !cleanCode.all { it.isDigit() }) {
            return@withContext false to "Pairing code must be 6 digits"
        }
        return@withContext try {
            val key = AdbKey(PreferenceAdbKeyStore(ShizukuSettings.getPreferences()), "shizuku")
            val ok = AdbPairingClient(cleanHost, port, cleanCode, key).use { it.start() }
            if (ok) {
                true to "Paired with $cleanHost:$port"
            } else {
                false to "Pairing rejected (verify code and pairing port)"
            }
        } catch (e: Throwable) {
            false to (e.message?.takeIf { it.isNotBlank() } ?: "Pairing failed")
        }
    }

    /**
     * Disconnects from a remote device.
     */
    suspend fun disconnectDevice(context: Context, device: ShizukuDevice): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val (ok, _) = runAdbCommand("disconnect", device.address)
            if (ok) {
                updateDevice(context, device.id) { it.copy(paired = false) }
            }
            ok
        } catch (e: Exception) {
            false
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

/**
 * Health monitoring for Shizuku server.
 */
object ShizukuHealthMonitor {

    @Serializable
    data class HealthSnapshot(
        val timestamp: Long = System.currentTimeMillis(),
        val isRunning: Boolean,
        val uptimeMillis: Long,
        val memoryUsageMb: Long,
        val cpuUsagePercent: Float,
        val connectedClients: Int,
        val lastError: String? = null,
        val launchMethod: String? = null,
    )

    @Serializable
    data class HealthStats(
        val averageUptimeMinutes: Float,
        val crashCount: Int,
        val totalRuntimeHours: Float,
        val lastCrashTimestamp: Long? = null,
        val currentSessionStart: Long? = null,
    )

    private const val PREFS_NAME = "shizuku_health"
    private const val KEY_HISTORY = "health_history"
    private const val MAX_HISTORY_SIZE = 1000
    private const val KEY_SESSION_START = "session_start"
    private const val KEY_CRASH_COUNT = "crash_count"
    private const val KEY_TOTAL_RUNTIME = "total_runtime_ms"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val snapshotSerializer = kotlinx.serialization.builtins.ListSerializer(HealthSnapshot.serializer())

    fun recordHealthSnapshot(context: Context, snapshot: HealthSnapshot) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_HISTORY, null)
        val history = (raw?.let { runCatching { json.decodeFromString(snapshotSerializer, it) }.getOrNull() } ?: emptyList()).toMutableList()
        
        history.add(snapshot)
        if (history.size > MAX_HISTORY_SIZE) {
            history.removeAt(0)
        }
        
        prefs.edit().putString(KEY_HISTORY, json.encodeToString(snapshotSerializer, history)).apply()
        
        // Update session tracking
        if (snapshot.isRunning) {
            val sessionStart = prefs.getLong(KEY_SESSION_START, 0L)
            if (sessionStart == 0L) {
                prefs.edit().putLong(KEY_SESSION_START, snapshot.timestamp).apply()
            }
        } else {
            val sessionStart = prefs.getLong(KEY_SESSION_START, 0L)
            if (sessionStart > 0L) {
                val sessionDuration = (snapshot.timestamp - sessionStart).coerceAtLeast(0L)
                val totalRuntime = prefs.getLong(KEY_TOTAL_RUNTIME, 0L)
                prefs.edit()
                    .putLong(KEY_TOTAL_RUNTIME, totalRuntime + sessionDuration)
                    .putLong(KEY_SESSION_START, 0)
                    .apply()
            }
        }
    }

    fun recordCrash(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val crashCount = prefs.getInt(KEY_CRASH_COUNT, 0) + 1
        prefs.edit()
            .putInt(KEY_CRASH_COUNT, crashCount)
            .putLong(KEY_SESSION_START, 0)
            .apply()
    }

    fun getHealthHistory(context: Context): List<HealthSnapshot> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_HISTORY, null)
        return raw?.let { runCatching { json.decodeFromString(snapshotSerializer, it) }.getOrNull() } ?: emptyList()
    }

    fun getHealthStats(context: Context): HealthStats {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val history = getHealthHistory(context)
        val crashCount = prefs.getInt(KEY_CRASH_COUNT, 0)
        val totalRuntimeMs = prefs.getLong(KEY_TOTAL_RUNTIME, 0L)
        
        val runningSnapshots = history.filter { it.isRunning }
        val avgUptime = if (runningSnapshots.isNotEmpty()) {
            runningSnapshots.map { it.uptimeMillis }.average().toFloat() / 60000f // minutes
        } else 0f
        
        return HealthStats(
            averageUptimeMinutes = avgUptime,
            crashCount = crashCount,
            totalRuntimeHours = totalRuntimeMs / 3600000f,
            lastCrashTimestamp = history.lastOrNull { it.lastError != null }?.timestamp,
            currentSessionStart = if (ShizukuStateMachine.get() == ShizukuStateMachine.State.RUNNING) {
                prefs.getLong(KEY_SESSION_START, 0).takeIf { it > 0 }
            } else null,
        )
    }

    fun clearHistory(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove(KEY_HISTORY)
            .remove(KEY_CRASH_COUNT)
            .remove(KEY_TOTAL_RUNTIME)
            .remove(KEY_SESSION_START)
            .apply()
    }

    /**
     * Collects a health snapshot from the current Shizuku state.
     */
    suspend fun collectSnapshot(context: Context): HealthSnapshot {
        val isRunning = ShizukuStateMachine.isRunning()
        val uptime = if (isRunning) {
            val sessionStart = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getLong(KEY_SESSION_START, 0L)
            if (sessionStart > 0L) (System.currentTimeMillis() - sessionStart).coerceAtLeast(0L) else 0L
        } else 0L

        val launchMethod = when (ShizukuSettings.getRunningStartMethod()) {
            ShizukuSettings.StartMethod.ROOT -> "Root"
            ShizukuSettings.StartMethod.USB -> "USB"
            ShizukuSettings.StartMethod.WIRELESS -> "Wireless"
            ShizukuSettings.StartMethod.WIRELESS_NO_NETWORK -> "Wireless (No Network)"
            ShizukuSettings.StartMethod.SYSTEM -> "System"
            else -> "Unknown"
        }

        return HealthSnapshot(
            isRunning = isRunning,
            uptimeMillis = uptime,
            memoryUsageMb = getMemoryUsageMb(),
            cpuUsagePercent = getCpuUsagePercent(),
            connectedClients = getConnectedClients(context),
            launchMethod = launchMethod,
        )
    }

    private fun getMemoryUsageMb(): Long {
        val runtime = Runtime.getRuntime()
        return (runtime.totalMemory() - runtime.freeMemory()) / 1024 / 1024
    }

    private fun getCpuUsagePercent(): Float {
        // Simplified CPU usage - in real implementation you'd read /proc/stat
        return 0f
    }

    private fun getConnectedClients(context: Context): Int {
        // Count apps that have Shizuku permission
        try {
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            val packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            var count = 0
            for (pkg in packages) {
                if (pkg.requestedPermissions?.any { it == "moe.shizuku.manager.permission.USE_SHIZUKU" } == true) {
                    count++
                }
            }
            return count
        } catch (e: Exception) {
            return 0
        }
    }
}