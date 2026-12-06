package moe.shizuku.manager.tether

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.telephony.TelephonyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.runShellCommand
import rikka.shizuku.Shizuku
import java.net.Inet4Address
import java.net.Inet6Address

data class TetherSettingsState(
    val tetherDunRequired: String?,
    val entitlementCheckState: String?,
    val tetherSupported: String?,
    val readable: Boolean
)

data class TetherNetworkDiagnostics(
    val connected: Boolean,
    val validated: Boolean?,
    val cellularUpstream: Boolean?,
    val activeTransports: List<String>,
    val interfaceName: String?,
    val carrierName: String?,
    val mobileNetworkType: String?,
    val ipv4Addresses: List<String>,
    val ipv6Addresses: List<String>,
    val dnsServers: List<String>,
    val gateway: String?
)

data class TetherOpResult(
    val success: Boolean,
    val message: String
)

object TetherManager {

    private const val NETWORK_TYPE_LTE_CA = 19

    private val GLOBAL_OVERRIDE_KEYS = listOf(
        "tether_dun_required",
        "tether_entitlement_check_state",
        "tether_supported"
    )

    fun isShizukuAvailable(): Boolean = Shizuku.pingBinder()

    fun isRootAvailable(): Boolean {
        return try {
            Shizuku.pingBinder() && Shizuku.getUid() == 0
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getTetherState(): TetherSettingsState = withContext(Dispatchers.IO) {
        val values = GLOBAL_OVERRIDE_KEYS.map { key ->
            runShellCommand("settings get global $key")
        }
        val readable = values.all { it != null }
        fun normalize(value: String?): String? =
            value?.trim()?.takeUnless { it.isBlank() || it == "null" }
        TetherSettingsState(
            tetherDunRequired = normalize(values[0]),
            entitlementCheckState = normalize(values[1]),
            tetherSupported = normalize(values[2]),
            readable = readable
        )
    }

    suspend fun getNetworkDiagnostics(context: Context): TetherNetworkDiagnostics =
        withContext(Dispatchers.IO) {
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            val network = connectivity?.activeNetwork
            val capabilities = if (connectivity != null && network != null) {
                connectivity.getNetworkCapabilities(network)
            } else {
                null
            }
            val linkProperties = if (connectivity != null && network != null) {
                connectivity.getLinkProperties(network)
            } else {
                null
            }
            val telephony = context.getSystemService(TelephonyManager::class.java)

            val networkType = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    telephony?.dataNetworkType
                } else {
                    telephony?.networkType
                }
            } catch (_: SecurityException) {
                null
            }

            val addresses = linkProperties?.linkAddresses.orEmpty().mapNotNull { it.address }
            val transports = buildList {
                if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) add("Mobile")
                if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) add("Wi-Fi")
                if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) add("Ethernet")
                if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) add("VPN")
            }

            TetherNetworkDiagnostics(
                connected = network != null && capabilities != null,
                validated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                cellularUpstream = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
                activeTransports = transports,
                interfaceName = linkProperties?.interfaceName,
                carrierName = try {
                    telephony?.networkOperatorName?.takeIf(String::isNotBlank)
                } catch (_: SecurityException) {
                    null
                },
                mobileNetworkType = networkType?.let(::mobileNetworkTypeName),
                ipv4Addresses = addresses.filterIsInstance<Inet4Address>().map { it.hostAddress.orEmpty() },
                ipv6Addresses = addresses.filterIsInstance<Inet6Address>().map { it.hostAddress.orEmpty() },
                dnsServers = linkProperties?.dnsServers.orEmpty().mapNotNull { it.hostAddress },
                gateway = linkProperties?.routes
                    ?.firstOrNull { it.isDefaultRoute }
                    ?.gateway
                    ?.hostAddress
            )
        }

    suspend fun removeGlobalOverrides(): TetherOpResult = withContext(Dispatchers.IO) {
        if (!isShizukuAvailable()) {
            return@withContext TetherOpResult(false, "Shizuku service is not running")
        }

        val results = GLOBAL_OVERRIDE_KEYS.map { key ->
            key to runShellCommand("settings delete global $key")
        }
        val failedKeys = results.filter { it.second == null }.map { it.first }
        if (failedKeys.isEmpty()) {
            TetherOpResult(
                true,
                "Local Android setting overrides removed. Carrier and system defaults now apply."
            )
        } else {
            TetherOpResult(
                false,
                "Could not remove all overrides (${failedKeys.joinToString()}). Refresh and retry."
            )
        }
    }

    private fun mobileNetworkTypeName(type: Int): String = when (type) {
        TelephonyManager.NETWORK_TYPE_NR -> "5G (NR)"
        TelephonyManager.NETWORK_TYPE_LTE,
        NETWORK_TYPE_LTE_CA -> "4G (LTE Advanced)"
        TelephonyManager.NETWORK_TYPE_HSPAP,
        TelephonyManager.NETWORK_TYPE_HSPA,
        TelephonyManager.NETWORK_TYPE_HSDPA,
        TelephonyManager.NETWORK_TYPE_HSUPA,
        TelephonyManager.NETWORK_TYPE_UMTS,
        TelephonyManager.NETWORK_TYPE_EVDO_0,
        TelephonyManager.NETWORK_TYPE_EVDO_A,
        TelephonyManager.NETWORK_TYPE_EVDO_B,
        TelephonyManager.NETWORK_TYPE_EHRPD -> "3G"
        TelephonyManager.NETWORK_TYPE_GPRS,
        TelephonyManager.NETWORK_TYPE_EDGE,
        TelephonyManager.NETWORK_TYPE_CDMA,
        TelephonyManager.NETWORK_TYPE_1xRTT,
        TelephonyManager.NETWORK_TYPE_IDEN -> "2G"
        TelephonyManager.NETWORK_TYPE_UNKNOWN -> "Unknown"
        else -> "Network type $type"
    }
}
