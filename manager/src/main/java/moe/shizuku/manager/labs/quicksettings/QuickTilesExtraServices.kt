package moe.shizuku.manager.labs.quicksettings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.KeyEvent
import androidx.annotation.RequiresApi

/**
 * Base class providing safe subtitle assignment across API 24–37.
 */
@RequiresApi(Build.VERSION_CODES.N)
abstract class BaseQuickTileService(
    private val defaultLabel: String
) : TileService() {

    protected fun updateTileState(state: Int, label: String = defaultLabel, subtitle: String? = null) {
        val tile = qsTile ?: return
        tile.state = state
        tile.label = label
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && subtitle != null) {
            tile.subtitle = subtitle
        }
        runCatching { tile.updateTile() }
    }
}

// ------------------------- Media Control -------------------------

@RequiresApi(Build.VERSION_CODES.N)
class MediaPlayPauseTileService : BaseQuickTileService("Play/Pause") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE, subtitle = "Media")
    override fun onClick() {
        val ok = QuickTilesActionHelpers.dispatchMediaKey(this, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        if (!ok) QuickTilesActionHelpers.toast(this, "No active media session found")
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class MediaNextTileService : BaseQuickTileService("Next") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE, subtitle = "Media")
    override fun onClick() {
        val ok = QuickTilesActionHelpers.dispatchMediaKey(this, KeyEvent.KEYCODE_MEDIA_NEXT)
        if (!ok) QuickTilesActionHelpers.toast(this, "Unable to skip to next track")
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class MediaPreviousTileService : BaseQuickTileService("Previous") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE, subtitle = "Media")
    override fun onClick() {
        val ok = QuickTilesActionHelpers.dispatchMediaKey(this, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        if (!ok) QuickTilesActionHelpers.toast(this, "Unable to return to previous track")
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class MediaVolumeTileService : BaseQuickTileService("Media Volume") {
    override fun onStartListening() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val pct = if (am != null) {
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            "${(cur * 100) / max}%"
        } else null
        updateTileState(Tile.STATE_INACTIVE, subtitle = pct)
    }

    override fun onClick() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
        }.onFailure {
            QuickTilesActionHelpers.safeLaunch(this, { Intent(Settings.ACTION_SOUND_SETTINGS) })
        }
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class VolumePanelTileService : BaseQuickTileService("Volume Panel") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE, subtitle = "Audio")
    override fun onClick() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (QuickTilesActionHelpers.safeLaunch(this, { Intent(Settings.Panel.ACTION_VOLUME) })) {
                return
            }
        }
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        runCatching {
            am?.adjustVolume(AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
        }
    }
}

// ------------------------- Open Apps -------------------------

