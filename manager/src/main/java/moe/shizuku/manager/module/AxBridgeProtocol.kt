package moe.shizuku.manager.module

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.net.URLDecoder

/**
 * Pure-Kotlin protocol helpers for the AxManager / KernelSU / OmniShizuku WebUI bridge.
 *
 * Implements the documented AxManager plugin contract cleanly without copying upstream source:
 * - Official `AXERONVER` is the integer server version code used to compare `axeronPlugin`.
 * - Official plugin ID regex is `^[a-zA-Z][a-zA-Z0-9._-]+$`.
 * - Remote shell processes must never use private app storage (`/data/user/0/...`) as `cwd`
 *   to avoid `error=13, Permission denied` when executed as `uid 2000` (`com.android.shell`).
 */
object AxBridgeProtocol {

    const val EXIT_OK = 0
    const val EXIT_ERROR = -1
    const val EXIT_TIMEOUT = 124

    /** Integer server version code matching official AxManager 3.0.0 `AXERONVER` semantics. */
    const val AXERON_SERVER_VERSION = 30000

    /** Safe shell-accessible working directory for remote `service.newProcess` invocations. */
    const val SAFE_PROCESS_CWD = "/data/local/tmp"

    /** Official AxManager working directories by mode (documentation reference only). */
    const val SHELL_AXERON_DIR = "/data/user_de/0/com.android.shell/axeron"
    const val ROOT_AXERON_DIR = "/data/adb/axeron"

    /** Dedicated shell-accessible staging root for OmniShizuku AxManager plugin runtimes. */
    const val RUNTIME_STAGING_ROOT = "/data/local/tmp/omnishizuku_ax_runtime"

    const val DEFAULT_SCRIPT_SECONDS = 120L
    const val MIN_SCRIPT_SECONDS = 1L
    const val MAX_SCRIPT_SECONDS = 600L
    const val MAX_STDIN_CHARS = 64 * 1024
    const val MAX_EXTRA_ENV_COUNT = 32
    const val MAX_ENV_VALUE_CHARS = 4096

    /** Content-Security-Policy restricting cross-origin iframes and form posts inside plugin WebUIs. */
    const val CSP_HEADER_VALUE =
        "frame-src 'self' ax: https://mui.kernelsu.org https://module.local data: blob:; " +
            "form-action 'self' ax: https://mui.kernelsu.org https://module.local;"

