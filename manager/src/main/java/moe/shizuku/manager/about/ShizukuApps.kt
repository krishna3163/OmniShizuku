package moe.shizuku.manager.about

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.shizuku.manager.module.catalog.TokenStore
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@Serializable
internal data class ShizukuApp(
    val name: String,
    val summary: String,
    val url: String,
    val stars: Int = 0,
    val category: String = "Apps",
    val license: String = ""
)

internal data class ShizukuAppsState(
    val apps: List<ShizukuApp>,
    val isLive: Boolean
)

internal object ShizukuApps {

    const val PICK_COUNT = 3
    const val AWESOME_SHIZUKU_README_URL =
        "https://raw.githubusercontent.com/timschneeb/awesome-shizuku/master/README.md"
    private const val PREFS_NAME = "awesome_shizuku_cache"
    private const val KEY_CACHED_JSON = "apps_json_v1"
    private const val ASSET_SNAPSHOT = "awesome_shizuku.json"

    private val APP_LINE_REGEX = Regex("^\\*\\s+\\[([^\\]]+)]\\((https?://[^)]+)\\)(.*)$")
    private val LICENSE_REGEX = Regex("`([^`]+)`\\s*$")
    private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)]\\([^)]+\\)")
    private val LEADING_BADGE_REGEX = Regex("^[\\s—–\\-✨⚠️🔧🧪]+")

    /** Offline fallback only: used when there is no token/network, cache, or bundled snapshot. */
    val fallback: List<ShizukuApp> = listOf(
        ShizukuApp("Canta", "Uninstall and debloat any app without root, via Shizuku", "https://github.com/samolego/Canta", category = "Software management"),
        ShizukuApp("ShizuTools", "Controls the Android system through Shizuku", "https://github.com/legendsayantan/ShizuTools", category = "Miscellaneous"),
        ShizukuApp("Inure", "App manager with root and Shizuku support", "https://github.com/Hamza417/Inure", category = "Software management"),
        ShizukuApp("InstallWithOptions", "Installs APKs on device with advanced options through Shizuku", "https://github.com/zacharee/InstallWithOptions", category = "Installer & app stores"),
        ShizukuApp("Universal Installer", "Silent split-APK installs and VirusTotal scanning via Shizuku", "https://github.com/pass-with-high-score/universal-installer", category = "Installer & app stores"),
        ShizukuApp("AutoTask", "Automation assistant driven by Shizuku and accessibility", "https://github.com/xjunz/AutoTask", category = "Automation"),
        ShizukuApp("AutoSkip", "Skips app splash screens using Shizuku", "https://github.com/xjunz/AutoSkip", category = "Automation"),
        ShizukuApp("shappky", "Stops background apps to boost performance with Shizuku", "https://github.com/YasserNull/shappky", category = "Task manager"),
        ShizukuApp("WiFi Password Manager", "Manages saved WiFi passwords through Shizuku or root", "https://github.com/Khh-vu/wifi-password-manager", category = "Network"),
        ShizukuApp("Android Screener", "Changes screen resolution and refresh rate via Shizuku", "https://github.com/jiesou/Android-Screener", category = "Display management"),
        ShizukuApp("RebootNya", "Reboot utility that supports both root and Shizuku", "https://github.com/daisukiKaffuChino/RebootNya", category = "Power management"),
        ShizukuApp("Buge App Manager", "App and permission management that needs Shizuku or root", "https://github.com/BugeStudioTeam/Buge-App-Manager", category = "Software management"),
        ShizukuApp("BatStats", "Battery monitor with per-app statistics via Shizuku", "https://github.com/mlm-games/BatStats", category = "Power management"),
        ShizukuApp("FrameX", "FPS meter and thermal diagnostics powered by Shizuku", "https://github.com/MaheshSharan/FrameX-Android", category = "Display management"),
        ShizukuApp("DarQ Reborn", "Per-app force dark mode for Android 10 and up, via Shizuku", "https://github.com/Arora-Sir/DarQ-Reborn", category = "Customization"),
        ShizukuApp("ShizuStore", "App store that installs Shizuku apps from their sources", "https://github.com/timschneeb/ShizuStore", category = "Installer & app stores")
    )

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val listSerializer = ListSerializer(ShizukuApp.serializer())

    @Serializable
    private data class SearchResponse(val items: List<Repo> = emptyList())

    @Serializable
    private data class Repo(
        val name: String = "",
        val full_name: String = "",
        val description: String? = null,
        val html_url: String = "",
        val stargazers_count: Int = 0,
        val archived: Boolean = false,
        val fork: Boolean = false
    )

    fun <T> randomPick(pool: List<T>, count: Int = PICK_COUNT): List<T> {
        if (pool.isEmpty()) return emptyList()
        if (pool.size <= count) return pool.shuffled()
        return pool.shuffled().take(count)
    }

    /**
     * Parses `timschneeb/awesome-shizuku` README.md preserving section/subsection order.
     * Skips closed-source and unlisted sections as well as OmniShizuku/Shevery self-entries.
     */
    internal fun parseAwesomeShizukuReadme(markdown: String): List<ShizukuApp> {
        var inApps = false
        var category: String? = null
        var subcategory: String? = null
        val apps = ArrayList<ShizukuApp>()
        val seen = HashSet<String>()

        for (rawLine in markdown.lineSequence()) {
            val line = rawLine.trim()
            if (line == "## Apps") {
                inApps = true
                continue
            }
            if (inApps && line.startsWith("## ") && !line.startsWith("### ")) {
                break
            }
            if (!inApps) continue

            if (line.startsWith("### ")) {
                category = line.removePrefix("### ").trim()
                subcategory = null
                continue
            }
            if (line.startsWith("#### ")) {
                subcategory = line.removePrefix("#### ").trim()
                continue
            }

            val currentCategory = category ?: continue
            if (currentCategory == "Closed-source apps" || currentCategory == "Unlisted apps") {
                continue
            }

            val match = APP_LINE_REGEX.matchEntire(line) ?: continue
            val name = match.groupValues[1].trim()
            val url = match.groupValues[2].trim()
            val key = name.lowercase()
            if (name.isBlank() || url.isBlank() || !seen.add(key)) continue
            if (key.contains("omnishizuku") || key.contains("shevery")) continue

            var desc = match.groupValues[3].trim().replace(LEADING_BADGE_REGEX, "")
            val licenseMatch = LICENSE_REGEX.find(desc)
            val license = licenseMatch?.groupValues?.get(1)?.trim().orEmpty()
            if (licenseMatch != null) {
                desc = desc.substring(0, licenseMatch.range.first).trim()
            }
            desc = MARKDOWN_LINK_REGEX.replace(desc) { it.groupValues[1] }
                .replace(Regex("\\s+"), " ")
                .trim()

            val displayCategory = if (subcategory.isNullOrBlank()) {
                currentCategory
            } else {
                "$currentCategory — $subcategory"
            }

            apps.add(
                ShizukuApp(
                    name = name,
                    summary = desc,
                    url = url,
                    category = displayCategory,
                    license = license
                )
            )
        }
        return apps
    }

    /**
     * Loads the full categorized `awesome-shizuku` catalog:
     * 1. Cached snapshot (unless [forceRefresh] is true)
     * 2. Live raw README.md from `timschneeb/awesome-shizuku` (no token required)
     * 3. Bundled offline asset `assets/awesome_shizuku.json` (if present)
     * 4. Built-in [fallback] list
     */
    fun loadAwesomeShizuku(context: Context, forceRefresh: Boolean = false): ShizukuAppsState {
        if (!forceRefresh) {
            readCached(context)?.takeIf { it.isNotEmpty() }?.let { cached ->
                return ShizukuAppsState(cached, isLive = false)
            }
        }
        val live = runCatching { fetchAwesomeShizukuReadme() }.getOrNull()
        if (!live.isNullOrEmpty()) {
            writeCached(context, live)
            return ShizukuAppsState(live, isLive = true)
        }
        readCached(context)?.takeIf { it.isNotEmpty() }?.let { cached ->
            return ShizukuAppsState(cached, isLive = false)
        }
        readAssetSnapshot(context)?.takeIf { it.isNotEmpty() }?.let { snapshot ->
            return ShizukuAppsState(snapshot, isLive = false)
        }
        return ShizukuAppsState(fallback, isLive = false)
    }

    /**
     * Legacy entrypoint: loads Shizuku apps from GitHub on demand.
     * Falls back to [fallback] when offline or on error.
     */
    fun load(context: Context): ShizukuAppsState {
        return try {
            val live = searchShizukuRepos(context)
            if (live.isEmpty()) {
                ShizukuAppsState(randomPick(fallback), false)
            } else {
                ShizukuAppsState(randomPick(live), true)
            }
        } catch (_: Throwable) {
            ShizukuAppsState(randomPick(fallback), false)
        }
    }

    /** Explicit manual refresh entry-point for the Refresh button. */
    fun refresh(context: Context): ShizukuAppsState = loadAwesomeShizuku(context, forceRefresh = true)

    private fun fetchAwesomeShizukuReadme(): List<ShizukuApp> {
        val request = Request.Builder()
            .url(AWESOME_SHIZUKU_README_URL)
            .header("Accept", "text/plain")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string() ?: return emptyList()
            return parseAwesomeShizukuReadme(body)
        }
    }

    private fun readCached(context: Context): List<ShizukuApp>? = runCatching {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CACHED_JSON, null) ?: return null
        json.decodeFromString(listSerializer, raw)
    }.getOrNull()

    private fun writeCached(context: Context, apps: List<ShizukuApp>) {
        runCatching {
            val encoded = json.encodeToString(listSerializer, apps)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHED_JSON, encoded)
                .apply()
        }
    }

    private fun readAssetSnapshot(context: Context): List<ShizukuApp>? = runCatching {
        context.assets.open(ASSET_SNAPSHOT).bufferedReader().use { reader ->
            json.decodeFromString(listSerializer, reader.readText())
        }
    }.getOrNull()

    private fun searchShizukuRepos(context: Context): List<ShizukuApp> {
        val url = "https://api.github.com/search/repositories" +
                "?q=topic:shizuku&sort=stars&order=desc&per_page=30"
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
        val token = try {
            TokenStore.getToken(context)
        } catch (_: Throwable) {
            null
        }
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer ${token.trim()}")
        }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string() ?: return emptyList()
            val parsed = json.decodeFromString<SearchResponse>(body)
            return parsed.items
                .filter {
                    !it.archived && !it.fork &&
                    it.html_url.isNotBlank() && it.name.isNotBlank() &&
                    !it.name.contains("shevery", ignoreCase = true) &&
                    !it.full_name.contains("shevery", ignoreCase = true) &&
                    !it.html_url.contains("shevery", ignoreCase = true) &&
                    !it.name.contains("omnishizuku", ignoreCase = true) &&
                    !it.full_name.contains("omnishizuku", ignoreCase = true)
                }
                .map {
                    ShizukuApp(
                        name = it.name,
                        summary = it.description?.trim().orEmpty(),
                        url = it.html_url,
                        stars = it.stargazers_count
                    )
                }
        }
    }
}
