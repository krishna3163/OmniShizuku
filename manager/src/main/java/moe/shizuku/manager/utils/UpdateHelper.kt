package moe.shizuku.manager.utils

import android.content.Context
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuApplication
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.utils.ApkUtils.*
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object UpdateHelper {
    private val app = ShizukuApplication.application
    private val appContext = ShizukuApplication.appContext

    private val client: OkHttpClient
        get() = SharedHttpClient.instance
    private val json = Json { ignoreUnknownKeys = true }

    data class Version(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val commit: Int = 0,
    ) : Comparable<Version> {
        override fun compareTo(other: Version): Int =
            compareValuesBy(
                this,
                other,
                { it.major },
                { it.minor },
                { it.patch },
                { it.commit },
            )

        override fun toString(): String =
            if (commit == 0)  "$major.$minor.$patch" else "$major.$minor.$patch.r$commit"

        companion object {
            private val VERSION_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
                Regex("""(\d+)\.(\d+)\.(\d+)(?:\.r(\d+))?""")
            }

            fun parse(tag: String): Version? {
                val match = VERSION_REGEX.find(tag) ?: return null
                val (major, minor, patch, commit) = match.destructured
                return Version(
                    major.toInt(),
                    minor.toInt(),
                    patch.toInt(),
                    commit.toIntOrNull() ?: 0
                )
            }
        }
    }

    data class Release(
        val version: Version,
        val filename: String,
        val url: String,
        val digest: String? = null,
        val publishedAt: Long = 0L,
        val rolling: Boolean = false,
    ) {
        val promptKey: String
            get() = if (rolling) "rolling:$publishedAt" else version.toString()
    }

    @Serializable
    data class GitHubRelease(
        val tag_name: String,
        val prerelease: Boolean = false,
        val published_at: String? = null,
        val assets: List<GitHubAsset> = emptyList(),
    )

    @Serializable
    data class GitHubAsset(
        val name: String,
        val browser_download_url: String,
        val digest: String? = null,
    )

    private lateinit var latestRelease: Release
    private var fetchedAt = 0L

    /**
     * The outcome of one check. Keeping the failure separate from "nothing newer" is what
     * lets the UI say why a check did not happen - a rate-limited or offline check used to
     * report "You already have the latest version".
     */
    sealed interface CheckResult {
        data object UpToDate : CheckResult
        data class Available(val release: Release) : CheckResult
        data class Failed(val message: String) : CheckResult
    }

    /** A check that failed for a reason worth showing the user, unlike a plain [Exception]. */
    private class UpdateCheckException(message: String, cause: Throwable? = null) :
        Exception(message, cause)

    private fun showToast(message: CharSequence, long: Boolean = false) =
        Toast
            .makeText(
                appContext,
                message,
                if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
            )
            .show()

    suspend fun checkAndInstallUpdates() {
        when (val result = check()) {
            is CheckResult.Available -> update()
            is CheckResult.UpToDate -> showToast(appContext.getString(R.string.update_latest_installed))
            is CheckResult.Failed -> showToast(result.message, long = true)
        }
    }

    fun isCheckForUpdatesEnabled(): Boolean = ShizukuSettings.getUpdateMode() != ShizukuSettings.UpdateMode.OFF

    /** A background check: it reports through its result, so it never toasts on its own. */
    suspend fun isNewUpdateAvailable(): Boolean {
        val result = check()
        if (result !is CheckResult.Available) return false
        val release = result.release
        val last = ShizukuSettings.getLastPromptedVersion()
        return if (release.rolling) {
            release.publishedAt > (last.removePrefix("rolling:").toLongOrNull() ?: 0L)
        } else {
            val lastPromptedVersion =
                Version.parse(last)
                    ?: Version.parse(getVersionName())
                    ?: return false
            release.version > lastPromptedVersion
        }
    }

    /** A background check as well, used as [update]'s guard; failures are swallowed. */
    suspend fun isUpdateAvailable(): Boolean = check() is CheckResult.Available

    private fun installedBuildTime(): Long =
        try {
            appContext.packageManager
                .getPackageInfo(appContext.packageName, 0)
                .lastUpdateTime
        } catch (_: Exception) {
            0L
        }

    /**
     * Asks GitHub for the newest release and compares it with the running version. Every
     * failure is turned into a message instead of an exception so callers can tell a real
     * "up to date" apart from a check that never happened.
     */
    private suspend fun check(): CheckResult =
        try {
            val current = Version.parse(getVersionName())
            val latest = fetchLatestRelease()
            val newer = when {
                latest.rolling -> latest.publishedAt > installedBuildTime() + 60_000L
                current == null -> false
                else -> latest.version > current
            }
            if (newer) CheckResult.Available(latest) else CheckResult.UpToDate
        } catch (e: UpdateCheckException) {
            CheckResult.Failed(e.message ?: appContext.getString(R.string.update_check_failed))
        } catch (e: Exception) {
            CheckResult.Failed(appContext.getString(R.string.update_check_failed))
        }

    fun updateLastPromptedVersion() = ShizukuSettings.setLastPromptedVersion(latestRelease.promptKey)

    /**
     * Forgets that this version has been offered, so the next check offers it again.
     *
     * The prompt is recorded the moment it is shown - that is what keeps it from nagging - and a
     * failed attempt must not spend that record. Refusing the install (no permission to install
     * unknown apps is the usual one) left the version marked as dealt with, and the update never
     * came back: the card was gone for good and reinstalling the app was the only way to see it
     * again. Any failure on the way to an install now hands the offer back.
     */
    fun clearPromptedVersion() {
        // Said out loud because the symptom it answers is "the update disappeared" and nothing else
        // on the phone would show why it is back.
        Diag.info(
            "UpdateHelper",
            "the update offer was handed back after an attempt that did not install"
        )
        ShizukuSettings.setLastPromptedVersion("")
    }

    suspend fun update() {
        if (!::latestRelease.isInitialized && !isUpdateAvailable()) return

        Toast
            .makeText(
                appContext,
                appContext.getString(R.string.update_downloading),
                Toast.LENGTH_SHORT,
            ).show()

        val apk =
            latestRelease.download()?.run {
                val pm = appContext.packageManager
                val apkPackageName = pm.getPackageArchiveInfo(
                    this.path, 0
                )?.packageName
                if (app.packageName != apkPackageName) {
                    try {
                        android.util.Log.d("UpdateHelper", "Changing package name from $apkPackageName to ${app.packageName}")

                        // The name this copy is listed under goes with it: rebuilding the copy
                        // rebuilds the label too, and an update that quietly put this app's name
                        // back would undo what the user chose when they hid.
                        changePackageName(
                            app.packageName,
                            displayName = displayNameToKeep(
                                currentLabel = app.applicationInfo.loadLabel(pm).toString(),
                                appName = appContext.getString(R.string.app_name)
                            )
                        )
                    } catch (e: Exception) {
                        Toast
                            .makeText(
                                appContext,
                                appContext.getString(R.string.update_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        clearPromptedVersion()
                        return@update
                    }
                } else {
                    this
                }
            }
        if (apk == null) {
            Toast
                .makeText(
                    appContext,
                    appContext.getString(R.string.update_download_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            clearPromptedVersion()
            return
        }

        appContext.installPackage(apk) { isSuccess, _ ->
            val toastMsg =
                if (isSuccess) appContext.getString(R.string.update_success)
                else appContext.getString(R.string.update_failed)
            Toast.makeText(appContext, toastMsg, Toast.LENGTH_SHORT).show()
            // The card that offered this update is gone from the home screen either way, and on a
            // refusal the offer has to come back: see [clearPromptedVersion].
            if (!isSuccess) clearPromptedVersion()
        }
    }

    /**
     * How long a successful response is reused for. The home screen asks on every visit and
     * GitHub allows 60 unauthenticated requests an hour per address, so without this a
     * handful of tab switches is enough to earn a rate limit.
     */
    private const val CACHE_TTL_MS = 5 * 60 * 1000L

    private suspend fun fetchLatestRelease(useCache: Boolean = true): Release =
        withContext(Dispatchers.IO) {
            if (useCache && ::latestRelease.isInitialized &&
                System.currentTimeMillis() - fetchedAt < CACHE_TTL_MS
            ) {
                return@withContext latestRelease
            }

            try {
                requestLatestRelease().also {
                    latestRelease = it
                    fetchedAt = System.currentTimeMillis()
                }
            } catch (e: UpdateCheckException) {
                throw e
            } catch (e: IOException) {
                // No network, DNS failure, TLS trouble: the check never reached GitHub.
                throw UpdateCheckException(appContext.getString(R.string.update_check_offline), e)
            }
        }

    private fun parseIsoTime(value: String?): Long {
        if (value.isNullOrBlank()) return 0L
        for (pattern in arrayOf("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'")) {
            try {
                return SimpleDateFormat(pattern, Locale.US)
                    .apply { timeZone = TimeZone.getTimeZone("UTC"); isLenient = false }
                    .parse(value)?.time ?: 0L
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    private fun requestLatestRelease(): Release {
        val url = "https://api.github.com/repos/krishna3163/OmniShizuku/releases"
        val request =
            Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()

            if (!response.isSuccessful) {
                // An exhausted rate limit comes back as 403 (or 429) with a JSON object
                // describing the limit rather than the release list, so the body cannot be
                // decoded as one. Say so instead of reporting a generic failure.
                if (response.code == 403 || response.code == 429) {
                    throw UpdateCheckException(rateLimitMessage(response))
                }
                throw UpdateCheckException(
                    appContext.getString(R.string.update_check_http_error, response.code)
                )
            }

            val releases =
                try {
                    json.decodeFromString<List<GitHubRelease>>(body)
                } catch (e: SerializationException) {
                    throw UpdateCheckException(
                        appContext.getString(R.string.update_check_failed), e
                    )
                }

            val filtered =
                if (ShizukuSettings.getUpdateMode() == ShizukuSettings.UpdateMode.BETA) {
                    releases
                } else {
                    releases.filter { !it.prerelease }
                }

            val candidates = filtered
                .mapNotNull { release ->
                    val parsed = Version.parse(release.tag_name)
                    val rolling = parsed == null
                    val version = parsed
                        ?: Version.parse(BuildConfig.VERSION_NAME)
                        ?: Version(0, 0, 0)
                    val asset =
                        release.assets.firstOrNull {
                            it.name.endsWith(".apk") && !it.name.endsWith("-debug.apk")
                        } ?: release.assets.firstOrNull { it.name.endsWith(".apk") }
                            ?: return@mapNotNull null

                    Release(
                        version = version,
                        filename = asset.name,
                        url = asset.browser_download_url,
                        digest = asset.digest,
                        publishedAt = parseIsoTime(release.published_at),
                        rolling = rolling
                    )
                }

            return candidates.maxWithOrNull(
                compareBy<Release> { it.publishedAt }
                    .thenBy { if (it.rolling) 0 else 1 }
                    .thenBy { it.version }
            ) ?: throw UpdateCheckException(
                appContext.getString(R.string.update_check_no_release)
            )
        }
    }

    private fun rateLimitMessage(response: Response): String {
        val reset = response.header("X-RateLimit-Reset")?.toLongOrNull()
        if (reset != null) {
            val minutes = ((reset * 1000 - System.currentTimeMillis()) / 60_000L)
            if (minutes in 1L..120L) {
                return appContext.getString(R.string.update_check_rate_limited_minutes, minutes)
            }
        }
        return appContext.getString(R.string.update_check_rate_limited)
    }

    private suspend fun Release.download(): File =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url).build()
            val apkFile = File(appContext.cacheDir, filename)

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Download of $filename failed: HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Download of $filename returned an empty body")
                apkFile.outputStream().use { out ->
                    body.byteStream().use { it.copyTo(out) }
                }
            }

            digest?.trim()?.takeIf { it.isNotEmpty() }?.let { expected ->
                val downloadedDigest = "sha256:" + apkFile.sha256()
                if (!downloadedDigest.equals(expected, ignoreCase = true)) {
                    apkFile.delete()
                    throw SecurityException("Digest of downloaded file does not match the one reported by GitHub")
                }
            }

            apkFile
        }

    fun File.sha256(): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                md.update(buffer, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

}
