package moe.shizuku.manager.ai.diagnostics

import moe.shizuku.manager.utils.LogRedactor

/**
 * Sanitizes errors, headers, tokens, API keys, and device identifiers before
 * persisting diagnostics or sending optional context to an AI provider.
 */
object DiagnosticPrivacyFilter {
    private const val MAX_LOG_CHARS = 2400
    private const val MAX_MSG_CHARS = 600

    private val apiKeyPatterns = listOf(
        Regex("""\bsk-[A-Za-z0-9_\-]{16,}\b"""),
        Regex("""\bAIza[0-9A-Za-z_\-]{20,}\b"""),
        Regex("""\bgsk_[A-Za-z0-9_\-]{16,}\b"""),
        Regex("""\bxai-[A-Za-z0-9_\-]{16,}\b"""),
        Regex("""\bBearer\s+[A-Za-z0-9._\-]{16,}\b""", RegexOption.IGNORE_CASE),
    )
    private val cookieHeaderRegex = Regex("""(?i)\b(cookie|set-cookie)\s*[:=]\s*[^\r\n]+""")
    private val jwtRegex = Regex("""\beyJ[A-Za-z0-9_\-]{10,}\.[A-Za-z0-9_\-]{10,}\.[A-Za-z0-9_\-]{10,}\b""")
    private val phoneRegex = Regex("""\b(?:\+?\d{1,3}[\s\-]?)?(?:\(?\d{3}\)?[\s\-]?)?\d{3}[\s\-]?\d{4}\b""")

    fun redact(input: String): String {
        if (input.isEmpty()) return input
        var out = LogRedactor.redact(input)
        apiKeyPatterns.forEach { regex ->
            out = regex.replace(out, "[REDACTED_API_KEY]")
        }
        out = cookieHeaderRegex.replace(out) { m -> "${m.groupValues[1]}=[REDACTED_COOKIE]" }
        out = jwtRegex.replace(out, "[REDACTED_JWT]")
        out = phoneRegex.replace(out, "[REDACTED_PHONE]")
        return out
    }

    fun sanitizeMessage(raw: String): String =
        redact(raw.replace('\r', ' ').trim()).take(MAX_MSG_CHARS)

    fun sanitizeLogs(raw: String): String =
        redact(raw.trim()).take(MAX_LOG_CHARS)

    fun buildSafeAiPayload(error: StructuredError): String = buildString {
        appendLine("Module: ${error.module.displayName}")
        appendLine("Operation: ${error.operation}")
        if (error.errorCode.isNotBlank()) appendLine("Error Code: ${error.errorCode}")
        appendLine("Category: ${error.category.label}")
        appendLine("Severity: ${error.severity.label}")
        if (error.httpStatus != null) appendLine("HTTP Status: ${error.httpStatus}")
        appendLine("Message: ${sanitizeMessage(error.sanitizedMessage)}")
        val d = error.deviceContext
        if (d.manufacturer.isNotBlank() || d.model.isNotBlank()) {
            appendLine("Device: ${d.manufacturer} ${d.model} (Android ${d.androidVersion}, API ${d.apiLevel})")
        }
        if (d.appVersion.isNotBlank()) appendLine("App Version: ${d.appVersion}")
        if (d.oemHint.isNotBlank()) appendLine("OEM Note: ${d.oemHint}")
        if (error.sanitizedLogs.isNotBlank()) {
            appendLine("Sanitized Snippet:")
            appendLine(sanitizeLogs(error.sanitizedLogs).take(1200))
        }
    }
}
