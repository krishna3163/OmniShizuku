package moe.shizuku.manager.labs.localvpn

import java.io.FileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

interface LocalVpnEngine {
    val capability: PacketEngineCapability
    fun start(tunFd: FileDescriptor)
    fun stop()
    fun updateConfig(config: LocalVpnConfig, policyEngine: LocalVpnPolicyEngine, systemDnsServers: List<String>)
    fun setPaused(paused: Boolean)
    fun snapshotCounters(): LocalVpnCounters
}

class DnsTunnelPacketEngine(
    private val resolver: LocalVpnDnsResolver,
    initialConfig: LocalVpnConfig,
    initialPolicy: LocalVpnPolicyEngine,
    private val onDnsEvent: (DnsQueryLogEntry?, Boolean, Boolean) -> Unit = { _, _, _ -> }
) : LocalVpnEngine {

    override val capability: PacketEngineCapability = PacketEngineCapability.DNS_INTERCEPTION_ONLY

    @Volatile private var config: LocalVpnConfig = initialConfig
    @Volatile private var policyEngine: LocalVpnPolicyEngine = initialPolicy
    @Volatile private var systemDnsServers: List<String> = emptyList()

    private val running = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private var workerThread: Thread? = null

    private val dnsTotal = AtomicLong(0L)
    private val dnsBlocked = AtomicLong(0L)
    private val dnsAllowed = AtomicLong(0L)
    private val dnsCacheHits = AtomicLong(0L)
    private val dnsFailures = AtomicLong(0L)
    private val packetsIn = AtomicLong(0L)
    private val packetsOut = AtomicLong(0L)
    private val bytesIn = AtomicLong(0L)
    private val bytesOut = AtomicLong(0L)

    override fun start(tunFd: FileDescriptor) {
        if (!running.compareAndSet(false, true)) return
        workerThread = Thread({
            val input = FileInputStream(tunFd)
            val output = FileOutputStream(tunFd)
            val buffer = ByteArray(MAX_PACKET_SIZE)
            try {
                while (running.get() && !Thread.currentThread().isInterrupted) {
                    val length = input.read(buffer)
                    if (length < 0) break
                    if (length == 0) continue
                    packetsIn.incrementAndGet()
                    bytesIn.addAndGet(length.toLong())
                    val responsePacket = handlePacket(buffer, length)
                    if (responsePacket != null) {
                        output.write(responsePacket)
                        output.flush()
                        packetsOut.incrementAndGet()
                        bytesOut.addAndGet(responsePacket.size.toLong())
                    }
                }
            } catch (_: Exception) {
            } finally {
                running.set(false)
            }
        }, "OmniVpnDnsEngine").apply { isDaemon = true; start() }
    }

    override fun stop() {
        running.set(false)
        workerThread?.interrupt()
        workerThread = null
    }

    override fun updateConfig(config: LocalVpnConfig, policyEngine: LocalVpnPolicyEngine, systemDnsServers: List<String>) {
        this.config = config
        this.policyEngine = policyEngine
        this.systemDnsServers = systemDnsServers
    }

    override fun setPaused(paused: Boolean) { this.paused.set(paused) }

    override fun snapshotCounters(): LocalVpnCounters = LocalVpnCounters(
        dnsQueriesTotal = dnsTotal.get(),
        dnsQueriesBlocked = dnsBlocked.get(),
        dnsQueriesAllowed = dnsAllowed.get(),
        dnsCacheHits = dnsCacheHits.get(),
        dnsFailures = dnsFailures.get(),
        packetsIn = packetsIn.get(),
        packetsOut = packetsOut.get(),
        bytesIn = bytesIn.get(),
        bytesOut = bytesOut.get()
    )

    private fun handlePacket(packet: ByteArray, length: Int): ByteArray? {
        if (length < 28) return null
        return when ((packet[0].toInt() ushr 4) and 0x0F) {
            4 -> handleIpv4Packet(packet, length)
            6 -> handleIpv6Packet(packet, length)
            else -> null
        }
    }

    private fun handleIpv4Packet(packet: ByteArray, length: Int): ByteArray? {
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8 || (packet[9].toInt() and 0xFF) != PROTO_UDP) return null
        if (readUInt16(packet, ihl + 2) != DNS_PORT) return null
        val dnsLen = readUInt16(packet, ihl + 4) - 8
        val dnsOffset = ihl + 8
        if (dnsLen <= 0 || dnsOffset + dnsLen > length) return null
        val dnsResponse = processDnsQuery(packet.copyOfRange(dnsOffset, dnsOffset + dnsLen)) ?: return null
        return IpUdpPacketCodec.buildIpv4UdpResponse(packet, ihl, dnsResponse)
    }

    private fun handleIpv6Packet(packet: ByteArray, length: Int): ByteArray? {
        if (length < 48 || (packet[6].toInt() and 0xFF) != PROTO_UDP) return null
        if (readUInt16(packet, 42) != DNS_PORT) return null
        val dnsLen = readUInt16(packet, 44) - 8
        if (dnsLen <= 0 || 48 + dnsLen > length) return null
        val dnsResponse = processDnsQuery(packet.copyOfRange(48, 48 + dnsLen)) ?: return null
        return IpUdpPacketCodec.buildIpv6UdpResponse(packet, dnsResponse)
    }

    private fun processDnsQuery(queryBytes: ByteArray): ByteArray? {
        dnsTotal.incrementAndGet()
        val question = DnsWireCodec.parseQuestion(queryBytes)
        val currentConfig = config
        if (!paused.get() && question != null) {
            val decision = policyEngine.evaluate(question.domain)
            if (decision.action == PolicyAction.BLOCK) {
                dnsBlocked.incrementAndGet()
                val logEntry = if (currentConfig.queryLogEnabled) {
                    DnsQueryLogEntry(System.currentTimeMillis(), question.domain, DnsWireCodec.queryTypeLabel(question.qType), PolicyAction.BLOCK, decision.reason, 0L, false)
                } else null
                onDnsEvent(logEntry, resolver.isEncryptedVerified(), false)
                return DnsWireCodec.buildNxDomainResponse(queryBytes)
            }
        }
        val outcome = resolver.resolve(queryBytes, currentConfig, systemDnsServers)
        if (outcome.fromCache) dnsCacheHits.incrementAndGet()
        if (outcome.responseBytes != null) dnsAllowed.incrementAndGet() else dnsFailures.incrementAndGet()
        val logEntry = if (currentConfig.queryLogEnabled && question != null) {
            DnsQueryLogEntry(System.currentTimeMillis(), question.domain, DnsWireCodec.queryTypeLabel(question.qType), PolicyAction.ALLOW, if (outcome.usedFallback) "Allowed via fallback DNS" else "Allowed", outcome.latencyMs, outcome.fromCache)
        } else null
        onDnsEvent(logEntry, outcome.encryptedVerified, outcome.usedFallback)
        return outcome.responseBytes
    }

    companion object {
        const val PROTO_UDP = 17
        const val DNS_PORT = 53
        const val MAX_PACKET_SIZE = 32767
        const val VIRTUAL_TUN_IPV4 = "10.254.254.1"
        const val VIRTUAL_DNS_IPV4 = "10.254.254.2"
        const val VIRTUAL_TUN_IPV6 = "fd00:4f6d:6e69::1"
        const val VIRTUAL_DNS_IPV6 = "fd00:4f6d:6e69::2"
        private fun readUInt16(buf: ByteArray, offset: Int): Int = ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)
    }
}