    /** Official AxManager plugin ID regex (`what-is-plugin.md`). */
    val AXERON_ID_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9._-]+$")

    private val ENV_KEY_REGEX = Regex("[A-Za-z_][A-Za-z0-9_]*")

    private val PRIVATE_APP_DIR_PREFIXES = listOf(
        "/data/user/",
        "/data/data/",
        "/data/user_de/"
    )

    private val ALLOWED_VIRTUAL_ORIGINS = setOf(
        "https" to "module.local",
        "ax" to "plugin.local",
        "https" to "mui.kernelsu.org"
    )

    enum class ExecutionMode(val label: String) {
        SHIZUKU_SHELL("Shizuku Shell (uid 2000)"),
        ADB_SHELL("ADB Shell (uid 2000)"),
        ROOT("Root (uid 0)")
    }

    data class AxCapabilityProfile(
        val mode: ExecutionMode,
        val axeronDir: String,
        val supportsRootOnlyPlugins: Boolean,
        val supportsSystemProp: Boolean,
        val supportsOverlayMounts: Boolean,
        val supportsPostFsData: Boolean,
        val supportsServiceScript: Boolean,
        val supportsActionScript: Boolean,
        val supportsUninstallScript: Boolean,
        val supportsCustomizeScript: Boolean,
        val note: String
    )

    fun capabilityProfileFor(mode: ExecutionMode): AxCapabilityProfile = when (mode) {
        ExecutionMode.ROOT -> AxCapabilityProfile(
            mode = mode,
            axeronDir = ROOT_AXERON_DIR,
            supportsRootOnlyPlugins = true,
            supportsSystemProp = true,
            supportsOverlayMounts = false,
            supportsPostFsData = true,
            supportsServiceScript = true,
            supportsActionScript = true,
            supportsUninstallScript = true,
            supportsCustomizeScript = true,
            note = "Root execution supports privileged scripts and system.prop; overlay mounts still require Magisk/KernelSU."
        )
        ExecutionMode.SHIZUKU_SHELL, ExecutionMode.ADB_SHELL -> AxCapabilityProfile(
            mode = mode,
            axeronDir = SHELL_AXERON_DIR,
            supportsRootOnlyPlugins = false,
            supportsSystemProp = false,
            supportsOverlayMounts = false,
            supportsPostFsData = false,
            supportsServiceScript = true,
            supportsActionScript = true,
            supportsUninstallScript = true,
            supportsCustomizeScript = true,
            note = "Unrooted shell mode (uid 2000). Root-only plugins, /data/adb/axeron, system.prop, and overlay mounts are unsupported."
        )
    }

    sealed class AxPluginValidationResult {
        data class Compatible(val axeronPluginVersion: Long, val id: String) : AxPluginValidationResult()
        data class Incompatible(val reason: String) : AxPluginValidationResult()
    }

    fun isValidAxPluginId(id: String?): Boolean {
        val trimmed = id?.trim().orEmpty()
        return trimmed.isNotEmpty() && AXERON_ID_REGEX.matches(trimmed) && !trimmed.contains("..")
    }

    fun validateAxPlugin(
        prop: ModuleProp,
        hostServerVersion: Int = AXERON_SERVER_VERSION
    ): AxPluginValidationResult {
        if (!isValidAxPluginId(prop.id)) {
            return AxPluginValidationResult.Incompatible(
                "Invalid AxManager plugin id '${prop.id}'. Must match ^[a-zA-Z][a-zA-Z0-9._-]+$."
            )
        }
        val required = prop.axeronPlugin
            ?: return AxPluginValidationResult.Incompatible(
                "Missing required 'axeronPlugin' integer version in module.prop."
            )
        if (required <= 0L) {
            return AxPluginValidationResult.Incompatible(
                "Invalid 'axeronPlugin' value ($required). Must be a positive integer."
            )
        }
        if (required > hostServerVersion.toLong()) {
            return AxPluginValidationResult.Incompatible(
                "Plugin requires AxManager server version $required, but host implements compatibility level $hostServerVersion."
            )
        }
        return AxPluginValidationResult.Compatible(axeronPluginVersion = required, id = prop.id)
    }

    /**
     * Returns true when [path] points inside private Android app storage that `com.android.shell`
     * (uid 2000) cannot `chdir()` into without `error=13, Permission denied`.
     */
    fun isPrivateAppStoragePath(path: String?): Boolean {
        val normalized = path?.trim()?.replace('\\', '/').orEmpty()
        if (normalized.isEmpty()) return false
        return PRIVATE_APP_DIR_PREFIXES.any { prefix ->
            normalized.startsWith(prefix) && !normalized.startsWith("$SHELL_AXERON_DIR")
        }
    }

    /**
     * Resolves a safe `cwd` argument for `IShizukuService.newProcess(...)`.
     * Never returns a private app directory; falls back to [SAFE_PROCESS_CWD].
     */
    fun resolveSafeProcessCwd(
        requestedCwd: String?,
        stagedPluginDir: String? = null
    ): String {
        val trimmed = requestedCwd?.trim().orEmpty()
        if (trimmed.isNotEmpty() && trimmed.startsWith("/") && !isPrivateAppStoragePath(trimmed) && !trimmed.contains("..")) {
            return trimmed
        }
        if (!stagedPluginDir.isNullOrBlank() && stagedPluginDir.startsWith("/") && !isPrivateAppStoragePath(stagedPluginDir)) {
            return stagedPluginDir
        }
        return SAFE_PROCESS_CWD
    }

    /**
     * Prepends a safe `cd` to [targetCwd] inside the remote shell script without crashing
     * `ProcessBuilder` with `error=13` when the directory is inaccessible to uid 2000.
     */
    fun wrapCommandWithCwd(command: String, targetCwd: String): String {
        val trimmed = targetCwd.trim()
        if (trimmed.isEmpty()) return command
        return "cd ${shellQuote(trimmed)} 2>/dev/null || cd ${shellQuote(SAFE_PROCESS_CWD)} 2>/dev/null || true\n$command"
    }

    data class ExecOptions(
        val timeoutSeconds: Long = DEFAULT_SCRIPT_SECONDS,
        val stdin: String = "",
        val cwd: String = "",
        val extraEnv: Map<String, String> = emptyMap()
    )

    fun isOriginAllowed(url: String?, webRoot: File?): Boolean {
        val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val root = webRoot ?: return false
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase().orEmpty()

        if ((scheme to host) in ALLOWED_VIRTUAL_ORIGINS) {
            val path = uri.rawPath.orEmpty()
            if (path.startsWith("/internal/")) return true
            return isPathInsideRoot(root, path.removePrefix("/"))
        }

        if (scheme == "file") {
            val path = uri.path ?: return false
            return try {
                val rootPath = root.canonicalPath
                val filePath = File(path).canonicalPath
                filePath == rootPath || filePath.startsWith(rootPath + File.separator)
            } catch (_: Exception) {
                false
            }
        }

        return false
    }

    fun isPathInsideRoot(root: File, rawRelativePath: String): Boolean {
        return try {
            val rootPath = root.canonicalPath
            val decoded = URLDecoder.decode(rawRelativePath, "UTF-8")
            val target = if (decoded.isEmpty()) root else File(root, decoded)
            val targetPath = target.canonicalPath
            targetPath == rootPath || targetPath.startsWith(rootPath + File.separator)
        } catch (_: Exception) {
            false
        }
    }

    fun resolveModuleFile(webRoot: File?, rawPath: String): File? {
        val root = webRoot ?: return null
        return runCatching {
            val rootPath = root.canonicalPath
            val decoded = URLDecoder.decode(rawPath.removePrefix("/"), "UTF-8")
            val target = if (decoded.isEmpty()) File(root, "index.html") else File(root, decoded)
            val targetPath = target.canonicalPath
            if (targetPath == rootPath || targetPath.startsWith(rootPath + File.separator)) {
                target.takeIf { it.isFile }
            } else {
                null
            }
        }.getOrNull()
    }

    fun parseExecOptions(raw: String?): ExecOptions {
        if (raw.isNullOrBlank()) return ExecOptions()
        val json = JSONObject(raw)
        val timeout = json.optLong("timeoutSeconds", DEFAULT_SCRIPT_SECONDS)
            .coerceIn(MIN_SCRIPT_SECONDS, MAX_SCRIPT_SECONDS)
        val stdin = json.optString("stdin", "")
        require(stdin.length <= MAX_STDIN_CHARS) { "stdin is too large." }

        val cwd = if (json.has("cwd") && !json.isNull("cwd")) json.optString("cwd", "") else ""
        val envJson = json.optJSONObject("env")
        val extraEnv = linkedMapOf<String, String>()
        if (envJson != null) {
            val keys = envJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                require(ENV_KEY_REGEX.matches(key)) { "Invalid env key: $key" }
                require(extraEnv.size < MAX_EXTRA_ENV_COUNT) { "Too many env variables." }
                val value = envJson.optString(key, "")
                require(value.length <= MAX_ENV_VALUE_CHARS) { "Env value is too large: $key" }
                extraEnv[key] = value
            }
        }
        return ExecOptions(
            timeoutSeconds = timeout,
            stdin = stdin,
            cwd = cwd,
            extraEnv = extraEnv
        )
    }

    fun parseArgsJson(argsJson: String?): List<String> {
        if (argsJson.isNullOrBlank()) return emptyList()
        val trimmed = argsJson.trim()
        if (!trimmed.startsWith("[")) return emptyList()
        val arr = JSONArray(trimmed)
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                add(arr.optString(i, ""))
            }
        }
    }

    fun buildSpawnShellCommand(command: String, args: List<String>): String {
        val base = command.trim()
        if (args.isEmpty()) return base
        return buildString {
            append(base)
            for (arg in args) {
                append(' ')
                append(shellQuote(arg))
            }
        }
    }

    fun shellQuote(value: String): String {
        return "'" + value.replace("'", "'\"'\"'") + "'"
    }

    /**
     * Builds the environment map following official AxManager `environment.md`:
     * - `AXERON=true`, `AXERONVER=<int>`, `AXERON_PLUGIN=<id>`
     * - `AXERONDIR`, `AXERONBIN`, `AXERONXBIN`, `AXERONLIB`, `TMPDIR`, `HOSTNAME=axeron`
     * - `KSU=true` for KernelSU/dual-mode compatibility
     * - Does NOT emit invented `AXERONVERCODE`.
     */
    fun buildEnvironmentMap(
        moduleId: String,
        moduleDir: String,
        accessMode: ModuleSettings.AccessMode,
        trusted: Boolean,
        backgroundAllowed: Boolean,
        arch: String,
        extraEnv: Map<String, String> = emptyMap(),
        executionMode: ExecutionMode = ExecutionMode.SHIZUKU_SHELL,
        axeronDirOverride: String? = null,
        axeronLibDir: String? = null
    ): Map<String, String> {
        val basePath = "/product/bin:/apex/com.android.runtime/bin:/apex/com.android.art/bin:" +
            "/system_ext/bin:/system/bin:/system/xbin:/odm/bin:/vendor/bin:/vendor/xbin:/sbin:" +
            "/data/adb/apatch:/data/adb/ksu/bin"
        val profile = capabilityProfileFor(executionMode)
        val axeronDir = axeronDirOverride?.takeIf { it.isNotBlank() } ?: profile.axeronDir
        val axeronBin = "$axeronDir/bin"
        val axeronXbin = "$axeronDir/xbin"
        val tmpDir = "$axeronDir/cache"
        val normalizedModuleDir = moduleDir.trimEnd('/')
        val pluginBin = "$normalizedModuleDir/system/bin:$normalizedModuleDir/bin"

        val env = linkedMapOf(
            "MODDIR" to moduleDir,
            "MODPATH" to moduleDir,
            "ASH_STANDALONE" to "1",
            "KSU" to "true",
            "SHIZUKU_MODULE_ID" to moduleId,
            "SHIZUKU_MODULE_MODE" to accessMode.value,
            "SHIZUKU_MODULE_TRUSTED" to if (trusted) "1" else "0",
            "SHIZUKU_MODULE_BACKGROUND" to if (backgroundAllowed) "1" else "0",
            "AXERON" to "true",
            "AXERONVER" to AXERON_SERVER_VERSION.toString(),
            "AXERON_PLUGIN" to moduleId,
            "AXERONDIR" to axeronDir,
            "AXERONBIN" to axeronBin,
            "AXERONXBIN" to axeronXbin,
            "TMPDIR" to tmpDir,
            "HOSTNAME" to "axeron",
            "ARCH" to arch.ifBlank { "arm64-v8a" },
            "PATH" to "$pluginBin:$axeronXbin:$axeronBin:$basePath"
        )
        if (!axeronLibDir.isNullOrBlank()) {
            env["AXERONLIB"] = axeronLibDir
        }

        // Protected AxManager variables cannot be overridden by plugin-provided extraEnv.
        val lockedKeys = setOf(
            "AXERON", "AXERONVER", "AXERON_PLUGIN",
            "AXERONDIR", "AXERONBIN", "AXERONXBIN", "TMPDIR", "HOSTNAME"
        )
        extraEnv.forEach { (key, value) ->
            if (ENV_KEY_REGEX.matches(key) && key !in lockedKeys) {
                env[key] = value
            }
        }
        return env
    }

    fun formatAxeronExecResult(
        ok: Boolean,
        exitCode: Int,
        stdout: String,
        stderr: String,
        timedOut: Boolean = false,
        errorCategory: AxPluginErrorCategory? = null
    ): String {
        return JSONObject().apply {
            put("ok", ok)
            put("errno", exitCode)
            put("exitCode", exitCode)
            put("stdout", stdout)
            put("stderr", stderr)
            put("timedOut", timedOut)
            if (errorCategory != null) {
                put("errorCategory", errorCategory.name)
            }
        }.toString()
    }

    fun formatKsuExecOutput(stdout: String, stderr: String): String {
        return when {
            stderr.isBlank() -> stdout
            stdout.isBlank() -> stderr
            stdout.endsWith("\n") -> "$stdout$stderr"
            else -> "$stdout\n$stderr"
        }
    }

    /**
     * Builds the `moduleInfo()` JSON payload strictly honoring explicit user trust and access mode.
     * Being declared as an AxManager plugin NEVER automatically grants trust or bypasses Safe Mode.
     */
    fun buildModuleInfoJson(
        module: AdbModule,
        mode: ModuleSettings.AccessMode,
        trusted: Boolean,
        backgroundAllowed: Boolean,
        isAxManager: Boolean,
        connectionState: AxPluginConnectionState = AxPluginConnectionState.CONNECTED
    ): String {
        val customWebBridge = mode == ModuleSettings.AccessMode.CUSTOM && ModuleSettings.getCustomPermissionsSafe()
        val bridgeAllowed = module.enabled &&
            (trusted || (mode == ModuleSettings.AccessMode.FULL && module.declaresShellBridge) || (customWebBridge && module.declaresShellBridge))
        val networkAllowed = module.enabled && (trusted || mode == ModuleSettings.AccessMode.FULL)
        val downloadAllowed = module.enabled && (trusted || mode == ModuleSettings.AccessMode.FULL)

        return buildModuleInfoJsonExplicit(
            module = module,
            mode = mode,
            trusted = trusted,
            backgroundAllowed = backgroundAllowed,
            isAxManager = isAxManager,
            webBridgeAllowed = bridgeAllowed,
            webNetworkAllowed = networkAllowed,
            webDownloadAllowed = downloadAllowed,
            connectionState = connectionState
        )
    }

    fun buildModuleInfoJsonExplicit(
        module: AdbModule,
        mode: ModuleSettings.AccessMode,
        trusted: Boolean,
        backgroundAllowed: Boolean,
        isAxManager: Boolean,
        webBridgeAllowed: Boolean,
        webNetworkAllowed: Boolean = false,
        webDownloadAllowed: Boolean = false,
        connectionState: AxPluginConnectionState = AxPluginConnectionState.CONNECTED
    ): String {
        val actionAllowed = module.enabled && (trusted || mode == ModuleSettings.AccessMode.FULL)
        val serviceAllowed = module.enabled && (trusted || (mode == ModuleSettings.AccessMode.FULL && backgroundAllowed))
        return JSONObject().apply {
            put("ok", true)
            put("id", module.id)
            put("name", module.name)
            put("version", module.version ?: "")
            put("versionCode", module.versionCode ?: 0L)
            put("author", module.author ?: "")
            put("description", module.description ?: "")
            put("enabled", module.enabled)
            put("webRoot", module.webRoot?.absolutePath ?: "")
            put("moduleDir", module.directory.absolutePath)
            put("accessMode", mode.value)
            put("trusted", trusted)
            put("background", backgroundAllowed)
            put("isAxManagerPlugin", isAxManager)
            put("axeronPlugin", module.axeronPlugin ?: 0L)
            put("connectionState", connectionState.name)
            put("permissions", JSONObject().apply {
                put("action", actionAllowed)
                put("service", serviceAllowed)
                put("webBridge", webBridgeAllowed)
                put("webNetwork", webNetworkAllowed)
                put("webDownload", webDownloadAllowed)
                put("declaresShellBridge", module.declaresShellBridge)
            })
        }.toString()
    }

    private fun ModuleSettings.getCustomPermissionsSafe(): Boolean = runCatching {
        getCustomPermissions().webBridge
    }.getOrDefault(false)

    fun buildKernelsuEsModule(): String = """
        let callbackSeq = 0;
        function nextCb(prefix) {
            callbackSeq += 1;
            return '__' + prefix + '_' + Date.now() + '_' + callbackSeq;
        }
        function getBridge() {
            return window.ksu || window.Axeron || window.AxManager || window.AXManager || window.axmanager || window.OmniShizuku || window.Nightzuku || window.Shizuku || null;
        }
        export function exec(command, options = {}) {
            return new Promise((resolve) => {
                const bridge = getBridge();
                if (!bridge) {
                    resolve({ errno: -1, stdout: '', stderr: 'WebUI bridge unavailable' });
                    return;
                }
                const cbName = nextCb('ksu_exec');
                window[cbName] = (errno, stdout, stderr) => {
                    try { delete window[cbName]; } catch (_) {}
                    resolve({ errno: Number(errno), stdout: stdout || '', stderr: stderr || '' });
                };
                try {
                    bridge.exec(String(command), JSON.stringify(options || {}), cbName);
                } catch (e) {
                    try { delete window[cbName]; } catch (_) {}
                    resolve({ errno: -1, stdout: '', stderr: String(e && e.message ? e.message : e) });
                }
            });
        }
        function createEmitter() {
            const listeners = {};
            return {
                on(event, fn) {
                    (listeners[event] = listeners[event] || []).push(fn);
                    return this;
                },
                emit(event, ...args) {
                    const list = listeners[event] || [];
                    for (const fn of list) {
                        try { fn(...args); } catch (_) {}
                    }
                }
            };
        }
        export function spawn(command, args = [], options = {}) {
            let actualArgs = Array.isArray(args) ? args : [];
            let actualOpts = (!Array.isArray(args) && typeof args === 'object' && args !== null) ? args : (options || {});
            const child = createEmitter();
            child.stdout = createEmitter();
            child.stderr = createEmitter();
            const bridge = getBridge();
            if (!bridge || typeof bridge.spawn !== 'function') {
                setTimeout(() => {
                    child.emit('error', { exitCode: -1, message: 'spawn unavailable' });
                    child.emit('exit', -1);
                }, 0);
                return child;
            }
            const cbName = nextCb('ksu_spawn');
            window[cbName] = {
                stdout: child.stdout,
                stderr: child.stderr,
                emit(event, payload) {
                    child.emit(event, payload);
                    if (event === 'exit') {
                        try { delete window[cbName]; } catch (_) {}
                    }
                }
            };
            try {
                bridge.spawn(String(command), JSON.stringify(actualArgs), JSON.stringify(actualOpts), cbName);
            } catch (e) {
                try { delete window[cbName]; } catch (_) {}
                setTimeout(() => {
                    child.emit('error', { exitCode: -1, message: String(e && e.message ? e.message : e) });
                    child.emit('exit', -1);
                }, 0);
            }
            return child;
        }
        export function toast(message) {
            const bridge = getBridge();
            if (bridge && typeof bridge.toast === 'function') bridge.toast(String(message));
        }
        export function fullScreen(enable) {
            const bridge = getBridge();
            if (bridge && typeof bridge.fullScreen === 'function') bridge.fullScreen(Boolean(enable));
        }
        export function enableEdgeToEdge(enable = true) {
            const bridge = getBridge();
            if (bridge && typeof bridge.enableInsets === 'function') bridge.enableInsets(Boolean(enable));
        }
        export function moduleInfo() {
            const bridge = getBridge();
            if (!bridge) return {};
            try {
                const raw = typeof bridge.moduleInfo === 'function' ? bridge.moduleInfo() : bridge.getModuleInfo();
                return typeof raw === 'string' ? JSON.parse(raw) : (raw || {});
            } catch (_) {
                return {};
            }
        }
        export function listPackages(type = 'all') {
            const bridge = getBridge();
            if (!bridge || typeof bridge.listPackages !== 'function') return [];
            try { return JSON.parse(bridge.listPackages(String(type))); } catch (_) { return []; }
        }
        export function getPackagesInfo(packages = []) {
            const bridge = getBridge();
            if (!bridge || typeof bridge.getPackagesInfo !== 'function') return [];
            try { return JSON.parse(bridge.getPackagesInfo(JSON.stringify(packages))); } catch (_) { return []; }
        }
        export function exit() {
            const bridge = getBridge();
            if (bridge && typeof bridge.exit === 'function') bridge.exit();
        }
        export default { exec, spawn, toast, fullScreen, enableEdgeToEdge, moduleInfo, listPackages, getPackagesInfo, exit };
    """.trimIndent()

    /** ES module served at `ax://axeron.js/` per official AxManager `webui-api.md`. */
    fun buildAxeronEsModule(): String = """
        let axCallbackSeq = 0;
        function nextAxCb(prefix) {
            axCallbackSeq += 1;
            return '__' + prefix + '_' + Date.now() + '_' + axCallbackSeq;
        }
        function getAxBridge() {
            return window.Axeron || window.AxManager || window.AXManager || window.axmanager || window.ksu || null;
        }
        export function exec(command, options = {}) {
            return new Promise((resolve) => {
                const bridge = getAxBridge();
                if (!bridge) {
                    resolve({ errno: -1, stdout: '', stderr: 'Axeron bridge unavailable' });
                    return;
                }
                const cbName = nextAxCb('ax_exec');
                window[cbName] = (errno, stdout, stderr) => {
                    try { delete window[cbName]; } catch (_) {}
                    resolve({ errno: Number(errno), stdout: stdout || '', stderr: stderr || '' });
                };
                try {
                    bridge.exec(String(command), JSON.stringify(options || {}), cbName);
                } catch (e) {
                    try { delete window[cbName]; } catch (_) {}
                    resolve({ errno: -1, stdout: '', stderr: String(e && e.message ? e.message : e) });
                }
            });
        }
        export function spawn(command, args = [], options = {}) {
            let actualArgs = Array.isArray(args) ? args : [];
            let actualOpts = (!Array.isArray(args) && typeof args === 'object' && args !== null) ? args : (options || {});
            const listeners = { stdout: {}, stderr: {}, root: {} };
            const makeEmitter = (bucket) => ({
                on(event, fn) {
                    (bucket[event] = bucket[event] || []).push(fn);
                    return this;
                },
                emit(event, ...a) {
                    (bucket[event] || []).forEach((fn) => { try { fn(...a); } catch (_) {} });
                }
            });
            const child = makeEmitter(listeners.root);
            child.stdout = makeEmitter(listeners.stdout);
            child.stderr = makeEmitter(listeners.stderr);
            const bridge = getAxBridge();
            if (!bridge || typeof bridge.spawn !== 'function') {
                setTimeout(() => {
                    child.emit('error', { exitCode: -1, message: 'spawn unavailable' });
                    child.emit('exit', -1);
                }, 0);
                return child;
            }
            const cbName = nextAxCb('ax_spawn');
            window[cbName] = {
                stdout: child.stdout,
                stderr: child.stderr,
                emit(event, payload) {
                    child.emit(event, payload);
                    if (event === 'exit') {
                        try { delete window[cbName]; } catch (_) {}
                    }
                }
            };
            try {
                bridge.spawn(String(command), JSON.stringify(actualArgs), JSON.stringify(actualOpts), cbName);
            } catch (e) {
                try { delete window[cbName]; } catch (_) {}
                setTimeout(() => {
                    child.emit('error', { exitCode: -1, message: String(e && e.message ? e.message : e) });
                    child.emit('exit', -1);
                }, 0);
            }
            return child;
        }
        export function toast(message) {
            const bridge = getAxBridge();
            if (bridge && typeof bridge.toast === 'function') bridge.toast(String(message));
        }
        export default { exec, spawn, toast };
    """.trimIndent()

    fun buildInsetsCss(topPx: Int = 0, bottomPx: Int = 0, leftPx: Int = 0, rightPx: Int = 0): String = """
        :root {
            --safe-area-inset-top: ${topPx}px;
            --safe-area-inset-bottom: ${bottomPx}px;
            --safe-area-inset-left: ${leftPx}px;
            --safe-area-inset-right: ${rightPx}px;
            --window-inset-top: ${topPx}px;
            --window-inset-bottom: ${bottomPx}px;
            --window-inset-left: ${leftPx}px;
            --window-inset-right: ${rightPx}px;
        }
    """.trimIndent()

    fun buildColorsCss(isDark: Boolean): String = if (isDark) {
        """
        :root {
            --background: #141218;
            --on-background: #E6E0E9;
            --surface: #141218;
            --on-surface: #E6E0E9;
            --surface-container: #211F26;
            --primary: #D0BCFF;
            --on-primary: #381E72;
            --secondary-container: #4A4458;
            --on-secondary-container: #E8DEF8;
        }
        """.trimIndent()
    } else {
        """
        :root {
            --background: #FEF7FF;
            --on-background: #1D1B20;
            --surface: #FEF7FF;
            --on-surface: #1D1B20;
            --surface-container: #F3EDF7;
            --primary: #6750A4;
            --on-primary: #FFFFFF;
            --secondary-container: #E8DEF8;
            --on-secondary-container: #1D192B;
        }
        """.trimIndent()
    }
}
