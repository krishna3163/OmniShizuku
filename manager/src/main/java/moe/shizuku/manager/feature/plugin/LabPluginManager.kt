package moe.shizuku.manager.feature.plugin

import android.content.Context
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
import moe.shizuku.manager.module.ReleaseAsset
import moe.shizuku.manager.module.update.AppUpdateInstaller
import moe.shizuku.manager.module.update.ModuleInstaller
import moe.shizuku.manager.utils.ApkUtils.uninstallPackage
import moe.shizuku.manager.utils.CustomTabsHelper
import moe.shizuku.manager.utils.ShizukuStateMachine
import java.io.File
import java.util.Locale

sealed interface PluginOperationResult {
    data class Message(val text: String, val success: Boolean = true) : PluginOperationResult
    data class NeedsUserAction(val intent: Intent?, val fallbackMessage: String? = null) : PluginOperationResult
    data class OpenedWebUi(val moduleId: String) : PluginOperationResult
    data class OpenedBrowser(val url: String) : PluginOperationResult
}

/**
 * Discovers, installs, launches, toggles, and uninstalls Labs plugins across both
 * standalone plugin APKs ([PluginKind.COMPANION_APK]) and ADB Modules ([PluginKind.ADB_MODULE]).
 */
object LabPluginManager {

    private const val TAG = "LabPluginManager"

