package moe.shizuku.manager.module.update

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.module.ModuleSettings
import moe.shizuku.manager.module.catalog.TokenStore
import moe.shizuku.manager.module.discovery.RateLimitTracker
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

@Serializable
data class SheveryAppUpdateResult(
    val hasUpdate: Boolean,
    val currentVersion: String,
    val latestVersion: String?,
    val releaseTitle: String?,
    val releaseNotes: String?,
    val downloadUrl: String?,
    val htmlUrl: String?,
    val isPreRelease: Boolean,
    val publishedAt: String?,
    val error: String? = null
)

class SheveryUpdateChecker private constructor() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val rateLimit = RateLimitTracker()

    suspend fun checkAppUpdate(
        context: Context,
        forceChannel: ModuleSettings.AppUpdateChannel? = null
    ): SheveryAppUpdateResult = withContext(Dispatchers.IO) {
        val currentVersion = BuildConfig.VERSION_NAME
        val channel = forceChannel ?: ModuleSettings.getAppUpdateChannel()
        val githubPat = TokenStore.getToken(context)

        try {
            val url = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=30"
            val request = buildGitHubRequest(url, githubPat)
            val response = client.newCall(request).execute()

            response.use { resp ->
                rateLimit.update(resp.headers)
                if (!resp.isSuccessful) {
                    return@withContext SheveryAppUpdateResult(
                        hasUpdate = false,
                        currentVersion = currentVersion,
                        latestVersion = null,
                        releaseTitle = null,
                        releaseNotes = null,
                        downloadUrl = null,
                        htmlUrl = null,
                        isPreRelease = false,
                        publishedAt = null,
                        error = "HTTP ${resp.code}: ${resp.message}"
                    )
                }

                val body = resp.body?.string() ?: return@withContext SheveryAppUpdateResult(
                    hasUpdate = false,
                    currentVersion = currentVersion,
                    latestVersion = null,
                    releaseTitle = null,
                    releaseNotes = null,
                    downloadUrl = null,
                    htmlUrl = null,
                    isPreRelease = false,
                    publishedAt = null,
                    error = "Empty response"
                )

                val releases = json.decodeFromString<List<GitHubRelease>>(body)
                // GitHub orders /releases by created_at, not published_at, so a
                // release drafted early but published late (e.g. r37: drafted
                // Aug 21, published Sep 13) lands below older stables and is
                // skipped by firstOrNull. Pick the newest by published_at instead.
                val targetComparator = compareBy<GitHubRelease>(
                    { extractRevisionNumber(it.tagName) ?: -1 },
                    { it.publishedAt ?: "" }
                )
                val targetRelease = when (channel) {
                    ModuleSettings.AppUpdateChannel.STABLE -> releases.filter { !it.prerelease && !it.draft }
                        .maxWithOrNull(targetComparator)
                    ModuleSettings.AppUpdateChannel.BETA_PRE_RELEASE -> releases.filter { !it.draft }
                        .maxWithOrNull(targetComparator)
                } ?: releases.filter { !it.draft }.maxWithOrNull(targetComparator)

                if (targetRelease == null) {
                    return@withContext SheveryAppUpdateResult(
                        hasUpdate = false,
                        currentVersion = currentVersion,
                        latestVersion = null,
                        releaseTitle = null,
                        releaseNotes = null,
                        downloadUrl = null,
                        htmlUrl = null,
                        isPreRelease = false,
                        publishedAt = null
                    )
                }

                val installedAtMs = try {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
                } catch (e: Exception) {
                    Log.w(TAG, "Could not read lastUpdateTime", e)
                    0L
                }
                val hasUpdate = isReleaseNewer(
                    targetRelease.tagName,
                    currentVersion,
                    BuildConfig.VERSION_CODE,
                    targetRelease.publishedAt,
                    installedAtMs
                )
                val apkAssets = targetRelease.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
                val apkAsset = apkAssets.firstOrNull { it.name.contains("universal-release", ignoreCase = true) }
                    ?: apkAssets.firstOrNull { it.name.contains("release", ignoreCase = true) && !it.name.contains("debug", ignoreCase = true) }
                    ?: apkAssets.firstOrNull()
                val downloadUrl = apkAsset?.browserDownloadUrl ?: targetRelease.htmlUrl

                ModuleSettings.setAppLastCheckTime(System.currentTimeMillis())

                SheveryAppUpdateResult(
                    hasUpdate = hasUpdate,
                    currentVersion = currentVersion,
                    latestVersion = targetRelease.tagName,
                    releaseTitle = targetRelease.name ?: targetRelease.tagName,
                    releaseNotes = targetRelease.body,
                    downloadUrl = downloadUrl,
                    htmlUrl = targetRelease.htmlUrl,
                    isPreRelease = targetRelease.prerelease,
                    publishedAt = targetRelease.publishedAt
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check Shevery update", e)
            SheveryAppUpdateResult(
                hasUpdate = false,
                currentVersion = currentVersion,
                latestVersion = null,
                releaseTitle = null,
                releaseNotes = null,
                downloadUrl = null,
                htmlUrl = null,
                isPreRelease = false,
                publishedAt = null,
                error = e.message ?: "Unknown error"
            )
        }
    }

    suspend fun fetchAllReleases(
        context: Context,
        perPage: Int = 30
    ): Result<List<GitHubRelease>> = withContext(Dispatchers.IO) {
        val githubPat = TokenStore.getToken(context)
        try {
            val url = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=${perPage.coerceIn(1, 50)}"
            val request = buildGitHubRequest(url, githubPat)
            client.newCall(request).execute().use { resp ->
                rateLimit.update(resp.headers)
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("GitHub API error: HTTP ${resp.code} ${resp.message}".trim())
                    )
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Empty response from GitHub releases"))
                }
                val releases = json.decodeFromString<List<GitHubRelease>>(body)
                    .filter { !it.draft }
                    .sortedByDescending { parseIsoTimestamp(it.publishedAt) ?: 0L }
                Result.success(releases)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch OmniShizuku releases (${e.javaClass.simpleName})")
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "SheveryUpdateChecker"
        private const val REPO_OWNER = "krishna3163"
        private const val REPO_NAME = "OmniShizuku"
        private const val PUBLISH_BUFFER_MS = 60_000L
        private val ISO_PATTERNS = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )

        @Volatile
        private var instance: SheveryUpdateChecker? = null

        fun getInstance(): SheveryUpdateChecker {
            return instance ?: synchronized(this) {
                instance ?: SheveryUpdateChecker().also { instance = it }
            }
        }

        internal fun isReleaseNewer(
            releaseTag: String,
            currentVersion: String,
            currentVersionCode: Int,
            publishedAt: String? = null,
            installedAtMs: Long = 0L
        ): Boolean {
            val tag = releaseTag.trim()
            val releaseRevision = extractRevisionNumber(tag)
            val cleanRelease = tag.removePrefix("v").removePrefix("Shevery-").substringBefore("-")
            val relParts = cleanRelease.split(".").mapNotNull { it.toIntOrNull() }
            val isPlaceholder = releaseRevision == null && relParts.isEmpty()

            if (!isPlaceholder) {
                val currentRevision = extractRevisionNumber(currentVersion) ?: currentVersionCode
                if (releaseRevision != null) {
                    if (releaseRevision > currentRevision) return true
                    if (releaseRevision < currentRevision) return false
                }

                val cleanCurrent = currentVersion.removePrefix("v").substringBefore(".r").substringBefore("-")
                val curParts = cleanCurrent.split(".").mapNotNull { it.toIntOrNull() }

                for (i in 0 until maxOf(relParts.size, curParts.size)) {
                    val rp = relParts.getOrElse(i) { 0 }
                    val cp = curParts.getOrElse(i) { 0 }
                    if (rp > cp) return true
                    if (rp < cp) return false
                }
            }

            return isPublishedAfterInstall(publishedAt, installedAtMs)
        }

        internal fun isPublishedAfterInstall(publishedAt: String?, installedAtMs: Long): Boolean {
            if (installedAtMs <= 0L) return false
            val publishedMs = parseIsoTimestamp(publishedAt) ?: return false
            return publishedMs > installedAtMs + PUBLISH_BUFFER_MS
        }

        internal fun parseIsoTimestamp(value: String?): Long? {
            if (value.isNullOrBlank()) return null
            for (pattern in ISO_PATTERNS) {
                try {
                    val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                        isLenient = false
                    }
                    return sdf.parse(value)?.time
                } catch (_: Exception) {
                }
            }
            return null
        }

        internal fun extractRevisionNumber(versionString: String): Int? {
            val branchBuildMatch = Regex("(?i)-(?:main|dev|beta|alpha|build|rc)\\.(\\d+)").find(versionString)
            if (branchBuildMatch != null) {
                return branchBuildMatch.groupValues[1].toIntOrNull()
            }
            val rMatch = Regex("(?i)r(\\d+)").find(versionString)
            return rMatch?.groupValues?.get(1)?.toIntOrNull()
        }

        /**
         * True when [releaseTag] (e.g. "r35") is newer than the installed build.
         * Used to suppress stale stored pendings: a banner saved before an update
         * must not keep advertising the old version after a newer build is installed.
         */
        fun isTagNewerThanInstalled(releaseTag: String?): Boolean {
            if (releaseTag.isNullOrBlank()) return false
            return isReleaseNewer(
                releaseTag,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE
            )
        }
    }
}
