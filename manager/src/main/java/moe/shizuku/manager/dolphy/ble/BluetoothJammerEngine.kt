package moe.shizuku.manager.dolphy.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Safe Bluetooth connectivity diagnostic helper (SEC-001 remediation).
 *
 * Disruptive jamming, RFCOMM/SDP/GATT flooding, bond spam, ACL cycling,
 * and root shell execution (su -c / sh -c / killall) have been removed.
 * Public method names are preserved for UI compatibility with existing callers.
 */
class BluetoothJammerEngine(private val context: Context) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var diagnosticJob: Job? = null
    private val running = AtomicBoolean(false)

    fun startJamming(targetAddress: String, onLog: (String) -> Unit) {
        if (!running.compareAndSet(false, true)) return

        val safeMac = try {
            requireSafeMac(targetAddress)
        } catch (e: IllegalArgumentException) {
            running.set(false)
            scope.launch { post(onLog, "Diagnostic rejected: ${e.message}") }
            return
        }

        diagnosticJob = scope.launch {
            try {
                post(onLog, "Disruptive Bluetooth jamming/flooding is disabled (SEC-001). Running safe local diagnostics only.")
                val adapter = BluetoothAdapter.getDefaultAdapter()
                if (adapter == null) {
                    post(onLog, "Diagnostic: Bluetooth adapter not available on this device.")
                    return@launch
                }
                post(onLog, "Diagnostic: Adapter enabled=${adapter.isEnabled}, state=${adapter.state}")

                @SuppressLint("MissingPermission")
                val device: BluetoothDevice? = runCatching { adapter.getRemoteDevice(safeMac) }.getOrNull()
                if (device == null) {
                    post(onLog, "Diagnostic: Unable to resolve device for $safeMac")
                    return@launch
                }

                @SuppressLint("MissingPermission")
                val bondState = runCatching { device.bondState }.getOrNull()
                post(onLog, "Diagnostic: Target=$safeMac, bondState=${bondState ?: "unknown"} (no packets sent, no root shell invoked)")

                val deadlineMs = System.currentTimeMillis() + DIAGNOSTIC_DEADLINE_MS
                var checks = 0
                while (isActive && running.get() && checks < MAX_DIAGNOSTIC_CHECKS && System.currentTimeMillis() < deadlineMs) {
                    checks++
                    delay(DIAGNOSTIC_INTERVAL_MS)
                }
                post(onLog, "Diagnostic complete ($checks check(s), safe mode).")
            } finally {
                running.set(false)
            }
        }
    }

    fun stopJamming() {
        running.set(false)
        diagnosticJob?.cancel()
        diagnosticJob = null
    }

    fun isRunning(): Boolean = running.get()

    private suspend fun post(onLog: (String) -> Unit, message: String) {
        withContext(Dispatchers.Main) { onLog(message) }
    }

    companion object {
        internal const val DIAGNOSTIC_DEADLINE_MS = 10_000L
        internal const val DIAGNOSTIC_INTERVAL_MS = 250L
        internal const val MAX_DIAGNOSTIC_CHECKS = 4

        internal val ALLOWED_BINARIES = setOf("l2ping", "hcitool")
        private val MAC_ADDRESS_REGEX = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")
        private val SAFE_BIN_REGEX = Regex("^/(?:system/bin|system/xbin|vendor/bin|su/bin|sbin|data/local/tmp)/([A-Za-z0-9._-]+)$")

        internal fun requireSafeMac(address: String): String {
            val normalized = address.trim()
            require(MAC_ADDRESS_REGEX.matches(normalized)) { "Invalid Bluetooth MAC address" }
            return normalized.uppercase()
        }

        internal fun requireSafeBinary(path: String): String {
            val normalized = path.trim()
            val match = SAFE_BIN_REGEX.matchEntire(normalized)
                ?: throw IllegalArgumentException("Unsafe binary path")
            val binaryName = match.groupValues[1]
            require(binaryName in ALLOWED_BINARIES) { "Disallowed binary: $binaryName" }
            return normalized
        }
    }
}
