package moe.shizuku.manager.labs.localvpn

import moe.shizuku.manager.utils.DnsHostnameValidator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.LinkedHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class DnsResolveOutcome(
    val responseBytes: ByteArray?,
    val latencyMs: Long,
    val fromCache: Boolean = false,
    val encryptedVerified: Boolean = false,
    val usedFallback: Boolean = false,
    val resolverLabel: String = "",
    val error: String? = null
)

class BoundedDnsCache(private val maxEntries: Int = 512) {
    private data class CacheEntry(val responseBytes: ByteArray, val expiresAtMs: Long)

    private val map = object : LinkedHashMap<String, CacheEntry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean =
            size > maxEntries.coerceAtLeast(16)
    }

    @Synchronized
    fun get(key: String, nowMs: Long = System.currentTimeMillis()): ByteArray? {
        val entry = map[key] ?: return null
        if (nowMs >= entry.expiresAtMs) {
            map.remove(key)
            return null
        }
        return entry.responseBytes.copyOf()
    }

    @Synchronized
    fun put(key: String, responseBytes: ByteArray, ttlSeconds: Long, nowMs: Long = System.currentTimeMillis()) {
        val clampedTtl = ttlSeconds.coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS)
        map[key] = CacheEntry(responseBytes.copyOf(), nowMs + clampedTtl * 1000L)
    }

    @Synchronized fun clear() = map.clear()
    @Synchronized fun size(): Int = map.size

    companion object {
        const val MIN_TTL_SECONDS = 30L
        const val MAX_TTL_SECONDS = 3600L
    }
}

