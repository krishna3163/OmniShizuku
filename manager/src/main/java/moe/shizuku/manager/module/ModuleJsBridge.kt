package moe.shizuku.manager.module

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.DeadObjectException
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.util.Base64
import android.webkit.JavascriptInterface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.shizuku.server.IShizukuService
import org.json.JSONArray
import org.json.JSONObject
import rikka.shizuku.Shizuku
import moe.shizuku.server.IRemoteProcess
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection

class ModuleJsBridge(
    private val module: AdbModule,
    private val webView: android.webkit.WebView,
    private val commandReviewer: ModuleCommandReviewer? = null,
    private val onRequestFullScreen: ((Boolean) -> Unit)? = null,
    private val onRequestInsets: ((Boolean) -> Unit)? = null,
    private val onRequestExit: (() -> Unit)? = null,
    private val onRequestShortcut: (() -> Unit)? = null
) {

    @Volatile
    private var currentPageUrl: String? = null

    @Volatile
    private var sessionApproved: Boolean = false

    private val released = AtomicBoolean(false)
    private val activeProcesses = ConcurrentHashMap.newKeySet<IRemoteProcess>()
    private val iconCache = ConcurrentHashMap<String, String>()

    private val _connectionState = MutableStateFlow(computeInitialConnectionState())
    val connectionState: StateFlow<AxPluginConnectionState> = _connectionState.asStateFlow()

    fun updateCurrentUrl(url: String?) {
        if (!url.isNullOrBlank()) {
            currentPageUrl = url
        }
    }

    fun approveSessionCommands() {
        sessionApproved = true
    }

    fun refreshConnectionState(): AxPluginConnectionState {
        val state = computeInitialConnectionState()
        _connectionState.value = state
        return state
    }

    private fun computeInitialConnectionState(): AxPluginConnectionState {
        if (!module.enabled || !ModuleSettings.canExposeWebBridge(module)) {
            return AxPluginConnectionState.BRIDGE_DISABLED
        }
        if (module.minSdk != null && Build.VERSION.SDK_INT < module.minSdk) {
            return AxPluginConnectionState.ERROR
        }
        val binder = Shizuku.getBinder()
        if (binder == null || !Shizuku.pingBinder()) {
            return AxPluginConnectionState.SHIZUKU_UNAVAILABLE
        }
        if (!Shizuku.pingBinder()) {
            return AxPluginConnectionState.SHIZUKU_UNAVAILABLE
        }
        val hasPermission = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (!hasPermission) {
            return AxPluginConnectionState.PERMISSION_DENIED
        }
        return AxPluginConnectionState.CONNECTED
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        activeProcesses.forEach { proc ->
            runCatching { proc.destroy() }
        }
        activeProcesses.clear()
        iconCache.clear()
        _connectionState.value = AxPluginConnectionState.DISCONNECTED
    }

    private fun isOriginValid(): Boolean {
        val url = currentPageUrl ?: return false
        return AxBridgeProtocol.isOriginAllowed(url, module.webRoot)
    }

    /**
     * Adapter exposed as `window.ksu` so KernelSU-style calls (`ksu.exec(cmd)` returning stdout
     * directly, `ksu.spawn(...)`, `ksu.listPackages(...)`, etc.) follow KernelSU / AxManager spec
     * while `window.Axeron` / `window.Shizuku` return JSON objects with `errno` and `exitCode`.
     */
    inner class KsuAdapter {
        @JavascriptInterface
        fun getModuleInfo(): String = this@ModuleJsBridge.getModuleInfo()

        @JavascriptInterface
        fun moduleInfo(): String = this@ModuleJsBridge.getModuleInfo()

        @JavascriptInterface
        fun exec(command: String): String {
            if (!isOriginValid()) {
                AxPluginDiagnostics.record(
                    module.id, "ksu.exec", AxPluginErrorCategory.WEBUI_BRIDGE_UNAVAILABLE,
                    "Origin mismatch on ksu.exec"
                )
                return ""
            }
            val raw = execInternal(command, AxBridgeProtocol.ExecOptions())
            val json = runCatching { JSONObject(raw) }.getOrNull() ?: return ""
            return AxBridgeProtocol.formatKsuExecOutput(
                json.optString("stdout", ""),
                json.optString("stderr", "")
            )
        }

        @JavascriptInterface
        fun exec(command: String, optionsOrCallback: String?): String {
            if (!isOriginValid()) return ""
            val trimmed = optionsOrCallback?.trim().orEmpty()
            return if (trimmed.startsWith("{")) {
                val raw = execWithOptions(command, trimmed)
                val json = runCatching { JSONObject(raw) }.getOrNull() ?: return ""
                AxBridgeProtocol.formatKsuExecOutput(
                    json.optString("stdout", ""),
                    json.optString("stderr", "")
                )
            } else if (trimmed.isNotEmpty()) {
                execAsyncCallback(command, null, trimmed)
                ""
            } else {
                exec(command)
            }
        }

        @JavascriptInterface
        fun exec(command: String, optionsJson: String?, callbackFuncName: String?) {
            this@ModuleJsBridge.exec(command, optionsJson, callbackFuncName)
        }

        @JavascriptInterface
        fun executeShellCommand(command: String): String = exec(command)

        @JavascriptInterface
        fun spawn(command: String, argsJson: String?, callbackName: String?) {
            this@ModuleJsBridge.spawn(command, argsJson, null, callbackName)
        }

        @JavascriptInterface
        fun spawn(command: String, argsJson: String?, optionsJson: String?, callbackName: String?) {
            this@ModuleJsBridge.spawn(command, argsJson, optionsJson, callbackName)
        }

        @JavascriptInterface
        fun toast(msg: String?) = this@ModuleJsBridge.toast(msg)

        @JavascriptInterface
        fun fullScreen(enable: Boolean) = this@ModuleJsBridge.fullScreen(enable)

        @JavascriptInterface
        fun enableInsets(enable: Boolean) = this@ModuleJsBridge.enableInsets(enable)

        @JavascriptInterface
        fun exit() = this@ModuleJsBridge.exit()

        @JavascriptInterface
        fun createShortcut() = this@ModuleJsBridge.createShortcut()

        @JavascriptInterface
        fun listPackages(type: String?): String = this@ModuleJsBridge.listPackages(type)

        @JavascriptInterface
        fun getPackagesInfo(packagesJson: String?): String = this@ModuleJsBridge.getPackagesInfo(packagesJson)

        @JavascriptInterface
        fun getPackagesIcons(packagesJson: String?, size: Int): String =
            this@ModuleJsBridge.getPackagesIcons(packagesJson, size)

        @JavascriptInterface
        fun cacheAllPackageIcons(size: Int) = this@ModuleJsBridge.cacheAllPackageIcons(size)

        @JavascriptInterface
        fun readFile(path: String?): String = this@ModuleJsBridge.readFile(path)

        @JavascriptInterface
        fun writeFile(path: String?, content: String?): Boolean = this@ModuleJsBridge.writeFile(path, content)

        @JavascriptInterface
        fun listFile(path: String?): String = this@ModuleJsBridge.listFile(path)

        @JavascriptInterface
        fun copyFile(src: String?, dest: String?): Boolean = this@ModuleJsBridge.copyFile(src, dest)

        @JavascriptInterface
        fun moveFile(src: String?, dest: String?): Boolean = this@ModuleJsBridge.moveFile(src, dest)

        @JavascriptInterface
        fun removeFile(path: String?): Boolean = this@ModuleJsBridge.removeFile(path)

        @JavascriptInterface
        fun fileOutputStream(path: String?): String = fileOutputStream(path, false)

        @JavascriptInterface
        fun fileOutputStream(path: String?, append: Boolean): String {
            if (!isOriginValid() || path.isNullOrBlank()) return ""
            return runCatching {
                val clean = cleanRelativePath(path)
                val outFile = File(module.directory, clean)
                ensureInside(module.directory, outFile)
                outFile.parentFile?.mkdirs()
                val handle = "fos_${java.util.UUID.randomUUID().toString().replace("-", "")}"
                openStreams[handle] = java.io.FileOutputStream(outFile, append)
                handle
            }.getOrDefault("")
        }

        @JavascriptInterface
        fun writeStream(handle: String?, content: String?): Boolean {
            if (!isOriginValid()) return false
            val stream = handle?.let { openStreams[it] } ?: return false
            return runCatching {
                stream.write((content ?: "").toByteArray(Charsets.UTF_8))
                true
            }.getOrDefault(false)
        }

        @JavascriptInterface
        fun flushStream(handle: String?): Boolean {
            if (!isOriginValid()) return false
            val stream = handle?.let { openStreams[it] } ?: return false
            return runCatching {
                stream.flush()
                true
            }.getOrDefault(false)
        }

        @JavascriptInterface
        fun closeStream(handle: String?): Boolean {
            val stream = handle?.let { openStreams.remove(it) } ?: return false
            return runCatching {
                stream.flush()
                stream.close()
                true
            }.getOrDefault(false)
        }

        private val openStreams = java.util.concurrent.ConcurrentHashMap<String, java.io.FileOutputStream>()
    }

    val ksuAdapter: KsuAdapter by lazy { KsuAdapter() }

    @JavascriptInterface
    fun getModuleInfo(): String {
        if (!isOriginValid()) return "{}"
        val trusted = ModuleSettings.isModuleTrusted(module.id)
        val isAx = ModuleSettings.isAxManagerModule(module)
        val webBridgeAllowed = module.enabled &&
            ModuleSettings.canExposeWebBridge(module) &&
            (module.declaresShellBridge || trusted)
        return AxBridgeProtocol.buildModuleInfoJsonExplicit(
            module = module,
            mode = ModuleSettings.getAccessMode(),
            trusted = trusted,
            backgroundAllowed = ModuleSettings.canRunBackground(module),
            isAxManager = isAx,
            webBridgeAllowed = webBridgeAllowed,
            webNetworkAllowed = ModuleSettings.canUseWebNetwork(module),
            webDownloadAllowed = ModuleSettings.canDownloadWebFiles(module),
            connectionState = refreshConnectionState()
        )
    }

    @JavascriptInterface
    fun moduleInfo(): String = getModuleInfo()

    @JavascriptInterface
    fun exec(command: String): String {
        if (!isOriginValid()) {
            return shellError("Permission denied: Origin mismatch.", AxPluginErrorCategory.WEBUI_BRIDGE_UNAVAILABLE)
        }
        return execInternal(command, AxBridgeProtocol.ExecOptions())
    }

    @JavascriptInterface
    fun executeShellCommand(command: String): String {
        if (!isOriginValid()) return ""
        val raw = execInternal(command, AxBridgeProtocol.ExecOptions())
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return ""
        return AxBridgeProtocol.formatKsuExecOutput(
            json.optString("stdout", ""),
            json.optString("stderr", "")
        )
    }

    @JavascriptInterface
    fun exec(command: String, optionsOrCallback: String?): String {
        if (!isOriginValid()) {
            return shellError("Permission denied: Origin mismatch.", AxPluginErrorCategory.WEBUI_BRIDGE_UNAVAILABLE)
        }
        val trimmed = optionsOrCallback?.trim().orEmpty()
        return if (trimmed.startsWith("{")) {
            execWithOptions(command, trimmed)
        } else if (trimmed.isNotEmpty()) {
            execAsyncCallback(command, null, trimmed)
            ""
        } else {
            exec(command)
        }
    }

    /** KernelSU / AXManager standard async exec(cmd, optionsJson, callbackName) bridge. */
    @JavascriptInterface
    fun exec(command: String, optionsJson: String?, callbackFuncName: String?) {
        if (!isOriginValid()) {
            invokeJsCallback(callbackFuncName, AxBridgeProtocol.EXIT_ERROR, "", "Permission denied: Origin mismatch.")
            return
        }
        execAsyncCallback(command, optionsJson, callbackFuncName)
    }

    @JavascriptInterface
    fun spawn(command: String, argsJson: String?, callbackName: String?) {
        spawn(command, argsJson, null, callbackName)
    }

    @JavascriptInterface
    fun spawn(command: String, argsJson: String?, optionsJson: String?, callbackName: String?) {
        if (!isOriginValid()) {
            emitSpawnErrorAndExit(callbackName, AxBridgeProtocol.EXIT_ERROR, "Permission denied: Origin mismatch.")
            return
        }
        val cb = callbackName?.trim().orEmpty()
        if (cb.isBlank() || !CALLBACK_NAME_REGEX.matches(cb)) return

        Thread {
            if (released.get()) {
                emitSpawnErrorAndExit(cb, AxBridgeProtocol.EXIT_ERROR, "WebUI session closed.")
                return@Thread
            }
            val opts = runCatching { AxBridgeProtocol.parseExecOptions(optionsJson) }.getOrElse {
                emitSpawnErrorAndExit(cb, AxBridgeProtocol.EXIT_ERROR, it.message ?: "Invalid spawn options.")
                return@Thread
            }
            val args = runCatching { AxBridgeProtocol.parseArgsJson(argsJson) }.getOrElse {
                emitSpawnErrorAndExit(cb, AxBridgeProtocol.EXIT_ERROR, "Invalid spawn args.")
                return@Thread
            }
            val fullCommand = AxBridgeProtocol.buildSpawnShellCommand(command, args)
            val precheckError = precheckCommand(fullCommand)
            if (precheckError != null) {
                emitSpawnErrorAndExit(cb, AxBridgeProtocol.EXIT_ERROR, precheckError)
                return@Thread
            }

            val binder = Shizuku.getBinder()
            if (binder == null || !Shizuku.pingBinder()) {
                _connectionState.value = AxPluginConnectionState.SHIZUKU_UNAVAILABLE
                AxPluginDiagnostics.record(
                    module.id, "spawn", AxPluginErrorCategory.SHIZUKU_UNAVAILABLE,
                    "Shizuku service is not running."
                )
                emitSpawnErrorAndExit(cb, AxBridgeProtocol.EXIT_ERROR, "Shizuku service is not running.")
                return@Thread
            }

            var remote: IRemoteProcess? = null
            try {
                val service = IShizukuService.Stub.asInterface(binder)
                val stagedDir = AxPluginRuntimeStaging.stagePluginIfPossible(module)
                val effectiveModuleDir = stagedDir ?: module.directory.absolutePath
                val env = buildEnvironment(ModuleSettings.getAccessMode(), opts.extraEnv, effectiveModuleDir)
                val requestedCwd = if (opts.cwd.isNotBlank()) opts.cwd else effectiveModuleDir
                val processCwd = AxBridgeProtocol.resolveSafeProcessCwd(requestedCwd, stagedDir)
                val shellCommand = if (stagedDir != null && opts.cwd.isBlank()) {
                    AxBridgeProtocol.wrapCommandWithCwd(fullCommand, stagedDir)
                } else {
                    AxBridgeProtocol.wrapCommandWithCwd(fullCommand, processCwd)
                }
                val wrapped = service.newProcess(
                    arrayOf("sh", "-c", shellCommand),
                    env,
                    processCwd
                )
                remote = wrapped
                activeProcesses.add(wrapped)
                _connectionState.value = AxPluginConnectionState.CONNECTED

                val stdoutPfd = wrapped.inputStream
                val stderrPfd = wrapped.errorStream
                val stderrCollected = StringBuilder()

                val stdoutThread = Thread {
                    runCatching {
                        ParcelFileDescriptor.AutoCloseInputStream(stdoutPfd).bufferedReader(Charsets.UTF_8).use { r ->
                            val buf = CharArray(1024)
                            while (!released.get()) {
                                val read = r.read(buf)
                                if (read <= 0) break
                                emitSpawnStream(cb, "stdout", String(buf, 0, read))
                            }
                        }
                    }
                }
                val stderrThread = Thread {
                    runCatching {
                        ParcelFileDescriptor.AutoCloseInputStream(stderrPfd).bufferedReader(Charsets.UTF_8).use { r ->
                            val buf = CharArray(1024)
                            while (!released.get()) {
                                val read = r.read(buf)
                                if (read <= 0) break
                                val chunk = String(buf, 0, read)
                                synchronized(stderrCollected) {
                                    if (stderrCollected.length < 16384) stderrCollected.append(chunk)
                                }
                                emitSpawnStream(cb, "stderr", chunk)
                            }
                        }
                    }
                }
                stdoutThread.start()
                stderrThread.start()

                val finished = wrapped.waitForTimeout(opts.timeoutSeconds, TimeUnit.SECONDS.name)
                val exitCode = if (finished) {
                    wrapped.exitValue()
                } else {
                    wrapped.destroy()
                    runCatching { stdoutPfd.close() }
                    runCatching { stderrPfd.close() }
                    AxPluginDiagnostics.record(
                        module.id, "spawn", AxPluginErrorCategory.SERVICE_TIMEOUT,
                        "Spawned process timed out after ${opts.timeoutSeconds}s"
                    )
                    AxBridgeProtocol.EXIT_TIMEOUT
                }
                stdoutThread.join(1000)
                stderrThread.join(1000)

                if (exitCode != 0) {
                    val errMsg = synchronized(stderrCollected) { stderrCollected.toString().trim() }
                        .ifBlank { "Process exited with code $exitCode" }
                    emitSpawnErrorOnly(cb, exitCode, errMsg)
                }
                emitSpawnExit(cb, exitCode)
            } catch (e: DeadObjectException) {
                _connectionState.value = AxPluginConnectionState.DISCONNECTED
                AxPluginDiagnostics.record(
                    module.id, "spawn", AxPluginErrorCategory.BINDER_CONNECTION_FAILURE,
                    "Shizuku binder died during spawn", e
                )
                emitSpawnErrorAndExit(cb, AxBridgeProtocol.EXIT_ERROR, "Shizuku connection lost.")
            } catch (e: RemoteException) {
                _connectionState.value = AxPluginConnectionState.DISCONNECTED
                AxPluginDiagnostics.record(
                    module.id, "spawn", AxPluginErrorCategory.BINDER_CONNECTION_FAILURE,
                    "Shizuku remote error during spawn", e
                )
                emitSpawnErrorAndExit(cb, AxBridgeProtocol.EXIT_ERROR, e.message ?: "Shizuku IPC error.")
            } catch (e: Exception) {
                AxPluginDiagnostics.record(
                    module.id, "spawn", AxPluginErrorCategory.PLUGIN_PROCESS_CRASH,
                    "Spawn execution failed: ${e.message}", e
                )
                emitSpawnErrorAndExit(cb, AxBridgeProtocol.EXIT_ERROR, e.message ?: "Spawn failed.")
            } finally {
                remote?.let { activeProcesses.remove(it) }
            }
        }.start()
    }

    private fun execAsyncCallback(command: String, optionsJson: String?, callbackFuncName: String?) {
        Thread {
            if (released.get()) {
                invokeJsCallback(callbackFuncName, AxBridgeProtocol.EXIT_ERROR, "", "WebUI session closed.")
                return@Thread
            }
            val raw = runCatching {
                val opts = AxBridgeProtocol.parseExecOptions(optionsJson)
                execInternal(command, opts)
            }.getOrElse {
                shellError(it.message ?: "Exec error", AxPluginErrorCategory.PLUGIN_PROCESS_CRASH)
            }
            val json = runCatching { JSONObject(raw) }.getOrNull()
            val code = json?.optInt("errno", json.optInt("exitCode", AxBridgeProtocol.EXIT_ERROR))
                ?: AxBridgeProtocol.EXIT_ERROR
            val out = json?.optString("stdout", "") ?: ""
            val err = json?.optString("stderr", "") ?: ""
            invokeJsCallback(callbackFuncName, code, out, err)
        }.start()
    }

    private fun invokeJsCallback(callbackFuncName: String?, exitCode: Int, stdout: String, stderr: String) {
        val cb = callbackFuncName?.trim().orEmpty()
        if (cb.isBlank() || !CALLBACK_NAME_REGEX.matches(cb)) return
        val qOut = JSONObject.quote(stdout)
        val qErr = JSONObject.quote(stderr)
        val js = "if (typeof window.$cb === 'function') { window.$cb($exitCode, $qOut, $qErr); } else if (typeof $cb === 'function') { $cb($exitCode, $qOut, $qErr); }"
        webView.post {
            runCatching { webView.evaluateJavascript(js, null) }
        }
    }

    private fun emitSpawnStream(cb: String, stream: String, chunk: String) {
        val qChunk = JSONObject.quote(chunk)
        val js = "try { if (window.$cb && window.$cb.$stream && typeof window.$cb.$stream.emit === 'function') { window.$cb.$stream.emit('data', $qChunk); } } catch (_) {}"
        webView.post { runCatching { webView.evaluateJavascript(js, null) } }
    }

    private fun emitSpawnErrorOnly(cb: String, exitCode: Int, message: String) {
        val qMsg = JSONObject.quote(message)
        val js = "try { if (window.$cb && typeof window.$cb.emit === 'function') { window.$cb.emit('error', { exitCode: $exitCode, message: $qMsg }); } } catch (_) {}"
        webView.post { runCatching { webView.evaluateJavascript(js, null) } }
    }

    private fun emitSpawnExit(cb: String, exitCode: Int) {
        val js = "try { if (window.$cb && typeof window.$cb.emit === 'function') { window.$cb.emit('exit', $exitCode); } } catch (_) {}"
        webView.post { runCatching { webView.evaluateJavascript(js, null) } }
    }

    private fun emitSpawnErrorAndExit(cb: String?, exitCode: Int, message: String) {
        val safeCb = cb?.trim().orEmpty()
        if (safeCb.isBlank() || !CALLBACK_NAME_REGEX.matches(safeCb)) return
        emitSpawnErrorOnly(safeCb, exitCode, message)
        emitSpawnExit(safeCb, exitCode)
    }

    @JavascriptInterface
    fun fullScreen(enable: Boolean) {
        webView.post { runCatching { onRequestFullScreen?.invoke(enable) } }
    }

    @JavascriptInterface
    fun enableInsets(enable: Boolean) {
        webView.post { runCatching { onRequestInsets?.invoke(enable) } }
    }

    @JavascriptInterface
    fun exit() {
        webView.post { runCatching { onRequestExit?.invoke() } }
    }

    @JavascriptInterface
    fun createShortcut() {
        webView.post { runCatching { onRequestShortcut?.invoke() } }
    }

    @JavascriptInterface
    fun toast(msg: String?) {
        if (msg.isNullOrBlank()) return
        webView.post {
            runCatching { android.widget.Toast.makeText(webView.context, msg, android.widget.Toast.LENGTH_SHORT).show() }
        }
    }

    @JavascriptInterface
    fun listPackages(type: String?): String {
        if (!isOriginValid()) return "[]"
        return runCatching {
            val pm = webView.context.packageManager
            val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            val filter = type?.trim()?.lowercase().orEmpty()
            val arr = JSONArray()
            apps.asSequence()
                .filter { app ->
                    val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    when (filter) {
                        "user" -> !isSystem
                        "system" -> isSystem
                        else -> true
                    }
                }
                .map { it.packageName }
                .sorted()
                .forEach { arr.put(it) }
            arr.toString()
        }.getOrElse {
            AxPluginDiagnostics.record(
                module.id, "listPackages", AxPluginErrorCategory.PLUGIN_INIT_FAILURE,
                "Failed to list installed packages", it
            )
            "[]"
        }
    }

    @JavascriptInterface
    fun getPackagesInfo(packagesJson: String?): String {
        if (!isOriginValid()) return "[]"
        val requested = runCatching { AxBridgeProtocol.parseArgsJson(packagesJson) }.getOrDefault(emptyList())
        val pm = webView.context.packageManager
        val arr = JSONArray()
        for (pkg in requested) {
            val obj = JSONObject()
            obj.put("packageName", pkg)
            try {
                val pi = pm.getPackageInfo(pkg, 0)
                val ai = pi.applicationInfo
                val label = ai?.let { pm.getApplicationLabel(it)?.toString() } ?: pkg
                val isSystem = ai != null && (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pi.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    pi.versionCode.toLong()
                }
                obj.put("versionName", pi.versionName ?: "")
                obj.put("versionCode", versionCode)
                obj.put("appLabel", label)
                obj.put("isSystem", isSystem)
                obj.put("uid", ai?.uid ?: -1)
            } catch (e: Exception) {
                obj.put("error", e.message ?: "Package not found")
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    @JavascriptInterface
    fun getPackagesIcons(packagesJson: String?, size: Int): String {
        if (!isOriginValid()) return "[]"
        val requested = runCatching { AxBridgeProtocol.parseArgsJson(packagesJson) }.getOrDefault(emptyList())
        val targetSize = size.coerceIn(24, 256)
        val arr = JSONArray()
        for (pkg in requested) {
            val iconData = getOrEncodePackageIcon(pkg, targetSize)
            arr.put(JSONObject().apply {
                put("packageName", pkg)
                put("icon", iconData)
            })
        }
        return arr.toString()
    }

    @JavascriptInterface
    fun cacheAllPackageIcons(size: Int) {
        if (!isOriginValid()) return
        val targetSize = size.coerceIn(24, 256)
        Thread {
            runCatching {
                val pm = webView.context.packageManager
                pm.getInstalledApplications(0).forEach { app ->
                    if (released.get()) return@Thread
                    getOrEncodePackageIcon(app.packageName, targetSize)
                }
            }
        }.start()
    }

    fun getOrEncodePackageIcon(packageName: String, sizePx: Int = 96): String {
        val key = "$packageName:$sizePx"
        iconCache[key]?.let { return it }
        val encoded = runCatching {
            val pm = webView.context.packageManager
            val drawable = pm.getApplicationIcon(packageName)
            val bmp = drawableToBitmap(drawable, sizePx)
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
            "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrDefault("")
        if (encoded.isNotEmpty() && iconCache.size < 400) {
            iconCache[key] = encoded
        }
        return encoded
    }

    @JavascriptInterface
    fun readFile(path: String?): String {
        if (!isOriginValid() || path.isNullOrBlank()) return ""
        val raw = execInternal("cat ${AxBridgeProtocol.shellQuote(path)}", AxBridgeProtocol.ExecOptions())
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return ""
        return if (json.optBoolean("ok", false)) json.optString("stdout", "") else ""
    }

    @JavascriptInterface
    fun writeFile(path: String?, content: String?): Boolean {
        if (!isOriginValid() || path.isNullOrBlank()) return false
        val raw = execInternal(
            "cat > ${AxBridgeProtocol.shellQuote(path)}",
            AxBridgeProtocol.ExecOptions(stdin = content.orEmpty())
        )
        return runCatching { JSONObject(raw).optBoolean("ok", false) }.getOrDefault(false)
    }

    @JavascriptInterface
    fun listFile(path: String?): String {
        if (!isOriginValid() || path.isNullOrBlank()) return "[]"
        val raw = execInternal("ls -1A ${AxBridgeProtocol.shellQuote(path)}", AxBridgeProtocol.ExecOptions())
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return "[]"
        if (!json.optBoolean("ok", false)) return "[]"
        val arr = JSONArray()
        json.optString("stdout", "")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { arr.put(it) }
        return arr.toString()
    }

    @JavascriptInterface
    fun copyFile(src: String?, dest: String?): Boolean {
        if (!isOriginValid() || src.isNullOrBlank() || dest.isNullOrBlank()) return false
        val raw = execInternal(
            "cp -a ${AxBridgeProtocol.shellQuote(src)} ${AxBridgeProtocol.shellQuote(dest)}",
            AxBridgeProtocol.ExecOptions()
        )
        return runCatching { JSONObject(raw).optBoolean("ok", false) }.getOrDefault(false)
    }

    @JavascriptInterface
    fun moveFile(src: String?, dest: String?): Boolean {
        if (!isOriginValid() || src.isNullOrBlank() || dest.isNullOrBlank()) return false
        val raw = execInternal(
            "mv ${AxBridgeProtocol.shellQuote(src)} ${AxBridgeProtocol.shellQuote(dest)}",
            AxBridgeProtocol.ExecOptions()
        )
        return runCatching { JSONObject(raw).optBoolean("ok", false) }.getOrDefault(false)
    }

    @JavascriptInterface
    fun removeFile(path: String?): Boolean {
        if (!isOriginValid() || path.isNullOrBlank()) return false
        val raw = execInternal(
            "rm -rf ${AxBridgeProtocol.shellQuote(path)}",
            AxBridgeProtocol.ExecOptions()
        )
        return runCatching { JSONObject(raw).optBoolean("ok", false) }.getOrDefault(false)
    }

    @JavascriptInterface
    fun execWithOptions(command: String, optionsJson: String): String {
        if (!isOriginValid()) {
            return shellError("Permission denied: Origin mismatch.", AxPluginErrorCategory.WEBUI_BRIDGE_UNAVAILABLE)
        }
        return try {
            execInternal(command, AxBridgeProtocol.parseExecOptions(optionsJson))
        } catch (e: Exception) {
            AxPluginDiagnostics.record(
                module.id, "execWithOptions", AxPluginErrorCategory.UNSUPPORTED_PLUGIN_API,
                "Invalid exec options: ${e.message}", e
            )
            shellError(e.message ?: "Invalid exec options.", AxPluginErrorCategory.UNSUPPORTED_PLUGIN_API)
        }
    }

    @JavascriptInterface
    fun download(url: String, relativeWebPath: String): String {
        if (!isOriginValid()) {
            return JSONObject().apply {
                put("ok", false)
                put("url", url)
                put("path", relativeWebPath)
                put("error", "Permission denied: Origin mismatch.")
            }.toString()
        }
        val result = JSONObject()
        return try {
            ensureModuleUsableForWebFiles()
            val outFile = resolveWebFile(relativeWebPath)
            val bytes = downloadHttpsToFile(url, outFile)
            result.apply {
                put("ok", true)
                put("url", url)
                put("path", relativeWebPath)
                put("bytes", bytes)
            }.toString()
        } catch (e: Exception) {
            result.apply {
                put("ok", false)
                put("url", url)
                put("path", relativeWebPath)
                put("error", e.message ?: "Download failed.")
            }.toString()
        }
    }

    private fun precheckCommand(command: String): String? {
        if (released.get()) return "WebUI session closed."
        if (command.isBlank()) return "Command is blank."
        if (!module.enabled) {
            AxPluginDiagnostics.record(
                module.id, "exec", AxPluginErrorCategory.PLUGIN_INIT_FAILURE,
                "Module is disabled."
            )
            return "Module is disabled."
        }
        if (module.minSdk != null && Build.VERSION.SDK_INT < module.minSdk) {
            AxPluginDiagnostics.record(
                module.id, "exec", AxPluginErrorCategory.INCOMPATIBLE_ANDROID_VERSION,
                "Plugin requires Android API ${module.minSdk} (device is ${Build.VERSION.SDK_INT})."
            )
            return "Plugin requires Android API ${module.minSdk}."
        }
        val trusted = ModuleSettings.isModuleTrusted(module.id)
        if (!trusted && !module.declaresShellBridge) {
            AxPluginDiagnostics.record(
                module.id, "exec", AxPluginErrorCategory.WEBUI_BRIDGE_UNAVAILABLE,
                "Module does not declare usesShellBridge=true and is not trusted."
            )
            return "Permission denied: module.prop must declare usesShellBridge=true."
        }
        if (!ModuleSettings.canExposeWebBridge(module)) {
            _connectionState.value = AxPluginConnectionState.BRIDGE_DISABLED
            AxPluginDiagnostics.record(
                module.id, "exec", AxPluginErrorCategory.WEBUI_BRIDGE_UNAVAILABLE,
                "WebUI shell bridge is blocked by module access policy."
            )
            return "Permission denied: WebUI shell bridge is blocked by module access policy."
        }
        if (!Shizuku.pingBinder()) {
            _connectionState.value = AxPluginConnectionState.SHIZUKU_UNAVAILABLE
            AxPluginDiagnostics.record(
                module.id, "exec", AxPluginErrorCategory.SHIZUKU_UNAVAILABLE,
                "Shizuku service is not running."
            )
            return "Shizuku service is not running."
        }
        val hasPermission = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (!hasPermission) {
            _connectionState.value = AxPluginConnectionState.PERMISSION_DENIED
            AxPluginDiagnostics.record(
                module.id, "exec", AxPluginErrorCategory.SHIZUKU_PERMISSION_DENIED,
                "Shizuku permission is not granted."
            )
            return "Shizuku permission denied."
        }
        if (ModuleSettings.shouldRequireReCommandForWebUi(module) && !sessionApproved) {
            val approved = commandReviewer?.confirmCommand(
                ModuleCommandRequest(
                    module = module,
                    source = ModuleCommandSource.WEB_UI,
                    command = command
                )
            ) ?: false
            if (!approved) {
                AxPluginDiagnostics.record(
                    module.id, "exec", AxPluginErrorCategory.WEBUI_BRIDGE_UNAVAILABLE,
                    "Command rejected by ReCommand."
                )
                return "Command rejected by ReCommand."
            }
        }
        return null
    }

    private fun execInternal(command: String, options: AxBridgeProtocol.ExecOptions): String {
        val precheckError = precheckCommand(command)
        if (precheckError != null) {
            return shellError(precheckError)
        }

        val binder = Shizuku.getBinder()
        if (binder == null || !Shizuku.pingBinder()) {
            _connectionState.value = AxPluginConnectionState.SHIZUKU_UNAVAILABLE
            AxPluginDiagnostics.record(
                module.id, "exec", AxPluginErrorCategory.SHIZUKU_UNAVAILABLE,
                "Shizuku service is not running."
            )
            return shellError("Shizuku service is not running.", AxPluginErrorCategory.SHIZUKU_UNAVAILABLE)
        }

        var remoteProcess: IRemoteProcess? = null
        return try {
            val service = IShizukuService.Stub.asInterface(binder)
            val stagedDir = AxPluginRuntimeStaging.stagePluginIfPossible(module)
            val effectiveModuleDir = stagedDir ?: module.directory.absolutePath
            val env = buildEnvironment(ModuleSettings.getAccessMode(), options.extraEnv, effectiveModuleDir)
            val requestedCwd = if (options.cwd.isNotBlank()) options.cwd else effectiveModuleDir
            val processCwd = AxBridgeProtocol.resolveSafeProcessCwd(requestedCwd, stagedDir)
            val shellCommand = if (stagedDir != null && options.cwd.isBlank()) {
                AxBridgeProtocol.wrapCommandWithCwd(command, stagedDir)
            } else {
                AxBridgeProtocol.wrapCommandWithCwd(command, processCwd)
            }
            val remote = service.newProcess(
                arrayOf("sh", "-c", shellCommand),
                env,
                processCwd
            )
            remoteProcess = remote
            activeProcesses.add(remote)
            _connectionState.value = AxPluginConnectionState.CONNECTED

            val stdoutPfd = remote.inputStream
            val stderrPfd = remote.errorStream
            var stdout = ""
            var stderr = ""
            val stdoutThread = Thread {
                try {
                    stdout = readStreamTail(stdoutPfd)
                } catch (_: Exception) {
                }
            }
            val stderrThread = Thread {
                try {
                    stderr = readStreamTail(stderrPfd)
                } catch (_: Exception) {
                }
            }
            stdoutThread.start()
            stderrThread.start()

            ParcelFileDescriptor.AutoCloseOutputStream(remote.outputStream).use { output ->
                if (options.stdin.isNotEmpty()) {
                    output.write(options.stdin.toByteArray(Charsets.UTF_8))
                    output.flush()
                }
            }

            val finished = remote.waitForTimeout(options.timeoutSeconds, TimeUnit.SECONDS.name)
            val exitCode = if (finished) {
                remote.exitValue()
            } else {
                remote.destroy()
                runCatching { stdoutPfd.close() }
                runCatching { stderrPfd.close() }
                AxPluginDiagnostics.record(
                    module.id, "exec", AxPluginErrorCategory.SERVICE_TIMEOUT,
                    "Command timed out after ${options.timeoutSeconds}s"
                )
                AxBridgeProtocol.EXIT_TIMEOUT
            }
            stdoutThread.join(1000)
            stderrThread.join(1000)

            AxBridgeProtocol.formatAxeronExecResult(
                ok = finished && exitCode == 0,
                exitCode = exitCode,
                stdout = stdout,
                stderr = stderr,
                timedOut = !finished
            )
        } catch (e: DeadObjectException) {
            _connectionState.value = AxPluginConnectionState.DISCONNECTED
            AxPluginDiagnostics.record(
                module.id, "exec", AxPluginErrorCategory.BINDER_CONNECTION_FAILURE,
                "Shizuku binder died during command execution", e
            )
            shellError("Shizuku binder connection lost.", AxPluginErrorCategory.BINDER_CONNECTION_FAILURE)
        } catch (e: RemoteException) {
            _connectionState.value = AxPluginConnectionState.DISCONNECTED
            AxPluginDiagnostics.record(
                module.id, "exec", AxPluginErrorCategory.BINDER_CONNECTION_FAILURE,
                "Shizuku IPC failed during command execution", e
            )
            shellError(e.message ?: "Shizuku IPC failure.", AxPluginErrorCategory.BINDER_CONNECTION_FAILURE)
        } catch (e: Exception) {
            AxPluginDiagnostics.record(
                module.id, "exec", AxPluginErrorCategory.PLUGIN_PROCESS_CRASH,
                "Command execution failed: ${e.message}", e
            )
            shellError(e.message ?: "Unknown error", AxPluginErrorCategory.PLUGIN_PROCESS_CRASH)
        } finally {
            remoteProcess?.let { activeProcesses.remove(it) }
        }
    }

    private fun buildEnvironment(
        mode: ModuleSettings.AccessMode,
        extraEnv: Map<String, String>,
        effectiveModuleDir: String = module.directory.absolutePath
    ): Array<String> {
        return AxBridgeProtocol.buildEnvironmentMap(
            moduleId = module.id,
            moduleDir = effectiveModuleDir,
            accessMode = mode,
            trusted = ModuleSettings.isModuleTrusted(module.id),
            backgroundAllowed = ModuleSettings.canRunBackground(module),
            arch = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            extraEnv = extraEnv
        ).map { (key, value) -> "$key=$value" }.toTypedArray()
    }

    private fun readStreamTail(fd: ParcelFileDescriptor): String {
        return ParcelFileDescriptor.AutoCloseInputStream(fd).reader(Charsets.UTF_8).use { reader ->
            val buffer = CharArray(DEFAULT_BUFFER_SIZE)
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

    private fun resolveModuleDirectory(relativePath: String): File {
        if (relativePath.isBlank() || relativePath == ".") return module.directory
        val candidate = File(relativePath)
        if (candidate.isAbsolute) {
            if (candidate.isDirectory) return candidate
            error("cwd is not a directory: $relativePath")
        }
        val clean = cleanRelativePath(relativePath)
        val directory = File(module.directory, clean)
        ensureInside(module.directory, directory)
        require(directory.isDirectory) { "cwd is not a directory: $relativePath" }
        return directory
    }

    private fun ensureModuleUsableForWebFiles() {
        require(module.enabled) { "Module is disabled." }
        require(module.webRoot?.isDirectory == true) { "Module has no WebUI root." }
        require(module.declaresShellBridge || ModuleSettings.isModuleTrusted(module.id)) {
            "module.prop must declare usesShellBridge=true."
        }
        require(ModuleSettings.canUseWebNetwork(module) || ModuleSettings.isModuleTrusted(module.id)) {
            "WebUI network access is blocked by module access policy."
        }
        require(ModuleSettings.canDownloadWebFiles(module)) { "WebUI download is blocked by module access policy." }
    }

    private fun resolveWebFile(relativeWebPath: String): File {
        val root = module.webRoot ?: error("Module has no WebUI root.")
        val clean = cleanRelativePath(relativeWebPath)
        if (!ModuleSettings.isModuleTrusted(module.id)) {
            require(!clean.equals("index.html", ignoreCase = true) && !clean.endsWith("/index.html", ignoreCase = true)) {
                "download() cannot overwrite WebUI entry files."
            }
        }
        val file = File(root, clean)
        ensureInside(root, file)
        require(!file.isDirectory) { "Destination is a directory." }
        return file
    }

    private fun cleanRelativePath(path: String): String {
        val clean = path.replace('\\', '/').trim('/')
        require(clean.isNotBlank()) { "Path is blank." }
        val parts = clean.split('/')
        require(parts.none { it.isBlank() || it == "." || it == ".." }) { "Unsafe path: $path" }
        return clean
    }

    private fun ensureInside(root: File, file: File) {
        val rootPath = root.canonicalFile.toPath()
        val filePath = file.canonicalFile.toPath()
        require(filePath.startsWith(rootPath)) { "Path escapes module directory." }
    }

    private fun downloadHttpsToFile(rawUrl: String, outFile: File): Long {
        var current = parseHttpsUrl(rawUrl)
        var redirects = 0

        while (true) {
            val connection = (current.openConnection() as HttpsURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = NETWORK_TIMEOUT_MS
                readTimeout = NETWORK_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Shizuku-Module-WebUI/1.0")
            }

            try {
                val code = connection.responseCode
                if (code in REDIRECT_CODES) {
                    redirects++
                    require(redirects <= MAX_REDIRECTS) { "Too many redirects." }
                    val location = connection.getHeaderField("Location")
                        ?: throw IllegalStateException("Redirect without Location header.")
                    current = parseHttpsUrl(URL(current, location).toString())
                    continue
                }

                require(code in 200..299) { "HTTP $code while downloading $current" }
                val parent = outFile.parentFile ?: error("Destination has no parent directory.")
                parent.mkdirs()
                val tmp = File.createTempFile("download-", ".tmp", parent)
                var total = 0L
                try {
                    BufferedInputStream(connection.inputStream).use { input ->
                        tmp.outputStream().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                total += read.toLong()
                                require(total <= MAX_DOWNLOAD_BYTES) { "Downloaded file is too large." }
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                    if (outFile.exists()) outFile.delete()
                    check(tmp.renameTo(outFile)) { "Unable to save downloaded file." }
                    return total
                } finally {
                    if (tmp.exists()) tmp.delete()
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun parseHttpsUrl(raw: String): URL {
        val url = URL(raw.trim())
        require(url.protocol.equals("https", ignoreCase = true)) { "Only HTTPS URLs are allowed." }
        require(!url.host.isNullOrBlank()) { "URL host is blank." }
        return url
    }

    private fun shellError(
        message: String,
        category: AxPluginErrorCategory? = null
    ): String {
        return AxBridgeProtocol.formatAxeronExecResult(
            ok = false,
            exitCode = AxBridgeProtocol.EXIT_ERROR,
            stdout = "",
            stderr = message,
            timedOut = false,
            errorCategory = category
        )
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val bmp = drawable.bitmap
            if (bmp.width == sizePx && bmp.height == sizePx) return bmp
            return Bitmap.createScaledBitmap(bmp, sizePx, sizePx, true)
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    companion object {
        private const val MAX_OUTPUT_CHARS = 64 * 1024
        private const val MAX_DOWNLOAD_BYTES = 20L * 1024L * 1024L
        private const val NETWORK_TIMEOUT_MS = 15_000
        private const val MAX_REDIRECTS = 5
        private val CALLBACK_NAME_REGEX = Regex("""^[A-Za-z_$][A-Za-z0-9_$.]{0,80}$""")
        private val REDIRECT_CODES = setOf(
            HttpURLConnection.HTTP_MOVED_PERM,
            HttpURLConnection.HTTP_MOVED_TEMP,
            HttpURLConnection.HTTP_SEE_OTHER,
            307,
            308
        )
    }
}
