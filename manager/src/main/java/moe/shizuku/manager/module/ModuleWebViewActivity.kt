package moe.shizuku.manager.module

import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Bundle
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CancellableContinuation
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import moe.shizuku.manager.R
import moe.shizuku.manager.app.AppActivity
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme
import moe.shizuku.manager.ui.compose.ShizukuScaffold
import rikka.shizuku.Shizuku
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.resume

private data class PendingCommand(
    val request: ModuleCommandRequest,
    val continuation: CancellableContinuation<Boolean>
)

class ModuleWebViewActivity : AppActivity() {

    private val pendingCommands = mutableStateListOf<PendingCommand>()

    private var webView: WebView? = null
    private var bridge: ModuleJsBridge? = null
    private var reloadGeneration by mutableIntStateOf(0)
    private var bridgeExposedState by mutableStateOf(false)
    private var connectionState by mutableStateOf(AxPluginConnectionState.CONNECTING)

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        runOnUiThread {
            val state = bridge?.refreshConnectionState() ?: computeConnectionState()
            connectionState = state
            if (state == AxPluginConnectionState.CONNECTED) {
                webView?.reload()
            }
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        runOnUiThread {
            connectionState = AxPluginConnectionState.DISCONNECTED
            bridge?.refreshConnectionState()
        }
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        runOnUiThread {
            val state = bridge?.refreshConnectionState() ?: computeConnectionState()
            connectionState = state
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                webView?.reload()
            }
        }
    }

    private var activeModule: AdbModule? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val moduleId = (intent.getStringExtra(EXTRA_MODULE_ID)
            ?: intent.data?.lastPathSegment.orEmpty()).trim()
        val modulesRoot = AdbModuleManager.modulesRoot(this)
        val safeModuleId = moduleId.takeIf {
            it.isNotEmpty() && !it.contains("..") && !it.contains('/') && !it.contains('\\') && '\u0000' !in it
        }
        val moduleDir = safeModuleId?.let { id ->
            runCatching {
                val rootPath = modulesRoot.canonicalPath
                val candidate = File(modulesRoot, id)
                if (candidate.canonicalPath.startsWith(rootPath + File.separator)) candidate else null
            }.getOrNull()
        }
        val module = moduleDir?.let { AdbModuleManager.readModule(it) }
        val index = module?.webRoot?.resolve("index.html")
        if (module == null || index?.isFile != true) {
            AxPluginDiagnostics.record(
                moduleId.ifBlank { "unknown" },
                "openWebUi",
                AxPluginErrorCategory.MISSING_PLUGIN_COMPONENT,
                "WebUI index.html not found for module"
            )
            Toast.makeText(this, R.string.modules_webui_not_found, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        activeModule = module

        if (module.minSdk != null && Build.VERSION.SDK_INT < module.minSdk) {
            AxPluginDiagnostics.record(
                module.id,
                "openWebUi",
                AxPluginErrorCategory.INCOMPATIBLE_ANDROID_VERSION,
                "Plugin requires Android API ${module.minSdk} (current: ${Build.VERSION.SDK_INT})"
            )
        }

        Shizuku.addBinderReceivedListener(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)

        setContent {
            var reportedFullyDrawn by remember { mutableStateOf(false) }
            val reportDrawnOnce = {
                if (!reportedFullyDrawn) {
                    reportedFullyDrawn = true
                    runCatching { reportFullyDrawn() }
                }
            }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                reportDrawnOnce()
                connectionState = withContext(Dispatchers.IO) { computeConnectionState() }
            }
            val trusted = ModuleSettings.isModuleTrusted(module.id)
            val webNetworkAllowed = ModuleSettings.canUseWebNetwork(module)
            val exposeBridge = module.enabled &&
                ModuleSettings.canExposeWebBridge(module) &&
                (module.declaresShellBridge || trusted)
            bridgeExposedState = exposeBridge

            val liveBridgeState = bridge?.connectionState?.collectAsStateWithLifecycle()?.value ?: connectionState
            val effectiveState = if (!exposeBridge) {
                AxPluginConnectionState.BRIDGE_DISABLED
            } else {
                liveBridgeState
            }

            ShizukuExpressiveTheme {
                ShizukuScaffold(
                    title = module.name,
                    onNavigateUp = { finish() }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                    ) {
                        if (effectiveState != AxPluginConnectionState.CONNECTED) {
                            ConnectionStatusBanner(
                                state = effectiveState,
                                module = module,
                                onTrustAndEnable = {
                                    ModuleSettings.setModuleTrusted(module.id, true)
                                    if (!module.enabled) {
                                        lifecycleScope.launch {
                                            withContext(Dispatchers.IO) {
                                                AdbModuleManager.setEnabled(module, true)
                                            }
                                            reloadGeneration++
                                            recreate()
                                        }
                                    } else {
                                        reloadGeneration++
                                        recreate()
                                    }
                                },
                                onRequestShizukuPermission = {
                                    runCatching {
                                        if (Shizuku.pingBinder()) {
                                            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
                                        }
                                    }
                                },
                                onRetry = {
                                    connectionState = bridge?.refreshConnectionState() ?: computeConnectionState()
                                    webView?.reload()
                                }
                            )
                        }

                        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                            Configuration.UI_MODE_NIGHT_YES

                        var webViewUnavailable by remember { mutableStateOf(false) }
                        androidx.compose.runtime.LaunchedEffect(webViewUnavailable) {
                            if (webViewUnavailable) {
                                reportDrawnOnce()
                            }
                        }
                        if (webViewUnavailable) {
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Android System WebView is unavailable or updating on this device. Install or enable WebView to open this module UI.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else AndroidView(
                            factory = { context ->
                                val instance = try {
                                    WebView(context)
                                } catch (e: Throwable) {
                                    android.util.Log.e("ModuleWebViewActivity", "WebView initialization failed", e)
                                    webViewUnavailable = true
                                    return@AndroidView android.view.View(context)
                                }
                                instance.apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.allowFileAccessFromFileURLs = false
                                    settings.allowUniversalAccessFromFileURLs = false
                                    settings.blockNetworkLoads = false
                                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    runCatching { CookieManager.getInstance().setAcceptThirdPartyCookies(this, false) }

                                    val jsBridge = if (exposeBridge) {
                                        ModuleJsBridge(
                                            module = module,
                                            webView = this,
                                            commandReviewer = { request ->
                                                if (isFinishing || isDestroyed || Looper.myLooper() == Looper.getMainLooper()) {
                                                    false
                                                } else {
                                                    runBlocking {
                                                        kotlinx.coroutines.withTimeoutOrNull(COMMAND_REVIEW_TIMEOUT_MS) {
                                                            confirmCommand(request)
                                                        } ?: false
                                                    }
                                                }
                                            },
                                            onRequestFullScreen = { enable -> applyFullScreen(enable) },
                                            onRequestInsets = { enable ->
                                                WindowCompat.setDecorFitsSystemWindows(window, !enable)
                                            },
                                            onRequestExit = { finish() },
                                            onRequestShortcut = {
                                                ModuleShortcutHelper.addModuleShortcut(this@ModuleWebViewActivity, module)
                                            }
                                        ).also { created ->
                                            bridge = created
                                            connectionState = created.refreshConnectionState()
                                            addJavascriptInterface(created, "Shizuku")
                                            addJavascriptInterface(created, "Nightzuku")
                                            addJavascriptInterface(created, "OmniShizuku")
                                            addJavascriptInterface(created.ksuAdapter, "ksu")
                                            addJavascriptInterface(created, "axmanager")
                                            addJavascriptInterface(created, "AxManager")
                                            addJavascriptInterface(created, "AXManager")
                                            addJavascriptInterface(created, "Axeron")
                                        }
                                    } else {
                                        null
                                    }

                                    webViewClient = LocalModuleWebViewClient(
                                        module = module,
                                        webNetworkAllowed = webNetworkAllowed,
                                        isDarkTheme = isDark,
                                        onUrlActive = { url -> jsBridge?.updateCurrentUrl(url) },
                                        onPageReady = { runOnUiThread { reportDrawnOnce() } }
                                    )

                                    val startUrl = LocalModuleWebViewClient.moduleUrl()
                                    jsBridge?.updateCurrentUrl(startUrl)
                                    loadUrl(startUrl)
                                }.also { webView = it }
                            },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }

                val currentPending = pendingCommands.firstOrNull()
                currentPending?.let { pending ->
                    ReCommandDialog(
                        request = pending.request,
                        onDismiss = {
                            if (pending.continuation.isActive) {
                                pending.continuation.resume(false)
                            }
                            pendingCommands.remove(pending)
                        },
                        onReject = {
                            if (pending.continuation.isActive) {
                                pending.continuation.resume(false)
                            }
                            pendingCommands.remove(pending)
                        },
                        onApprove = {
                            bridge?.approveSessionCommands()
                            if (pending.continuation.isActive) {
                                pending.continuation.resume(true)
                            }
                            pendingCommands.remove(pending)
                        }
                    )
                }
            }
        }
    }

    private fun computeConnectionState(): AxPluginConnectionState {
        val mod = activeModule ?: return AxPluginConnectionState.ERROR
        if (!mod.enabled || !ModuleSettings.canExposeWebBridge(mod)) {
            return AxPluginConnectionState.BRIDGE_DISABLED
        }
        if (mod.minSdk != null && Build.VERSION.SDK_INT < mod.minSdk) {
            return AxPluginConnectionState.ERROR
        }
        val binder = Shizuku.getBinder()
        if (binder == null || !Shizuku.pingBinder()) {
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

    private fun applyFullScreen(enable: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (enable) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)

        bridge?.release()
        bridge = null

        webView?.let { view ->
            (view.parent as? android.view.ViewGroup)?.removeView(view)
            view.removeJavascriptInterface("Shizuku")
            view.removeJavascriptInterface("Nightzuku")
            view.removeJavascriptInterface("OmniShizuku")
            view.removeJavascriptInterface("ksu")
            view.removeJavascriptInterface("axmanager")
            view.removeJavascriptInterface("AxManager")
            view.removeJavascriptInterface("AXManager")
            view.removeJavascriptInterface("Axeron")
            view.stopLoading()
            view.webViewClient = WebViewClient()
            view.destroy()
        }
        webView = null
        pendingCommands.forEach { pending ->
            if (pending.continuation.isActive) {
                pending.continuation.resume(false)
            }
        }
        pendingCommands.clear()
        super.onDestroy()
    }

    private suspend fun confirmCommand(request: ModuleCommandRequest): Boolean = suspendCancellableCoroutine { continuation ->
        val resumed = AtomicBoolean(false)
        fun resumeOnce(value: Boolean) {
            if (resumed.compareAndSet(false, true) && continuation.isActive) {
                continuation.resume(value)
            }
        }
        runOnUiThread {
            if (isFinishing || isDestroyed) {
                resumeOnce(false)
                return@runOnUiThread
            }
            val isDuplicate = pendingCommands.any {
                it.request.module.id == request.module.id &&
                    it.request.source == request.source &&
                    it.request.command == request.command
            }
            if (isDuplicate) {
                resumeOnce(false)
                return@runOnUiThread
            }
            val item = PendingCommand(request, continuation)
            pendingCommands.add(item)
            continuation.invokeOnCancellation {
                resumed.set(true)
                runOnUiThread {
                    pendingCommands.remove(item)
                }
            }
        }
    }

    private class LocalModuleWebViewClient(
        private val module: AdbModule,
        private val webNetworkAllowed: Boolean,
        private val isDarkTheme: Boolean,
        private val onUrlActive: (String?) -> Unit,
        private val onPageReady: () -> Unit
    ) : WebViewClient() {

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            onUrlActive(url)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            onPageReady()
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val uri = request.url
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase().orEmpty()
            val path = uri.path.orEmpty()

            // Virtual ES modules for AxManager / KernelSU WebUIs (local + CDN ESM fallback)
            val isKernelsuCdn = (scheme == "https" && (
                (host == "cdn.jsdelivr.net" && path.startsWith("/npm/kernelsu")) ||
                (host == "esm.sh" && path.startsWith("/kernelsu")) ||
                (host == "unpkg.com" && path.startsWith("/kernelsu"))
            ))
            val isAxeronJs = (scheme == "ax" && host == "axeron.js") ||
                (isVirtualHost(scheme, host) && (path == "/internal/axeron.js" || path == "/axeron.js"))
            val isKernelsuJs = isKernelsuCdn ||
                (scheme == "ax" && host == "kernelsu.js") ||
                (isVirtualHost(scheme, host) && (path == "/internal/kernelsu.js" || path == "/kernelsu.js"))
            if (isAxeronJs || isKernelsuJs) {
                val js = (if (isAxeronJs) {
                    AxBridgeProtocol.buildAxeronEsModule()
                } else {
                    AxBridgeProtocol.buildKernelsuEsModule()
                }).toByteArray(Charsets.UTF_8)
                return WebResourceResponse(
                    "application/javascript",
                    "UTF-8",
                    200,
                    "OK",
                    mapOf("Content-Security-Policy" to AxBridgeProtocol.CSP_HEADER_VALUE),
                    ByteArrayInputStream(js)
                )
            }

            // Virtual package icon endpoints: ax://package.icon/<pkg> and ksu://icon/<pkg>
            if ((scheme == "ax" && host == "package.icon") || (scheme == "ksu" && host == "icon")) {
                val pkg = path.trim('/').substringBefore('/')
                if (pkg.isNotBlank()) {
                    val pngBytes = renderPackageIconPng(view.context.packageManager, pkg)
                    if (pngBytes != null) {
                        return WebResourceResponse("image/png", null, ByteArrayInputStream(pngBytes))
                    }
                }
                return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, null)
            }

            if (isVirtualHost(scheme, host)) {
                if (path == "/internal/insets.css") {
                    val css = AxBridgeProtocol.buildInsetsCss().toByteArray(Charsets.UTF_8)
                    return WebResourceResponse("text/css", "UTF-8", ByteArrayInputStream(css))
                }
                if (path == "/internal/colors.css") {
                    val css = AxBridgeProtocol.buildColorsCss(isDarkTheme).toByteArray(Charsets.UTF_8)
                    return WebResourceResponse("text/css", "UTF-8", ByteArrayInputStream(css))
                }

                val file = AxBridgeProtocol.resolveModuleFile(module.webRoot, path)
                    ?: return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, null)
                return try {
                    val mime = mimeTypeFor(file)
                    val headers = if (mime == "text/html") {
                        mapOf("Content-Security-Policy" to AxBridgeProtocol.CSP_HEADER_VALUE)
                    } else {
                        emptyMap()
                    }
                    WebResourceResponse(mime, "UTF-8", 200, "OK", headers, file.inputStream())
                } catch (_: Exception) {
                    WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, null)
                }
            }

            if (!webNetworkAllowed && (scheme == "http" || scheme == "https")) {
                return WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", null, null)
            }
            return super.shouldInterceptRequest(view, request)
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase().orEmpty()
            if (isVirtualHost(scheme, host)) {
                onUrlActive(uri.toString())
                return false
            }
            if (scheme == "http" || scheme == "https") {
                try {
                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    view.context.startActivity(intent)
                } catch (_: Exception) {
                }
                return true
            }
            return true
        }

        private fun isVirtualHost(scheme: String, host: String): Boolean {
            return (scheme == MODULE_SCHEME && host == MODULE_HOST) ||
                (scheme == "ax" && host == "plugin.local") ||
                (scheme == "https" && host == "mui.kernelsu.org")
        }

        private fun mimeTypeFor(file: File): String {
            return when (file.extension.lowercase()) {
                "html", "htm" -> "text/html"
                "js", "mjs" -> "application/javascript"
                "css" -> "text/css"
                "json" -> "application/json"
                "svg" -> "image/svg+xml"
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                "webp" -> "image/webp"
                "woff2" -> "font/woff2"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension)
                    ?: "application/octet-stream"
            }
        }

        private fun renderPackageIconPng(pm: PackageManager, packageName: String): ByteArray? {
            return runCatching {
                val drawable = pm.getApplicationIcon(packageName)
                val size = 96
                val bmp = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                    Bitmap.createScaledBitmap(drawable.bitmap, size, size, true)
                } else {
                    Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
                        val c = Canvas(it)
                        drawable.setBounds(0, 0, c.width, c.height)
                        drawable.draw(c)
                    }
                }
                ByteArrayOutputStream().use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                    out.toByteArray()
                }
            }.getOrNull()
        }

        companion object {
            private const val MODULE_SCHEME = "https"
            private const val MODULE_HOST = "module.local"

            fun moduleUrl(): String = "$MODULE_SCHEME://$MODULE_HOST/index.html"
        }
    }

    companion object {
        const val EXTRA_MODULE_ID = "module_id"
        private const val SHIZUKU_PERMISSION_REQUEST_CODE = 4201
        private const val COMMAND_REVIEW_TIMEOUT_MS = 15_000L
    }
}

