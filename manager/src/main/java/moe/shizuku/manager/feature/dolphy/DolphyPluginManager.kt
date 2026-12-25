// SPDX-License-Identifier: GPL-3.0-or-later
// Adapted for OmniShizuku from Dolphy Enhanced v3.9-enhanced
// (https://github.com/cameleonnbss/dolphy-enhanced, commit 0d1ebd6c),
// originally based on Dolphy-App (https://github.com/unvoiddd/Dolphy-App).
// See THIRD_PARTY_NOTICES.md and LICENSE for GPL-3.0 terms.
// Modifications: Modified in PR #897: offline bundled example loading and path-traversal validation.

package moe.shizuku.manager.feature.dolphy

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.shizuku.manager.dolphy.DolphyCatalogPlugin
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object DolphyPluginManager {
    private const val REGISTRY_FILE = "dolphy_installed_plugins.json"
    const val BUNDLED_EXAMPLES_DIR = "dolphy/examples"
    const val ASSET_URL_PREFIX = "asset://"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private val listSerializer = ListSerializer(DolphyInstalledPlugin.serializer())

    private val _installed = MutableStateFlow<List<DolphyInstalledPlugin>>(emptyList())
    val installed: StateFlow<List<DolphyInstalledPlugin>> = _installed.asStateFlow()

    @Volatile
    private var loaded = false

    fun pluginsDir(context: Context): File =
        File(context.filesDir, "dolphy/installed").apply { mkdirs() }

    private fun registryFile(context: Context): File =
        File(context.filesDir, "dolphy/$REGISTRY_FILE").apply { parentFile?.mkdirs() }

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (loaded) return
        val file = registryFile(context)
        val parsed = if (file.exists()) {
            runCatching { json.decodeFromString(listSerializer, file.readText()) }.getOrNull()
        } else null
        _installed.value = parsed ?: emptyList()
        loaded = true
    }

    private fun save(context: Context, list: List<DolphyInstalledPlugin>) {
        _installed.value = list
        runCatching {
            registryFile(context).writeText(json.encodeToString(listSerializer, list))
        }
    }

    suspend fun downloadSourceForPreview(downloadUrl: String): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            require(downloadUrl.startsWith("https://")) { "Only HTTPS plugin downloads are allowed" }
            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "OmniShizuku-DolphyLab")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("HTTP $code downloading plugin")
                val bytes = conn.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > DolphyPluginManifestParser.MAX_PLUGIN_BYTES) {
                            error("Plugin exceeds 5 MB download limit")
                        }
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                }
                val sha256 = DolphyPluginManifestParser.computeSha256(bytes)
                val source = bytes.toString(Charsets.UTF_8)
                source to sha256
            } finally {
                conn.disconnect()
            }
        }
    }

    fun installFromSource(
        context: Context,
        sourceCode: String,
        expectedSha256: String? = null,
        grantedPermissions: Set<String> = emptySet(),
        sourceRepo: String = "krishna3163/Dolphy-app-Plugins",
        fallbackId: String? = null,
        allowOverride: Boolean = false
    ): Result<DolphyInstalledPlugin> {
        ensureLoaded(context)
        val bytes = sourceCode.toByteArray(Charsets.UTF_8)
        val actualSha = DolphyPluginManifestParser.computeSha256(bytes)
        if (!expectedSha256.isNullOrBlank() && !actualSha.equals(expectedSha256, ignoreCase = true)) {
            return Result.failure(SecurityException("SHA-256 checksum mismatch"))
        }

        val manifest = DolphyPluginManifestParser.parseAndValidate(sourceCode, fallbackId)
            .getOrElse { return Result.failure(it) }
        val compat = DolphyPluginManifestParser.evaluateCompatibility(manifest, sourceCode)
        if (compat == DolphyCompatibilityStatus.BLOCKED_SAFETY_POLICY) {
            val reason = DolphySafetyPolicy.evaluateSafetyBlockReason(
                manifest.id, manifest.name, manifest.permissions, sourceCode
            ) ?: "Blocked by safety policy"
            if (!allowOverride) {
                DolphyAuditLogStore.log(context, manifest.id, "INSTALL_BLOCKED", reason, isError = true)
                return Result.failure(SecurityException(reason))
            }
            DolphyAuditLogStore.log(context, manifest.id, "INSTALL_OVERRIDE", "User chose Install anyway: $reason", isError = false)
        }
        if (compat == DolphyCompatibilityStatus.UNSUPPORTED_RUNTIME) {
            if (!allowOverride) {
                return Result.failure(IllegalArgumentException("Unsupported plugin runtime format"))
            }
            DolphyAuditLogStore.log(context, manifest.id, "INSTALL_OVERRIDE", "User chose Install anyway for unsupported runtime", isError = false)
        }

        val safeDir = File(pluginsDir(context), manifest.id).apply { mkdirs() }
        val targetFile = File(safeDir, "${manifest.id}.dolphyplugin")
        val backupFile = File(safeDir, "${manifest.id}.dolphyplugin.bak")
        if (targetFile.exists()) {
            targetFile.copyTo(backupFile, overwrite = true)
        }
        targetFile.writeText(sourceCode, Charsets.UTF_8)

        DolphyPermissionManager.setGrantedPermissions(context, manifest.id, grantedPermissions)

        val record = DolphyInstalledPlugin(
            manifest = manifest,
            filePath = targetFile.absolutePath,
            sha256 = actualSha,
            sizeBytes = bytes.size.toLong(),
            enabled = true,
            sourceRepo = sourceRepo,
            compatibility = compat,
            grantedPermissions = grantedPermissions.map(DolphyPermissionManager::normalizePermission).distinct(),
            userConsentAccepted = true
        )

        val updated = _installed.value.filterNot { it.manifest.id == manifest.id } + record
        save(context, updated)
        DolphyAuditLogStore.log(
            context,
            manifest.id,
            "INSTALLED",
            "Installed ${manifest.name} v${manifest.version} (${compat.label})"
        )
        return Result.success(record)
    }

    fun setEnabled(context: Context, pluginId: String, enabled: Boolean) {
        ensureLoaded(context)
        val updated = _installed.value.map {
            if (it.manifest.id == pluginId) it.copy(enabled = enabled, quarantined = if (enabled) false else it.quarantined)
            else it
        }
        save(context, updated)
        DolphyAuditLogStore.log(context, pluginId, if (enabled) "ENABLED" else "DISABLED", "Plugin state updated")
    }

    fun recordCrash(context: Context, pluginId: String, error: String) {
        ensureLoaded(context)
        val updated = _installed.value.map { p ->
            if (p.manifest.id == pluginId) {
                val count = p.crashCount + 1
                val quarantine = count >= DolphySafeModeManager.CRASH_QUARANTINE_THRESHOLD
                p.copy(
                    crashCount = count,
                    quarantined = quarantine,
                    enabled = if (quarantine) false else p.enabled,
                    lastError = error
                )
            } else p
        }
        save(context, updated)
        DolphyAuditLogStore.log(context, pluginId, "RUNTIME_ERROR", error, isError = true)
    }

    fun rollback(context: Context, pluginId: String): Result<DolphyInstalledPlugin> {
        ensureLoaded(context)
        val safeDir = File(pluginsDir(context), pluginId)
        val backup = File(safeDir, "$pluginId.dolphyplugin.bak")
        if (!backup.exists()) return Result.failure(IllegalStateException("No backup version available"))
        val src = backup.readText(Charsets.UTF_8)
        return installFromSource(
            context = context,
            sourceCode = src,
            grantedPermissions = DolphyPermissionManager.getGrantedPermissions(context, pluginId),
            sourceRepo = "Rollback (.bak)"
        )
    }

    fun uninstall(context: Context, pluginId: String) {
        ensureLoaded(context)
        File(pluginsDir(context), pluginId).deleteRecursively()
        DolphyPermissionManager.revokeAll(context, pluginId)
        save(context, _installed.value.filterNot { it.manifest.id == pluginId })
        DolphyAuditLogStore.log(context, pluginId, "UNINSTALLED", "Plugin removed")
    }

    fun readSource(plugin: DolphyInstalledPlugin): String =
        runCatching { File(plugin.filePath).readText(Charsets.UTF_8) }.getOrDefault("")

    fun hasUpdate(installed: DolphyInstalledPlugin, catalog: List<DolphyCatalogPlugin>): DolphyCatalogPlugin? {
        val remote = catalog.firstOrNull {
            it.name.equals(installed.manifest.name, ignoreCase = true) ||
                it.id.equals(installed.manifest.id, ignoreCase = true)
        } ?: return null
        return if (DolphyPluginManifestParser.compareVersions(remote.version, installed.manifest.version) > 0) remote else null
    }

    fun listBundledExamples(context: Context): List<DolphyCatalogPlugin> {
        val entries = runCatching { context.assets.list(BUNDLED_EXAMPLES_DIR).orEmpty() }.getOrDefault(emptyArray())
        return entries
            .filter { it.endsWith(".dolphyplugin", ignoreCase = true) }
            .sorted()
            .mapNotNull { fileName ->
                val assetPath = "$BUNDLED_EXAMPLES_DIR/$fileName"
                val source = runCatching {
                    context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
                }.getOrNull() ?: return@mapNotNull null
                val manifest = DolphyPluginManifestParser.parseAndValidate(source, fileName.removeSuffix(".dolphyplugin"))
                    .getOrNull() ?: return@mapNotNull null
                DolphyCatalogPlugin(
                    id = manifest.id,
                    name = manifest.name,
                    description = manifest.description.ifBlank { "Official bundled Dolphy Enhanced v3.9 example plugin." },
                    downloadUrl = "$ASSET_URL_PREFIX$assetPath",
                    category = if (manifest.hasEmbeddedDex) "BUNDLED DEX" else "BUNDLED",
                    author = manifest.author,
                    version = manifest.version,
                    sizeBytes = source.toByteArray(Charsets.UTF_8).size.toLong()
                )
            }
    }

    fun loadBundledExampleSource(context: Context, assetUrl: String): Result<Pair<String, String>> = runCatching {
        require(assetUrl.startsWith(ASSET_URL_PREFIX)) { "Invalid bundled asset URL" }
        val relative = assetUrl.removePrefix(ASSET_URL_PREFIX).trimStart('/')
        require(relative.startsWith("$BUNDLED_EXAMPLES_DIR/") && !relative.contains("..")) {
            "Unsafe bundled plugin asset path"
        }
        val bytes = context.assets.open(relative).use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                require(total <= DolphyPluginManifestParser.MAX_PLUGIN_BYTES) { "Bundled plugin exceeds 5 MB limit" }
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
        val sha256 = DolphyPluginManifestParser.computeSha256(bytes)
        bytes.toString(Charsets.UTF_8) to sha256
    }

    fun isSafeBundledAssetUrl(assetUrl: String): Boolean {
        if (!assetUrl.startsWith(ASSET_URL_PREFIX)) return false
        val relative = assetUrl.removePrefix(ASSET_URL_PREFIX).trimStart('/')
        return relative.startsWith("$BUNDLED_EXAMPLES_DIR/") && !relative.contains("..") && relative.endsWith(".dolphyplugin", ignoreCase = true)
    }
}
