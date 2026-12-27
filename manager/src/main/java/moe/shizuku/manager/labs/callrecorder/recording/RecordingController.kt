package moe.shizuku.manager.labs.callrecorder.recording

import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import moe.shizuku.manager.labs.callrecorder.data.local.MIN_REQUIRED_STORAGE_BYTES
import moe.shizuku.manager.labs.callrecorder.data.repository.RecordingRepositoryImpl
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDirection
import moe.shizuku.manager.labs.callrecorder.domain.model.CallRecordEntry
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingErrorCode
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingFormat
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingState
import moe.shizuku.manager.labs.callrecorder.permissions.RecordingPermissionManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Process-wide, thread-safe coordinator for Call Recorder sessions.
 * Prevents duplicate recordings, guards storage & permissions, keeps the active
 * session recovery marker until metadata indexing succeeds, and serializes
 * ticker updates under the session mutex.
 */
object RecordingController {

    enum class StartResult {
        STARTED,
        ALREADY_ACTIVE,
        FAILED
    }

    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    private var captureManager: AudioCaptureManager? = null
    private var tickerJob: Job? = null

    @Volatile
    private var repositoryInstance: RecordingRepositoryImpl? = null

    private var activeSessionId: String? = null
    private var activeDirection: CallDirection = CallDirection.MANUAL
    private var activePhoneLabel: String? = null
    private var activeAutoTriggered: Boolean = false
    private var activeOutputFile: File? = null
    private var activeFormat: RecordingFormat = RecordingFormat.AAC_M4A
    private var activeSource = moe.shizuku.manager.labs.callrecorder.domain.model.AudioSourceOption.VOICE_COMMUNICATION
    private var activeSampleRateHz = 32_000
    private var activeBitRateBps = 64_000
    private var activeStartedAtMs = 0L
    private var accumulatedElapsedMs = 0L
    private var lastResumeAtMs = 0L
    private var isPaused = false

    fun getRepository(context: Context): RecordingRepositoryImpl {
        val existing = repositoryInstance
        if (existing != null) return existing
        return synchronized(this) {
            repositoryInstance ?: RecordingRepositoryImpl(context.applicationContext).also {
                repositoryInstance = it
            }
        }
    }

    fun isStorageSufficient(freeBytes: Long): Boolean = freeBytes >= MIN_REQUIRED_STORAGE_BYTES

    fun clearNotice() {
        _notice.value = null
    }

    fun reportBackgroundStartBlocked() {
        _notice.value = "Android blocked automatic mic recording from background. Open Call Recorder or start manually."
    }

    fun clearError() {
        if (_state.value is RecordingState.Error) {
            _state.value = RecordingState.Idle
        }
    }

