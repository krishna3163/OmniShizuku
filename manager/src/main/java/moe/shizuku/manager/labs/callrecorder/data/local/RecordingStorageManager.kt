package moe.shizuku.manager.labs.callrecorder.data.local

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDirection
import moe.shizuku.manager.labs.callrecorder.domain.model.CallRecordEntry
import moe.shizuku.manager.labs.callrecorder.domain.model.FileNamingTemplate
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingFormat
import moe.shizuku.manager.labs.callrecorder.domain.model.RetentionPolicy
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val RECORDINGS_DIR_NAME = "call_recordings"
private const val INDEX_FILE_NAME = "recordings_index.json"
const val MIN_REQUIRED_STORAGE_BYTES = 25L * 1024L * 1024L // 25 MB safety floor

/**
 * Manages app-private call recording storage (`filesDir/call_recordings/`).
 * Recordings stay local & private by default; sharing uses FileProvider and
 * user-initiated export uses Scoped Storage MediaStore (no MANAGE_EXTERNAL_STORAGE).
 */
class RecordingStorageManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
    private val listSerializer = ListSerializer(CallRecordEntry.serializer())

    val recordingsDir: File
        get() = File(appContext.filesDir, RECORDINGS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private val indexFile: File
        get() = File(recordingsDir, INDEX_FILE_NAME)

    @Synchronized
    fun createOutputFile(
        template: FileNamingTemplate,
        direction: CallDirection,
        format: RecordingFormat,
        timestampMs: Long = System.currentTimeMillis()
    ): File {
        val baseName = buildBaseFileName(template, direction, timestampMs)
        var candidate = File(recordingsDir, "$baseName.${format.extension}")
        var suffix = 1
        while (candidate.exists()) {
            candidate = File(recordingsDir, "${baseName}_$suffix.${format.extension}")
            suffix++
        }
        return candidate
    }

    @Synchronized
    fun loadEntries(): List<CallRecordEntry> {
        val stored = if (indexFile.exists()) {
            runCatching {
                json.decodeFromString(listSerializer, indexFile.readText(Charsets.UTF_8))
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        // Keep only entries whose audio file still exists and is non-empty
        val valid = stored.filter { entry ->
            val file = File(entry.filePath)
            file.exists() && file.isFile && file.length() > 0L
        }.sortedByDescending { it.createdAtMs }

        if (valid.size != stored.size) {
            persistEntries(valid)
        }
        return valid
    }

    @Synchronized
    fun addEntry(entry: CallRecordEntry): List<CallRecordEntry> {
        val current = loadEntries().filterNot { it.id == entry.id }
        val updated = (listOf(entry) + current).sortedByDescending { it.createdAtMs }
        persistEntries(updated)
        return updated
    }

    @Synchronized
    fun renameEntry(id: String, newTitle: String): List<CallRecordEntry>? {
        val sanitized = sanitizeTitle(newTitle)
        if (sanitized.isBlank()) return null
        val current = loadEntries()
        var found = false
        val updated = current.map { entry ->
            if (entry.id == id) {
                found = true
                entry.copy(title = sanitized)
            } else {
                entry
            }
        }
        if (!found) return null
        persistEntries(updated)
        return updated
    }

    @Synchronized
    fun deleteEntry(id: String): Pair<Boolean, List<CallRecordEntry>> {
        val current = loadEntries()
        val target = current.firstOrNull { it.id == id } ?: return false to current
        val file = File(target.filePath)
        val deleted = !file.exists() || runCatching { file.delete() }.getOrDefault(false)
        if (!deleted) {
            // Retain index entry so the user can retry deletion if file removal failed.
            return false to current
        }
        val updated = current.filterNot { it.id == id }
        persistEntries(updated)
        return true to updated
    }

    @Synchronized
    fun cleanupExpiredEntries(policy: RetentionPolicy, nowMs: Long = System.currentTimeMillis()): Pair<Int, List<CallRecordEntry>> {
        val maxAgeDays = policy.maxAgeDays ?: return 0 to loadEntries()
        val cutoffMs = nowMs - TimeUnit.DAYS.toMillis(maxAgeDays.toLong())
        val current = loadEntries()
        val expired = current.filter { it.createdAtMs < cutoffMs }
        if (expired.isEmpty()) return 0 to current
        val removedIds = mutableSetOf<String>()
        expired.forEach { entry ->
            val file = File(entry.filePath)
            val gone = !file.exists() || runCatching { file.delete() }.getOrDefault(false)
            if (gone) removedIds += entry.id
        }
        if (removedIds.isEmpty()) return 0 to current
        val remaining = current.filterNot { it.id in removedIds }
        persistEntries(remaining)
        return removedIds.size to remaining
    }

    @Synchronized
    fun removeOrphanedFile(filePath: String?) {
        if (filePath.isNullOrBlank()) return
        val file = File(filePath)
        if (!file.exists()) return
        val indexed = loadEntries().any { it.filePath == filePath }
        if (!indexed || file.length() == 0L) {
            runCatching { file.delete() }
        }
    }

    fun getShareUri(entry: CallRecordEntry): Uri? {
        val file = File(entry.filePath)
        if (!file.exists() || !file.isFile) return null
        val authority = "${appContext.packageName}.fileprovider"
        return runCatching {
            FileProvider.getUriForFile(appContext, authority, file)
        }.getOrNull()
    }

    fun exportToMediaStore(entry: CallRecordEntry): Result<Uri> = runCatching {
        require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "Direct export to Music requires Android 10 or newer (scoped MediaStore). Use Share instead on Android 8–9."
        }
        val source = File(entry.filePath)
        require(source.exists() && source.isFile && source.length() > 0L) {
            "Recording file is missing or empty."
        }
        val resolver = appContext.contentResolver
        val exportName = "${sanitizeTitle(entry.title).ifBlank { entry.id }}.${entry.format.extension}"
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, exportName)
            put(MediaStore.Audio.Media.MIME_TYPE, entry.format.mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/OmniShizuku Recordings")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        }
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val targetUri = resolver.insert(collection, values)
            ?: error("Could not create MediaStore destination.")
        try {
            resolver.openOutputStream(targetUri)?.use { out ->
                FileInputStream(source).use { input ->
                    input.copyTo(out)
                }
            } ?: error("Could not open MediaStore output stream.")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val complete = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                resolver.update(targetUri, complete, null, null)
            }
            targetUri
        } catch (t: Throwable) {
            resolver.delete(targetUri, null, null)
            throw t
        }
    }

    fun availableStorageBytes(): Long = runCatching {
        val stat = StatFs(recordingsDir.absolutePath)
        stat.availableBytes
    }.getOrDefault(0L)

    fun totalStorageUsedBytes(): Long =
        recordingsDir.listFiles()
            ?.filter { it.isFile && it.name != INDEX_FILE_NAME }
            ?.sumOf { it.length() }
            ?: 0L

    private fun persistEntries(entries: List<CallRecordEntry>) {
        val tmp = File(recordingsDir, "$INDEX_FILE_NAME.tmp")
        tmp.writeText(json.encodeToString(listSerializer, entries), Charsets.UTF_8)
        if (!tmp.renameTo(indexFile)) {
            indexFile.writeText(json.encodeToString(listSerializer, entries), Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        fun buildBaseFileName(
            template: FileNamingTemplate,
            direction: CallDirection,
            timestampMs: Long
        ): String {
            val date = Date(timestampMs)
            val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(date)
            val timePart = SimpleDateFormat("HHmmss", Locale.US).format(date)
            val dirPart = direction.name.lowercase(Locale.US)
            return template.pattern
                .replace("{date}", datePart)
                .replace("{time}", timePart)
                .replace("{direction}", dirPart)
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
        }

        fun sanitizeTitle(raw: String): String =
            raw.trim()
                .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), " ")
                .replace(Regex("\\s+"), " ")
                .take(80)
                .trim()
    }
}
