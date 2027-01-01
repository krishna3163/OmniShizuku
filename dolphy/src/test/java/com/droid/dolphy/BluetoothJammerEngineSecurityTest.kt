package com.droid.dolphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BluetoothJammerEngineSecurityTest {

    @Test
    fun requireSafeMac_acceptsCanonicalAndNormalizesCase() {
        assertEquals("AA:BB:CC:DD:EE:FF", BluetoothJammerEngine.requireSafeMac("AA:BB:CC:DD:EE:FF"))
        assertEquals("00:1A:2B:3C:4D:5E", BluetoothJammerEngine.requireSafeMac("  00:1a:2b:3c:4d:5e  "))
    }

    @Test
    fun requireSafeMac_rejectsShellMetacharactersAndInvalidFormats() {
        val invalid = listOf(
            "",
            "AA:BB:CC:DD:EE",
            "AA:BB:CC:DD:EE:FF; id",
            "AA:BB:CC:DD:EE:FF$(reboot)",
            "AA:BB:CC:DD:EE:FF`whoami`",
            "AA:BB:CC:DD:EE:FF | cat /etc/passwd",
            "GG:HH:II:JJ:KK:LL",
        )
        for (input in invalid) {
            assertThrows("Expected rejection for: $input", IllegalArgumentException::class.java) {
                BluetoothJammerEngine.requireSafeMac(input)
            }
        }
    }

    @Test
    fun requireSafeBinary_acceptsOnlyAllowlistedPaths() {
        assertEquals("/system/bin/l2ping", BluetoothJammerEngine.requireSafeBinary("/system/bin/l2ping"))
        assertEquals("/system/xbin/hcitool", BluetoothJammerEngine.requireSafeBinary("/system/xbin/hcitool"))
    }

    @Test
    fun requireSafeBinary_rejectsUnexpectedNamesAndTraversal() {
        val invalid = listOf(
            "",
            "l2ping",
            "/system/bin/sh",
            "/system/bin/nc",
            "/tmp/l2ping",
            "/system/bin/l2ping;id",
            "/system/bin/../l2ping",
            "/system/bin/$(whoami)",
        )
        for (path in invalid) {
            assertThrows("Expected rejection for: $path", IllegalArgumentException::class.java) {
                BluetoothJammerEngine.requireSafeBinary(path)
            }
        }
    }
}