    suspend fun loadPlugins(context: Context): List<LabPlugin> = withContext(Dispatchers.IO) {
        val hiddenCurated = LabPluginStore.loadHiddenCuratedIds(context)
        val curated = BuiltInPluginCatalog.curated.filterNot { it.id in hiddenCurated }
        val custom = LabPluginStore.loadCustom(context)
        val manifestPlugins = discoverManifestPlugins(context)
        val adbModules = runCatching { AdbModuleManager.listModules(context) }.getOrDefault(emptyList())
        val adbById = adbModules.associateBy { it.id.lowercase(Locale.ROOT) }

        val mergedDefs = mergeDefinitions(
            curated = curated,
            custom = custom,
            manifest = manifestPlugins,
            adbModules = adbModules
        )

        mergedDefs.map { def ->
            resolvePluginState(context, def, adbById)
        }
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

    private fun resolvePluginState(
        context: Context,
        def: LabPluginDefinition,
        adbById: Map<String, AdbModule>
    ): LabPlugin {
        return when (def.kind) {
            PluginKind.COMPANION_APK -> {
                val pkg = def.packageName
                val info = if (!pkg.isNullOrBlank()) getPackageInfoCompat(context, pkg) else null
                LabPlugin(
                    definition = def,
                    installed = info != null,
                    enabled = info?.applicationInfo?.enabled ?: false,
                    installedVersion = info?.versionName,
                )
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

    suspend fun installPlugin(
        context: Context,
        plugin: LabPluginDefinition,
        onStatus: (String) -> Unit = {}
    ): PluginOperationResult = withContext(Dispatchers.IO) {
        when (plugin.kind) {
            PluginKind.COMPANION_APK -> installApkPlugin(context, plugin, onStatus)
            PluginKind.ADB_MODULE -> installAdbModulePlugin(context, plugin, onStatus)
        }
    }

    private suspend fun installApkPlugin(
        context: Context,
        plugin: LabPluginDefinition,
        onStatus: (String) -> Unit
    ): PluginOperationResult {
        val downloadUrl = plugin.apkUrl?.takeIf { it.isNotBlank() } ?: run {
            val repo = plugin.githubRepo?.takeIf { it.isNotBlank() }
            if (repo != null) {
                onStatus("Checking latest release for $repo...")
                val release = ModuleCatalog.latestRelease(repo)
                selectBestApkAsset(release?.assets.orEmpty())?.url
            } else {
                null
            }
        }

        if (downloadUrl.isNullOrBlank()) {
            val url = plugin.releaseUrl
                ?: plugin.githubRepo?.let { "https://github.com/$it/releases" }
                ?: return PluginOperationResult.Message("No APK download source configured for ${plugin.name}.", false)
            return PluginOperationResult.OpenedBrowser(url)
        }

        val hasShell = ShizukuStateMachine.isRunning() ||
            runCatching { Shell.getShell().isRoot }.getOrDefault(false)

        if (hasShell) {
            var staged: String? = null
            try {
                onStatus("Downloading ${plugin.name} APK...")
                val safeName = plugin.id.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".apk"
                staged = ModuleCatalog.stream(downloadUrl) { body ->
                    AppInstall.stage(body, safeName)
                } ?: return PluginOperationResult.Message("Failed to stage downloaded APK.", false)

                onStatus("Installing ${plugin.name} via privileged shell...")
                return when (val outcome = AppInstall.install(staged, AppInstall.Options())) {
                    is AppInstall.Outcome.Done ->
                        PluginOperationResult.Message("${plugin.name} installed.")
                    is AppInstall.Outcome.Failed ->
                        PluginOperationResult.Message(outcome.message, false)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Shell plugin install failed for ${plugin.name}, falling back", e)
            } finally {
                staged?.let { runCatching { PrivilegedFiles.delete(it) } }
            }
        }

        val pluginCache = File(context.cacheDir, "plugins").apply { mkdirs() }
        val safeFile = File(pluginCache, "${plugin.id.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk")
        return try {
            onStatus("Downloading ${plugin.name} APK...")
            ModuleCatalog.stream(downloadUrl) { input ->
                safeFile.outputStream().use { out -> input.copyTo(out) }
            }
            onStatus("Launching package installer...")
            when (val res = AppUpdateInstaller.install(context, safeFile)) {
                is AppUpdateInstaller.Result.Success -> {
                    safeFile.delete()
                    PluginOperationResult.Message("${plugin.name} installed.")
                }
                is AppUpdateInstaller.Result.UserActionRequired -> {
                    res.confirmIntent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    PluginOperationResult.NeedsUserAction(
                        intent = res.confirmIntent,
                        fallbackMessage = "Confirm installation in the Android installer."
                    )
                }
                is AppUpdateInstaller.Result.Failed -> {
                    safeFile.delete()
                    PluginOperationResult.Message("Install failed: ${res.message}", false)
                }
            }
        } catch (e: Exception) {
            safeFile.delete()
            val fallbackUrl = plugin.releaseUrl ?: plugin.githubRepo?.let { "https://github.com/$it/releases" }
            if (!fallbackUrl.isNullOrBlank()) {
                PluginOperationResult.OpenedBrowser(fallbackUrl)
            } else {
                PluginOperationResult.Message(e.message ?: "Plugin install failed.", false)
            }
        }
    }

    private suspend fun installAdbModulePlugin(
        context: Context,
        plugin: LabPluginDefinition,
        onStatus: (String) -> Unit
    ): PluginOperationResult {
        val zipUrl = plugin.zipUrl?.takeIf { it.isNotBlank() }
        if (zipUrl != null) {
            val pluginCache = File(context.cacheDir, "plugins").apply { mkdirs() }
            val tempZip = File(pluginCache, "${plugin.id.replace(Regex("[^A-Za-z0-9._-]"), "_")}.zip")
            return try {
                onStatus("Downloading ${plugin.name} module ZIP...")
                ModuleCatalog.stream(zipUrl) { input ->
                    tempZip.outputStream().use { out -> input.copyTo(out) }
                }
                onStatus("Installing module...")
                val module = AdbModuleManager.install(context, Uri.fromFile(tempZip), onLog = onStatus)
                PluginOperationResult.Message("${module.name} module installed.")
            } catch (e: Exception) {
                PluginOperationResult.Message(e.message ?: "Module install failed.", false)
            } finally {
                tempZip.delete()
            }
        }

        val repo = LabPluginStore.normalizeGitHubRepo(plugin.githubRepo.orEmpty())
            ?: return PluginOperationResult.Message("No module ZIP or GitHub repo provided.", false)
        val owner = repo.substringBefore('/')
        val repoName = repo.substringAfter('/')
        val id = plugin.moduleId?.takeIf { it.isNotBlank() } ?: repoName
        val result = ModuleInstaller.getInstance().installModule(
            context = context,
            moduleId = id,
            owner = owner,
            repo = repoName,
            onLog = onStatus
        )
        return result.fold(
            onSuccess = { mod -> PluginOperationResult.Message("${mod.name} module installed.") },
            onFailure = { err -> PluginOperationResult.Message(err.message ?: "Module install failed.", false) }
        )
    }

    suspend fun launchPlugin(context: Context, plugin: LabPlugin): PluginOperationResult {
        if (!plugin.installed) {
            return installPlugin(context, plugin.definition)
        }
        return when (plugin.kind) {
            PluginKind.ADB_MODULE -> {
                val mod = plugin.adbModule
                    ?: return PluginOperationResult.Message("Module is missing on disk.", false)
                when {
                    mod.hasWebUi -> PluginOperationResult.OpenedWebUi(mod.id)
                    mod.hasAction -> {
                        val res = AdbModuleManager.runAction(mod)
                        PluginOperationResult.Message(res.combinedOutput, res.exitCode == 0)
                    }
                    else -> PluginOperationResult.Message("${mod.name} is installed in Modules tab.", true)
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
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

                val launchIntent = if (pluginIntent.resolveActivity(pm) != null) {
                    pluginIntent
                } else {
                    pm.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }

                if (launchIntent == null) {
                    return PluginOperationResult.Message("Could not launch $pkg.", false)
                }
                val launched = runCatching {
                    context.startActivity(launchIntent)
                    true
                }.getOrDefault(false)
                if (launched) {
                    PluginOperationResult.Message("", true)
                } else {
                    PluginOperationResult.Message("Failed to open ${plugin.name}.", false)
                }
            }
        }
    }

    suspend fun uninstallPlugin(context: Context, plugin: LabPlugin): PluginOperationResult =
        withContext(Dispatchers.IO) {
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
                runCatching { context.startActivity(intent) }
            }
            result.fallbackMessage
        }
        is PluginOperationResult.Message -> result.text.takeIf { it.isNotBlank() }
    }

    internal fun selectBestApkAsset(assets: List<ReleaseAsset>): ReleaseAsset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null
        return apks.firstOrNull {
            val lower = it.name.lowercase(Locale.ROOT)
            ("universal" in lower || "arm64" in lower) && "debug" !in lower
        } ?: apks.firstOrNull { "debug" !in it.name.lowercase(Locale.ROOT) }
            ?: apks.first()
    }

    internal fun extractGitHubRepo(url: String?): String? =
        url?.let { LabPluginStore.normalizeGitHubRepo(it) }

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
