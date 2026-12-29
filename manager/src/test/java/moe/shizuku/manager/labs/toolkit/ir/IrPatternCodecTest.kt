package moe.shizuku.manager.labs.toolkit.ir

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IrPatternCodecTest {

    @Test
    fun encodeNec_producesStandard67PulseFrame() {
        val pattern = IrPatternCodec.encodeNec(address = 0x00, command = 0x01)
        assertEquals(67, pattern.size)
        assertEquals(9_000, pattern[0])
        assertEquals(4_500, pattern[1])
        assertEquals(562, pattern.last())
        assertTrue(pattern.all { it > 0 })
    }

    @Test
    fun encodeRc5_producesPositiveDurationsAndHonorsToggle() {
        val frameA = IrPatternCodec.encodeRc5(address = 0x00, command = 0x0C, toggle = false)
        val frameB = IrPatternCodec.encodeRc5(address = 0x00, command = 0x0C, toggle = true)
        assertTrue(frameA.isNotEmpty())
        assertTrue(frameA.all { it > 0 })
        assertFalse(frameA.contentEquals(frameB))
    }

    @Test
    fun parseRawPattern_acceptsValidInputAndFormatsBack() {
        val parsed = IrPatternCodec.parseRawPattern("9000, 4500 562;562").getOrThrow()
        assertArrayEquals(intArrayOf(9_000, 4_500, 562, 562), parsed)
        assertEquals("9000, 4500, 562, 562", IrPatternCodec.formatPattern(parsed))
    }

    @Test
    fun parseRawPattern_rejectsInvalidAndOversizedInputs() {
        assertTrue(IrPatternCodec.parseRawPattern("   ").isFailure)
        assertTrue(IrPatternCodec.parseRawPattern("9000, abc").isFailure)
        assertTrue(IrPatternCodec.parseRawPattern("5, 500").isFailure)
        assertTrue(IrPatternCodec.parseRawPattern("150000, 500").isFailure)
        val tooMany = List(IrPatternCodec.MAX_PATTERN_ENTRIES + 1) { "500" }.joinToString(",")
        assertTrue(IrPatternCodec.parseRawPattern(tooMany).isFailure)
    }

    @Test
    fun parseHexByte_andValidateCarrierHz() {
        assertEquals(0x0F, IrPatternCodec.parseHexByte("0x0f").getOrThrow())
        assertTrue(IrPatternCodec.parseHexByte("FFF").isFailure)
        assertTrue(IrPatternCodec.isValidCarrierHz(38_000))
        assertFalse(IrPatternCodec.isValidCarrierHz(5_000))
    }
}
