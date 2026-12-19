package com.droid.dolphy

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class HexUtilsTest {

    @Test
    fun `parses compact, spaced and prefixed input`() {
        assertArrayEquals(byteArrayOf(0x0A, 0xFF.toByte()), HexUtils.hexToByteArray("0AFF"))
        assertArrayEquals(byteArrayOf(0x0A, 0xFF.toByte()), HexUtils.hexToByteArray("0x0a ff"))
        assertArrayEquals(byteArrayOf(0x01), HexUtils.hexToByteArray(" 01 "))
    }

    @Test
    fun `rejects odd length, empty input and non-hex characters`() {
        assertThrows(IllegalArgumentException::class.java) { HexUtils.hexToByteArray("abc") }
        assertThrows(IllegalArgumentException::class.java) { HexUtils.hexToByteArray("   ") }
        assertThrows(IllegalArgumentException::class.java) { HexUtils.hexToByteArray("zz") }
    }

    @Test
    fun `company code accepts prefixes and rejects overflow`() {
        assertEquals(0x004C, HexUtils.parseCompanyCode("0x004C"))
        assertEquals(0xFFFF, HexUtils.parseCompanyCode("FFFF"))
        assertThrows(IllegalArgumentException::class.java) { HexUtils.parseCompanyCode("") }
        assertThrows(IllegalArgumentException::class.java) { HexUtils.parseCompanyCode("not-hex") }
        assertThrows(IllegalArgumentException::class.java) { HexUtils.parseCompanyCode("123456789") }
    }
}
