package moe.shizuku.manager.feature.plugin

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateMatch(
    val packageName: String,
    val appName: String,
    val installedVersionName: String,
    val installedVersionCode: Long,
    val latestVersionLabel: String,
    val sourceName: String,
    val updateUrl: String,
    val isNewer: Boolean,
)

/**
 * Checks installed Shizuku/Labs apps for updates across:
 * 1. F-Droid API (https://f-droid.org/api/v1/packages/<pkg>)
 * 2. krishna3163/best_shizuku_apps_for_android_no_root (data/releases.json)
 * 3. timschneeb/awesome-shizuku (README.md index)
 * 4. shizustore.com/apps (index check & direct link)
 *
 * Each source fails independently and gracefully when offline or rate-limited.
 */
object MultiSourceAppUpdateChecker {

    const val URL_SHIZUSTORE = "https://shizustore.com/apps"
    const val URL_AWESOME_SHIZUKU_RAW =
        "https://raw.githubusercontent.com/timschneeb/awesome-shizuku/master/README.md"
    const val URL_KRISHNA_RELEASES_JSON =
        "https://raw.githubusercontent.com/krishna3163/best_shizuku_apps_for_android_no_root/main/data/releases.json"
    private const val FDROID_API_PREFIX = "https://f-droid.org/api/v1/packages/"
    private const val TIMEOUT_MS = 8_000

    suspend fun checkForUpdates(
        context: Context,
        knownEntries: List<StorePluginEntry>,
    ): List<AppUpdateMatch> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val installedByPkg = LinkedHashMap<String, PackageInfo>()

        knownEntries.forEach { entry ->
            val pkg = entry.packageName?.takeIf { it.isNotBlank() } ?: return@forEach
            val info = getPackageInfoOrNull(pm, pkg) ?: return@forEach
            installedByPkg[pkg] = info
        }
        if (installedByPkg.isEmpty()) return@withContext emptyList()

        val nameByPkg = knownEntries
            .mapNotNull { entry -> entry.packageName?.takeIf { it.isNotBlank() }?.let { it to entry.name } }
            .toMap()
        val repoByPkg = knownEntries
            .mapNotNull { entry ->
                val pkg = entry.packageName?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (entry.repoFullName.isBlank()) return@mapNotNull null
                pkg to entry.repoFullName
            }
            .toMap()

