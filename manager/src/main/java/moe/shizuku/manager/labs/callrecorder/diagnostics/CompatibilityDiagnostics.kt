package moe.shizuku.manager.labs.callrecorder.diagnostics

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.telephony.TelephonyManager
import moe.shizuku.manager.labs.callrecorder.domain.model.CompatibilityReport
import moe.shizuku.manager.labs.callrecorder.domain.model.DiagnosticCheckItem
import moe.shizuku.manager.labs.callrecorder.domain.model.DiagnosticLevel
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingFormat
import moe.shizuku.manager.labs.callrecorder.permissions.RecordingPermissionManager

/**
 * Honest device & OS capability inspector.
 * Never shows misleading "supported" indicators for privileged/restricted Android call-audio routes.
 */
object CompatibilityDiagnostics {

    fun inspect(
        context: Context,
        permissionManager: RecordingPermissionManager = RecordingPermissionManager(context)
    ): CompatibilityReport {
        val pm = context.packageManager
        val api = Build.VERSION.SDK_INT
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val model = Build.MODEL.orEmpty()
        val shizukuRunning = permissionManager.isShizukuRunning()
        val shizukuAuth = permissionManager.isShizukuAuthorized()
        val hasMicFeature = pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
        val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val hasTelephony = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) && telephonyManager != null
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val opusSupported = RecordingFormat.OPUS_OGG.isSupportedOnApi(api)

        val checks = buildList {
            add(
                DiagnosticCheckItem(
                    label = "Android Version",
                    value = "Android ${Build.VERSION.RELEASE} (API $api)",
                    level = if (api >= Build.VERSION_CODES.O) DiagnosticLevel.SUPPORTED else DiagnosticLevel.UNAVAILABLE,
                    detail = when {
                        api >= 34 -> "Android 14+ foreground-service microphone type enforcement active."
                        api >= 33 -> "Android 13 runtime notification permission applies."
                        else -> "Standard Android MediaRecorder APIs available."
                    }
                )
            )
            add(
                DiagnosticCheckItem(
                    label = "Microphone Hardware",
                    value = if (hasMicFeature) "Present" else "Not detected",
                    level = if (!hasMicFeature) DiagnosticLevel.UNAVAILABLE
                    else if (permissionManager.hasRecordAudio()) DiagnosticLevel.SUPPORTED
                    else DiagnosticLevel.ACTION_NEEDED,
                    detail = if (permissionManager.hasRecordAudio()) {
                        "RECORD_AUDIO granted for standard microphone capture."
                    } else {
                        "Grant RECORD_AUDIO to enable capture."
                    }
                )
            )
            add(
                DiagnosticCheckItem(
                    label = "Telephony / Call Detection",
                    value = if (hasTelephony) "Available" else "Not available",
                    level = when {
                        !hasTelephony -> DiagnosticLevel.UNAVAILABLE
                        permissionManager.hasPhoneState() -> DiagnosticLevel.SUPPORTED
                        else -> DiagnosticLevel.ACTION_NEEDED
                    },
                    detail = if (hasTelephony) {
                        "Uses standard ACTION_PHONE_STATE broadcasts (no READ_CALL_LOG)."
                    } else {
                        "Device lacks cellular telephony hardware; manual recording only."
                    }
                )
            )
            add(
                DiagnosticCheckItem(
                    label = "Shizuku Status",
                    value = when {
                        shizukuRunning && shizukuAuth -> "Connected & authorized"
                        shizukuRunning -> "Running (permission needed)"
                        else -> "Not running"
                    },
                    level = if (shizukuRunning && shizukuAuth) DiagnosticLevel.SUPPORTED else DiagnosticLevel.BEST_EFFORT,
                    detail = "Shizuku enables diagnostics & privileged checks, but does NOT grant CAPTURE_AUDIO_OUTPUT to normal app processes."
                )
            )
            add(
                DiagnosticCheckItem(
                    label = "Two-Sided Cellular Audio",
                    value = "OEM-restricted",
                    level = DiagnosticLevel.EXPERIMENTAL,
                    detail = "Android blocks VOICE_CALL capture for third-party apps. Speakerphone mic pickup works best-effort."
                )
            )
            add(
                DiagnosticCheckItem(
                    label = "Opus (.ogg) Recording",
                    value = if (opusSupported) "Available" else "Requires Android 10+",
                    level = if (opusSupported) DiagnosticLevel.SUPPORTED else DiagnosticLevel.BEST_EFFORT,
                    detail = if (opusSupported) "Native MediaRecorder Opus encoder supported." else "Automatically falls back to AAC-LC (.m4a)."
                )
            )
            add(
                DiagnosticCheckItem(
                    label = "Audio Mode",
                    value = when (audioManager?.mode) {
                        AudioManager.MODE_IN_CALL -> "In cellular call"
                        AudioManager.MODE_IN_COMMUNICATION -> "In VoIP communication"
                        AudioManager.MODE_RINGTONE -> "Ringing"
                        else -> "Normal"
                    },
                    level = DiagnosticLevel.SUPPORTED,
                    detail = "Observed via standard AudioManager."
                )
            )
        }

        val limitations = buildList {
            add("Direct two-sided cellular audio (VOICE_CALL) requires the privileged system permission CAPTURE_AUDIO_OUTPUT.")
            add("Shizuku does not automatically bypass Android's call-recording restrictions for an unprivileged app process.")
            add("Bluetooth and wired headset calls usually capture only your microphone voice on standard Android APIs.")
            add("Third-party VoIP apps (e.g., WhatsApp, Signal) are not detected by standard TelephonyManager broadcasts.")
            if (api >= 34) {
                add("On Android 14+, starting a microphone foreground service from the background may be blocked by OS policies.")
            }
            if (manufacturer.contains("xiaomi", ignoreCase = true) ||
                manufacturer.contains("oppo", ignoreCase = true) ||
                manufacturer.contains("vivo", ignoreCase = true) ||
                manufacturer.contains("realme", ignoreCase = true)
            ) {
                add("$manufacturer devices often apply aggressive background killing and OEM audio routing limits. Exclude OmniShizuku from battery optimization for reliable sessions.")
            }
        }

        val summary = if (!hasMicFeature) {
            "No microphone detected on this device."
        } else if (!permissionManager.hasRecordAudio()) {
            "Microphone ready — grant RECORD_AUDIO to enable recording. Two-sided cellular capture remains device-dependent."
        } else {
            "Manual & speakerphone recording ready. Two-sided cellular capture is OEM-restricted on standard Android APIs."
        }

        return CompatibilityReport(
            androidRelease = Build.VERSION.RELEASE ?: "Unknown",
            apiLevel = api,
            manufacturer = manufacturer,
            model = model,
            shizukuRunning = shizukuRunning,
            shizukuAuthorized = shizukuAuth,
            microphoneAvailable = hasMicFeature,
            telephonyAvailable = hasTelephony,
            twoSidedCallAudioLevel = DiagnosticLevel.EXPERIMENTAL,
            summary = summary,
            checks = checks,
            limitations = limitations
        )
    }
}
