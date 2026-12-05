package moe.shizuku.manager.callrecorder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import android.util.Log

/**
 * Listens for phone call state broadcasts and delegates auto-recording decisions.
 */
class PhoneStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        @Suppress("DEPRECATION")
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        CallDetectionOrchestrator.getInstance(context.applicationContext).handlePhoneState(state, number)
    }
}

private data class ActiveCallMetadata(
    val number: String?,
    val direction: CallDirection
)

/**
 * Coordinates call state transitions and automatic recording decisions.
 *
 * Settings are read from [CallRecorderPrefs] on every call rather than cached in a field: this
 * object may be created in a freshly started process for the broadcast. The state holder is updated
 * alongside so an open screen stays in sync.
 */
class CallDetectionOrchestrator private constructor(private val context: Context) {
    companion object {
        private const val TAG = "OmniCallDetection"

        @Volatile private var instance: CallDetectionOrchestrator? = null
        fun getInstance(context: Context): CallDetectionOrchestrator {
            return instance ?: synchronized(this) {
                instance ?: CallDetectionOrchestrator(context.applicationContext).also { instance = it }
            }
        }
    }

    private var currentCall: ActiveCallMetadata? = null
    private var startedForCurrentCall = false

    fun handlePhoneState(state: String, number: String?) {
        val settings = CallRecorderPrefs.settings(context)
        CallRecorderPrefs.syncStateHolder(context)

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                currentCall = ActiveCallMetadata(number = number, direction = CallDirection.INCOMING)
                startedForCurrentCall = false
                if (shouldRecord(settings, CallDirection.INCOMING, number)) startRecording()
            }

            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                val call = currentCall
                if (call == null) {
                    currentCall = ActiveCallMetadata(number = number, direction = CallDirection.OUTGOING)
                    startedForCurrentCall = false
                    if (shouldRecord(settings, CallDirection.OUTGOING, number)) startRecording()
                } else if (!startedForCurrentCall && call.direction == CallDirection.INCOMING) {
                    if (shouldRecord(settings, CallDirection.INCOMING, call.number ?: number)) {
                        startRecording()
                    }
                }
            }

            TelephonyManager.EXTRA_STATE_IDLE -> {
                if (RecordingStateHolder.isRecording ||
                    RecordingStateHolder.sessionState.value == RecordingSessionState.Starting
                ) {
                    stopRecording()
                }
                currentCall = null
                startedForCurrentCall = false
            }
        }
    }

    private fun shouldRecord(
        settings: AutoRecordSettings,
        direction: CallDirection,
        number: String?
    ): Boolean {
        if (!settings.autoRecord) return false
        when (direction) {
            CallDirection.INCOMING -> if (!settings.recordIncoming) return false
            CallDirection.OUTGOING -> if (!settings.recordOutgoing) return false
            CallDirection.UNKNOWN -> return false
        }
        if (number.isNullOrBlank()) return settings.recordUnknown
        if (!settings.recordContacts && isKnownContact(number)) return false
        return true
    }

    private fun isKnownContact(number: String): Boolean = runCatching {
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(number)
        )
        context.contentResolver
            .query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)
            ?.use { it.count > 0 }
            ?: false
    }.getOrDefault(false)

    private fun startRecording() {
        startedForCurrentCall = true
        val intent = Intent(context, RecordingForegroundService::class.java).apply {
            action = RecordingForegroundService.ACTION_START
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }.onFailure { Log.w(TAG, "Could not start the recording service", it) }
    }

    private fun stopRecording() {
        val intent = Intent(context, RecordingForegroundService::class.java).apply {
            action = RecordingForegroundService.ACTION_STOP
        }
        runCatching { context.startService(intent) }
            .onFailure { Log.w(TAG, "Could not stop the recording service", it) }
    }
}
