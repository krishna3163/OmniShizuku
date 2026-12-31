package moe.shizuku.manager.labs.quicksettings

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.DrawableRes
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import moe.shizuku.manager.R
import moe.shizuku.manager.labs.audiofocus.AudioFocusProfile
import moe.shizuku.manager.labs.audiofocus.MixedAudioFocusManager
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabCapabilityDetector
import moe.shizuku.manager.labs.enforcedoze.EnforceDozeManager
import moe.shizuku.manager.labs.enforcedoze.EnforceDozeService
import moe.shizuku.manager.labs.freezer.FreezerRepository
import moe.shizuku.manager.labs.soundmaster.SoundMasterEngine
import moe.shizuku.manager.labs.soundmaster.SoundMasterMode
import moe.shizuku.manager.labs.soundmaster.SoundMasterPresets
import moe.shizuku.manager.labs.systemuituner.SystemUiTunerManager
import moe.shizuku.manager.tile.SettingsTileUtils
import moe.shizuku.manager.utils.ShizukuStateMachine
import rikka.shizuku.Shizuku

abstract class BaseLabsTileService : TileService() {
    protected val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        super.onDestroy()
        tileScope.cancel()
    }

    protected fun updateTileState(
        state: Int,
        label: String? = null,
        subtitle: String? = null,
        @DrawableRes iconRes: Int? = null
    ) {
        val tile = qsTile ?: return
        tile.state = state
        if (label != null) tile.label = label
        if (iconRes != null) {
            tile.icon = Icon.createWithResource(this, iconRes)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && subtitle != null) {
            tile.subtitle = subtitle
        }
        tile.updateTile()
    }

    protected fun launchAppIntent(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val requestCode = (intent.action?.hashCode() ?: 0) xor (intent.component?.hashCode() ?: 0)
            val pi = PendingIntent.getActivity(
                this,
                requestCode,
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

    protected fun openLabsScreen(detail: String) = whenUnlocked {
        launchAppIntent(labsScreenIntent(this, detail))
    }

    protected fun openFreezerAction(action: String) = whenUnlocked {
        launchAppIntent(Intent(this, FreezerTileActionActivity::class.java).setAction(action))
    }

    private fun whenUnlocked(block: () -> Unit) {
        if (isLocked) unlockAndRun { block() } else block()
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
                subtitle = "$frozenCount frozen",
                iconRes = R.drawable.ic_tile_app_freezer
            )
        }
    }

    override fun onClick() {
        openLabsScreen("FREEZER")
    }
}

/*
 * The freezer tiles below are never marked unavailable: when a tile starts the app process, the
 * Shizuku binder has not arrived yet, and an unavailable tile cannot be tapped. The work runs in
 * FreezerTileActionActivity, because this service is destroyed when the panel closes.
 */
class FreezeAllTileService : BaseLabsTileService() {
    override fun onStartListening() {
        val groups = FreezerRepository.loadState(this).customGroups
        updateTileState(
            state = Tile.STATE_INACTIVE,
            label = "Freeze Group",
            subtitle = groups.singleOrNull()?.name ?: "Choose group",
            iconRes = R.drawable.ic_tile_freeze_group
        )
    }

    override fun onClick() {
        openFreezerAction(FreezerTileActionActivity.ACTION_FREEZE_GROUP)
    }
}

class DefrostGroupTileService : BaseLabsTileService() {
    override fun onStartListening() {
        val groups = FreezerRepository.loadState(this).customGroups
        updateTileState(
            state = Tile.STATE_INACTIVE,
            label = "Defrost Group",
            subtitle = groups.singleOrNull()?.name ?: "Choose group",
            iconRes = R.drawable.ic_tile_defrost_all
        )
    }

    override fun onClick() {
        openFreezerAction(FreezerTileActionActivity.ACTION_DEFROST_GROUP)
    }
}

class DefrostAllTileService : BaseLabsTileService() {
    override fun onStartListening() {
        val frozen = FreezerRepository.loadState(this).managedFrozenPackages.size
        updateTileState(
            state = if (frozen > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
            label = "Defrost All",
            subtitle = "$frozen frozen",
            iconRes = R.drawable.ic_tile_defrost_all
        )
    }

    override fun onClick() {
        openFreezerAction(FreezerTileActionActivity.ACTION_DEFROST_ALL)
    }
}

class RunningAppsTileService : BaseLabsTileService() {
    override fun onStartListening() {
        updateTileState(
            state = Tile.STATE_INACTIVE,
            label = "Running Apps",
            iconRes = R.drawable.ic_tile_apps
        )
    }

