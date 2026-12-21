package moe.shizuku.manager.module.download

import org.json.JSONObject
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

enum class PluginDownloadStatus {
    QUEUED,
    CONNECTING,
    DOWNLOADING,
    PAUSED,
    RETRYING,
    VERIFYING,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isActive: Boolean
        get() = this == QUEUED || this == CONNECTING || this == DOWNLOADING || this == RETRYING || this == VERIFYING

    val isTerminal: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED

    companion object {
        private val ALLOWED_TRANSITIONS: Map<PluginDownloadStatus, Set<PluginDownloadStatus>> = mapOf(
            QUEUED to setOf(CONNECTING, PAUSED, CANCELLED, FAILED),
            CONNECTING to setOf(DOWNLOADING, RETRYING, PAUSED, CANCELLED, FAILED),
            DOWNLOADING to setOf(VERIFYING, RETRYING, PAUSED, CANCELLED, FAILED),
            PAUSED to setOf(QUEUED, CONNECTING, CANCELLED, FAILED),
            RETRYING to setOf(QUEUED, CONNECTING, PAUSED, CANCELLED, FAILED),
            VERIFYING to setOf(COMPLETED, FAILED, PAUSED, CANCELLED),
            COMPLETED to setOf(QUEUED),
            FAILED to setOf(QUEUED, CANCELLED),
            CANCELLED to setOf(QUEUED)
        )

        fun canTransition(from: PluginDownloadStatus, to: PluginDownloadStatus): Boolean {
            if (from == to) return true
            return to in ALLOWED_TRANSITIONS[from].orEmpty()
        }

        fun fromStorage(raw: String?): PluginDownloadStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FAILED
    }
}

data class PluginDownloadRecord(
    val downloadId: String,
    val pluginId: String,
    val pluginName: String,
    val version: String,
    val downloadUrl: String,
    val destinationPath: String,
    val tempPath: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val expectedSha256: String? = null,
    val computedSha256: String? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    val status: PluginDownloadStatus = PluginDownloadStatus.QUEUED,
    val retryCount: Int = 0,
    val errorMessage: String? = null,
    val supportsRange: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    /**
     * Returns download percentage in 0..100, or -1 when total file size is unknown.
     */
    fun progressPercent(): Int {
        if (status == PluginDownloadStatus.COMPLETED) return 100
        if (totalBytes <= 0L) return -1
        val clamped = downloadedBytes.coerceIn(0L, totalBytes)
        return ((clamped * 100L) / totalBytes).toInt()
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("downloadId", downloadId)
        put("pluginId", pluginId)
        put("pluginName", pluginName)
        put("version", version)
        put("downloadUrl", downloadUrl)
        put("destinationPath", destinationPath)
        put("tempPath", tempPath)
        put("downloadedBytes", downloadedBytes)
        put("totalBytes", totalBytes)
        if (expectedSha256 != null) put("expectedSha256", expectedSha256)
        if (computedSha256 != null) put("computedSha256", computedSha256)
        if (etag != null) put("etag", etag)
        if (lastModified != null) put("lastModified", lastModified)
        put("status", status.name)
        put("retryCount", retryCount)
        if (errorMessage != null) put("errorMessage", errorMessage)
        put("supportsRange", supportsRange)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    companion object {
        fun fromJson(obj: JSONObject): PluginDownloadRecord? {
            val downloadId = obj.optString("downloadId").trim()
            val pluginId = obj.optString("pluginId").trim()
            val pluginName = obj.optString("pluginName").trim()
            val version = obj.optString("version").trim()
            val downloadUrl = obj.optString("downloadUrl").trim()
            val destinationPath = obj.optString("destinationPath").trim()
            val tempPath = obj.optString("tempPath").trim()
            if (downloadId.isEmpty() || pluginId.isEmpty() || downloadUrl.isEmpty() ||
                destinationPath.isEmpty() || tempPath.isEmpty()
            ) {
                return null
            }
            return PluginDownloadRecord(
                downloadId = downloadId,
                pluginId = pluginId,
                pluginName = pluginName.ifEmpty { pluginId },
                version = version.ifEmpty { "unknown" },
                downloadUrl = downloadUrl,
                destinationPath = destinationPath,
                tempPath = tempPath,
                downloadedBytes = obj.optLong("downloadedBytes", 0L).coerceAtLeast(0L),
                totalBytes = obj.optLong("totalBytes", -1L),
                expectedSha256 = obj.optString("expectedSha256").trim().takeIf { it.isNotEmpty() && it != "null" },
                computedSha256 = obj.optString("computedSha256").trim().takeIf { it.isNotEmpty() && it != "null" },
                etag = obj.optString("etag").trim().takeIf { it.isNotEmpty() && it != "null" },
                lastModified = obj.optString("lastModified").trim().takeIf { it.isNotEmpty() && it != "null" },
                status = PluginDownloadStatus.fromStorage(obj.optString("status")),
                retryCount = obj.optInt("retryCount", 0).coerceAtLeast(0),
                errorMessage = obj.optString("errorMessage").trim().takeIf { it.isNotEmpty() && it != "null" },
                supportsRange = obj.optBoolean("supportsRange", false),
                createdAtMillis = obj.optLong("createdAtMillis", 0L),
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
            )
        }
    }
}

object PluginDownloadKeys {
    fun dedupeKey(pluginId: String, version: String): String {
        val raw = "${pluginId.trim().lowercase(Locale.ROOT)}@${version.trim().lowercase(Locale.ROOT)}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }

    fun isHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val uri = URI(trimmed)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    fun sanitizeFileSegment(raw: String): String =
        raw.trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifEmpty { "plugin" }
            .take(80)
}
