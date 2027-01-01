// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.nfc

import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NfcTagCodecTest {

    @Test
    fun formatUidHex_formatsUppercaseColonSeparated() {
        val uid = byteArrayOf(0x04, 0xA2.toByte(), 0x1B, 0x00, 0x9C.toByte())
        assertEquals("04:A2:1B:00:9C", NfcTagCodec.formatUidHex(uid))
    }

    @Test
    fun formatUidHex_returnsUnknownForNullOrEmpty() {
        assertEquals("Unknown", NfcTagCodec.formatUidHex(null))
        assertEquals("Unknown", NfcTagCodec.formatUidHex(ByteArray(0)))
    }

    @Test
    fun normalizeTechNames_mapsDeduplicatesAndSorts() {
        val raw = arrayOf(
            "android.nfc.tech.NfcA",
            "android.nfc.tech.Ndef",
            "android.nfc.tech.NfcA",
            "com.example.CustomTech",
        )
        assertEquals(
            listOf("CustomTech", "NDEF", "NFC-A (ISO 14443-3A)"),
            NfcTagCodec.normalizeTechNames(raw),
        )
    }

    @Test
    fun decodeWellKnownTextPayload_decodesUtf8() {
        val lang = "en".toByteArray(StandardCharsets.US_ASCII)
        val text = "Hello Lab".toByteArray(StandardCharsets.UTF_8)
        val payload = byteArrayOf(lang.size.toByte()) + lang + text
        assertEquals("en" to "Hello Lab", NfcTagCodec.decodeWellKnownTextPayload(payload))
    }

    @Test
    fun decodeWellKnownTextPayload_decodesUtf16() {
        val lang = "en".toByteArray(StandardCharsets.US_ASCII)
        val text = "Omni".toByteArray(StandardCharsets.UTF_16)
        val status = (0x80 or lang.size).toByte()
        val payload = byteArrayOf(status) + lang + text
        assertEquals("en" to "Omni", NfcTagCodec.decodeWellKnownTextPayload(payload))
    }

    @Test
    fun decodeWellKnownTextPayload_rejectsOutOfBoundsLanguageLength() {
        val payload = byteArrayOf(0x0A, 'e'.code.toByte(), 'n'.code.toByte())
        assertNull(NfcTagCodec.decodeWellKnownTextPayload(payload))
    }

    @Test
    fun decodeWellKnownUriPayload_expandsKnownPrefix() {
        val payload = byteArrayOf(0x04) + "github.com/krishna3163/OmniShizuku".toByteArray(StandardCharsets.UTF_8)
        assertEquals(
            "https://github.com/krishna3163/OmniShizuku",
            NfcTagCodec.decodeWellKnownUriPayload(payload),
        )
    }

    @Test
    fun decodeWellKnownUriPayload_handlesUnknownPrefixCodeSafely() {
        val payload = byteArrayOf(0x7F) + "example:raw".toByteArray(StandardCharsets.UTF_8)
        assertEquals("example:raw", NfcTagCodec.decodeWellKnownUriPayload(payload))
    }

    @Test
    fun sanitizeDisplayText_stripsControlCharsAndTruncates() {
        val cleaned = NfcTagCodec.sanitizeDisplayText("ab\u0000\u0007c\nd\u007F", maxLength = 4)
        assertEquals("abc\n…", cleaned)
    }

    @Test
    fun buildSummaryLine_includesUidTechAndRecordCount() {
        val snapshot = NfcTagSnapshot(
            uidHex = "04:AA:BB:CC",
            detectedAtMs = 1_700_000_000_000L,
            technologies = listOf("NDEF", "NFC-A (ISO 14443-3A)"),
            records = listOf(NfcNdefRecordInfo.WellKnownUri("https://example.com", byteSize = 12)),
        )
        assertEquals(
            "UID 04:AA:BB:CC | NDEF, NFC-A (ISO 14443-3A) | 1 NDEF record",
            NfcTagCodec.buildSummaryLine(snapshot),
        )
    }
}
