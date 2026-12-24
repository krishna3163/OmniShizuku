package moe.shizuku.manager.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothCommandInputValidatorTest {

    private val macRegex = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")
    private val binRegex = Regex("^/(?:system/bin|system/xbin|vendor/bin|su/bin|sbin|data/local/tmp)/[A-Za-z0-9._-]+$")

    @Test
    fun `accepts valid bluetooth mac addresses`() {
        assertTrue(macRegex.matches("AA:BB:CC:DD:EE:FF"))
        assertTrue(macRegex.matches("01:23:45:67:89:ab"))
    }

    @Test
    fun `rejects shell injection payloads in mac address`() {
        val payloads = listOf(
            "AA:BB:CC:DD:EE:FF; id",
            "AA:BB:CC:DD:EE:FF && reboot",
            "$(whoami)",
            "' || sh -c id #",
            "AA:BB:CC:DD:EE:ZZ",
            ""
        )
        payloads.forEach { payload ->
            assertFalse("Expected rejection for payload: $payload", macRegex.matches(payload))
        }
    }

    @Test
    fun `accepts only safe absolute binary paths`() {
        assertTrue(binRegex.matches("/system/bin/hcitool"))
        assertTrue(binRegex.matches("/data/local/tmp/l2ping"))
        assertFalse(binRegex.matches("/data/local/tmp/l2ping; id"))
        assertFalse(binRegex.matches("../../../bin/sh"))
    }
}
