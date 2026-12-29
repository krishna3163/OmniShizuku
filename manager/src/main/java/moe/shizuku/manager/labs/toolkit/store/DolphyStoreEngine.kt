// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.store

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import moe.shizuku.manager.module.StoreHistoryStore
import org.json.JSONArray
import org.json.JSONObject

data class InstalledDolphyPlugin(
    val id: String,
    val name: String,
    val version: String,
    val fileName: String,
    val sha256: String,
    val sizeBytes: Long,
    val installedAtMs: Long,
)

data class DolphyStoreState(
    val isLoading: Boolean = false,
    val fromCache: Boolean = false,
    val plugins: List<DolphyStorePluginEntry> = emptyList(),
    val installed: Map<String, InstalledDolphyPlugin> = emptyMap(),
    val progressById: Map<String, Float> = emptyMap(),
    val statusById: Map<String, String> = emptyMap(),
    val errorById: Map<String, String> = emptyMap(),
    val bannerMessage: String? = null,
)

/**
 * One-click in-app downloader and local registry for `krishna3163/Dolphy-app-Plugins`.
 * Enforces HTTPS-only downloads, 5 MB max payload size, path-traversal sanitization,
 * and SHA-256 verification whenever provided by `index.json`.
 */
class DolphyStoreEngine(context: Context) {

    private val appContext = context.applicationContext
    private val storeDir = File(appContext.filesDir, "dolphy_store").apply { mkdirs() }
    private val pluginsDir = File(storeDir, "plugins").apply { mkdirs() }
    private val registryFile = File(storeDir, "installed_plugins.json")
    private val catalogCacheFile = File(appContext.cacheDir, "dolphy_store_index_cache.json")

    private val _state = MutableStateFlow(
        DolphyStoreState(installed = loadInstalledRegistry())
    )
    val state: StateFlow<DolphyStoreState> = _state.asStateFlow()

