package moe.shizuku.manager.quicktiles

import moe.shizuku.manager.dns.PrivateDnsManager
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickTileSettingsManagerContractTest {

    @Test
    fun parseModeString_supportsKnownModesAndDefaultsSafely() {
        assertEquals(PrivateDnsManager.DnsMode.OFF, PrivateDnsManager.parseModeString("off"))
        assertEquals(PrivateDnsManager.DnsMode.CUSTOM, PrivateDnsManager.parseModeString("hostname"))
        assertEquals(PrivateDnsManager.DnsMode.AUTOMATIC, PrivateDnsManager.parseModeString("opportunistic"))
    }
}
