package moe.shizuku.manager.feature.plugin

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.files.PrivilegedFiles
import moe.shizuku.manager.install.AppInstall
import moe.shizuku.manager.manage.PackageTools
import moe.shizuku.manager.module.AdbModule
import moe.shizuku.manager.module.AdbModuleManager
import moe.shizuku.manager.module.ModuleCatalog
import moe.shizuku.manager.module.ModuleCatalogException
import moe.shizuku.manager.module.ReleaseAsset
import kotlinx.serialization.SerializationException
import java.io.IOException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.shizuku.manager.module.update.AppUpdateInstaller
import moe.shizuku.manager.module.update.ModuleInstaller
import moe.shizuku.manager.security.safety.AntivirusVerdict
import moe.shizuku.manager.security.safety.PluginAntivirusScanner
import moe.shizuku.manager.security.safety.PluginScanReport
import moe.shizuku.manager.utils.ApkUtils.uninstallPackage
import moe.shizuku.manager.utils.CustomTabsHelper
import moe.shizuku.manager.utils.ShizukuStateMachine
import java.io.File
import java.util.Locale

sealed interface PluginOperationResult {
    data class Message(val text: String, val success: Boolean = true) : PluginOperationResult
    data class NeedsUserAction(
        val intent: Intent?,
        val fallbackMessage: String? = null,
        val pendingPackageName: String? = null,
        val pendingPluginName: String? = null
    ) : PluginOperationResult
    data class OpenedWebUi(val moduleId: String) : PluginOperationResult
    data class OpenedBrowser(val url: String) : PluginOperationResult
}

sealed interface PreparedPluginScan {
    data class Scanned(
        val stagedFile: File,
        val plugin: LabPluginDefinition,
        val report: PluginScanReport,
    ) : PreparedPluginScan

    data class FallbackBrowser(val url: String) : PreparedPluginScan
    data class InstalledDirectly(val message: String, val success: Boolean = true) : PreparedPluginScan
    data class Error(val message: String) : PreparedPluginScan
}

/**
 * Discovers, installs, launches, toggles, and uninstalls Labs plugins across both
 * bundled first-party features, standalone companion APKs, and ADB Modules.
 */
object LabPluginManager {

    /**
     * System APKs must not be exposed to the swipe-to-uninstall gesture. A failed package
     * lookup is treated conservatively as non-uninstallable; ADB modules have no package name.
     */
    fun isSystemPackage(context: Context, plugin: LabPlugin): Boolean {
        val packageName = plugin.definition.packageName ?: return false
        return runCatching {
            val flags = context.packageManager.getApplicationInfo(packageName, 0).flags
            flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        }.getOrDefault(true)
    }

    private const val TAG = "LabPluginManager"
    private const val FIRST_PARTY_REPO = "krishna3163/OmniShizuku-Labs"
    private val FIRST_PARTY_REPOS = setOf("krishna3163/omnishizuku-labs", "krishna3163/omnishizuku")
    private const val REMOTE_LABS_CACHE_FILE = "labs_remote_store_cache.json"
    private const val REMOTE_LABS_TTL_MS = 6L * 60L * 60L * 1000L
    private val storeJson = Json { ignoreUnknownKeys = true }

    suspend fun loadPlugins(context: Context): List<LabPlugin> = withContext(Dispatchers.IO) {
        val hiddenCurated = LabPluginStore.loadHiddenCuratedIds(context)
        val cachedRemote = loadCachedRemoteLabs(context)
        val bundledAndCuratedIds = BuiltInPluginCatalog.curated.mapTo(mutableSetOf()) { it.id }
        val curated = (BuiltInPluginCatalog.curated + cachedRemote.filterNot { it.id in bundledAndCuratedIds })
            .filterNot { it.id in hiddenCurated }
        val custom = LabPluginStore.loadCustom(context)
        val manifestPlugins = discoverManifestPlugins(context)
        val adbModules = runCatching { AdbModuleManager.listModules(context) }.getOrDefault(emptyList())
        val adbById = adbModules.associateBy { it.id.lowercase(Locale.ROOT) }

        val mergedDefs = mergeDefinitions(
            curated = curated,
            custom = custom,
            manifest = manifestPlugins,
            adbModules = adbModules
        ).filterNot(::isHiddenCatalogPlugin)

        mergedDefs.map { def ->
            resolvePluginState(context, def, adbById)
        }
    }