    suspend fun refreshCatalog(forceNetwork: Boolean = false) = withContext(Dispatchers.IO) {
        _state.update { it.copy(isLoading = true, bannerMessage = null) }

        val urls = listOf(
            DolphyStoreParser.RAW_INDEX_HEAD_URL,
            DolphyStoreParser.RAW_INDEX_MAIN_URL,
        )
        if (!forceNetwork && catalogCacheFile.isFile &&
            System.currentTimeMillis() - catalogCacheFile.lastModified() < CACHE_TTL_MS
        ) {
            val cached = runCatching {
                DolphyStoreParser.parseIndexJson(catalogCacheFile.readText(Charsets.UTF_8))
            }.getOrNull()
            if (!cached.isNullOrEmpty()) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        fromCache = true,
                        plugins = cached,
                        installed = loadInstalledRegistry(),
                    )
                }
                return@withContext
            }
        }

        for (url in urls) {
            val fetched = runCatching { fetchText(url) }.getOrNull()
            if (!fetched.isNullOrBlank()) {
                val parsed = runCatching { DolphyStoreParser.parseIndexJson(fetched) }.getOrNull()
                if (!parsed.isNullOrEmpty()) {
                    runCatching { catalogCacheFile.writeText(fetched, Charsets.UTF_8) }
                    _state.update {
                        it.copy(
                            isLoading = false,
                            fromCache = false,
                            plugins = parsed,
                            installed = loadInstalledRegistry(),
                            bannerMessage = null,
                        )
                    }
                    return@withContext
                }
            }
        }

        val fallback = if (catalogCacheFile.isFile) {
            runCatching {
                DolphyStoreParser.parseIndexJson(catalogCacheFile.readText(Charsets.UTF_8))
            }.getOrNull()
        } else {
            null
        }
        if (!fallback.isNullOrEmpty()) {
            _state.update {
                it.copy(
                    isLoading = false,
                    fromCache = true,
                    plugins = fallback,
                    bannerMessage = "Showing cached catalog (offline or network error).",
                )
            }
        } else {
            _state.update {
                it.copy(
                    isLoading = false,
                    bannerMessage = "Could not load krishna3163/Dolphy-app-Plugins catalog. Check internet and tap Refresh.",
                )
            }
        }
    }

    suspend fun installOrUpdate(entry: DolphyStorePluginEntry): Boolean = withContext(Dispatchers.IO) {
        if (!entry.downloadUrl.startsWith("https://")) {
            setItemError(entry.id, "Blocked non-HTTPS download URL.")
            return@withContext false
        }
        _state.update {
            it.copy(
                progressById = it.progressById + (entry.id to 0.1f),
                statusById = it.statusById + (entry.id to "Downloading..."),
                errorById = it.errorById - entry.id,
            )
        }

        return@withContext try {
            val bytes = downloadBounded(entry.downloadUrl) { progress ->
                _state.update { state ->
                    state.copy(progressById = state.progressById + (entry.id to progress))
                }
            }
            val actualSha = sha256Hex(bytes)
            if (entry.sha256 != null && !entry.sha256.equals(actualSha, ignoreCase = true)) {
                throw IOException("SHA-256 verification failed.")
            }

            val fileName = DolphyStoreParser.safePluginFileName(entry.id, entry.filePath)
            val target = File(pluginsDir, fileName)
            val temp = File(pluginsDir, "$fileName.tmp")
            temp.writeBytes(bytes)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }

            val record = InstalledDolphyPlugin(
                id = entry.id,
                name = entry.name,
                version = entry.version,
                fileName = fileName,
                sha256 = actualSha,
                sizeBytes = bytes.size.toLong(),
                installedAtMs = System.currentTimeMillis(),
            )
            val nextInstalled = _state.value.installed + (entry.id to record)
            saveInstalledRegistry(nextInstalled)
            runCatching {
                StoreHistoryStore.record(
                    context = appContext,
                    title = entry.name,
                    targetId = entry.id,
                    storeName = "Dolphy Store",
                    version = entry.version,
                    status = if (_state.value.installed.containsKey(entry.id)) "Updated" else "Installed",
                    backend = "Local Plugin",
                )
            }
            _state.update {
                it.copy(
                    installed = nextInstalled,
                    progressById = it.progressById - entry.id,
                    statusById = it.statusById + (entry.id to "Installed locally"),
                    errorById = it.errorById - entry.id,
                )
            }
            true
        } catch (e: Exception) {
            setItemError(entry.id, e.message ?: "Install failed.")
            false
        }
    }

    suspend fun uninstall(pluginId: String) = withContext(Dispatchers.IO) {
        val current = _state.value.installed
        val record = current[pluginId] ?: return@withContext
        val file = File(pluginsDir, record.fileName)
        runCatching { if (file.exists()) file.delete() }
        val next = current - pluginId
        saveInstalledRegistry(next)
        runCatching {
            StoreHistoryStore.record(
                context = appContext,
                title = record.name,
                targetId = record.id,
                storeName = "Dolphy Store",
                version = record.version,
                status = "Removed",
                backend = "Local Plugin",
            )
        }
        _state.update {
            it.copy(
                installed = next,
                statusById = it.statusById - pluginId,
                errorById = it.errorById - pluginId,
            )
        }
    }

    private fun setItemError(id: String, message: String) {
        _state.update {
            it.copy(
                progressById = it.progressById - id,
                statusById = it.statusById - id,
                errorById = it.errorById + (id to message),
            )
        }
    }

    private fun fetchText(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadBounded(
        urlString: String,
        onProgress: (Float) -> Unit,
    ): ByteArray {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code downloading plugin")
            val expectedLen = conn.contentLengthLong
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8_192)
            var total = 0L
            conn.inputStream.use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > DolphyStoreParser.MAX_PLUGIN_BYTES) {
                        throw IOException("Plugin exceeds 5 MB safety limit.")
                    }
                    out.write(buf, 0, n)
                    if (expectedLen > 0L) {
                        onProgress((total.toFloat() / expectedLen.toFloat()).coerceIn(0.1f, 0.95f))
                    }
                }
            }
            out.toByteArray()
        } finally {
            conn.disconnect()
        }
    }

    private fun loadInstalledRegistry(): Map<String, InstalledDolphyPlugin> {
        if (!registryFile.isFile) return emptyMap()
        return runCatching {
            val arr = JSONArray(registryFile.readText(Charsets.UTF_8))
            val map = LinkedHashMap<String, InstalledDolphyPlugin>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                map[id] = InstalledDolphyPlugin(
                    id = id,
                    name = obj.optString("name", id),
                    version = obj.optString("version", "1.0.0"),
                    fileName = obj.optString("fileName", ""),
                    sha256 = obj.optString("sha256", ""),
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    installedAtMs = obj.optLong("installedAtMs", 0L),
                )
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun saveInstalledRegistry(map: Map<String, InstalledDolphyPlugin>) {
        val arr = JSONArray()
        map.values.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("name", rec.name)
                    put("version", rec.version)
                    put("fileName", rec.fileName)
                    put("sha256", rec.sha256)
                    put("sizeBytes", rec.sizeBytes)
                    put("installedAtMs", rec.installedAtMs)
                }
            )
        }
        runCatching { registryFile.writeText(arr.toString(), Charsets.UTF_8) }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val CACHE_TTL_MS = 15 * 60_000L
        private const val USER_AGENT = "OmniShizuku-ToolkitStore"
    }
}
