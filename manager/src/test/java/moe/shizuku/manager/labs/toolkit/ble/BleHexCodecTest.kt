package moe.shizuku.manager.labs.toolkit.ble

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BleHexCodecTest {

    @Test
    fun parseHexBytes_acceptsSpacesColonsAndHyphens() {
        val parsed = BleHexCodec.parseHexBytes("4f 53:01-0a").getOrThrow()
        assertArrayEquals(byteArrayOf(0x4F, 0x53, 0x01, 0x0A), parsed)
        assertEquals("4F 53 01 0A", BleHexCodec.formatHex(parsed))
    }

    @Test
    fun parseHexBytes_rejectsInvalidInputs() {
        assertTrue(BleHexCodec.parseHexBytes("   ").isFailure)
        assertTrue(BleHexCodec.parseHexBytes("4F5").isFailure)
        assertTrue(BleHexCodec.parseHexBytes("ZZ 00").isFailure)
        assertTrue(BleHexCodec.parseHexBytes("00".repeat(25)).isFailure)
    }
}