object IpUdpPacketCodec {
    fun buildIpv4UdpResponse(requestPacket: ByteArray, ihl: Int, payload: ByteArray): ByteArray {
        val udpLen = 8 + payload.size
        val totalLen = 20 + udpLen
        val out = ByteArray(totalLen)
        out[0] = 0x45; writeUInt16(out, 2, totalLen)
        out[6] = 0x40; out[8] = 64; out[9] = DnsTunnelPacketEngine.PROTO_UDP.toByte()
        System.arraycopy(requestPacket, 16, out, 12, 4)
        System.arraycopy(requestPacket, 12, out, 16, 4)
        writeUInt16(out, 10, internetChecksum(out, 0, 20))
        val reqSrcPort = ((requestPacket[ihl].toInt() and 0xFF) shl 8) or (requestPacket[ihl + 1].toInt() and 0xFF)
        val reqDstPort = ((requestPacket[ihl + 2].toInt() and 0xFF) shl 8) or (requestPacket[ihl + 3].toInt() and 0xFF)
        writeUInt16(out, 20, reqDstPort); writeUInt16(out, 22, reqSrcPort); writeUInt16(out, 24, udpLen)
        System.arraycopy(payload, 0, out, 28, payload.size)
        val cs = ipv4UdpChecksum(out, 12, 16, out, 20, udpLen)
        writeUInt16(out, 26, if (cs == 0) 0xFFFF else cs)
        return out
    }

