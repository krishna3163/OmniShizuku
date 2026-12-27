package moe.shizuku.manager.utils

/**
 * Redacts sensitive tokens, credentials, DSNs, Wi-Fi PSKs, and personal identifiers
 * from diagnostic logs and crash reports before they leave the device.
 */
object LogRedactor {

    private val githubTokenRegex = Regex("""\b(gh[pousr]_[A-Za-z0-9_]{16,}|github_pat_[A-Za-z0-9_]{20,})\b""")
    private val bearerAuthRegex = Regex("""(?i)(Authorization\s*[:=]\s*(?:Bearer|Basic|Token)\s+)[^\s\r\n"']+""")
    private val dsnCredentialRegex = Regex("""(https?://)[^:@\s/]+(?::[^@\s/]+)?(@[^\s/]+/\d+)""")
    private val wifiPskRegex = Regex("""(?i)(["']?\b(?:psk|password|passphrase|preSharedKey|wep_key\d*)\b["']?)\s*[:=]\s*("[^"]*"|'[^']*'|[^\s,;]+)""")
    private val secretKeyValueRegex = Regex("""(?i)(["']?\b(?:api[_-]?key|access[_-]?token|refresh[_-]?token|secret[_-]?key|client[_-]?secret|bot[_-]?token|token)\b["']?)\s*[:=]\s*("[^"]*"|'[^']*'|[^\s,;]+)""")
    private val emailRegex = Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
    private val serialPropRegex = Regex("""(?i)(\[(?:ro\.serialno|ro\.boot\.serialno)\]\s*:\s*\[)[^\]]+(\])""")

    fun redact(input: String): String {
        if (input.isEmpty()) return input
        var out = input
        out = githubTokenRegex.replace(out, "[REDACTED_GITHUB_TOKEN]")
        out = bearerAuthRegex.replace(out) { m -> "${m.groupValues[1]}[REDACTED_TOKEN]" }
        out = dsnCredentialRegex.replace(out) { m -> "${m.groupValues[1]}[REDACTED_KEY]${m.groupValues[2]}" }
        out = wifiPskRegex.replace(out) { m ->
            val key = m.groupValues[1].trim('"', '\'')
            "$key=[REDACTED_SECRET]"
        }
        out = secretKeyValueRegex.replace(out) { m ->
            val key = m.groupValues[1].trim('"', '\'')
            "$key=[REDACTED_SECRET]"
        }
        out = serialPropRegex.replace(out) { m -> "${m.groupValues[1]}[REDACTED_SERIAL]${m.groupValues[2]}" }
        out = emailRegex.replace(out, "[REDACTED_EMAIL]")
        return out
    }
}
