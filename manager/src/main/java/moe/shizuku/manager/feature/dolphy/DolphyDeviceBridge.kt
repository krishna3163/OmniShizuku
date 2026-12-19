// SPDX-License-Identifier: GPL-3.0-or-later
// Adapted for OmniShizuku from Dolphy Enhanced v3.9-enhanced
// (https://github.com/cameleonnbss/dolphy-enhanced, commit 0d1ebd6c),
// originally based on Dolphy-App (https://github.com/unvoiddd/Dolphy-App).
// See THIRD_PARTY_NOTICES.md and LICENSE for GPL-3.0 terms.
// Modifications: Modified in PR #897: BLE/Wi-Fi bridges and IShizukuService.newProcess() shell execution with audit logging.

package moe.shizuku.manager.feature.dolphy

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Build
import android.os.ParcelFileDescriptor
import moe.shizuku.server.IShizukuService
import java.util.concurrent.TimeUnit
import android.provider.Settings
import com.topjohnwu.superuser.Shell
import moe.shizuku.manager.labs.common.EnvironmentSnapshot
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabCapabilityDetector
import moe.shizuku.manager.utils.ShizukuStateMachine
import org.json.JSONArray
import org.json.JSONObject
import rikka.shizuku.Shizuku

class DolphyDeviceBridge(
    private val context: Context,
    private val pluginId: String
) {
    private val activeBleCallbacks = linkedMapOf<String, ScanCallback>()

    private fun requirePerm(perm: String): Boolean =
        DolphyPermissionManager.isGranted(context, pluginId, perm)

    fun nfcCapabilitiesJson(): String {
        val adapter = NfcAdapter.getDefaultAdapter(context)
        return JSONObject()
            .put("available", adapter != null)
            .put("enabled", adapter?.isEnabled == true)
            .toString()
    }

    fun wifiIsEnabled(): Boolean {
        if (!requirePerm("wifi")) return false
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return wm?.isWifiEnabled == true
    }

    fun wifiIs5GHzBandSupported(): Boolean {
        if (!requirePerm("wifi")) return false
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return wm?.is5GHzBandSupported == true
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun wifiConnectionInfoJson(): String {
        if (!requirePerm("wifi")) {
            return JSONObject().put("ssid", "Permission required ('wifi')").put("ip", "0.0.0.0").put("linkSpeed", 0).put("rssi", -127).put("frequency", 0).toString()
        }
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return JSONObject().put("ssid", "Unavailable").put("ip", "0.0.0.0").put("linkSpeed", 0).put("rssi", -127).put("frequency", 0).toString()
        return runCatching {
            val info = wm.connectionInfo
            val ipInt = info?.ipAddress ?: 0
            val ip = String.format(
                "%d.%d.%d.%d",
                ipInt and 0xFF,
                (ipInt shr 8) and 0xFF,
                (ipInt shr 16) and 0xFF,
                (ipInt shr 24) and 0xFF
            )
            val rawSsid = info?.ssid?.trim('"').orEmpty()
            val ssid = if (rawSsid.isBlank() || rawSsid == "<unknown ssid>") "Not connected" else rawSsid
            JSONObject()
                .put("ssid", ssid)
                .put("bssid", info?.bssid ?: "")
                .put("ip", ip)
                .put("linkSpeed", info?.linkSpeed ?: 0)
                .put("rssi", info?.rssi ?: -127)
                .put("frequency", info?.frequency ?: 0)
                .toString()
        }.getOrElse {
            JSONObject().put("ssid", "Error: ${it.message}").put("ip", "0.0.0.0").put("linkSpeed", 0).put("rssi", -127).put("frequency", 0).toString()
        }
    }

    @Suppress("DEPRECATION")
    fun wifiStartScan(@Suppress("UNUSED_PARAMETER") ignoreThrottle: Boolean = true): Boolean {
        if (!requirePerm("wifi")) return false
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return false
        return runCatching { wm.startScan() }.getOrDefault(false)
    }

    fun wifiOpenSettings(): Boolean {
        return runCatching {
            val intent = Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun wifiScanResultsJson(limit: Int = 50, minRssi: Int = -100): String {
        if (!requirePerm("wifi") && !requirePerm("location")) return "[]"
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return "[]"
        val safeLimit = limit.coerceIn(1, 200)
        return runCatching {
            @Suppress("DEPRECATION")
            val results = wm.scanResults.orEmpty()
                .filter { it.level >= minRssi }
                .sortedByDescending { it.level }
                .take(safeLimit)
            val arr = JSONArray()
            results.forEach { r ->
                arr.put(
                    JSONObject()
                        .put("ssid", r.SSID ?: "")
                        .put("bssid", r.BSSID ?: "")
                        .put("rssi", r.level)
                        .put("frequency", r.frequency)
                        .put("channelWidth", if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) r.channelWidth else -1)
                        .put("capabilities", r.capabilities ?: "")
                )
            }
            arr.toString()
        }.getOrDefault("[]")
    }

    fun btIsEnabled(): Boolean {
        if (!requirePerm("bluetooth")) return false
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return bm?.adapter?.isEnabled == true
    }

    fun btLeScannerAvailable(): Boolean {
        if (!requirePerm("bluetooth")) return false
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return bm?.adapter?.bluetoothLeScanner != null
    }

    fun btCapabilitiesJson(): String {
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bm?.adapter
        val hasPerm = requirePerm("bluetooth")
        return JSONObject()
            .put("available", adapter != null)
            .put("enabled", hasPerm && adapter?.isEnabled == true)
            .put("leScanner", hasPerm && adapter?.bluetoothLeScanner != null)
            .put("offloadedScanBatching", hasPerm && runCatching { adapter?.isOffloadedScanBatchingSupported == true }.getOrDefault(false))
            .put("permissionGranted", hasPerm)
            .toString()
    }

    @SuppressLint("MissingPermission")
    fun bleStartScan(
        scanId: String,
        onDeviceJson: (String) -> Unit,
        maxResults: Int = 128
    ): Boolean {
        if (!requirePerm("bluetooth")) {
            DolphyAuditLogStore.log(context, pluginId, "BLE_SCAN_DENIED", "Bluetooth permission not granted for plugin", isError = true)
            return false
        }
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return false
        val scanner = bm.adapter?.bluetoothLeScanner ?: return false
        bleStopScan(scanId)

        var seenCount = 0
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                if (seenCount >= maxResults) return
                seenCount++
                val record = result.scanRecord
                val manufacturerArr = JSONArray()
                val mfgData = record?.manufacturerSpecificData
                if (mfgData != null) {
                    for (i in 0 until mfgData.size()) {
                        val id = mfgData.keyAt(i)
                        val bytes = mfgData.valueAt(i) ?: continue
                        val hex = bytes.joinToString("") { "%02X".format(it) }
                        manufacturerArr.put(JSONObject().put("id", id).put("hex", hex))
                    }
                }
                val serviceUuids = JSONArray()
                record?.serviceUuids?.forEach { serviceUuids.put(it.uuid.toString()) }
                val rawBytes = record?.bytes ?: ByteArray(0)
                val payload = JSONObject()
                    .put("name", runCatching { result.device?.name }.getOrNull() ?: record?.deviceName ?: "")
                    .put("address", result.device?.address ?: "unknown")
                    .put("rssi", result.rssi)
                    .put("connectable", if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) result.isConnectable else false)
                    .put("txPower", if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) result.txPower else (record?.txPowerLevel ?: 0))
                    .put("manufacturerData", manufacturerArr)
                    .put("manufacturerCount", manufacturerArr.length())
                    .put("serviceUuids", serviceUuids)
                    .put("serviceCount", serviceUuids.length())
                    .put("payloadBytes", rawBytes.size)
                    .put("raw", rawBytes.joinToString(" ") { "%02X".format(it) })
                    .toString()
                onDeviceJson(payload)
            }
        }
        return runCatching {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner.startScan(null, settings, callback)
            activeBleCallbacks[scanId] = callback
            true
        }.getOrElse {
            DolphyAuditLogStore.log(context, pluginId, "BLE_SCAN_ERROR", it.message ?: it.javaClass.simpleName, isError = true)
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun bleStopScan(scanId: String) {
        val cb = activeBleCallbacks.remove(scanId) ?: return
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return
        runCatching { bm.adapter?.bluetoothLeScanner?.stopScan(cb) }
    }

    fun stopAllBleScans() {
        activeBleCallbacks.keys.toList().forEach(::bleStopScan)
    }

    fun locationIsEnabled(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) lm.isLocationEnabled
        else lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
    }

    fun irHasEmitter(): Boolean {
        val ir = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
        return ir?.hasIrEmitter() == true
    }

    fun hasFeature(featureName: String): Boolean =
        runCatching { context.packageManager.hasSystemFeature(featureName) }.getOrDefault(false)

    fun hasCamera(): Boolean = hasFeature(PackageManager.FEATURE_CAMERA_ANY)

    fun rootAvailable(): Boolean {
        if (!requirePerm("root")) return false
        return runCatching { Shell.getShell().isRoot }.getOrDefault(false)
    }

    fun shizukuAvailable(): Boolean {
        if (!requirePerm("shizuku")) return false
        return runCatching { ShizukuStateMachine.isRunning() || Shizuku.pingBinder() }.getOrDefault(false)
    }

    /**
     * Executes a shell command strictly respecting granted plugin permissions.
     * Never silently falls back from privileged `root`/`shizuku` execution to unprivileged `sh`.
     */
    fun executePrivilegedShell(mode: String, command: String): String {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return ""
        return when (mode) {
            "root" -> {
                if (!requirePerm("root")) {
                    throw SecurityException("Plugin '$pluginId' does not have 'root' permission granted.")
                }
                if (!runCatching { Shell.getShell().isRoot }.getOrDefault(false)) {
                    throw IllegalStateException("Root shell is unavailable on this device.")
                }
                DolphyAuditLogStore.log(context, pluginId, "ROOT_EXEC", "cmd=${trimmed.take(120)}")
                val res = Shell.cmd(trimmed).exec()
                (res.out + res.err).joinToString("\n").take(8192)
            }
            "shizuku" -> {
                if (!requirePerm("shizuku")) {
                    DolphyAuditLogStore.log(context, pluginId, "SHIZUKU_EXEC_DENIED", "Missing 'shizuku' plugin permission", isError = true)
                    throw SecurityException("Plugin '$pluginId' does not have 'shizuku' permission granted.")
                }
                if (runCatching { Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED }.getOrDefault(true)) {
                    DolphyAuditLogStore.log(context, pluginId, "SHIZUKU_EXEC_DENIED", "Host app lacks Shizuku permission", isError = true)
                    throw SecurityException("Shizuku permission is not granted to OmniShizuku.")
                }
                val binder = runCatching { Shizuku.getBinder() }.getOrNull()
                    ?: throw IllegalStateException("Shizuku service binder is unavailable.")
                if (!binder.isBinderAlive || !binder.pingBinder()) {
                    throw IllegalStateException("Shizuku service is not running.")
                }
                DolphyAuditLogStore.log(context, pluginId, "SHIZUKU_EXEC", "cmd=${trimmed.take(120)}")
                val service = IShizukuService.Stub.asInterface(binder)
                val process = service.newProcess(arrayOf("sh", "-c", trimmed), null, null)
                try {
                    val finished = process.waitForTimeout(10L, TimeUnit.SECONDS.name)
                    val out = runCatching {
                        ParcelFileDescriptor.AutoCloseInputStream(process.inputStream)
                            .bufferedReader()
                            .use { it.readText() }
                    }.getOrDefault("")
                    val err = runCatching {
                        ParcelFileDescriptor.AutoCloseInputStream(process.errorStream)
                            .bufferedReader()
                            .use { it.readText() }
                    }.getOrDefault("")
                    if (!finished) {
                        throw IllegalStateException("Shizuku command timed out after 10s.")
                    }
                    listOf(out, err).filter { it.isNotBlank() }.joinToString("\n").take(8192)
                } finally {
                    runCatching { process.destroy() }
                }
            }
            else -> {
                if (!requirePerm("shell") && !requirePerm("shizuku") && !requirePerm("root")) {
                    throw SecurityException("Plugin '$pluginId' does not have shell execution permission.")
                }
                runCatching {
                    val proc = ProcessBuilder("sh", "-c", trimmed)
                        .redirectErrorStream(true)
                        .start()
                    val out = proc.inputStream.bufferedReader().readText()
                    proc.waitFor()
                    out.take(4096)
                }.getOrElse { "Error: ${it.message}" }
            }
        }
    }

    fun deviceInfoJson(): String = JSONObject()
        .put("androidVersion", Build.VERSION.RELEASE)
        .put("sdkInt", Build.VERSION.SDK_INT)
        .put("manufacturer", Build.MANUFACTURER)
        .put("model", Build.MODEL)
        .put("abi", Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown")
        .toString()

    companion object {
        suspend fun buildCapabilityMatrix(context: Context): List<DolphyCapabilityRow> {
            val env: EnvironmentSnapshot = LabCapabilityDetector.snapshot(context)
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val btAdapter = bm?.adapter
            val nfcAdapter = NfcAdapter.getDefaultAdapter(context)
            val irManager = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

            return listOf(
                DolphyCapabilityRow(
                    capability = "BLE & Bluetooth",
                    backend = "Android BluetoothAdapter / BluetoothLeScanner",
                    available = btAdapter != null,
                    statusDetail = when {
                        btAdapter == null -> "No Bluetooth adapter"
                        btAdapter.isEnabled -> "Enabled (BLE scanner ${if (btAdapter.bluetoothLeScanner != null) "ready" else "unavailable"})"
                        else -> "Adapter present (currently disabled)"
                    }
                ),
                DolphyCapabilityRow(
                    capability = "NFC & RFID Reference",
                    backend = "Android NfcAdapter + Reference Catalog",
                    available = nfcAdapter != null,
                    statusDetail = when {
                        nfcAdapter == null -> "No NFC hardware (Reference catalog still available)"
                        nfcAdapter.isEnabled -> "NFC hardware enabled"
                        else -> "NFC hardware present (disabled in Settings)"
                    }
                ),
                DolphyCapabilityRow(
                    capability = "Infrared (IR) Blaster",
                    backend = "Android ConsumerIrManager",
                    available = irManager?.hasIrEmitter() == true,
                    statusDetail = if (irManager?.hasIrEmitter() == true) "Built-in IR emitter ready"
                    else "No built-in IR blaster on this device (Remote catalog browsing only)"
                ),
                DolphyCapabilityRow(
                    capability = "Wi-Fi & LAN Diagnostics",
                    backend = "Android WifiManager / ConnectivityManager",
                    available = wm != null,
                    statusDetail = if (wm?.isWifiEnabled == true) "Wi-Fi enabled" else "Wi-Fi disabled or unavailable"
                ),
                DolphyCapabilityRow(
                    capability = "Privileged Shell (Shizuku / Root / ADB)",
                    backend = "OmniShizuku Shizuku & libsu Root",
                    available = ExecutionMode.SHIZUKU in env.availableModes || ExecutionMode.ROOT in env.availableModes,
                    statusDetail = env.availableModes.joinToString { it.displayName }
                ),
                DolphyCapabilityRow(
                    capability = "AI Module Generator",
                    backend = "User-configured OpenAI / Ollama endpoint",
                    available = true,
                    statusDetail = "Requires user-supplied endpoint & API key (stored via EncryptedSharedPreferences)"
                )
            )
        }
    }
}
