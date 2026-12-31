package moe.shizuku.manager.labs.localvpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalVpnDnsPacketTest {

    @Test
    fun buildsAndParsesDnsQueryRoundTrip() {
        val query = DnsWireCodec.buildQuery("ads.example.com", DnsWireCodec.TYPE_A, txId = 0x2A3B)
        val parsed = DnsWireCodec.parseQuestion(query)
        assertNotNull(parsed)
        assertEquals(0x2A3B, parsed!!.txId)
        assertEquals("ads.example.com", parsed.domain)
        assertEquals(DnsWireCodec.TYPE_A, parsed.qType)
    }

    @Test
    fun synthesizesValidNxDomainResponse() {
        val query = DnsWireCodec.buildQuery("doubleclick.net", DnsWireCodec.TYPE_A, txId = 0x1122)
        val response = DnsWireCodec.buildNxDomainResponse(query)
        assertNotNull(response)
        assertEquals(0x11, response!![0].toInt() and 0xFF)
        assertEquals(0x22, response[1].toInt() and 0xFF)
        assertTrue((response[2].toInt() and 0x80) != 0)
        assertEquals(3, response[3].toInt() and 0x0F)
    }

    @Test
    fun boundedDnsCacheRespectsTtlAndMaxEntries() {
        val cache = BoundedDnsCache(maxEntries = 16)
        val payload = byteArrayOf(1, 2, 3, 4)
        cache.put("a.com:1", payload, ttlSeconds = 60, nowMs = 1_000L)
        assertNotNull(cache.get("a.com:1", nowMs = 30_000L))
        assertNull(cache.get("a.com:1", nowMs = 62_000L))
        for (i in 0 until 32) cache.put("d$i.com:1", payload, ttlSeconds = 60, nowMs = 1_000L)
        assertEquals(16, cache.size())
    }

    @Test
    fun buildsValidIpv4UdpResponseWithChecksum() {
        val dnsQuery = DnsWireCodec.buildQuery("example.com", DnsWireCodec.TYPE_A, txId = 0x0042)
        val req = ByteArray(20 + 8 + dnsQuery.size)
        req[0] = 0x45; req[9] = 17
        req[12] = 10; req[13] = 254.toByte(); req[14] = 254.toByte(); req[15] = 1
        req[16] = 10; req[17] = 254.toByte(); req[18] = 254.toByte(); req[19] = 2
        req[20] = 0xD4.toByte(); req[21] = 0x31; req[22] = 0x00; req[23] = 0x35
        val nx = DnsWireCodec.buildNxDomainResponse(dnsQuery)!!
        val resp = IpUdpPacketCodec.buildIpv4UdpResponse(req, ihl = 20, payload = nx)
        assertEquals(4, (resp[0].toInt() ushr 4) and 0x0F)
        assertEquals(17, resp[9].toInt() and 0xFF)
        assertEquals(2, resp[15].toInt() and 0xFF)
        assertEquals(1, resp[19].toInt() and 0xFF)
        assertEquals(53, ((resp[20].toInt() and 0xFF) shl 8) or (resp[21].toInt() and 0xFF))
        assertEquals(0, IpUdpPacketCodec.internetChecksum(resp, 0, 20))
    }
}
