package moe.shizuku.manager.dns

import moe.shizuku.manager.utils.DnsHostnameValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsPresetCatalogTest {

    @Test
    fun allPresetsHaveUniqueNamesAndValidHostnames() {
        val presets = DnsPresetCatalog.presets
        assertTrue("Expected built-in DNS presets", presets.size >= 15)
        assertEquals(presets.size, presets.map { it.name }.toSet().size)
        for (preset in presets) {
            assertTrue("Blank preset name", preset.name.isNotBlank())
            assertTrue("Blank preset description", preset.description.isNotBlank())
            assertNotNull("Invalid preset hostname: ${preset.hostname}", DnsHostnameValidator.normalize(preset.hostname))
        }
        val hosts = presets.map { it.hostname }.toSet()
        assertTrue("one.one.one.one" in hosts)
        assertTrue("dns.adguard-dns.com" in hosts)
        assertTrue("dns.quad9.net" in hosts)
    }

    @Test
    fun privateDnsModesExposeExpectedGlobalSettingKeys() {
        assertEquals("off", PrivateDnsManager.DnsMode.OFF.modeKey)
        assertEquals("opportunistic", PrivateDnsManager.DnsMode.AUTOMATIC.modeKey)
        assertEquals("hostname", PrivateDnsManager.DnsMode.CUSTOM.modeKey)
    }
}
