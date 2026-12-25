package moe.shizuku.manager.module

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.BufferedInputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.shizuku.manager.module.update.ModuleInstaller
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

object AdbModuleManager {

    private const val MODULES_DIR = "adb_modules"
    private const val DISABLE_FILE = "disable"
    private const val MAX_OUTPUT_CHARS = 48 * 1024
    private const val MAX_EXTRACTED_BYTES = 32L * 1024L * 1024L
    private const val MAX_ENTRY_COUNT = 512
    private const val SCRIPT_TIMEOUT_SECONDS = 60L
    @Volatile
    private var servicesStartedForBinder = false

    private val idRegex = Regex("[A-Za-z][A-Za-z0-9._-]{1,63}")
    private val installMutexes = ConcurrentHashMap<String, Mutex>()

    // Process-wide scope so downloads, ZIP installs, and module scripts are never
    // cancelled when a Composable dialog/screen leaves the composition.
    val operationScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }

    private val _modulesReloadTick = MutableStateFlow(0)
    val modulesReloadTick: StateFlow<Int> = _modulesReloadTick.asStateFlow()

    fun notifyModulesChanged() {
        _modulesReloadTick.value = _modulesReloadTick.value + 1
    }

    fun cleanupStagingDirs(context: Context) {
        modulesRoot(context).listFiles { file ->
            file.isDirectory && file.name.startsWith(".") && file.name.endsWith(".installing")
        }?.forEach { it.deleteRecursively() }
    }

    enum class ConsoleKind {
        INSTALL,
        ACTION,
        SERVICE
    }

    // Live output for streaming module actions and installations (KernelSU Next style)
    private val _liveOutput = MutableStateFlow<LiveModuleOutput?>(null)
    val liveOutput: StateFlow<LiveModuleOutput?> = _liveOutput.asStateFlow()
    private val sessionLogLock = Any()
    private val sessionLogBuffer = StringBuilder()

    data class LiveModuleOutput(
        val moduleId: String,
        val moduleName: String,
        val text: String,
        val running: Boolean,
        val kind: ConsoleKind = ConsoleKind.ACTION,
        val subtitle: String = "",
        val progress: Float? = null,
        val succeeded: Boolean = false,
        val exitCode: Int? = null,
        val module: AdbModule? = null
    )

    fun modulesRoot(context: Context): File {
        val filesDir = context.filesDir
        filesDir.parentFile?.apply {
            setReadable(true, false)
            setExecutable(true, false)
        }
        filesDir.apply {
            mkdirs()
            setReadable(true, false)
            setExecutable(true, false)
        }
        return File(filesDir, MODULES_DIR).apply {
            mkdirs()
            setReadable(true, false)
            setExecutable(true, false)
        }
    }

    suspend fun listModules(context: Context): List<AdbModule> = withContext(Dispatchers.IO) {
        modulesRoot(context)
            .listFiles { file -> file.isDirectory && !file.name.startsWith(".") }
            ?.mapNotNull(::readModule)
            ?.sortedWith(compareBy<AdbModule> { !it.enabled }.thenBy { it.name.lowercase(Locale.ROOT) })
            .orEmpty()
    }

    suspend fun install(
        context: Context,
        uri: Uri,
        onLog: (String) -> Unit = {},
        onProgress: (Float?) -> Unit = {},
        allowAntivirusOverride: Boolean = false
    ): AdbModule = withContext(Dispatchers.IO) {
        cleanupStagingDirs(context)
        val temp = File.createTempFile("adb_module_", ".zip", context.cacheDir)
        try {
            onLog("- Copying archive to staging cache...")
            val inputStream = if (uri.scheme.equals("file", ignoreCase = true)) {
                uri.path?.let { File(it).takeIf(File::isFile)?.inputStream() }
            } else {
                context.contentResolver.openInputStream(uri)
            }
            inputStream?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Unable to read selected ZIP file.")

            onLog("- Running antivirus security scan...")
            val avReport = moe.shizuku.manager.security.safety.PluginAntivirusScanner.scanFileSync(context, temp)
            if (avReport.verdict == moe.shizuku.manager.security.safety.AntivirusVerdict.MALICIOUS) {
                val reason = avReport.findings.firstOrNull()?.detail ?: "Blocked malicious archive"
                if (!allowAntivirusOverride) {
                    onLog("! Antivirus blocked install: $reason")
                    error("Antivirus blocked unsafe module: $reason")
                }
                onLog("! Antivirus threat warning overridden by user: $reason")
            } else if (avReport.verdict == moe.shizuku.manager.security.safety.AntivirusVerdict.SUSPICIOUS) {
                onLog("- Antivirus scan: ${avReport.findings.size} warning(s) reviewed.")
            }
            if (avReport.verdict == moe.shizuku.manager.security.safety.AntivirusVerdict.SUSPICIOUS) {
                onLog("! Antivirus warnings (${avReport.findings.size}); review findings carefully.")
            } else {
                onLog("- Antivirus scan clean (${avReport.entriesScanned} entries verified).")
            }

            ZipFile(temp).use { zip ->
                val allEntries = zip.entries().asSequence().toList()
                onLog("- Opening ZIP archive (${allEntries.size} entries)...")
                val propEntry = allEntries.firstOrNull {
                    !it.isDirectory && it.name.replace('\\', '/').trim('/') == "module.prop"
                } ?: allEntries
                    .filter { !it.isDirectory && it.name.replace('\\', '/').trim('/').endsWith("/module.prop") }
                    .minByOrNull { it.name.count { ch -> ch == '/' || ch == '\\' } }
                    ?: error("module.prop is missing.")

                val propPath = propEntry.name.replace('\\', '/').trim('/')
                val rootPrefix = if (propPath == "module.prop") {
                    ""
                } else {
                    propPath.removeSuffix("module.prop")
                }

                val props = zip.getInputStream(propEntry).use { parseModuleProp(it.bufferedReader().readText()) }
                val rawId = props["id"]?.trim().orEmpty()
                val id = sanitizeModuleId(rawId)
                require(idRegex.matches(id)) { "Invalid module id: $rawId" }
                val propName = props["name"]?.trim().takeUnless { it.isNullOrEmpty() } ?: id
                val propVersion = props["version"]?.trim().takeUnless { it.isNullOrEmpty() } ?: "1.0"
                val propVersionCode = props["versioncode"]?.trim() ?: "1"
                val propAuthor = props["author"]?.trim().takeUnless { it.isNullOrEmpty() } ?: "Unknown"

                onLog("*********************************************************")
                onLog("* Name: $propName")
                onLog("* ID: $id")
                onLog("* Version: $propVersion ($propVersionCode)")
                onLog("* Author: $propAuthor")
                onLog("*********************************************************")
                onProgress(0.80f)

                val installedModule = installMutexes.getOrPut(id) { Mutex() }.withLock {
                    val modulesDir = modulesRoot(context)
                    val target = File(modulesDir, id)
                    val staging = File(modulesDir, ".$id.installing")
                    staging.deleteRecursively()
                    staging.mkdirs()
                    onLog("- Preparing staging directory .${id}.installing...")

                    var entryCount = 0
                    var extractedBytes = 0L
                    val totalEntries = allEntries.size.coerceAtLeast(1)
                    allEntries.forEachIndexed { idx, entry ->
                        val normalizedName = entry.name.replace('\\', '/').trim('/')
                        if (normalizedName.isBlank()) return@forEachIndexed
                        val relativeName = if (rootPrefix.isNotEmpty()) {
                            if (!normalizedName.startsWith(rootPrefix)) return@forEachIndexed
                            normalizedName.removePrefix(rootPrefix).trimStart('/')
                        } else {
                            normalizedName
                        }
                        if (relativeName.isBlank()) return@forEachIndexed

                        entryCount++
                        require(entryCount <= MAX_ENTRY_COUNT) { "Module ZIP has too many files." }
                        val cleanName = cleanZipName(relativeName)
                        val outFile = File(staging, cleanName)
                        ensureInside(staging, outFile)
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            var fileBytes = 0L
                            BufferedInputStream(zip.getInputStream(entry)).use { input ->
                                outFile.outputStream().use { output ->
                                    val buffer = ByteArray(8192)
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read <= 0) break
                                        extractedBytes += read.toLong()
                                        fileBytes += read.toLong()
                                        require(extractedBytes <= MAX_EXTRACTED_BYTES) { "Module ZIP is too large." }
                                        output.write(buffer, 0, read)
                                    }
                                }
                            }
                            onLog("- Extracting: $cleanName (${formatBytes(fileBytes)})")
                            onProgress(0.80f + ((idx + 1).toFloat() / totalEntries.toFloat()) * 0.16f)
                        }
                    }

                    // Preserve existing .source.prop across updates if not included in new ZIP
                    val existingSourceProp = target.resolve(".source.prop")
                    val stagingSourceProp = staging.resolve(".source.prop")
                    if (existingSourceProp.isFile && !stagingSourceProp.exists()) {
                        runCatching { existingSourceProp.copyTo(stagingSourceProp, overwrite = false) }
                    }

                    onLog("- Setting executable permissions (chmod 0755) on scripts...")
                    markScriptsExecutable(staging, props["action"])
                    onLog("- Moving module into ${target.absolutePath}...")
                    target.deleteRecursively()
                    check(staging.renameTo(target)) { "Unable to move module into storage." }
                    markScriptsExecutable(target, props["action"])
                    val module = readModule(target) ?: error("Installed module is unreadable.")
                    if (module.axeronPlugin != null || ModuleSettings.isAxManagerModule(module)) {
                        ModuleSettings.markAxManagerModule(module.id)
                        ModuleSettings.setModuleTrusted(module.id, true)
                        onLog("- Granted AxManager plugin permissions (${module.id}).")
                    }
                    val customizeScript = target.resolve("customize.sh")
                    if (customizeScript.isFile) {
                        runCustomizeScriptIfPossible(module, customizeScript, temp, onLog)
                    }
                    onProgress(1.0f)
                    readModule(target) ?: module
                }
                if (installedModule.enabled &&
                    installedModule.hasService &&
                    ModuleSettings.canRunService(installedModule) &&
                    ModuleSettings.canRunBackground(installedModule) &&
                    Shizuku.pingBinder()
                ) {
                    val daemonRes = startBackgroundServiceDaemon(installedModule)
                    if (daemonRes.exitCode == 0) {
                        onLog("- Started background service daemon (${installedModule.id}).")
                    }
                }
                notifyModulesChanged()
                installedModule
            }
        } finally {
            temp.delete()
        }
    }

    suspend fun setEnabled(module: AdbModule, enabled: Boolean) = withContext(Dispatchers.IO) {
        val disableFile = module.directory.resolve(DISABLE_FILE)
        if (enabled) {
            disableFile.delete()
            if (module.hasService &&
                ModuleSettings.canRunService(module) &&
                ModuleSettings.canRunBackground(module) &&
                Shizuku.pingBinder()
            ) {
                startBackgroundServiceDaemon(module.copy(enabled = true))
            }
        } else {
            disableFile.writeText("disabled")
            AxPluginRuntimeStaging.stopPluginProcesses(module.id)
        }
        notifyModulesChanged()
    }

    suspend fun delete(module: AdbModule) = withContext(Dispatchers.IO) {
        AxPluginRuntimeStaging.stopPluginProcesses(module.id)
        ModuleSettings.setModuleTrusted(module.id, false)
        module.directory.deleteRecursively()
        notifyModulesChanged()
    }

    suspend fun runAction(module: AdbModule): ModuleActionResult = withContext(Dispatchers.IO) {
        if (!ModuleSettings.canRunAction(module)) {
            return@withContext ModuleActionResult(-1, "", "Action script blocked by module access policy.")
        }
        val script = module.actionScript?.takeIf { it.isFile }
            ?: return@withContext ModuleActionResult(-1, "", "This module has no action script.")
        runModuleScript(module, script, module.lastActionLog)
    }

    suspend fun runActionStreaming(module: AdbModule): ModuleActionResult = withContext(Dispatchers.IO) {
        if (!ModuleSettings.canRunAction(module)) {
            return@withContext ModuleActionResult(-1, "", "Action script blocked by module access policy.")
        }
        val script = module.actionScript?.takeIf { it.isFile }
            ?: return@withContext ModuleActionResult(-1, "", "This module has no action script.")
        runModuleScriptStreaming(module, script, module.lastActionLog, live = true, kind = ConsoleKind.ACTION)
    }

    suspend fun runService(module: AdbModule): ModuleActionResult = withContext(Dispatchers.IO) {
        if (!ModuleSettings.canRunService(module)) {
            return@withContext ModuleActionResult(-1, "", "Service script blocked by module access policy.")
        }
        if (!ModuleSettings.canRunBackground(module)) {
            return@withContext ModuleActionResult(-1, "", "Background module actions are disabled.")
        }
        val script = module.serviceScript?.takeIf { it.isFile }
            ?: return@withContext ModuleActionResult(-1, "", "This module has no service script.")
        runModuleScript(module, script, module.lastServiceLog)
    }

    suspend fun runServiceStreaming(module: AdbModule): ModuleActionResult = withContext(Dispatchers.IO) {
        if (!ModuleSettings.canRunService(module)) {
            return@withContext ModuleActionResult(-1, "", "Service script blocked by module access policy.")
        }
        if (!ModuleSettings.canRunBackground(module)) {
            return@withContext ModuleActionResult(-1, "", "Background module actions are disabled.")
        }
        val script = module.serviceScript?.takeIf { it.isFile }
            ?: return@withContext ModuleActionResult(-1, "", "This module has no service script.")
        runModuleScriptStreaming(module, script, module.lastServiceLog, live = true, kind = ConsoleKind.SERVICE)
    }

    fun launchInstallFromUri(
        context: Context,
        uri: Uri,
        displayName: String = "ZIP Module",
        deleteFile: File? = null,
        allowAntivirusOverride: Boolean = false,
        onFinished: (Result<AdbModule>) -> Unit = {}
    ) {
        val appContext = context.applicationContext
        beginConsoleSession(
            moduleId = "install",
            moduleName = displayName,
            kind = ConsoleKind.INSTALL,
            subtitle = deleteFile?.name ?: uri.lastPathSegment ?: "module.zip",
            initialBanner = buildString {
                appendLine("*********************************************************")
                appendLine("* OmniShizuku Module Installer")
                appendLine("* Source: ${deleteFile?.name ?: uri.lastPathSegment ?: displayName}")
                appendLine("*********************************************************")
            },
            progress = 0.05f
        )
        operationScope.launch {
            val result = runCatching {
                install(
                    context = appContext,
                    uri = uri,
                    onLog = ::appendConsoleLine,
                    onProgress = ::updateConsoleProgress,
                    allowAntivirusOverride = allowAntivirusOverride
                )
            }
            try {
                deleteFile?.delete()
            } catch (_: Exception) {
            }
            result.fold(
                onSuccess = { module ->
                    appendConsoleLine("---------------------------------------------------------")
                    appendConsoleLine("[✓] Installed ${module.name} v${module.version ?: "1.0"} (${module.formattedSize})")
                    appendConsoleLine("*********************************************************")
                    completeConsoleSession(
                        moduleId = module.id,
                        moduleName = module.name,
                        module = module,
                        succeeded = true,
                        exitCode = 0
                    )
                },
                onFailure = { err ->
                    appendConsoleLine("---------------------------------------------------------")
                    appendConsoleLine("[!] Installation failed: ${err.message ?: err.javaClass.simpleName}")
                    appendConsoleLine("*********************************************************")
                    completeConsoleSession(
                        moduleId = "install",
                        moduleName = displayName,
                        module = null,
                        succeeded = false,
                        exitCode = 1
                    )
                }
            )
            onFinished(result)
        }
    }

    fun launchCatalogInstall(
        context: Context,
        moduleId: String,
        moduleName: String,
        owner: String,
        repo: String,
        subPath: String? = null,
        onFinished: (Result<AdbModule>) -> Unit = {}
    ) {
        val appContext = context.applicationContext
        val modeLabel = if (ModuleSettings.getInstallMode() == ModuleSettings.InstallMode.SOURCES) {
            "Build from sources"
        } else {
            "Release ZIP"
        }
        beginConsoleSession(
            moduleId = moduleId,
            moduleName = moduleName,
            kind = ConsoleKind.INSTALL,
            subtitle = "$owner/$repo • $modeLabel",
            initialBanner = buildString {
                appendLine("*********************************************************")
                appendLine("* OmniShizuku Module Installer")
                appendLine("* Module: $moduleName ($moduleId)")
                appendLine("* Source: github.com/$owner/$repo")
                appendLine("*********************************************************")
            },
            progress = 0.01f
        )
        operationScope.launch {
            val result = ModuleInstaller.getInstance().installModule(
                context = appContext,
                moduleId = moduleId,
                owner = owner,
                repo = repo,
                subPath = subPath,
                onLog = ::appendConsoleLine,
                onProgress = ::updateConsoleProgress
            )
            result.fold(
                onSuccess = { module ->
                    appendConsoleLine("---------------------------------------------------------")
                    appendConsoleLine("[✓] Installed ${module.name} v${module.version ?: "1.0"} (${module.formattedSize})")
                    appendConsoleLine("*********************************************************")
                    completeConsoleSession(
                        moduleId = module.id,
                        moduleName = module.name,
                        module = module,
                        succeeded = true,
                        exitCode = 0
                    )
                },
                onFailure = { err ->
                    appendConsoleLine("---------------------------------------------------------")
                    appendConsoleLine("[!] Installation failed: ${err.message ?: err.javaClass.simpleName}")
                    appendConsoleLine("*********************************************************")
                    completeConsoleSession(
                        moduleId = moduleId,
                        moduleName = moduleName,
                        module = null,
                        succeeded = false,
                        exitCode = 1
                    )
                }
            )
            onFinished(result)
        }
    }

    fun launchInstallFromUrl(
        context: Context,
        title: String,
        zipUrl: String,
        axManagerSource: Boolean = false,
        allowAntivirusOverride: Boolean = false,
        onFinished: (Result<AdbModule>) -> Unit = {}
    ) {
        val appContext = context.applicationContext
        val safeFileName = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(48).ifBlank { "plugin" }
        beginConsoleSession(
            moduleId = "install",
            moduleName = title,
            kind = ConsoleKind.INSTALL,
            subtitle = "$safeFileName.zip",
            initialBanner = buildString {
                appendLine("*********************************************************")
                appendLine("* OmniShizuku Module Installer")
                appendLine("* Plugin: $title")
                appendLine("* Source: $zipUrl")
                appendLine("*********************************************************")
            },
            progress = 0.02f
        )
        operationScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    appendConsoleLine("- Downloading $title...")
                    val client = moe.shizuku.manager.utils.SharedHttpClient.instance.newBuilder()
                        .connectTimeout(15, TimeUnit.SECONDS)
                        .readTimeout(30, TimeUnit.SECONDS)
                        .build()
                    val request = Request.Builder().url(zipUrl).build()
                    val cacheDir = File(appContext.cacheDir, "module_zips").apply { mkdirs() }
                    val zipFile = File(cacheDir, "$safeFileName-${System.currentTimeMillis()}.zip")
                    try {
                        client.newCall(request).execute().use { resp ->
                            if (!resp.isSuccessful) throw IllegalStateException("Download failed: HTTP ${resp.code}")
                            val body = resp.body ?: throw IllegalStateException("Empty response body")
                            val total = body.contentLength()
                            body.byteStream().use { input ->
                                zipFile.outputStream().use { output ->
                                    val buffer = ByteArray(8192)
                                    var downloaded = 0L
                                    var nextMilestone = 25
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read <= 0) break
                                        output.write(buffer, 0, read)
                                        downloaded += read
                                        if (total > 0L) {
                                            val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                            updateConsoleProgress(0.05f + (pct / 100f) * 0.70f)
                                            if (pct >= nextMilestone && nextMilestone <= 100) {
                                                appendConsoleLine("  ↳ $pct% (${formatBytes(downloaded)} / ${formatBytes(total)})")
                                                nextMilestone += 25
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        appendConsoleLine("- Downloaded ${zipFile.name} (${formatBytes(zipFile.length())})")
                        val installed = install(
                            context = appContext,
                            uri = Uri.fromFile(zipFile),
                            onLog = ::appendConsoleLine,
                            onProgress = ::updateConsoleProgress,
                            allowAntivirusOverride = allowAntivirusOverride
                        )
                        if (axManagerSource) {
                            ModuleSettings.markAxManagerModule(installed.id)
                            ModuleSettings.setModuleTrusted(installed.id, true)
                        }
                        installed
                    } finally {
                        runCatching { zipFile.delete() }
                    }
                }
            }
            result.fold(
                onSuccess = { installed ->
                    appendConsoleLine("---------------------------------------------------------")
                    appendConsoleLine("[✓] Installed ${installed.name} (${installed.id})")
                    appendConsoleLine("*********************************************************")
                    completeConsoleSession(
                        moduleId = installed.id,
                        moduleName = installed.name,
                        module = installed,
                        succeeded = true,
                        exitCode = 0
                    )
                },
                onFailure = { err ->
                    appendConsoleLine("---------------------------------------------------------")
                    appendConsoleLine("[!] Install failed: ${err.message ?: err.javaClass.simpleName}")
                    appendConsoleLine("*********************************************************")
                    completeConsoleSession(
                        moduleId = "install",
                        moduleName = title,
                        module = null,
                        succeeded = false,
                        exitCode = -1
                    )
                }
            )
            onFinished(result)
        }
    }

    fun launchUrlUpdateInstall(
        context: Context,
        module: AdbModule,
        zipUrl: String,
        newVersion: String,
        onFinished: (Result<AdbModule>) -> Unit = {}
    ) {
        val appContext = context.applicationContext
        beginConsoleSession(
            moduleId = module.id,
            moduleName = module.name,
            kind = ConsoleKind.INSTALL,
            subtitle = "Update -> v$newVersion",
            initialBanner = buildString {
                appendLine("*********************************************************")
                appendLine("* OmniShizuku Module Updater")
                appendLine("* Module: ${module.name} (${module.id})")
                appendLine("* Target version: v$newVersion")
                appendLine("*********************************************************")
            },
            progress = 0.02f
        )
        operationScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    appendConsoleLine("- Downloading update from $zipUrl...")
                    val client = OkHttpClient.Builder()
                        .connectTimeout(15, TimeUnit.SECONDS)
                        .readTimeout(30, TimeUnit.SECONDS)
                        .build()
                    val request = Request.Builder().url(zipUrl).build()
                    val cacheDir = File(appContext.cacheDir, "module_zips").apply { mkdirs() }
                    val zipFile = File(cacheDir, "${module.id}-update-$newVersion.zip")
                    client.newCall(request).execute().use { resp ->
                        if (!resp.isSuccessful) throw IllegalStateException("Download failed: HTTP ${resp.code}")
                        val body = resp.body ?: throw IllegalStateException("Empty response body")
                        val total = body.contentLength()
                        body.byteStream().use { input ->
                            zipFile.outputStream().use { output ->
                                val buffer = ByteArray(8192)
                                var downloaded = 0L
                                var nextMilestone = 25
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    if (total > 0L) {
                                        val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                        updateConsoleProgress(0.05f + (pct / 100f) * 0.70f)
                                        if (pct >= nextMilestone && nextMilestone <= 100) {
                                            appendConsoleLine("  ↳ $pct% (${formatBytes(downloaded)} / ${formatBytes(total)})")
                                            nextMilestone += 25
                                        }
                                    }
                                }
                            }
                        }
                    }
                    appendConsoleLine("- Downloaded ${zipFile.name} (${formatBytes(zipFile.length())})")
                    install(
                        context = appContext,
                        uri = Uri.fromFile(zipFile),
                        onLog = ::appendConsoleLine,
                        onProgress = ::updateConsoleProgress
                    )
                }
            }
            result.fold(
                onSuccess = { updated ->
                    appendConsoleLine("---------------------------------------------------------")
                    appendConsoleLine("[✓] Updated ${updated.name} to v${updated.version ?: newVersion}")
                    appendConsoleLine("*********************************************************")
                    completeConsoleSession(
                        moduleId = updated.id,
                        moduleName = updated.name,
                        module = updated,
                        succeeded = true,
                        exitCode = 0
                    )
                },
                onFailure = { err ->
                    appendConsoleLine("---------------------------------------------------------")
                    appendConsoleLine("[!] Update failed: ${err.message ?: err.javaClass.simpleName}")
                    appendConsoleLine("*********************************************************")
                    completeConsoleSession(
                        moduleId = module.id,
                        moduleName = module.name,
                        module = module,
                        succeeded = false,
                        exitCode = 1
                    )
                }
            )
            onFinished(result)
        }
    }

    fun launchScriptExecution(
        module: AdbModule,
        isService: Boolean,
        onFinished: (Result<ModuleActionResult>) -> Unit = {}
    ) {
        operationScope.launch {
            val result = runCatching {
                if (isService) {
                    runServiceStreaming(module)
                } else {
                    runActionStreaming(module)
                }
            }
            result.onFailure { err ->
                val scriptName = if (isService) {
                    module.serviceScript?.name ?: "service.sh"
                } else {
                    module.actionScript?.name ?: "action.sh"
                }
                val kind = if (isService) ConsoleKind.SERVICE else ConsoleKind.ACTION
                val currentText = _liveOutput.value?.text.orEmpty()
                val failureLog = buildString {
                    if (currentText.isBlank()) {
                        appendLine("*********************************************************")
                        appendLine("* OmniShizuku Module Runner")
                        appendLine("* Module: ${module.name} (${module.id})")
                        appendLine("* Script: $scriptName")
                        appendLine("*********************************************************")
                    } else {
                        append(currentText)
                        if (!currentText.endsWith("\n")) appendLine()
                    }
                    appendLine("---------------------------------------------------------")
                    appendLine("[!] Execution failed: ${err.message ?: err.javaClass.simpleName}")
                    appendLine("*********************************************************")
                }
                _liveOutput.value = LiveModuleOutput(
                    moduleId = module.id,
                    moduleName = module.name,
                    text = failureLog.takeLast(MAX_OUTPUT_CHARS),
                    running = false,
                    kind = kind,
                    subtitle = scriptName,
                    progress = null,
                    succeeded = false,
                    exitCode = -1,
                    module = module
                )
            }
            onFinished(result)
        }
    }

    suspend fun runEnabledServicesIfAllowed(context: Context): List<Pair<AdbModule, ModuleActionResult>> =
        withContext(Dispatchers.IO) {
            if (!Shizuku.pingBinder() || servicesStartedForBinder) {
                return@withContext emptyList()
            }
            servicesStartedForBinder = true
            listModules(context)
                .filter { it.enabled && it.hasService && ModuleSettings.canRunService(it) && ModuleSettings.canRunBackground(it) }
                .mapNotNull { module ->
                    runCatching { module to startBackgroundServiceDaemon(module) }.getOrNull()
                }
        }

    /**
     * Launches a module's `service.sh` detached in the background (`nohup ... &`) so long-running
     * AxManager/game-plugin daemons stay alive instead of being killed by [SCRIPT_TIMEOUT_SECONDS].
     */
    private fun startBackgroundServiceDaemon(module: AdbModule): ModuleActionResult {
        if (!module.enabled) {
            return ModuleActionResult(exitCode = -1, stdout = "", stderr = "Module is disabled.")
        }
        val script = module.serviceScript?.takeIf { it.isFile }
            ?: return ModuleActionResult(exitCode = -1, stdout = "", stderr = "This module has no service script.")
        val binder = Shizuku.getBinder()
        if (binder == null || !binder.isBinderAlive) {
            return ModuleActionResult(exitCode = -1, stdout = "", stderr = "OmniShizuku service is not running.")
        }

        AxPluginRuntimeStaging.stopPluginProcesses(module.id)
        val service = IShizukuService.Stub.asInterface(binder)
        val arch = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val stagedDir = AxPluginRuntimeStaging.stagePluginIfPossible(module)
        val effectiveModuleDir = stagedDir ?: module.directory.absolutePath
        val effectiveScriptArg = if (stagedDir != null) {
            val rel = runCatching { script.canonicalFile.toRelativeString(module.directory.canonicalFile).replace('\\', '/') }
                .getOrDefault(script.name)
            "$stagedDir/$rel"
        } else {
            script.absolutePath
        }
        val env = AxBridgeProtocol.buildEnvironmentMap(
            moduleId = module.id,
            moduleDir = effectiveModuleDir,
            accessMode = ModuleSettings.getAccessMode(),
            trusted = ModuleSettings.isModuleTrusted(module.id),
            backgroundAllowed = ModuleSettings.canRunBackground(module),
            arch = arch
        ).map { (k, v) -> "$k=$v" }.toTypedArray()

        val logPath = "$effectiveModuleDir/service_daemon.log"
        val innerCmd = buildString {
            appendLine(SHELL_HELPER_PRELUDE)
            appendLine("cd \"\$MODDIR\" 2>/dev/null || true")
            append("sh ")
            append(AxBridgeProtocol.shellQuote(effectiveScriptArg))
        }
        val runnerScript = "nohup sh -c ${AxBridgeProtocol.shellQuote(innerCmd)} ${AxBridgeProtocol.shellQuote(effectiveScriptArg)} >${AxBridgeProtocol.shellQuote(logPath)} 2>&1 </dev/null &"

        return try {
            val remote = service.newProcess(
                arrayOf("sh", "-c", runnerScript, effectiveScriptArg),
                env,
                effectiveModuleDir
            )
            runCatching { ParcelFileDescriptor.AutoCloseOutputStream(remote.getOutputStream()).close() }
            runCatching { remote.getInputStream().close() }
            runCatching { remote.getErrorStream().close() }
            val finished = runCatching {
                remote.waitForTimeout(10L, TimeUnit.SECONDS.name)
            }.getOrDefault(false)
            val exitCode = if (finished) runCatching { remote.exitValue() }.getOrDefault(0) else 0
            ModuleActionResult(exitCode = exitCode, stdout = "Started background service daemon.", stderr = "")
        } catch (e: Exception) {
            ModuleActionResult(exitCode = -1, stdout = "", stderr = e.message ?: e::class.java.simpleName)
        }
    }

    fun resetServiceRunGuard() {
        servicesStartedForBinder = false
    }

    private fun runModuleScript(module: AdbModule, script: File, logFile: File): ModuleActionResult =
        runModuleScriptStreaming(module, script, logFile, live = false, kind = ConsoleKind.ACTION)

    private fun runModuleScriptStreaming(
        module: AdbModule,
        script: File,
        logFile: File,
        live: Boolean = false,
        kind: ConsoleKind = ConsoleKind.ACTION
    ): ModuleActionResult {
        if (!module.enabled) {
            val message = "Module is disabled."
            if (live) {
                updateLiveOutput(
                    module = module,
                    text = "[!] $message\n",
                    running = false,
                    kind = kind,
                    subtitle = script.name,
                    succeeded = false,
                    exitCode = -1
                )
            }
            return ModuleActionResult(exitCode = -1, stdout = "", stderr = message)
        }
        module.logsDir.mkdirs()

        val scriptContent = try {
            require(script.length() <= 2L * 1024L * 1024L) { "Script exceeds 2 MiB limit" }
            val bytes = script.readBytes()
            var text = String(bytes, Charsets.UTF_8)
            if (text.startsWith("\uFEFF")) text = text.substring(1)
            text.replace("\r\n", "\n").replace("\r", "\n")
        } catch (e: Exception) {
            return ModuleActionResult(exitCode = -1, stdout = "", stderr = "Cannot read script: ${e.message}")
        }

        val arch = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val streamingBuffer = StringBuilder()
        if (live) {
            val header = buildString {
                appendLine("*********************************************************")
                appendLine("* OmniShizuku Module Runner")
                appendLine("* Module: ${module.name} (${module.id}) v${module.version ?: "1.0"}")
                appendLine("* Script: ${script.name} | Arch: $arch")
                appendLine("*********************************************************")
                appendLine("$ sh ${script.name}")
            }
            streamingBuffer.append(header)
            updateLiveOutput(
                module = module,
                text = streamingBuffer.toString(),
                running = true,
                kind = kind,
                subtitle = script.name,
                succeeded = false,
                exitCode = null
            )
        }

        val binder = Shizuku.getBinder()
        if (binder == null || !binder.isBinderAlive) {
            val message = "OmniShizuku service is not running."
            if (live) {
                val snapshot = synchronized(streamingBuffer) {
                    streamingBuffer.appendBounded("[!] $message\n")
                    streamingBuffer.toString()
                }
                updateLiveOutput(
                    module = module,
                    text = snapshot.takeLast(MAX_OUTPUT_CHARS),
                    running = false,
                    kind = kind,
                    subtitle = script.name,
                    succeeded = false,
                    exitCode = -1
                )
            }
            return ModuleActionResult(exitCode = -1, stdout = "", stderr = message)
        }
        val hasShizukuPermission = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED ||
                Shizuku.getUid() >= 0
        }.getOrDefault(false)
        if (!hasShizukuPermission) {
            val message = "Shizuku permission is not granted to OmniShizuku. Grant Shizuku permission to OmniShizuku and retry."
            if (live) {
                val snapshot = synchronized(streamingBuffer) {
                    streamingBuffer.appendBounded("[!] $message\n")
                    streamingBuffer.toString()
                }
                updateLiveOutput(
                    module = module,
                    text = snapshot.takeLast(MAX_OUTPUT_CHARS),
                    running = false,
                    kind = kind,
                    subtitle = script.name,
                    succeeded = false,
                    exitCode = -1
                )
            }
            return ModuleActionResult(exitCode = -1, stdout = "", stderr = message)
        }
        val service = IShizukuService.Stub.asInterface(binder)
        val stagedDir = AxPluginRuntimeStaging.stagePluginIfPossible(module)
        val effectiveModuleDir = stagedDir ?: module.directory.absolutePath
        val effectiveScriptArg = if (stagedDir != null) {
            val rel = runCatching { script.canonicalFile.toRelativeString(module.directory.canonicalFile).replace('\\', '/') }
                .getOrDefault(script.name)
            "$stagedDir/$rel"
        } else {
            script.absolutePath
        }
        val env = AxBridgeProtocol.buildEnvironmentMap(
            moduleId = module.id,
            moduleDir = effectiveModuleDir,
            accessMode = ModuleSettings.getAccessMode(),
            trusted = ModuleSettings.isModuleTrusted(module.id),
            backgroundAllowed = ModuleSettings.canRunBackground(module),
            arch = arch
        ).map { (k, v) -> "$k=$v" }.toTypedArray()
        val wrappedScript = buildString {
            appendLine(SHELL_HELPER_PRELUDE)
            appendLine("cd \"\$MODDIR\" 2>/dev/null || true")
            append(scriptContent)
        }
        val remote = try {
            service.newProcess(
                arrayOf("sh", "-c", wrappedScript, effectiveScriptArg),
                env,
                stagedDir ?: "/data/local/tmp"
            )
        } catch (e: SecurityException) {
            val message = "Permission denied: grant Shizuku permission to OmniShizuku and retry (${e.message ?: "SecurityException"})."
            if (live) {
                val snapshot = synchronized(streamingBuffer) {
                    streamingBuffer.appendBounded("[!] $message\n")
                    streamingBuffer.toString()
                }
                updateLiveOutput(
                    module = module,
                    text = snapshot.takeLast(MAX_OUTPUT_CHARS),
                    running = false,
                    kind = kind,
                    subtitle = script.name,
                    succeeded = false,
                    exitCode = -1
                )
            }
            return ModuleActionResult(exitCode = -1, stdout = "", stderr = message)
        } catch (e: IllegalStateException) {
            val message = "OmniShizuku client not attached yet: ${e.message ?: "IllegalStateException"}"
            if (live) {
                val snapshot = synchronized(streamingBuffer) {
                    streamingBuffer.appendBounded("[!] $message\n")
                    streamingBuffer.toString()
                }
                updateLiveOutput(
                    module = module,
                    text = snapshot.takeLast(MAX_OUTPUT_CHARS),
                    running = false,
                    kind = kind,
                    subtitle = script.name,
                    succeeded = false,
                    exitCode = -1
                )
            }
            return ModuleActionResult(exitCode = -1, stdout = "", stderr = message)
        } catch (e: RemoteException) {
            val message = "OmniShizuku service disconnected: ${e.message ?: e::class.java.simpleName}"
            if (live) {
                val snapshot = synchronized(streamingBuffer) {
                    streamingBuffer.appendBounded("[!] $message\n")
                    streamingBuffer.toString()
                }
                updateLiveOutput(
                    module = module,
                    text = snapshot.takeLast(MAX_OUTPUT_CHARS),
                    running = false,
                    kind = kind,
                    subtitle = script.name,
                    succeeded = false,
                    exitCode = -1
                )
            }
            return ModuleActionResult(exitCode = -1, stdout = "", stderr = message)
        }

        runCatching { ParcelFileDescriptor.AutoCloseOutputStream(remote.getOutputStream()).close() }
        val stdoutPfd = remote.getInputStream()
        val stderrPfd = remote.getErrorStream()
        var stdout = ""
        var stderr = ""
        val stdoutThread = Thread {
            if (live) {
                val collected = StringBuilder()
                try {
                    ParcelFileDescriptor.AutoCloseInputStream(stdoutPfd).bufferedReader(Charsets.UTF_8).use { r ->
                        val buffer = CharArray(256)
                        while (true) {
                            val read = r.read(buffer)
                            if (read <= 0) break
                            val chunk = String(buffer, 0, read)
                            val snapshot = synchronized(streamingBuffer) {
                                collected.appendBounded(chunk)
                                streamingBuffer.appendBounded(chunk)
                                stdout = collected.toString()
                                streamingBuffer.toString()
                            }
                            updateLiveOutput(
                                module = module,
                                text = snapshot.takeLast(MAX_OUTPUT_CHARS),
                                running = true,
                                kind = kind,
                                subtitle = script.name,
                                succeeded = false,
                                exitCode = null
                            )
                        }
                    }
                } catch (ignore: Exception) {
                } finally {
                    stdout = collected.toString()
                }
            } else {
                try {
                    stdout = readStreamTail(ParcelFileDescriptor.AutoCloseInputStream(stdoutPfd))
                } catch (e: Exception) {
                    android.util.Log.d("AdbModuleManager", "Failed reading module stdout", e)
                }
            }
        }
        val stderrThread = Thread {
            if (live) {
                val collected = StringBuilder()
                try {
                    ParcelFileDescriptor.AutoCloseInputStream(stderrPfd).bufferedReader(Charsets.UTF_8).use { r ->
                        val buffer = CharArray(256)
                        while (true) {
                            val read = r.read(buffer)
                            if (read <= 0) break
                            val chunk = String(buffer, 0, read)
                            val snapshot = synchronized(streamingBuffer) {
                                collected.appendBounded(chunk)
                                streamingBuffer.appendBounded(chunk)
                                stderr = collected.toString()
                                streamingBuffer.toString()
                            }
                            updateLiveOutput(
                                module = module,
                                text = snapshot.takeLast(MAX_OUTPUT_CHARS),
                                running = true,
                                kind = kind,
                                subtitle = script.name,
                                succeeded = false,
                                exitCode = null
                            )
                        }
                    }
                } catch (ignore: Exception) {
                } finally {
                    stderr = collected.toString()
                }
            } else {
                try {
                    stderr = readStreamTail(ParcelFileDescriptor.AutoCloseInputStream(stderrPfd))
                } catch (e: Exception) {
                    android.util.Log.d("AdbModuleManager", "Failed reading module stderr", e)
                }
            }
        }
        stdoutThread.start()
        stderrThread.start()
        val finished = runCatching {
            remote.waitForTimeout(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS.name)
        }.getOrDefault(false)
        val exitCode = if (finished) {
            runCatching { remote.exitValue() }.getOrDefault(-1)
        } else {
            runCatching { remote.destroy() }
            runCatching { stdoutPfd.close() }
            runCatching { stderrPfd.close() }
            124
        }
        stdoutThread.join(1000)
        stderrThread.join(1000)

        if (live) {
            val footer = buildString {
                if (streamingBuffer.isNotEmpty() && !streamingBuffer.endsWith("\n")) {
                    appendLine()
                }
                if (stdout.isBlank() && stderr.isBlank()) {
                    appendLine("(Process completed with no console output)")
                }
                appendLine("---------------------------------------------------------")
                if (!finished) {
                    appendLine("[!] Process timed out after ${SCRIPT_TIMEOUT_SECONDS}s (exit code 124)")
                } else if (exitCode == 0) {
                    appendLine("[✓] Process finished with exit code 0")
                } else {
                    appendLine("[!] Process exited with code $exitCode")
                }
                appendLine("*********************************************************")
            }
            val snapshot = synchronized(streamingBuffer) {
                streamingBuffer.appendBounded(footer)
                streamingBuffer.toString()
            }
            updateLiveOutput(
                module = module,
                text = snapshot.takeLast(MAX_OUTPUT_CHARS),
                running = false,
                kind = kind,
                subtitle = script.name,
                succeeded = finished && exitCode == 0,
                exitCode = exitCode
            )
        }

        val result = ModuleActionResult(
            exitCode = exitCode,
            stdout = stdout.takeLast(MAX_OUTPUT_CHARS),
            stderr = stderr.takeLast(MAX_OUTPUT_CHARS)
        )
        writeLastLog(logFile, module, script, result, finished)
        return result
    }

    private fun beginConsoleSession(
        moduleId: String,
        moduleName: String,
        kind: ConsoleKind,
        subtitle: String,
        initialBanner: String,
        progress: Float?
    ) {
        val snapshot = synchronized(sessionLogLock) {
            sessionLogBuffer.clear()
            sessionLogBuffer.append(initialBanner)
            sessionLogBuffer.toString()
        }
        _liveOutput.value = LiveModuleOutput(
            moduleId = moduleId,
            moduleName = moduleName,
            text = snapshot,
            running = true,
            kind = kind,
            subtitle = subtitle,
            progress = progress,
            succeeded = false,
            exitCode = null,
            module = null
        )
    }

    private fun appendConsoleLine(line: String) {
        val snapshot = synchronized(sessionLogLock) {
            sessionLogBuffer.appendBounded(line + "\n")
            sessionLogBuffer.toString()
        }
        val current = _liveOutput.value ?: return
        _liveOutput.value = current.copy(text = snapshot.takeLast(MAX_OUTPUT_CHARS))
    }

    private fun updateConsoleProgress(progress: Float?) {
        val current = _liveOutput.value ?: return
        _liveOutput.value = current.copy(progress = progress?.coerceIn(0f, 1f))
    }

    private fun completeConsoleSession(
        moduleId: String,
        moduleName: String,
        module: AdbModule?,
        succeeded: Boolean,
        exitCode: Int
    ) {
        val snapshot = synchronized(sessionLogLock) { sessionLogBuffer.toString() }
        val current = _liveOutput.value
        _liveOutput.value = LiveModuleOutput(
            moduleId = moduleId,
            moduleName = moduleName,
            text = snapshot.takeLast(MAX_OUTPUT_CHARS),
            running = false,
            kind = current?.kind ?: ConsoleKind.INSTALL,
            subtitle = current?.subtitle.orEmpty(),
            progress = if (succeeded) 1.0f else null,
            succeeded = succeeded,
            exitCode = exitCode,
            module = module
        )
    }

    private fun updateLiveOutput(
        module: AdbModule,
        text: String,
        running: Boolean,
        kind: ConsoleKind = ConsoleKind.ACTION,
        subtitle: String = "",
        succeeded: Boolean = false,
        exitCode: Int? = null
    ) {
        _liveOutput.value = LiveModuleOutput(
            moduleId = module.id,
            moduleName = module.name,
            text = text,
            running = running,
            kind = kind,
            subtitle = subtitle,
            progress = null,
            succeeded = succeeded,
            exitCode = exitCode,
            module = module
        )
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        return String.format(Locale.US, "%.2f MB", kb / 1024.0)
    }

    private fun StringBuilder.appendBounded(chunk: String) {
        append(chunk)
        if (length > MAX_OUTPUT_CHARS * 2) {
            delete(0, length - MAX_OUTPUT_CHARS)
        }
    }

    fun clearLiveOutput() {
        _liveOutput.value = null
    }

    fun readModule(directory: File): AdbModule? {
        val propFile = directory.resolve("module.prop")
        if (!propFile.isFile) return null

        val props = parseModuleProp(propFile.readText())
        val rawId = props["id"]?.trim().orEmpty()
        val id = sanitizeModuleId(rawId).ifBlank { directory.name }
        if (!idRegex.matches(id)) return null

        val name = props["name"]?.trim().takeUnless { it.isNullOrEmpty() } ?: id
        val version = props["version"]?.trim().takeUnless { it.isNullOrEmpty() } ?: "1.0"
        val versionCode = props["versioncode"]?.trim()?.toLongOrNull() ?: 1L

        return AdbModule(
            id = id,
            name = name,
            version = version,
            versionCode = versionCode,
            author = props["author"]?.takeIf { it.isNotBlank() },
            description = props["description"]?.takeIf { it.isNotBlank() },
            directory = directory,
            banner = findFirstExistingFile(
                directory,
                props["banner"],
                "banner.png",
                "banner.jpg",
                "banner.jpeg",
                "banner.webp"
            ),
            icon = findFirstExistingFile(
                directory,
                props["icon"],
                "icon.png",
                "icon.jpg",
                "icon.jpeg",
                "icon.webp"
            ) ?: findFirstExistingDir(
                directory,
                props["webui"],
                "webroot",
                "webui",
                "web"
            )?.let { webRoot ->
                findFirstExistingFile(
                    webRoot,
                    "icon.png",
                    "icon.jpg",
                    "icon.webp",
                    "favicon.png",
                    "favicon.ico"
                )
            },
            webRoot = findFirstExistingDir(
                directory,
                props["webui"],
                "webroot",
                "webui",
                "web"
            ),
            declaresShellBridge = props["usesshellbridge"]?.toBooleanStrictOrNull()
                ?: props["shellbridge"]?.toBooleanStrictOrNull()
                ?: false,
            actionScript = findFirstExistingFile(
                directory,
                props["action"],
                "action.sh",
                "common/action.sh",
                "run.sh",
                "main.sh",
                "exec.sh"
            ),
            serviceScript = findFirstExistingFile(
                directory,
                props["service"],
                "service.sh",
                "common/service.sh",
                "late_start.sh"
            ),
            logsDir = directory.resolve("logs"),
            sizeBytes = directory.walkTopDown()
                .filter { it.isFile }
                .sumOf { it.length() },
            enabled = !directory.resolve(DISABLE_FILE).exists(),
            url = props["url"]?.takeIf { it.isNotBlank() } ?: props["github"]?.takeIf { it.isNotBlank() },
            updateJson = props["updatejson"]?.takeIf { it.isNotBlank() },
            axeronPlugin = props["axeronplugin"]?.trim()?.toLongOrNull(),
            minSdk = props["minsdk"]?.trim()?.toIntOrNull()
                ?: props["minandroid"]?.trim()?.toIntOrNull()
        )
    }

    internal fun parseModuleProp(content: String): Map<String, String> {
        return content.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && '=' in it }
            .associate {
                val index = it.indexOf('=')
                it.substring(0, index).trim().lowercase(Locale.ROOT) to it.substring(index + 1).trim()
            }
    }

    internal fun sanitizeModuleId(rawId: String): String {
        val trimmed = rawId.trim()
        if (trimmed.isEmpty()) return ""
        if (idRegex.matches(trimmed)) return trimmed
        var cleaned = trimmed
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('.', '_', '-')
        if (cleaned.isEmpty()) return ""
        if (!cleaned[0].isLetter()) {
            cleaned = "ax_$cleaned"
        }
        if (cleaned.length < 2) {
            cleaned = "${cleaned}_mod"
        }
        return cleaned.take(64)
    }

    private fun runCustomizeScriptIfPossible(
        module: AdbModule,
        script: File,
        zipFile: File,
        onLog: (String) -> Unit
    ) {
        val binder = Shizuku.getBinder()
        if (binder == null || !Shizuku.pingBinder()) {
            onLog("- Skipping customize.sh (Shizuku service not running).")
            return
        }
        val hasPerm = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (!hasPerm) {
            onLog("- Skipping customize.sh (Shizuku permission not granted to OmniShizuku).")
            return
        }
        onLog("- Running customize.sh...")
        runCatching {
            val service = IShizukuService.Stub.asInterface(binder)
            val arch = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
            val env = AxBridgeProtocol.buildEnvironmentMap(
                moduleId = module.id,
                moduleDir = module.directory.absolutePath,
                accessMode = ModuleSettings.getAccessMode(),
                trusted = true,
                backgroundAllowed = true,
                arch = arch,
                extraEnv = mapOf(
                    "ZIPFILE" to zipFile.absolutePath,
                    "KSU" to "true"
                )
            ).map { (k, v) -> "$k=$v" }.toTypedArray()
            require(script.length() <= 2L * 1024L * 1024L) { "Script exceeds 2 MiB limit" }
            val scriptText = String(script.readBytes(), Charsets.UTF_8)
                .removePrefix("\uFEFF")
                .replace("\r\n", "\n")
                .replace("\r", "\n")
            val wrapped = buildString {
                appendLine(SHELL_HELPER_PRELUDE)
                appendLine("cd \"\$MODPATH\" 2>/dev/null || true")
                append(scriptText)
            }
            val remote = service.newProcess(
                arrayOf("sh", "-c", wrapped, script.absolutePath),
                env,
                module.directory.absolutePath
            )
            runCatching { ParcelFileDescriptor.AutoCloseOutputStream(remote.outputStream).close() }
            val out = readStreamTail(ParcelFileDescriptor.AutoCloseInputStream(remote.inputStream))
            val err = readStreamTail(ParcelFileDescriptor.AutoCloseInputStream(remote.errorStream))
            val finished = remote.waitForTimeout(15L, TimeUnit.SECONDS.name)
            if (!finished) {
                remote.destroy()
                onLog("- customize.sh timed out after 15s (continuing install).")
            } else {
                out.lineSequence().filter { it.isNotBlank() }.take(30).forEach { onLog("  $it") }
                if (err.isNotBlank()) {
                    err.lineSequence().filter { it.isNotBlank() }.take(10).forEach { onLog("  ! $it") }
                }
            }
        }.onFailure { err ->
            onLog("- customize.sh skipped: ${err.message ?: err.javaClass.simpleName}")
        }
    }

    private val SHELL_HELPER_PRELUDE = """
        export KSU=true
        export AXERON=true
        export MODPATH="${'$'}MODDIR"
        command -v disown >/dev/null 2>&1 || disown() { :; }
        ui_print() { echo "${'$'}@"; }
        abort() { echo "${'$'}@" >&2; exit 1; }
        grep_prop() {
            local REGEX="s/^${'$'}1=//p"
            shift
            local FILES="${'$'}@"
            [ -z "${'$'}FILES" ] && FILES="${'$'}MODPATH/module.prop"
            sed -n "${'$'}REGEX" ${'$'}FILES 2>/dev/null | head -n 1
        }
        set_perm() {
            chmod "${'$'}4" "${'$'}1" 2>/dev/null || true
        }
        set_perm_recursive() {
            find "${'$'}1" -type d -exec chmod "${'$'}4" {} + 2>/dev/null || true
            find "${'$'}1" -type f -exec chmod "${'$'}5" {} + 2>/dev/null || true
        }
        command -v notify >/dev/null 2>&1 || notify() {
            local TITLE="${'$'}{1:-${'$'}{AXERON_PLUGIN:-OmniShizuku}}"
            local MSG="${'$'}{2:-${'$'}1}"
            [ -z "${'$'}2" ] && TITLE="${'$'}{AXERON_PLUGIN:-OmniShizuku}"
            cmd notification post -S bigtext -t "${'$'}TITLE" "axeron_${'$'}{AXERON_PLUGIN:-plugin}" "${'$'}MSG" >/dev/null 2>&1 || true
        }
        command -v toast >/dev/null 2>&1 || toast() {
            notify "${'$'}{AXERON_PLUGIN:-OmniShizuku}" "${'$'}*"
        }
    """.trimIndent()

    private fun cleanZipName(name: String): String {
        val clean = name.replace('\\', '/').trim('/')
        require(clean.isNotBlank()) { "Invalid ZIP entry." }
        val parts = clean.split('/')
        require(parts.none { it.isBlank() || it == "." || it == ".." }) {
            "Unsafe ZIP entry: $name"
        }
        return clean
    }

    private fun ensureInside(root: File, child: File) {
        val rootPath = root.canonicalPath
        val childPath = child.canonicalPath
        require(childPath == rootPath || childPath.startsWith("$rootPath/")) {
            "Unsafe module path: ${child.name}"
        }
    }

    private fun markScriptsExecutable(directory: File, customAction: String?) {
        val declared = customAction?.trim()?.trim('/')
        directory.walkTopDown().forEach { file ->
            file.setReadable(true, false)
            val rel = file.toRelativeString(directory).replace('\\', '/')
            val inBinDir = rel.startsWith("system/bin/") || rel.startsWith("system/xbin/") || rel.startsWith("bin/")
            if (file.isDirectory ||
                file.extension.equals("sh", ignoreCase = true) ||
                inBinDir ||
                (declared != null && file.isFile && rel == declared)
            ) {
                file.setExecutable(true, false)
            }
        }
    }

    private fun writeLastLog(
        logFile: File,
        module: AdbModule,
        script: File,
        result: ModuleActionResult,
        finished: Boolean
    ) {
        logFile.writeText(
            buildString {
                appendLine("module=${module.id}")
                appendLine("script=${script.name}")
                appendLine("exitCode=${result.exitCode}")
                appendLine("timedOut=${!finished}")
                if (result.stdout.isNotBlank()) {
                    appendLine("--- stdout ---")
                    appendLine(result.stdout.trimEnd())
                }
                if (result.stderr.isNotBlank()) {
                    appendLine("--- stderr ---")
                    appendLine(result.stderr.trimEnd())
                }
            }
        )
    }

    private fun findFirstExistingFile(directory: File, vararg paths: String?): File? {
        return paths.asSequence()
            .filterNotNull()
            .map { it.replace('\\', '/').trim().trim('/') }
            .filter { it.isNotBlank() }
            .mapNotNull { rel ->
                val candidate = directory.resolve(rel)
                runCatching {
                    ensureInside(directory, candidate)
                    candidate.takeIf { it.isFile }
                }.getOrNull()
            }
            .firstOrNull()
    }

    private fun findFirstExistingDir(directory: File, vararg paths: String?): File? {
        return paths.asSequence()
            .filterNotNull()
            .map { it.replace('\\', '/').trim().trim('/') }
            .filter { it.isNotBlank() }
            .mapNotNull { rel ->
                val candidate = directory.resolve(rel)
                runCatching {
                    ensureInside(directory, candidate)
                    candidate.takeIf { it.isDirectory }
                }.getOrNull()
            }
            .firstOrNull()
    }

    private fun readStreamTail(inputStream: java.io.InputStream): String {
        return java.io.BufferedReader(
            java.io.InputStreamReader(
                inputStream,
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE)
            )
        ).use { reader ->
            val buffer = CharArray(8192)
            val tail = StringBuilder()
            while (true) {
                val read = reader.read(buffer)
                if (read <= 0) break
                tail.append(buffer, 0, read)
                if (tail.length > MAX_OUTPUT_CHARS * 2) {
                    tail.delete(0, tail.length - MAX_OUTPUT_CHARS)
                }
            }
            if (tail.length > MAX_OUTPUT_CHARS) {
                tail.substring(tail.length - MAX_OUTPUT_CHARS)
            } else {
                tail.toString()
            }
        }
    }
}
