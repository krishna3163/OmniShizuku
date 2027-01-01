package moe.shizuku.manager.labs.toolkit.ir

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IrPatternCodecTest {

    @Test
    fun encodeNec_matchesExactFrameForAddress00Command01() {
        val expected = intArrayOf(
            9_000, 4_500,
            562, 562, 562, 562, 562, 562, 562, 562, 562, 562, 562, 562, 562, 562, 562, 562,
            562, 1_687, 562, 1_687, 562, 1_687, 562, 1_687, 562, 1_687, 562, 1_687, 562, 1_687, 562, 1_687,
            562, 1_687, 562, 562, 562, 562, 562, 562, 562, 562, 562, 562, 562, 562, 562, 562,
            562, 562, 562, 1_687, 562, 1_687, 562, 1_687, 562, 1_687, 562, 1_687, 562, 1_687, 562, 1_687,
            562
        )
        assertArrayEquals(expected, IrPatternCodec.encodeNec(address = 0x00, command = 0x01))
    }

    @Test
    fun encodeRc5_matchesExactMergedManchesterDurations() {
        val expectedToggleFalse = intArrayOf(
            889, 889, 1_778, 889, 889, 889, 889, 889,
            889, 889, 889, 889, 889, 889, 889, 889,
            889, 1_778, 889, 889, 1_778, 889, 889, 889
        )
        val expectedToggleTrue = intArrayOf(
            889, 889, 889, 889, 1_778, 889, 889, 889,
            889, 889, 889, 889, 889, 889, 889, 889,
            889, 1_778, 889, 889, 1_778, 889, 889, 889
        )
        assertArrayEquals(
            expectedToggleFalse,
            IrPatternCodec.encodeRc5(address = 0x00, command = 0x0C, toggle = false)
        )
        assertArrayEquals(
            expectedToggleTrue,
            IrPatternCodec.encodeRc5(address = 0x00, command = 0x0C, toggle = true)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun encodeRc5_rejectsOutOfRangeAddress() {
        IrPatternCodec.encodeRc5(address = 0x20, command = 0x00)
    }

    @Test(expected = IllegalArgumentException::class)
    fun encodeRc5_rejectsOutOfRangeCommand() {
        IrPatternCodec.encodeRc5(address = 0x00, command = 0x40)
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
    fun parseHexByte_rejectsSignedValuesAndValidatesCarrierHz() {
        assertEquals(0x0F, IrPatternCodec.parseHexByte("0x0f").getOrThrow())
        assertTrue(IrPatternCodec.parseHexByte("-1").isFailure)
        assertTrue(IrPatternCodec.parseHexByte("+1").isFailure)
        assertTrue(IrPatternCodec.parseHexByte("0x-1").isFailure)
        assertTrue(IrPatternCodec.parseHexByte("FFF").isFailure)
        assertTrue(IrPatternCodec.isValidCarrierHz(38_000))
        assertFalse(IrPatternCodec.isValidCarrierHz(5_000))
    }
}
