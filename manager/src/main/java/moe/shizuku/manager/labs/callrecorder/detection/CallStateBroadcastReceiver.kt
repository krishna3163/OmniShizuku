package moe.shizuku.manager.labs.callrecorder.detection

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import moe.shizuku.manager.labs.callrecorder.data.local.RecordingPreferencesStore
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDetectionState
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDirection
import moe.shizuku.manager.labs.callrecorder.service.CallRecordingForegroundService

/**
 * Listens for standard `ACTION_PHONE_STATE` broadcasts when `READ_PHONE_STATE` is granted.
 * Does NOT request `READ_CALL_LOG` and respects the user's consent, auto-record, and
 * incoming/outgoing/unknown-number settings before triggering any recording.
 *
 * Stop ownership & reliability rules:
 * - Persists the last raw telephony state so a cold-started process still classifies
 *   incoming vs. outgoing calls and stops auto-owned recordings on IDLE.
 * - Call-end cleanup runs BEFORE checking start-policy gates so disabling auto-record
 *   mid-call never strands an already-owned automatic session.
 * - Only applies `recordUnknownNumbers` when `READ_CALL_LOG` is granted (on Android 9+,
 *   `EXTRA_INCOMING_NUMBER` is always null without `READ_CALL_LOG`).
 * - Logs `ForegroundServiceStartNotAllowedException` / `SecurityException` instead of
 *   swallowing them silently.
 */
class CallStateBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) {
            Log.w(TAG, "Ignoring PHONE_STATE broadcast: READ_PHONE_STATE not granted")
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

        // Hydrate prior telephony state if process was restarted between RINGING/OFFHOOK/IDLE.
        val statePrefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val persistedRaw = statePrefs.getString(KEY_LAST_RAW_STATE, null)
            ?.let { runCatching { CallDetectionManager.RawTelephonyState.valueOf(it) }.getOrNull() }
            ?: CallDetectionManager.RawTelephonyState.IDLE
        val persistedLabel = statePrefs.getString(KEY_LAST_RINGING_LABEL, null)
        CallDetectionManager.restoreIfIdle(persistedRaw, persistedLabel)

        val transition = CallDetectionManager.onRawStateChanged(rawState, numberExtra)

        // Persist updated telephony state for process-death resilience.
        statePrefs.edit()
            .putString(KEY_LAST_RAW_STATE, rawState.name)
            .apply {
                when (rawState) {
                    CallDetectionManager.RawTelephonyState.RINGING ->
                        putString(KEY_LAST_RINGING_LABEL, numberExtra ?: persistedLabel)
                    CallDetectionManager.RawTelephonyState.IDLE ->
                        remove(KEY_LAST_RINGING_LABEL)
                    CallDetectionManager.RawTelephonyState.OFFHOOK -> Unit
                }
            }
            .apply()

        // Always process call-end cleanup for an owned auto-recording session BEFORE
        // checking start-policy gates (autoRecordEnabled / consentAcknowledged / mic).
        if (transition.callEnded || rawState == CallDetectionManager.RawTelephonyState.IDLE) {
            if (transition.wasActiveCall || rawState == CallDetectionManager.RawTelephonyState.IDLE) {
                runCatching {
                    CallRecordingForegroundService.stopIfAutoOwned(context)
                }.onFailure { err ->
                    Log.w(TAG, "Failed to stop auto-owned call recording on IDLE", err)
                }
            }
            return
        }

        val startedDirection = transition.callStarted ?: return
        val prefs = RecordingPreferencesStore(context)
        val settings = prefs.loadSettings()
        if (!settings.autoRecordEnabled || !settings.consentAcknowledged) {
            Log.d(
                TAG,
                "Auto-record skipped: enabled=${settings.autoRecordEnabled}, consent=${settings.consentAcknowledged}"
            )
            return
        }

        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            Log.w(TAG, "Auto-record skipped: RECORD_AUDIO not granted")
            return
        }

        val resolvedLabel = (transition.newState as? CallDetectionState.Active)?.label ?: numberExtra
        val hasCallLog = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED

        val allowedByDirection = when (startedDirection) {
            CallDirection.INCOMING -> settings.detectIncoming
            CallDirection.OUTGOING -> settings.detectOutgoing
            CallDirection.MANUAL -> true
        }
        // Without READ_CALL_LOG on Android 9+, EXTRA_INCOMING_NUMBER is always null.
        // Only apply the unknown-number filter when the OS actually permits reading numbers.
        val isUnknown = resolvedLabel.isNullOrBlank()
        val allowedByUnknown = !hasCallLog || !isUnknown || settings.recordUnknownNumbers

        if (allowedByDirection && allowedByUnknown) {
            runCatching {
                CallRecordingForegroundService.start(
                    context = context,
                    direction = startedDirection,
                    phoneLabel = resolvedLabel,
                    autoTriggered = true
                )
            }.onFailure { err ->
                Log.e(
                    TAG,
                    "Failed to start auto call recording service for $startedDirection (background restriction?)",
                    err
                )
            }
        } else {
            Log.d(
                TAG,
                "Auto-record filtered: direction=$startedDirection allowedDir=$allowedByDirection allowedUnknown=$allowedByUnknown"
            )
        }
    }

    private companion object {
        const val TAG = "CallStateReceiver"
        const val PREFS_NAME = "call_detection_state"
        const val KEY_LAST_RAW_STATE = "last_raw_state"
        const val KEY_LAST_RINGING_LABEL = "last_ringing_label"
    }
}