    override fun onClick() {
        openLabsScreen("ACTIVE_APP_MONITOR")
    }
}

class EnforceDozeTileService : BaseLabsTileService() {
    override fun onStartListening() {
        val cfg = EnforceDozeManager.loadConfig(this)
        updateTileState(
            state = if (cfg.enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
            label = "EnforceDoze",
            subtitle = if (cfg.enabled) "Active (${cfg.screenOffDelaySeconds}s)" else "Off",
            iconRes = R.drawable.ic_tile_enforce_doze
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
            subtitle = if (cfg.masterEnabled) cfg.mode.label else "Bypassed",
            iconRes = R.drawable.ic_tile_soundmaster
        )
    }

    override fun onClick() {
        SoundMasterEngine.init(this)
        SoundMasterEngine.updateConfig(this) {
            val nextEnabled = !it.masterEnabled
            it.copy(
                masterEnabled = nextEnabled,
                mode = if (nextEnabled) SoundMasterMode.SYSTEM_AUDIO else it.mode
            )
        }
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
            subtitle = presetName,
            iconRes = R.drawable.ic_tile_equalizer
        )
    }

    override fun onClick() {
        SoundMasterEngine.init(this)
        val cur = SoundMasterEngine.config.value.activePresetId
        val nextIdx = (cycleIds.indexOf(cur) + 1) % cycleIds.size
        val nextPreset = SoundMasterPresets.ALL_PRESETS.firstOrNull { it.id == cycleIds[nextIdx] } ?: SoundMasterPresets.FLAT
        if (SoundMasterEngine.config.value.mode != SoundMasterMode.SYSTEM_AUDIO) {
            SoundMasterEngine.updateConfig(this) { it.copy(mode = SoundMasterMode.SYSTEM_AUDIO) }
        }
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
            subtitle = if (bb.enabled) "${bb.strengthPercent}%" else "Off",
            iconRes = R.drawable.ic_tile_bass_boost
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
            subtitle = state.activeProfile.label,
            iconRes = R.drawable.ic_tile_audio_focus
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
            subtitle = "Open Tether settings",
            iconRes = R.drawable.ic_tile_hotspot
        )
    }

    override fun onClick() {
        SettingsTileUtils.open(
            this,
            { Intent("android.settings.TETHER_SETTINGS") },
            { Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings") },
            { Intent(Settings.ACTION_WIRELESS_SETTINGS) }
        )
    }
}

class SystemUiTunerTileService : BaseLabsTileService() {
    override fun onStartListening() {
        val canWrite = SystemUiTunerManager.hasWriteSecureSettings(this) || hasPrivilegedBridge()
        val currentBlacklist = runCatching {
            Settings.Secure.getString(contentResolver, "icon_blacklist").orEmpty()
        }.getOrDefault("")
        updateTileState(
            state = when {
                !canWrite -> Tile.STATE_UNAVAILABLE
                currentBlacklist.isNotBlank() -> Tile.STATE_ACTIVE
                else -> Tile.STATE_INACTIVE
            },
            label = "Clean Status Bar",
            subtitle = when {
                !canWrite -> "Needs Shizuku"
                currentBlacklist.isNotBlank() -> "Clean Active"
                else -> "Stock"
            },
            iconRes = R.drawable.ic_tile_statusbar
        )
    }

    override fun onClick() {
        tileScope.launch {
            val currentBlacklist = Settings.Secure.getString(contentResolver, "icon_blacklist").orEmpty()
            val targetProfile = if (currentBlacklist.isBlank()) {
                SystemUiTunerManager.BUILT_IN_PROFILES.firstOrNull { it.id == "clean_statusbar" }
                    ?: SystemUiTunerManager.BUILT_IN_PROFILES.first()
            } else {
                SystemUiTunerManager.BUILT_IN_PROFILES.firstOrNull { it.id == "stock" }
                    ?: SystemUiTunerManager.BUILT_IN_PROFILES.first()
            }
            SystemUiTunerManager.applyProfile(this@SystemUiTunerTileService, targetProfile)
            updateTileState(
                state = if (targetProfile.id == "clean_statusbar") Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
                label = "Clean Status Bar",
                subtitle = targetProfile.name,
                iconRes = R.drawable.ic_tile_statusbar
            )
        }
    }
}

class DiagnosticsTileService : BaseLabsTileService() {
    override fun onStartListening() {
        updateTileState(
            state = Tile.STATE_INACTIVE,
            label = "Diagnostics",
            subtitle = "Open OmniShizuku",
            iconRes = R.drawable.ic_tile_diagnostics
        )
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
                subtitle = subtitle,
                iconRes = R.drawable.ic_tile_shizuku_status
            )
        }
    }

    override fun onClick() {
        openOmniShizukuHome()
    }
}
