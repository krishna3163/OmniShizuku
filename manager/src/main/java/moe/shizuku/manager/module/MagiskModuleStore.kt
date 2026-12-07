package moe.shizuku.manager.module

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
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
    ): List<StoreCategoryItem> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                cache[slug]?.let { return@withContext it }
            }
            val remoteStoreItems = remoteUrlFor(slug)?.let { url ->
                runCatching { parseRemoteCatalogJson(fetchUrl(url), slug) }
                    .getOrDefault(emptyList())
            }.orEmpty()
            val assetItems = if (remoteStoreItems.isEmpty() && slug == CAT_AXMANAGER_PLUGIN && context != null) {
                loadAxManagerAssets(context)
            } else emptyList()
            val items = remoteStoreItems
                .ifEmpty { assetItems }
                .ifEmpty {
                    runCatching {
                        val html = fetchUrl("https://www.magiskmodule.com/category/$slug")
                        parseCategoryHtml(html, slug)
                    }.getOrDefault(emptyList())
                }
                .ifEmpty { fallbackFor(slug) }
            if (items.isNotEmpty()) {
                cache[slug] = items
            }
            items
        }

    internal fun remoteUrlFor(slug: String): String? = when (slug) {
        CAT_AXMANAGER_PLUGIN -> AXPLUGIN_STORE_URL
        CAT_ROOT_MODULES -> ADB_MAGISK_ROOT_URL
        CAT_NON_ROOT_MODULES -> ADB_MAGISK_NON_ROOT_URL
        else -> null
    }

    internal fun parseRemoteCatalogJson(raw: String, slug: String): List<StoreCategoryItem> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                val url = obj.optString("url").trim()
                if (name.isBlank() || url.isBlank()) continue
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
                add(
                    StoreCategoryItem(
                        id = url.hashCode() + i,
                        title = name,
                        summary = combinedSummary,
                        contentHtml = "",
                        link = url,
                        imageUrl = thumb,
                        categorySlug = slug
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun loadAxManagerAssets(context: Context): List<StoreCategoryItem> = runCatching {
        val raw = context.assets.open("axmanager_plugins.json").bufferedReader().use { it.readText() }
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val name = obj.optString("name").trim()
                val author = obj.optString("author").trim()
                val version = obj.optString("version").trim()
                val installs = obj.optString("installs").trim()
                val url = obj.optString("url").trim()
                if (name.isBlank() || url.isBlank()) continue
                val summary = listOfNotNull(
                    author.takeIf { it.isNotBlank() },
                    version.takeIf { it.isNotBlank() },
                    installs.takeIf { it.isNotBlank() }?.let { "$it installs" }
                ).joinToString(" · ")
                add(
                    StoreCategoryItem(
                        id = url.hashCode() + i,
                        title = name,
                        summary = summary,
                        contentHtml = "",
                        link = url,
                        imageUrl = null,
                        categorySlug = CAT_AXMANAGER_PLUGIN
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    suspend fun fetchPostHtml(link: String): String = withContext(Dispatchers.IO) {
        detailCache[link]?.let { return@withContext it }
        val html = runCatching { fetchUrl(link) }.getOrDefault("")
        val article = Regex("""<article[^>]*>(.*?)</article>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1)
            ?: Regex("""<main[^>]*>(.*?)</main>""", RegexOption.DOT_MATCHES_ALL)
                .find(html)?.groupValues?.get(1)
            ?: html
        val cleaned = article
            .replace(Regex("""<script[^>]*>.*?</script>""", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("""<style[^>]*>.*?</style>""", RegexOption.DOT_MATCHES_ALL), "")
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
        val articleRegex = Regex("""<article[^>]*>(.*?)</article>""", RegexOption.DOT_MATCHES_ALL)
        val linkTitleRegex = Regex("""<a[^>]+href="(https://www\.magiskmodule\.com/[^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
        val imgRegex = Regex("""<img[^>]+(?:data-src|src)="([^"]+)"[^>]*>""", RegexOption.IGNORE_CASE)
        val pRegex = Regex("""<p[^>]*>(.*?)</p>""", RegexOption.DOT_MATCHES_ALL)

        val blocks = articleRegex.findAll(html).map { it.groupValues[1] }.toList()
        for ((idx, block) in blocks.withIndex()) {
            val headingMatch = Regex("""<h[1-4][^>]*>(.*?)</h[1-4]>""", RegexOption.DOT_MATCHES_ALL).find(block)
            val linkMatch = (headingMatch?.let { linkTitleRegex.find(it.groupValues[1]) })
                ?: linkTitleRegex.find(block)
                ?: continue
            val link = linkMatch.groupValues[1]
            val title = stripHtml(linkMatch.groupValues[2])
            if (title.isBlank()) continue
            val img = imgRegex.find(block)?.groupValues?.get(1)
            val summary = pRegex.find(block)?.groupValues?.get(1)?.let { stripHtml(it) }.orEmpty()
            results.add(
                StoreCategoryItem(
                    id = link.hashCode() + idx,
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

    private fun fallbackFor(slug: String): List<StoreCategoryItem> = when (slug) {
        CAT_SHIZUKU_APPS -> listOf(
            StoreCategoryItem(101, "Canta", "Debloat your device without root using Shizuku.", "<h3>Canta</h3><p>Uninstall or disable system bloatware safely using Shizuku without root access.</p>", "https://www.magiskmodule.com/category/shizuku-apps", null, slug),
            StoreCategoryItem(102, "App Ops", "Manage hidden Android app permissions via Shizuku.", "<h3>App Ops</h3><p>Control fine-grained app permissions and background operations with Shizuku.</p>", "https://www.magiskmodule.com/category/shizuku-apps", null, slug),
            StoreCategoryItem(103, "Hail", "Freeze and hide apps without root using Shizuku.", "<h3>Hail</h3><p>Suspend background apps to save battery and memory using Shizuku.</p>", "https://www.magiskmodule.com/category/shizuku-apps", null, slug),
            StoreCategoryItem(104, "Swift Backup", "Fast app & data backup powered by Shizuku.", "<h3>Swift Backup</h3><p>Back up APKs, permissions, and app data cleanly.</p>", "https://www.magiskmodule.com/category/shizuku-apps", null, slug)
        )
        CAT_AXMANAGER_PLUGIN -> listOf(
            StoreCategoryItem(201, "Termux Tasker", "Automation and shell tasks plugin.", "<h3>Termux Tasker</h3><p>Run automated shell scripts and tasks via AxManager / OmniShizuku.</p>", "https://www.magiskmodule.com/category/axmanager-plugin", null, slug),
            StoreCategoryItem(202, "System Tuner", "Enhance system performance & UI tweaks.", "<h3>System Tuner</h3><p>Fine-tune animations, memory, and system properties.</p>", "https://www.magiskmodule.com/category/axmanager-plugin", null, slug),
            StoreCategoryItem(203, "Audio FX", "System-wide audio equalizer &enhancer.", "<h3>Audio FX</h3><p>Configure audio effects and output profiles.</p>", "https://www.magiskmodule.com/category/axmanager-plugin", null, slug),
            StoreCategoryItem(204, "Performance Boost", "Optimize CPU & thermal profiles.", "<h3>Performance Boost</h3><p>Improve responsiveness and gaming frame stability.</p>", "https://www.magiskmodule.com/category/axmanager-plugin", null, slug)
        )
        CAT_ROOT_MODULES -> listOf(
            StoreCategoryItem(301, "Zygisk - LSPosed", "Allows LSPosed to hook into apps.", "<h3>Zygisk - LSPosed</h3><p>Modern Xposed framework for Zygisk / KernelSU.</p>", "https://www.magiskmodule.com/category/root-modules", null, slug),
            StoreCategoryItem(302, "Play Integrity Fix", "Fixes SafetyNet / Play Integrity status.", "<h3>Play Integrity Fix</h3><p>Pass Play Integrity checks on rooted devices.</p>", "https://www.magiskmodule.com/category/root-modules", null, slug),
            StoreCategoryItem(303, "Magic Overlay FS", "Mount overlayfs on Android.", "<h3>Magic Overlay FS</h3><p>Systemless overlay filesystem support.</p>", "https://www.magiskmodule.com/category/root-modules", null, slug)
        )
        CAT_NON_ROOT_MODULES -> listOf(
            StoreCategoryItem(401, "Brevent", "Prevent apps from running in background without root.", "<h3>Brevent</h3><p>Keep background apps in standby via ADB/Shizuku.</p>", "https://www.magiskmodule.com/category/non-root-modules", null, slug),
            StoreCategoryItem(402, "aShell", "Local ADB shell command runner via Shizuku.", "<h3>aShell</h3><p>Run ADB shell commands directly on your device.</p>", "https://www.magiskmodule.com/category/non-root-modules", null, slug)
        )
        else -> emptyList()
    }
}
