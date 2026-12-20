package moe.shizuku.manager.feature.plugin

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import moe.shizuku.manager.module.ModuleCatalog
import moe.shizuku.manager.module.ModuleCatalogException
import moe.shizuku.manager.module.ModuleRepo
import java.io.File
import java.io.IOException
import java.util.Locale

@Serializable
data class StorePluginRecord(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val author: String = "",
    @SerialName("repo_full_name") val repoFullName: String = "",
    val category: String = "Plugins",
    val kind: PluginKind = PluginKind.ADB_MODULE,
    @SerialName("package_name") val packageName: String? = null,
    @SerialName("module_id") val moduleId: String? = null,
    @SerialName("zip_url") val zipUrl: String? = null,
    @SerialName("apk_url") val apkUrl: String? = null,
    val license: String = "",
    @SerialName("requires_shizuku") val requiresShizuku: Boolean = true,
    @SerialName("verified_by_curator") val verifiedByCurator: Boolean = false,
    val stars: Int = 0,
)

/**
 * An installable Labs Store entry backed either by OmniShizuku's curated store index,
 * community Shizuku modules, or external open-source Shizuku-compatible apps.
 */
data class StorePluginEntry(
    val id: String,
    val name: String,
    val description: String,
    val author: String,
    val repoFullName: String,
    val htmlUrl: String,
    val category: String,
    val kind: PluginKind,
    val packageName: String? = null,
    val moduleId: String? = null,
    val zipUrl: String? = null,
    val apkUrl: String? = null,
    val sourceArchiveUrl: String,
    val license: String = "",
    val requiresShizuku: Boolean = true,
    val verifiedByCurator: Boolean = false,
    val stars: Int = 0,
    val updatedAt: String = "",
) {
    /** Recommended minimum stars before trusting an unverified third-party repo blindly. */
    val isHighTrustStars: Boolean get() = verifiedByCurator || stars >= 50

    fun toLabPluginDefinition(): LabPluginDefinition = LabPluginDefinition(
        id = id,
        name = name,
        description = description,
        kind = kind,
        packageName = packageName,
        moduleId = moduleId ?: repoFullName.substringAfter('/').takeIf { it.isNotBlank() },
        githubRepo = repoFullName.takeIf { it.isNotBlank() },
        apkUrl = apkUrl,
        zipUrl = zipUrl,
        releaseUrl = if (htmlUrl.isNotBlank()) "$htmlUrl/releases" else null,
        category = category,
        requiresShizuku = requiresShizuku,
        curated = verifiedByCurator,
    )
}

@Serializable
private data class GitHubRepoStats(
    @SerialName("stargazers_count") val stars: Int = 0,
    @SerialName("default_branch") val defaultBranch: String = "main",
    @SerialName("updated_at") val updatedAt: String = "",
)

/**
 * Fetches and merges the OmniShizuku Labs Store catalog, sorted by highest GitHub stars first.
 */
object LabsPluginStoreCatalog {

    private const val TAG = "LabsPluginStoreCatalog"
    const val OMNISHIZUKU_LABS_STORE_URL =
        "https://raw.githubusercontent.com/krishna3163/OmniShizuku-Labs/main/store.json"
    const val OMNISHIZUKU_STORE_URL = OMNISHIZUKU_LABS_STORE_URL

    private val json = Json { ignoreUnknownKeys = true }

    fun seedEntries(): List<StorePluginEntry> = BuiltInPluginCatalog.curated.map { def ->
        val repo = def.githubRepo.orEmpty()
        StorePluginEntry(
            id = def.id,
            name = def.name,
            description = def.description,
            author = repo.substringBefore('/').ifBlank { "Community" },
            repoFullName = repo,
            htmlUrl = if (repo.isNotBlank()) "https://github.com/$repo" else def.releaseUrl.orEmpty(),
            category = def.category,
            kind = def.kind,
            packageName = def.packageName,
            moduleId = def.moduleId,
            zipUrl = def.zipUrl,
            apkUrl = def.apkUrl,
            sourceArchiveUrl = defaultSourceArchiveUrl(repo),
            license = "GPL-3.0",
            requiresShizuku = def.requiresShizuku,
            verifiedByCurator = true,
            stars = 120,
        )
    }