    fun buildIpv6UdpResponse(requestPacket: ByteArray, payload: ByteArray): ByteArray {
        val udpLen = 8 + payload.size
        val out = ByteArray(40 + udpLen)
        out[0] = 0x60; writeUInt16(out, 4, udpLen); out[6] = DnsTunnelPacketEngine.PROTO_UDP.toByte(); out[7] = 64
        System.arraycopy(requestPacket, 24, out, 8, 16)
        System.arraycopy(requestPacket, 8, out, 24, 16)
        val reqSrcPort = ((requestPacket[40].toInt() and 0xFF) shl 8) or (requestPacket[41].toInt() and 0xFF)
        val reqDstPort = ((requestPacket[42].toInt() and 0xFF) shl 8) or (requestPacket[43].toInt() and 0xFF)
        writeUInt16(out, 40, reqDstPort); writeUInt16(out, 42, reqSrcPort); writeUInt16(out, 44, udpLen)
        System.arraycopy(payload, 0, out, 48, payload.size)
        val cs = ipv6UdpChecksum(out, 8, 24, out, 40, udpLen)
        writeUInt16(out, 46, if (cs == 0) 0xFFFF else cs)
        return out
    }

    fun internetChecksum(buf: ByteArray, offset: Int, length: Int): Int {
        var sum = sumWords(buf, offset, length)
        while ((sum ushr 16) != 0L) sum = (sum and 0xFFFFL) + (sum ushr 16)
        return sum.inv().toInt() and 0xFFFF
    }

    private fun ipv4UdpChecksum(ipBuf: ByteArray, srcOff: Int, dstOff: Int, udpBuf: ByteArray, udpOff: Int, udpLen: Int): Int {
        var sum = sumWords(ipBuf, srcOff, 4) + sumWords(ipBuf, dstOff, 4) + DnsTunnelPacketEngine.PROTO_UDP.toLong() + udpLen.toLong() + sumWords(udpBuf, udpOff, udpLen)
        while ((sum ushr 16) != 0L) sum = (sum and 0xFFFFL) + (sum ushr 16)
        return sum.inv().toInt() and 0xFFFF
    }

    private fun ipv6UdpChecksum(ipBuf: ByteArray, srcOff: Int, dstOff: Int, udpBuf: ByteArray, udpOff: Int, udpLen: Int): Int {
        var sum = sumWords(ipBuf, srcOff, 16) + sumWords(ipBuf, dstOff, 16) + udpLen.toLong() + DnsTunnelPacketEngine.PROTO_UDP.toLong() + sumWords(udpBuf, udpOff, udpLen)
        while ((sum ushr 16) != 0L) sum = (sum and 0xFFFFL) + (sum ushr 16)
        return sum.inv().toInt() and 0xFFFF
    }

    private fun sumWords(buf: ByteArray, offset: Int, length: Int): Long {
        var sum = 0L; var i = offset; val end = offset + length
        while (i + 1 < end) { sum += (((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)).toLong(); i += 2 }
        if (i < end) sum += ((buf[i].toInt() and 0xFF) shl 8).toLong()
        return sum
    }

    private fun writeUInt16(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value shr 8) and 0xFF).toByte()
        buf[offset + 1] = (value and 0xFF).toByte()
    }
}
