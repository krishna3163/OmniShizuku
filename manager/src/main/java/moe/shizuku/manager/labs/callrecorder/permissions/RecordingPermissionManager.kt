package moe.shizuku.manager.labs.callrecorder.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import moe.shizuku.manager.labs.callrecorder.data.local.RecordingPreferencesStore
import moe.shizuku.manager.labs.callrecorder.domain.model.PermissionItemStatus
import moe.shizuku.manager.utils.ShizukuStateMachine
import rikka.shizuku.Shizuku

/**
 * Evaluates and explains every permission used by Call Recorder.
 * Never assumes Shizuku authorization grants Android runtime microphone or phone permissions.
 */
class RecordingPermissionManager(
    private val context: Context,
    private val preferencesStore: RecordingPreferencesStore = RecordingPreferencesStore(context)
) {
    private val appContext = context.applicationContext

    fun hasRecordAudio(): Boolean = isGranted(Manifest.permission.RECORD_AUDIO)

    fun hasPhoneState(): Boolean = isGranted(Manifest.permission.READ_PHONE_STATE)

    fun hasContacts(): Boolean = isGranted(Manifest.permission.READ_CONTACTS)

    fun hasNotifications(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isGranted(Manifest.permission.POST_NOTIFICATIONS)

    fun isShizukuRunning(): Boolean =
        runCatching { ShizukuStateMachine.isRunning() || Shizuku.pingBinder() }.getOrDefault(false)

    fun isShizukuAuthorized(): Boolean =
        if (isShizukuRunning()) {
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        } else {
            false
        }

    fun markRequested(permission: String) {
        preferencesStore.markPermissionRequested(permission)
    }

    fun evaluateAll(activity: Activity? = null): List<PermissionItemStatus> {
        val items = mutableListOf<PermissionItemStatus>()

        items += PermissionItemStatus(
            id = "record_audio",
            name = "Microphone (RECORD_AUDIO)",
            androidPermission = Manifest.permission.RECORD_AUDIO,
            purpose = "Captures audio input for manual and opt-in call recording sessions.",
            featureUsingIt = "Core audio recording & live waveform",
            isMandatory = true,
            isGranted = hasRecordAudio(),
            isPermanentlyDenied = isPermanentlyDenied(activity, Manifest.permission.RECORD_AUDIO),
            howToGrant = "Tap Grant below, or allow Microphone in System Settings → Apps → OmniShizuku → Permissions.",
            howToRevoke = "Revoke Microphone anytime in System Settings → Apps → OmniShizuku → Permissions.",
            denialBehaviour = "Recording is disabled and any active session stops immediately."
        )

        items += PermissionItemStatus(
            id = "phone_state",
            name = "Phone State (READ_PHONE_STATE)",
            androidPermission = Manifest.permission.READ_PHONE_STATE,
            purpose = "Detects incoming, outgoing, and ended cellular call transitions.",
            featureUsingIt = "Automatic call detection & call-direction tagging",
            isMandatory = false,
            isGranted = hasPhoneState(),
            isPermanentlyDenied = isPermanentlyDenied(activity, Manifest.permission.READ_PHONE_STATE),
            howToGrant = "Tap Grant below, or allow Phone in System Settings → Apps → OmniShizuku → Permissions.",
            howToRevoke = "Revoke Phone permission in System Settings → Apps → OmniShizuku → Permissions.",
            denialBehaviour = "Automatic call detection turns off; manual recording continues to work."
        )

        items += PermissionItemStatus(
            id = "contacts",
            name = "Contacts (READ_CONTACTS)",
            androidPermission = Manifest.permission.READ_CONTACTS,
            purpose = "Resolves caller display names for optional contact-based recording filters.",
            featureUsingIt = "Contact-based recording filters",
            isMandatory = false,
            isGranted = hasContacts(),
            isPermanentlyDenied = isPermanentlyDenied(activity, Manifest.permission.READ_CONTACTS),
            howToGrant = "Tap Grant below, or allow Contacts in System Settings → Apps → OmniShizuku → Permissions.",
            howToRevoke = "Revoke Contacts in System Settings → Apps → OmniShizuku → Permissions.",
            denialBehaviour = "Contact filters are unavailable; calls are still tagged by direction or manual title."
        )

        items += PermissionItemStatus(
            id = "notifications",
            name = "Notifications (POST_NOTIFICATIONS)",
            androidPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.POST_NOTIFICATIONS
            } else {
                null
            },
            purpose = "Shows the active recording foreground indicator with Pause and Stop controls.",
            featureUsingIt = "Recording status & quick stop notification",
            isMandatory = false,
            isGranted = hasNotifications(),
            isPermanentlyDenied = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                isPermanentlyDenied(activity, Manifest.permission.POST_NOTIFICATIONS)
            } else {
                false
            },
            howToGrant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                "Tap Grant below, or enable Notifications in System Settings → Apps → OmniShizuku."
            } else {
                "Automatically allowed on Android 12 and lower."
            },
            howToRevoke = "Disable Notifications in System Settings → Apps → OmniShizuku → Notifications.",
            denialBehaviour = "On Android 13+, recording notifications may be hidden by the OS.",
            isApplicableOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        )

        val shizukuRunning = isShizukuRunning()
        val shizukuAuth = isShizukuAuthorized()
        items += PermissionItemStatus(
            id = "shizuku",
            name = "Shizuku Authorization",
            androidPermission = null,
            purpose = "Enables OmniShizuku capability checks and diagnostics. Does NOT automatically grant RECORD_AUDIO or CAPTURE_AUDIO_OUTPUT.",
            featureUsingIt = "Compatibility diagnostics & privileged checks",
            isMandatory = false,
            isGranted = shizukuRunning && shizukuAuth,
            isPermanentlyDenied = false,
            howToGrant = "Start Shizuku from the OmniShizuku Home tab and approve access.",
            howToRevoke = "Stop Shizuku or revoke OmniShizuku inside Shizuku Authorized Applications.",
            denialBehaviour = "Standard recording, playback, and local storage remain available; privileged diagnostics show unavailable."
        )

        return items
    }

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    private fun isPermanentlyDenied(activity: Activity?, permission: String): Boolean {
        if (isGranted(permission)) return false
        if (!preferencesStore.wasPermissionRequested(permission)) return false
        if (activity == null) return false
        return !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    }

    companion object {
        fun evaluateCoreReadiness(hasRecordAudio: Boolean, consentAcknowledged: Boolean): String? = when {
            !consentAcknowledged -> "Please review and accept the legal consent notice before recording."
            !hasRecordAudio -> "Microphone permission (RECORD_AUDIO) is required to start recording."
            else -> null
        }
    }
}
