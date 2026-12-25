package moe.shizuku.manager.module

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class StoreCategoryItem(
    val id: Int,
    val title: String,
    val summary: String,
    val contentHtml: String,
    val link: String,
    val imageUrl: String?,
    val categorySlug: String
)

enum class CatalogSource {
    REMOTE,
    CACHE,
    HTML_FALLBACK,
    NONE
}

data class CatalogLoadResult(
    val items: List<StoreCategoryItem>,
    val source: CatalogSource,
    val error: CatalogParseResult.Error? = null,
    val skippedInvalidEntries: Int = 0
)

object MagiskModuleStore {
    private val cache = mutableMapOf<String, List<StoreCategoryItem>>()
    private val detailCache = mutableMapOf<String, String>()

    const val CAT_SHIZUKU_APPS = "shizuku-apps"
    const val CAT_AXMANAGER_PLUGIN = "axmanager-plugin"
    const val CAT_ROOT_MODULES = "root-modules"
    const val CAT_NON_ROOT_MODULES = "non-root-modules"

    const val AXPLUGIN_STORE_URL =
        "https://raw.githubusercontent.com/krishna3163/OmniShizuku-AxPlugin/main/plugins.json"
    const val ADB_MAGISK_ROOT_URL =
        "https://raw.githubusercontent.com/krishna3163/OmniShizuku-ADB-Magisk/main/root-modules.json"
    const val ADB_MAGISK_NON_ROOT_URL =
        "https://raw.githubusercontent.com/krishna3163/OmniShizuku-ADB-Magisk/main/non-root-modules.json"

    suspend fun fetchCategory(
        slug: String,
        forceRefresh: Boolean = false,
        context: Context? = null
    ): List<StoreCategoryItem> = fetchCategoryDetailed(slug, forceRefresh, context).items

