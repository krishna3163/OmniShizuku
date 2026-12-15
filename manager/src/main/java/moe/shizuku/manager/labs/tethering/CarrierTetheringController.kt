package moe.shizuku.manager.labs.tethering

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityDetector
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.tether.TetherManager
import moe.shizuku.manager.utils.runShellCommand
import java.net.NetworkInterface

object CarrierTetheringController {

    private const val PREFS = "omnishizuku_labs_tethering"
    private const val KEY_AUTO = "tether_auto_v1"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun loadAutomationConfig(context: Context): TetheringAutomationConfig {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_AUTO, null)
            ?: return TetheringAutomationConfig()
        return runCatching { json.decodeFromString(TetheringAutomationConfig.serializer(), raw) }
            .getOrDefault(TetheringAutomationConfig())
    }

    fun saveAutomationConfig(context: Context, config: TetheringAutomationConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_AUTO, json.encodeToString(TetheringAutomationConfig.serializer(), config))
            .apply()
    }

    suspend fun checkCapability(context: Context): LabCapability =
        LabCapabilityDetector.checkTool(
            context = context,
            toolId = LabToolId.CARRIER_TETHERING,
            preferredModes = listOf(ExecutionMode.SHIZUKU, ExecutionMode.ROOT, ExecutionMode.STANDARD_API)
        )

    suspend fun loadDashboard(context: Context): TetheringDashboardState = withContext(Dispatchers.IO) {
        val tetherSettings = TetherManager.getTetherState()
        val networkDiag = TetherManager.getNetworkDiagnostics(context)
        val interfaces = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList()
                ?.filter { it.isUp && !it.isLoopback }
                ?.map { it.name }
                ?: emptyList()
        }.getOrDefault(emptyList())

        val wifiHotspotActive = isWifiApEnabled(context) || interfaces.any { it.startsWith("ap") || it.startsWith("swlan") }
        val usbActive = interfaces.any { it.startsWith("rndis") || it.startsWith("usb") }
        val btActive = interfaces.any { it.startsWith("bt-pan") }
        val ethActive = interfaces.any { it.startsWith("eth") }

        val clients = queryConnectedClients()
        val carrier = readCarrierInfo(context, tetherSettings.tetherDunRequired, tetherSettings.entitlementCheckState, tetherSettings.tetherSupported, networkDiag.mobileNetworkType)

        // Never read or log hotspot password
        val ssid = readHotspotSsid(context)
        val band = if (wifiHotspotActive) "2.4 / 5 GHz (OS Managed)" else null
        val security = if (wifiHotspotActive) "WPA2/WPA3 (OS Managed)" else null

        TetheringDashboardState(
            wifiHotspotActive = wifiHotspotActive,
            usbTetheringActive = usbActive,
            bluetoothTetheringActive = btActive,
            ethernetTetheringActive = ethActive,
            hotspotSsid = ssid,
            hotspotBand = band,
            hotspotSecurity = security,
            activeInterfaces = interfaces,
            connectedClients = clients,
            carrierInfo = carrier
        )
    }

    private fun isWifiApEnabled(context: Context): Boolean {
        val wm = context.applicationContext.getSystemService(WifiManager::class.java) ?: return false
        return runCatching {
            val method = wm.javaClass.getMethod("isWifiApEnabled")
            method.invoke(wm) as? Boolean ?: false
        }.getOrDefault(false)
    }

    private fun readHotspotSsid(context: Context): String? {
        val wm = context.applicationContext.getSystemService(WifiManager::class.java) ?: return null
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val cfg = wm.javaClass.getMethod("getSoftApConfiguration").invoke(wm)
                cfg?.javaClass?.getMethod("getSsid")?.invoke(cfg) as? String
            } else {
                @Suppress("DEPRECATION")
                val cfg = wm.javaClass.getMethod("getWifiApConfiguration").invoke(wm)
                (cfg as? android.net.wifi.WifiConfiguration)?.SSID
            }
        }.getOrNull()
    }

    private fun queryConnectedClients(): List<TetherClientInfo> {
        val output = runShellCommand("ip neigh show") ?: return emptyList()
        return parseIpNeighOutput(output)
    }

    internal fun parseIpNeighOutput(output: String): List<TetherClientInfo> {
        return output.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split(Regex("\\s+"))
                if (parts.size < 4) return@mapNotNull null
                val ip = parts[0]
                val devIdx = parts.indexOf("dev")
                val llIdx = parts.indexOf("lladdr")
                val iface = if (devIdx >= 0 && devIdx + 1 < parts.size) parts[devIdx + 1] else "unknown"
                val mac = if (llIdx >= 0 && llIdx + 1 < parts.size) parts[llIdx + 1] else null
                val state = parts.last()
                if (mac == null || state.equals("FAILED", ignoreCase = true) || state.equals("INCOMPLETE", ignoreCase = true)) {
                    return@mapNotNull null
                }
                if (!iface.startsWith("ap") && !iface.startsWith("wlan") && !iface.startsWith("rndis") && !iface.startsWith("bt-pan")) {
                    return@mapNotNull null
                }
                TetherClientInfo(
                    ipAddress = ip,
                    macAddress = mac,
                    interfaceName = iface,
                    state = state
                )
            }
            .toList()
    }

    private fun readCarrierInfo(
        context: Context,
        dunRequired: String?,
        entitlementState: String?,
        tetherSupported: String?,
        mobileNetworkType: String?
    ): CarrierReadOnlyInfo {
        val tm = context.getSystemService(TelephonyManager::class.java)
        val simStateLabel = when (tm?.simState) {
            TelephonyManager.SIM_STATE_READY -> "Ready"
            TelephonyManager.SIM_STATE_ABSENT -> "No SIM"
            TelephonyManager.SIM_STATE_PIN_REQUIRED -> "PIN Required"
            TelephonyManager.SIM_STATE_PUK_REQUIRED -> "PUK Required"
            TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "Network Locked"
            else -> "Unknown"
        }
        val subCount = if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            runCatching { context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoCount }.getOrNull()
        } else {
            null
        }
        return CarrierReadOnlyInfo(
            carrierName = runCatching { tm?.simOperatorName?.takeIf { it.isNotBlank() } }.getOrNull(),
            simStateLabel = simStateLabel,
            networkOperator = runCatching { tm?.networkOperatorName?.takeIf { it.isNotBlank() } }.getOrNull(),
            mobileNetworkType = mobileNetworkType,
            subscriptionCount = subCount,
            tetherDunRequired = dunRequired,
            entitlementCheckState = entitlementState,
            tetherSupported = tetherSupported
        )
    }

    fun openOfficialTetherSettings(context: Context) {
        val tetherIntent = Intent().apply {
            setClassName("com.android.settings", "com.android.settings.TetherSettings")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(tetherIntent) }.isFailure) {
            val fallback = Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(fallback) }
        }
    }
}