    suspend fun startRecording(
        context: Context,
        direction: CallDirection = CallDirection.MANUAL,
        phoneLabel: String? = null,
        autoTriggered: Boolean = false
    ): StartResult = mutex.withLock {
        val current = _state.value
        if (current is RecordingState.Recording || current is RecordingState.Starting) {
            return@withLock StartResult.ALREADY_ACTIVE
        }

        val appContext = context.applicationContext
        val repo = getRepository(appContext)
        val settings = repo.settings.value
        val permManager = RecordingPermissionManager(appContext, repo.preferencesStore)

        if (!settings.consentAcknowledged) {
            _state.value = RecordingState.Error(
                message = "Review and accept the legal consent notice before recording.",
                code = RecordingErrorCode.CONSENT_REQUIRED
            )
            return@withLock StartResult.FAILED
        }

        if (!permManager.hasRecordAudio()) {
            _state.value = RecordingState.Error(
                message = "Microphone permission (RECORD_AUDIO) is required.",
                code = RecordingErrorCode.PERMISSION_DENIED
            )
            return@withLock StartResult.FAILED
        }

        val freeBytes = repo.availableStorageBytes()
        if (!isStorageSufficient(freeBytes)) {
            _state.value = RecordingState.Error(
                message = "Insufficient storage space (${freeBytes / (1024 * 1024)} MB free; at least 25 MB required).",
                code = RecordingErrorCode.INSUFFICIENT_STORAGE
            )
            return@withLock StartResult.FAILED
        }

        _state.value = RecordingState.Starting(direction, settings.audioSource)

        val now = System.currentTimeMillis()
        // Resolve the API-supported format BEFORE allocating the filename so extension matches codec.
        val resolvedFormat = settings.format.resolveSupported(Build.VERSION.SDK_INT)
        val outputFile = runCatching {
            repo.storageManager.createOutputFile(
                template = settings.namingTemplate,
                direction = direction,
                format = resolvedFormat,
                timestampMs = now
            )
        }.getOrElse { t ->
            _state.value = RecordingState.Error(
                message = "Storage unavailable: ${t.message ?: "could not create file"}.",
                code = RecordingErrorCode.STORAGE_UNAVAILABLE
            )
            return@withLock StartResult.FAILED
        }

        val manager = captureManager ?: AudioCaptureManager(appContext).also { captureManager = it }
        val result = manager.start(
            AudioCaptureManager.StartConfig(
                outputFile = outputFile,
                format = resolvedFormat,
                quality = settings.quality,
                audioSource = settings.audioSource
            )
        )

        if (result.isFailure) {
            val err = result.exceptionOrNull()
            _state.value = RecordingState.Error(
                message = err?.message ?: "Failed to start audio recording.",
                code = RecordingErrorCode.INIT_FAILED
            )
            return@withLock StartResult.FAILED
        }

        val outcome = result.getOrThrow()
        val sessionId = UUID.randomUUID().toString()
        activeSessionId = sessionId
        activeDirection = direction
        activePhoneLabel = phoneLabel
        activeAutoTriggered = autoTriggered
        activeOutputFile = outcome.file
        activeFormat = outcome.usedFormat
        activeSource = outcome.usedSource
        activeSampleRateHz = if (outcome.usedFormat == RecordingFormat.AMR_WB_3GP) 16_000 else settings.quality.sampleRateHz
        activeBitRateBps = if (outcome.usedFormat == RecordingFormat.AMR_WB_3GP) 23_850 else settings.quality.bitRateBps
        activeStartedAtMs = now
        accumulatedElapsedMs = 0L
        lastResumeAtMs = now
        isPaused = false

        repo.preferencesStore.setActiveSessionFile(outcome.file.absolutePath)
        _notice.value = if (resolvedFormat != settings.format) {
            "${settings.format.displayName} requires Android 10+; using ${resolvedFormat.displayName}."
        } else {
            outcome.fallbackNote
        }

        _state.value = RecordingState.Recording(
            sessionId = sessionId,
            fileName = outcome.file.name,
            direction = direction,
            startedAtMs = now,
            elapsedMs = 0L,
            amplitudeNormalized = 0f,
            audioSource = outcome.usedSource,
            format = outcome.usedFormat,
            isPaused = false
        )

        startTicker()
        StartResult.STARTED
    }

    suspend fun togglePauseResume(): Boolean = mutex.withLock {
        val current = _state.value as? RecordingState.Recording ?: return@withLock false
        val manager = captureManager ?: return@withLock false
        val now = System.currentTimeMillis()

        if (!isPaused) {
            val res = manager.pause()
            if (res.isFailure) {
                _notice.value = "Pause is not supported for this audio session."
                return@withLock false
            }
            accumulatedElapsedMs += (now - lastResumeAtMs).coerceAtLeast(0L)
            isPaused = true
            _state.value = current.copy(
                isPaused = true,
                elapsedMs = accumulatedElapsedMs,
                amplitudeNormalized = 0f
            )
        } else {
            val res = manager.resume()
            if (res.isFailure) {
                _notice.value = "Unable to resume recording."
                return@withLock false
            }
            lastResumeAtMs = now
            isPaused = false
            _state.value = current.copy(
                isPaused = false,
                elapsedMs = accumulatedElapsedMs
            )
        }
        true
    }

    /**
     * Stops the current session only if it was started automatically by call detection.
     * Leaves manual recordings running undisturbed.
     */
    suspend fun stopIfAutoTriggered(context: Context): Boolean {
        val shouldStop = mutex.withLock {
            val active = _state.value is RecordingState.Recording || _state.value is RecordingState.Starting
            active && activeAutoTriggered
        }
        if (!shouldStop) return false
        stopRecording(context)
        return true
    }