class LocalVpnDnsResolver(
    private val protectDatagram: (DatagramSocket) -> Boolean = { true },
    private val protectSocket: (java.net.Socket) -> Boolean = { true },
    maxCacheEntries: Int = 512,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private val cache = BoundedDnsCache(maxCacheEntries)
    @Volatile private var lastVerifiedEncrypted: Boolean = false

    fun isEncryptedVerified(): Boolean = lastVerifiedEncrypted
    fun clearCache() = cache.clear()
    fun cacheSize(): Int = cache.size()

    fun resolve(queryBytes: ByteArray, config: LocalVpnConfig, systemDnsServers: List<String> = emptyList()): DnsResolveOutcome {
        if (queryBytes.size < 12) return DnsResolveOutcome(null, 0L, error = "Malformed DNS query (<12 bytes)")
        val parsed = DnsWireCodec.parseQuestion(queryBytes)
        val cacheKey = parsed?.let { "${it.domain}:${it.qType}:${config.dnsMode.name}:${config.selectedEndpointId}" }

        if (config.dnsCacheEnabled && cacheKey != null) {
            val cached = cache.get(cacheKey)
            if (cached != null && cached.size >= 2) {
                cached[0] = queryBytes[0]; cached[1] = queryBytes[1]
                return DnsResolveOutcome(cached, 0L, fromCache = true, encryptedVerified = lastVerifiedEncrypted, resolverLabel = "${resolveEndpoint(config).name} (cache)")
            }
        }

        val endpoint = resolveEndpoint(config)
        val startNs = System.nanoTime()
        val primaryOutcome = when (config.dnsMode) {
            DnsMode.DOH -> resolveDoH(queryBytes, resolveDohUrl(config, endpoint), endpoint.name)
            DnsMode.DOT -> resolveDoT(queryBytes, resolveDotHost(config, endpoint), endpoint.dotPort, endpoint.name)
            DnsMode.AUTOMATIC -> when {
                endpoint.supportsDoh -> resolveDoH(queryBytes, endpoint.dohUrl, endpoint.name)
                endpoint.supportsDot -> resolveDoT(queryBytes, endpoint.hostname, endpoint.dotPort, endpoint.name)
                else -> resolveUdp(queryBytes, endpoint.ipv4.ifBlank { "1.1.1.1" }, endpoint.name)
            }
            DnsMode.CUSTOM -> {
                val targetIp = config.customDnsIpv4.trim().ifBlank { config.customDnsIpv6.trim().ifBlank { "1.1.1.1" } }
                resolveUdp(queryBytes, targetIp, "Custom ($targetIp)")
            }
            DnsMode.SYSTEM_DEFAULT -> {
                val targetIp = systemDnsServers.firstOrNull { it.isNotBlank() } ?: "1.1.1.1"
                resolveUdp(queryBytes, targetIp, "System ($targetIp)")
            }
        }

        if (primaryOutcome.responseBytes != null) {
            lastVerifiedEncrypted = primaryOutcome.encryptedVerified
            if (config.dnsCacheEnabled && cacheKey != null) {
                cache.put(cacheKey, primaryOutcome.responseBytes, DnsWireCodec.extractMinTtlSeconds(primaryOutcome.responseBytes) ?: 60L)
            }
            return primaryOutcome
        }

        if (config.failOpen) {
            val fallbackServer = systemDnsServers.firstOrNull { it.isNotBlank() } ?: endpoint.ipv4.ifBlank { "1.1.1.1" }
            val fallback = resolveUdp(queryBytes, fallbackServer, "Fallback ($fallbackServer)")
            if (fallback.responseBytes != null) {
                lastVerifiedEncrypted = false
                return fallback.copy(usedFallback = true, encryptedVerified = false, latencyMs = (System.nanoTime() - startNs) / 1_000_000L)
            }
        }
        return primaryOutcome.copy(encryptedVerified = false, latencyMs = (System.nanoTime() - startNs) / 1_000_000L)
    }

    fun checkHealth(config: LocalVpnConfig, systemDnsServers: List<String> = emptyList()): DnsHealthResult {
        val probe = DnsWireCodec.buildQuery("example.com", qType = DnsWireCodec.TYPE_A, txId = 0x4F4D)
        val outcome = resolve(probe, config.copy(dnsCacheEnabled = false), systemDnsServers)
        return DnsHealthResult(
            endpointLabel = outcome.resolverLabel.ifBlank { resolveEndpoint(config).name },
            mode = config.dnsMode,
            reachable = outcome.responseBytes != null,
            encryptedVerified = outcome.encryptedVerified,
            latencyMs = if (outcome.responseBytes != null) outcome.latencyMs else null,
            error = outcome.error
        )
    }

    private fun resolveDoH(queryBytes: ByteArray, dohUrl: String, label: String): DnsResolveOutcome {
        if (!dohUrl.startsWith("https://", ignoreCase = true)) {
            return DnsResolveOutcome(null, 0L, encryptedVerified = false, resolverLabel = label, error = "DoH URL must use HTTPS.")
        }
        val startNs = System.nanoTime()
        return try {
            val request = Request.Builder().url(dohUrl).header("Accept", "application/dns-message").post(queryBytes.toRequestBody(DOH_MEDIA_TYPE)).build()
            httpClient.newCall(request).execute().use { response ->
                val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
                if (!response.isSuccessful) return DnsResolveOutcome(null, latencyMs, false, false, false, label, "DoH HTTP ${response.code}")
                val bytes = response.body?.bytes() ?: return DnsResolveOutcome(null, latencyMs, false, false, false, label, "Empty DoH response")
                DnsResolveOutcome(bytes, latencyMs, encryptedVerified = response.handshake != null, resolverLabel = label)
            }
        } catch (e: Exception) {
            DnsResolveOutcome(null, (System.nanoTime() - startNs) / 1_000_000L, false, false, false, label, e.message ?: "DoH request failed")
        }
    }

    private fun resolveDoT(queryBytes: ByteArray, hostname: String, port: Int, label: String): DnsResolveOutcome {
        val validHost = DnsHostnameValidator.normalize(hostname)
            ?: return DnsResolveOutcome(null, 0L, encryptedVerified = false, resolverLabel = label, error = "Invalid DoT hostname")
        val startNs = System.nanoTime()
        return try {
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val rawSocket = java.net.Socket()
            if (!protectSocket(rawSocket)) {
                rawSocket.close()
                return DnsResolveOutcome(null, 0L, encryptedVerified = false, resolverLabel = label, error = "Could not protect DoT socket")
            }
            rawSocket.soTimeout = TIMEOUT_MS
            rawSocket.connect(InetSocketAddress(validHost, port), TIMEOUT_MS)
            (factory.createSocket(rawSocket, validHost, port, true) as SSLSocket).use { ssl ->
                ssl.soTimeout = TIMEOUT_MS
                ssl.startHandshake()
                if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(validHost, ssl.session)) {
                    return DnsResolveOutcome(null, (System.nanoTime() - startNs) / 1_000_000L, false, false, false, label, "TLS hostname verification failed for $validHost")
                }
                DataOutputStream(ssl.outputStream).apply { writeShort(queryBytes.size); write(queryBytes); flush() }
                val input = DataInputStream(ssl.inputStream)
                val len = input.readUnsignedShort()
                val response = ByteArray(len)
                input.readFully(response)
                DnsResolveOutcome(response, (System.nanoTime() - startNs) / 1_000_000L, encryptedVerified = true, resolverLabel = label)
            }
        } catch (e: Exception) {
            DnsResolveOutcome(null, (System.nanoTime() - startNs) / 1_000_000L, false, false, false, label, e.message ?: "DoT connection failed")
        }
    }

    private fun resolveUdp(queryBytes: ByteArray, serverIp: String, label: String): DnsResolveOutcome {
        val startNs = System.nanoTime()
        return try {
            DatagramSocket().use { socket ->
                if (!protectDatagram(socket)) return DnsResolveOutcome(null, 0L, false, false, false, label, "Could not protect UDP socket")
                socket.soTimeout = TIMEOUT_MS
                socket.send(DatagramPacket(queryBytes, queryBytes.size, InetAddress.getByName(serverIp), 53))
                val recvBuf = ByteArray(4096)
                val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
                socket.receive(recvPacket)
                DnsResolveOutcome(recvBuf.copyOf(recvPacket.length), (System.nanoTime() - startNs) / 1_000_000L, encryptedVerified = false, resolverLabel = label)
            }
        } catch (e: Exception) {
            DnsResolveOutcome(null, (System.nanoTime() - startNs) / 1_000_000L, false, false, false, label, e.message ?: "UDP DNS lookup failed")
        }
    }

    private fun resolveDohUrl(config: LocalVpnConfig, endpoint: DnsEndpoint): String =
        config.customDohUrl.trim().takeIf { it.startsWith("https://", ignoreCase = true) } ?: endpoint.dohUrl

    private fun resolveDotHost(config: LocalVpnConfig, endpoint: DnsEndpoint): String =
        config.customDotHostname.trim().ifBlank { endpoint.hostname }

    companion object {
        private const val TIMEOUT_MS = 4000
        private val DOH_MEDIA_TYPE = "application/dns-message".toMediaType()
        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS).readTimeout(4, TimeUnit.SECONDS).callTimeout(5, TimeUnit.SECONDS).build()

        val BUILT_IN_ENDPOINTS: List<DnsEndpoint> = listOf(
            DnsEndpoint("cloudflare", "Cloudflare", "one.one.one.one", "1.1.1.1", "2606:4700:4700::1111", "https://cloudflare-dns.com/dns-query", providerNote = "Selectable public DNS resolver"),
            DnsEndpoint("quad9", "Quad9", "dns.quad9.net", "9.9.9.9", "2620:fe::fe", "https://dns.quad9.net/dns-query", providerNote = "Malware-blocking public DNS resolver"),
            DnsEndpoint("adguard", "AdGuard DNS", "dns.adguard-dns.com", "94.140.14.14", "2a10:50c0::ad1:ff", "https://dns.adguard-dns.com/dns-query", providerNote = "Filtering public DNS resolver"),
            DnsEndpoint("google", "Google Public DNS", "dns.google", "8.8.8.8", "2001:4860:4860::8888", "https://dns.google/dns-query", providerNote = "Standard public DNS resolver"),
            DnsEndpoint("mullvad", "Mullvad DNS", "dns.mullvad.net", "194.242.2.2", "2a07:e340::2", "https://dns.mullvad.net/dns-query", providerNote = "Encrypted public DNS resolver")
        )

        fun resolveEndpoint(config: LocalVpnConfig): DnsEndpoint =
            BUILT_IN_ENDPOINTS.firstOrNull { it.id == config.selectedEndpointId } ?: BUILT_IN_ENDPOINTS.first()
    }
}