    suspend fun loadStore(): List<StorePluginEntry> = withContext(Dispatchers.IO) {
        val curatedRemote = runCatching {
            val raw = ModuleCatalog.download(OMNISHIZUKU_LABS_STORE_URL).toString(Charsets.UTF_8)
            json.decodeFromString<List<StorePluginRecord>>(raw).map(::fromRecord)
        }.onFailure {
            Log.d(TAG, "Remote store.json unavailable, falling back to built-in seed", it)
        }.getOrDefault(emptyList())

        val communityIndex = runCatching {
            ModuleCatalog.index().map { repo -> fromModuleRepo(repo, PluginKind.COMPANION_APK) }
        }.getOrDefault(emptyList())

        val topicModules = runCatching {
            ModuleCatalog.modules(
                listOf("omnishizuku-plugins", ModuleCatalog.MODULE_TOPIC, "shizuku-modules")
            ).map { repo -> fromModuleRepo(repo, PluginKind.ADB_MODULE) }
        }.getOrDefault(emptyList())

        val merged = mergeStoreEntries(
            curated = curatedRemote.ifEmpty { seedEntries() },
            modules = topicModules,
            apps = communityIndex,
        ).filterNot {
            it.id == "plugin.wallyou" ||
                it.packageName == "com.krishna.omnishizuku.plugin.wallyou" ||
                it.packageName == "com.bnyro.wallpaper" ||
                it.repoFullName.equals("you-apps/WallYou", ignoreCase = true)
        }

        enrichCuratedStars(merged)
            .sortedWith(
                compareByDescending<StorePluginEntry> { it.stars }
                    .thenByDescending { it.verifiedByCurator }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )
    }

    private val repoStatsCache = mutableMapOf<String, Pair<Long, GitHubRepoStats>>()
    private const val REPO_STATS_TTL_MS = 6L * 60L * 60L * 1000L

    private suspend fun enrichCuratedStars(entries: List<StorePluginEntry>): List<StorePluginEntry> {
        val uniqueRepos = entries
            .filter { it.verifiedByCurator && it.repoFullName.isNotBlank() }
            .map { it.repoFullName }
            .distinct()
        val now = System.currentTimeMillis()
        for (repo in uniqueRepos) {
            val cached = repoStatsCache[repo]
            if (cached != null && now - cached.first < REPO_STATS_TTL_MS) continue
            val live = runCatching {
                val body = ModuleCatalog.download("https://api.github.com/repos/$repo")
                    .toString(Charsets.UTF_8)
                json.decodeFromString<GitHubRepoStats>(body)
            }.getOrNull()
            if (live != null) {
                repoStatsCache[repo] = now to live
            } else {
                // Stop issuing further unauthenticated GitHub REST calls once rate-limited/offline.
                break
            }
        }
        return entries.map { entry ->
            val live = repoStatsCache[entry.repoFullName]?.second
            if (live != null && entry.verifiedByCurator) {
                entry.copy(
                    stars = maxOf(entry.stars, live.stars),
                    sourceArchiveUrl = "https://github.com/${entry.repoFullName}/archive/refs/heads/${live.defaultBranch.ifBlank { "main" }}.zip",
                    updatedAt = entry.updatedAt.ifBlank { live.updatedAt },
                )
            } else {
                entry
            }
        }
    }

    internal fun mergeStoreEntries(
        curated: List<StorePluginEntry>,
        modules: List<StorePluginEntry>,
        apps: List<StorePluginEntry>,
    ): List<StorePluginEntry> {
        val byRepo = LinkedHashMap<String, StorePluginEntry>()

        fun addEntry(entry: StorePluginEntry) {
            val key = entry.repoFullName.trim().lowercase(Locale.ROOT).ifBlank { entry.id }
            val existing = byRepo[key]
            if (existing == null) {
                byRepo[key] = entry
            } else {
                byRepo[key] = existing.copy(
                    stars = maxOf(existing.stars, entry.stars),
                    apkUrl = existing.apkUrl ?: entry.apkUrl,
                    zipUrl = existing.zipUrl ?: entry.zipUrl,
                    updatedAt = existing.updatedAt.ifBlank { entry.updatedAt },
                )
            }
        }

        curated.forEach(::addEntry)
        modules.forEach(::addEntry)
        apps.forEach(::addEntry)
        return byRepo.values.toList()
    }

    internal fun fromRecord(record: StorePluginRecord): StorePluginEntry {
        val repo = record.repoFullName.trim()
        val id = record.id.ifBlank { "store.${repo.replace('/', '.').lowercase(Locale.ROOT)}" }
        return StorePluginEntry(
            id = id,
            name = record.name.ifBlank { repo.substringAfter('/') },
            description = record.description,
            author = record.author.ifBlank { repo.substringBefore('/') },
            repoFullName = repo,
            htmlUrl = if (repo.isNotBlank()) "https://github.com/$repo" else "",
            category = record.category.ifBlank { "Plugins" },
            kind = record.kind,
            packageName = record.packageName?.takeIf { it.isNotBlank() },
            moduleId = record.moduleId?.takeIf { it.isNotBlank() },
            zipUrl = record.zipUrl?.takeIf { it.isNotBlank() },
            apkUrl = record.apkUrl?.takeIf { it.isNotBlank() },
            sourceArchiveUrl = record.zipUrl?.takeIf { it.isNotBlank() } ?: defaultSourceArchiveUrl(repo),
            license = record.license,
            requiresShizuku = record.requiresShizuku,
            verifiedByCurator = record.verifiedByCurator,
            stars = record.stars,
        )
    }

