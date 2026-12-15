package moe.shizuku.manager.labs.quicksettings

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import moe.shizuku.manager.labs.audiofocus.AudioFocusProfile
import moe.shizuku.manager.labs.audiofocus.MixedAudioFocusManager
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabCapabilityDetector
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.enforcedoze.EnforceDozeManager
import moe.shizuku.manager.labs.enforcedoze.EnforceDozeService
import moe.shizuku.manager.labs.freezer.FreezerRepository
import moe.shizuku.manager.labs.soundmaster.SoundMasterEngine
import moe.shizuku.manager.labs.soundmaster.SoundMasterPresets
import moe.shizuku.manager.labs.systemuituner.SystemUiTunerManager
import moe.shizuku.manager.utils.ShizukuStateMachine
import rikka.shizuku.Shizuku

abstract class BaseLabsTileService : TileService() {
    protected val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        super.onDestroy()
        tileScope.cancel()
    }

    protected fun updateTileState(state: Int, label: String? = null, subtitle: String? = null) {
        val tile = qsTile ?: return
        tile.state = state
        if (label != null) tile.label = label
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && subtitle != null) {
            tile.subtitle = subtitle
        }
        tile.updateTile()
    }

    protected fun launchAppIntent(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    protected fun openOmniShizukuHome() {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launchAppIntent(launch)
    }

    protected fun hasPrivilegedBridge(): Boolean {
        val shizukuOk = runCatching { ShizukuStateMachine.isRunning() || Shizuku.pingBinder() }.getOrDefault(false)
        val rootOk = runCatching { Shell.getShell().isRoot }.getOrDefault(false)
        return shizukuOk || rootOk
    }
}

class AppFreezerTileService : BaseLabsTileService() {
    override fun onStartListening() {
        tileScope.launch {
            val frozenCount = FreezerRepository.loadInstalledApps(this@AppFreezerTileService).count { it.isFrozen }
            updateTileState(
                state = if (frozenCount > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
                label = "App Freezer",
                subtitle = "$frozenCount frozen"
            )
        }
    }

    override fun onClick() {
        openOmniShizukuHome()
    }
}

class FreezeAllTileService : BaseLabsTileService() {
    override fun onStartListening() {
        val ready = hasPrivilegedBridge()
        updateTileState(
            state = if (ready) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE,
            label = "Freeze Group",
            subtitle = if (ready) "Tap to freeze favorites" else "Needs Shizuku/Root"
        )
    }

    override fun onClick() {
        tileScope.launch {
            val apps = FreezerRepository.loadInstalledApps(this@FreezeAllTileService)
            val targets = apps.filter { !it.isSystemApp && !it.isFrozen && it.isFavorite }
                .map { it.packageName }
            var frozen = 0
            for (pkg in targets) {
                if (FreezerRepository.freezePackage(this@FreezeAllTileService, pkg) is LabOperationResult.Success) {
                if (FreezerRepository.freezePackage(this@FreezeAllTileService, pkg) is moe.shizuku.manager.labs.common.LabOperationResult.Success) {
                    frozen++
                }
            }
            updateTileState(Tile.STATE_ACTIVE, "Freeze Group", "$frozen frozen")
        }
    }
}

class DefrostAllTileService : BaseLabsTileService() {
    override fun onStartListening() {
        val ready = hasPrivilegedBridge()
        updateTileState(
            state = if (ready) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE,
            label = "Defrost All",
            subtitle = if (ready) "Re-enable frozen" else "Needs Shizuku/Root"
        )
    }

    override fun onClick() {
        tileScope.launch {
            val (defrosted, _) = FreezerRepository.defrostAllManaged(this@DefrostAllTileService)
            updateTileState(Tile.STATE_INACTIVE, "Defrost All", "Defrosted $defrosted")
        }
    }
}

class EnforceDozeTileService : BaseLabsTileService() {
    override fun onStartListening() {
        val cfg = EnforceDozeManager.loadConfig(this)
        updateTileState(
            state = if (cfg.enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
            label = "EnforceDoze",
            subtitle = if (cfg.enabled) "Active (${cfg.screenOffDelaySeconds}s)" else "Off"
        )
    }

    override fun onClick() {
        val cfg = EnforceDozeManager.loadConfig(this)
        val next = !cfg.enabled
        EnforceDozeManager.saveConfig(this, cfg.copy(enabled = next))
        EnforceDozeService.sync(this, next)
        onStartListening()
    }
}

class SoundMasterTileService : BaseLabsTileService() {
    override fun onStartListening() {
        SoundMasterEngine.init(this)
        val cfg = SoundMasterEngine.config.value
        updateTileState(
            state = if (cfg.masterEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
            label = "SoundMaster",
            subtitle = if (cfg.masterEnabled) cfg.mode.label else "Bypassed"
        )
    }

    override fun onClick() {
        SoundMasterEngine.init(this)
        SoundMasterEngine.updateConfig(this) { it.copy(masterEnabled = !it.masterEnabled) }
        onStartListening()
    }
}

class EqualizerTileService : BaseLabsTileService() {
    private val cycleIds = listOf("flat", "bass_boost", "vocal", "rock", "custom")

