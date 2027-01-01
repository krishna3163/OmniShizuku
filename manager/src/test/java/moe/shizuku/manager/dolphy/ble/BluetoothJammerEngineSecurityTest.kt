package moe.shizuku.manager.dolphy.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BluetoothJammerEngineSecurityTest {

    @Test
    fun requireSafeMac_normalizesValidMac() {
        assertEquals("00:1A:2B:3C:4D:5E", BluetoothJammerEngine.requireSafeMac("00:1a:2b:3c:4d:5e"))
    }

    @Test
    fun requireSafeMac_rejectsInjection() {
        assertThrows(IllegalArgumentException::class.java) {
            BluetoothJammerEngine.requireSafeMac("AA:BB:CC:DD:EE:FF; reboot")
        }
    }

    @Test
    fun requireSafeBinary_rejectsNonAllowlistedBinary() {
        assertThrows(IllegalArgumentException::class.java) {
            BluetoothJammerEngine.requireSafeBinary("/system/bin/sh")
        }
    }
}
