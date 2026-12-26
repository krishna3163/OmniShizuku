// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.module.updater

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class OpenSourceUpdaterRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadTrackedGitHubApps(): List<TrackedGitHubApp> {
        val raw = prefs.getString(KEY_TRACKED_GH, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                TrackedGitHubApp(
                    packageName = o.getString("pkg"),
                    repoFullName = o.getString("repo"),
                    label = o.optString("label", o.getString("repo"))
                )
            }
        }.getOrDefault(emptyList())
    }

    fun addTrackedGitHubApp(item: TrackedGitHubApp) {
        val repo = item.repoFullName.trim().removePrefix("https://github.com/").removeSuffix(".git").trim('/')
        val pkg = item.packageName.trim()
        if (pkg.isEmpty() || !repo.contains('/')) return
        val updated = loadTrackedGitHubApps().filterNot { it.packageName == pkg } +
            item.copy(packageName = pkg, repoFullName = repo)
        val arr = JSONArray().apply {
            updated.forEach { t ->
                put(JSONObject().put("pkg", t.packageName).put("repo", t.repoFullName).put("label", t.label))
            }
        }
        prefs.edit().putString(KEY_TRACKED_GH, arr.toString()).apply()
    }

    fun removeTrackedGitHubApp(packageName: String) {
        val updated = loadTrackedGitHubApps().filterNot { it.packageName == packageName }
        val arr = JSONArray().apply {
            updated.forEach { t ->
                put(JSONObject().put("pkg", t.packageName).put("repo", t.repoFullName).put("label", t.label))
            }
        }
        prefs.edit().putString(KEY_TRACKED_GH, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "omni_opensource_updater_prefs"
        private const val KEY_TRACKED_GH = "tracked_github_apps"
    }
}

/**
 * Multi-source open-source app update checker combining:
 * 1) OmniShizuku curated Shizuku Store & Root Store GitHub JSON feeds
 * 2) ShizuStore (timschneeb/awesome-shizuku catalog index)
 * 3) F-Droid package API for installed FOSS apps
 * 4) GitHub Releases API for manually tracked `owner/repo` entries
 */
