package moe.shizuku.manager.module.download

import moe.shizuku.manager.ai.diagnostics.DiagnosticModule
import moe.shizuku.manager.ai.diagnostics.OmniErrorCollector

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.io.File
import java.io.IOException

/**
 * Thread-safe, atomically persisted repository for AxManager plugin downloads.
 *
 * Stores metadata in a single JSON index file inside app-specific persistent storage
 * (`filesDir/axplugin_downloads/downloads_index.json`) using temp-file + atomic rename,
 * avoiding Room schema migrations while guaranteeing durability across process death,
 * activity recreation, and app restarts.
 */
class PluginDownloadRepository(
    val storageDir: File
) {
    private val indexFile = File(storageDir, INDEX_FILE_NAME)
    private val indexTempFile = File(storageDir, "$INDEX_FILE_NAME.tmp")
    val packagesDir = File(storageDir, PACKAGES_DIR_NAME)

    private val lock = Any()
    private val records = linkedMapOf<String, PluginDownloadRecord>()
    private val _downloads = MutableStateFlow<List<PluginDownloadRecord>>(emptyList())
    val downloads: StateFlow<List<PluginDownloadRecord>> = _downloads.asStateFlow()

    init {
        storageDir.mkdirs()
        packagesDir.mkdirs()
        loadFromDiskLocked()
        val changed = reconcileStaleActiveLocked()
        if (changed > 0) {
            runCatching { persistToDiskLocked(records) }
        }
        publishLocked()
    }

    fun loadAll(): List<PluginDownloadRecord> = synchronized(lock) {
        records.values.sortedByDescending { it.updatedAtMillis }
    }

    fun get(downloadId: String): PluginDownloadRecord? = synchronized(lock) {
        records[downloadId]
    }

    fun findActiveForPluginVersion(pluginId: String, version: String): PluginDownloadRecord? =
        synchronized(lock) {
            val id = PluginDownloadKeys.dedupeKey(pluginId, version)
            records[id]?.takeIf { it.status.isActive }
        }

    fun findCompletedForPluginVersion(pluginId: String, version: String): PluginDownloadRecord? =
        synchronized(lock) {
            val id = PluginDownloadKeys.dedupeKey(pluginId, version)
            records[id]?.takeIf {
                it.status == PluginDownloadStatus.COMPLETED && File(it.destinationPath).isFile
            }
        }

    fun upsert(record: PluginDownloadRecord): PluginDownloadRecord = synchronized(lock) {
        val now = System.currentTimeMillis()
        val existing = records[record.downloadId]
        val merged = record.copy(
            createdAtMillis = existing?.createdAtMillis?.takeIf { it > 0L }
                ?: record.createdAtMillis.takeIf { it > 0L }
                ?: now,
            updatedAtMillis = now
        )
        val snapshot = LinkedHashMap(records).apply { put(merged.downloadId, merged) }
        persistToDiskLocked(snapshot)
        records[merged.downloadId] = merged
        publishLocked()
        merged
    }

    fun update(
        downloadId: String,
        transform: (PluginDownloadRecord) -> PluginDownloadRecord
    ): PluginDownloadRecord? = synchronized(lock) {
        val current = records[downloadId] ?: return@synchronized null
        val candidate = transform(current)
        val safeStatus = if (PluginDownloadStatus.canTransition(current.status, candidate.status)) {
            candidate.status
        } else {
            current.status
        }
        val updated = candidate.copy(
            status = safeStatus,
            updatedAtMillis = System.currentTimeMillis()
        )
        val snapshot = LinkedHashMap(records).apply { put(downloadId, updated) }
        persistToDiskLocked(snapshot)
        records[downloadId] = updated
        publishLocked()
        updated
    }

    fun updateProgress(
        downloadId: String,
        status: PluginDownloadStatus,
        downloadedBytes: Long,
        totalBytes: Long,
        supportsRange: Boolean? = null,
        etag: String? = null,
        lastModified: String? = null,
        errorMessage: String? = null
    ): PluginDownloadRecord? = update(downloadId) { current ->
        current.copy(
            status = status,
            downloadedBytes = downloadedBytes.coerceAtLeast(0L),
            totalBytes = if (totalBytes >= 0L) totalBytes else current.totalBytes,
            supportsRange = supportsRange ?: current.supportsRange,
            etag = etag ?: current.etag,
            lastModified = lastModified ?: current.lastModified,
            errorMessage = errorMessage
        )
    }

    fun markCompleted(
        downloadId: String,
        computedSha256: String,
        finalSize: Long
    ): PluginDownloadRecord? = update(downloadId) { current ->
        current.copy(
            status = PluginDownloadStatus.COMPLETED,
            downloadedBytes = finalSize,
            totalBytes = finalSize,
            computedSha256 = computedSha256,
            errorMessage = null
        )
    }

    fun markFailed(
        downloadId: String,
        errorMessage: String,
        retryCount: Int
    ): PluginDownloadRecord? = update(downloadId) { current ->
        runCatching {
            OmniErrorCollector.capture(
                module = DiagnosticModule.DOWNLOAD_MANAGER,
                operation = "plugin_download",
                message = errorMessage,
                errorCode = "DOWNLOAD_FAILED",
                targetPackage = current.pluginId
            )
        }
        current.copy(
            status = PluginDownloadStatus.FAILED,
            errorMessage = errorMessage,
            retryCount = retryCount.coerceAtLeast(0)
        )
    }

    fun remove(downloadId: String, deleteFiles: Boolean = false): Boolean = synchronized(lock) {
        val removed = records[downloadId] ?: return@synchronized false
        val snapshot = LinkedHashMap(records).apply { remove(downloadId) }
        persistToDiskLocked(snapshot)
        records.remove(downloadId)
        publishLocked()
        if (deleteFiles) {
            runCatching { File(removed.tempPath).delete() }
            runCatching { File(removed.destinationPath).delete() }
        }
        true
    }

    fun destinationFileFor(pluginId: String, version: String): File {
        val safeId = PluginDownloadKeys.sanitizeFileSegment(pluginId)
        val safeVersion = PluginDownloadKeys.sanitizeFileSegment(version)
        val hashPrefix = PluginDownloadKeys.dedupeKey(pluginId, version).take(8)
        return File(packagesDir, "${safeId}_${safeVersion}_${hashPrefix}.zip")
    }

    fun tempFileFor(destinationFile: File): File =
        File(destinationFile.parentFile ?: packagesDir, "${destinationFile.name}.part")

    /**
     * Reconciles in-flight states after an unexpected process death so the UI never displays
     * a permanently stuck "Downloading" or "Verifying" entry. Preserves `.part` bytes on disk
     * so resuming can pick up where the transfer left off.
     */
    fun reconcileOnRestart(): Int = synchronized(lock) {
        val snapshot = LinkedHashMap(records)
        val changed = reconcileStaleActiveInMap(snapshot)
        if (changed > 0) {
            persistToDiskLocked(snapshot)
            records.clear()
            records.putAll(snapshot)
            publishLocked()
        }
        changed
    }

    private fun reconcileStaleActiveLocked(): Int = reconcileStaleActiveInMap(records)

    private fun reconcileStaleActiveInMap(target: MutableMap<String, PluginDownloadRecord>): Int {
        var changed = 0
        for ((id, record) in target.entries.toList()) {
            val isStaleInFlight = record.status == PluginDownloadStatus.CONNECTING ||
                record.status == PluginDownloadStatus.DOWNLOADING ||
                record.status == PluginDownloadStatus.VERIFYING
            if (isStaleInFlight) {
                val partialBytes = runCatching { File(record.tempPath).length() }.getOrDefault(0L)
                target[id] = record.copy(
                    status = PluginDownloadStatus.PAUSED,
                    downloadedBytes = maxOf(record.downloadedBytes, partialBytes).let {
                        if (partialBytes > 0L) partialBytes else it
                    },
                    errorMessage = "Download paused after app restart. Tap Resume to continue.",
                    updatedAtMillis = System.currentTimeMillis()
                )
                changed++
            }
        }
        return changed
    }

    private fun loadFromDiskLocked() {
        records.clear()
        if (!indexFile.isFile) {
            return
        }
        runCatching {
            val raw = indexFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return@runCatching
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val record = PluginDownloadRecord.fromJson(obj) ?: continue
                records[record.downloadId] = record
            }
        }
    }

    private fun persistToDiskLocked(snapshot: Map<String, PluginDownloadRecord>) {
        if (!storageDir.exists() && !storageDir.mkdirs()) {
            throw IOException("Failed to create download storage directory: ${storageDir.absolutePath}")
        }
        val arr = JSONArray()
        for (record in snapshot.values) {
            arr.put(record.toJson())
        }
        indexTempFile.writeText(arr.toString(), Charsets.UTF_8)
        if (!indexTempFile.renameTo(indexFile)) {
            if (indexFile.exists()) {
                indexTempFile.copyTo(indexFile, overwrite = true)
                indexTempFile.delete()
            } else {
                indexTempFile.delete()
                throw IOException("Failed to persist download index to ${indexFile.absolutePath}")
            }
        }
    }

    private fun publishLocked() {
        _downloads.value = records.values.sortedByDescending { it.updatedAtMillis }
    }

    companion object {
        const val ROOT_DIR_NAME = "axplugin_downloads"
        const val PACKAGES_DIR_NAME = "packages"
        const val INDEX_FILE_NAME = "downloads_index.json"

        @Volatile
        private var instance: PluginDownloadRepository? = null

        fun getInstance(context: Context): PluginDownloadRepository {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: PluginDownloadRepository(
                    File(context.applicationContext.filesDir, ROOT_DIR_NAME)
                ).also { instance = it }
            }
        }
    }
}
