// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.module.updater

import org.json.JSONArray
import org.json.JSONObject

enum class UpdateSourceKind(val label: String) {
    SHIZUKU_STORE("Shizuku Store"),
    ROOT_STORE("Root Store"),
    SHIZUSTORE_WEB("ShizuStore"),
    FDROID("F-Droid"),
    GITHUB("GitHub")
}

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val isSystemApp: Boolean = false
)

data class TrackedGitHubApp(
    val packageName: String,
    val repoFullName: String,
    val label: String = repoFullName
)

data class AppUpdateCandidate(
    val packageName: String,
    val appName: String,
    val currentVersionName: String,
    val currentVersionCode: Long,
    val latestVersionName: String,
    val latestVersionCode: Long? = null,
    val downloadUrl: String?,
    val releasePageUrl: String?,
    val source: UpdateSourceKind,
    val isUpdateAvailable: Boolean
)

/**
 * Pure, testable helpers for version comparison, F-Droid JSON parsing,
 * GitHub APK asset selection, and awesome-shizuku repository discovery.
 */
object OpenSourceUpdaterParser {

    const val SHIZUKU_FEED_RELEASES_URL =
        "https://raw.githubusercontent.com/krishna3163/best_shizuku_apps_for_android_no_root/main/data/releases.json"
    const val SHIZUKU_FEED_STATUS_URL =
        "https://raw.githubusercontent.com/krishna3163/best_shizuku_apps_for_android_no_root/main/data/apps-status.json"
    const val ROOT_FEED_RELEASES_URL =
        "https://raw.githubusercontent.com/krishna3163/best-root-apps-for-android/main/data/releases.json"
    const val ROOT_FEED_STATUS_URL =
        "https://raw.githubusercontent.com/krishna3163/best-root-apps-for-android/main/data/apps-status.json"
    const val AWESOME_SHIZUKU_README_URL =
        "https://raw.githubusercontent.com/timschneeb/awesome-shizuku/main/README.md"
    const val DEFAULT_SHIZUSTORE_BASE_URL = "https://shizustore.com"

    private val GITHUB_REPO_REGEX =
        Regex("""https?://github\.com/([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)""", RegexOption.IGNORE_CASE)
    private val VERSION_PART_REGEX = Regex("""\d+""")

    fun fdroidPackageUrl(packageName: String): String =
        "https://f-droid.org/api/v1/packages/$packageName"

    fun fdroidApkUrl(packageName: String, versionCode: Long): String =
        "https://f-droid.org/repo/${packageName}_$versionCode.apk"

    fun githubLatestReleaseUrl(repoFullName: String): String =
        "https://api.github.com/repos/$repoFullName/releases/latest"

    /**
     * Returns true when [remoteVersion] is strictly newer than [localVersion].
     * Prefers integer `versionCode` when available; falls back to numeric segment comparison.
     */
    fun isNewerVersion(
        localVersionName: String,
        localVersionCode: Long,
        remoteVersionName: String,
        remoteVersionCode: Long? = null
    ): Boolean {
        if (remoteVersionCode != null && remoteVersionCode > 0L && localVersionCode > 0L) {
            return remoteVersionCode > localVersionCode
        }
        val lClean = localVersionName.trim().removePrefix("v").removePrefix("V")
        val rClean = remoteVersionName.trim().removePrefix("v").removePrefix("V")
        val lBase = lClean.substringBefore('-')
        val rBase = rClean.substringBefore('-')
        val lPre = lClean.substringAfter('-', "").lowercase()
        val rPre = rClean.substringAfter('-', "").lowercase()
        val localParts = VERSION_PART_REGEX.findAll(lBase).mapNotNull { it.value.toLongOrNull() }.toList()
        val remoteParts = VERSION_PART_REGEX.findAll(rBase).mapNotNull { it.value.toLongOrNull() }.toList()
        if (localParts.isEmpty() || remoteParts.isEmpty()) {
            return rClean.isNotEmpty() && lClean != rClean
        }
        val maxLen = maxOf(localParts.size, remoteParts.size)
        for (i in 0 until maxLen) {
            val l = localParts.getOrElse(i) { 0L }
            val r = remoteParts.getOrElse(i) { 0L }
            if (r != l) return r > l
        }
        if (lPre.isNotEmpty() && rPre.isEmpty()) return true
        if (lPre.isEmpty() && rPre.isNotEmpty()) return false
        return rPre > lPre
    }

