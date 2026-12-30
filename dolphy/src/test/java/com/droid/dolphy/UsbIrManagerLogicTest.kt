package com.droid.dolphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbIrManagerLogicTest {

    @Test
    fun `elksmart parses device id reply after a leading detect sequence`() {
        val noise = byteArrayOf(0xFF.toByte(), 0x55, 0x02, 0x00, 0xEE.toByte(), 0x10)
        val id = byteArrayOf(0xFC.toByte(), 0xFC.toByte(), 0xFC.toByte(), 0xFC.toByte(), 0x02, 0xAA.toByte())
        val buf = noise + id
        val reply = parseElkSmartHandshakeReply(buf, buf.size)
        assertEquals(ElkSmartHandshakeReply.DeviceId(0x02, 0xAA), reply)
    }

    @Test
    fun `elksmart accepts the FA version reply without sending an ACK`() {
        val buf = byteArrayOf(
            0xFA.toByte(), 0xFA.toByte(), 0xFA.toByte(), 0xFA.toByte(),
            0x45, 0x54, 0x32, 0x31
        )
        val reply = parseElkSmartHandshakeReply(buf, buf.size)
        assertTrue(reply is ElkSmartHandshakeReply.Version)
        assertEquals(listOf(0x45, 0x54, 0x32, 0x31), (reply as ElkSmartHandshakeReply.Version).payload)
    }

    @Test
    fun `elksmart rejects incomplete or unrelated replies`() {
        val short = byteArrayOf(0xFC.toByte(), 0xFC.toByte(), 0xFC.toByte(), 0xFC.toByte())
        assertNull(parseElkSmartHandshakeReply(short, short.size))
        val garbage = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07)
        assertNull(parseElkSmartHandshakeReply(garbage, garbage.size))
        assertNull(parseElkSmartHandshakeReply(garbage, 2))
        val exactlySix = byteArrayOf(0xFC.toByte(), 0xFC.toByte(), 0xFC.toByte(), 0xFC.toByte(), 0x70, 0x01)
        assertEquals(ElkSmartHandshakeReply.DeviceId(0x70, 0x01), parseElkSmartHandshakeReply(exactlySix, exactlySix.size))
    }

    @Test
    fun `elksmart subtype comes from the reply and falls back to the PID`() {
        assertEquals("D226", resolveElkSmartSubtype(ElkSmartHandshakeReply.DeviceId(0x02, 0xAA), 0x0134))
        assertEquals("D552", resolveElkSmartSubtype(ElkSmartHandshakeReply.DeviceId(0x70, 0x01), 0x02AA))
        assertEquals("D552", resolveElkSmartSubtype(ElkSmartHandshakeReply.DeviceId(0x12, 0x34), 0x0132))
        assertEquals("D226", resolveElkSmartSubtype(ElkSmartHandshakeReply.Version(emptyList()), 0x02AA))
        assertEquals("D552", resolveElkSmartSubtype(ElkSmartHandshakeReply.Version(emptyList()), 0x0132))
        assertEquals("D552", resolveElkSmartSubtype(null, 0x0130))
    }

    @Test
    fun `endpoint pairs put matching numbers first then cross pairs`() {
        assertEquals(listOf(1 to 1, 2 to 2, 1 to 2, 2 to 1), endpointPairs(listOf(2, 1), listOf(1, 2)))
        assertEquals(listOf(2 to 2, 2 to 1), endpointPairs(listOf(2), listOf(1, 2)))
        assertTrue(endpointPairs(emptyList(), listOf(1)).isEmpty())
        assertTrue(endpointPairs(listOf(1), emptyList()).isEmpty())
    }

    @Test
    fun `candidate ranking tries bulk endpoints on every interface before interrupt`() {
        val interfaces = listOf(
            InterfaceEndpointInfo(
                interfaceIndex = 0,
                bulkOut = emptyList(),
                bulkIn = emptyList(),
                interruptOut = listOf(1),
                interruptIn = listOf(1)
            ),
            InterfaceEndpointInfo(
                interfaceIndex = 1,
                bulkOut = listOf(2),
                bulkIn = listOf(1),
                interruptOut = emptyList(),
                interruptIn = emptyList()
            ),
            InterfaceEndpointInfo(
                interfaceIndex = 2,
                bulkOut = listOf(1),
                bulkIn = listOf(1)
            )
        )
        val ranked = rankEndpointCandidates(interfaces)
        assertEquals(
            listOf(
                EndpointCandidate(1, 2, 1, bulk = true),
                EndpointCandidate(2, 1, 1, bulk = true),
                EndpointCandidate(0, 1, 1, bulk = false)
            ),
            ranked
        )
    }

    @Test
    fun `serial bridge chips are named and supported dongles are not`() {
        assertEquals("CH340", usbSerialBridgeName(0x1A86, 0x7523))
        assertEquals("CH341", usbSerialBridgeName(0x1A86, 0x5523))
        assertEquals("CP2102", usbSerialBridgeName(0x10C4, 0xEA60))
        assertEquals("FT232", usbSerialBridgeName(0x0403, 0x6001))
        assertEquals("PL2303", usbSerialBridgeName(0x067B, 0x2303))
        assertNull(usbSerialBridgeName(0x10C4, 0x8468))
        assertNull(usbSerialBridgeName(0x045C, 0x0134))
        assertNull(usbSerialBridgeName(0x045C, 0x02AA))
    }

    @Test
    fun `vendor defined HID is detected but keyboards and mice are ignored`() {
        assertTrue(isVendorDefinedHid(listOf(Triple(0x03, 0x00, 0x00))))
        assertFalse(isVendorDefinedHid(listOf(Triple(0x03, 0x01, 0x01))))
        assertFalse(isVendorDefinedHid(listOf(Triple(0x03, 0x01, 0x02))))
        assertFalse(isVendorDefinedHid(listOf(Triple(0xFF, 0x00, 0x00))))
        assertFalse(isVendorDefinedHid(emptyList()))
    }

    @Test
    fun `elksmart frames are spaced like the vendor app`() {
        assertEquals(2, ElkSmartBulkEncoder().interFrameDelayMs)
    }

    @Test
    fun `permission gate asks once and waits for retry after a denial`() {
        val gate = UsbPermissionGate()
        assertTrue(gate.shouldRequest(7, hasPermission = false))
        // Still waiting for the dialog result: no second request on onResume.
        assertFalse(gate.shouldRequest(7, hasPermission = false))
        gate.onResult(7, granted = false)
        // Denied: no automatic prompt loop.
        assertFalse(gate.shouldRequest(7, hasPermission = false))
        gate.onAttach(7)
        assertTrue(gate.shouldRequest(7, hasPermission = false))
        gate.onResult(7, granted = true)
        assertFalse(gate.shouldRequest(7, hasPermission = true))
        gate.onResult(7, granted = false)
        gate.reset()
        assertTrue(gate.shouldRequest(7, hasPermission = false))
    }

    @Test
    fun `permission gate clears its state on detach`() {
        val gate = UsbPermissionGate()
        assertTrue(gate.shouldRequest(3, hasPermission = false))
        gate.onResult(3, granted = false)
        gate.onDetach(3)
        assertTrue(gate.shouldRequest(3, hasPermission = false))
    }
}
