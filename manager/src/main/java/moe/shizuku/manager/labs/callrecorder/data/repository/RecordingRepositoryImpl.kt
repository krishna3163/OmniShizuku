package moe.shizuku.manager.labs.callrecorder.data.repository

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.shizuku.manager.labs.callrecorder.data.local.RecordingPreferencesStore
import moe.shizuku.manager.labs.callrecorder.data.local.RecordingStorageManager
import moe.shizuku.manager.labs.callrecorder.domain.model.CallRecordEntry
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingSettings
import moe.shizuku.manager.labs.callrecorder.domain.repository.CallRecorderRepository

class RecordingRepositoryImpl(
    context: Context,
    val storageManager: RecordingStorageManager = RecordingStorageManager(context),
    val preferencesStore: RecordingPreferencesStore = RecordingPreferencesStore(context)
) : CallRecorderRepository {

    private val _recordings = MutableStateFlow<List<CallRecordEntry>>(emptyList())
    override val recordings: StateFlow<List<CallRecordEntry>> = _recordings.asStateFlow()

    private val _settings = MutableStateFlow(preferencesStore.loadSettings())
    override val settings: StateFlow<RecordingSettings> = _settings.asStateFlow()

    init {
        // Recover cleanly from any interrupted recording session left behind by process death
        val orphaned = preferencesStore.getActiveSessionFile()
        if (orphaned != null) {
            storageManager.removeOrphanedFile(orphaned)
            preferencesStore.setActiveSessionFile(null)
        }
        if (_settings.value.autoCleanupOnStartup) {
            val (_, remaining) = storageManager.cleanupExpiredEntries(_settings.value.retentionPolicy)
            _recordings.value = remaining
        } else {
            _recordings.value = storageManager.loadEntries()
        }
    }

    override fun refreshRecordings() {
        _recordings.value = storageManager.loadEntries()
    }

    override fun saveRecordingMetadata(entry: CallRecordEntry) {
        _recordings.value = storageManager.addEntry(entry)
    }

    override fun renameRecording(id: String, newTitle: String): Boolean {
        val updated = storageManager.renameEntry(id, newTitle) ?: return false
        _recordings.value = updated
        return true
    }

    override fun deleteRecording(id: String): Boolean {
        val (deleted, remaining) = storageManager.deleteEntry(id)
        _recordings.value = remaining
        return deleted
    }

    override fun getShareUri(entry: CallRecordEntry): Uri? =
        storageManager.getShareUri(entry)

    override fun exportToMediaStore(entry: CallRecordEntry): Result<Uri> =
        storageManager.exportToMediaStore(entry)

    override fun updateSettings(transform: (RecordingSettings) -> RecordingSettings): RecordingSettings {
        val updated = transform(_settings.value)
        preferencesStore.saveSettings(updated)
        _settings.value = updated
        return updated
    }

    override fun applyRetentionCleanup(): Int {
        val (removed, remaining) = storageManager.cleanupExpiredEntries(_settings.value.retentionPolicy)
        _recordings.value = remaining
        return removed
    }

    override fun availableStorageBytes(): Long = storageManager.availableStorageBytes()

    override fun totalStorageUsedBytes(): Long = storageManager.totalStorageUsedBytes()
}
