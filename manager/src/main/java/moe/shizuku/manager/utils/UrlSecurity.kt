package moe.shizuku.manager.utils

import java.net.URI
import java.util.Locale

/**
 * Enforces HTTPS for remote network endpoints while permitting cleartext HTTP only for
 * loopback / local-only addresses (e.g., local LLM servers or local module bridges).
 */
object UrlSecurity {
    private val LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost", "::1", "[::1]", "module.local")

    fun isLoopbackHttpUrl(rawUrl: String): Boolean = runCatching {
        val uri = URI(rawUrl.trim())
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        val host = uri.host?.lowercase(Locale.ROOT)?.trim('[', ']')
        scheme == "http" && host != null && (host in LOOPBACK_HOSTS || host == "127.0.0.1")
    }.getOrDefault(false)

    fun isAllowedNetworkUrl(rawUrl: String, allowLocalScheme: Boolean = false): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        if (allowLocalScheme && trimmed.startsWith("local://", ignoreCase = true)) return true
        if (trimmed.startsWith("https://", ignoreCase = true)) return true
        return isLoopbackHttpUrl(trimmed)
    }
}