    /**
     * Fetches the latest Labs plugins & features from OmniShizuku-Labs store.json,
     * persists them locally for fast offline access, and avoids spamming GitHub within TTL.
     */
    suspend fun syncRemoteLabsCatalog(
        context: Context,
        forceRefresh: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val cacheFile = File(context.filesDir, REMOTE_LABS_CACHE_FILE)
        val ageMs = System.currentTimeMillis() - cacheFile.lastModified()
        if (!forceRefresh && cacheFile.isFile && cacheFile.length() > 2 && ageMs in 0 until REMOTE_LABS_TTL_MS) {
            return@withContext false
        }
        val raw = runCatching {
            ModuleCatalog.download(LabsPluginStoreCatalog.OMNISHIZUKU_LABS_STORE_URL).toString(Charsets.UTF_8)
        }.getOrNull() ?: return@withContext false

        val valid = runCatching {
            storeJson.decodeFromString(ListSerializer(StorePluginRecord.serializer()), raw)
        }.getOrNull() ?: return@withContext false

        if (valid.isNotEmpty()) {
            runCatching { cacheFile.writeText(raw, Charsets.UTF_8) }
            return@withContext true
        }
        false
    }

    private fun loadCachedRemoteLabs(context: Context): List<LabPluginDefinition> {
        val cacheFile = File(context.filesDir, REMOTE_LABS_CACHE_FILE)
        if (!cacheFile.isFile) return emptyList()
        return runCatching {
            val raw = cacheFile.readText(Charsets.UTF_8)
            storeJson.decodeFromString(ListSerializer(StorePluginRecord.serializer()), raw)
                .map { LabsPluginStoreCatalog.fromRecord(it).toLabPluginDefinition() }
                .filterNot(::isHiddenCatalogPlugin)
        }.getOrDefault(emptyList())
    }

    private fun isHiddenCatalogPlugin(def: LabPluginDefinition): Boolean {
        val pkg = def.packageName?.lowercase(Locale.ROOT)
        return def.id == "plugin.wallyou" ||
            pkg == "com.krishna.omnishizuku.plugin.wallyou" ||
            pkg == "com.bnyro.wallpaper"
    }

