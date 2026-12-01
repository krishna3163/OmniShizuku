package moe.shizuku.manager.dns

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.DnsHostnameValidator
import moe.shizuku.manager.utils.runShellCommand
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException

object PrivateDnsManager {

    enum class DnsMode(val modeKey: String, val title: String) {
        OFF("off", "Off"),
        AUTOMATIC("opportunistic", "Automatic"),
        CUSTOM("hostname", "Private DNS Provider Hostname")
    }

    data class Configuration(
        val mode: DnsMode,
        val hostname: String?
    )

    data class HealthReport(
        val configuration: Configuration?,
        val configurationValid: Boolean,
        val privateDnsActive: Boolean?,
        val activeProviderHostname: String?,
        val successfulLookups: Int,
        val lookupCount: Int,
        val medianLookupLatencyMs: Long?,
        val ipv4Resolved: Boolean,
        val ipv6Resolved: Boolean
    )

    suspend fun getCurrentConfiguration(): Configuration? = withContext(Dispatchers.IO) {
        readCurrentConfiguration()
    }

    private fun readCurrentConfiguration(): Configuration? {
        val out = runShellCommand("settings get global private_dns_mode")?.trim()
            ?: return null
        val mode = DnsMode.entries.firstOrNull { it.modeKey == out } ?: return null
        val host = runShellCommand("settings get global private_dns_specifier")?.trim()
            ?: return null
        return Configuration(
            mode = mode,
            hostname = host.takeUnless { it.isBlank() || it == "null" }
        )
    }

    suspend fun getCurrentMode(): DnsMode =
        getCurrentConfiguration()?.mode ?: DnsMode.AUTOMATIC

    suspend fun getCurrentHostname(): String? =
        getCurrentConfiguration()?.hostname

    suspend fun diagnose(context: Context): HealthReport = withContext(Dispatchers.IO) {
        val configuration = readCurrentConfiguration()
        val configurationValid = configuration != null &&
            (configuration.mode != DnsMode.CUSTOM ||
                DnsHostnameValidator.normalize(configuration.hostname.orEmpty()) != null)

        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val activeNetwork = connectivity?.activeNetwork
        val linkProperties = if (connectivity != null && activeNetwork != null) {
            connectivity.getLinkProperties(activeNetwork)
        } else {
            null
        }
        val privateDnsActive = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && linkProperties != null
        ) {
            linkProperties.isPrivateDnsActive
        } else {
            null
        }
        val activeProviderHostname = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        ) {
            linkProperties?.privateDnsServerName
        } else {
            null
        }

        val probeHosts = listOf("example.com", "example.org", "iana.org")
        val lookupTimes = mutableListOf<Long>()
        var ipv4Resolved = false
        var ipv6Resolved = false
        for (host in probeHosts) {
            val startedAt = SystemClock.elapsedRealtime()
            try {
                val addresses = InetAddress.getAllByName(host)
                lookupTimes += SystemClock.elapsedRealtime() - startedAt
                ipv4Resolved = ipv4Resolved || addresses.any { it is Inet4Address }
                ipv6Resolved = ipv6Resolved || addresses.any { it is Inet6Address }
            } catch (_: UnknownHostException) {
                // A failed probe is reflected by the success count in the health report.
            }
        }
        val sortedTimes = lookupTimes.sorted()
        val medianLookupLatencyMs = sortedTimes.takeIf { it.isNotEmpty() }?.let {
            it[it.size / 2]
        }

        HealthReport(
            configuration = configuration,
            configurationValid = configurationValid,
            privateDnsActive = privateDnsActive,
            activeProviderHostname = activeProviderHostname,
            successfulLookups = lookupTimes.size,
            lookupCount = probeHosts.size,
            medianLookupLatencyMs = medianLookupLatencyMs,
            ipv4Resolved = ipv4Resolved,
            ipv6Resolved = ipv6Resolved
        )
    }

    suspend fun applyDns(mode: DnsMode, hostname: String? = null): Boolean = withContext(Dispatchers.IO) {
        val normalizedHost = if (mode == DnsMode.CUSTOM) {
            hostname?.let(DnsHostnameValidator::normalize) ?: return@withContext false
        } else {
            null
        }

        val previousMode = runShellCommand("settings get global private_dns_mode")?.trim()
        val previousHostRaw = runShellCommand("settings get global private_dns_specifier")?.trim()
            ?.takeUnless { it.isNullOrBlank() || it == "null" }
        val previousHost = previousHostRaw?.let(DnsHostnameValidator::normalize)
        if (previousMode !in setOf("off", "hostname", "opportunistic") ||
            (previousHostRaw != null && previousHost == null)
        ) {
            return@withContext false
        }

        fun commandSucceeded(command: String): Boolean =
            runShellCommand(command) != null

        val hostApplied = normalizedHost == null ||
            commandSucceeded("settings put global private_dns_specifier $normalizedHost")
        val modeApplied = hostApplied &&
            commandSucceeded("settings put global private_dns_mode ${mode.modeKey}")
        if (!modeApplied) {
            // Settings are two independent keys. Restore both when either write fails so a
            // failed provider change cannot leave the device in a half-applied state.
            commandSucceeded("settings put global private_dns_mode $previousMode")
            if (previousHost == null) {
                commandSucceeded("settings delete global private_dns_specifier")
            } else {
                commandSucceeded("settings put global private_dns_specifier $previousHost")
            }
            return@withContext false
        }

        val verifiedMode = runShellCommand("settings get global private_dns_mode")?.trim()
        val verifiedHost = runShellCommand("settings get global private_dns_specifier")?.trim()
            ?.takeUnless { it.isNullOrBlank() || it == "null" }
        verifiedMode == mode.modeKey &&
            (mode != DnsMode.CUSTOM || verifiedHost == normalizedHost)
    }

    suspend fun cycleNextDns(): String = withContext(Dispatchers.IO) {
        val current = getCurrentMode()
        val currentHost = getCurrentHostname()

        when {
            current == DnsMode.OFF -> {
                applyDns(DnsMode.AUTOMATIC)
                "Automatic"
            }
            current == DnsMode.AUTOMATIC -> {
                applyDns(DnsMode.CUSTOM, "one.one.one.one")
                "Cloudflare"
            }
            current == DnsMode.CUSTOM && currentHost == "one.one.one.one" -> {
                applyDns(DnsMode.CUSTOM, "dns.adguard-dns.com")
                "AdGuard"
            }
            current == DnsMode.CUSTOM && currentHost in setOf("dns.adguard-dns.com", "dns.adguard.com") -> {
                applyDns(DnsMode.OFF)
                "Off"
            }
            else -> {
                applyDns(DnsMode.AUTOMATIC)
                "Automatic"
            }
        }
    }
}
