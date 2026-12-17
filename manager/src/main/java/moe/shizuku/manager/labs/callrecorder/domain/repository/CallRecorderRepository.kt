package moe.shizuku.manager.labs.callrecorder.domain.repository

import android.net.Uri
import kotlinx.coroutines.flow.StateFlow
import moe.shizuku.manager.labs.callrecorder.domain.model.CallRecordEntry
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingSettings

interface CallRecorderRepository {
    val recordings: StateFlow<List<CallRecordEntry>>
    val settings: StateFlow<RecordingSettings>

    fun refreshRecordings()
    fun saveRecordingMetadata(entry: CallRecordEntry)
    fun renameRecording(id: String, newTitle: String): Boolean
    fun deleteRecording(id: String): Boolean
    fun getShareUri(entry: CallRecordEntry): Uri?
    fun exportToMediaStore(entry: CallRecordEntry): Result<Uri>
    fun updateSettings(transform: (RecordingSettings) -> RecordingSettings): RecordingSettings
    fun applyRetentionCleanup(): Int
    fun availableStorageBytes(): Long
    fun totalStorageUsedBytes(): Long
}