class OpenSourceUpdaterEngine(
    private val context: Context,
    private val repository: OpenSourceUpdaterRepository = OpenSourceUpdaterRepository(context)
) {

    suspend fun scanInstalledUserApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
        }
        packages.mapNotNull { info ->
            val appInfo = info.applicationInfo ?: return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            if (isSystem) return@mapNotNull null
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            InstalledAppInfo(
                packageName = info.packageName,
                appName = pm.getApplicationLabel(appInfo).toString(),
                versionName = info.versionName.orEmpty(),
                versionCode = versionCode,
                isSystemApp = false
            )
        }.sortedBy { it.appName.lowercase() }
    }

    suspend fun checkAllUpdates(
        maxFdroidProbes: Int = 60,
        onProgress: (checked: Int, total: Int, currentApp: String) -> Unit = { _, _, _ -> }
    ): List<AppUpdateCandidate> = withContext(Dispatchers.IO) {
        val installed = scanInstalledUserApps()
        val byPkg = installed.associateBy { it.packageName }
        val resultsByPkg = linkedMapOf<String, AppUpdateCandidate>()

        val shizukuFeedHits = checkCuratedFeed(
            installed = byPkg,
            releasesUrl = OpenSourceUpdaterParser.SHIZUKU_FEED_RELEASES_URL,
            statusUrl = OpenSourceUpdaterParser.SHIZUKU_FEED_STATUS_URL,
            source = UpdateSourceKind.SHIZUKU_STORE
        )
        shizukuFeedHits.forEach { resultsByPkg[it.packageName] = it }

        val rootFeedHits = checkCuratedFeed(
            installed = byPkg,
            releasesUrl = OpenSourceUpdaterParser.ROOT_FEED_RELEASES_URL,
            statusUrl = OpenSourceUpdaterParser.ROOT_FEED_STATUS_URL,
            source = UpdateSourceKind.ROOT_STORE
        )
        rootFeedHits.forEach { candidate ->
            val existing = resultsByPkg[candidate.packageName]
            if (existing == null || (!existing.isUpdateAvailable && candidate.isUpdateAvailable)) {
                resultsByPkg[candidate.packageName] = candidate
            }
        }

        val tracked = repository.loadTrackedGitHubApps()
        tracked.forEach { entry ->
            val app = byPkg[entry.packageName] ?: return@forEach
            val body = httpGet(OpenSourceUpdaterParser.githubLatestReleaseUrl(entry.repoFullName)) ?: return@forEach
            val candidate = OpenSourceUpdaterParser.parseGithubLatestRelease(app, entry.repoFullName, body)
                ?: return@forEach
            resultsByPkg[app.packageName] = candidate
        }

        val fdroidTargets = installed
            .filter { it.packageName !in resultsByPkg }
            .take(maxFdroidProbes)
        fdroidTargets.forEachIndexed { idx, app ->
            currentCoroutineContext().ensureActive()
            onProgress(idx + 1, fdroidTargets.size, app.appName)
            val body = httpGet(OpenSourceUpdaterParser.fdroidPackageUrl(app.packageName)) ?: return@forEachIndexed
            val candidate = OpenSourceUpdaterParser.parseFdroidPackageResponse(app, body) ?: return@forEachIndexed
            resultsByPkg[app.packageName] = candidate
        }

        resultsByPkg.values
            .sortedWith(compareByDescending<AppUpdateCandidate> { it.isUpdateAvailable }.thenBy { it.appName.lowercase() })
    }

    suspend fun fetchAwesomeShizukuRepos(): List<String> = withContext(Dispatchers.IO) {
        val markdown = httpGet(OpenSourceUpdaterParser.AWESOME_SHIZUKU_README_URL) ?: return@withContext emptyList()
        OpenSourceUpdaterParser.extractGithubReposFromMarkdown(markdown)
    }

    private fun checkCuratedFeed(
        installed: Map<String, InstalledAppInfo>,
        releasesUrl: String,
        statusUrl: String,
        source: UpdateSourceKind
    ): List<AppUpdateCandidate> {
        val releasesJson = httpGet(releasesUrl) ?: return emptyList()
        val statusJson = httpGet(statusUrl)
        val statusByRepo = mutableMapOf<String, String>()
        if (statusJson != null) {
            runCatching {
                val arr = JSONArray(statusJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val repo = obj.optString("repo").trim().lowercase()
                    val latest = obj.optString("latest_version").trim()
                    if (repo.isNotEmpty() && latest.isNotEmpty()) statusByRepo[repo] = latest
                }
            }
        }
        val hits = mutableListOf<AppUpdateCandidate>()
        runCatching {
            val trimmed = releasesJson.trim()
            val entries = if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                List(arr.length()) { i -> arr.optJSONObject(i) }.filterNotNull()
            } else {
                val rootObj = JSONObject(trimmed)
                rootObj.optJSONArray("apps")?.let { arr ->
                    List(arr.length()) { i -> arr.optJSONObject(i) }.filterNotNull()
                } ?: buildList {
                    val keys = rootObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        rootObj.optJSONObject(key)?.let { add(it) }
                    }
                }
            }
            for (obj in entries) {
                val pkg = obj.optString("package_name").trim().ifBlank { obj.optString("packageName").trim() }
                if (pkg.isEmpty()) continue
                val app = installed[pkg] ?: continue
                val sourceRepo = obj.optString("source_repo").trim()
                val version = obj.optString("source_tag").trim()
                    .ifBlank { statusByRepo[sourceRepo.lowercase()].orEmpty() }
                if (version.isEmpty()) continue
                val downloadUrl = obj.optString("download_url").trim().takeIf { it.isNotBlank() }
                val releaseUrl = obj.optString("release_url").trim().takeIf { it.isNotBlank() }
                    ?: sourceRepo.takeIf { it.isNotBlank() }?.let { "https://github.com/$it/releases" }
                val isUpdate = OpenSourceUpdaterParser.isNewerVersion(app.versionName, app.versionCode, version)
                hits += AppUpdateCandidate(
                    packageName = pkg,
                    appName = app.appName,
                    currentVersionName = app.versionName,
                    currentVersionCode = app.versionCode,
                    latestVersionName = version.removePrefix("v").removePrefix("V"),
                    latestVersionCode = null,
                    downloadUrl = downloadUrl,
                    releasePageUrl = releaseUrl,
                    source = source,
                    isUpdateAvailable = isUpdate
                )
            }
        }
        return hits
    }

    private fun httpGet(urlString: String): String? {
        return runCatching {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 10_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "OmniShizuku-Updater/1.0")
                setRequestProperty("Accept", "application/json, text/plain;q=0.9")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
