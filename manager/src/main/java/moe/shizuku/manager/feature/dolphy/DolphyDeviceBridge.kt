package moe.shizuku.manager.feature.dolphy

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Build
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

    @SuppressLint("MissingPermission")
    fun wifiScanResultsJson(): String {
        if (!requirePerm("wifi") && !requirePerm("location")) return "[]"
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return "[]"
        return runCatching {
            @Suppress("DEPRECATION")
            val results = wm.scanResults.orEmpty().sortedByDescending { it.level }.take(50)
            val arr = JSONArray()
            results.forEach { r ->
                arr.put(
                    JSONObject()
                        .put("ssid", r.SSID ?: "")
                        .put("bssid", r.BSSID ?: "")
                        .put("rssi", r.level)
                        .put("frequency", r.frequency)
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