    suspend fun fetchCategoryDetailed(
        slug: String,
        forceRefresh: Boolean = false,
        context: Context? = null
    ): CatalogLoadResult = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            cache[slug]?.let {
                return@withContext CatalogLoadResult(items = it, source = CatalogSource.CACHE)
            }
        }

        var lastError: CatalogParseResult.Error? = null
        val remoteUrl = remoteUrlFor(slug)
        if (remoteUrl != null) {
            val remoteRaw = try {
                fetchUrl(remoteUrl)
            } catch (e: Exception) {
                lastError = CatalogParseResult.Error(
                    kind = CatalogErrorKind.NETWORK_FAILURE,
                    message = "Failed to fetch catalog: ${e.message ?: e::class.java.simpleName}"
                )
                null
            }

            if (remoteRaw != null) {
                when (val parsed = parseRemoteCatalogJsonDetailed(remoteRaw, slug)) {
                    is CatalogParseResult.Success -> {
                        if (context != null) {
                            runCatching {
                                File(context.filesDir, "store_cache_$slug.json")
                                    .writeText(remoteRaw, Charsets.UTF_8)
                            }
                        }
                        cache[slug] = parsed.items
                        return@withContext CatalogLoadResult(
                            items = parsed.items,
                            source = CatalogSource.REMOTE,
                            skippedInvalidEntries = parsed.skippedInvalidEntries
                        )
                    }
                    is CatalogParseResult.Error -> {
                        lastError = parsed
                    }
                }
            }

            if (context != null) {
                val cached = loadCachedCatalogJsonDetailed(context, slug)
                if (cached is CatalogParseResult.Success && cached.items.isNotEmpty()) {
                    cache[slug] = cached.items
                    return@withContext CatalogLoadResult(
                        items = cached.items,
                        source = CatalogSource.CACHE,
                        error = lastError,
                        skippedInvalidEntries = cached.skippedInvalidEntries
                    )
                }
            }
        }

        val htmlItems = runCatching {
            val html = fetchUrl("https://www.magiskmodule.com/category/$slug")
            parseCategoryHtml(html, slug)
        }.getOrDefault(emptyList())

        if (htmlItems.isNotEmpty()) {
            cache[slug] = htmlItems
            return@withContext CatalogLoadResult(
                items = htmlItems,
                source = CatalogSource.HTML_FALLBACK,
                error = lastError
            )
        }

        CatalogLoadResult(
            items = emptyList(),
            source = CatalogSource.NONE,
            error = lastError ?: CatalogParseResult.Error(
                kind = CatalogErrorKind.UPSTREAM_UNAVAILABLE,
                message = "No valid catalog items are currently available for '$slug'."
            )
        )
    }

    internal fun remoteUrlFor(slug: String): String? = when (slug) {
        CAT_AXMANAGER_PLUGIN -> AXPLUGIN_STORE_URL
        CAT_ROOT_MODULES -> ADB_MAGISK_ROOT_URL
        CAT_NON_ROOT_MODULES -> ADB_MAGISK_NON_ROOT_URL
        else -> null
    }

    internal fun parseRemoteCatalogJson(raw: String, slug: String): List<StoreCategoryItem> =
        when (val result = parseRemoteCatalogJsonDetailed(raw, slug)) {
            is CatalogParseResult.Success -> result.items
            is CatalogParseResult.Error -> emptyList()
        }

    internal fun parseRemoteCatalogJsonDetailed(raw: String, slug: String): CatalogParseResult {
        val parsed = AxCatalogReliability.parseCatalogJsonStrict(raw, slug)
        if (parsed !is CatalogParseResult.Success) return parsed

        var skippedUnsupported = 0
        val supported = parsed.items.filter { item ->
            val (_, status) = AxCatalogReliability.classifyAsset(item.link)
            val keep = status != CatalogCompatibilityStatus.UNSUPPORTED_FORMAT
            if (!keep) skippedUnsupported++
            keep
        }
        if (supported.isEmpty()) {
            return CatalogParseResult.Error(
                kind = CatalogErrorKind.MISSING_FIELDS,
                message = "All catalog entries used unsupported asset formats ($skippedUnsupported filtered)."
            )
        }
        return CatalogParseResult.Success(
            items = supported,
            skippedInvalidEntries = parsed.skippedInvalidEntries + skippedUnsupported
        )
    }

    private fun loadCachedCatalogJsonDetailed(context: Context, slug: String): CatalogParseResult {
        val file = File(context.filesDir, "store_cache_$slug.json")
        if (!file.isFile) {
            return CatalogParseResult.Error(CatalogErrorKind.EMPTY_CATALOG, "No local cache.")
        }
        return runCatching {
            parseRemoteCatalogJsonDetailed(file.readText(Charsets.UTF_8), slug)
        }.getOrElse { e ->
            CatalogParseResult.Error(
                CatalogErrorKind.INVALID_JSON,
                "Failed to read cached catalog: ${e.message ?: e::class.java.simpleName}"
            )
        }
    }

    suspend fun fetchPostHtml(link: String): String = withContext(Dispatchers.IO) {
        detailCache[link]?.let { return@withContext it }
        val html = runCatching { fetchUrl(link) }.getOrDefault("")
        val article = MAGISK_ARTICLE_REGEX
            .find(html)?.groupValues?.get(1)
            ?: MAGISK_MAIN_REGEX
                .find(html)?.groupValues?.get(1)
            ?: html
        val cleaned = article
            .replace(MAGISK_SCRIPT_REGEX, "")
            .replace(MAGISK_STYLE_REGEX, "")
        if (cleaned.isNotBlank()) {
            detailCache[link] = cleaned
        }
        cleaned
    }

    private fun fetchUrl(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
            )
        }
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    private fun parseCategoryHtml(html: String, slug: String): List<StoreCategoryItem> {
        val results = mutableListOf<StoreCategoryItem>()
        val seenUrls = mutableSetOf<String>()

        val blocks = MAGISK_ARTICLE_REGEX.findAll(html).map { it.groupValues[1] }.toList()
        for (block in blocks) {
            val headingMatch = MAGISK_HEADING_REGEX.find(block)
            val linkMatch = (headingMatch?.let { MAGISK_LINK_TITLE_REGEX.find(it.groupValues[1]) })
                ?: MAGISK_LINK_TITLE_REGEX.find(block)
                ?: continue
            val link = linkMatch.groupValues[1]
            val canonical = AxCatalogReliability.normalizeUrl(link)
            if (!seenUrls.add(canonical)) continue
            val title = stripHtml(linkMatch.groupValues[2])
            if (title.isBlank()) continue
            val img = MAGISK_IMG_REGEX.find(block)?.groupValues?.get(1)
            val summary = MAGISK_P_REGEX.find(block)?.groupValues?.get(1)?.let { stripHtml(it) }.orEmpty()
            results.add(
                StoreCategoryItem(
                    id = AxCatalogReliability.stableCatalogId(canonical),
                    title = title,
                    summary = summary.take(140),
                    contentHtml = "",
                    link = link,
                    imageUrl = img,
                    categorySlug = slug
                )
            )
        }
        return results
    }

    private fun stripHtml(html: String): String {
        return android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_COMPACT)
            .toString()
            .trim()
    }
}

private val MAGISK_ARTICLE_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""<article[^>]*>(.*?)</article>""", RegexOption.DOT_MATCHES_ALL)
}
private val MAGISK_MAIN_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""<main[^>]*>(.*?)</main>""", RegexOption.DOT_MATCHES_ALL)
}
private val MAGISK_SCRIPT_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""<script[^>]*>.*?</script>""", RegexOption.DOT_MATCHES_ALL)
}
private val MAGISK_STYLE_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""<style[^>]*>.*?</style>""", RegexOption.DOT_MATCHES_ALL)
}
private val MAGISK_LINK_TITLE_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""<a[^>]+href="(https://www\.magiskmodule\.com/[^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
}
private val MAGISK_IMG_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""<img[^>]+(?:data-src|src)="([^"]+)"[^>]*>""", RegexOption.IGNORE_CASE)
}
private val MAGISK_P_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""<p[^>]*>(.*?)</p>""", RegexOption.DOT_MATCHES_ALL)
}
private val MAGISK_HEADING_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""<h[1-4][^>]*>(.*?)</h[1-4]>""", RegexOption.DOT_MATCHES_ALL)
}
