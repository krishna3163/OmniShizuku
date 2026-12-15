package moe.shizuku.manager.dolphy

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import moe.shizuku.manager.module.ModuleCatalog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

enum class ReleaseChannel(val label: String) {
    ALL("All"),
    LATEST("Latest"),
    STABLE("Stable"),
    BETA("Beta"),
    PRE_RELEASE("Pre-release"),
    DEV("Dev")
}

data class DolphyCatalogPlugin(
    val id: String,
    val name: String,
    val description: String,
    val downloadUrl: String,
    val category: String,
    val author: String = "Dolphy Community",
    val version: String = "1.0.0",
    val updatedAt: String = "",
    val postUrl: String = "",
    val sizeBytes: Long? = null,
    val channel: ReleaseChannel = ReleaseChannel.STABLE
)

data class DolphyCatalogResult(
    val plugins: List<DolphyCatalogPlugin>,
    val fromCache: Boolean = false,
    val warningMessage: String? = null,
    val channelReleases: List<DolphyChannelBuild> = emptyList()
)

data class DolphyChannelBuild(
    val tag: String,
    val name: String,
    val channel: ReleaseChannel,
    val prerelease: Boolean,
    val publishedAt: String,
    val apkUrl: String?,
    val apkSizeBytes: Long?,
    val apkSha256: String?,
    val releaseNotes: String
)

data class DolphyCompanionStatus(
    val installed: Boolean,
    val versionName: String?,
    val versionCode: Long?,
    val packageName: String = DOLPHY_COMPANION_PACKAGE,
    val apkDownloadUrl: String = DOLPHY_COMPANION_APK_URL,
    val expectedSha256: String = DOLPHY_COMPANION_SHA256,
    val permissions: List<String> = emptyList(),
    val minSdk: Int = 26,
    val targetSdk: Int? = null,
    val canLaunch: Boolean = false
)

data class IrRemoteButton(
    val name: String,
    val frequencyHz: Int,
    val pattern: IntArray
)

data class IrRemotePack(
    val name: String,
    val category: String,
    val buttons: List<IrRemoteButton>,
    val sourceFile: File? = null
)

const val DOLPHY_COMPANION_PACKAGE = "com.krishna.omnishizuku.plugin.dolphy"
const val DOLPHY_COMPANION_APK_URL =
    "https://github.com/krishna3163/OmniShizuku-Labs/releases/download/companion-v1.0.0/com.krishna.omnishizuku.plugin.dolphy.apk"
const val DOLPHY_COMPANION_SHA256 =
    "27fbca56a130700667964554b3dbe50534106aae500537d85e01b0ed4b6a2f4a"

/**
 * Reliable Dolphy catalog, release channel, and companion APK manager.
 *
 * Uses raw CDN endpoints (`raw.githubusercontent.com`) for `dolphy-plugins-v1`
 * `index.json` first so browsing never exhausts GitHub's 60 req/hr unauthenticated
 * REST quota (HTTP 403), with disk caching, retry backoff, and optional REST
 * release discovery for Stable / Pre-release / Beta / Dev builds.
 */
object DolphyPluginsRepository {

    const val DOLPHY_RAW_INDEX_URL =
        "https://raw.githubusercontent.com/krishna3163/Dolphy-app-Plugins/HEAD/index.json"
    private const val DOLPHY_MAIN_INDEX_URL =
        "https://raw.githubusercontent.com/krishna3163/Dolphy-app-Plugins/main/index.json"
    private const val DOLPHY_PLUGINS_REPO_API =
        "https://api.github.com/repos/krishna3163/Dolphy-app-Plugins/contents"
    private const val COMPANION_RELEASES_API =
        "https://api.github.com/repos/krishna3163/OmniShizuku-Labs/releases"
    private const val FLIPPER_IRDB_SAMPLE_BASE =
        "https://raw.githubusercontent.com/logickoder/Flipper-IRDB/main"
    private const val CACHE_FILE = "dolphy_catalog_cache.json"
    private const val RELEASES_CACHE_FILE = "dolphy_releases_cache.json"

    fun packsRoot(context: Context): File =
        File(context.filesDir, "dolphy/plugins").apply { mkdirs() }

    fun irdbRoot(context: Context): File =
        File(context.filesDir, "dolphy/irdb").apply { mkdirs() }