    suspend fun stopRecording(context: Context, reason: String? = null): CallRecordEntry? = mutex.withLock {
        val current = _state.value
        val sessionId = activeSessionId
        if (current !is RecordingState.Recording && current !is RecordingState.Starting) {
            return@withLock null
        }

        tickerJob?.cancel()
        tickerJob = null
        _state.value = RecordingState.Stopping(sessionId ?: "pending")

        val now = System.currentTimeMillis()
        val finalDurationMs = if (isPaused) {
            accumulatedElapsedMs
        } else {
            accumulatedElapsedMs + (now - lastResumeAtMs).coerceAtLeast(0L)
        }

        val repo = getRepository(context.applicationContext)
        val stopResult = captureManager?.stop()
        val file = stopResult?.getOrNull() ?: activeOutputFile

        var indexWriteError: Throwable? = null
        val entry = if (stopResult?.isSuccess == true && file != null && file.exists() && file.length() > 0L) {
            val titleDate = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(activeStartedAtMs))
            val friendlyTitle = buildString {
                append(activeDirection.displayName)
                if (!activePhoneLabel.isNullOrBlank()) {
                    append(" · ")
                    append(activePhoneLabel)
                } else {
                    append(" · ")
                    append(titleDate)
                }
            }
            val candidate = CallRecordEntry(
                id = sessionId ?: UUID.randomUUID().toString(),
                title = friendlyTitle,
                fileName = file.name,
                filePath = file.absolutePath,
                direction = activeDirection,
                phoneLabel = activePhoneLabel,
                createdAtMs = activeStartedAtMs,
                durationMs = finalDurationMs,
                sizeBytes = file.length(),
                format = activeFormat,
                audioSource = activeSource,
                sampleRateHz = activeSampleRateHz,
                bitRateBps = activeBitRateBps
            )
            // Keep the crash-recovery marker until metadata indexing succeeds.
            runCatching { repo.saveRecordingMetadata(candidate) }
                .onSuccess { repo.preferencesStore.setActiveSessionFile(null) }
                .onFailure { indexWriteError = it }
            if (indexWriteError == null) candidate else null
        } else {
            if (file != null && file.exists() && file.length() == 0L) {
                runCatching { file.delete() }
            }
            repo.preferencesStore.setActiveSessionFile(null)
            null
        }

        activeSessionId = null
        activeOutputFile = null
        activePhoneLabel = null
        activeAutoTriggered = false
        isPaused = false
        accumulatedElapsedMs = 0L

        when {
            indexWriteError != null -> {
                _state.value = RecordingState.Error(
                    message = "Recording audio was saved, but indexing failed: ${indexWriteError?.message ?: "storage error"}.",
                    code = RecordingErrorCode.STORAGE_UNAVAILABLE
                )
            }
            stopResult?.isFailure == true -> {
                val errMsg = reason ?: stopResult.exceptionOrNull()?.message ?: "Recording stopped with an error."
                _state.value = RecordingState.Error(
                    message = errMsg,
                    code = RecordingErrorCode.CORRUPTED_FILE
                )
            }
            reason != null && entry == null -> {
                _state.value = RecordingState.Error(
                    message = reason,
                    code = RecordingErrorCode.SERVICE_INTERRUPTED
                )
            }
            else -> {
                _state.value = RecordingState.Idle
                if (reason != null) {
                    _notice.value = reason
                }
            }
        }
        entry
    }

    fun abortIfRunning(context: Context) {
        scope.launch {
            mutex.withLock {
                tickerJob?.cancel()
                tickerJob = null
                captureManager?.abort()
                getRepository(context.applicationContext).preferencesStore.setActiveSessionFile(null)
                activeSessionId = null
                activeOutputFile = null
                activeAutoTriggered = false
                isPaused = false
                accumulatedElapsedMs = 0L
                _state.value = RecordingState.Idle
            }
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var consecutiveZeroSamples = 0
            var silenceWarned = false
            while (isActive) {
                delay(120L)
                mutex.withLock {
                    val current = _state.value
                    if (current is RecordingState.Recording && !current.isPaused && !isPaused) {
                        val elapsed = accumulatedElapsedMs + (System.currentTimeMillis() - lastResumeAtMs).coerceAtLeast(0L)
                        val amp = captureManager?.sampleNormalizedAmplitude() ?: 0f
                        if (amp > 0f) {
                            consecutiveZeroSamples = 0
                        } else {
                            consecutiveZeroSamples++
                            // ~2.5s of pure digital silence usually means the OS/OEM muted this source during a call.
                            if (consecutiveZeroSamples >= 21) {
                                val failover = captureManager?.failoverNextSource()
                                if (failover != null && failover.isSuccess) {
                                    val outcome = failover.getOrThrow()
                                    activeSource = outcome.usedSource
                                    consecutiveZeroSamples = 0
                                    _notice.value = outcome.fallbackNote
                                    _state.value = current.copy(
                                        elapsedMs = elapsed,
                                        amplitudeNormalized = 0f,
                                        audioSource = outcome.usedSource
                                    )
                                    return@withLock
                                } else if (!silenceWarned) {
                                    silenceWarned = true
                                    _notice.value = "No audio detected — OS/OEM muted capture during this call. Enable Speakerphone or switch Audio Source."
                                }
                            }
                        }
                        _state.value = current.copy(
                            elapsedMs = elapsed,
                            amplitudeNormalized = amp
                        )
                    }
                }
            }
        }
    }
}