@androidx.compose.runtime.Composable
private fun ConnectionStatusBanner(
    state: AxPluginConnectionState,
    module: AdbModule,
    onTrustAndEnable: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onRetry: () -> Unit
) {
    val (message, actionLabel, action) = when (state) {
        AxPluginConnectionState.BRIDGE_DISABLED -> Triple(
            "Plugin bridge disabled (Safe Mode). Trust this plugin to enable shell & device APIs.",
            "Trust & Connect",
            onTrustAndEnable
        )
        AxPluginConnectionState.SHIZUKU_UNAVAILABLE -> Triple(
            "Shizuku service is not running. Start Shizuku to connect ${module.name}.",
            "Retry",
            onRetry
        )
        AxPluginConnectionState.PERMISSION_DENIED -> Triple(
            "Shizuku permission is required for ${module.name}.",
            "Grant",
            onRequestShizukuPermission
        )
        AxPluginConnectionState.DISCONNECTED -> Triple(
            "Shizuku binder disconnected. Waiting to reconnect…",
            "Retry",
            onRetry
        )
        AxPluginConnectionState.ERROR -> Triple(
            if (module.minSdk != null && Build.VERSION.SDK_INT < module.minSdk) {
                "${module.name} requires Android API ${module.minSdk} (current: ${Build.VERSION.SDK_INT})."
            } else {
                "Plugin runtime error for ${module.name}."
            },
            "Retry",
            onRetry
        )
        else -> return
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            TextButton(
                onClick = action,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Text(actionLabel)
            }
        }
    }
}
