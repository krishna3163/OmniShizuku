// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.store

import java.util.Locale
import moe.shizuku.manager.module.StoreChannel
import org.json.JSONObject

/**
 * Metadata entry parsed from `krishna3163/Dolphy-app-Plugins` `index.json`.
 */
data class DolphyStorePluginEntry(
    val id: String,
    val name: String,
    val author: String,
    val description: String,
    val version: String,
    val category: String,
    val filePath: String,
    val downloadUrl: String,
    val projectUrl: String,
    val sha256: String? = null,
    val sizeBytes: Long? = null,
    val updatedAt: String? = null,
    val channel: StoreChannel = StoreChannel.STABLE,
)

/**
 * Pure-Kotlin parser and security sanitizer for the Dolphy plugin catalog.
 */
object DolphyStoreParser {

    const val REPO_SLUG = "krishna3163/Dolphy-app-Plugins"
    const val RAW_INDEX_HEAD_URL =
        "https://raw.githubusercontent.com/$REPO_SLUG/HEAD/index.json"
    const val RAW_INDEX_MAIN_URL =
        "https://raw.githubusercontent.com/$REPO_SLUG/main/index.json"
    const val REPO_HTML_BASE_URL =
        "https://github.com/$REPO_SLUG"
    const val MAX_PLUGIN_BYTES = 5L * 1024L * 1024L

    private val SAFE_NAME_REGEX = Regex("[^A-Za-z0-9._-]")

    fun parseIndexJson(raw: String): List<DolphyStorePluginEntry> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) return emptyList()
        val root = JSONObject(trimmed)
        val arr = root.optJSONArray("plugins") ?: return emptyList()
        val out = ArrayList<DolphyStorePluginEntry>(arr.length())

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            if (name.isEmpty()) continue

            val filePath = obj.optString("file").trim()
            val downloadUrl = normalizeDownloadUrl(
                rawUrl = obj.optString("download_url").trim(),
                filePath = filePath,
            )
            if (downloadUrl.isEmpty() || !downloadUrl.startsWith("https://")) continue

            val descObj = obj.optJSONObject("description")
            val description = descObj?.optString("en")?.takeIf { it.isNotBlank() }
                ?: descObj?.optString("ru")?.takeIf { it.isNotBlank() }
                ?: obj.optString("description").trim().ifBlank { "Dolphy plugin package" }

            val version = obj.optString("version", "1.0.0").trim().ifBlank { "1.0.0" }
            val ext = filePath.substringAfterLast('.', "dolphyplugin")
                .uppercase(Locale.ROOT)
                .ifBlank { "PLUGIN" }
            val category = obj.optString("category").trim().ifBlank { ext }
            val id = obj.opt("id")?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?: filePath.ifBlank { name }
            val author = obj.optString("author", "Dolphy Community").trim().ifBlank { "Dolphy Community" }
            val sha256 = obj.optString("sha256").trim().lowercase(Locale.ROOT).takeIf { it.length == 64 }
            val sizeBytes = obj.optLong("size", -1L).takeIf { it > 0L }
            val updatedAt = obj.optString("updated_at").trim().ifBlank {
                obj.optString("updated").trim()
            }.takeIf { it.isNotEmpty() }
            val projectUrl = obj.optString("url").trim()
                .takeIf { it.startsWith("https://") }
                ?: if (filePath.isNotBlank()) "$REPO_HTML_BASE_URL/blob/main/$filePath" else REPO_HTML_BASE_URL

            out.add(
                DolphyStorePluginEntry(
                    id = id,
                    name = name,
                    author = author,
                    description = description,
                    version = version,
                    category = category,
                    filePath = filePath,
                    downloadUrl = downloadUrl,
                    projectUrl = projectUrl,
                    sha256 = sha256,
                    sizeBytes = sizeBytes,
                    updatedAt = updatedAt,
                    channel = classifyChannel(version, filePath),
                )
            )
        }
        return out
    }

    fun normalizeDownloadUrl(rawUrl: String, filePath: String): String {
        val candidate = rawUrl.ifBlank {
            if (filePath.isNotBlank() && !filePath.contains("..")) {
                "https://raw.githubusercontent.com/$REPO_SLUG/main/${filePath.trimStart('/')}"
            } else {
                ""
            }
        }
        return candidate.replace("unvoiddd/Dolphy-app-Plugins", REPO_SLUG)
    }

    fun safePluginFileName(id: String, filePath: String): String {
        val baseRaw = filePath.substringAfterLast('/').ifBlank { id }
        val sanitized = SAFE_NAME_REGEX.replace(baseRaw, "_")
            .replace("..", "_")
            .trim('_')
            .take(80)
        return sanitized.ifEmpty { "plugin.dolphyplugin" }
    }

    fun classifyChannel(version: String, filePath: String): StoreChannel {
        val haystack = "$version $filePath".lowercase(Locale.ROOT)
        return when {
            "alpha" in haystack || "nightly" in haystack || "dev" in haystack -> StoreChannel.DEV
            "beta" in haystack -> StoreChannel.BETA
            "rc" in haystack || "pre" in haystack -> StoreChannel.PRE_RELEASE
            else -> StoreChannel.STABLE
        }
    }

    fun formatBytes(bytes: Long?): String? {
        if (bytes == null || bytes <= 0L) return null
        return when {
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