    /**
     * Parses `https://f-droid.org/api/v1/packages/<pkg>` JSON response.
     */
    fun parseFdroidPackageResponse(installed: InstalledAppInfo, jsonBody: String): AppUpdateCandidate? {
        return runCatching {
            val obj = JSONObject(jsonBody)
            val suggestedCode = obj.optLong("suggestedVersionCode", -1L).takeIf { it > 0L } ?: return null
            val packages = obj.optJSONArray("packages") ?: JSONArray()
            var versionName: String? = null
            for (i in 0 until packages.length()) {
                val pkgObj = packages.optJSONObject(i) ?: continue
                if (pkgObj.optLong("versionCode", -1L) == suggestedCode) {
                    versionName = pkgObj.optString("versionName").takeIf { it.isNotBlank() }
                    break
                }
            }
            val latestName = versionName ?: "build $suggestedCode"
            val isUpdate = isNewerVersion(installed.versionName, installed.versionCode, latestName, suggestedCode)
            AppUpdateCandidate(
                packageName = installed.packageName,
                appName = installed.appName,
                currentVersionName = installed.versionName,
                currentVersionCode = installed.versionCode,
                latestVersionName = latestName,
                latestVersionCode = suggestedCode,
                downloadUrl = fdroidApkUrl(installed.packageName, suggestedCode),
                releasePageUrl = "https://f-droid.org/packages/${installed.packageName}/",
                source = UpdateSourceKind.FDROID,
                isUpdateAvailable = isUpdate
            )
        }.getOrNull()
    }

    /**
     * Parses GitHub `/releases/latest` JSON and picks the best matching `.apk` asset
     * (preferring matching ABI, then universal/arm64, avoiding debug builds).
     */
    fun parseGithubLatestRelease(
        installed: InstalledAppInfo,
        repoFullName: String,
        jsonBody: String,
        preferredAbi: String = "arm64-v8a"
    ): AppUpdateCandidate? {
        return runCatching {
            val obj = JSONObject(jsonBody)
            val tag = obj.optString("tag_name").trim().ifBlank { return null }
            val htmlUrl = obj.optString("html_url").trim().ifBlank { "https://github.com/$repoFullName/releases" }
            val assets = obj.optJSONArray("assets") ?: JSONArray()
            val apkUrl = selectBestApkAsset(assets, preferredAbi)
            val isUpdate = isNewerVersion(installed.versionName, installed.versionCode, tag)
            AppUpdateCandidate(
                packageName = installed.packageName,
                appName = installed.appName,
                currentVersionName = installed.versionName,
                currentVersionCode = installed.versionCode,
                latestVersionName = tag.removePrefix("v").removePrefix("V"),
                latestVersionCode = null,
                downloadUrl = apkUrl,
                releasePageUrl = htmlUrl,
                source = UpdateSourceKind.GITHUB,
                isUpdateAvailable = isUpdate
            )
        }.getOrNull()
    }

    fun selectBestApkAsset(assets: JSONArray, preferredAbi: String = "arm64-v8a"): String? {
        var bestUrl: String? = null
        var bestScore = Int.MIN_VALUE
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").lowercase()
            val url = asset.optString("browser_download_url").takeIf { it.isNotBlank() } ?: continue
            if (!name.endsWith(".apk")) continue
            var score = 10
            if (name.contains("debug")) score -= 20
            if (name.contains("universal") || name.contains("all")) score += 8
            if (preferredAbi.isNotBlank() && name.contains(preferredAbi.lowercase())) score += 12
            if (name.contains("arm64")) score += 6
            if (name.contains("armeabi") || name.contains("x86")) score -= 2
            if (score > bestScore) {
                bestScore = score
                bestUrl = url
            }
        }
        return bestUrl
    }

    /**
     * Extracts unique `owner/repo` pairs from `timschneeb/awesome-shizuku` README markdown.
     */
    fun extractGithubReposFromMarkdown(markdown: String): List<String> {
        return GITHUB_REPO_REGEX.findAll(markdown)
            .map { match ->
                match.groupValues[1]
                    .removeSuffix(".git")
                    .removeSuffix("/")
                    .trimEnd(')', '.', ',')
            }
            .filter { repo ->
                val parts = repo.split('/')
                parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank() &&
                    !parts[1].equals("issues", ignoreCase = true)
            }
            .distinctBy { it.lowercase() }
            .toList()
    }
}
