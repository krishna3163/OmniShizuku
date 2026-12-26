package moe.shizuku.manager.module

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import moe.shizuku.manager.module.postinstall.AppLaunchManager
import moe.shizuku.manager.module.postinstall.InstalledPackageDetector
import moe.shizuku.manager.module.postinstall.PostInstallActionResolver
import moe.shizuku.manager.module.postinstall.PostInstallActionType
import moe.shizuku.manager.module.postinstall.StoreInstallationState
import moe.shizuku.manager.ui.components.communication.OmniLinearProgress
import androidx.compose.material3.FilterChip
import androidx.compose.ui.draw.clip
import moe.shizuku.manager.ui.component.CollapsingScrollHeader
import moe.shizuku.manager.ui.component.cardOutline
import moe.shizuku.manager.ui.component.rememberScrollHeaderExpanded
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.feature.plugin.LabPluginDefinition
import moe.shizuku.manager.feature.plugin.LabPluginManager
import moe.shizuku.manager.feature.plugin.PluginKind
import moe.shizuku.manager.feature.plugin.PluginOperationResult
import moe.shizuku.manager.feature.plugin.PreparedPluginScan
import moe.shizuku.manager.files.PrivilegedFiles
import moe.shizuku.manager.install.AppInstall
import moe.shizuku.manager.module.update.AppUpdateInstaller
import moe.shizuku.manager.security.safety.AntivirusVerdict
import moe.shizuku.manager.security.safety.PluginAntivirusScanner
import moe.shizuku.manager.ui.screen.PluginAntivirusDialog
import moe.shizuku.manager.utils.CustomTabsHelper
import moe.shizuku.manager.utils.ShizukuStateMachine
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.components.actions.OmniTonalButton

enum class CuratedAppFeedKind(
    val id: String,
    val title: String,
    val repoFullName: String,
    val releasesJsonUrl: String,
    val statusJsonUrl: String,
    val readmeUrl: String,
    val licenseNote: String
) {
    SHIZUKU_NO_ROOT(
        id = "shizuku_no_root",
        title = "Shizuku Apps (No Root)",
        repoFullName = "krishna3163/best_shizuku_apps_for_android_no_root",
        releasesJsonUrl = "https://raw.githubusercontent.com/krishna3163/best_shizuku_apps_for_android_no_root/main/data/releases.json",
        statusJsonUrl = "https://raw.githubusercontent.com/krishna3163/best_shizuku_apps_for_android_no_root/main/data/apps-status.json",
        readmeUrl = "https://raw.githubusercontent.com/krishna3163/best_shizuku_apps_for_android_no_root/main/README.md",
        licenseNote = "Indexed from best_shizuku_apps_for_android_no_root (MIT). Each app retains its listed upstream license."
    ),
    ROOT_APPS(
        id = "root_apps",
        title = "Root Apps",
        repoFullName = "krishna3163/best-root-apps-for-android",
        releasesJsonUrl = "https://raw.githubusercontent.com/krishna3163/best-root-apps-for-android/main/data/releases.json",
        statusJsonUrl = "https://raw.githubusercontent.com/krishna3163/best-root-apps-for-android/main/data/apps-status.json",
        readmeUrl = "https://raw.githubusercontent.com/krishna3163/best-root-apps-for-android/main/README.md",
        licenseNote = "Indexed from best-root-apps-for-android (MIT). Each app retains its listed upstream license."
    )
}

data class CuratedAppEntry(
    val id: String,
    val name: String,
    val description: String,
    val category: String,
    val license: String,
    val projectUrl: String,
    val sourceRepository: String? = null,
    val version: String? = null,
    val apkDownloadUrl: String? = null,
    val sha256: String? = null,
    val fileSizeBytes: Long? = null,
    val releasePageUrl: String? = null,
    val feedKind: CuratedAppFeedKind
)

internal data class ReadmeAppRow(
    val name: String,
    val url: String,
    val description: String,
    val license: String,
    val category: String,
    val githubRepo: String?
)

