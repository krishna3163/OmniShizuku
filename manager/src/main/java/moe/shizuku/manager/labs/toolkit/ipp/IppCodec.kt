// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.ipp

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets
import moe.shizuku.manager.labs.toolkit.network.NetworkInputValidator

/**
 * Pure-Kotlin, bounds-checked RFC 8010/8011 IPP/1.1 request encoder and response parser.
 */
object IppCodec {

    const val DEFAULT_PORT = 631
    const val DEFAULT_PATH = "/ipp/print"
    const val MAX_TEST_PAGE_BYTES = 4_096
    const val MAX_RESPONSE_BYTES = 64 * 1024

    private const val IPP_VERSION_MAJOR = 1
    private const val IPP_VERSION_MINOR = 1

    const val OP_PRINT_JOB = 0x0002
    const val OP_GET_PRINTER_ATTRIBUTES = 0x000B

    private const val TAG_OPERATION_ATTRIBUTES = 0x01
    private const val TAG_END_OF_ATTRIBUTES = 0x03

    private const val TAG_BOOLEAN = 0x22
    private const val TAG_ENUM = 0x23
    private const val TAG_TEXT_WITHOUT_LANG = 0x41
    private const val TAG_NAME_WITHOUT_LANG = 0x42
    private const val TAG_KEYWORD = 0x44
    private const val TAG_URI = 0x45
    private const val TAG_CHARSET = 0x47
    private const val TAG_NATURAL_LANGUAGE = 0x48
    private const val TAG_MIME_MEDIA_TYPE = 0x49

    private val PATH_CHARS_REGEX = Regex("^[A-Za-z0-9/._~-]+$")

    fun buildPrinterUri(
        hostInput: String,
        portInput: String,
        pathInput: String = DEFAULT_PATH,
        useTls: Boolean = false,
    ): Result<String> {
        val host = NetworkInputValidator.validateHost(hostInput).getOrElse {
            return Result.failure(it)
        }
        val port = NetworkInputValidator.validatePort(portInput).getOrElse {
            return Result.failure(it)
        }
        val rawPath = pathInput.trim().ifEmpty { DEFAULT_PATH }
        val normalizedPath = if (rawPath.startsWith("/")) rawPath else "/$rawPath"
        if (!PATH_CHARS_REGEX.matches(normalizedPath)) {
            return Result.failure(IllegalArgumentException("IPP path contains unsupported characters."))
        }
        val scheme = if (useTls) "ipps" else "ipp"
        val formattedHost = if (host.contains(':')) "[$host]" else host
        return Result.success("$scheme://$formattedHost:$port$normalizedPath")
    }

    fun toHttpUrl(ippUri: String): String = when {
        ippUri.startsWith("ipps://") -> "https://" + ippUri.removePrefix("ipps://")
        ippUri.startsWith("ipp://") -> "http://" + ippUri.removePrefix("ipp://")
        else -> ippUri
    }

