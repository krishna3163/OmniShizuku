// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.ipp

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IppCodecTest {

    @Test
    fun buildPrinterUri_handlesIpv4HostnameIpv6AndTls() {
        assertEquals(
            "ipp://192.168.1.50:631/ipp/print",
            IppCodec.buildPrinterUri("192.168.1.50", "631", "ipp/print", useTls = false).getOrThrow(),
        )
        assertEquals(
            "ipps://printer.local:443/printers/lab",
            IppCodec.buildPrinterUri("printer.local", "443", "/printers/lab", useTls = true).getOrThrow(),
        )
        assertEquals(
            "ipp://[fe80::1]:631/ipp/print",
            IppCodec.buildPrinterUri("fe80::1", "631", "", useTls = false).getOrThrow(),
        )
        assertEquals(
            "https://printer.local:443/printers/lab",
            IppCodec.toHttpUrl("ipps://printer.local:443/printers/lab"),
        )
    }

    @Test
    fun buildPrinterUri_rejectsInvalidInputs() {
        assertTrue(IppCodec.buildPrinterUri("", "631", "/ipp/print").isFailure)
        assertTrue(IppCodec.buildPrinterUri("192.168.1.1", "0", "/ipp/print").isFailure)
        assertTrue(IppCodec.buildPrinterUri("192.168.1.1", "631", "/bad path?x=1").isFailure)
    }

    @Test
    fun encodeGetPrinterAttributesRequest_writesValidHeaderAndEndTag() {
        val bytes = IppCodec.encodeGetPrinterAttributesRequest("ipp://192.168.1.50:631/ipp/print", requestId = 7)
        assertEquals(1, bytes[0].toInt())
        assertEquals(1, bytes[1].toInt())
        assertEquals(0x00, bytes[2].toInt())
        assertEquals(IppCodec.OP_GET_PRINTER_ATTRIBUTES, bytes[3].toInt() and 0xFF)
        assertEquals(0x03, bytes.last().toInt() and 0xFF)
    }

    @Test
    fun encodePrintJobRequest_rejectsEmptyAndOversizedBody() {
        assertTrue(IppCodec.encodePrintJobRequest("ipp://127.0.0.1:631/ipp/print", "job", "").isFailure)
        val oversized = "A".repeat(IppCodec.MAX_TEST_PAGE_BYTES + 1)
        assertTrue(IppCodec.encodePrintJobRequest("ipp://127.0.0.1:631/ipp/print", "job", oversized).isFailure)
    }

    @Test
    fun parseIppResponse_extractsAttributesEnumsAndMultiValueMimeTypes() {
        val baos = ByteArrayOutputStream()
        val out = DataOutputStream(baos)
        out.writeByte(2) // IPP 2.0
        out.writeByte(0)
        out.writeShort(0x0000) // successful-ok
        out.writeInt(42)
        out.writeByte(0x04) // printer-attributes-tag
        writeStringAttr(out, 0x42, "printer-name", "Lab Laser")
        writeStringAttr(out, 0x41, "printer-make-and-model", "Generic PCL")
        writeEnumAttr(out, "printer-state", 3) // Idle
        writeBoolAttr(out, "printer-is-accepting-jobs", true)
        writeStringAttr(out, 0x44, "printer-state-reasons", "none")
        writeStringAttr(out, 0x49, "document-format-supported", "text/plain")
        writeStringAttr(out, 0x49, "", "application/pdf")
        out.writeByte(0x03) // end-of-attributes-tag
        out.flush()

        val parsed = IppCodec.parseIppResponse("ipp://192.168.1.50:631/ipp/print", baos.toByteArray(), 18L).getOrThrow()
        assertEquals("2.0", parsed.ippVersion)
        assertEquals("successful-ok", parsed.statusLabel)
        assertEquals("Lab Laser", parsed.printerName)
        assertEquals("Generic PCL", parsed.makeAndModel)
        assertEquals("Idle", parsed.stateLabel)
        assertEquals(true, parsed.isAcceptingJobs)
        assertEquals(listOf("none"), parsed.stateReasons)
        assertEquals(listOf("text/plain", "application/pdf"), parsed.supportedMimeTypes)
        assertEquals(18L, parsed.responseTimeMs)
    }

    @Test
    fun parseIppResponse_rejectsTruncatedPacket() {
        assertTrue(IppCodec.parseIppResponse("ipp://127.0.0.1:631/ipp/print", ByteArray(4)).isFailure)
    }

    private fun writeStringAttr(out: DataOutputStream, tag: Int, name: String, value: String) {
        val n = name.toByteArray(StandardCharsets.US_ASCII)
        val v = value.toByteArray(StandardCharsets.UTF_8)
        out.writeByte(tag)
        out.writeShort(n.size)
        out.write(n)
        out.writeShort(v.size)
        out.write(v)
    }

    private fun writeEnumAttr(out: DataOutputStream, name: String, value: Int) {
        val n = name.toByteArray(StandardCharsets.US_ASCII)
        out.writeByte(0x23)
        out.writeShort(n.size)
        out.write(n)
        out.writeShort(4)
        out.writeInt(value)
    }

    private fun writeBoolAttr(out: DataOutputStream, name: String, value: Boolean) {
        val n = name.toByteArray(StandardCharsets.US_ASCII)
        out.writeByte(0x22)
        out.writeShort(n.size)
        out.write(n)
        out.writeShort(1)
        out.writeByte(if (value) 1 else 0)
    }
}