    override fun onStartListening() {
        SoundMasterEngine.init(this)
        val cfg = SoundMasterEngine.config.value
        val presetName = SoundMasterPresets.ALL_PRESETS.firstOrNull { it.id == cfg.activePresetId }?.name ?: "Custom"
        updateTileState(
            state = if (cfg.masterEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
            label = "EQ Preset",
            subtitle = presetName
        )
    }

    override fun onClick() {
        SoundMasterEngine.init(this)
        val cur = SoundMasterEngine.config.value.activePresetId
        val nextIdx = (cycleIds.indexOf(cur) + 1) % cycleIds.size
        val nextPreset = SoundMasterPresets.ALL_PRESETS.firstOrNull { it.id == cycleIds[nextIdx] } ?: SoundMasterPresets.FLAT
        SoundMasterEngine.applyPreset(this, nextPreset)
        onStartListening()
    }
}

class BassBoostTileService : BaseLabsTileService() {
    override fun onStartListening() {
        SoundMasterEngine.init(this)
        val bb = SoundMasterEngine.config.value.bassBoost
        updateTileState(
            state = if (bb.enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
            label = "Bass Boost",
            subtitle = if (bb.enabled) "${bb.strengthPercent}%" else "Off"
        )
    }

    override fun onClick() {
        SoundMasterEngine.init(this)
        SoundMasterEngine.updateConfig(this) {
            it.copy(bassBoost = it.bassBoost.copy(enabled = !it.bassBoost.enabled))
        }
        onStartListening()
    }
}

class AudioFocusTileService : BaseLabsTileService() {
    private val cycleProfiles = listOf(
        AudioFocusProfile.NORMAL,
        AudioFocusProfile.GAMING,
        AudioFocusProfile.MUSIC,
        AudioFocusProfile.NAVIGATION
    )

    override fun onStartListening() {
        val state = MixedAudioFocusManager.loadStore(this)
        updateTileState(
            state = if (state.activeProfile != AudioFocusProfile.NORMAL) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
            label = "Audio Focus",
            subtitle = state.activeProfile.label
        )
    }

    override fun onClick() {
        val state = MixedAudioFocusManager.loadStore(this)
        val idx = (cycleProfiles.indexOf(state.activeProfile) + 1) % cycleProfiles.size
        MixedAudioFocusManager.applyProfile(this, cycleProfiles[idx])
        onStartListening()
    }
}

class HotspotControllerTileService : BaseLabsTileService() {
    override fun onStartListening() {
        updateTileState(
            state = Tile.STATE_INACTIVE,
            label = "Hotspot & Tether",
            subtitle = "Open Tether settings"
        )
    }

    override fun onClick() {
        val tetherIntent = Intent("android.settings.TETHER_SETTINGS")
        if (tetherIntent.resolveActivity(packageManager) != null) {
            launchAppIntent(tetherIntent)
        } else {
            launchAppIntent(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        }
    }
}

class SystemUiTunerTileService : BaseLabsTileService() {
    override fun onStartListening() {
        val canWrite = SystemUiTunerManager.hasWriteSecureSettings(this) || hasPrivilegedBridge()
        updateTileState(
            state = if (canWrite) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE,
            label = "Clean Status Bar",
            subtitle = if (canWrite) "Tap to toggle" else "Needs Shizuku"
        )
    }

    override fun onClick() {
        tileScope.launch {
            val currentBlacklist = Settings.Secure.getString(contentResolver, "icon_blacklist").orEmpty()
            val targetProfile = if (currentBlacklist.isBlank()) {
                SystemUiTunerManager.BUILT_IN_PROFILES.first { it.id == "clean_status" }
            } else {
                SystemUiTunerManager.BUILT_IN_PROFILES.first { it.id == "stock" }
            }
            SystemUiTunerManager.applyProfile(this@SystemUiTunerTileService, targetProfile)
            updateTileState(
                state = if (targetProfile.id == "clean_status") Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
                label = "Clean Status Bar",
                subtitle = targetProfile.name
            )
        }
    }
}

class DiagnosticsTileService : BaseLabsTileService() {
    override fun onStartListening() {
        updateTileState(Tile.STATE_INACTIVE, "Diagnostics", "Open OmniShizuku")
    }

    override fun onClick() {
        openOmniShizukuHome()
    }
}

class ShizukuStatusTileService : BaseLabsTileService() {
    override fun onStartListening() {
        tileScope.launch {
            val snapshot = LabCapabilityDetector.snapshot(this@ShizukuStatusTileService)
            val active = snapshot.availableModes.contains(ExecutionMode.SHIZUKU) ||
                snapshot.availableModes.contains(ExecutionMode.ROOT)
            val subtitle = when {
                snapshot.availableModes.contains(ExecutionMode.SHIZUKU) -> "Shizuku Ready"
                snapshot.availableModes.contains(ExecutionMode.ROOT) -> "Root Ready"
                else -> "Disconnected"
            }
            updateTileState(
                state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
                label = "Shizuku Status",
                subtitle = subtitle
            )
        }
    }

    override fun onClick() {
        openOmniShizukuHome()
    }
}