data class DnsQuestion(val txId: Int, val domain: String, val qType: Int, val qClass: Int, val questionEndOffset: Int)

object DnsWireCodec {
    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    const val CLASS_IN = 1

    fun parseQuestion(packet: ByteArray): DnsQuestion? {
        if (packet.size < 17) return null
        val txId = ((packet[0].toInt() and 0xFF) shl 8) or (packet[1].toInt() and 0xFF)
        val qdCount = ((packet[4].toInt() and 0xFF) shl 8) or (packet[5].toInt() and 0xFF)
        if (qdCount < 1) return null
        val labels = mutableListOf<String>()
        var offset = 12
        var guard = 0
        while (offset < packet.size && guard++ < 128) {
            val len = packet[offset].toInt() and 0xFF
            if (len == 0) { offset++; break }
            if ((len and 0xC0) != 0 || offset + 1 + len > packet.size) return null
            labels += String(packet, offset + 1, len, Charsets.US_ASCII)
            offset += 1 + len
        }
        if (labels.isEmpty() || offset + 4 > packet.size) return null
        val qType = ((packet[offset].toInt() and 0xFF) shl 8) or (packet[offset + 1].toInt() and 0xFF)
        val qClass = ((packet[offset + 2].toInt() and 0xFF) shl 8) or (packet[offset + 3].toInt() and 0xFF)
        return DnsQuestion(txId, labels.joinToString("."), qType, qClass, offset + 4)
    }

