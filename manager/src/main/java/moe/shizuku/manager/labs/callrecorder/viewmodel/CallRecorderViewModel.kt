package moe.shizuku.manager.labs.callrecorder.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.labs.callrecorder.detection.CallDetectionManager
import moe.shizuku.manager.labs.callrecorder.diagnostics.CompatibilityDiagnostics
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDetectionState
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDirection
import moe.shizuku.manager.labs.callrecorder.domain.model.CallRecordEntry
import moe.shizuku.manager.labs.callrecorder.domain.model.CompatibilityReport
import moe.shizuku.manager.labs.callrecorder.domain.model.PermissionItemStatus
import moe.shizuku.manager.labs.callrecorder.domain.model.PlaybackState
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingSettings
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingSortOrder
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingState
import moe.shizuku.manager.labs.callrecorder.permissions.RecordingPermissionManager
import moe.shizuku.manager.labs.callrecorder.playback.RecordingPlayerManager
import moe.shizuku.manager.labs.callrecorder.recording.RecordingController
import moe.shizuku.manager.labs.callrecorder.service.CallRecordingForegroundService

enum class CallRecorderTab(val label: String) {
    OVERVIEW("Dashboard"),
    HISTORY("History"),
    SETTINGS("Settings"),
    PRIVACY("Privacy"),
    DIAGNOSTICS("Diagnostics")
}

class CallRecorderViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = RecordingController.getRepository(appContext)
    private val permissionManager = RecordingPermissionManager(appContext, repository.preferencesStore)
    val playerManager = RecordingPlayerManager()

    val recordingState: StateFlow<RecordingState> = RecordingController.state
    val callDetectionState: StateFlow<CallDetectionState> = CallDetectionManager.state
    val settings: StateFlow<RecordingSettings> = repository.settings
    val recordings: StateFlow<List<CallRecordEntry>> = repository.recordings
    val playbackState: StateFlow<PlaybackState> = playerManager.state
    val controllerNotice: StateFlow<String?> = RecordingController.notice

    private val _selectedTab = MutableStateFlow(CallRecorderTab.OVERVIEW)
    val selectedTab: StateFlow<CallRecorderTab> = _selectedTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _directionFilter = MutableStateFlow<CallDirection?>(null)
    val directionFilter: StateFlow<CallDirection?> = _directionFilter.asStateFlow()

    private val _sortOrder = MutableStateFlow(RecordingSortOrder.DATE_DESC)
    val sortOrder: StateFlow<RecordingSortOrder> = _sortOrder.asStateFlow()

    private val _permissions = MutableStateFlow(permissionManager.evaluateAll())
    val permissions: StateFlow<List<PermissionItemStatus>> = _permissions.asStateFlow()

    private val _compatibilityReport = MutableStateFlow(CompatibilityDiagnostics.inspect(appContext, permissionManager))
    val compatibilityReport: StateFlow<CompatibilityReport> = _compatibilityReport.asStateFlow()

    private val _availableStorageBytes = MutableStateFlow(repository.availableStorageBytes())
    val availableStorageBytes: StateFlow<Long> = _availableStorageBytes.asStateFlow()

    private val _usedStorageBytes = MutableStateFlow(repository.totalStorageUsedBytes())
    val usedStorageBytes: StateFlow<Long> = _usedStorageBytes.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _showConsentDialog = MutableStateFlow(false)
    val showConsentDialog: StateFlow<Boolean> = _showConsentDialog.asStateFlow()

    val filteredRecordings: StateFlow<List<CallRecordEntry>> = combine(
        recordings,
        searchQuery,
        directionFilter,
        sortOrder
    ) { list, query, dir, sort ->
        val q = query.trim().lowercase()
        val filtered = list.filter { entry ->
            val matchesDir = dir == null || entry.direction == dir
            val matchesQuery = q.isEmpty() ||
                entry.title.lowercase().contains(q) ||
                entry.fileName.lowercase().contains(q) ||
                (entry.phoneLabel?.lowercase()?.contains(q) == true)
            matchesDir && matchesQuery
        }
        when (sort) {
            RecordingSortOrder.DATE_DESC -> filtered.sortedByDescending { it.createdAtMs }
            RecordingSortOrder.DATE_ASC -> filtered.sortedBy { it.createdAtMs }
            RecordingSortOrder.DURATION_DESC -> filtered.sortedByDescending { it.durationMs }
            RecordingSortOrder.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectTab(tab: CallRecorderTab) {
        _selectedTab.value = tab
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setDirectionFilter(direction: CallDirection?) {
        _directionFilter.value = direction
    }

    fun setSortOrder(order: RecordingSortOrder) {
        _sortOrder.value = order
    }

    fun refreshEnvironment(activity: Activity? = null) {
        _permissions.value = permissionManager.evaluateAll(activity)
        _compatibilityReport.value = CompatibilityDiagnostics.inspect(appContext, permissionManager)
        viewModelScope.launch {
            val (freeBytes, usedBytes) = withContext(Dispatchers.IO) {
                repository.refreshRecordings()
                repository.availableStorageBytes() to repository.totalStorageUsedBytes()
            }
            _availableStorageBytes.value = freeBytes
            _usedStorageBytes.value = usedBytes

            // Keep call-detection state in sync with READ_PHONE_STATE permission changes.
            if (!permissionManager.hasPhoneState()) {
                CallDetectionManager.markUnavailable()
            } else if (CallDetectionManager.state.value is CallDetectionState.Unavailable) {
                CallDetectionManager.reset()
            }

            // Revocation safety: stop active recording if RECORD_AUDIO disappeared
            if (!permissionManager.hasRecordAudio() && recordingState.value is RecordingState.Recording) {
                withContext(Dispatchers.IO) {
                    RecordingController.stopRecording(
                        appContext,
                        reason = "Recording stopped because Microphone permission was revoked."
                    )
                }
            }
        }
    }

    fun markPermissionRequested(permission: String) {
        permissionManager.markRequested(permission)
    }

    fun requestConsentDialog() {
        _showConsentDialog.value = true
    }

    fun dismissConsentDialog() {
        _showConsentDialog.value = false
    }

    fun acceptConsent() {
        repository.updateSettings { it.copy(consentAcknowledged = true) }
        _showConsentDialog.value = false
        _snackbarMessage.value = "Consent notice acknowledged."
    }

    fun startManualRecording() {
        if (!settings.value.consentAcknowledged) {
            _showConsentDialog.value = true
            return
        }
        if (!permissionManager.hasRecordAudio()) {
            _snackbarMessage.value = "Grant Microphone permission first."
            return
        }
        runCatching {
            CallRecordingForegroundService.start(appContext, CallDirection.MANUAL)
        }.onFailure { t ->
            _snackbarMessage.value = "Could not start recording service: ${t.message}"
        }
    }

    fun togglePauseResume() {
        runCatching {
            CallRecordingForegroundService.togglePause(appContext)
        }
    }

    fun stopRecording() {
        runCatching {
            CallRecordingForegroundService.stop(appContext)
        }
        viewModelScope.launch {
            kotlinx.coroutines.delay(350)
            _availableStorageBytes.value = repository.availableStorageBytes()
            _usedStorageBytes.value = repository.totalStorageUsedBytes()
        }
    }

    fun updateSettings(transform: (RecordingSettings) -> RecordingSettings) {
        val next = repository.updateSettings(transform)
        if (next.autoRecordEnabled && !next.consentAcknowledged) {
            repository.updateSettings { it.copy(autoRecordEnabled = false) }
            _showConsentDialog.value = true
        }
    }

    fun runCleanupNow() {
        viewModelScope.launch {
            val (removed, used, free) = withContext(Dispatchers.IO) {
                val count = repository.applyRetentionCleanup()
                Triple(count, repository.totalStorageUsedBytes(), repository.availableStorageBytes())
            }
            _usedStorageBytes.value = used
            _availableStorageBytes.value = free
            _snackbarMessage.value = if (removed == 0) {
                "No expired recordings to remove."
            } else {
                "Removed $removed expired recording(s)."
            }
        }
    }

    fun renameRecording(id: String, newTitle: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                repository.renameRecording(id, newTitle)
            }
            _snackbarMessage.value = if (ok) "Recording renamed." else "Invalid title."
        }
    }

    fun deleteRecording(entry: CallRecordEntry) {
        if (playbackState.value.activeRecordingId == entry.id) {
            playerManager.stop()
        }
        viewModelScope.launch {
            val (ok, used, free) = withContext(Dispatchers.IO) {
                val deleted = repository.deleteRecording(entry.id)
                Triple(deleted, repository.totalStorageUsedBytes(), repository.availableStorageBytes())
            }
            _usedStorageBytes.value = used
            _availableStorageBytes.value = free
            _snackbarMessage.value = if (ok) "Recording deleted permanently." else "Could not delete file."
        }
    }

    fun buildShareIntent(entry: CallRecordEntry): Intent? {
        val uri = repository.getShareUri(entry) ?: return null
        return Intent(Intent.ACTION_SEND).apply {
            type = entry.format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, entry.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun exportRecording(entry: CallRecordEntry) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                repository.exportToMediaStore(entry)
            }
            _snackbarMessage.value = result.fold(
                onSuccess = { "Exported to Music/OmniShizuku Recordings." },
                onFailure = { "Export failed: ${it.message ?: "unknown error"}." }
            )
        }
    }

    fun buildAppSettingsIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", appContext.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
        RecordingController.clearNotice()
    }

    fun clearError() {
        RecordingController.clearError()
    }

    override fun onCleared() {
        playerManager.release()
        super.onCleared()
    }
}
