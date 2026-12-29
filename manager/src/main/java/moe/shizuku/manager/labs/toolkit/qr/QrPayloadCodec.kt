package moe.shizuku.manager.labs.toolkit.qr

import java.net.URI
import java.net.URISyntaxException

/**
 * Pure-Kotlin offline QR payload builder and validator with escaping and injection guards.
 */
object QrPayloadCodec {

    const val MAX_TEXT_LENGTH = 2_048

    fun escapeWifiField(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            when (ch) {
                '\\', ';', ',', ':', '"' -> {
                    sb.append('\\')
                    sb.append(ch)
                }
                '\r', '\n' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun sanitizeVCardValue(value: String): String {
        val singleLine = value
            .replace("\r", " ")
            .replace("\n", " ")
            .trim()
        val sb = StringBuilder(singleLine.length)
        for (ch in singleLine) {
            when (ch) {
                '\\', ';', ',' -> {
                    sb.append('\\')
                    sb.append(ch)
                }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun buildWifiPayload(
        ssid: String,
        password: String,
        security: WifiSecurityType,
        hidden: Boolean = false
    ): Result<String> {
        if (ssid.isEmpty()) {
            return Result.failure(IllegalArgumentException("Wi-Fi SSID cannot be empty."))
        }
        if (security != WifiSecurityType.NOPASS && password.isEmpty()) {
            return Result.failure(IllegalArgumentException("Password is required for ${security.label} networks."))
        }
        val escapedSsid = escapeWifiField(ssid)
        val escapedPass = if (security == WifiSecurityType.NOPASS) "" else escapeWifiField(password)
        val payload = buildString {
            append("WIFI:T:")
            append(security.qrToken)
            append(";S:")
            append(escapedSsid)
            append(";P:")
            append(escapedPass)
            append(";H:")
            append(if (hidden) "true" else "false")
            append(";;")
        }
        return Result.success(payload)
    }

    fun buildVCardPayload(
        fullName: String,
        organization: String = "",
        phone: String = "",
        email: String = ""
    ): Result<String> {
        val name = sanitizeVCardValue(fullName)
        if (name.isEmpty()) {
            return Result.failure(IllegalArgumentException("Full name is required for a vCard."))
        }
        val org = sanitizeVCardValue(organization)
        val tel = sanitizeVCardValue(phone)
        val mail = sanitizeVCardValue(email)

        val payload = buildString {
            appendLine("BEGIN:VCARD")
            appendLine("VERSION:3.0")
            append("FN:").appendLine(name)
            if (org.isNotEmpty()) append("ORG:").appendLine(org)
            if (tel.isNotEmpty()) append("TEL:").appendLine(tel)
            if (mail.isNotEmpty()) append("EMAIL:").appendLine(mail)
            append("END:VCARD")
        }
        return Result.success(payload)
    }

    fun buildUrlPayload(input: String): Result<String> {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("URL cannot be empty."))
        }
        val uri = try {
            URI(trimmed)
        } catch (_: URISyntaxException) {
            return Result.failure(IllegalArgumentException("Enter a valid http:// or https:// URL."))
        }
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            return Result.failure(IllegalArgumentException("Only http:// and https:// URLs are allowed."))
        }
        if (uri.host.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("URL must include a valid host."))
        }
        return Result.success(trimmed)
    }

    fun buildTextPayload(input: String): Result<String> {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Text payload cannot be empty."))
        }
        if (trimmed.length > MAX_TEXT_LENGTH) {
            return Result.failure(IllegalArgumentException("Text payload exceeds $MAX_TEXT_LENGTH characters."))
        }
        return Result.success(trimmed)
    }
}
