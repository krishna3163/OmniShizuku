package moe.shizuku.manager.callrecorder

import android.content.Context
import android.content.SharedPreferences
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CallDirection {
    INCOMING,
    OUTGOING,
    UNKNOWN
}

enum class CallRecorderFormat(
    val label: String,
    val ext: String,
    val outputFormat: Int,
    val encoder: Int
) {
    M4A("M4A (AAC)", "m4a", MediaRecorder.OutputFormat.MPEG_4, MediaRecorder.AudioEncoder.AAC),
    THREE_GP("3GP (AMR)", "3gp", MediaRecorder.OutputFormat.THREE_GPP, MediaRecorder.AudioEncoder.AMR_NB),
    MP4("MP4 (AAC)", "mp4", MediaRecorder.OutputFormat.MPEG_4, MediaRecorder.AudioEncoder.AAC);

    companion object {
        fun fromKey(value: String?): CallRecorderFormat =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: M4A
    }
}

/**
 * The call recorder's settings, read from the same preferences file the screen writes.
 *
 * They live here rather than only in [RecordingStateHolder] because a phone-state broadcast can
 * arrive in a process that has just been started for it, where the holder is still at its
 * defaults. The holder is kept in step for the screens; the decisions are made from these values.
 */
object CallRecorderPrefs {

    const val PREFS_NAME = "omni_call_recorder"

    /** Where recordings are written, shared so auto-recorded calls show up in the list. */
    const val RECORDINGS_DIR_NAME = "OmniRecordings"

    const val KEY_AUTO_RECORD = "auto_record"
    const val KEY_RECORD_INCOMING = "record_incoming"
    const val KEY_RECORD_OUTGOING = "record_outgoing"
    const val KEY_RECORD_CONTACTS = "record_contacts"
    const val KEY_RECORD_UNKNOWN = "record_unknown"
    const val KEY_FLOATING_BUTTON = "floating_button"
    const val KEY_SILENT_MODE = "silent_mode"
    const val KEY_FORMAT = "format"

    /** Auto-recording is off until asked for: a recorder that starts on its own is a surprise. */
    private const val DEFAULT_AUTO_RECORD = false
    private const val DEFAULT_RECORD_INCOMING = true
    private const val DEFAULT_RECORD_OUTGOING = true
    private const val DEFAULT_RECORD_CONTACTS = true
    private const val DEFAULT_RECORD_UNKNOWN = true

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun settings(context: Context): AutoRecordSettings {
        val prefs = prefs(context)
        return AutoRecordSettings(
            autoRecord = prefs.getBoolean(KEY_AUTO_RECORD, DEFAULT_AUTO_RECORD),
            recordIncoming = prefs.getBoolean(KEY_RECORD_INCOMING, DEFAULT_RECORD_INCOMING),
            recordOutgoing = prefs.getBoolean(KEY_RECORD_OUTGOING, DEFAULT_RECORD_OUTGOING),
            recordContacts = prefs.getBoolean(KEY_RECORD_CONTACTS, DEFAULT_RECORD_CONTACTS),
            recordUnknown = prefs.getBoolean(KEY_RECORD_UNKNOWN, DEFAULT_RECORD_UNKNOWN)
        )
    }

    fun format(context: Context): CallRecorderFormat =
        CallRecorderFormat.fromKey(prefs(context).getString(KEY_FORMAT, CallRecorderFormat.M4A.name))

    fun recordingsDir(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, RECORDINGS_DIR_NAME).apply { mkdirs() }

    fun createOutputFile(context: Context, format: CallRecorderFormat): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(recordingsDir(context), "call_$stamp.${format.ext}")
    }

    /**
     * Starts an Android [MediaRecorder] trying `VOICE_COMMUNICATION` first and falling back to
     * `MIC` when the device denies voice communication capture. Returns null if both fail.
     */
    fun startMediaRecorder(context: Context, outFile: File, format: CallRecorderFormat): MediaRecorder? {
        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC
        )
        for (source in sources) {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            val started = runCatching {
                mr.setAudioSource(source)
                mr.setOutputFormat(format.outputFormat)
                mr.setAudioEncoder(format.encoder)
                mr.setOutputFile(outFile.absolutePath)
                mr.prepare()
                mr.start()
                true
            }.getOrElse {
                runCatching { mr.release() }
                false
            }
            if (started) return mr
        }
        return null
    }

    /** Copies the stored settings into the shared state holder so the UI shows what will happen. */
    fun syncStateHolder(context: Context) {
        val settings = settings(context)
        RecordingStateHolder.autoRecordEnabled.value = settings.autoRecord
        RecordingStateHolder.recordIncoming.value = settings.recordIncoming
        RecordingStateHolder.recordOutgoing.value = settings.recordOutgoing
        RecordingStateHolder.ignoreContacts.value = !settings.recordContacts
        RecordingStateHolder.ignoreAnonymous.value = !settings.recordUnknown
    }
}

/** One read of the auto-record settings. */
data class AutoRecordSettings(
    val autoRecord: Boolean,
    val recordIncoming: Boolean,
    val recordOutgoing: Boolean,
    val recordContacts: Boolean,
    val recordUnknown: Boolean
)
