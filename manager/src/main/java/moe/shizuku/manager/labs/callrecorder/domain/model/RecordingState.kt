package moe.shizuku.manager.labs.callrecorder.domain.model

/**
 * Thread-safe state representation for an active or idle recording session.
 */
sealed interface RecordingState {
    data object Idle : RecordingState

    data class Starting(
        val direction: CallDirection,
        val audioSource: AudioSourceOption
    ) : RecordingState

    data class Recording(
        val sessionId: String,
        val fileName: String,
        val direction: CallDirection,
        val startedAtMs: Long,
        val elapsedMs: Long,
        val amplitudeNormalized: Float,
        val audioSource: AudioSourceOption,
        val format: RecordingFormat,
        val isPaused: Boolean = false
    ) : RecordingState

    data class Stopping(val sessionId: String) : RecordingState

    data class Error(
        val message: String,
        val recoverable: Boolean = true,
        val code: RecordingErrorCode = RecordingErrorCode.UNKNOWN
    ) : RecordingState
}

enum class RecordingErrorCode {
    PERMISSION_DENIED,
    CONSENT_REQUIRED,
    INSUFFICIENT_STORAGE,
    STORAGE_UNAVAILABLE,
    AUDIO_SOURCE_UNSUPPORTED,
    INIT_FAILED,
    SERVICE_INTERRUPTED,
    CORRUPTED_FILE,
    PLAYBACK_FAILED,
    UNKNOWN
}

/**
 * Observable telephony call state from standard Android APIs.
 */
sealed interface CallDetectionState {
    data object Idle : CallDetectionState
    data class Ringing(val label: String?) : CallDetectionState
    data class Active(val direction: CallDirection, val label: String?, val startedAtMs: Long) : CallDetectionState
    data object Unavailable : CallDetectionState
}

/**
 * Playback state for the built-in recording player.
 */
data class PlaybackState(
    val activeRecordingId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null
)