    fun buildQuery(domain: String, qType: Int = TYPE_A, txId: Int = 0x1234): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        out.write((txId shr 8) and 0xFF); out.write(txId and 0xFF)
        out.write(0x01); out.write(0x00)
        out.write(0x00); out.write(0x01)
        out.write(0x00); out.write(0x00); out.write(0x00); out.write(0x00); out.write(0x00); out.write(0x00)
        for (label in domain.trim().removeSuffix(".").split('.')) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            out.write(bytes.size and 0xFF); out.write(bytes)
        }
        out.write(0x00); out.write((qType shr 8) and 0xFF); out.write(qType and 0xFF); out.write(0x00); out.write(CLASS_IN)
        return out.toByteArray()
    }

    fun buildNxDomainResponse(query: ByteArray): ByteArray? {
        val question = parseQuestion(query) ?: return null
        val resp = query.copyOf(question.questionEndOffset)
        resp[2] = 0x81.toByte(); resp[3] = 0x83.toByte()
        resp[6] = 0; resp[7] = 0; resp[8] = 0; resp[9] = 0; resp[10] = 0; resp[11] = 0
        return resp
    }

    fun extractMinTtlSeconds(response: ByteArray): Long? {
        val question = parseQuestion(response) ?: return null
        val anCount = ((response[6].toInt() and 0xFF) shl 8) or (response[7].toInt() and 0xFF)
        if (anCount == 0) return null
        var offset = question.questionEndOffset
        var minTtl = Long.MAX_VALUE
        repeat(anCount.coerceAtMost(16)) {
            if (offset >= response.size) return@repeat
            offset = skipName(response, offset) ?: return if (minTtl == Long.MAX_VALUE) null else minTtl
            if (offset + 10 > response.size) return if (minTtl == Long.MAX_VALUE) null else minTtl
            val ttl = ((response[offset + 4].toLong() and 0xFF) shl 24) or ((response[offset + 5].toLong() and 0xFF) shl 16) or ((response[offset + 6].toLong() and 0xFF) shl 8) or (response[offset + 7].toLong() and 0xFF)
            val rdLength = ((response[offset + 8].toInt() and 0xFF) shl 8) or (response[offset + 9].toInt() and 0xFF)
            if (ttl < minTtl) minTtl = ttl
            offset += 10 + rdLength
        }
        return if (minTtl == Long.MAX_VALUE) null else minTtl
    }

    private fun skipName(packet: ByteArray, start: Int): Int? {
        var offset = start; var guard = 0
        while (offset < packet.size && guard++ < 128) {
            val len = packet[offset].toInt() and 0xFF
            if (len == 0) return offset + 1
            if ((len and 0xC0) == 0xC0) return offset + 2
            offset += 1 + len
        }
        return null
    }

    fun queryTypeLabel(qType: Int): String = when (qType) { 1 -> "A"; 28 -> "AAAA"; 5 -> "CNAME"; 15 -> "MX"; 16 -> "TXT"; 65 -> "HTTPS"; else -> "TYPE$qType" }
}
