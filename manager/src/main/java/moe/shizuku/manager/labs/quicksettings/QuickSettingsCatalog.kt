package moe.shizuku.manager.labs.quicksettings

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import moe.shizuku.manager.R

enum class TileCategory(val label: String) {
    FREEZER("App Freezer"),
    BATTERY("Battery & Doze"),
    AUDIO("Audio & DSP"),
    SYSTEM("System & Network")
}

data class LabsTileSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val serviceClassName: String,
    val category: TileCategory,
    val privilegeNote: String
)

object QuickSettingsCatalog {
    val ALL_LABS_TILES: List<LabsTileSpec> = listOf(
        LabsTileSpec(
            id = "tile_app_freezer",
            title = "App Freezer",
            subtitle = "Shows frozen count & opens App Freezer",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.AppFreezerTileService",
            category = TileCategory.FREEZER,
            privilegeNote = "Shizuku / Root"
        ),
        LabsTileSpec(
            id = "tile_freeze_all",
            title = "Freeze Group",
            subtitle = "Safely freezes user-marked non-critical apps",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.FreezeAllTileService",
            category = TileCategory.FREEZER,
            privilegeNote = "Shizuku / Root"
        ),
        LabsTileSpec(
            id = "tile_defrost_all",
            title = "Defrost All",
            subtitle = "Re-enables all frozen apps",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.DefrostAllTileService",
            category = TileCategory.FREEZER,
            privilegeNote = "Shizuku / Root"
        ),
        LabsTileSpec(
            id = "tile_enforce_doze",
            title = "EnforceDoze",
            subtitle = "Toggles EnforceDoze Deep Sleep automation",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.EnforceDozeTileService",
            category = TileCategory.BATTERY,
            privilegeNote = "Shizuku / Root / WRITE_SECURE_SETTINGS"
        ),
        LabsTileSpec(
            id = "tile_soundmaster",
            title = "SoundMaster DSP",
            subtitle = "Toggles master DSP processing",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.SoundMasterTileService",
            category = TileCategory.AUDIO,
            privilegeNote = "Standard Android"
        ),
        LabsTileSpec(
            id = "tile_equalizer",
            title = "EQ Preset Cycle",
            subtitle = "Cycles Flat → Bass Boost → Vocal → Rock",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.EqualizerTileService",
            category = TileCategory.AUDIO,
            privilegeNote = "Standard Android"
        ),
        LabsTileSpec(
            id = "tile_bass_boost",
            title = "Bass Boost",
            subtitle = "Toggles Dynamic Bass Boost",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.BassBoostTileService",
            category = TileCategory.AUDIO,
            privilegeNote = "Standard Android"
        ),
        LabsTileSpec(
            id = "tile_audio_focus",
            title = "Audio Focus Mode",
            subtitle = "Cycles Multi-App / Duck / Exclusive focus",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.AudioFocusTileService",
            category = TileCategory.AUDIO,
            privilegeNote = "Standard / Shizuku (AppOps)"
        ),
        LabsTileSpec(
            id = "tile_hotspot_controller",
            title = "Hotspot & Tether",
            subtitle = "Opens Carrier Tethering Controller",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.HotspotControllerTileService",
            category = TileCategory.SYSTEM,
            privilegeNote = "Standard / Shizuku"
        ),
        LabsTileSpec(
            id = "tile_systemui_tuner",
            title = "Clean Status Bar",
            subtitle = "Toggles Clean Status Bar vs Stock UI",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.SystemUiTunerTileService",
            category = TileCategory.SYSTEM,
            privilegeNote = "Shizuku / WRITE_SECURE_SETTINGS"
        ),
        LabsTileSpec(
            id = "tile_diagnostics",
            title = "Labs Diagnostics",
            subtitle = "Opens OmniShizuku Diagnostics",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.DiagnosticsTileService",
            category = TileCategory.SYSTEM,
            privilegeNote = "Standard Android"
        ),
        LabsTileSpec(
            id = "tile_shizuku_status",
            title = "Shizuku Status",
            subtitle = "Live Shizuku / Root bridge indicator",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.ShizukuStatusTileService",
            category = TileCategory.SYSTEM,
            privilegeNote = "Standard Android"
        )
    )

    fun canRequestAddTile(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun requestAddTile(
        context: Context,
        spec: LabsTileSpec,
        onResult: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult("Pull down Quick Settings, tap Edit (pencil), and drag '${spec.title}' into your active tiles.")
            return
        }
        val sbm = context.getSystemService(StatusBarManager::class.java)
        if (sbm == null) {
            onResult("StatusBarManager unavailable on this device.")
            return
        }
        val component = ComponentName(context.packageName, spec.serviceClassName)
        val icon = Icon.createWithResource(context, R.drawable.ic_system_icon)
        sbm.requestAddTileService(
            component,
            spec.title,
            icon,
            context.mainExecutor
        ) { resultCode ->
            val msg = when (resultCode) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "${spec.title} added to Quick Settings."
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "${spec.title} is already in Quick Settings."
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> "Tile not added (canceled)."
                else -> "Tile request completed (code $resultCode)."
            }
            onResult(msg)
        }
    }
}
