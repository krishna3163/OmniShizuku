package moe.shizuku.manager.labs.toolkit.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkInputValidatorTest {

    @Test
    fun validateHost_acceptsHostnamesAndIpLiterals() {
        assertEquals("example.com", NetworkInputValidator.validateHost("  example.com ").getOrThrow())
        assertEquals("192.168.1.1", NetworkInputValidator.validateHost("192.168.1.1").getOrThrow())
        assertEquals("2001:db8::1", NetworkInputValidator.validateHost("2001:db8::1").getOrThrow())
        assertEquals("fe80::1%wlan0", NetworkInputValidator.validateHost("fe80::1%wlan0").getOrThrow())
        assertEquals("fe80::1%3", NetworkInputValidator.validateHost("fe80::1%3").getOrThrow())
    }

    @Test
    fun validateHost_rejectsInvalidInputs() {
        assertTrue(NetworkInputValidator.validateHost("   ").isFailure)
        assertTrue(NetworkInputValidator.validateHost("bad host").isFailure)
        assertTrue(NetworkInputValidator.validateHost("example.com;id").isFailure)
        assertTrue(NetworkInputValidator.validateHost("-bad.local").isFailure)
        assertTrue(NetworkInputValidator.validateHost("a".repeat(254)).isFailure)
        assertTrue(NetworkInputValidator.validateHost("fe80::1%").isFailure)
        assertTrue(NetworkInputValidator.validateHost("fe80::1%a%b").isFailure)
        assertTrue(NetworkInputValidator.validateHost("example.com%wlan0").isFailure)
        assertTrue(NetworkInputValidator.validateHost("fe80::1%bad/if").isFailure)
    }

    @Test
    fun validatePort_acceptsValidRangeAndRejectsInvalidValues() {
        assertEquals(443, NetworkInputValidator.validatePort("443").getOrThrow())
        assertEquals(1, NetworkInputValidator.validatePort("1").getOrThrow())
        assertEquals(65_535, NetworkInputValidator.validatePort("65535").getOrThrow())
        assertTrue(NetworkInputValidator.validatePort("0").isFailure)
        assertTrue(NetworkInputValidator.validatePort("-80").isFailure)
        assertTrue(NetworkInputValidator.validatePort("65536").isFailure)
        assertTrue(NetworkInputValidator.validatePort("https").isFailure)
    }
}