    fun encodeGetPrinterAttributesRequest(
        printerUri: String,
        requestId: Int = 1,
    ): ByteArray {
        val baos = ByteArrayOutputStream(256)
        val out = DataOutputStream(baos)
        out.writeByte(IPP_VERSION_MAJOR)
        out.writeByte(IPP_VERSION_MINOR)
        out.writeShort(OP_GET_PRINTER_ATTRIBUTES)
        out.writeInt(requestId)
        out.writeByte(TAG_OPERATION_ATTRIBUTES)
        writeAttribute(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttribute(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en")
        writeAttribute(out, TAG_URI, "printer-uri", printerUri)
        out.writeByte(TAG_END_OF_ATTRIBUTES)
        out.flush()
        return baos.toByteArray()
    }

    fun encodePrintJobRequest(
        printerUri: String,
        jobName: String,
        plainTextBody: String,
        requestId: Int = 2,
    ): Result<ByteArray> {
        val bodyBytes = plainTextBody.toByteArray(StandardCharsets.UTF_8)
        if (bodyBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Test page text cannot be empty."))
        }
        if (bodyBytes.size > MAX_TEST_PAGE_BYTES) {
            return Result.failure(
                IllegalArgumentException("Test page exceeds $MAX_TEST_PAGE_BYTES bytes.")
            )
        }
        val safeJobName = jobName.trim().ifEmpty { "OmniShizuku Test Page" }.take(64)

        val baos = ByteArrayOutputStream(256 + bodyBytes.size)
        val out = DataOutputStream(baos)
        out.writeByte(IPP_VERSION_MAJOR)
        out.writeByte(IPP_VERSION_MINOR)
        out.writeShort(OP_PRINT_JOB)
        out.writeInt(requestId)
        out.writeByte(TAG_OPERATION_ATTRIBUTES)
        writeAttribute(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttribute(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en")
        writeAttribute(out, TAG_URI, "printer-uri", printerUri)
        writeAttribute(out, TAG_NAME_WITHOUT_LANG, "job-name", safeJobName)
        writeAttribute(out, TAG_MIME_MEDIA_TYPE, "document-format", "text/plain")
        out.writeByte(TAG_END_OF_ATTRIBUTES)
        out.write(bodyBytes)
        out.flush()
        return Result.success(baos.toByteArray())
    }

    fun parseIppResponse(
        printerUri: String,
        bytes: ByteArray,
        responseTimeMs: Long = 0L,
    ): Result<IppPrinterCapabilities> {
        if (bytes.size < 8) {
            return Result.failure(IllegalArgumentException("IPP response too short (${bytes.size} bytes)."))
        }
        val major = bytes[0].toInt() and 0xFF
        val minor = bytes[1].toInt() and 0xFF
        val statusCode = ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)

        var printerName: String? = null
        var makeAndModel: String? = null
        var stateLabel = "Unknown"
        var isAcceptingJobs: Boolean? = null
        val stateReasons = mutableListOf<String>()
        val mimeTypes = mutableListOf<String>()

        var offset = 8
        var currentAttrName = ""

        while (offset < bytes.size) {
            val tag = bytes[offset++].toInt() and 0xFF
            if (tag == TAG_END_OF_ATTRIBUTES) break
            if (tag in 0x00..0x0F) continue // Delimiter tag (operation/job/printer group)

            if (offset + 2 > bytes.size) break
            val nameLen = readUnsignedShort(bytes, offset)
            offset += 2
            if (offset + nameLen > bytes.size) break

            val name = if (nameLen > 0) {
                String(bytes, offset, nameLen, StandardCharsets.US_ASCII)
            } else {
                currentAttrName
            }
            offset += nameLen
            currentAttrName = name

            if (offset + 2 > bytes.size) break
            val valueLen = readUnsignedShort(bytes, offset)
            offset += 2
            if (offset + valueLen > bytes.size) break

            when (name) {
                "printer-name" -> if (tag == TAG_NAME_WITHOUT_LANG || tag == TAG_TEXT_WITHOUT_LANG) {
                    printerName = readUtf8(bytes, offset, valueLen).takeIf { it.isNotBlank() }
                }
                "printer-make-and-model" -> if (tag == TAG_TEXT_WITHOUT_LANG || tag == TAG_NAME_WITHOUT_LANG) {
                    makeAndModel = readUtf8(bytes, offset, valueLen).takeIf { it.isNotBlank() }
                }
                "printer-state" -> if (tag == TAG_ENUM && valueLen == 4) {
                    stateLabel = formatPrinterState(readInt(bytes, offset))
                }
                "printer-state-reasons" -> if (tag == TAG_KEYWORD) {
                    val reason = readUtf8(bytes, offset, valueLen)
                    if (reason.isNotBlank()) stateReasons.add(reason)
                }
                "document-format-supported" -> if (tag == TAG_MIME_MEDIA_TYPE) {
                    val mime = readUtf8(bytes, offset, valueLen)
                    if (mime.isNotBlank() && mime !in mimeTypes) mimeTypes.add(mime)
                }
                "printer-is-accepting-jobs" -> if (tag == TAG_BOOLEAN && valueLen == 1) {
                    isAcceptingJobs = bytes[offset].toInt() != 0
                }
            }
            offset += valueLen
        }

        return Result.success(
            IppPrinterCapabilities(
                printerUri = printerUri,
                ippVersion = "$major.$minor",
                statusCode = statusCode,
                statusLabel = formatStatusCode(statusCode),
                printerName = printerName,
                makeAndModel = makeAndModel,
                stateLabel = stateLabel,
                stateReasons = stateReasons.distinct(),
                supportedMimeTypes = mimeTypes,
                isAcceptingJobs = isAcceptingJobs,
                responseTimeMs = responseTimeMs,
            )
        )
    }

    fun formatStatusCode(statusCode: Int): String = when (statusCode) {
        0x0000 -> "successful-ok"
        0x0001 -> "successful-ok-ignored-or-substituted-attributes"
        0x0400 -> "client-error-bad-request"
        0x0401 -> "client-error-forbidden"
        0x0402 -> "client-error-not-authenticated"
        0x0403 -> "client-error-not-authorized"
        0x0406 -> "client-error-not-found"
        0x040A -> "client-error-document-format-not-supported"
        0x0500 -> "server-error-internal-error"
        0x0507 -> "server-error-busy"
        else -> "0x%04X".format(statusCode and 0xFFFF)
    }

    fun formatPrinterState(state: Int): String = when (state) {
        3 -> "Idle"
        4 -> "Processing"
        5 -> "Stopped"
        else -> "Unknown ($state)"
    }

    fun buildCleanTestPage(printerLabel: String): String = buildString {
        appendLine("OmniShizuku Labs — IPP Diagnostic Test Page")
        appendLine("Target: ${printerLabel.trim().ifEmpty { "Network Printer" }}")
        appendLine("Format: text/plain (RFC 8011 Print-Job)")
        appendLine("Status: If this page printed cleanly, basic IPP submission works.")
    }

    private fun writeAttribute(
        out: DataOutputStream,
        valueTag: Int,
        name: String,
        value: String,
    ) {
        val nameBytes = name.toByteArray(StandardCharsets.US_ASCII)
        val valueBytes = value.toByteArray(StandardCharsets.UTF_8)
        out.writeByte(valueTag)
        out.writeShort(nameBytes.size)
        out.write(nameBytes)
        out.writeShort(valueBytes.size)
        out.write(valueBytes)
    }

    private fun readUnsignedShort(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)

    private fun readInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)

    private fun readUtf8(bytes: ByteArray, offset: Int, length: Int): String =
        String(bytes, offset, length, StandardCharsets.UTF_8)
}
