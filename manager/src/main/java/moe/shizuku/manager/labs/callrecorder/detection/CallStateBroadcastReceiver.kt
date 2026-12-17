package moe.shizuku.manager.labs.callrecorder.detection

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import moe.shizuku.manager.labs.callrecorder.data.local.RecordingPreferencesStore
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDirection
import moe.shizuku.manager.labs.callrecorder.service.CallRecordingForegroundService

/**
 * Listens for standard `ACTION_PHONE_STATE` broadcasts when `READ_PHONE_STATE` is granted.
 * Does NOT request `READ_CALL_LOG` and respects the user's consent, auto-record, and
 * incoming/outgoing/unknown-number settings before triggering any recording.
 *
 * Stop ownership rules:
 * - Call-end cleanup runs BEFORE checking start-policy gates so disabling auto-record
 *   mid-call never strands an already-owned automatic session.
 * - Unanswered RINGING -> IDLE events do NOT stop active recordings.
 * - Call-end only stops a session that was started automatically for that call,
 *   never an independent manual recording.
 */
class CallStateBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) {
            CallDetectionManager.markUnavailable()
            return
        }

        val stateExtra = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        @Suppress("DEPRECATION")
        val numberExtra = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        val rawState = when (stateExtra) {
            TelephonyManager.EXTRA_STATE_RINGING -> CallDetectionManager.RawTelephonyState.RINGING
            TelephonyManager.EXTRA_STATE_OFFHOOK -> CallDetectionManager.RawTelephonyState.OFFHOOK
            TelephonyManager.EXTRA_STATE_IDLE -> CallDetectionManager.RawTelephonyState.IDLE
            else -> return
        }

        val transition = CallDetectionManager.onRawStateChanged(rawState, numberExtra)

        // Always process call-end cleanup for an owned auto-recording session BEFORE
        // checking start-policy gates (autoRecordEnabled / consentAcknowledged / mic).
        if (transition.callEnded) {
            if (transition.wasActiveCall) {
                runCatching {
                    CallRecordingForegroundService.stopIfAutoOwned(context)
                }
            }
            return
        }

        val startedDirection = transition.callStarted ?: return
        val prefs = RecordingPreferencesStore(context)
        val settings = prefs.loadSettings()
        if (!settings.autoRecordEnabled || !settings.consentAcknowledged) return

        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) return

        val allowedByDirection = when (startedDirection) {
            CallDirection.INCOMING -> settings.detectIncoming
            CallDirection.OUTGOING -> settings.detectOutgoing
            CallDirection.MANUAL -> true
        }
        val isUnknown = numberExtra.isNullOrBlank()
        val allowedByUnknown = !isUnknown || settings.recordUnknownNumbers

        if (allowedByDirection && allowedByUnknown) {
            runCatching {
                CallRecordingForegroundService.start(
                    context = context,
                    direction = startedDirection,
                    phoneLabel = numberExtra,
                    autoTriggered = true
                )
            }
        }
    }
}
