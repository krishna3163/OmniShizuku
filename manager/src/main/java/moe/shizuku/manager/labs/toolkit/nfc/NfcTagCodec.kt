// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.nfc

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin, unit-testable NFC tag formatting and NDEF RTD payload decoders.
 * Strictly read-only: contains no write, clone, or card-emulation helpers.
 */
object NfcTagCodec {

    private const val HEX_DIGITS = "0123456789ABCDEF"
    private const val MAX_PREVIEW_BYTES = 32
    const val DEFAULT_MAX_DISPLAY_LENGTH = 512

    /**
     * Official NFC Forum URI Record Type Definition (RTD_URI) prefix table (0x00..0x23).
     */
    private val URI_PREFIXES = arrayOf(
        "",
        "http://www.",
        "https://www.",
        "http://",
        "https://",
        "tel:",
        "mailto:",
        "ftp://anonymous:anonymous@",
        "ftp://ftp.",
        "ftps://",
        "sftp://",
        "smb://",
        "nfs://",
        "ftp://",
        "dav://",
        "news:",
        "telnet://",
        "imap:",
        "rtsp://",
        "urn:",
        "pop:",
        "sip:",
        "sips:",
        "tftp:",
        "btspp://",
        "btl2cap://",
        "btgoep://",
        "tcpobex://",
        "irdaobex://",
        "file://",
        "urn:epc:id:",
        "urn:epc:tag:",
        "urn:epc:pat:",
        "urn:epc:raw:",
        "urn:epc:",
        "urn:nfc:",
    )

    private val TECH_LABELS = mapOf(
        "android.nfc.tech.Ndef" to "NDEF",
        "android.nfc.tech.NdefFormatable" to "NDEF Formatable",
        "android.nfc.tech.NfcA" to "NFC-A (ISO 14443-3A)",
        "android.nfc.tech.NfcB" to "NFC-B (ISO 14443-3B)",
        "android.nfc.tech.NfcF" to "NFC-F (FeliCa)",
        "android.nfc.tech.NfcV" to "NFC-V (ISO 15693)",
        "android.nfc.tech.NfcBarcode" to "NFC Barcode",
        "android.nfc.tech.IsoDep" to "ISO-DEP (ISO 14443-4)",
        "android.nfc.tech.MifareClassic" to "MIFARE Classic",
        "android.nfc.tech.MifareUltralight" to "MIFARE Ultralight",
    )

    fun formatUidHex(uid: ByteArray?): String {
        if (uid == null || uid.isEmpty()) return "Unknown"
        return formatHexBytes(uid, separator = ":")
    }

    fun formatHexPreview(bytes: ByteArray?, maxBytes: Int = MAX_PREVIEW_BYTES): String {
        if (bytes == null || bytes.isEmpty()) return "(empty)"
        val limit = maxBytes.coerceAtLeast(1)
        val truncated = bytes.size > limit
        val slice = if (truncated) bytes.copyOf(limit) else bytes
        val hex = formatHexBytes(slice, separator = " ")
        return if (truncated) "$hex … (${bytes.size} bytes)" else hex
    }

    private fun formatHexBytes(bytes: ByteArray, separator: String): String {
        val sb = StringBuilder(bytes.size * (2 + separator.length))
        for (i in bytes.indices) {
            if (i > 0) sb.append(separator)
            val v = bytes[i].toInt() and 0xFF
            sb.append(HEX_DIGITS[v ushr 4])
            sb.append(HEX_DIGITS[v and 0x0F])
        }
        return sb.toString()
    }

    fun normalizeTechNames(techList: Array<String>?): List<String> {
        if (techList.isNullOrEmpty()) return emptyList()
        return techList
            .mapNotNull { raw ->
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) return@mapNotNull null
                TECH_LABELS[trimmed] ?: trimmed.substringAfterLast('.')
            }
            .distinct()
            .sorted()
    }

    fun decodeWellKnownTextPayload(payload: ByteArray?): Pair<String, String>? {
        if (payload == null || payload.isEmpty()) return null
        val status = payload[0].toInt() and 0xFF
        val isUtf16 = (status and 0x80) != 0
        val langLength = status and 0x3F
        if (1 + langLength > payload.size) return null

        val languageCode = if (langLength > 0) {
            String(payload, 1, langLength, StandardCharsets.US_ASCII)
        } else {
            ""
        }
        val textOffset = 1 + langLength
        val textLength = payload.size - textOffset
        val charset: Charset = if (isUtf16) StandardCharsets.UTF_16 else StandardCharsets.UTF_8
        val rawText = if (textLength > 0) {
            String(payload, textOffset, textLength, charset)
        } else {
            ""
        }
        return languageCode to sanitizeDisplayText(rawText)
    }

    fun decodeWellKnownUriPayload(payload: ByteArray?): String? {
        if (payload == null || payload.isEmpty()) return null
        val prefixCode = payload[0].toInt() and 0xFF
        val prefix = if (prefixCode in URI_PREFIXES.indices) URI_PREFIXES[prefixCode] else ""
        val remainder = if (payload.size > 1) {
            String(payload, 1, payload.size - 1, StandardCharsets.UTF_8)
        } else {
            ""
        }
        return sanitizeDisplayText(prefix + remainder)
    }

    fun decodeMimePreview(payload: ByteArray?): String {
        if (payload == null || payload.isEmpty()) return "(empty)"
        return sanitizeDisplayText(String(payload, StandardCharsets.UTF_8))
    }

    fun sanitizeDisplayText(input: String, maxLength: Int = DEFAULT_MAX_DISPLAY_LENGTH): String {
        if (input.isEmpty()) return ""
        val limit = maxLength.coerceAtLeast(1)
        val sb = StringBuilder(minOf(input.length, limit))
        var truncated = false
        for (ch in input) {
            if (sb.length >= limit) {
                truncated = true
                break
            }
            val code = ch.code
            val isBidiOrZeroWidth =
                code in 0x202A..0x202E ||
                    code in 0x2066..0x2069 ||
                    code in 0x200B..0x200F ||
                    code == 0x061C ||
                    code == 0xFEFF
            if (!isBidiOrZeroWidth && (ch == '\n' || ch == '\t' || (code >= 0x20 && code != 0x7F))) {
                sb.append(ch)
            }
        }
        if (truncated) sb.append('…')
        return sb.toString()
    }

    fun buildSummaryLine(snapshot: NfcTagSnapshot): String {
        val techSummary = if (snapshot.technologies.isEmpty()) {
            "No tech metadata"
        } else {
            snapshot.technologies.joinToString(", ")
        }
        val ndefPart = if (snapshot.records.isNotEmpty()) {
            " | ${snapshot.records.size} NDEF record${if (snapshot.records.size == 1) "" else "s"}"
        } else {
            ""
        }
        return "UID ${snapshot.uidHex} | $techSummary$ndefPart"
    }
}