    internal fun fromModuleRepo(repo: ModuleRepo, kind: PluginKind): StorePluginEntry {
        val apk = repo.release?.apkUrl?.takeIf { it.isNotBlank() }
        val branch = repo.defaultBranch.ifBlank { "main" }
        val guessedPackage = if (kind == PluginKind.COMPANION_APK) null else null
        return StorePluginEntry(
            id = if (kind == PluginKind.ADB_MODULE) {
                "adbmodule.${repo.name.lowercase(Locale.ROOT)}"
            } else {
                "store.${repo.fullName.replace('/', '.').lowercase(Locale.ROOT)}"
            },
            name = repo.name,
            description = repo.description.ifBlank { "Community Shizuku repository (${repo.fullName})" },
            author = repo.owner?.login?.takeIf { it.isNotBlank() } ?: repo.fullName.substringBefore('/'),
            repoFullName = repo.fullName,
            htmlUrl = repo.htmlUrl.ifBlank { "https://github.com/${repo.fullName}" },
            category = repo.category.ifBlank { if (kind == PluginKind.ADB_MODULE) "ADB Modules" else "Shizuku Apps" },
            kind = kind,
            packageName = guessedPackage,
            moduleId = if (kind == PluginKind.ADB_MODULE) repo.name else null,
            apkUrl = apk,
            sourceArchiveUrl = "https://github.com/${repo.fullName}/archive/refs/heads/$branch.zip",
            requiresShizuku = true,
            verifiedByCurator = false,
            stars = repo.stars,
            updatedAt = repo.updatedAt,
        )
    }

    internal fun defaultSourceArchiveUrl(repoFullName: String): String =
        if (repoFullName.isBlank()) ""
        else "https://github.com/$repoFullName/archive/refs/heads/main.zip"

    /**
     * Resolves the best downloadable `.zip` URL for security auditing before installation.
     */
    suspend fun resolveAuditZipUrl(entry: StorePluginEntry): String = withContext(Dispatchers.IO) {
        entry.zipUrl?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        if (entry.kind == PluginKind.ADB_MODULE && entry.repoFullName.isNotBlank()) {
            val releaseZip = try {
                ModuleCatalog.latestRelease(entry.repoFullName)?.moduleZip?.url
            } catch (e: ModuleCatalogException) {
                Log.w(TAG, "Unable to fetch latest release for audit ZIP (${entry.repoFullName}): ${e.message}")
                null
            } catch (e: IOException) {
                Log.w(TAG, "Unable to fetch latest release for audit ZIP (${entry.repoFullName}): ${e.message}")
                null
            } catch (e: SerializationException) {
                Log.w(TAG, "Unable to parse latest release for audit ZIP (${entry.repoFullName}): ${e.message}")
                null
            }
            if (!releaseZip.isNullOrBlank()) return@withContext releaseZip
        }
        entry.sourceArchiveUrl
    }

    /**
     * Queues a browserless download of the plugin ZIP into Android's Downloads manager so the user
     * can pass the `.zip` file to any AI agent or inspector before installing.
     */
    fun enqueueZipDownload(context: Context, entry: StorePluginEntry, url: String): Result<Long> =
        runCatching {
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: throw IllegalStateException("DownloadManager is unavailable on this device.")
            val fileName = "${entry.name.replace(Regex("[^A-Za-z0-9._-]"), "_")}-audit.zip"
            val req = DownloadManager.Request(Uri.parse(url))
                .setTitle(fileName)
                .setDescription("OmniShizuku plugin ZIP for AI safety audit")
                .setMimeType("application/zip")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            manager.enqueue(req)
        }

    /**
     * Downloads the audit `.zip` into `cacheDir/audit/` and opens Android's Share sheet via
     * [FileProvider] so the user can hand it directly to ChatGPT, Claude, Gemini, or any AI app.
     */
    suspend fun downloadAndShareAuditZip(
        context: Context,
        entry: StorePluginEntry,
        url: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val auditDir = File(context.cacheDir, "audit").apply { mkdirs() }
            val safeName = entry.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val target = File(auditDir, "$safeName-audit.zip")
            ModuleCatalog.stream(url) { input ->
                target.outputStream().use { out -> input.copyTo(out) }
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                target
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Security audit for OmniShizuku plugin: ${entry.name}")
                putExtra(Intent.EXTRA_TEXT, PluginGuideTemplates.AI_SECURITY_AUDIT_PROMPT)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(
                    Intent.createChooser(shareIntent, "Share plugin ZIP to AI agent")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            target
        }
    }
}
