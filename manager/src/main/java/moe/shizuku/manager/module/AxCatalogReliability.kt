package moe.shizuku.manager.module

import org.json.JSONArray
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

enum class CatalogCompatibilityStatus {
    PASS,
    PARTIAL,
    FAIL,
    BLOCKED,
    NOT_TESTED,
    UNSUPPORTED_FORMAT
}

enum class CatalogAssetKind {
    PLUGIN_ZIP,
    INFO_PAGE_NOT_ARCHIVE,
    APK_UNSUPPORTED,
    LOG_OR_DOC_UNSUPPORTED,
    RAW_SCRIPT_UNSUPPORTED,
    BUNDLE_REQUIRES_EXTRACT,
    UNSUPPORTED_ARCHIVE,
    BINARY_UNSUPPORTED
}

enum class CatalogErrorKind {
    NETWORK_FAILURE,
    HTTP_ERROR,
    INVALID_JSON,
    MISSING_FIELDS,
    INVALID_ARCHIVE_URL,
    EMPTY_CATALOG,
    UPSTREAM_UNAVAILABLE
}

sealed class CatalogParseResult {
    data class Success(
        val items: List<StoreCategoryItem>,
        val skippedInvalidEntries: Int = 0
    ) : CatalogParseResult()
    data class Error(
        val kind: CatalogErrorKind,
        val message: String
    ) : CatalogParseResult()
}

/**
 * Deterministic catalog IDs, explicit error parsing, and strict upstream format filtering
 * for the OmniShizuku AxPlugin catalog.
 *
 * Replaces fragile index-dependent IDs (`url.hashCode() + i`), silent JSON error swallowing,
 * and hardcoded placeholder entries.
 */
object AxCatalogReliability {

    private val BUNDLE_MARKERS = listOf(
        "mais.de.",
        "97.módulos",
        "97.modulos",
        "all_plugins_in_1",
        "plug_40"
    )
    private val LOG_OR_APP_ZIP_MARKERS = listOf(
        "install_log",
        "quickshell_log",
        "bugreport",
        "axmanager_v",
        "shizuku-",
        "local_adb",
        "mt_manager"
    )
    private const val OMNISHIZUKU_REPO_PATH_PREFIX = "/krishna3163/omnishizuku-axplugin/"

    /**
     * Generates a stable, order-independent positive 31-bit integer ID from a canonical URL
     * or upstream identifier using SHA-256. Never depends on list position.
     */
    fun stableCatalogId(canonicalKey: String): Int {
        val normalized = normalizeUrl(canonicalKey)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        val raw = ((digest[0].toInt() and 0x7F) shl 24) or
            ((digest[1].toInt() and 0xFF) shl 16) or
            ((digest[2].toInt() and 0xFF) shl 8) or
            (digest[3].toInt() and 0xFF)
        return if (raw == 0) 1 else raw
    }