        coroutineScope {
            val krishnaDeferred = async { fetchTextOrNull(URL_KRISHNA_RELEASES_JSON) }
            val awesomeDeferred = async { fetchTextOrNull(URL_AWESOME_SHIZUKU_RAW) }
            val shizuStoreDeferred = async { fetchTextOrNull(URL_SHIZUSTORE) }

            val fdroidResults = installedByPkg.entries.map { (pkg, info) ->
                async {
                    checkFdroidPackage(
                        pkg = pkg,
                        appName = nameByPkg[pkg] ?: pkg,
                        info = info
                    )
                }
            }.awaitAll().filterNotNull()

            val krishnaResults = parseKrishnaReleases(
                jsonText = krishnaDeferred.await(),
                installedByPkg = installedByPkg,
                nameByPkg = nameByPkg,
                repoByPkg = repoByPkg
            )
            val awesomeResults = parseAwesomeShizuku(
                readme = awesomeDeferred.await(),
                installedByPkg = installedByPkg,
                nameByPkg = nameByPkg,
                repoByPkg = repoByPkg
            )
            val shizuStoreResults = parseShizuStore(
                html = shizuStoreDeferred.await(),
                installedByPkg = installedByPkg,
                nameByPkg = nameByPkg
            )

            // Prefer newer updates first, deduplicated by (packageName, sourceName).
            (fdroidResults + krishnaResults + awesomeResults + shizuStoreResults)
                .distinctBy { "${it.packageName}:${it.sourceName}" }
                .sortedWith(compareByDescending<AppUpdateMatch> { it.isNewer }.thenBy { it.appName.lowercase() })
        }
    }

    private fun checkFdroidPackage(
        pkg: String,
        appName: String,
        info: PackageInfo,
    ): AppUpdateMatch? {
        val body = fetchTextOrNull("$FDROID_API_PREFIX$pkg") ?: return null
        return runCatching {
            val obj = JSONObject(body)
            val suggestedCode = obj.optLong("suggestedVersionCode", -1L)
            val packages: JSONArray? = obj.optJSONArray("packages")
            val latestName = if (packages != null && packages.length() > 0) {
                packages.optJSONObject(0)?.optString("versionName").orEmpty()
            } else {
                ""
            }
            val installedCode = getVersionCodeCompat(info)
            val installedName = info.versionName.orEmpty().ifBlank { installedCode.toString() }
            if (suggestedCode <= 0L && latestName.isBlank()) return null

            AppUpdateMatch(
                packageName = pkg,
                appName = appName,
                installedVersionName = installedName,
                installedVersionCode = installedCode,
                latestVersionLabel = latestName.ifBlank { "build $suggestedCode" },
                sourceName = "F-Droid",
                updateUrl = "https://f-droid.org/packages/$pkg/",
                isNewer = suggestedCode > installedCode
            )
        }.getOrNull()
    }

    private fun parseKrishnaReleases(
        jsonText: String?,
        installedByPkg: Map<String, PackageInfo>,
        nameByPkg: Map<String, String>,
        repoByPkg: Map<String, String>,
    ): List<AppUpdateMatch> {
        if (jsonText.isNullOrBlank()) return emptyList()
        val results = mutableListOf<AppUpdateMatch>()
        runCatching {
            val root = JSONObject(jsonText)
            val keys = root.keys()
            val byRepoLower = repoByPkg.entries.associate { it.value.lowercase() to it.key }
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val pkg = obj.optString("packageName").takeIf { it in installedByPkg }
                    ?: byRepoLower[key.lowercase()]
                    ?: continue
                val info = installedByPkg[pkg] ?: continue
                val tag = obj.optString("tag").ifBlank { obj.optString("version") }
                if (tag.isBlank()) continue
                val url = obj.optString("url").ifBlank {
                    "https://github.com/krishna3163/best_shizuku_apps_for_android_no_root"
                }
                val installedName = info.versionName.orEmpty()
                val isNewer = isVersionLikelyNewer(installedName, tag)
                results.add(
                    AppUpdateMatch(
                        packageName = pkg,
                        appName = nameByPkg[pkg] ?: pkg,
                        installedVersionName = installedName.ifBlank { getVersionCodeCompat(info).toString() },
                        installedVersionCode = getVersionCodeCompat(info),
                        latestVersionLabel = tag,
                        sourceName = "best_shizuku_apps",
                        updateUrl = url,
                        isNewer = isNewer
                    )
                )
            }
        }
        return results
    }

    private fun parseAwesomeShizuku(
        readme: String?,
        installedByPkg: Map<String, PackageInfo>,
        nameByPkg: Map<String, String>,
        repoByPkg: Map<String, String>,
    ): List<AppUpdateMatch> {
        if (readme.isNullOrBlank()) return emptyList()
        val lowerReadme = readme.lowercase()
        val results = mutableListOf<AppUpdateMatch>()
        installedByPkg.forEach { (pkg, info) ->
            val repo = repoByPkg[pkg]
            if (!repo.isNullOrBlank() && lowerReadme.contains(repo.lowercase())) {
                results.add(
                    AppUpdateMatch(
                        packageName = pkg,
                        appName = nameByPkg[pkg] ?: pkg,
                        installedVersionName = info.versionName.orEmpty().ifBlank { getVersionCodeCompat(info).toString() },
                        installedVersionCode = getVersionCodeCompat(info),
                        latestVersionLabel = "Listed · Check releases",
                        sourceName = "awesome-shizuku",
                        updateUrl = "https://github.com/$repo/releases/latest",
                        isNewer = false
                    )
                )
            }
        }
        return results
    }

    private fun parseShizuStore(
        html: String?,
        installedByPkg: Map<String, PackageInfo>,
        nameByPkg: Map<String, String>,
    ): List<AppUpdateMatch> {
        if (html.isNullOrBlank()) return emptyList()
        val lowerHtml = html.lowercase()
        val results = mutableListOf<AppUpdateMatch>()
        installedByPkg.forEach { (pkg, info) ->
            val appName = nameByPkg[pkg] ?: pkg
            if (lowerHtml.contains(pkg.lowercase()) || lowerHtml.contains(appName.lowercase())) {
                results.add(
                    AppUpdateMatch(
                        packageName = pkg,
                        appName = appName,
                        installedVersionName = info.versionName.orEmpty().ifBlank { getVersionCodeCompat(info).toString() },
                        installedVersionCode = getVersionCodeCompat(info),
                        latestVersionLabel = "Indexed on ShizuStore",
                        sourceName = "ShizuStore",
                        updateUrl = URL_SHIZUSTORE,
                        isNewer = false
                    )
                )
            }
        }
        return results
    }

    private fun fetchTextOrNull(urlString: String): String? = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("User-Agent", "OmniShizuku-Updater")
        }
        try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun getPackageInfoOrNull(pm: PackageManager, pkg: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0)
        }
    }.getOrNull()

    private fun getVersionCodeCompat(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()

    private fun isVersionLikelyNewer(installed: String, remote: String): Boolean {
        val cleanInstalled = installed.trim().removePrefix("v").removePrefix("V")
        val cleanRemote = remote.trim().removePrefix("v").removePrefix("V")
        if (cleanInstalled.isBlank() || cleanRemote.isBlank()) return false
        if (cleanInstalled == cleanRemote) return false
        val instParts = cleanInstalled.split(".", "-", "_").mapNotNull { it.toIntOrNull() }
        val remParts = cleanRemote.split(".", "-", "_").mapNotNull { it.toIntOrNull() }
        val count = maxOf(instParts.size, remParts.size)
        for (i in 0 until count) {
            val a = instParts.getOrElse(i) { 0 }
            val b = remParts.getOrElse(i) { 0 }
            if (b != a) return b > a
        }
        return false
    }
}
