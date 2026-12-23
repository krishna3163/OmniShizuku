package moe.shizuku.manager.essentials.service

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import moe.shizuku.manager.agy.AgyCliEngine
import rikka.shizuku.Shizuku

/**
 * Intercepts hardware volume keys via AccessibilityService.onKeyEvent (#sameerasw ButtonRemapHandler parity).
 * Short press preserves normal volume adjustment; long press triggers the configured action.
 */
class ButtonRemapController(
    private val context: Context,
    private val onToggleFlashlight: () -> Unit = {}
) {

    enum class ButtonAction {
        NEXT_TRACK, PREV_TRACK, PLAY_PAUSE, MUTE_MEDIA, TOGGLE_RINGER, TOGGLE_FLASHLIGHT, NONE
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager

    @Volatile
    var isVolumeDialogVisible: Boolean = false

    private val pending = HashMap<Int, Runnable>()
    private val longPressFired = HashSet<Int>()

    private val enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)

    private val durationMs: Long
        get() = prefs.getInt(KEY_DURATION, DEFAULT_DURATION).toLong().coerceIn(150L, 3000L)

    private val hapticEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC, true)

    private val pauseOnVolumeDialog: Boolean
        get() = prefs.getBoolean(KEY_PAUSE_DIALOG, true)

    private val screenOffOnly: Boolean
        get() = prefs.getBoolean(KEY_SCREEN_OFF_ONLY, false)

    fun onKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false
        }
        if (!enabled) return false
        if (pauseOnVolumeDialog && isVolumeDialogVisible) return false
        if (screenOffOnly && powerManager.isInteractive) return false

        val direction = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            AudioManager.ADJUST_RAISE
        } else {
            AudioManager.ADJUST_LOWER
        }

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount != 0) return true

                longPressFired.remove(keyCode)
                pending.remove(keyCode)?.let { handler.removeCallbacks(it) }

                val runnable = Runnable {
                    pending.remove(keyCode)
                    longPressFired.add(keyCode)
                    vibrateClick()
                    execute(actionFor(keyCode))
                }
                pending[keyCode] = runnable
                handler.postDelayed(runnable, durationMs)
                return true
            }

            KeyEvent.ACTION_UP -> {
                pending.remove(keyCode)?.let { handler.removeCallbacks(it) }
                val fired = longPressFired.remove(keyCode)
                if (!fired) {
                    audioManager.adjustSuggestedStreamVolume(
                        direction,
                        AudioManager.USE_DEFAULT_STREAM_TYPE,
                        AudioManager.FLAG_SHOW_UI
                    )
                }
                return true
            }
        }
        return false
    }

    fun destroy() {
        handler.removeCallbacksAndMessages(null)
        pending.clear()
        longPressFired.clear()
    }

    private fun actionFor(keyCode: Int): ButtonAction {
        val isUp = keyCode == KeyEvent.KEYCODE_VOLUME_UP
        val key = if (isUp) KEY_ACTION_UP else KEY_ACTION_DOWN
        val fallback = if (isUp) ButtonAction.NEXT_TRACK else ButtonAction.PREV_TRACK
        val raw = prefs.getString(key, fallback.name) ?: fallback.name
        return runCatching { ButtonAction.valueOf(raw) }.getOrDefault(fallback)
    }

    private fun execute(action: ButtonAction) {
        when (action) {
            ButtonAction.NEXT_TRACK -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            ButtonAction.PREV_TRACK -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            ButtonAction.PLAY_PAUSE -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            ButtonAction.MUTE_MEDIA -> toggleMute()
            ButtonAction.TOGGLE_RINGER -> cycleRinger()
            ButtonAction.TOGGLE_FLASHLIGHT -> onToggleFlashlight()
            ButtonAction.NONE -> Unit
        }
    }

    private fun sendMediaKey(keyCode: Int) {
        try {
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        } catch (_: Throwable) {
            runOnBackground {
                if (Shizuku.pingBinder()) {
                    AgyCliEngine.executePrivilegedShell("input keyevent $keyCode")
                }
            }
        }
    }

    private fun toggleMute() {
        runCatching {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_TOGGLE_MUTE,
                AudioManager.FLAG_SHOW_UI
            )
        }
    }

    private fun cycleRinger() {
        val next = when (audioManager.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        runCatching { audioManager.ringerMode = next }.onFailure {
            runOnBackground {
                if (Shizuku.pingBinder()) {
                    val mode = when (next) {
                        AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
                        AudioManager.RINGER_MODE_SILENT -> "SILENT"
                        else -> "NORMAL"
                    }
                    AgyCliEngine.executePrivilegedShell("cmd audio set-ringer-mode $mode")
                }
            }
        }
    }

    private fun vibrateClick() {
        if (!hapticEnabled) return
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator == null || !vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(CLICK_MS, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(CLICK_MS)
            }
        }
    }

    private val bgExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    private fun runOnBackground(block: () -> Unit) {
        bgExecutor.execute { runCatching(block) }
    }

    companion object {
        const val PREFS = "essentials_volume_skipper"
        const val KEY_ENABLED = "volume_skip_enabled"
        const val KEY_DURATION = "volume_skip_duration"
        const val KEY_HAPTIC = "volume_skip_haptic"
        const val KEY_ACTION_UP = "action_vol_up"
        const val KEY_ACTION_DOWN = "action_vol_down"
        const val KEY_PAUSE_DIALOG = "pause_volume_dialog"
        const val KEY_SCREEN_OFF_ONLY = "screen_off_only"

        private const val DEFAULT_DURATION = 500
        private const val CLICK_MS = 20L
    }
}
