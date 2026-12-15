package moe.shizuku.manager.dns

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateDnsManagerTest {

    @Test
    fun `parseModeString handles unset null mode safely as Automatic`() {
        assertEquals(PrivateDnsManager.DnsMode.AUTOMATIC, PrivateDnsManager.parseModeString(null))
        assertEquals(PrivateDnsManager.DnsMode.AUTOMATIC, PrivateDnsManager.parseModeString("null"))
        assertEquals(PrivateDnsManager.DnsMode.AUTOMATIC, PrivateDnsManager.parseModeString(""))
        assertEquals(PrivateDnsManager.DnsMode.AUTOMATIC, PrivateDnsManager.parseModeString("opportunistic"))
        assertEquals(PrivateDnsManager.DnsMode.OFF, PrivateDnsManager.parseModeString("off"))
        assertEquals(PrivateDnsManager.DnsMode.CUSTOM, PrivateDnsManager.parseModeString("hostname"))
    }

    @Test
    fun `buildDnsWireQuery creates valid RFC 1035 DNS packet`() {
        val pkt = PrivateDnsManager.buildDnsWireQuery("example.com")
        // Header is 12 bytes + (1+7) "example" + (1+3) "com" + 1 null + 4 qtype/qclass = 29 bytes
        assertEquals(29, pkt.size)
        // QDCOUNT = 1 (bytes 4..5)
        assertEquals(0, pkt[4].toInt())
        assertEquals(1, pkt[5].toInt())
        // First label length = 7 ("example")
        assertEquals(7, pkt[12].toInt())
        // QTYPE = A (1), QCLASS = IN (1) at tail
        assertEquals(1, pkt[pkt.size - 3].toInt())
        assertEquals(1, pkt[pkt.size - 1].toInt())
    }

    @Test
    fun `markFastestReliableProvider picks reliable lowest median provider`() {
        val cloudflare = PrivateDnsManager.DnsBenchmarkProvider("Cloudflare", "one.one.one.one", "1.1.1.1")
        val quad9 = PrivateDnsManager.DnsBenchmarkProvider("Quad9", "dns.quad9.net", "9.9.9.9")
        val unreachable = PrivateDnsManager.DnsBenchmarkProvider("Broken", "bad.invalid", "0.0.0.0")

        val ranked = PrivateDnsManager.markFastestReliableProvider(
            listOf(
                PrivateDnsManager.DnsBenchmarkResult(
                    provider = unreachable,
                    totalQueries = 6,
                    successfulQueries = 0,
                    failedQueries = 6,
                    timedOutQueries = 6,
                    averageLatencyMs = null,
                    medianLatencyMs = null,
                    failureRatePercent = 100f,
                    timeoutRatePercent = 100f
                ),
                PrivateDnsManager.DnsBenchmarkResult(
                    provider = quad9,
                    totalQueries = 6,
                    successfulQueries = 6,
                    failedQueries = 0,
                    timedOutQueries = 0,
                    averageLatencyMs = 45,
                    medianLatencyMs = 42,
                    failureRatePercent = 0f,
                    timeoutRatePercent = 0f
                ),
                PrivateDnsManager.DnsBenchmarkResult(
                    provider = cloudflare,
                    totalQueries = 6,
                    successfulQueries = 6,
                    failedQueries = 0,
                    timedOutQueries = 0,
                    averageLatencyMs = 19,
                    medianLatencyMs = 18,
                    failureRatePercent = 0f,
                    timeoutRatePercent = 0f
                )
            )
        )

        assertEquals("Cloudflare", ranked[0].provider.name)
        assertTrue(ranked[0].recommended)
        assertFalse(ranked[1].recommended)
        assertFalse(ranked[2].recommended)
    }
}
