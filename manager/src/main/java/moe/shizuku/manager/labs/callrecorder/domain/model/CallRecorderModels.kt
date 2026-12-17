package moe.shizuku.manager.labs.callrecorder.domain.model

import android.media.MediaRecorder
import android.os.Build
import kotlinx.serialization.Serializable

/**
 * Audio container/codec presets supported via standard Android [MediaRecorder].
 */
@Serializable
enum class RecordingFormat(
    val displayName: String,
    val extension: String,
    val mimeType: String,
    val minApi: Int,
    val outputFormat: Int,
    val audioEncoder: Int
) {
    AAC_M4A(
        displayName = "AAC-LC (.m4a)",
        extension = "m4a",
        mimeType = "audio/mp4",
        minApi = Build.VERSION_CODES.O,
        outputFormat = MediaRecorder.OutputFormat.MPEG_4,
        audioEncoder = MediaRecorder.AudioEncoder.AAC
    ),
    OPUS_OGG(
        displayName = "Opus (.ogg)",
        extension = "ogg",
        mimeType = "audio/ogg",
        minApi = Build.VERSION_CODES.Q,
        outputFormat = MediaRecorder.OutputFormat.OGG,
        audioEncoder = MediaRecorder.AudioEncoder.OPUS
    ),
    AMR_WB_3GP(
        displayName = "AMR-WB (.3gp)",
        extension = "3gp",
        mimeType = "audio/3gpp",
        minApi = Build.VERSION_CODES.O,
        outputFormat = MediaRecorder.OutputFormat.THREE_GPP,
        audioEncoder = MediaRecorder.AudioEncoder.AMR_WB
    );

    fun isSupportedOnApi(apiLevel: Int): Boolean = apiLevel >= minApi

    fun resolveSupported(apiLevel: Int): RecordingFormat =
        if (isSupportedOnApi(apiLevel)) this else AAC_M4A
}

@Serializable
enum class AudioQualityPreset(
    val displayName: String,
    val sampleRateHz: Int,
    val bitRateBps: Int
) {
    COMPACT("Compact (16 kHz · 32 kbps)", 16_000, 32_000),
    STANDARD("Standard (32 kHz · 64 kbps)", 32_000, 64_000),
    HIGH("High (48 kHz · 128 kbps)", 48_000, 128_000)
}

/**
 * Audio source options mapped to official Android [MediaRecorder.AudioSource] constants.
 * Honesty note: VOICE_CALL requires privileged CAPTURE_AUDIO_OUTPUT on modern Android.
 */
@Serializable
enum class AudioSourceOption(
    val displayName: String,
    val sourceConstant: Int,
    val tier: DiagnosticLevel,
    val note: String
) {
    VOICE_COMMUNICATION(
        displayName = "Voice Communication",
        sourceConstant = MediaRecorder.AudioSource.VOICE_COMMUNICATION,
        tier = DiagnosticLevel.SUPPORTED,
        note = "Tuned for voice/VoIP with echo cancellation; standard Android API."
    ),
    MIC(
        displayName = "Microphone (Speakerphone)",
        sourceConstant = MediaRecorder.AudioSource.MIC,
        tier = DiagnosticLevel.SUPPORTED,
        note = "Reliable local mic capture; captures both sides acoustically on speakerphone."
    ),
    VOICE_RECOGNITION(
        displayName = "Voice Recognition",
        sourceConstant = MediaRecorder.AudioSource.VOICE_RECOGNITION,
        tier = DiagnosticLevel.BEST_EFFORT,
        note = "Minimal processing; useful on devices where AGC/AEC mutes remote audio."
    ),
    VOICE_CALL(
        displayName = "Voice Call (Privileged)",
        sourceConstant = MediaRecorder.AudioSource.VOICE_CALL,
        tier = DiagnosticLevel.EXPERIMENTAL,
        note = "Blocked on most non-system apps (requires CAPTURE_AUDIO_OUTPUT). Fails over safely."
    )
}

@Serializable
enum class CallDirection(val displayName: String) {
    MANUAL("Manual"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing")
}

@Serializable
enum class RecordingSortOrder(val displayName: String) {
    DATE_DESC("Newest first"),
    DATE_ASC("Oldest first"),
    DURATION_DESC("Longest first"),
    SIZE_DESC("Largest first")
}

@Serializable
enum class RetentionPolicy(val displayName: String, val maxAgeDays: Int?) {
    KEEP_FOREVER("Keep forever", null),
    DAYS_7("7 days", 7),
    DAYS_30("30 days", 30),
    DAYS_90("90 days", 90)
}

@Serializable
enum class FileNamingTemplate(val displayName: String, val pattern: String) {
    DATE_DIRECTION("Date + Direction", "{date}_{time}_{direction}"),
    DIRECTION_DATE("Direction + Date", "{direction}_{date}_{time}"),
    DATE_ONLY("Timestamp", "Call_{date}_{time}")
}

@Serializable
enum class DiagnosticLevel(val label: String) {
    SUPPORTED("Supported"),
    BEST_EFFORT("Best-effort"),
    EXPERIMENTAL("Experimental"),
    UNAVAILABLE("Unavailable"),
    ACTION_NEEDED("Action needed")
}

@Serializable
data class CallRecordEntry(
    val id: String,
    val title: String,
    val fileName: String,
    val filePath: String,
    val direction: CallDirection,
    val phoneLabel: String? = null,
    val createdAtMs: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val format: RecordingFormat,
    val audioSource: AudioSourceOption,
    val sampleRateHz: Int,
    val bitRateBps: Int
)

@Serializable
data class RecordingSettings(
    val format: RecordingFormat = RecordingFormat.AAC_M4A,
    val quality: AudioQualityPreset = AudioQualityPreset.STANDARD,
    val audioSource: AudioSourceOption = AudioSourceOption.VOICE_COMMUNICATION,
    val autoRecordEnabled: Boolean = false,
    val detectIncoming: Boolean = true,
    val detectOutgoing: Boolean = true,
    val recordUnknownNumbers: Boolean = true,
    val showNotifications: Boolean = true,
    val namingTemplate: FileNamingTemplate = FileNamingTemplate.DATE_DIRECTION,
    val retentionPolicy: RetentionPolicy = RetentionPolicy.KEEP_FOREVER,
    val consentAcknowledged: Boolean = false,
    val contactFilterEnabled: Boolean = false,
    val autoCleanupOnStartup: Boolean = false
)

data class PermissionItemStatus(
    val id: String,
    val name: String,
    val androidPermission: String?,
    val purpose: String,
    val featureUsingIt: String,
    val isMandatory: Boolean,
    val isGranted: Boolean,
    val isPermanentlyDenied: Boolean = false,
    val howToGrant: String,
    val howToRevoke: String,
    val denialBehaviour: String,
    val isApplicableOnDevice: Boolean = true
)

data class DiagnosticCheckItem(
    val label: String,
    val value: String,
    val level: DiagnosticLevel,
    val detail: String
)

data class CompatibilityReport(
    val androidRelease: String,
    val apiLevel: Int,
    val manufacturer: String,
    val model: String,
    val shizukuRunning: Boolean,
    val shizukuAuthorized: Boolean,
    val microphoneAvailable: Boolean,
    val telephonyAvailable: Boolean,
    val twoSidedCallAudioLevel: DiagnosticLevel,
    val summary: String,
    val checks: List<DiagnosticCheckItem>,
    val limitations: List<String>
)
