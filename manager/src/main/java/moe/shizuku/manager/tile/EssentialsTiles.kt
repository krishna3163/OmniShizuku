package moe.shizuku.manager.tile

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import moe.shizuku.manager.agy.AgyCliEngine
import moe.shizuku.manager.essentials.ShutUpController
import moe.shizuku.manager.essentials.ShutUpEngine
import moe.shizuku.manager.essentials.service.EssentialsAccessibilityService
import rikka.shizuku.Shizuku

private object TileShellHelper {
    fun runShizukuAsync(cmd: String, onDone: () -> Unit = {}) {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return
        Thread {
            runCatching { AgyCliEngine.executePrivilegedShell(cmd) }
            onDone()
        }.apply { isDaemon = true }.start()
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
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val prefs = applicationContext.getSharedPreferences("essentials_edge_lighting", Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean("lighting_enabled", false)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Edge Lighting"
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
        val ok = runCatching { am.ringerMode = next }.isSuccess
        if (!ok) {
            val modeName = when (next) {
                AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
                AudioManager.RINGER_MODE_SILENT -> "SILENT"
                else -> "NORMAL"
            }
            TileShellHelper.runShizukuAsync("cmd audio set-ringer-mode $modeName") { syncTile() }
        }
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val am = getSystemService(AudioManager::class.java) ?: return
        val (label, active) = when (am.ringerMode) {
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate" to true
            AudioManager.RINGER_MODE_SILENT -> "Silent" to true
            else -> "Ring" to false
        }
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Sound Mode"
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
            TileShellHelper.runShizukuAsync("settings put global stay_on_while_plugged_in $nextVal") { syncTile() }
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
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        EssentialsAccessibilityService.lockScreenNow()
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
        // Switching the rules off has to put the volume back now, not at the next app change.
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
            Settings.System.putFloat(contentResolver, "peak_refresh_rate", next)
        }.getOrDefault(false)
        if (!ok) {
            val arg = if (next <= 0f) "0" else next.toInt().toString()
            TileShellHelper.runShizukuAsync("settings put system peak_refresh_rate $arg") { syncTile() }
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (hz <= 0f) "Auto" else "${hz.toInt()} Hz"
        }
        tile.updateTile()
    }
}
