package moe.shizuku.manager.tile

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.topjohnwu.superuser.Shell
import moe.shizuku.manager.R
import moe.shizuku.manager.agy.AgyCliEngine
import moe.shizuku.manager.essentials.ShutUpController
import moe.shizuku.manager.essentials.ShutUpEngine
import moe.shizuku.manager.essentials.service.EssentialsAccessibilityService
import rikka.shizuku.Shizuku

private object TileShellHelper {
    private val mainHandler = Handler(Looper.getMainLooper())

    fun hasPrivilegedBridge(): Boolean {
        val shizukuOk = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val rootOk = runCatching { Shell.getShell().isRoot }.getOrDefault(false)
        return shizukuOk || rootOk
    }

    private val tileExecutor = java.util.concurrent.Executors.newFixedThreadPool(2)

    fun runPrivilegedAsync(cmd: String, onDone: () -> Unit = {}) {
        if (!hasPrivilegedBridge()) return
        tileExecutor.execute {
            runCatching {
                if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                    AgyCliEngine.executePrivilegedShell(cmd)
                } else {
                    Shell.cmd(cmd).exec()
                }
            }
            mainHandler.post { onDone() }
        }
    }
}

class SmartPixelsTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val prefs = applicationContext.getSharedPreferences("essentials_smart_pixels", Context.MODE_PRIVATE)
        val next = !prefs.getBoolean("smart_pixels_enabled", false)
        prefs.edit().putBoolean("smart_pixels_enabled", next).apply()
        EssentialsAccessibilityService.requestRefresh(this)
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val prefs = applicationContext.getSharedPreferences("essentials_smart_pixels", Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean("smart_pixels_enabled", false)
        val intensity = prefs.getFloat("smart_pixels_intensity", 50f).toInt()
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Smart Pixels"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_display)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (enabled) "$intensity% Grid" else "Off"
        }
        tile.updateTile()
    }
}

class EdgeLightingTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val prefs = applicationContext.getSharedPreferences("essentials_edge_lighting", Context.MODE_PRIVATE)
        val next = !prefs.getBoolean("lighting_enabled", false)
        prefs.edit().putBoolean("lighting_enabled", next).apply()
        EssentialsAccessibilityService.requestRefresh(this)
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val prefs = applicationContext.getSharedPreferences("essentials_edge_lighting", Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean("lighting_enabled", false)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Edge Lighting"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_notification_history)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (enabled) prefs.getString("lighting_style", "Pulse") else "Off"
        }
        tile.updateTile()
    }
}

class SoundModeTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val am = getSystemService(AudioManager::class.java) ?: return
        val next = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        val ok = runCatching {
            am.ringerMode = next
            am.ringerMode == next
        }.getOrDefault(false)
        if (!ok) {
            val modeName = when (next) {
                AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
                AudioManager.RINGER_MODE_SILENT -> "SILENT"
                else -> "NORMAL"
            }
            if (TileShellHelper.hasPrivilegedBridge()) {
                TileShellHelper.runPrivilegedAsync("cmd audio set-ringer-mode $modeName") { syncTile() }
            } else {
                val fallback = if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                    AudioManager.RINGER_MODE_VIBRATE
                } else {
                    AudioManager.RINGER_MODE_NORMAL
                }
                val fallbackOk = runCatching { am.ringerMode = fallback }.isSuccess
                if (!fallbackOk) {
                    SettingsTileUtils.open(this, { Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) })
                }
            }
        }
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val am = getSystemService(AudioManager::class.java) ?: return
        val (label, active, iconRes) = when (am.ringerMode) {
            AudioManager.RINGER_MODE_VIBRATE -> Triple("Vibrate", true, R.drawable.ic_tile_sound_mode)
            AudioManager.RINGER_MODE_SILENT -> Triple("Silent", true, R.drawable.round_volume_mute_24)
            else -> Triple("Ring", false, R.drawable.round_volume_up_24)
        }
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Sound Mode"
        tile.icon = Icon.createWithResource(this, iconRes)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = label
        }
        tile.updateTile()
    }
}

class StayAwakeTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val nextVal = if (isStayAwake()) 0 else 7
        val ok = runCatching {
            Settings.Global.putInt(contentResolver, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, nextVal)
        }.getOrDefault(false)
        if (!ok) {
            if (TileShellHelper.hasPrivilegedBridge()) {
                TileShellHelper.runPrivilegedAsync("settings put global stay_on_while_plugged_in $nextVal") { syncTile() }
            } else {
                Toast.makeText(this, "Grant WRITE_SECURE_SETTINGS or start Shizuku", Toast.LENGTH_SHORT).show()
            }
        }
        syncTile()
    }

    private fun isStayAwake(): Boolean = runCatching {
        Settings.Global.getInt(contentResolver, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0) != 0
    }.getOrDefault(false)

    private fun syncTile() {
        val tile = qsTile ?: return
        val on = isStayAwake()
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Stay Awake"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_stay_awake)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (on) "While Charging" else "Off"
        }
        tile.updateTile()
    }
}

class LockScreenTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = "Lock Screen"
            icon = Icon.createWithResource(this@LockScreenTileService, R.drawable.ic_tile_lock_screen)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = "Tap to lock"
            }
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val locked = runCatching { EssentialsAccessibilityService.lockScreenNow() }.getOrDefault(false)
        if (!locked) {
            if (TileShellHelper.hasPrivilegedBridge()) {
                TileShellHelper.runPrivilegedAsync("input keyevent 26")
            } else {
                Toast.makeText(this, "Enable Essentials Accessibility Service or Shizuku to lock screen", Toast.LENGTH_SHORT).show()
                SettingsTileUtils.open(this, { Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS) })
            }
        }
    }
}

class ShutUpTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val context = applicationContext
        ShutUpEngine.setEnabled(context, !ShutUpEngine.isEnabled(context))
        ShutUpController.refresh(context)
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val context = applicationContext
        val enabled = ShutUpEngine.isEnabled(context)
        val targets = ShutUpEngine.getMutedPackages(context).size
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Shut Up!"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_shut_up)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !enabled -> "Off"
                targets == 0 -> "No targets"
                targets == 1 -> "1 app"
                else -> "$targets apps"
            }
        }
        tile.updateTile()
    }
}

class RefreshRateTileService : TileService() {
    private val steps = listOf(0f, 60f, 90f, 120f)

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val cur = currentPeakHz()
        val idx = steps.indexOfFirst { kotlin.math.abs(it - cur) < 1f }
        val next = steps[(idx + 1) % steps.size]
        val ok = runCatching {
            val wrotePeak = Settings.System.putFloat(contentResolver, "peak_refresh_rate", next)
            if (next <= 0f) {
                Settings.System.putFloat(contentResolver, "min_refresh_rate", 0f)
            }
            wrotePeak
        }.getOrDefault(false)
        if (!ok) {
            val arg = if (next <= 0f) "0" else next.toInt().toString()
            val cmd = if (next <= 0f) {
                "settings put system peak_refresh_rate 0 && settings put system min_refresh_rate 0"
            } else {
                "settings put system peak_refresh_rate $arg"
            }
            if (TileShellHelper.hasPrivilegedBridge()) {
                TileShellHelper.runPrivilegedAsync(cmd) { syncTile() }
            } else {
                Toast.makeText(this, "Grant WRITE_SETTINGS or start Shizuku", Toast.LENGTH_SHORT).show()
            }
        }
        syncTile()
    }

    private fun currentPeakHz(): Float = runCatching {
        Settings.System.getFloat(contentResolver, "peak_refresh_rate", 0f)
    }.getOrDefault(0f)

    private fun syncTile() {
        val tile = qsTile ?: return
        val hz = currentPeakHz()
        tile.state = if (hz > 0f) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Refresh Rate"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_display)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (hz <= 0f) "Auto" else "${hz.toInt()} Hz"
        }
        tile.updateTile()
    }
}
