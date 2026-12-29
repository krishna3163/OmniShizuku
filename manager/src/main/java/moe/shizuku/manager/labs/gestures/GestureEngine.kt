// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.gestures

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class GestureAction(val label: String) {
    NONE("None"),
    TOGGLE_TORCH("Toggle Flashlight"),
    OPEN_CAMERA("Open Camera"),
    OPEN_SETTINGS("Open Settings"),
    TOGGLE_DND("Toggle Do Not Disturb"),
    PLAY_PAUSE_MEDIA("Play / Pause Media"),
    NEXT_TRACK("Next Track"),
    PREV_TRACK("Previous Track"),
    VOLUME_UP("Volume Up"),
    VOLUME_DOWN("Volume Down")
}

@Serializable
data class GestureSettings(
    // Back Tap
    val backTapEnabled: Boolean = false,
    val backTapSingleAction: GestureAction = GestureAction.NONE,
    val backTapDoubleAction: GestureAction = GestureAction.TOGGLE_TORCH,
    val backTapTripleAction: GestureAction = GestureAction.OPEN_CAMERA,
    val backTapSensitivity: Float = 0.6f,
    val backTapDebounceMs: Long = 350L,
    // Twist for Camera
    val twistEnabled: Boolean = false,
    val twistSensitivity: Float = 0.6f,
    val twistCooldownMs: Long = 1500L,
    val twistProximityGuard: Boolean = true,
    // Flip to DND
    val flipToDndEnabled: Boolean = false,
    val flipDndMode: Int = NotificationManager.INTERRUPTION_FILTER_PRIORITY,
    val flipRestorePrevious: Boolean = true,
    val previousDndFilter: Int = NotificationManager.INTERRUPTION_FILTER_ALL,
    // Shake for Torch
    val shakeEnabled: Boolean = false,
    val shakeDoubleRequired: Boolean = true,
    val shakeSensitivity: Float = 0.6f,
    val shakeCooldownMs: Long = 1200L,
    val shakeProximityGuard: Boolean = true,
    // Shared Contextual Gates
    val blockInPocket: Boolean = true,
    val blockDuringCall: Boolean = true,
    val blockScreenOff: Boolean = false,
    val blockWhileCharging: Boolean = false
)

data class GestureSensorCapabilities(
    val hasAccelerometer: Boolean,
    val hasGyroscope: Boolean,
    val hasProximity: Boolean,
    val hasTorch: Boolean,
    val hasDndPolicyAccess: Boolean
)

object GestureEngine {
    private const val PREFS_NAME = "lab_advanced_gestures_prefs"
    private const val KEY_SETTINGS = "settings_json"
    private val json = Json { ignoreUnknownKeys = true }
    @Volatile private var torchOn: Boolean = false
    @Volatile private var torchCallbackRegistered: Boolean = false

    private fun ensureTorchCallback(context: Context) {
        if (torchCallbackRegistered) return
        synchronized(this) {
            if (torchCallbackRegistered) return
            val cm = context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            runCatching {
                cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        torchOn = enabled
                    }
                }, Handler(Looper.getMainLooper()))
                torchCallbackRegistered = true
            }
        }
    }

    fun loadSettings(context: Context): GestureSettings {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SETTINGS, null) ?: return GestureSettings()
        return runCatching { json.decodeFromString<GestureSettings>(raw) }
            .getOrDefault(GestureSettings())
    }

    fun hasAnyGestureEnabled(settings: GestureSettings): Boolean =
        settings.backTapEnabled || settings.twistEnabled || settings.flipToDndEnabled || settings.shakeEnabled

    fun saveSettings(context: Context, settings: GestureSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SETTINGS, json.encodeToString(settings))
            .apply()
        GestureMonitorService.sync(context)
    }

    fun getCapabilities(context: Context): GestureSensorCapabilities {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val hasTorch = runCatching {
            cm?.cameraIdList.orEmpty().any { id ->
                cm?.getCameraCharacteristics(id)?.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrDefault(false)
        return GestureSensorCapabilities(
            hasAccelerometer = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null,
            hasGyroscope = sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null,
            hasProximity = sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null,
            hasTorch = hasTorch,
            hasDndPolicyAccess = nm?.isNotificationPolicyAccessGranted == true
        )
    }

    fun isInCall(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION
    }

    fun isCharging(context: Context): Boolean {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return false
        return bm.isCharging
    }

    fun executeAction(context: Context, action: GestureAction): Result<String> = runCatching {
        when (action) {
            GestureAction.NONE -> "No action assigned"
            GestureAction.TOGGLE_TORCH -> {
                ensureTorchCallback(context)
                val next = !torchOn
                setTorch(context, next).getOrThrow()
                if (next) "Flashlight turned ON" else "Flashlight turned OFF"
            }
            GestureAction.OPEN_CAMERA -> {
                val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                "Camera launched"
            }
            GestureAction.OPEN_SETTINGS -> {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                "Settings opened"
            }
            GestureAction.TOGGLE_DND -> {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: error("NotificationManager unavailable")
                if (!nm.isNotificationPolicyAccessGranted) error("Grant Do Not Disturb access first")
                val settings = loadSettings(context)
                val current = nm.currentInterruptionFilter
                if (current == NotificationManager.INTERRUPTION_FILTER_ALL) {
                    saveSettings(context, settings.copy(previousDndFilter = current))
                    nm.setInterruptionFilter(settings.flipDndMode)
                    "DND enabled"
                } else {
                    val restore = if (settings.flipRestorePrevious) settings.previousDndFilter else NotificationManager.INTERRUPTION_FILTER_ALL
                    nm.setInterruptionFilter(restore)
                    "DND restored"
                }
            }
            GestureAction.PLAY_PAUSE_MEDIA -> {
                dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                "Media play/pause sent"
            }
            GestureAction.NEXT_TRACK -> {
                dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
                "Next track sent"
            }
            GestureAction.PREV_TRACK -> {
                dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                "Previous track sent"
            }
            GestureAction.VOLUME_UP -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: error("AudioManager unavailable")
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                "Volume raised"
            }
            GestureAction.VOLUME_DOWN -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: error("AudioManager unavailable")
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                "Volume lowered"
            }
        }
    }

    fun setTorch(context: Context, enabled: Boolean): Result<Unit> = runCatching {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: error("CameraManager unavailable")
        val camId = cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: error("No flashlight hardware found")
        cm.setTorchMode(camId, enabled)
        torchOn = enabled
    }

    fun openDndPolicySettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private fun dispatchMediaKey(context: Context, keyCode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }
}
