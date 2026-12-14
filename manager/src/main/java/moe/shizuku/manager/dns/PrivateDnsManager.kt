package moe.shizuku.manager.dns

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ShizukuApplication
import moe.shizuku.manager.utils.DnsHostnameValidator
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.runShellResult
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.random.Random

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

    data class ApplyResult(
        val success: Boolean,
        val message: String,
        val backendUsed: String,
        val verifiedConfiguration: Configuration?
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

    data class DnsBenchmarkProvider(
        val name: String,
        val hostname: String,
        val endpointIp: String
    )

    data class DnsBenchmarkResult(
        val provider: DnsBenchmarkProvider,
        val totalQueries: Int,
        val successfulQueries: Int,
        val failedQueries: Int,
        val timedOutQueries: Int,
        val averageLatencyMs: Long?,
        val medianLatencyMs: Long?,
        val failureRatePercent: Float,
        val timeoutRatePercent: Float,
        val recommended: Boolean = false,
        val note: String = ""
    )

    val benchmarkCatalog: List<DnsBenchmarkProvider> = listOf(
        DnsBenchmarkProvider("Cloudflare", "one.one.one.one", "1.1.1.1"),
        DnsBenchmarkProvider("AdGuard DNS", "dns.adguard-dns.com", "94.140.14.14"),
        DnsBenchmarkProvider("Quad9", "dns.quad9.net", "9.9.9.9"),
        DnsBenchmarkProvider("Google DNS", "dns.google", "8.8.8.8")
    )

    private fun appContextOrNull(context: Context?): Context? =
        context?.applicationContext ?: runCatching { ShizukuApplication.appContext }.getOrNull()

    suspend fun getCurrentConfiguration(context: Context? = null): Configuration? = withContext(Dispatchers.IO) {
        readCurrentConfiguration(appContextOrNull(context))
    }

    internal fun parseModeString(raw: String?): DnsMode = when (raw?.trim()?.lowercase()) {
        "off" -> DnsMode.OFF
        "hostname" -> DnsMode.CUSTOM
        // On fresh Android builds private_dns_mode is unset ("null") or "opportunistic"; both mean Automatic.
        "opportunistic", "null", "", null -> DnsMode.AUTOMATIC
        else -> DnsMode.AUTOMATIC
    }

    private fun readSetting(context: Context?, key: String): String? {
        if (context != null) {
            runCatching { Settings.Global.getString(context.contentResolver, key) }
                .getOrNull()?.let { return it }
        }
        val shizukuOut = runShellResult("settings get global $key")
        if (shizukuOut?.isSuccess == true) {
            return shizukuOut.stdout
        }
        if (runCatching { Shell.getShell().isRoot }.getOrDefault(false)) {
            val out = Shell.cmd("settings get global $key").exec()
            if (out.isSuccess) return out.out.joinToString("\n").trim()
        }
        return null
    }

    private fun writeSetting(context: Context?, key: String, value: String?): Pair<Boolean, String> {
        val ctx = appContextOrNull(context)
        if (ctx != null && ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            val directOk = runCatching {
                if (value == null) Settings.Global.putString(ctx.contentResolver, key, null)
                else Settings.Global.putString(ctx.contentResolver, key, value)
            }.getOrDefault(false)
            if (directOk) return true to "WRITE_SECURE_SETTINGS"
        }

        val cmd = if (value == null) "settings delete global $key" else "settings put global $key $value"
        if (ShizukuStateMachine.isRunning()) {
            val shizukuRes = runShellResult(cmd)
            if (shizukuRes?.isSuccess == true) return true to "Shizuku Shell"
            if (shizukuRes != null && shizukuRes.stderr.isNotBlank()) {
                return false to "Shizuku shell denied: ${shizukuRes.stderr.take(120)}"
            }
        }

        if (runCatching { Shell.getShell().isRoot }.getOrDefault(false)) {
            val rootRes = Shell.cmd(cmd).exec()
            if (rootRes.isSuccess) return true to "Root Shell"
            return false to "Root shell failed: ${rootRes.err.joinToString(" ")}"
        }

        return false to "No authorized backend (start Shizuku, grant Root, or grant WRITE_SECURE_SETTINGS)"
    }

    private fun readCurrentConfiguration(context: Context?): Configuration? {
        val rawMode = readSetting(context, "private_dns_mode")
        val rawHost = readSetting(context, "private_dns_specifier")
        if (rawMode == null && context == null && !ShizukuStateMachine.isRunning()) {
            return null
        }
        val mode = parseModeString(rawMode)
        val cleanHost = rawHost?.trim()?.takeUnless { it.isBlank() || it == "null" }
        return Configuration(mode = mode, hostname = cleanHost)
    }

    suspend fun getCurrentMode(context: Context? = null): DnsMode =
        getCurrentConfiguration(context)?.mode ?: DnsMode.AUTOMATIC

    suspend fun getCurrentHostname(context: Context? = null): String? =
        getCurrentConfiguration(context)?.hostname

    suspend fun diagnose(context: Context): HealthReport = withContext(Dispatchers.IO) {
        val configuration = readCurrentConfiguration(context)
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

    suspend fun applyDnsDetailed(
        context: Context?,
        mode: DnsMode,
        hostname: String? = null
    ): ApplyResult = withContext(Dispatchers.IO) {
        val ctx = appContextOrNull(context)
        val normalizedHost = if (mode == DnsMode.CUSTOM) {
            hostname?.let(DnsHostnameValidator::normalize) ?: return@withContext ApplyResult(
                success = false,
                message = "Invalid Private DNS hostname.",
                backendUsed = "None",
                verifiedConfiguration = readCurrentConfiguration(ctx)
            )
        } else {
            null
        }

        val prev = readCurrentConfiguration(ctx)
        val prevMode = prev?.mode?.modeKey ?: "opportunistic"
        val prevHost = prev?.hostname?.let(DnsHostnameValidator::normalize)

        // Android ConnectivityService watches `private_dns_mode` transitions and immediately
        // validates `private_dns_specifier`, so the specifier must be written first.
        var backendUsed = "Unknown"
        if (normalizedHost != null) {
            val (hostOk, backendOrErr) = writeSetting(ctx, "private_dns_specifier", normalizedHost)
            if (!hostOk) {
                return@withContext ApplyResult(false, backendOrErr, backendOrErr, readCurrentConfiguration(ctx))
            }
            backendUsed = backendOrErr
        }

        val (modeOk, modeBackendOrErr) = writeSetting(ctx, "private_dns_mode", mode.modeKey)
        if (!modeOk) {
            // Roll back both keys so the device cannot be left in an inconsistent state.
            writeSetting(ctx, "private_dns_mode", prevMode)
            writeSetting(ctx, "private_dns_specifier", prevHost)
            return@withContext ApplyResult(false, modeBackendOrErr, modeBackendOrErr, readCurrentConfiguration(ctx))
        }
        backendUsed = modeBackendOrErr

        val verified = readCurrentConfiguration(ctx)
        val ok = verified != null &&
            verified.mode == mode &&
            (mode != DnsMode.CUSTOM || verified.hostname.equals(normalizedHost, ignoreCase = true))

        if (!ok) {
            writeSetting(ctx, "private_dns_mode", prevMode)
            writeSetting(ctx, "private_dns_specifier", prevHost)
            return@withContext ApplyResult(
                success = false,
                message = "Settings write completed via $backendUsed but read-back verification did not match.",
                backendUsed = backendUsed,
                verifiedConfiguration = readCurrentConfiguration(ctx)
            )
        }

        ApplyResult(
            success = true,
            message = "Applied ${mode.title}${normalizedHost?.let { " ($it)" }.orEmpty()} via $backendUsed.",
            backendUsed = backendUsed,
            verifiedConfiguration = verified
        )
    }

    suspend fun applyDns(mode: DnsMode, hostname: String? = null): Boolean =
        applyDnsDetailed(null, mode, hostname).success

    suspend fun applyDns(context: Context, mode: DnsMode, hostname: String? = null): Boolean =
        applyDnsDetailed(context, mode, hostname).success

    /**
     * Benchmarks DNS providers using real RFC-1035 DNS-over-TLS (`853`) queries across
     * multiple domains and repeated measurements (NOT ICMP ping).
     */
    suspend fun benchmarkProviders(
        providers: List<DnsBenchmarkProvider> = benchmarkCatalog,
        testDomains: List<String> = listOf("example.com", "iana.org", "github.com"),
        roundsPerDomain: Int = 2,
        timeoutMs: Int = 2500
    ): List<DnsBenchmarkResult> = withContext(Dispatchers.IO) {
        val rawResults = providers.map { provider ->
            val latencies = mutableListOf<Long>()
            var total = 0
            var failures = 0
            var timeouts = 0

            repeat(roundsPerDomain) {
                for (domain in testDomains) {
                    total++
                    when (val outcome = queryDnsOverTlsLatencyMs(provider, domain, timeoutMs)) {
                        is DnsQueryOutcome.Success -> latencies += outcome.latencyMs
                        is DnsQueryOutcome.Timeout -> {
                            timeouts++
                            failures++
                        }
                        is DnsQueryOutcome.Failure -> failures++
                    }
                }
            }

            val avg = if (latencies.isNotEmpty()) latencies.average().toLong() else null
            val median = latencies.sorted().takeIf { it.isNotEmpty() }?.let { it[it.size / 2] }
            val failPct = if (total > 0) (failures * 100f) / total else 100f
            val timeoutPct = if (total > 0) (timeouts * 100f) / total else 0f

            DnsBenchmarkResult(
                provider = provider,
                totalQueries = total,
                successfulQueries = latencies.size,
                failedQueries = failures,
                timedOutQueries = timeouts,
                averageLatencyMs = avg,
                medianLatencyMs = median,
                failureRatePercent = failPct,
                timeoutRatePercent = timeoutPct,
                note = "Measured via ${latencies.size}/$total real DoT (port 853) queries"
            )
        }

        markFastestReliableProvider(rawResults)
    }

    internal fun markFastestReliableProvider(results: List<DnsBenchmarkResult>): List<DnsBenchmarkResult> {
        val sorted = results.sortedWith(
            compareBy<DnsBenchmarkResult> { it.failureRatePercent > 50f }
                .thenBy { it.failureRatePercent }
                .thenBy { it.medianLatencyMs ?: Long.MAX_VALUE }
                .thenBy { it.averageLatencyMs ?: Long.MAX_VALUE }
        )
        val best = sorted.firstOrNull { it.successfulQueries > 0 && it.failureRatePercent < 50f }
        return sorted.map { res ->
            res.copy(recommended = best != null && res.provider.hostname == best.provider.hostname)
        }
    }

    private sealed interface DnsQueryOutcome {
        data class Success(val latencyMs: Long) : DnsQueryOutcome
        data object Timeout : DnsQueryOutcome
        data object Failure : DnsQueryOutcome
    }

    private fun queryDnsOverTlsLatencyMs(
        provider: DnsBenchmarkProvider,
        domain: String,
        timeoutMs: Int
    ): DnsQueryOutcome {
        val queryBytes = buildDnsWireQuery(domain)
        val startedNs = System.nanoTime()
        return try {
            val baseFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val socket = baseFactory.createSocket() as SSLSocket
            socket.use { tls ->
                tls.soTimeout = timeoutMs
                tls.connect(InetSocketAddress(provider.endpointIp, 853), timeoutMs)
                tls.startHandshake()
                val out = DataOutputStream(tls.outputStream)
                out.writeShort(queryBytes.size)
                out.write(queryBytes)
                out.flush()

                val input = DataInputStream(tls.inputStream)
                val respLen = input.readUnsignedShort()
                if (respLen < 12) return DnsQueryOutcome.Failure
                val respBuf = ByteArray(respLen)
                input.readFully(respBuf)
                // Byte 3 lower nibble is RCODE (0 = NOERROR)
                val rcode = respBuf[3].toInt() and 0x0F
                if (rcode != 0) return DnsQueryOutcome.Failure
            }
            val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
            DnsQueryOutcome.Success(elapsedMs)
        } catch (_: SocketTimeoutException) {
            DnsQueryOutcome.Timeout
        } catch (_: Throwable) {
            DnsQueryOutcome.Failure
        }
    }

    internal fun buildDnsWireQuery(domain: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val id = Random.nextInt(1, 65535)
        // Header: ID, Flags (RD=1 -> 0x0100), QDCOUNT=1, AN/NS/AR=0
        out.write((id ushr 8) and 0xFF)
        out.write(id and 0xFF)
        out.write(0x01); out.write(0x00)
        out.write(0x00); out.write(0x01)
        out.write(0x00); out.write(0x00)
        out.write(0x00); out.write(0x00)
        out.write(0x00); out.write(0x00)
        domain.split('.').filter { it.isNotEmpty() }.forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            out.write(bytes.size and 0xFF)
            out.write(bytes)
        }
        out.write(0x00) // End of QNAME
        out.write(0x00); out.write(0x01) // QTYPE = A
        out.write(0x00); out.write(0x01) // QCLASS = IN
        return out.toByteArray()
    }

    suspend fun cycleNextDns(context: Context? = null): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val current = getCurrentMode(context)
        val currentHost = getCurrentHostname(context)

        val (targetMode, targetHost, targetLabel) = when {
            current == DnsMode.OFF -> Triple(DnsMode.AUTOMATIC, null, "Automatic")
            current == DnsMode.AUTOMATIC -> Triple(DnsMode.CUSTOM, "one.one.one.one", "Cloudflare")
            current == DnsMode.CUSTOM && currentHost == "one.one.one.one" ->
                Triple(DnsMode.CUSTOM, "dns.adguard-dns.com", "AdGuard")
            current == DnsMode.CUSTOM && currentHost in setOf("dns.adguard-dns.com", "dns.adguard.com") ->
                Triple(DnsMode.CUSTOM, "dns.quad9.net", "Quad9")
            current == DnsMode.CUSTOM && currentHost == "dns.quad9.net" ->
                Triple(DnsMode.OFF, null, "Off")
            else -> Triple(DnsMode.AUTOMATIC, null, "Automatic")
        }
        val res = applyDnsDetailed(context, targetMode, targetHost)
        res.success to if (res.success) targetLabel else res.message
    }
}