    fun builtInQuickIrPack(): IrRemotePack = IrRemotePack(
        name = "Universal TV Quick Keys",
        category = "NEC Standard",
        buttons = listOf(
            IrRemoteButton("Power Toggle", 38000, necPattern(0x20DF, 0x10EF)),
            IrRemoteButton("Mute", 38000, necPattern(0x20DF, 0x906F)),
            IrRemoteButton("Volume +", 38000, necPattern(0x20DF, 0x40BF)),
            IrRemoteButton("Volume -", 38000, necPattern(0x20DF, 0xC03F)),
            IrRemoteButton("Input / Source", 38000, necPattern(0x20DF, 0xD02F))
        )
    )

    private fun necPattern(address: Int, command: Int): IntArray {
        val out = ArrayList<Int>(68)
        out.add(9000); out.add(4500)
        val frame = ((address and 0xFFFF) shl 16) or (command and 0xFFFF)
        for (bit in 31 downTo 0) {
            out.add(560)
            out.add(if (((frame ushr bit) and 1) == 1) 1690 else 560)
        }
        out.add(560)
        return out.toIntArray()
    }

    fun companionStatus(context: Context): DolphyCompanionStatus {
        val pm = context.packageManager
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    DOLPHY_COMPANION_PACKAGE,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(DOLPHY_COMPANION_PACKAGE, PackageManager.GET_PERMISSIONS)
            }
        }.getOrNull()

        if (pkgInfo == null) {
            return DolphyCompanionStatus(
                installed = false,
                versionName = null,
                versionCode = null
            )
        }
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }
        val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
        val ai = pkgInfo.applicationInfo
        val launchIntent = pm.getLaunchIntentForPackage(DOLPHY_COMPANION_PACKAGE)
        return DolphyCompanionStatus(
            installed = true,
            versionName = pkgInfo.versionName ?: "1.0.0",
            versionCode = code,
            permissions = perms,
            minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) ai?.minSdkVersion ?: 26 else 26,
            targetSdk = ai?.targetSdkVersion,
            canLaunch = launchIntent != null
        )
    }

    suspend fun fetchCatalogWithCache(
        context: Context? = null,
        forceRefresh: Boolean = false
    ): Result<DolphyCatalogResult> = withContext(Dispatchers.IO) {
        val cacheFile = context?.let { File(it.cacheDir, CACHE_FILE) }
        val channelBuilds = fetchCompanionChannels(context, forceRefresh).getOrDefault(emptyList())

        // Try raw CDN index.json endpoints first (immune to GitHub REST 403 rate limits).
        val urls = listOf(DOLPHY_RAW_INDEX_URL, DOLPHY_MAIN_INDEX_URL, DOLPHY_PLUGINS_REPO_API)
        var lastError: Throwable? = null
        for (url in urls) {
            val response = fetchTextWithRetry(
                url = url,
                isGitHubApi = url.contains("api.github.com")
            )
            if (response.isSuccess) {
                val raw = response.getOrThrow()
                val parsed = runCatching {
                    if (url.contains("api.github.com")) {
                        parseGitHubContentsJson(raw)
                    } else {
                        parseDolphyIndexJson(raw)
                    }
                }
                if (parsed.isSuccess && parsed.getOrThrow().isNotEmpty()) {
                    if (cacheFile != null && !url.contains("api.github.com")) {
                        runCatching { cacheFile.writeText(raw, Charsets.UTF_8) }
                    }
                    return@withContext Result.success(
                        DolphyCatalogResult(
                            plugins = parsed.getOrThrow(),
                            fromCache = false,
                            channelReleases = channelBuilds
                        )
                    )
                } else {
                    lastError = parsed.exceptionOrNull() ?: IllegalStateException("Empty catalog from $url")
                }
            } else {
                lastError = response.exceptionOrNull()
            }
        }

        // Offline / rate-limit fallback: serve cached index.json with clear warning.
        if (cacheFile != null && cacheFile.isFile) {
            val cached = runCatching {
                parseDolphyIndexJson(cacheFile.readText(Charsets.UTF_8))
            }.getOrNull().orEmpty()
            if (cached.isNotEmpty()) {
                return@withContext Result.success(
                    DolphyCatalogResult(
                        plugins = cached,
                        fromCache = true,
                        warningMessage = "Showing offline cached catalog (${formatCatalogError(lastError)})",
                        channelReleases = channelBuilds
                    )
                )
            }
        }

        Result.failure(
            IOException(formatCatalogError(lastError), lastError)
        )
    }

    suspend fun fetchRemotePluginCatalog(): Result<List<DolphyCatalogPlugin>> =
        fetchCatalogWithCache(context = null, forceRefresh = true).map { it.plugins }

    suspend fun fetchCompanionChannels(
        context: Context? = null,
        forceRefresh: Boolean = false
    ): Result<List<DolphyChannelBuild>> = withContext(Dispatchers.IO) {
        val cacheFile = context?.let { File(it.cacheDir, RELEASES_CACHE_FILE) }
        if (!forceRefresh && cacheFile != null && cacheFile.isFile &&
            (System.currentTimeMillis() - cacheFile.lastModified()) < 15 * 60_000L
        ) {
            val cached = runCatching { parseCompanionReleasesJson(cacheFile.readText(Charsets.UTF_8)) }
            if (cached.isSuccess && cached.getOrThrow().isNotEmpty()) {
                return@withContext cached
            }
        }
        val res = fetchTextWithRetry(url = COMPANION_RELEASES_API, isGitHubApi = true)
        if (res.isSuccess) {
            val raw = res.getOrThrow()
            val builds = parseCompanionReleasesJson(raw)
            if (builds.isNotEmpty() && cacheFile != null) {
                runCatching { cacheFile.writeText(raw, Charsets.UTF_8) }
            }
            if (builds.isNotEmpty()) return@withContext Result.success(builds)
        }
        if (cacheFile != null && cacheFile.isFile) {
            val cached = runCatching { parseCompanionReleasesJson(cacheFile.readText(Charsets.UTF_8)) }
            if (cached.isSuccess && cached.getOrThrow().isNotEmpty()) {
                return@withContext cached
            }
        }
        // Fallback known verified companion release so installs still work even if REST API is rate-limited.
        Result.success(
            listOf(
                DolphyChannelBuild(
                    tag = "companion-v1.0.0",
                    name = "OmniShizuku Companion Plugins v1.0.0",
                    channel = ReleaseChannel.LATEST,
                    prerelease = false,
                    publishedAt = "2026-12-13",
                    apkUrl = DOLPHY_COMPANION_APK_URL,
                    apkSizeBytes = 95_268_173L,
                    apkSha256 = DOLPHY_COMPANION_SHA256,
                    releaseNotes = "Signed standalone Dolphy Hardware Lab companion APK (IR, BLE, NFC, Flipper assets)."
                )
            )
        )
    }

    internal fun parseDolphyIndexJson(raw: String): List<DolphyCatalogPlugin> {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            return parseGitHubContentsJson(trimmed)
        }
        val root = JSONObject(trimmed)
        val arr = root.optJSONArray("plugins") ?: return emptyList()
        val result = ArrayList<DolphyCatalogPlugin>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            if (name.isBlank()) continue
            val filePath = obj.optString("file").trim()
            val rawDownload = obj.optString("download_url").trim().ifBlank {
                if (filePath.isNotBlank()) "https://raw.githubusercontent.com/krishna3163/Dolphy-app-Plugins/main/$filePath"
                else ""
            }.replace("unvoiddd/Dolphy-app-Plugins", "krishna3163/Dolphy-app-Plugins")

            val descObj = obj.optJSONObject("description")
            val desc = descObj?.optString("en")?.takeIf { it.isNotBlank() }
                ?: descObj?.optString("ru")?.takeIf { it.isNotBlank() }
                ?: obj.optString("description").trim().ifBlank { "Dolphy plugin script" }

            val version = obj.optString("version", "1.0.0").trim().ifBlank { "1.0.0" }
            val channel = classifyChannel(version = version, tag = filePath)
            val ext = filePath.substringAfterLast('.', "dolphyplugin").uppercase()

            result.add(
                DolphyCatalogPlugin(
                    id = obj.opt("id")?.toString()?.ifBlank { filePath.ifBlank { name } } ?: name,
                    name = name,
                    description = desc,
                    downloadUrl = rawDownload,
                    category = ext,
                    author = obj.optString("author", "Dolphy Community").trim().ifBlank { "Dolphy Community" },
                    version = version,
                    updatedAt = obj.optString("updated_at").trim(),
                    postUrl = obj.optString("post_url").trim(),
                    channel = channel
                )
            )
        }
        return result
    }

    internal fun parseGitHubContentsJson(raw: String): List<DolphyCatalogPlugin> {
        val arr = JSONArray(raw)
        val result = ArrayList<DolphyCatalogPlugin>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val name = obj.optString("name")
            if (name.startsWith(".") || name.equals("README.md", true) || name.equals("LICENSE", true)) {
                continue
            }
            val category = obj.optString("type", "file")
            if (category == "dir") continue
            val downloadUrl = obj.optString("download_url")
            val htmlUrl = obj.optString("html_url")
            result.add(
                DolphyCatalogPlugin(
                    id = name,
                    name = name.removeSuffix(".json").removeSuffix(".js").removeSuffix(".zip"),
                    description = "Downloadable Dolphy plugin ($name)",
                    downloadUrl = downloadUrl.ifBlank { htmlUrl },
                    category = category.uppercase()
                )
            )
        }
        return result
    }

    internal fun parseCompanionReleasesJson(raw: String): List<DolphyChannelBuild> {
        val arr = JSONArray(raw)
        val out = ArrayList<DolphyChannelBuild>()
        for (i in 0 until arr.length()) {
            val rel = arr.optJSONObject(i) ?: continue
            val tag = rel.optString("tag_name").trim()
            val name = rel.optString("name").trim().ifBlank { tag }
            val prerelease = rel.optBoolean("prerelease", false)
            val body = rel.optString("body").trim()
            val publishedAt = rel.optString("published_at").take(10)
            val assets = rel.optJSONArray("assets")
            var dolphyAssetUrl: String? = null
            var dolphyAssetSize: Long? = null
            var dolphySha: String? = null
            if (assets != null) {
                for (j in 0 until assets.length()) {
                    val asset = assets.optJSONObject(j) ?: continue
                    val assetName = asset.optString("name")
                    if (assetName.contains("dolphy", ignoreCase = true) && assetName.endsWith(".apk", true)) {
                        dolphyAssetUrl = asset.optString("browser_download_url")
                        dolphyAssetSize = asset.optLong("size", 0L).takeIf { it > 0L }
                        val digest = asset.optString("digest")
                        if (digest.startsWith("sha256:")) {
                            dolphySha = digest.removePrefix("sha256:")
                        }
                        break
                    }
                }
            }
            if (dolphyAssetUrl.isNullOrBlank()) continue
            val ch = classifyChannel(version = tag, tag = name, prerelease = prerelease)
            out.add(
                DolphyChannelBuild(
                    tag = tag,
                    name = name,
                    channel = if (i == 0 && !prerelease) ReleaseChannel.LATEST else ch,
                    prerelease = prerelease,
                    publishedAt = publishedAt,
                    apkUrl = dolphyAssetUrl,
                    apkSizeBytes = dolphySha?.let { dolphyAssetSize } ?: dolphyAssetSize,
                    apkSha256 = dolphySha,
                    releaseNotes = body.ifBlank { "Standalone Dolphy companion APK release ($tag)." }
                )
            )
        }
        return out
    }

    internal fun classifyChannel(
        version: String,
        tag: String = "",
        prerelease: Boolean = false
    ): ReleaseChannel {
        val lower = "$version $tag".lowercase()
        return when {
            Regex("""(^|[^a-z])(dev|nightly|snapshot)([^a-z]|$)""").containsMatchIn(lower) -> ReleaseChannel.DEV
            Regex("""(^|[^a-z])beta([0-9]|[^a-z]|$)""").containsMatchIn(lower) -> ReleaseChannel.BETA
            prerelease || Regex("""(^|[^a-z])(alpha|rc|pre|prerelease)([0-9]|[^a-z]|$)""").containsMatchIn(lower) ->
                ReleaseChannel.PRE_RELEASE
            else -> ReleaseChannel.STABLE
        }
    }

    internal fun formatCatalogError(err: Throwable?): String {
        val msg = err?.message.orEmpty()
        return when {
            "403" in msg -> "GitHub API rate limit (HTTP 403). Use cached/raw index or retry in a few minutes."
            "404" in msg -> "Catalog resource not found (HTTP 404)."
            "UnknownHost" in msg || "Connect" in msg || "timeout" in msg.lowercase() ->
                "Network unreachable or timed out. Check connection and retry."
            msg.isNotBlank() -> msg
            else -> "Unable to load Dolphy catalog."
        }
    }

    private suspend fun fetchTextWithRetry(
        url: String,
        isGitHubApi: Boolean = false,
        maxAttempts: Int = 2
    ): Result<String> {
        var lastErr: Throwable? = null
        repeat(maxAttempts) { attempt ->
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    setRequestProperty("User-Agent", "OmniShizuku-Manager")
                    if (isGitHubApi) {
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    } else {
                        setRequestProperty("Accept", "application/json, text/plain, */*")
                    }
                }
                val code = conn.responseCode
                val remaining = conn.getHeaderField("X-RateLimit-Remaining")
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code in 200..299 && body.isNotBlank()) {
                    return Result.success(body)
                }
                if (code == 403) {
                    val hint = if (remaining == "0") "GitHub API rate limit reached (HTTP 403)" else "HTTP 403"
                    return Result.failure(IOException(hint))
                }
                lastErr = IOException("HTTP $code")
            } catch (t: Throwable) {
                lastErr = t
            }
            if (attempt + 1 < maxAttempts) delay(600L)
        }
        return Result.failure(lastErr ?: IOException("Request failed"))
    }

    suspend fun downloadFileToDir(
        url: String,
        targetDir: File,
        fileName: String,
        expectedSha256: String? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "OmniShizuku-Manager")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    error("HTTP $code")
                }
                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: -1L
                val partFile = File(targetDir, "$safeName.part")
                val dest = File(targetDir, safeName)
                val digest = if (!expectedSha256.isNullOrBlank()) MessageDigest.getInstance("SHA-256") else null
                var downloaded = 0L
                var lastPct = -1
                var lastEmitMs = 0L
                val buf = ByteArray(16 * 1024)
                conn.inputStream.use { input ->
                    partFile.outputStream().use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            digest?.update(buf, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val fraction = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                val pct = (fraction * 100f).toInt()
                                val now = System.currentTimeMillis()
                                if (pct != lastPct && (now - lastEmitMs >= 100L || pct >= 100)) {
                                    lastPct = pct
                                    lastEmitMs = now
                                    onProgress(fraction)
                                }
                            }
                        }
                    }
                }
                conn.disconnect()
                if (digest != null && !expectedSha256.isNullOrBlank()) {
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actual.equals(expectedSha256, ignoreCase = true)) {
                        partFile.delete()
                        error("SHA-256 verification failed ($actual != $expectedSha256)")
                    }
                }
                if (dest.exists()) dest.delete()
                check(partFile.renameTo(dest)) { "Unable to finalize downloaded file" }
                onProgress(1f)
                dest
            }
        }

    fun listInstalledPacks(context: Context): List<File> =
        (packsRoot(context).listFiles().orEmpty().toList() +
            irdbRoot(context).listFiles().orEmpty().toList())
            .filter { it.isFile && !it.name.endsWith(".part") }
            .sortedBy { it.name.lowercase() }

    fun parseFlipperIrFile(file: File): IrRemotePack? {
        val text = runCatching { file.readText() }.getOrNull() ?: return null
        val blocks = text.split("#")
        val buttons = mutableListOf<IrRemoteButton>()
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }
            val name = lines.firstOrNull { it.startsWith("name:") }?.substringAfter("name:")?.trim() ?: continue
            val freq = lines.firstOrNull { it.startsWith("frequency:") }?.substringAfter("frequency:")?.trim()?.toIntOrNull()
                ?: 38000
            val dataLine = lines.firstOrNull { it.startsWith("data:") }?.substringAfter("data:")?.trim()
            if (!dataLine.isNullOrBlank()) {
                val timings = dataLine.split(Regex("\\s+")).mapNotNull { it.toIntOrNull() }.toIntArray()
                if (timings.isNotEmpty()) {
                    buttons.add(IrRemoteButton(name, freq, timings))
                }
            } else {
                val proto = lines.firstOrNull { it.startsWith("protocol:") }?.substringAfter("protocol:")?.trim()
                val addr = lines.firstOrNull { it.startsWith("address:") }?.substringAfter("address:")?.trim()
                val cmd = lines.firstOrNull { it.startsWith("command:") }?.substringAfter("command:")?.trim()
                if (!proto.isNullOrBlank() && !addr.isNullOrBlank() && !cmd.isNullOrBlank()) {
                    moe.shizuku.manager.dolphy.ir.IrBackend.encodeFlipperParsed(proto, addr, cmd)?.let { (f, t) ->
                        buttons.add(IrRemoteButton(name, f, t))
                    }
                }
            }
        }
        return if (buttons.isEmpty()) null else IrRemotePack(file.nameWithoutExtension, "Flipper .ir", buttons, file)
    }

    fun clearAllDownloads(context: Context): Int {
        var count = 0
        listInstalledPacks(context).forEach {
            if (it.delete()) count++
        }
        return count
    }

    fun openCompanionApp(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(DOLPHY_COMPANION_PACKAGE) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }

    fun defaultIrPackUrl(path: String): String = "$FLIPPER_IRDB_SAMPLE_BASE/$path"
}
