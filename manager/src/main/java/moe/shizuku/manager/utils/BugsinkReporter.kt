package moe.shizuku.manager.utils

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * Optional, opt-in privacy-first Sentry-compatible crash reporter for self-hosted
 * Bugsink or GlitchTip instances. Zero data is transmitted unless the user configures
 * their own DSN and explicitly chooses to report.
 */
object BugsinkReporter {

    data class ParsedDsn(
        val storeUrl: String,
        val publicKey: String
    )

    fun parseDsn(raw: String): ParsedDsn? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "https" && scheme != "http") return null
            val publicKey = uri.userInfo?.substringBefore(':')?.takeIf { it.isNotBlank() } ?: return null
            val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
            val portPart = if (uri.port > 0) ":${uri.port}" else ""
            val projectId = uri.path.trim('/').substringAfterLast('/').takeIf { it.isNotBlank() } ?: return null
            val prefix = uri.path.trim('/').substringBeforeLast('/', "").let {
                if (it.isBlank()) "" else "/$it"
            }
            ParsedDsn(
                storeUrl = "$scheme://$host$portPart$prefix/api/$projectId/store/",
                publicKey = publicKey
            )
        }.getOrNull()
    }

    suspend fun sendAnonymousCrash(
        dsn: String,
        title: String,
        stackOrSummary: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = parseDsn(dsn) ?: error("Invalid Bugsink/GlitchTip DSN")
            val payload = JSONObject().apply {
                put("platform", "java")
                put("level", "error")
                put("release", "${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}")
                put("message", LogRedactor.redact(title).take(240))
                put("contexts", JSONObject().apply {
                    put("device", JSONObject().apply {
                        put("model", Build.MODEL)
                        put("manufacturer", Build.MANUFACTURER)
                    })
                    put("os", JSONObject().apply {
                        put("name", "Android")
                        put("version", Build.VERSION.RELEASE)
                    })
                })
                put("extra", JSONObject().apply {
                    put("summary", LogRedactor.redact(stackOrSummary).take(4096))
                })
            }.toString()

            val conn = (URL(parsed.storeUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("X-Sentry-Auth", "Sentry sentry_version=7, sentry_key=${parsed.publicKey}, sentry_client=omnishizuku/3.0")
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            if (code !in 200..299) error("HTTP $code")
            code
        }
    }
}
