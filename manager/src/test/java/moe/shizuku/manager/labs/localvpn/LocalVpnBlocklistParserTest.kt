package moe.shizuku.manager.labs.localvpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalVpnBlocklistParserTest {

    @Test
    fun parsesHostsAdblockAndPlainDomainsWhileSkippingJunk() {
        val raw = """
            # Comment line
            ! Adblock header
            [Adblock Plus 2.0]
            127.0.0.1 localhost
            0.0.0.0 0.0.0.0
            0.0.0.0 ads.example.com # inline comment
            127.0.0.1 tracker.test.org
            ||analytics.sample.net^
            plain.domain.io
            not_a_valid_domain_with_no_dot
            bad..domain.com
        """.trimIndent()
        assertEquals(
            setOf("ads.example.com", "tracker.test.org", "analytics.sample.net", "plain.domain.io"),
            LocalVpnBlocklistRepository.parseListContent(raw)
        )
    }

    @Test
    fun defaultSourcesHaveAttributionAndHttpsUrls() {
        val sources = LocalVpnBlocklistRepository.defaultSources()
        assertTrue(sources.isNotEmpty())
        for (src in sources) {
            assertTrue(src.url.startsWith("https://"))
            assertTrue(src.attribution.isNotBlank())
            assertTrue(src.licence.isNotBlank())
        }
    }

    @Test
    fun respectsMaxLinesSafetyLimit() {
        val content = (1..20).joinToString("\n") { "d$it.example.com" }
        val parsed = LocalVpnBlocklistRepository.parseListContent(content, maxLines = 5)
        assertEquals(5, parsed.size)
        assertFalse(parsed.contains("d10.example.com"))
    }
}
