package moe.shizuku.manager.labs.localvpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import java.net.Inet4Address
import java.net.Inet6Address
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LocalVpnDiagnostics {

    fun isOtherVpnActive(context: Context, selfVpnActive: Boolean): Boolean {
        if (selfVpnActive) return false
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    fun activeTransportLabel(context: Context): String {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return "Unavailable"
        val network = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(network) ?: return "Unknown"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Other"
        }
    }

    fun getSystemDnsServers(context: Context): List<String> {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return emptyList()
        val network = cm.activeNetwork ?: return emptyList()
        val props = cm.getLinkProperties(network) ?: return emptyList()
        return props.dnsServers.mapNotNull { it.hostAddress }.filter { it.isNotBlank() }
    }

    fun snapshot(context: Context, config: LocalVpnConfig, runtime: LocalVpnRuntimeState): LocalVpnDiagnosticsSnapshot {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val activeNet = cm?.activeNetwork
        val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
        val linkProps = activeNet?.let { cm.getLinkProperties(it) }
        val addrs = linkProps?.linkAddresses?.map { it.address }.orEmpty()
        val hasIpv4 = addrs.any { it is Inet4Address && !it.isLoopbackAddress }
        val hasIpv6 = addrs.any { it is Inet6Address && !it.isLoopbackAddress }
        val uptime = runtime.connectedSinceMs?.let { (System.currentTimeMillis() - it).coerceAtLeast(0L) } ?: 0L

        return LocalVpnDiagnosticsSnapshot(
            timestampMs = System.currentTimeMillis(),
            tunnelState = runtime.tunnelState,
            engineCapability = runtime.engineCapability,
            networkTransport = activeTransportLabel(context),
            networkValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            captivePortal = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true,
            ipv4Available = hasIpv4,
            ipv6Available = hasIpv6,
            otherVpnActive = isOtherVpnActive(context, runtime.tunnelState.isActive),
            dnsMode = config.dnsMode,
            dnsResolverLabel = runtime.activeDnsLabel,
            encryptedDnsVerified = runtime.encryptedDnsVerified,
            fallbackActive = runtime.fallbackActive,
            lastDnsLatencyMs = runtime.lastDnsLatencyMs,
            mtu = config.mtu,
            uptimeMs = uptime,
            counters = runtime.counters,
            recentHandovers = runtime.handovers.takeLast(12)
        )
    }

    fun buildRedactedReport(snapshot: LocalVpnDiagnosticsSnapshot): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US)
        return buildString {
            appendLine("=== OmniShizuku Local VPN Lab — Redacted Diagnostics ===")
            appendLine("Generated: ${formatter.format(Date(snapshot.timestampMs))}")
            appendLine("Android API: ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
            appendLine("Tunnel State: ${snapshot.tunnelState.label}")
            appendLine("Engine Mode: ${snapshot.engineCapability.label}")
            appendLine("Transport: ${snapshot.networkTransport} (validated=${snapshot.networkValidated}, captivePortal=${snapshot.captivePortal})")
            appendLine("IP Availability: IPv4=${snapshot.ipv4Available}, IPv6=${snapshot.ipv6Available}")
            appendLine("Other VPN Active: ${snapshot.otherVpnActive}")
            appendLine("DNS Mode: ${snapshot.dnsMode.label} (${snapshot.dnsResolverLabel})")
            appendLine("Encrypted DNS Verified: ${snapshot.encryptedDnsVerified}")
            appendLine("Fallback Active: ${snapshot.fallbackActive}")
            appendLine("Last DNS Latency: ${snapshot.lastDnsLatencyMs?.let { "${it} ms" } ?: "Not measured"}")
            appendLine("TUN MTU: ${snapshot.mtu}")
            appendLine("Uptime: ${formatDuration(snapshot.uptimeMs)}")
            appendLine("Counters (actual):")
            appendLine("  DNS total=${snapshot.counters.dnsQueriesTotal}, allowed=${snapshot.counters.dnsQueriesAllowed}, blocked=${snapshot.counters.dnsQueriesBlocked}, cacheHits=${snapshot.counters.dnsCacheHits}, failures=${snapshot.counters.dnsFailures}")
            appendLine("  Packets in=${snapshot.counters.packetsIn}, out=${snapshot.counters.packetsOut}")
            appendLine("  Bytes in=${snapshot.counters.bytesIn}, out=${snapshot.counters.bytesOut}")
            appendLine("Recent Handovers: ${snapshot.recentHandovers.size}")
            appendLine("Note: Packet payloads, DNS query logs, and package names are intentionally omitted.")
        }
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "0s"
        val totalSec = ms / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return buildString {
            if (h > 0) append("${h}h ")
            if (m > 0 || h > 0) append("${m}m ")
            append("${s}s")
        }.trim()
    }

    fun formatBytes(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