    fun normalizeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
            val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
            val path = uri.rawPath.orEmpty().trimEnd('/')
            if (scheme.isNotEmpty() && host.isNotEmpty()) "$scheme://$host$path" else trimmed.lowercase(Locale.ROOT)
        }.getOrDefault(trimmed.lowercase(Locale.ROOT))
    }

    /**
     * Returns true when [rawUrl] points to the `krishna3163/OmniShizuku-AxPlugin` GitHub repository
     * (raw content or repository page) rather than a third-party listing site like `magiskmodule.com`.
     */
    fun isOmniShizukuRepoUrl(rawUrl: String): Boolean = runCatching {
        val uri = URI(rawUrl.trim())
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val path = uri.rawPath?.lowercase(Locale.ROOT).orEmpty()
        scheme == "https" &&
            (host == "raw.githubusercontent.com" || host == "github.com") &&
            path.startsWith(OMNISHIZUKU_REPO_PATH_PREFIX)
    }.getOrDefault(false)

    /**
     * Returns true when [rawUrl] is an HTTPS direct plugin ZIP archive that can be downloaded
     * in-app without opening an external webpage.
     */
    fun isDirectPluginZipUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val (kind, status) = classifyAsset(trimmed)
        return kind == CatalogAssetKind.PLUGIN_ZIP && status != CatalogCompatibilityStatus.UNSUPPORTED_FORMAT
    }

    /**
     * Sorts catalog items stably so directly downloadable OmniShizuku-AxPlugin ZIPs always appear
     * above other direct HTTPS ZIPs, which in turn appear above external website pages
     * (such as `magiskmodule.com`). Original relative order is preserved within each tier.
     */
    fun prioritizeForStore(items: List<StoreCategoryItem>): List<StoreCategoryItem> =
        items.sortedBy { item ->
            val directZip = isDirectPluginZipUrl(item.link)
            when {
                isOmniShizukuRepoUrl(item.link) && directZip -> 0
                isOmniShizukuRepoUrl(item.link) -> 1
                directZip -> 2
                else -> 3
            }
        }

    /**
     * Classifies an upstream filename or URL so non-plugin entries (APKs, logs, raw `.sh`,
     * DLLs, RAR/7z, unknown binaries, and HTML info pages) are never exposed as directly
     * installable AxPlugin ZIP archives.
     */
    fun classifyAsset(filenameOrUrl: String): Pair<CatalogAssetKind, CatalogCompatibilityStatus> {
        val lower = filenameOrUrl.trim().lowercase(Locale.ROOT).substringBefore('?').substringBefore('#')
        if (lower.isEmpty()) {
            return CatalogAssetKind.BINARY_UNSUPPORTED to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT
        }
        val fileName = lower.substringAfterLast('/', lower)
        val ext = fileName.let { name ->
            if ('.' in name) "." + name.substringAfterLast('.') else ""
        }
        return when (ext) {
            ".zip" -> {
                when {
                    LOG_OR_APP_ZIP_MARKERS.any { fileName.contains(it) } ->
                        CatalogAssetKind.LOG_OR_DOC_UNSUPPORTED to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT
                    BUNDLE_MARKERS.any { fileName.contains(it) } ->
                        CatalogAssetKind.BUNDLE_REQUIRES_EXTRACT to CatalogCompatibilityStatus.BLOCKED
                    else -> CatalogAssetKind.PLUGIN_ZIP to CatalogCompatibilityStatus.NOT_TESTED
                }
            }
            ".apk", ".apks", ".xapk" ->
                CatalogAssetKind.APK_UNSUPPORTED to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT
            ".log", ".txt", ".md", ".pdf", ".json", ".xml" ->
                CatalogAssetKind.LOG_OR_DOC_UNSUPPORTED to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT
            ".sh" ->
                CatalogAssetKind.RAW_SCRIPT_UNSUPPORTED to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT
            ".rar", ".7z", ".tar", ".gz" ->
                CatalogAssetKind.UNSUPPORTED_ARCHIVE to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT
            ".bin", ".dll", ".lua", ".data", "" -> {
                if (moe.shizuku.manager.utils.UrlSecurity.isAllowedNetworkUrl(lower)) {
                    CatalogAssetKind.INFO_PAGE_NOT_ARCHIVE to CatalogCompatibilityStatus.NOT_TESTED
                } else {
                    CatalogAssetKind.BINARY_UNSUPPORTED to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT
                }
            }
            else -> CatalogAssetKind.BINARY_UNSUPPORTED to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT
        }
    }

    /**
     * Parses a remote catalog JSON array strictly: distinguishes invalid JSON, empty catalog,
     * and missing required fields instead of silently swallowing errors.
     * Deduplicates entries by normalized canonical URL, assigns stable SHA-256 IDs, and
     * prioritizes OmniShizuku-AxPlugin direct ZIP entries above external website pages.
     */
    fun parseCatalogJsonStrict(raw: String, slug: String): CatalogParseResult {
        if (raw.isBlank()) {
            return CatalogParseResult.Error(
                kind = CatalogErrorKind.EMPTY_CATALOG,
                message = "Catalog payload is empty."
            )
        }
        val arr = try {
            JSONArray(raw)
        } catch (e: Exception) {
            return CatalogParseResult.Error(
                kind = CatalogErrorKind.INVALID_JSON,
                message = "Malformed catalog JSON: ${e.message ?: e::class.java.simpleName}"
            )
        }
        if (arr.length() == 0) {
            return CatalogParseResult.Error(
                kind = CatalogErrorKind.EMPTY_CATALOG,
                message = "Catalog contains zero entries."
            )
        }

        val seenUrls = mutableSetOf<String>()
        val items = mutableListOf<StoreCategoryItem>()
        var skipped = 0

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i)
            if (obj == null) {
                skipped++
                continue
            }
            val name = obj.optString("name").trim()
            val url = obj.optString("url").trim()
            if (name.isEmpty() || url.isEmpty() || !moe.shizuku.manager.utils.UrlSecurity.isAllowedNetworkUrl(url)) {
                skipped++
                continue
            }
            val canonical = normalizeUrl(url)
            if (!seenUrls.add(canonical)) {
                continue // deduplicate silently
            }
            val stableKey = obj.optString("id").trim().takeIf { it.isNotEmpty() } ?: canonical
            val author = obj.optString("author").trim()
            val version = obj.optString("version").trim()
            val installs = obj.optString("installs").trim()
            val size = obj.optString("size").trim()
            val summaryText = obj.optString("summary").trim()
            val thumb = obj.optString("thumbnail").trim().takeIf { it.isNotBlank() && it != "null" }
            val metaLine = listOfNotNull(
                author.takeIf { it.isNotBlank() },
                version.takeIf { it.isNotBlank() },
                installs.takeIf { it.isNotBlank() }?.let { "$it installs" },
                size.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            val combinedSummary = listOfNotNull(
                metaLine.takeIf { it.isNotBlank() },
                summaryText.takeIf { it.isNotBlank() }
            ).joinToString(" — ").take(200)

            items.add(
                StoreCategoryItem(
                    id = stableCatalogId(stableKey),
                    title = name,
                    summary = combinedSummary,
                    contentHtml = "",
                    link = url,
                    imageUrl = thumb,
                    categorySlug = slug
                )
            )
        }

        if (items.isEmpty()) {
            return CatalogParseResult.Error(
                kind = CatalogErrorKind.MISSING_FIELDS,
                message = "No valid catalog entries found ($skipped malformed/skipped)."
            )
        }

        return CatalogParseResult.Success(
            items = prioritizeForStore(items),
            skippedInvalidEntries = skipped
        )
    }
}