object CuratedAppFeedStore {
    private val cache = mutableMapOf<CuratedAppFeedKind, List<CuratedAppEntry>>()
    private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L

    private val rowRegex by lazy(LazyThreadSafetyMode.PUBLICATION) {
        Regex("""^\|\s*([^|]+)\s*\|\s*([^|]+)\s*\|\s*([^|]+)\s*\|\s*(.+)\s*\|?\s*$""")
    }
    private val headingRegex by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""^#{2,3}\s+(.+)$""") }
    private val headingCleanRegex by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""[^\w\s&/+()-]""") }
    private val markdownUrlRegex by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""\((https?://[^)]+)\)""") }
    private val mdLinkTitleRegex by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""\[([^\]]+)]\(https?://[^)]+\)""") }
    private val safeFileBaseRegex by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("[^A-Za-z0-9._-]") }
    private val githubRepoRegex by lazy(LazyThreadSafetyMode.PUBLICATION) {
        Regex("""github\.com/([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)""", RegexOption.IGNORE_CASE)
    }

    suspend fun loadFeed(
        context: Context,
        kind: CuratedAppFeedKind,
        forceRefresh: Boolean = false
    ): List<CuratedAppEntry> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            cache[kind]?.let { if (it.isNotEmpty()) return@withContext it }
        }

        val cacheDir = File(context.filesDir, "curated_feeds/${kind.id}").apply { mkdirs() }
        val releasesRaw = fetchWithCache(File(cacheDir, "releases.json"), kind.releasesJsonUrl, forceRefresh)
        val statusRaw = fetchWithCache(File(cacheDir, "apps-status.json"), kind.statusJsonUrl, forceRefresh)
        val readmeRaw = fetchWithCache(File(cacheDir, "README.md"), kind.readmeUrl, forceRefresh)

        val entries = buildEntries(
            kind = kind,
            releasesRaw = releasesRaw,
            statusRaw = statusRaw,
            readmeRaw = readmeRaw,
            deviceAbis = Build.SUPPORTED_ABIS.toList()
        )
        if (entries.isNotEmpty()) {
            cache[kind] = entries
        }
        entries
    }

    internal fun buildEntries(
        kind: CuratedAppFeedKind,
        releasesRaw: String?,
        statusRaw: String?,
        readmeRaw: String?,
        deviceAbis: List<String> = emptyList()
    ): List<CuratedAppEntry> {
        val readmeRows = parseReadmeRows(readmeRaw.orEmpty())
        val readmeByRepo = readmeRows
            .mapNotNull { row -> row.githubRepo?.lowercase(Locale.ROOT)?.let { it to row } }
            .toMap()

        val statusJson = runCatching { statusRaw?.let { JSONObject(it) } }.getOrNull()
        val releasesJson = runCatching { releasesRaw?.let { JSONObject(it) } }.getOrNull()

        val results = LinkedHashMap<String, CuratedAppEntry>()
        val coveredRepos = mutableSetOf<String>()

        if (releasesJson != null) {
            val keys = releasesJson.keys()
            while (keys.hasNext()) {
                val slug = keys.next()
                val obj = releasesJson.optJSONObject(slug) ?: continue
                val sourceRepo = obj.optString("source_repository").trim().takeIf { it.isNotBlank() }
                val sourceRepoKey = sourceRepo?.lowercase(Locale.ROOT)
                val readmeRow = sourceRepoKey?.let { readmeByRepo[it] }
                val statusObj = statusJson?.optJSONObject(slug)
                val version = obj.optString("source_tag").trim().ifBlank {
                    statusObj?.optString("latest_version").orEmpty().trim()
                }.takeIf { it.isNotBlank() }

                val mirrorTag = obj.optString("mirror_release_tag").trim().takeIf { it.isNotBlank() }
                val mirrorUrl = obj.optString("mirror_release_url").trim().takeIf { it.isNotBlank() }
                val chosenAsset = selectBestMirrorAsset(obj.optJSONArray("assets"), deviceAbis)
                val apkUrl = if (mirrorTag != null && chosenAsset != null) {
                    "https://github.com/${kind.repoFullName}/releases/download/$mirrorTag/${chosenAsset.filename}"
                } else null

                val displayName = readmeRow?.name?.takeIf { it.isNotBlank() }
                    ?: sourceRepo?.substringAfter('/')?.replace('-', ' ')?.replace('_', ' ')
                    ?: slug.replace('-', ' ')
                val projectUrl = readmeRow?.url?.takeIf { it.isNotBlank() }
                    ?: sourceRepo?.let { "https://github.com/$it" }
                    ?: mirrorUrl
                    ?: "https://github.com/${kind.repoFullName}"

                val description = readmeRow?.description?.takeIf { it.isNotBlank() }
                    ?: sourceRepo?.let { "Verified upstream release from $it" }
                    ?: "Verified mirror release"

                val entry = CuratedAppEntry(
                    id = "rel:$slug",
                    name = displayName,
                    description = description,
                    category = readmeRow?.category ?: "Verified Releases",
                    license = readmeRow?.license?.takeIf { it.isNotBlank() } ?: "See upstream project",
                    projectUrl = projectUrl,
                    sourceRepository = sourceRepo,
                    version = version,
                    apkDownloadUrl = apkUrl,
                    sha256 = chosenAsset?.sha256,
                    fileSizeBytes = chosenAsset?.fileSizeBytes,
                    releasePageUrl = mirrorUrl ?: sourceRepo?.let { "https://github.com/$it/releases" },
                    feedKind = kind
                )
                results[entry.id] = entry
                if (sourceRepoKey != null) coveredRepos.add(sourceRepoKey)
            }
        }

        for (row in readmeRows) {
            val repoKey = row.githubRepo?.lowercase(Locale.ROOT)
            if (repoKey != null && repoKey in coveredRepos) continue
            val entryId = "row:${row.url.hashCode()}"
            if (entryId in results) continue
            results[entryId] = CuratedAppEntry(
                id = entryId,
                name = row.name,
                description = row.description,
                category = row.category,
                license = row.license.ifBlank { "See upstream project" },
                projectUrl = row.url,
                sourceRepository = row.githubRepo,
                version = null,
                apkDownloadUrl = null,
                sha256 = null,
                fileSizeBytes = null,
                releasePageUrl = row.githubRepo?.let { "https://github.com/$it/releases" } ?: row.url,
                feedKind = kind
            )
        }

        return results.values.sortedWith(
            compareByDescending<CuratedAppEntry> { !it.apkDownloadUrl.isNullOrBlank() }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )
    }

    private data class MirrorAsset(
        val filename: String,
        val sha256: String?,
        val fileSizeBytes: Long?,
        val architecture: String
    )

    private fun selectBestMirrorAsset(assetsArr: org.json.JSONArray?, deviceAbis: List<String>): MirrorAsset? {
        if (assetsArr == null || assetsArr.length() == 0) return null
        val assets = buildList {
            for (i in 0 until assetsArr.length()) {
                val obj = assetsArr.optJSONObject(i) ?: continue
                val filename = obj.optString("filename").trim()
                if (!filename.endsWith(".apk", ignoreCase = true)) continue
                add(
                    MirrorAsset(
                        filename = filename,
                        sha256 = obj.optString("sha256").trim().takeIf { it.isNotBlank() },
                        fileSizeBytes = obj.optLong("file_size", 0L).takeIf { it > 0L },
                        architecture = obj.optString("architecture").lowercase(Locale.ROOT)
                    )
                )
            }
        }
        if (assets.isEmpty()) return null
        for (abi in deviceAbis) {
            val abiLower = abi.lowercase(Locale.ROOT)
            assets.firstOrNull { abiLower in it.architecture || abiLower in it.filename.lowercase(Locale.ROOT) }
                ?.let { return it }
        }
        return assets.firstOrNull { "universal" in it.architecture || "universal" in it.filename.lowercase(Locale.ROOT) }
            ?: assets.firstOrNull { "arm64" in it.filename.lowercase(Locale.ROOT) }
            ?: assets.first()
    }

    internal fun parseReadmeRows(readme: String): List<ReadmeAppRow> {
        if (readme.isBlank()) return emptyList()
        var category = "General"
        val rows = mutableListOf<ReadmeAppRow>()
        val skipFirstCol = setOf("app", "---", ":---", "library", "category", "channel")
        for (line in readme.lineSequence()) {
            val heading = headingRegex.find(line)
            if (heading != null) {
                val cleanHeading = heading.groupValues[1]
                    .replace(headingCleanRegex, "")
                    .trim()
                if (cleanHeading.isNotBlank()) category = cleanHeading
                continue
            }
            val match = rowRegex.find(line) ?: continue
            val col1 = match.groupValues[1].trim()
            val col2 = match.groupValues[2].trim()
            val col3 = match.groupValues[3].trim()
            val col4 = match.groupValues[4].trim()
            val lower1 = col1.lowercase(Locale.ROOT)
            if (lower1 in skipFirstCol || col1.startsWith("-") || col2.equals("Description", ignoreCase = true)) {
                continue
            }
            if (col2.contains("README_", ignoreCase = true)) continue

            val url = markdownUrlRegex.find(col1)?.groupValues?.get(1)
                ?: markdownUrlRegex.find(col4)?.groupValues?.get(1)
                ?: continue
            val cleanName = col1
                .replace(mdLinkTitleRegex, "$1")
                .replace("*", "")
                .replace("⭐", "")
                .trim()
            if (cleanName.isBlank()) continue
            val ghRepo = githubRepoRegex.find(col1)?.groupValues?.get(1)
                ?: githubRepoRegex.find(col4)?.groupValues?.get(1)

            rows.add(
                ReadmeAppRow(
                    name = cleanName,
                    url = url,
                    description = col2.replace(mdLinkTitleRegex, "$1").trim(),
                    license = col3.replace(mdLinkTitleRegex, "$1").trim(),
                    category = category,
                    githubRepo = ghRepo?.removeSuffix(".git")
                )
            )
        }
        return rows
    }

    private fun fetchWithCache(cacheFile: File, urlStr: String, forceRefresh: Boolean): String? {
        val ageMs = System.currentTimeMillis() - cacheFile.lastModified()
        if (!forceRefresh && cacheFile.isFile && cacheFile.length() > 2 && ageMs in 0 until CACHE_TTL_MS) {
            return runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull()
        }
        val fetched = runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "OmniShizuku-Store/3.0")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()

        if (!fetched.isNullOrBlank()) {
            runCatching { cacheFile.writeText(fetched, Charsets.UTF_8) }
            return fetched
        }
        return if (cacheFile.isFile) runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull() else null
    }

    suspend fun prepareDownloadAndScan(
        context: Context,
        entry: CuratedAppEntry,
        onStatus: (String) -> Unit = {}
    ): PreparedPluginScan = withContext(Dispatchers.IO) {
        val downloadUrl = entry.apkDownloadUrl ?: run {
            val repo = entry.sourceRepository?.takeIf { '/' in it }
            if (repo != null) {
                onStatus("Checking latest release on $repo...")
                val rel = try {
                    ModuleCatalog.latestRelease(repo)
                } catch (e: ModuleCatalogException) {
                    android.util.Log.w("CuratedAppFeedStore", "Unable to fetch latest release for $repo: ${e.message}")
                    null
                } catch (e: java.io.IOException) {
                    android.util.Log.w("CuratedAppFeedStore", "Unable to fetch latest release for $repo: ${e.message}")
                    null
                } catch (e: kotlinx.serialization.SerializationException) {
                    android.util.Log.w("CuratedAppFeedStore", "Unable to parse latest release for $repo: ${e.message}")
                    null
                }
                rel?.assets?.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }?.url
            } else null
        }

        if (downloadUrl.isNullOrBlank()) {
            return@withContext PreparedPluginScan.FallbackBrowser(entry.releasePageUrl ?: entry.projectUrl)
        }

        val scanDir = File(context.cacheDir, "av_scan").apply { mkdirs() }
        val safeBase = entry.id.replace(safeFileBaseRegex, "_")
        val stagedFile = File(scanDir, "$safeBase.apk")

        return@withContext runCatching {
            onStatus("Downloading ${entry.name} APK...")
            ModuleCatalog.stream(downloadUrl) { input ->
                stagedFile.outputStream().use { out -> input.copyTo(out) }
            }
            val expectedSha = entry.sha256?.takeIf { it.isNotBlank() }
            if (expectedSha != null) {
                onStatus("Verifying SHA-256 checksum...")
                val actualSha = sha256Hex(stagedFile)
                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                    stagedFile.delete()
                    return@withContext PreparedPluginScan.Error(
                        "SHA-256 mismatch for ${entry.name} (expected ${expectedSha.take(12)}…, got ${actualSha.take(12)}…)."
                    )
                }
            }
            onStatus("Scanning ${entry.name} with Antivirus...")
            val report = PluginAntivirusScanner.scanFile(context, stagedFile)
            val def = LabPluginDefinition(
                id = entry.id,
                name = entry.name,
                description = entry.description,
                kind = PluginKind.COMPANION_APK,
                githubRepo = entry.sourceRepository ?: entry.feedKind.repoFullName,
                apkUrl = downloadUrl,
                releaseUrl = entry.releasePageUrl ?: entry.projectUrl,
                category = entry.category,
                requiresShizuku = entry.feedKind == CuratedAppFeedKind.SHIZUKU_NO_ROOT
            )
            PreparedPluginScan.Scanned(stagedFile, def, report)
        }.getOrElse { err ->
            stagedFile.delete()
            PreparedPluginScan.FallbackBrowser(entry.releasePageUrl ?: entry.projectUrl)
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

private object CuratedAppInstallController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _installingEntryId = MutableStateFlow<String?>(null)
    val installingEntryId: StateFlow<String?> = _installingEntryId.asStateFlow()

    private val _installProgress = MutableStateFlow<Float?>(null)
    val installProgress: StateFlow<Float?> = _installProgress.asStateFlow()

    private val _installedPackages = MutableStateFlow<Map<String, String>>(emptyMap())
    val installedPackages: StateFlow<Map<String, String>> = _installedPackages.asStateFlow()

    private val _failedEntryIds = MutableStateFlow<Set<String>>(emptySet())
    val failedEntryIds: StateFlow<Set<String>> = _failedEntryIds.asStateFlow()

    private val _pendingScan = MutableStateFlow<PreparedPluginScan.Scanned?>(null)
    val pendingScan: StateFlow<PreparedPluginScan.Scanned?> = _pendingScan.asStateFlow()
    private var pendingEntryId: String? = null

    fun dismissPendingScan() {
        _pendingScan.value?.stagedFile?.delete()
        _pendingScan.value = null
    }

    fun startDownload(context: Context, target: CuratedAppEntry) {
        if (_installingEntryId.value != null) return
        val appContext = context.applicationContext ?: context
        _installingEntryId.value = target.id
        _installProgress.value = null
        _failedEntryIds.value = _failedEntryIds.value - target.id
        pendingEntryId = target.id
        scope.launch {
            _statusMessage.value = "Preparing ${target.name}..."
            when (val prep = CuratedAppFeedStore.prepareDownloadAndScan(appContext, target) { _statusMessage.value = it }) {
                is PreparedPluginScan.Scanned -> {
                    _statusMessage.value = null
                    _installingEntryId.value = null
                    _pendingScan.value = prep
                }
                is PreparedPluginScan.FallbackBrowser -> {
                    _statusMessage.value = null
                    _installingEntryId.value = null
                    withContext(Dispatchers.Main) {
                        CustomTabsHelper.launchUrlOrCopy(appContext, prep.url)
                    }
                }
                is PreparedPluginScan.InstalledDirectly -> {
                    _statusMessage.value = null
                    _installingEntryId.value = null
                    withContext(Dispatchers.Main) {
                        Toast.makeText(appContext, prep.message, Toast.LENGTH_SHORT).show()
                    }
                }
                is PreparedPluginScan.Error -> {
                    _statusMessage.value = null
                    _installingEntryId.value = null
                    _failedEntryIds.value = _failedEntryIds.value + target.id
                    withContext(Dispatchers.Main) {
                        Toast.makeText(appContext, prep.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    fun confirmInstall(context: Context, scanned: PreparedPluginScan.Scanned) {
        val appContext = context.applicationContext ?: context
        val entryId = pendingEntryId
        val apkPackage = InstalledPackageDetector.extractPackageNameFromApk(appContext, scanned.stagedFile)
            ?: scanned.plugin.packageName.takeIf { it.isNotBlank() }
        _pendingScan.value = null
        if (entryId != null) _installingEntryId.value = entryId
        _installProgress.value = null
        scope.launch {
            _statusMessage.value = "Installing ${scanned.plugin.name}..."
            val res = LabPluginManager.installScannedFile(
                context = appContext,
                scanned = scanned,
                allowUnsafeOverride = scanned.report.verdict == AntivirusVerdict.MALICIOUS,
                onStatus = { _statusMessage.value = it }
            )
            _statusMessage.value = null
            _installingEntryId.value = null
            _installProgress.value = null
            if (entryId != null && !apkPackage.isNullOrBlank()) {
                val state = InstalledPackageDetector.resolveApkState(appContext, apkPackage)
                if (state is StoreInstallationState.InstalledLaunchable ||
                    state is StoreInstallationState.InstalledNonLaunchable
                ) {
                    _installedPackages.value = _installedPackages.value + (entryId to apkPackage)
                    _failedEntryIds.value = _failedEntryIds.value - entryId
                }
            }
            withContext(Dispatchers.Main) {
                val msg = LabPluginManager.handleResultInUi(appContext, res) {}
                if (!msg.isNullOrBlank()) {
                    Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@Composable
fun CuratedAppFeedView(
    kind: CuratedAppFeedKind,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember(kind) { mutableStateOf<List<CuratedAppEntry>>(emptyList()) }
    var loading by remember(kind) { mutableStateOf(true) }
    var query by remember(kind) { mutableStateOf("") }
    var selectedCategory by remember(kind) { mutableStateOf<String?>(null) }
    var onlyDirectApk by remember(kind) { mutableStateOf(false) }
    var selectedEntry by remember { mutableStateOf<CuratedAppEntry?>(null) }
    val statusMessage by CuratedAppInstallController.statusMessage.collectAsStateWithLifecycle()
    val pendingScan by CuratedAppInstallController.pendingScan.collectAsStateWithLifecycle()
    val installingEntryId by CuratedAppInstallController.installingEntryId.collectAsStateWithLifecycle()
    val installProgress by CuratedAppInstallController.installProgress.collectAsStateWithLifecycle()
    val installedPackages by CuratedAppInstallController.installedPackages.collectAsStateWithLifecycle()
    val failedEntryIds by CuratedAppInstallController.failedEntryIds.collectAsStateWithLifecycle()

    fun load(force: Boolean = false) {
        scope.launch {
            loading = true
            entries = CuratedAppFeedStore.loadFeed(context, kind, forceRefresh = force)
            loading = false
        }
    }

    LaunchedEffect(kind) { load() }

    selectedEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { selectedEntry = null },
            title = { Text(entry.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (entry.description.isNotBlank()) {
                        Text(entry.description, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        text = "License: ${entry.license}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    entry.sourceRepository?.let {
                        Text("Source: github.com/$it", style = MaterialTheme.typography.bodySmall)
                    }
                    entry.version?.let {
                        Text("Version: $it", style = MaterialTheme.typography.bodySmall)
                    }
                    entry.sha256?.let {
                        Text(
                            "SHA-256 verified mirror (${it.take(16)}…)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            },
            confirmButton = {
                OmniPrimaryButton(onClick = {
                    val target = entry
                    selectedEntry = null
                    CuratedAppInstallController.startDownload(context, target)
                }) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (entry.apkDownloadUrl != null || entry.sourceRepository != null) "Download & Install" else "Open Project")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OmniTextButton(onClick = {
                        CustomTabsHelper.launchUrlOrCopy(context, entry.projectUrl)
                    }) {
                        Text("Upstream")
                    }
                    OmniTextButton(onClick = { selectedEntry = null }) {
                        Text("Close")
                    }
                }
            }
        )
    }

    pendingScan?.let { scanned ->
        PluginAntivirusDialog(
            scanned = scanned,
            onDismiss = { CuratedAppInstallController.dismissPendingScan() },
            onConfirmInstall = { CuratedAppInstallController.confirmInstall(context, scanned) }
        )
    }

    var favoritesOnly by remember(kind) { mutableStateOf(false) }
    var favoriteIds by remember(kind) { mutableStateOf<Set<String>>(emptySet()) }
    val palette = rememberStorePillPalette()

    fun triggerInstall(target: CuratedAppEntry) {
        CuratedAppInstallController.startDownload(context, target)
    }

    val listState = rememberLazyListState()
    val headerExpanded = rememberScrollHeaderExpanded(
        listState = listState,
        forceExpanded = query.isNotBlank()
    )

    Column(modifier = modifier.fillMaxSize()) {
        CollapsingScrollHeader(visible = headerExpanded) {
            Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = {
                    Text(
                        "Search ${kind.title}...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(50)
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (favoritesOnly) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                IconButton(
                    onClick = { favoritesOnly = !favoritesOnly },
                    modifier = Modifier.size(46.dp)
                ) {
                    Icon(
                        if (favoritesOnly) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Favorites",
                        tint = if (favoritesOnly) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                IconButton(
                    onClick = { CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/${kind.repoFullName}") },
                    modifier = Modifier.size(46.dp)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Open GitHub Repository")
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                IconButton(
                    onClick = { load(force = true) },
                    modifier = Modifier.size(46.dp)
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                }
            }
        }

        statusMessage?.let { status ->
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(status, style = MaterialTheme.typography.bodySmall)
                        OmniLinearProgress(progress = installProgress, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        val categories = remember(entries) {
            entries.map { it.category }.distinct().take(12)
        }
        if (categories.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        shape = RoundedCornerShape(50),
                        label = { Text("All") }
                    )
                }
                item {
                    FilterChip(
                        selected = onlyDirectApk,
                        onClick = { onlyDirectApk = !onlyDirectApk },
                        shape = RoundedCornerShape(50),
                        label = { Text("Direct APK") }
                    )
                }
                items(categories) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        shape = RoundedCornerShape(50),
                        label = { Text(cat, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }

            }
        }

        if (loading) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                OmniLinearProgress(progress = null, modifier = Modifier.fillMaxWidth())
            }
        } else {
            val filtered = remember(entries, query, selectedCategory, onlyDirectApk, favoritesOnly, favoriteIds) {
                entries.filter { entry ->
                    (!favoritesOnly || favoriteIds.contains(entry.id)) &&
                        (!onlyDirectApk || !entry.apkDownloadUrl.isNullOrBlank()) &&
                        (selectedCategory == null || entry.category == selectedCategory) &&
                        (query.isBlank() ||
                            entry.name.contains(query, ignoreCase = true) ||
                            entry.description.contains(query, ignoreCase = true) ||
                            entry.license.contains(query, ignoreCase = true) ||
                            (entry.sourceRepository?.contains(query, ignoreCase = true) == true))
                }
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No matching apps in ${kind.title}.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filtered, key = { it.id }) { entry ->
                        val isFav = favoriteIds.contains(entry.id)
                        val ownerOrSource = entry.sourceRepository?.substringBefore('/')
                            ?: entry.category
                        val hasDirectInstall = entry.apkDownloadUrl != null || entry.sourceRepository != null

                        Card(
                            onClick = { selectedEntry = entry },
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .cardOutline()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        modifier = Modifier.size(44.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = entry.name.trim().firstOrNull()?.uppercase() ?: "A",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 12.dp)
                                    ) {
                                        Text(
                                            text = entry.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = ownerOrSource,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            favoriteIds = if (isFav) favoriteIds - entry.id else favoriteIds + entry.id
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                            contentDescription = null,
                                            tint = if (isFav) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (entry.description.isNotBlank()) {
                                    Text(
                                        text = entry.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StoreMetadataPill(
                                        text = entry.category.ifBlank { "Curated" },
                                        icon = Icons.Rounded.Category,
                                        containerColor = palette.categoryBg,
                                        contentColor = palette.categoryFg,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StoreMetadataPill(
                                        text = entry.license.ifBlank { "Open Source" },
                                        icon = Icons.Rounded.Code,
                                        containerColor = palette.langBg,
                                        contentColor = palette.langFg,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StoreMetadataPill(
                                        text = entry.version?.takeIf { it.isNotBlank() } ?: "Latest",
                                        icon = Icons.Rounded.Star,
                                        containerColor = palette.starBg,
                                        contentColor = palette.starFg,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StoreMetadataPill(
                                        text = if (!entry.apkDownloadUrl.isNullOrBlank()) "Direct APK" else "GitHub Repo",
                                        icon = Icons.Rounded.DateRange,
                                        containerColor = palette.dateBg,
                                        contentColor = palette.dateFg,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                val releaseSummary = buildList {
                                    entry.version?.takeIf { it.isNotBlank() }?.let { add("Release $it") }
                                    entry.apkDownloadUrl?.substringAfterLast('/')?.takeIf { it.isNotBlank() }?.let { add(it) }
                                        ?: entry.sourceRepository?.let { add(it) }
                                }.joinToString(" · ")
                                if (releaseSummary.isNotBlank()) {
                                    Text(
                                        text = releaseSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val isThisInstalling = installingEntryId == entry.id
                                    val resolvedPkg = installedPackages[entry.id]
                                    val installState = when {
                                        isThisInstalling -> StoreInstallationState.Installing(
                                            stage = "Installing...",
                                            progress = installProgress
                                        )
                                        resolvedPkg != null -> InstalledPackageDetector.resolveApkState(context, resolvedPkg)
                                        failedEntryIds.contains(entry.id) -> StoreInstallationState.Failed("Install failed")
                                        else -> StoreInstallationState.NotInstalled
                                    }
                                    val postAction = PostInstallActionResolver.resolve(installState)
                                    OmniPrimaryButton(
                                        onClick = {
                                            when (postAction.type) {
                                                PostInstallActionType.OPEN ->
                                                    postAction.targetPackage?.let { AppLaunchManager.launchApp(context, it) }
                                                PostInstallActionType.APP_INFO ->
                                                    postAction.targetPackage?.let { AppLaunchManager.openAppInfo(context, it) }
                                                PostInstallActionType.INSTALLING -> Unit
                                                else -> triggerInstall(entry)
                                            }
                                        },
                                        enabled = postAction.enabled && (installingEntryId == null || isThisInstalling),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            if (postAction.type == PostInstallActionType.OPEN) Icons.AutoMirrored.Outlined.OpenInNew else Icons.Filled.SystemUpdate,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (!hasDirectInstall && postAction.type == PostInstallActionType.INSTALL) "Open" else postAction.label,
                                            modifier = Modifier.padding(start = 6.dp),
                                            maxLines = 1,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                    OmniTonalButton(
                                        onClick = {
                                            val url = entry.apkDownloadUrl ?: entry.projectUrl
                                            CustomTabsHelper.launchUrlOrCopy(context, url)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            if (entry.apkDownloadUrl != null) Icons.Filled.Download else Icons.AutoMirrored.Outlined.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (entry.apkDownloadUrl != null) "Download APK" else "Source",
                                            modifier = Modifier.padding(start = 6.dp),
                                            maxLines = 1,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