    /**
     * Queries installed apps implementing [OmniPluginContract.ACTION_LAB_PLUGIN].
     */
    @Suppress("DEPRECATION")
    fun discoverManifestPlugins(context: Context): List<LabPluginDefinition> {
        val pm = context.packageManager
        val intent = Intent(OmniPluginContract.ACTION_LAB_PLUGIN)
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                pm.queryIntentActivities(intent, PackageManager.GET_META_DATA)
            }
        }.getOrDefault(emptyList())

        return resolved.mapNotNull { info ->
            val activityInfo = info.activityInfo ?: return@mapNotNull null
            val pkg = activityInfo.packageName ?: return@mapNotNull null
            if (pkg == context.packageName) return@mapNotNull null

            val meta = activityInfo.metaData
            val id = meta?.getString(OmniPluginContract.META_PLUGIN_ID)?.takeIf { it.isNotBlank() }
                ?: "manifest.$pkg"
            if (id == "plugin.wallyou" || pkg == "com.krishna.omnishizuku.plugin.wallyou" || pkg == "com.bnyro.wallpaper") {
                return@mapNotNull null
            }
            val name = meta?.getString(OmniPluginContract.META_PLUGIN_NAME)?.takeIf { it.isNotBlank() }
                ?: info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() }
                ?: pkg
            val desc = meta?.getString(OmniPluginContract.META_PLUGIN_DESCRIPTION)?.takeIf { it.isNotBlank() }
                ?: "Installed OmniShizuku plugin app ($pkg)"
            val cat = meta?.getString(OmniPluginContract.META_PLUGIN_CATEGORY)?.takeIf { it.isNotBlank() }
                ?: "Installed Plugins"
            val reqShizuku = meta?.getBoolean(OmniPluginContract.META_PLUGIN_REQUIRES_SHIZUKU, false) ?: false

            LabPluginDefinition(
                id = id,
                name = name,
                description = desc,
                kind = PluginKind.COMPANION_APK,
                packageName = pkg,
                category = cat,
                requiresShizuku = reqShizuku,
                curated = false,
                discoveredViaManifest = true,
            )
        }
    }

    internal fun mergeDefinitions(
        curated: List<LabPluginDefinition>,
        custom: List<LabPluginDefinition>,
        manifest: List<LabPluginDefinition>,
        adbModules: List<AdbModule>
    ): List<LabPluginDefinition> {
        val byKey = LinkedHashMap<String, LabPluginDefinition>()

        fun putIfAbsentOrEnrich(def: LabPluginDefinition) {
            val key = def.canonicalKey()
            val existing = byKey[key]
            if (existing == null) {
                byKey[key] = def
            } else if (def.discoveredViaManifest && !existing.discoveredViaManifest) {
                byKey[key] = existing.copy(discoveredViaManifest = true)
            }
        }

        curated.forEach(::putIfAbsentOrEnrich)
        custom.forEach(::putIfAbsentOrEnrich)
        manifest.forEach(::putIfAbsentOrEnrich)
        adbModules.forEach { mod ->
            putIfAbsentOrEnrich(
                LabPluginDefinition(
                    id = "adbmodule.${mod.id}",
                    name = mod.name,
                    description = mod.description?.takeIf { it.isNotBlank() } ?: "Installed ADB module plugin",
                    kind = PluginKind.ADB_MODULE,
                    moduleId = mod.id,
                    githubRepo = extractGitHubRepo(mod.url),
                    releaseUrl = mod.url,
                    category = "ADB Modules",
                    requiresShizuku = true,
                )
            )
        }
        return byKey.values.toList()
    }

    private fun bundledModulePrefs(context: Context) =
        context.getSharedPreferences("bundled_module_state", Context.MODE_PRIVATE)

    fun isBundledModuleEnabled(context: Context, moduleId: String): Boolean =
        bundledModulePrefs(context).getBoolean("enabled:$moduleId", true)

    fun setBundledModuleEnabled(context: Context, moduleId: String, enabled: Boolean) {
        bundledModulePrefs(context).edit().putBoolean("enabled:$moduleId", enabled).apply()
    }

    private fun resolvePluginState(
        context: Context,
        def: LabPluginDefinition,
        adbById: Map<String, AdbModule>
    ): LabPlugin {
        return when (def.kind) {
            PluginKind.COMPANION_APK -> {
                val bundledClass = def.componentClassName
                if (!bundledClass.isNullOrBlank()) {
                    val exists = runCatching {
                        context.packageManager.getActivityInfo(
                            android.content.ComponentName(context.packageName, bundledClass), 0
                        )
                    }.isSuccess
                    LabPlugin(
                        definition = def,
                        installed = exists,
                        enabled = exists && isBundledModuleEnabled(context, def.id),
                        installedVersion = if (exists) "bundled" else null,
                    )
                } else {
                    val pkg = def.packageName
                    val info = if (!pkg.isNullOrBlank()) getPackageInfoCompat(context, pkg) else null
                    LabPlugin(
                        definition = def,
                        installed = info != null,
                        enabled = info?.applicationInfo?.enabled ?: false,
                        installedVersion = info?.versionName,
                    )
                }
            }

            PluginKind.ADB_MODULE -> {
                val mod = def.moduleId?.lowercase(Locale.ROOT)?.let { adbById[it] }
                LabPlugin(
                    definition = def,
                    installed = mod != null,
                    enabled = mod?.enabled ?: false,
                    installedVersion = mod?.version,
                    adbModule = mod,
                )
            }
        }
    }

    suspend fun prepareAndScanPlugin(
        context: Context,
        plugin: LabPluginDefinition,
        onStatus: (String) -> Unit = {},
        onProgress: (Float?) -> Unit = {}
    ): PreparedPluginScan = withContext(Dispatchers.IO) {
        val safeBase = plugin.id.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val scanDir = File(context.cacheDir, "av_scan").apply { mkdirs() }

        when (plugin.kind) {
            PluginKind.COMPANION_APK -> {
                val downloadUrl = plugin.apkUrl?.takeIf { it.isNotBlank() } ?: run {
                    val repo = plugin.githubRepo?.takeIf { it.isNotBlank() }
                    if (repo != null) {
                        onStatus("Checking releases for $repo...")
                        val packageName = if (isFirstPartyPlugin(plugin)) plugin.packageName.orEmpty() else null
                        val latestAsset = try {
                            ModuleCatalog.latestRelease(repo)?.let {
                                selectBestApkAsset(it.assets, packageName)
                            }
                        } catch (e: ModuleCatalogException) {
                            Log.w(TAG, "Unable to fetch latest release for $repo: ${e.message}")
                            null
                        } catch (e: IOException) {
                            Log.w(TAG, "Unable to fetch latest release for $repo: ${e.message}")
                            null
                        } catch (e: SerializationException) {
                            Log.w(TAG, "Unable to parse latest release for $repo: ${e.message}")
                            null
                        }
                        latestAsset?.url ?: try {
                            ModuleCatalog.releases(repo).firstNotNullOfOrNull { rel ->
                                selectBestApkAsset(rel.assets, packageName)?.url
                            }
                        } catch (e: ModuleCatalogException) {
                            Log.w(TAG, "Unable to fetch releases for $repo: ${e.message}")
                            null
                        } catch (e: IOException) {
                            Log.w(TAG, "Unable to fetch releases for $repo: ${e.message}")
                            null
                        } catch (e: SerializationException) {
                            Log.w(TAG, "Unable to parse releases for $repo: ${e.message}")
                            null
                        }
                    } else null
                }
                if (downloadUrl.isNullOrBlank()) {
                    return@withContext fallbackForUnavailableApk(
                        plugin,
                        "No matching APK was found for ${plugin.name} in the latest release."
                    )
                }

                val stagedFile = File(scanDir, "$safeBase.apk")
                return@withContext runCatching {
                    onStatus("Downloading ${plugin.name} APK...")
                    onProgress(null)
                    ModuleCatalog.streamWithProgress(
                        url = downloadUrl,
                        onProgress = { read, total ->
                            onProgress(if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else null)
                        }
                    ) { input, _ ->
                        stagedFile.outputStream().use { out -> input.copyTo(out, bufferSize = 32768) }
                    }
                    onProgress(null)
                    onStatus("Scanning ${plugin.name} with Antivirus...")
                    val report = PluginAntivirusScanner.scanFile(context, stagedFile)
                    PreparedPluginScan.Scanned(stagedFile, plugin, report)
                }.getOrElse { err ->
                    stagedFile.delete()
                    fallbackForUnavailableApk(
                        plugin,
                        "${plugin.name} could not be downloaded or scanned: ${err.message ?: "Unknown error"}."
                    )
                }
            }

            PluginKind.ADB_MODULE -> {
                val zipUrl = plugin.zipUrl?.takeIf { it.isNotBlank() } ?: run {
                    val repo = LabPluginStore.normalizeGitHubRepo(plugin.githubRepo.orEmpty())
                    if (repo != null) {
                        onStatus("Checking release ZIP for $repo...")
                        try {
                            ModuleCatalog.latestRelease(repo)?.moduleZip?.url
                        } catch (e: ModuleCatalogException) {
                            Log.w(TAG, "Unable to fetch latest release ZIP for $repo: ${e.message}")
                            null
                        } catch (e: IOException) {
                            Log.w(TAG, "Unable to fetch latest release ZIP for $repo: ${e.message}")
                            null
                        } catch (e: SerializationException) {
                            Log.w(TAG, "Unable to parse latest release ZIP for $repo: ${e.message}")
                            null
                        }
                    } else null
                }

                if (!zipUrl.isNullOrBlank()) {
                    val stagedFile = File(scanDir, "$safeBase.zip")
                    return@withContext runCatching {
                        onStatus("Downloading ${plugin.name} ZIP...")
                        onProgress(null)
                        ModuleCatalog.streamWithProgress(
                            url = zipUrl,
                            onProgress = { read, total ->
                                onProgress(if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else null)
                            }
                        ) { input, _ ->
                            stagedFile.outputStream().use { out -> input.copyTo(out, bufferSize = 32768) }
                        }
                        onProgress(null)
                        onStatus("Scanning ${plugin.name} with Antivirus...")
                        val report = PluginAntivirusScanner.scanFile(context, stagedFile)
                        PreparedPluginScan.Scanned(stagedFile, plugin, report)
                    }.getOrElse { err ->
                        stagedFile.delete()
                        PreparedPluginScan.Error(err.message ?: "Download failed.")
                    }
                }

                // Fallback: build from GitHub source repo; AdbModuleManager.install enforces offline Antivirus scan.
                val repo = LabPluginStore.normalizeGitHubRepo(plugin.githubRepo.orEmpty())
                    ?: return@withContext PreparedPluginScan.Error("No module ZIP or GitHub repo provided.")
                val owner = repo.substringBefore('/')
                val repoName = repo.substringAfter('/')
                val id = plugin.moduleId?.takeIf { it.isNotBlank() } ?: repoName
                val result = runCatching {
                    ModuleInstaller.getInstance().installModule(
                        context = context,
                        moduleId = id,
                        owner = owner,
                        repo = repoName,
                        onLog = onStatus
                    )
                }.getOrElse { err ->
                    Result.failure(err)
                }
                return@withContext result.fold(
                    onSuccess = { mod -> PreparedPluginScan.InstalledDirectly("${mod.name} module scanned and installed.", true) },
                    onFailure = { err -> PreparedPluginScan.Error(err.message ?: "Module install failed.") }
                )
            }
        }
    }

    suspend fun prepareAndScanLocalUri(
        context: Context,
        uri: Uri,
        displayName: String = uri.lastPathSegment ?: "plugin.zip"
    ): PreparedPluginScan = withContext(Dispatchers.IO) {
        val fallbackName = if (displayName.endsWith(".apk", ignoreCase = true) ||
            displayName.endsWith(".zip", ignoreCase = true)
        ) displayName else "$displayName.zip"

        val staged = PluginAntivirusScanner.stageUriToCache(context, uri, fallbackName)
            ?: return@withContext PreparedPluginScan.Error("Unable to read selected plugin file.")

        val report = PluginAntivirusScanner.scanFile(context, staged)
        val kind = if (report.isApk) PluginKind.COMPANION_APK else PluginKind.ADB_MODULE
        val archiveMeta = if (report.isApk) readArchiveMeta(context, staged) else null
        val def = LabPluginDefinition(
            id = archiveMeta?.first?.let { "local.$it" } ?: "local.${staged.nameWithoutExtension}",
            name = archiveMeta?.second ?: fallbackName,
            description = if (archiveMeta?.first != null) {
                "Local plugin APK (${archiveMeta.first})"
            } else {
                "Local scanned file (${report.entriesScanned} archive entries)"
            },
            kind = kind,
            packageName = archiveMeta?.first,
            category = "Local Plugins",
            requiresShizuku = kind == PluginKind.ADB_MODULE,
        )
        PreparedPluginScan.Scanned(staged, def, report)
    }

    suspend fun installScannedFile(
        context: Context,
        scanned: PreparedPluginScan.Scanned,
        allowUnsafeOverride: Boolean = false,
        onStatus: (String) -> Unit = {}
    ): PluginOperationResult = withContext(Dispatchers.IO) {
        val file = scanned.stagedFile
        if (shouldBlockMaliciousInstall(scanned.report.verdict, allowUnsafeOverride)) {
            file.delete()
            val detail = scanned.report.findings.firstOrNull()?.detail ?: "Malicious payload detected"
            return@withContext PluginOperationResult.Message("Blocked by Antivirus: $detail", false)
        }

        val plugin = scanned.plugin
        if (scanned.report.isApk || plugin.kind == PluginKind.COMPANION_APK) {
            val archiveMeta = if (plugin.packageName.isNullOrBlank()) readArchiveMeta(context, file) else null
            val resolvedPlugin = if (archiveMeta?.first != null) {
                plugin.copy(
                    packageName = archiveMeta.first,
                    name = plugin.name.ifBlank { archiveMeta.second ?: archiveMeta.first }
                )
            } else {
                plugin
            }
            fun rememberApkInLabs() {
                val pkg = resolvedPlugin.packageName
                if (!pkg.isNullOrBlank() && BuiltInPluginCatalog.curated.none { it.canonicalKey() == resolvedPlugin.canonicalKey() }) {
                    LabPluginStore.upsertCustom(context, resolvedPlugin)
                }
            }

            val hasShell = ShizukuStateMachine.isRunning() ||
                runCatching { Shell.getShell().isRoot }.getOrDefault(false)
            Log.d(TAG, "Install plugin: hasShell=$hasShell (shizukuRunning=${ShizukuStateMachine.isRunning()}, isRoot=${runCatching { Shell.getShell().isRoot }.getOrDefault(false)})")
            if (hasShell) {
                var shellStaged: String? = null
                try {
                    onStatus("Installing ${resolvedPlugin.name} via privileged shell...")
                    val safeName = resolvedPlugin.id.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".apk"
                    shellStaged = file.inputStream().use { AppInstall.stage(it, safeName) }
                    if (shellStaged != null) {
                        when (val outcome = AppInstall.install(shellStaged, AppInstall.Options())) {
                            is AppInstall.Outcome.Done -> {
                                file.delete()
                                rememberApkInLabs()
                                Log.d(TAG, "Shell install succeeded for ${resolvedPlugin.name}")
                                return@withContext PluginOperationResult.Message("${resolvedPlugin.name} scanned and installed.")
                            }
                            is AppInstall.Outcome.Failed -> {
                                Log.w(TAG, "Shell APK install failed: ${outcome.message}")
                            }
                        }
                    } else {
                        Log.w(TAG, "Shell staging returned null for ${resolvedPlugin.name}")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Shell install error, falling back to system installer", e)
                } finally {
                    shellStaged?.let { runCatching { PrivilegedFiles.delete(it) } }
                }
            } else {
                Log.d(TAG, "No shell/root available, using system installer for ${resolvedPlugin.name}")
            }

            return@withContext try {
                onStatus("Opening Android package installer...")
                Log.d(TAG, "Starting system installer for ${resolvedPlugin.name}")
                when (val res = AppUpdateInstaller.install(context, file)) {
                    is AppUpdateInstaller.Result.Success -> {
                        file.delete()
                        rememberApkInLabs()
                        Log.d(TAG, "System installer success for ${resolvedPlugin.name}")
                        PluginOperationResult.Message("${resolvedPlugin.name} scanned and installed.")
                    }
                    is AppUpdateInstaller.Result.UserActionRequired -> {
                        rememberApkInLabs()
                        res.confirmIntent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        Log.d(TAG, "System installer requires user action for ${resolvedPlugin.name}")
                        PluginOperationResult.NeedsUserAction(
                            intent = res.confirmIntent,
                            fallbackMessage = "Confirm installation in Android installer. Plugin: ${resolvedPlugin.name}, Package: ${resolvedPlugin.packageName}",
                            pendingPackageName = resolvedPlugin.packageName,
                            pendingPluginName = resolvedPlugin.name
                        )
                    }
                    is AppUpdateInstaller.Result.Failed -> {
                        file.delete()
                        Log.w(TAG, "System installer failed for ${resolvedPlugin.name}: ${res.message}")
                        PluginOperationResult.Message("Install failed: ${res.message}", false)
                    }
                }
            } catch (e: Exception) {
                file.delete()
                Log.e(TAG, "System installer exception for ${resolvedPlugin.name}", e)
                PluginOperationResult.Message(e.message ?: "APK install failed.", false)
            }
        } else {
            return@withContext try {
                onStatus("Installing ${plugin.name} module...")
                val module = AdbModuleManager.install(
                    context = context,
                    uri = Uri.fromFile(file),
                    onLog = onStatus,
                    allowAntivirusOverride = allowUnsafeOverride
                )
                PluginOperationResult.Message("${module.name} module scanned and installed.")
            } catch (e: Exception) {
                PluginOperationResult.Message(e.message ?: "Module install failed.", false)
            } finally {
                file.delete()
            }
        }
    }

    suspend fun installPlugin(
        context: Context,
        plugin: LabPluginDefinition,
        onStatus: (String) -> Unit = {}
    ): PluginOperationResult = withContext(Dispatchers.IO) {
        // First, install any dependencies
        val dependencyResults = installDependencies(context, plugin, onStatus)
        if (dependencyResults.any { it is PluginOperationResult.Message && !it.success }) {
            val failed = dependencyResults.filterIsInstance<PluginOperationResult.Message>().first { !it.success }
            return@withContext failed
        }

        when (val prep = prepareAndScanPlugin(context, plugin, onStatus)) {
            is PreparedPluginScan.Scanned -> installScannedFile(context, prep, onStatus = onStatus)
            is PreparedPluginScan.FallbackBrowser -> PluginOperationResult.OpenedBrowser(prep.url)
            is PreparedPluginScan.InstalledDirectly -> PluginOperationResult.Message(prep.message, prep.success)
            is PreparedPluginScan.Error -> PluginOperationResult.Message(prep.message, false)
        }
    }

    /**
     * Installs all dependencies for a plugin before installing the plugin itself.
     * Returns a list of results for each dependency installation.
     */
    private suspend fun installDependencies(
        context: Context,
        plugin: LabPluginDefinition,
        onStatus: (String) -> Unit
    ): List<PluginOperationResult> = withContext(Dispatchers.IO) {
        val allDefs = loadPlugins(context).map { it.definition }
        val defsById = allDefs.associateBy { it.id }

        plugin.dependencies.mapNotNull { depId ->
            defsById[depId]?.let { depDef ->
                if (isPluginInstalled(context, depDef)) {
                    onStatus("Dependency ${depDef.name} already installed")
                    PluginOperationResult.Message("${depDef.name} already installed.", true)
                } else {
                    onStatus("Installing dependency: ${depDef.name}...")
                    installPlugin(context, depDef, onStatus)
                }
            }
        }
    }

    private suspend fun isPluginInstalled(context: Context, def: LabPluginDefinition): Boolean {
        if (!def.componentClassName.isNullOrBlank()) {
            return runCatching {
                context.packageManager.getActivityInfo(
                    android.content.ComponentName(context.packageName, def.componentClassName), 0
                )
            }.isSuccess
        }
        return when (def.kind) {
            PluginKind.COMPANION_APK -> {
                def.packageName?.let { pkg ->
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0)) != null
                        } else {
                            @Suppress("DEPRECATION")
                            context.packageManager.getPackageInfo(pkg, 0) != null
                        }
                    }.getOrDefault(false)
                } ?: false
            }
            PluginKind.ADB_MODULE -> {
                def.moduleId?.let { moduleId ->
                    runCatching { AdbModuleManager.listModules(context) }.getOrDefault(emptyList())
                        .any { it.id.equals(moduleId, ignoreCase = true) }
                } ?: false
            }
        }
    }

    suspend fun launchPlugin(
        context: Context,
        plugin: LabPlugin,
        extras: Map<String, String> = emptyMap()
    ): PluginOperationResult {
        if (!plugin.installed) {
            return installPlugin(context, plugin.definition)
        }
        val bundledClass = plugin.definition.componentClassName
        if (!bundledClass.isNullOrBlank()) {
            if (!plugin.enabled) {
                return PluginOperationResult.Message("Enable this bundled feature before opening it.", false)
            }
            val intent = Intent().setClassName(context.packageName, bundledClass)
                .apply { extras.forEach { (key, value) -> putExtra(key, value) } }
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching { context.startActivity(intent); true }.getOrDefault(false)
            return if (launched) {
                PluginUsageStore.markUsed(context, plugin.id)
                PluginOperationResult.Message("", true)
            } else {
                PluginOperationResult.Message("Failed to open bundled feature " + plugin.name + ".", false)
            }
        }
        return when (plugin.kind) {
            PluginKind.ADB_MODULE -> {
                val mod = plugin.adbModule
                    ?: return PluginOperationResult.Message("Module is missing on disk.", false)
                when {
                    mod.hasWebUi -> {
                        PluginUsageStore.markUsed(context, plugin.id)
                        PluginOperationResult.OpenedWebUi(mod.id)
                    }
                    mod.hasAction -> {
                        val res = AdbModuleManager.runAction(mod)
                        if (res.exitCode == 0) PluginUsageStore.markUsed(context, plugin.id)
                        PluginOperationResult.Message(res.combinedOutput, res.exitCode == 0)
                    }
                    else -> {
                        PluginUsageStore.markUsed(context, plugin.id)
                        PluginOperationResult.Message("${mod.name} is installed in Modules tab.", true)
                    }
                }
            }

            PluginKind.COMPANION_APK -> {
                val pkg = plugin.definition.packageName
                    ?: return PluginOperationResult.Message("Missing package name.", false)
                val pm = context.packageManager
                val pluginIntent = Intent(OmniPluginContract.ACTION_LAB_PLUGIN)
                    .setPackage(pkg)
                    .putExtra(OmniPluginContract.EXTRA_CALLER_PACKAGE, context.packageName)
                    .putExtra(OmniPluginContract.EXTRA_SHIZUKU_READY, ShizukuStateMachine.isRunning())
                    .apply { extras.forEach { (k, v) -> putExtra(k, v) } }
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

                var launchIntent = if (pluginIntent.resolveActivity(pm) != null) {
                    pluginIntent
                } else {
                    pm.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }

                // If the companion APK was hidden / disabled from the app drawer (e.g. ShizuCallRecorder),
                // re-enable it cleanly via Shizuku or Root before resolving its launch intent again.
                if (launchIntent == null) {
                    withContext(Dispatchers.IO) {
                        val pkgQuoted = moe.shizuku.manager.utils.shellQuote(pkg)
                        val cmd = "pm unhide $pkgQuoted >/dev/null 2>&1; pm enable --user 0 $pkgQuoted >/dev/null 2>&1 || pm enable $pkgQuoted >/dev/null 2>&1"
                        if (ShizukuStateMachine.isRunning()) {
                            runCatching {
                                val binder = rikka.shizuku.Shizuku.getBinder()
                                if (binder != null) {
                                    val svc = moe.shizuku.server.IShizukuService.Stub.asInterface(binder)
                                    svc.newProcess(arrayOf("sh", "-c", cmd), null, null)?.waitFor()
                                }
                            }
                        } else if (runCatching { Shell.getShell().isRoot }.getOrDefault(false)) {
                            runCatching { Shell.cmd(cmd).exec() }
                        }
                    }
                    launchIntent = if (pluginIntent.resolveActivity(pm) != null) {
                        pluginIntent
                    } else {
                        pm.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }

                if (launchIntent == null) {
                    return PluginOperationResult.Message("Could not launch $pkg. Make sure Shizuku is running if the app was hidden from drawer.", false)
                }
                val launched = runCatching {
                    context.startActivity(launchIntent)
                    true
                }.getOrDefault(false)
                if (launched) {
                    PluginUsageStore.markUsed(context, plugin.id)
                    PluginOperationResult.Message("", true)
                } else {
                    PluginOperationResult.Message("Failed to open ${plugin.name}.", false)
                }
            }
        }
    }

    suspend fun uninstallPlugin(context: Context, plugin: LabPlugin): PluginOperationResult =
        withContext(Dispatchers.IO) {
            if (plugin.definition.componentClassName != null) {
                LabPluginStore.setCuratedHidden(context, plugin.id, true)
                return@withContext PluginOperationResult.Message(
                    "Bundled features cannot be uninstalled separately. Disable or hide this feature instead."
                )
            }
            when (plugin.kind) {
                PluginKind.ADB_MODULE -> {
                    val mod = plugin.adbModule
                    if (mod != null) {
                        AdbModuleManager.delete(mod)
                        PluginOperationResult.Message("${plugin.name} uninstalled.")
                    } else {
                        LabPluginStore.removeCustom(context, plugin.id)
                        PluginOperationResult.Message("${plugin.name} removed.")
                    }
                }

                PluginKind.COMPANION_APK -> {
                    val pkg = plugin.definition.packageName
                    if (pkg.isNullOrBlank() || !plugin.installed) {
                        if (plugin.definition.curated) {
                            LabPluginStore.setCuratedHidden(context, plugin.id, true)
                        } else {
                            LabPluginStore.removeCustom(context, plugin.id)
                        }
                        return@withContext PluginOperationResult.Message("${plugin.name} removed.")
                    }

                    val hasShell = ShizukuStateMachine.isRunning() ||
                        runCatching { Shell.getShell().isRoot }.getOrDefault(false)
                    if (hasShell && PackageTools.uninstallForUser(context, pkg)) {
                        return@withContext PluginOperationResult.Message("${plugin.name} uninstalled.")
                    }

                    withContext(Dispatchers.Main) {
                        runCatching {
                            context.uninstallPackage(pkg)
                            PluginOperationResult.Message("Confirm uninstall for ${plugin.name}.")
                        }.getOrElse { err ->
                            PluginOperationResult.Message(err.message ?: "Uninstall failed.", false)
                        }
                    }
                }
            }
        }

    fun handleResultInUi(
        context: Context,
        result: PluginOperationResult,
        onOpenModuleWebUi: (String) -> Unit
    ): String? = when (result) {
        is PluginOperationResult.OpenedWebUi -> {
            onOpenModuleWebUi(result.moduleId)
            null
        }
        is PluginOperationResult.OpenedBrowser -> {
            CustomTabsHelper.launchUrlOrCopy(context, result.url)
            null
        }
        is PluginOperationResult.NeedsUserAction -> {
            result.intent?.let { intent ->
                if (context !is android.app.Activity) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }
            }
            // Return a message indicating user action is needed
            // The caller should track pending install and check on resume
            result.fallbackMessage ?: "Confirm installation in Android installer."
        }
        is PluginOperationResult.Message -> result.text.takeIf { it.isNotBlank() }
    }

    /**
     * Checks if a package that was pending installation (via system installer user confirmation)
     * is now installed. Returns the package name if installed, null otherwise.
     */
    fun checkPendingInstall(context: Context, packageName: String): Boolean {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0)) != null
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0) != null
            }
        } catch (e: Exception) {
            false
        }
    }

    internal fun selectBestApkAsset(assets: List<ReleaseAsset>, packageName: String? = null): ReleaseAsset? {
        val releaseApks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        val apks = if (packageName == null) {
            releaseApks
        } else {
            val packageSuffix = packageName
                .substringAfterLast('.')
                .lowercase(Locale.ROOT)
                .takeIf { it.isNotBlank() }
                ?: return null
            releaseApks.filter { asset ->
                packageSuffix in asset.name
                    .lowercase(Locale.ROOT)
                    .split(Regex("[^a-z0-9]+"))
            }
        }
        if (apks.isEmpty()) return null
        return apks.firstOrNull {
            val lower = it.name.lowercase(Locale.ROOT)
            ("universal" in lower || "arm64" in lower) && "debug" !in lower
        } ?: apks.firstOrNull { "debug" !in it.name.lowercase(Locale.ROOT) }
            ?: apks.first()
    }

    internal fun fallbackForUnavailableApk(
        plugin: LabPluginDefinition,
        message: String
    ): PreparedPluginScan {
        if (isFirstPartyPlugin(plugin)) {
            return PreparedPluginScan.Error(
                "$message Use Manage Labs Plugins -> Scan ZIP / APK to install the downloaded plugin APK."
            )
        }

        val url = plugin.releaseUrl ?: plugin.githubRepo?.let { "https://github.com/$it/releases" }
        return if (!url.isNullOrBlank()) PreparedPluginScan.FallbackBrowser(url)
        else PreparedPluginScan.Error(message)
    }

    private fun isFirstPartyPlugin(plugin: LabPluginDefinition): Boolean =
        plugin.githubRepo
            ?.let { LabPluginStore.normalizeGitHubRepo(it)?.lowercase(Locale.ROOT) } in FIRST_PARTY_REPOS

    internal fun extractGitHubRepo(url: String?): String? =
        url?.let { LabPluginStore.normalizeGitHubRepo(it) }

    internal fun shouldBlockMaliciousInstall(
        verdict: AntivirusVerdict,
        allowUnsafeOverride: Boolean
    ): Boolean = verdict == AntivirusVerdict.MALICIOUS && !allowUnsafeOverride

    internal fun sortForDisplay(plugins: List<LabPlugin>): List<LabPlugin> =
        plugins.sortedWith(compareByDescending<LabPlugin> { it.installed }.thenBy { it.name.lowercase(Locale.ROOT) })

    @Suppress("DEPRECATION")
    private fun readArchiveMeta(context: Context, apkFile: File): Pair<String, String?>? = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
        } else {
            pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
        } ?: return@runCatching null
        val pkg = info.packageName?.takeIf { it.isNotBlank() } ?: return@runCatching null
        val label = info.applicationInfo?.apply {
            sourceDir = apkFile.absolutePath
            publicSourceDir = apkFile.absolutePath
        }?.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() }
        pkg to label
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun getPackageInfoCompat(context: Context, packageName: String) =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                context.packageManager.getPackageInfo(packageName, 0)
            }
        }.getOrNull()
}
