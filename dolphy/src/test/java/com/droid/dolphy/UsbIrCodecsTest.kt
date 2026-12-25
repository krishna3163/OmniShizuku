package com.droid.dolphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbIrCodecsTest {

    @Test
    fun `elksmart timings are prescaled by 16 before LEB128`() {
        val encoder = ElkSmartBulkEncoder()

        fun encode(us: Int): List<Int> {
            val out = mutableListOf<Byte>()
            encoder.compressValueUs(us, out)
            return out.map { it.toInt() and 0xFF }
        }

        // Values from the reverse-engineered protocol reference table.
        assertEquals(listOf(0x23), encode(560))
        assertEquals(listOf(0x6A), encode(1690))
        assertEquals(listOf(0x99, 0x02), encode(4500))
        assertEquals(listOf(0xB3, 0x04), encode(9000))
        assertEquals(listOf(0xC4, 0x13), encode(40000))
    }

    @Test
    fun `elksmart pulse dictionary is ordered by duration not frequency`() {
        val encoder = ElkSmartBulkEncoder()
        // Most frequent pair is also the longer one. The protocol wants the
        // shorter pair as pair0 (0x00) and the longer as pair1 (0x01), with
        // pair1 written first in the header.
        val pulses = listOf(
            9000 to 4500,
            9000 to 4500,
            9000 to 4500,
            560 to 560,
            560 to 560,
        )
        val out = encoder.compressPulses(pulses).map { it.toInt() and 0xFF }

        // Header: pair1 (9000,4500) then pair0 (560,560), then FF FF FF.
        assertEquals(
            listOf(0xB3, 0x04, 0x99, 0x02, 0x23, 0x23, 0xFF, 0xFF, 0xFF),
            out.take(9)
        )
        // Body: three 0x01 (long pair), two 0x00 (short pair).
        assertEquals(listOf(0x01, 0x01, 0x01, 0x00, 0x00), out.drop(9))
    }

    @Test
    fun `elksmart transmission starts with preamble and mangled carrier`() {
        val encoder = ElkSmartBulkEncoder()
        val frames = encoder.encode(38000, intArrayOf(9000, 4500, 560, 560))
        assertTrue(frames != null && frames.isNotEmpty())
        val first = frames!!.first().map { it.toInt() and 0xFF }
        // Preamble + mangle(0x94) mangle(0x08) mangle(0x6F) for 38000 Hz.
        assertEquals(listOf(0xFF, 0xFF, 0xFF, 0xFF, 0xD6, 0xEF, 0x09), first.take(7))
    }

    @Test
    fun `mangle and checksum match the protocol examples`() {
        val encoder = ElkSmartBulkEncoder()
        assertEquals(0xE3, encoder.mangleByte(0x38).toInt() and 0xFF)

        val frame = ByteArray(62) { 0x01 }
        // Sum = 62 = 0x3E -> raw = 0x30 | 0x00 = 0x30 -> mangle(0x30).
        val expected = encoder.mangleByte((62 and 0xF0) or ((62 shr 8) and 0x0F))
        assertEquals(expected, encoder.checksum62(frame))
    }

    @Test
    fun `elksmart delay covers the full signal length`() {
        val encoder = ElkSmartBulkEncoder()
        assertEquals(80, encoder.postTransmitDelayMs(intArrayOf(100, 100)))
        assertEquals(80, encoder.postTransmitDelayMs(intArrayOf(9000, 4500, 560, 560)))
        assertTrue(encoder.postTransmitDelayMs(intArrayOf(9000, 40000)) >= 60)
    }

    @Test
    fun `legacy encoder builds ST frames`() {
        val encoder = LegacyBulkStEncoder()
        val frames = encoder.encode(38000, intArrayOf(9000, 4500, 560, 560))
        assertTrue(frames != null && frames.isNotEmpty())
        val frame = frames!!.first().map { it.toInt() and 0xFF }
        assertEquals(0x02, frame[0])
        assertEquals(listOf(0x53, 0x54), frame.subList(5, 7))
        assertTrue(encoder.postTransmitDelayMs(intArrayOf(9000, 4500)) >= 25)
    }

    @Test
    fun `endpoint picker prefers matching numbers and falls back to any bulk pair`() {
        assertEquals(1 to 1, chooseEndpointPairNumbers(listOf(2, 1), listOf(1, 2)))
        // OUT 0x02 and IN 0x01 (address 0x81) is a valid pair.
        assertEquals(2 to 1, chooseEndpointPairNumbers(listOf(2), listOf(1)))
        assertEquals(3 to 4, chooseEndpointPairNumbers(listOf(3, 5), listOf(4, 6)))
        assertNull(chooseEndpointPairNumbers(emptyList(), listOf(1)))
        assertNull(chooseEndpointPairNumbers(listOf(1), emptyList()))
    }

    @Test
    fun `all known dongle ids are recognised`() {
        val known = listOf(
            0x10C4 to 0x8468,
            0x045E to 0x8468,
            0x045C to 0x0130,
            0x045C to 0x0131,
            0x045C to 0x0132,
            0x045C to 0x0133,
            0x045C to 0x0134,
            0x045C to 0x014A,
            0x045C to 0x0184,
            0x045C to 0x0189,
            0x045C to 0x018F,
            0x045C to 0x0195,
            0x045C to 0x02AA,
        )
        known.forEach { (vid, pid) ->
            assertTrue("$vid:$pid", UsbIrManager.isSupportedId(vid, pid))
        }
        assertFalse(UsbIrManager.isSupportedId(0x045C, 0x0001))
        assertFalse(UsbIrManager.isSupportedId(0x1234, 0x5678))
    }
}