@RequiresApi(Build.VERSION_CODES.N)
class NewAlarmTileService : BaseQuickTileService("New Alarm") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE)
    override fun onClick() {
        QuickTilesActionHelpers.safeLaunch(
            this,
            { Intent(AlarmClock.ACTION_SET_ALARM) },
            { Intent(AlarmClock.ACTION_SHOW_ALARMS) },
            fallbackMessage = "No Clock app found"
        )
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class NewTimerTileService : BaseQuickTileService("New Timer") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE)
    override fun onClick() {
        QuickTilesActionHelpers.safeLaunch(
            this,
            { Intent(AlarmClock.ACTION_SET_TIMER) },
            { Intent(AlarmClock.ACTION_SHOW_TIMERS) },
            fallbackMessage = "No Clock app found"
        )
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class NewEventTileService : BaseQuickTileService("New Event") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE)
    override fun onClick() {
        QuickTilesActionHelpers.safeLaunch(
            this,
            { Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI) },
            fallbackMessage = "No Calendar app found"
        )
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class MakeCallTileService : BaseQuickTileService("Make Call") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE)
    override fun onClick() {
        QuickTilesActionHelpers.safeLaunch(
            this,
            { Intent(Intent.ACTION_DIAL) },
            fallbackMessage = "No Phone dialer found"
        )
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class TakePhotoTileService : BaseQuickTileService("Take Photo") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE)
    override fun onClick() {
        QuickTilesActionHelpers.safeLaunch(
            this,
            { Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) },
            { Intent(MediaStore.ACTION_IMAGE_CAPTURE) },
            fallbackMessage = "No Camera app found"
        )
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class RecordVideoTileService : BaseQuickTileService("Record Video") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE)
    override fun onClick() {
        QuickTilesActionHelpers.safeLaunch(
            this,
            { Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA) },
            { Intent(MediaStore.ACTION_VIDEO_CAPTURE) },
            fallbackMessage = "No Camera app found"
        )
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class CalculatorTileService : BaseQuickTileService("Calculator") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE)
    override fun onClick() {
        QuickTilesActionHelpers.safeLaunch(
            this,
            { Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR) },
            { packageManager.getLaunchIntentForPackage("com.google.android.calculator") ?: Intent() },
            { packageManager.getLaunchIntentForPackage("com.sec.android.app.popupcalculator") ?: Intent() },
            fallbackMessage = "No Calculator app found"
        )
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class FileManagerTileService : BaseQuickTileService("File Manager") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE)
    override fun onClick() {
        QuickTilesActionHelpers.safeLaunch(
            this,
            { packageManager.getLaunchIntentForPackage("com.google.android.apps.nbu.files") ?: Intent() },
            { packageManager.getLaunchIntentForPackage("com.sec.android.app.myfiles") ?: Intent() },
            { Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*") },
            fallbackMessage = "No File Manager app found"
        )
    }
}

// ------------------------- System Utilities -------------------------

@RequiresApi(Build.VERSION_CODES.N)
class ScreenTimeoutTileService : BaseQuickTileService("Screen Timeout") {
    override fun onStartListening() {
        val current = QuickTilesActionHelpers.readSystemInt(this, Settings.System.SCREEN_OFF_TIMEOUT, 30_000)
        updateTileState(Tile.STATE_INACTIVE, subtitle = QuickTilesCatalogSpec.formatTimeoutLabel(current))
    }

    override fun onClick() {
        val current = QuickTilesActionHelpers.readSystemInt(this, Settings.System.SCREEN_OFF_TIMEOUT, 30_000)
        val next = QuickTilesCatalogSpec.nextScreenTimeoutMs(current)
        if (QuickTilesActionHelpers.writeSystemInt(this, Settings.System.SCREEN_OFF_TIMEOUT, next)) {
            updateTileState(Tile.STATE_ACTIVE, subtitle = QuickTilesCatalogSpec.formatTimeoutLabel(next))
        } else {
            QuickTilesActionHelpers.openWriteSettingsScreen(this)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class KeepScreenOnConnectionTileService : BaseQuickTileService("On which Connection") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE, subtitle = current().label)
    override fun onClick() {
        val next = QuickTilesCatalogSpec.nextConnection(current())
        QuickTilesActionHelpers.prefs(this).edit()
            .putString(QuickTilesCatalogSpec.KEY_KEEP_SCREEN_ON_CONNECTION, next.name)
            .apply()
        updateTileState(Tile.STATE_ACTIVE, subtitle = next.label)
    }

    private fun current(): KeepScreenOnConnection {
        val saved = QuickTilesActionHelpers.prefs(this)
            .getString(QuickTilesCatalogSpec.KEY_KEEP_SCREEN_ON_CONNECTION, KeepScreenOnConnection.ANY.name)
        return KeepScreenOnConnection.entries.firstOrNull { it.name == saved } ?: KeepScreenOnConnection.ANY
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class SwitchVolumeModesTileService : BaseQuickTileService("Volume Mode") {
    override fun onStartListening() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mode = when (am?.ringerMode) {
            AudioManager.RINGER_MODE_VIBRATE -> VolumeRingMode.VIBRATE
            AudioManager.RINGER_MODE_SILENT -> VolumeRingMode.SILENT
            else -> VolumeRingMode.NORMAL
        }
        updateTileState(if (mode == VolumeRingMode.NORMAL) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, subtitle = mode.label)
    }

    override fun onClick() {
        if (!QuickTilesActionHelpers.hasNotificationPolicyAccess(this)) {
            QuickTilesActionHelpers.openDndAccessSettings(this)
            return
        }
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val current = when (am.ringerMode) {
            AudioManager.RINGER_MODE_VIBRATE -> VolumeRingMode.VIBRATE
            AudioManager.RINGER_MODE_SILENT -> VolumeRingMode.SILENT
            else -> VolumeRingMode.NORMAL
        }
        val next = QuickTilesCatalogSpec.nextVolumeMode(current)
        val targetInt = when (next) {
            VolumeRingMode.NORMAL -> AudioManager.RINGER_MODE_NORMAL
            VolumeRingMode.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
            VolumeRingMode.SILENT -> AudioManager.RINGER_MODE_SILENT
        }
        runCatching { am.ringerMode = targetInt }
        onStartListening()
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class LoudSilenceTileService : BaseQuickTileService("Loud / Silence") {
    override fun onStartListening() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val isLoud = am?.ringerMode == AudioManager.RINGER_MODE_NORMAL
        updateTileState(if (isLoud) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, subtitle = if (isLoud) "Loud" else "Silent")
    }

    override fun onClick() {
        if (!QuickTilesActionHelpers.hasNotificationPolicyAccess(this)) {
            QuickTilesActionHelpers.openDndAccessSettings(this)
            return
        }
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val next = if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            AudioManager.RINGER_MODE_SILENT
        } else {
            AudioManager.RINGER_MODE_NORMAL
        }
        runCatching { am.ringerMode = next }
        onStartListening()
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class AdjustBrightnessTileService : BaseQuickTileService("Adjust Brightness") {
    private val levels = listOf(32, 96, 160, 224, 255)
    override fun onStartListening() {
        val b = QuickTilesActionHelpers.readSystemInt(this, Settings.System.SCREEN_BRIGHTNESS, 128)
        updateTileState(Tile.STATE_INACTIVE, subtitle = "${(b * 100) / 255}%")
    }

    override fun onClick() {
        val current = QuickTilesActionHelpers.readSystemInt(this, Settings.System.SCREEN_BRIGHTNESS, 128)
        val next = levels.firstOrNull { it > current + 8 } ?: levels.first()
        val ok = QuickTilesActionHelpers.writeSystemInt(this, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) &&
            QuickTilesActionHelpers.writeSystemInt(this, Settings.System.SCREEN_BRIGHTNESS, next)
        if (ok) {
            updateTileState(Tile.STATE_ACTIVE, subtitle = "${(next * 100) / 255}%")
        } else {
            QuickTilesActionHelpers.openWriteSettingsScreen(this)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class AdaptiveBrightnessTileService : BaseQuickTileService("Adaptive Brightness") {
    override fun onStartListening() {
        val auto = QuickTilesActionHelpers.readSystemInt(this, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        updateTileState(if (auto) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, subtitle = if (auto) "Auto" else "Manual")
    }

    override fun onClick() {
        val auto = QuickTilesActionHelpers.readSystemInt(this, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        val next = if (auto) Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL else Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        if (QuickTilesActionHelpers.writeSystemInt(this, Settings.System.SCREEN_BRIGHTNESS_MODE, next)) {
            onStartListening()
        } else {
            QuickTilesActionHelpers.openWriteSettingsScreen(this)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class ScreenshotTileService : BaseQuickTileService("Screenshot") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE, subtitle = "Shizuku")
    override fun onClick() {
        if (!QuickTilesActionHelpers.runShizukuShell("input keyevent 120")) {
            QuickTilesActionHelpers.toast(this, "Start Shizuku to take screenshots")
        }
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class ForceRotationTileService : BaseQuickTileService("Force Rotation") {
    override fun onStartListening() {
        val rot = QuickTilesActionHelpers.readSystemInt(this, Settings.System.USER_ROTATION, 0)
        updateTileState(Tile.STATE_INACTIVE, subtitle = "${rot * 90}°")
    }

    override fun onClick() {
        val current = QuickTilesActionHelpers.readSystemInt(this, Settings.System.USER_ROTATION, 0)
        val next = (current + 1) % 4
        val ok = QuickTilesActionHelpers.writeSystemInt(this, Settings.System.ACCELEROMETER_ROTATION, 0) &&
            QuickTilesActionHelpers.writeSystemInt(this, Settings.System.USER_ROTATION, next)
        if (ok) {
            updateTileState(Tile.STATE_ACTIVE, subtitle = "${next * 90}°")
        } else {
            QuickTilesActionHelpers.openWriteSettingsScreen(this)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class FixRotationTileService : BaseQuickTileService("Fix Rotation") {
    override fun onStartListening() {
        val auto = QuickTilesActionHelpers.readSystemInt(this, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        updateTileState(if (!auto) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, subtitle = if (!auto) "Locked" else "Auto")
    }

    override fun onClick() {
        val auto = QuickTilesActionHelpers.readSystemInt(this, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        if (QuickTilesActionHelpers.writeSystemInt(this, Settings.System.ACCELEROMETER_ROTATION, if (auto) 0 else 1)) {
            onStartListening()
        } else {
            QuickTilesActionHelpers.openWriteSettingsScreen(this)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class LockScreenTileService : BaseQuickTileService("Lock Screen") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE, subtitle = "Shizuku")
    override fun onClick() {
        if (!QuickTilesActionHelpers.runShizukuShell("input keyevent 223")) {
            QuickTilesActionHelpers.toast(this, "Start Shizuku to lock screen")
        }
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class SplitScreenTileService : BaseQuickTileService("Split Screen") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE, subtitle = "Utility")
    override fun onClick() {
        QuickTilesActionHelpers.toast(this, "Use Recents or enable Accessibility split-screen action")
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class VibrateOnCallsTileService : BaseQuickTileService("Vibrate On Calls") {
    override fun onStartListening() {
        val enabled = QuickTilesActionHelpers.readSystemInt(this, Settings.System.VIBRATE_WHEN_RINGING, 0) == 1
        updateTileState(if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, subtitle = if (enabled) "On" else "Off")
    }

    override fun onClick() {
        val enabled = QuickTilesActionHelpers.readSystemInt(this, Settings.System.VIBRATE_WHEN_RINGING, 0) == 1
        if (QuickTilesActionHelpers.writeSystemInt(this, Settings.System.VIBRATE_WHEN_RINGING, if (enabled) 0 else 1)) {
            onStartListening()
        } else {
            QuickTilesActionHelpers.openWriteSettingsScreen(this)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class PowerMenuTileService : BaseQuickTileService("Power Menu") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE, subtitle = "Shizuku")
    override fun onClick() {
        if (!QuickTilesActionHelpers.runShizukuShell("input keyevent --longpress 26")) {
            QuickTilesActionHelpers.toast(this, "Start Shizuku to open Power Menu")
        }
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class BatteryLevelTileService : BaseQuickTileService("Battery Level") {
    override fun onStartListening() {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val sub = if (pct >= 0) "$pct%${if (charging) " ⚡" else ""}" else "Unknown"
        updateTileState(if (charging) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, subtitle = sub)
    }

    override fun onClick() {
        QuickTilesActionHelpers.safeLaunch(
            this,
            { Intent(Intent.ACTION_POWER_USAGE_SUMMARY) },
            { Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS) },
            fallbackMessage = "Battery settings unavailable"
        )
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class HeadsUpTileService : BaseQuickTileService("Heads-up") {
    override fun onStartListening() {
        val enabled = QuickTilesActionHelpers.readGlobalInt(this, "heads_up_notifications_enabled", 1) == 1
        updateTileState(if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, subtitle = if (enabled) "On" else "Off")
    }

    override fun onClick() {
        val enabled = QuickTilesActionHelpers.readGlobalInt(this, "heads_up_notifications_enabled", 1) == 1
        if (QuickTilesActionHelpers.writeGlobalInt(this, "heads_up_notifications_enabled", if (enabled) 0 else 1)) {
            onStartListening()
        } else {
            QuickTilesActionHelpers.toast(this, "Requires WRITE_SECURE_SETTINGS or Shizuku")
        }
    }
}

// ------------------------- Miscellaneous -------------------------

@RequiresApi(Build.VERSION_CODES.N)
class CounterTileService : BaseQuickTileService("Counter") {
    override fun onStartListening() {
        val count = QuickTilesActionHelpers.prefs(this).getInt(QuickTilesCatalogSpec.KEY_COUNTER, 0)
        updateTileState(if (count > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, subtitle = "$count")
    }

    override fun onClick() {
        val p = QuickTilesActionHelpers.prefs(this)
        val next = p.getInt(QuickTilesCatalogSpec.KEY_COUNTER, 0) + 1
        p.edit().putInt(QuickTilesCatalogSpec.KEY_COUNTER, next).apply()
        updateTileState(Tile.STATE_ACTIVE, subtitle = "$next")
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class ResetCounterTileService : BaseQuickTileService("Reset Counter") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE, subtitle = "Set to 0")
    override fun onClick() {
        QuickTilesActionHelpers.prefs(this).edit().putInt(QuickTilesCatalogSpec.KEY_COUNTER, 0).apply()
        runCatching {
            requestListeningState(this, ComponentName(this, CounterTileService::class.java))
        }
        QuickTilesActionHelpers.toast(this, "Counter reset to 0")
    }
}

// ------------------------- Development -------------------------

@RequiresApi(Build.VERSION_CODES.N)
class DemoModeTileService : BaseQuickTileService("Demo Mode") {
    override fun onStartListening() {
        val on = QuickTilesActionHelpers.readGlobalInt(this, "sysui_tuner_demo_on", 0) == 1
        updateTileState(if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, subtitle = if (on) "On" else "Off")
    }

    override fun onClick() {
        val on = QuickTilesActionHelpers.readGlobalInt(this, "sysui_tuner_demo_on", 0) == 1
        val ok = if (on) {
            QuickTilesActionHelpers.writeGlobalInt(this, "sysui_tuner_demo_on", 0)
        } else {
            QuickTilesActionHelpers.writeGlobalInt(this, "sysui_demo_allowed", 1) &&
                QuickTilesActionHelpers.writeGlobalInt(this, "sysui_tuner_demo_on", 1)
        }
        if (ok) onStartListening() else QuickTilesActionHelpers.toast(this, "Requires WRITE_SECURE_SETTINGS or Shizuku")
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class DeveloperOptionsTileService : BaseQuickTileService("Developer Options") {
    override fun onStartListening() = updateTileState(Tile.STATE_INACTIVE)
    override fun onClick() {
        QuickTilesActionHelpers.safeLaunch(
            this,
            { Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) },
            { Intent(Settings.ACTION_DEVICE_INFO_SETTINGS) },
            fallbackMessage = "Developer Options unavailable"
        )
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class AnimatorDurationScaleTileService : BaseQuickTileService("Animator Scale") {
    override fun onStartListening() {
        val cur = QuickTilesActionHelpers.readGlobalFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        updateTileState(Tile.STATE_INACTIVE, subtitle = QuickTilesCatalogSpec.formatScaleLabel(cur))
    }

    override fun onClick() {
        val cur = QuickTilesActionHelpers.readGlobalFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        val next = QuickTilesCatalogSpec.nextAnimationScale(cur)
        if (QuickTilesActionHelpers.writeGlobalFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, next)) {
            updateTileState(Tile.STATE_ACTIVE, subtitle = QuickTilesCatalogSpec.formatScaleLabel(next))
        } else {
            QuickTilesActionHelpers.toast(this, "Requires WRITE_SECURE_SETTINGS or Shizuku")
        }
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class DisableAllAnimationsTileService : BaseQuickTileService("Disable Animations") {
    override fun onStartListening() {
        val w = QuickTilesActionHelpers.readGlobalFloat(this, Settings.Global.WINDOW_ANIMATION_SCALE, 1.0f)
        val t = QuickTilesActionHelpers.readGlobalFloat(this, Settings.Global.TRANSITION_ANIMATION_SCALE, 1.0f)
        val a = QuickTilesActionHelpers.readGlobalFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        val disabled = w == 0f && t == 0f && a == 0f
        updateTileState(if (disabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, subtitle = if (disabled) "0x" else "On")
    }

    override fun onClick() {
        val p = QuickTilesActionHelpers.prefs(this)
        val w = QuickTilesActionHelpers.readGlobalFloat(this, Settings.Global.WINDOW_ANIMATION_SCALE, 1.0f)
        val t = QuickTilesActionHelpers.readGlobalFloat(this, Settings.Global.TRANSITION_ANIMATION_SCALE, 1.0f)
        val a = QuickTilesActionHelpers.readGlobalFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        val disabled = w == 0f && t == 0f && a == 0f

        val ok = if (disabled) {
            val rw = p.getFloat(QuickTilesCatalogSpec.KEY_PREV_WINDOW_SCALE, 1.0f)
            val rt = p.getFloat(QuickTilesCatalogSpec.KEY_PREV_TRANSITION_SCALE, 1.0f)
            val ra = p.getFloat(QuickTilesCatalogSpec.KEY_PREV_ANIMATOR_SCALE, 1.0f)
            QuickTilesActionHelpers.writeGlobalFloat(this, Settings.Global.WINDOW_ANIMATION_SCALE, rw) &&
                QuickTilesActionHelpers.writeGlobalFloat(this, Settings.Global.TRANSITION_ANIMATION_SCALE, rt) &&
                QuickTilesActionHelpers.writeGlobalFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, ra)
        } else {
            p.edit()
                .putFloat(QuickTilesCatalogSpec.KEY_PREV_WINDOW_SCALE, w)
                .putFloat(QuickTilesCatalogSpec.KEY_PREV_TRANSITION_SCALE, t)
                .putFloat(QuickTilesCatalogSpec.KEY_PREV_ANIMATOR_SCALE, a)
                .apply()
            QuickTilesActionHelpers.writeGlobalFloat(this, Settings.Global.WINDOW_ANIMATION_SCALE, 0.0f) &&
                QuickTilesActionHelpers.writeGlobalFloat(this, Settings.Global.TRANSITION_ANIMATION_SCALE, 0.0f) &&
                QuickTilesActionHelpers.writeGlobalFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, 0.0f)
        }
        if (ok) onStartListening() else QuickTilesActionHelpers.toast(this, "Requires WRITE_SECURE_SETTINGS or Shizuku")
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class AlwaysFinishActivitiesTileService : BaseQuickTileService("Always Finish") {
    override fun onStartListening() {
        val enabled = QuickTilesActionHelpers.readGlobalInt(this, Settings.Global.ALWAYS_FINISH_ACTIVITIES, 0) == 1
        updateTileState(if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, subtitle = if (enabled) "On" else "Off")
    }

    override fun onClick() {
        val enabled = QuickTilesActionHelpers.readGlobalInt(this, Settings.Global.ALWAYS_FINISH_ACTIVITIES, 0) == 1
        if (QuickTilesActionHelpers.writeGlobalInt(this, Settings.Global.ALWAYS_FINISH_ACTIVITIES, if (enabled) 0 else 1)) {
            onStartListening()
        } else {
            QuickTilesActionHelpers.toast(this, "Requires WRITE_SECURE_SETTINGS or Shizuku")
        }
    }
}
