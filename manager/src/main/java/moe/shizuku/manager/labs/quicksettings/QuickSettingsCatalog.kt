package moe.shizuku.manager.labs.quicksettings

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.DrawableRes
import moe.shizuku.manager.R

enum class TileCategory(val label: String) {
    FREEZER("App Freezer"),
    BATTERY("Battery & Doze"),
    AUDIO("Audio & DSP"),
    SYSTEM("System & Network"),
    SETTINGS("System Settings"),
    CUSTOM_APP("Custom Apps")
}

data class LabsTileSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val serviceClassName: String,
    val category: TileCategory,
    val privilegeNote: String,
    @DrawableRes val iconRes: Int
)

object QuickSettingsCatalog {
    val ALL_LABS_TILES: List<LabsTileSpec> = listOf(
        LabsTileSpec(
            id = "tile_app_freezer",
            title = "App Freezer",
            subtitle = "Shows frozen count & opens App Freezer",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.AppFreezerTileService",
            category = TileCategory.FREEZER,
            privilegeNote = "Shizuku / Root",
            iconRes = R.drawable.ic_tile_app_freezer
        ),
        LabsTileSpec(
            id = "tile_freeze_all",
            title = "Freeze Group",
            subtitle = "Freezes the group you choose",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.FreezeAllTileService",
            category = TileCategory.FREEZER,
            privilegeNote = "Shizuku / Root",
            iconRes = R.drawable.ic_tile_freeze_group
        ),
        LabsTileSpec(
            id = "tile_defrost_all",
            title = "Defrost All",
            subtitle = "Re-enables all frozen apps",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.DefrostAllTileService",
            category = TileCategory.FREEZER,
            privilegeNote = "Shizuku / Root",
            iconRes = R.drawable.ic_tile_defrost_all
        ),
        LabsTileSpec(
            id = "tile_defrost_group",
            title = "Defrost Group",
            subtitle = "Defrosts the group you choose",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.DefrostGroupTileService",
            category = TileCategory.FREEZER,
            privilegeNote = "Shizuku / Root",
            iconRes = R.drawable.ic_tile_defrost_all
        ),
        LabsTileSpec(
            id = "tile_running_apps",
            title = "Running Apps",
            subtitle = "Opens the running apps monitor",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.RunningAppsTileService",
            category = TileCategory.SYSTEM,
            privilegeNote = "Shizuku / Root",
            iconRes = R.drawable.ic_tile_apps
        ),
        LabsTileSpec(
            id = "tile_enforce_doze",
            title = "EnforceDoze",
            subtitle = "Toggles EnforceDoze Deep Sleep automation",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.EnforceDozeTileService",
            category = TileCategory.BATTERY,
            privilegeNote = "Shizuku / Root / WRITE_SECURE_SETTINGS",
            iconRes = R.drawable.ic_tile_enforce_doze
        ),
        LabsTileSpec(
            id = "tile_soundmaster",
            title = "SoundMaster DSP",
            subtitle = "Toggles master DSP processing",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.SoundMasterTileService",
            category = TileCategory.AUDIO,
            privilegeNote = "Standard Android",
            iconRes = R.drawable.ic_tile_soundmaster
        ),
        LabsTileSpec(
            id = "tile_equalizer",
            title = "EQ Preset Cycle",
            subtitle = "Cycles Flat → Bass Boost → Vocal → Rock",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.EqualizerTileService",
            category = TileCategory.AUDIO,
            privilegeNote = "Standard Android",
            iconRes = R.drawable.ic_tile_equalizer
        ),
        LabsTileSpec(
            id = "tile_bass_boost",
            title = "Bass Boost",
            subtitle = "Toggles Dynamic Bass Boost",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.BassBoostTileService",
            category = TileCategory.AUDIO,
            privilegeNote = "Standard Android",
            iconRes = R.drawable.ic_tile_bass_boost
        ),
        LabsTileSpec(
            id = "tile_audio_focus",
            title = "Audio Focus Mode",
            subtitle = "Cycles Multi-App / Duck / Exclusive focus",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.AudioFocusTileService",
            category = TileCategory.AUDIO,
            privilegeNote = "Standard / Shizuku (AppOps)",
            iconRes = R.drawable.ic_tile_audio_focus
        ),
        LabsTileSpec(
            id = "tile_hotspot_controller",
            title = "Hotspot & Tether",
            subtitle = "Opens Carrier Tethering Controller",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.HotspotControllerTileService",
            category = TileCategory.SYSTEM,
            privilegeNote = "Standard / Shizuku",
            iconRes = R.drawable.ic_tile_hotspot
        ),
        LabsTileSpec(
            id = "tile_systemui_tuner",
            title = "Clean Status Bar",
            subtitle = "Toggles Clean Status Bar vs Stock UI",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.SystemUiTunerTileService",
            category = TileCategory.SYSTEM,
            privilegeNote = "Shizuku / WRITE_SECURE_SETTINGS",
            iconRes = R.drawable.ic_tile_statusbar
        ),
        LabsTileSpec(
            id = "tile_diagnostics",
            title = "Labs Diagnostics",
            subtitle = "Opens OmniShizuku Diagnostics",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.DiagnosticsTileService",
            category = TileCategory.SYSTEM,
            privilegeNote = "Standard Android",
            iconRes = R.drawable.ic_tile_diagnostics
        ),
        LabsTileSpec(
            id = "tile_shizuku_status",
            title = "Shizuku Status",
            subtitle = "Live Shizuku / Root bridge indicator",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.ShizukuStatusTileService",
            category = TileCategory.SYSTEM,
            privilegeNote = "Standard Android",
            iconRes = R.drawable.ic_tile_shizuku_status
        )
    )

    val ALL_SYSTEM_SETTINGS_TILES: List<LabsTileSpec> = listOf(
        LabsTileSpec("tile_settings_wifi", "Wi-Fi Settings", "Saved & nearby networks", "moe.shizuku.manager.tile.SettingsWifiTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_wifi),
        LabsTileSpec("tile_settings_bluetooth", "Bluetooth", "Pair & manage devices", "moe.shizuku.manager.tile.SettingsBluetoothTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_bluetooth),
        LabsTileSpec("tile_settings_network", "Network & Internet", "SIMs, Wi-Fi & airplane", "moe.shizuku.manager.tile.SettingsNetworkTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_network),
        LabsTileSpec("tile_settings_data_usage", "Data Usage", "Cellular and Wi-Fi data", "moe.shizuku.manager.tile.SettingsDataUsageTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_data_usage),
        LabsTileSpec("tile_settings_vpn", "VPN", "Virtual private network", "moe.shizuku.manager.tile.SettingsVpnTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_vpn),
        LabsTileSpec("tile_settings_nfc", "NFC & Payments", "Tap & pay settings", "moe.shizuku.manager.tile.SettingsNfcTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_nfc),
        LabsTileSpec("tile_settings_connected_devices", "Connected Devices", "Bluetooth and pairing", "moe.shizuku.manager.tile.SettingsConnectedDevicesTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_devices),
        LabsTileSpec("tile_settings_cast", "Screen Cast", "Wireless display", "moe.shizuku.manager.tile.SettingsCastTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_cast),
        LabsTileSpec("tile_settings_display", "Display", "Brightness and screen", "moe.shizuku.manager.tile.SettingsDisplayTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_display),
        LabsTileSpec("tile_settings_night_light", "Night Light", "Blue light & eye comfort", "moe.shizuku.manager.tile.SettingsNightDisplayTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_night_light),
        LabsTileSpec("tile_settings_sound", "Sound & Vibration", "Volumes & ringtones", "moe.shizuku.manager.tile.SettingsSoundTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_sound),
        LabsTileSpec("tile_settings_battery", "Battery", "Usage & battery saver", "moe.shizuku.manager.tile.SettingsBatteryTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_battery),
        LabsTileSpec("tile_settings_storage", "Storage", "Free up space", "moe.shizuku.manager.tile.SettingsStorageTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_storage),
        LabsTileSpec("tile_settings_apps", "Apps", "Installed & default apps", "moe.shizuku.manager.tile.SettingsAppsTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_apps),
        LabsTileSpec("tile_settings_home_app", "Home App", "Default launcher", "moe.shizuku.manager.tile.SettingsHomeAppTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_home_app),
        LabsTileSpec("tile_settings_notifications", "Notifications", "App alerts & DND", "moe.shizuku.manager.tile.SettingsNotificationsTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_notifications),
        LabsTileSpec("tile_settings_notification_history", "Notification History", "Recent notifications", "moe.shizuku.manager.tile.SettingsNotificationHistoryTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_notification_history),
        LabsTileSpec("tile_settings_privacy", "Privacy", "Privacy and permissions", "moe.shizuku.manager.tile.SettingsPrivacyTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_privacy),
        LabsTileSpec("tile_settings_security", "Security", "Screen lock & encryption", "moe.shizuku.manager.tile.SettingsSecurityTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_security),
        LabsTileSpec("tile_settings_biometric", "Biometrics", "Fingerprint & face unlock", "moe.shizuku.manager.tile.SettingsBiometricTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_biometric),
        LabsTileSpec("tile_settings_location", "Location", "GPS & app permissions", "moe.shizuku.manager.tile.SettingsLocationTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_location),
        LabsTileSpec("tile_settings_unknown_apps", "Install Unknown Apps", "APK install permissions", "moe.shizuku.manager.tile.SettingsManageUnknownAppsTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_unknown_apps),
        LabsTileSpec("tile_settings_accessibility", "Accessibility", "Services & display aids", "moe.shizuku.manager.tile.SettingsAccessibilityTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_accessibility),
        LabsTileSpec("tile_settings_languages", "Languages", "Language and input", "moe.shizuku.manager.tile.SettingsLanguagesTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_language),
        LabsTileSpec("tile_settings_keyboard", "Keyboard & Input", "Virtual keyboards & IME", "moe.shizuku.manager.tile.SettingsInputMethodTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_keyboard),
        LabsTileSpec("tile_settings_dictionary", "Personal Dictionary", "Custom words dictionary", "moe.shizuku.manager.tile.SettingsPersonalDictionaryTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_dictionary),
        LabsTileSpec("tile_settings_date_time", "Date & Time", "Clock & time zone", "moe.shizuku.manager.tile.SettingsDateTimeTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_date_time),
        LabsTileSpec("tile_settings_developer", "Developer Options", "Debugging & system tweaks", "moe.shizuku.manager.tile.SettingsDeveloperTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_developer),
        LabsTileSpec("tile_settings_search", "Search Settings", "Search device settings", "moe.shizuku.manager.tile.SettingsSearchTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_settings_search),
        LabsTileSpec("tile_settings_about_phone", "About Phone", "Device status and software", "moe.shizuku.manager.tile.SettingsAboutPhoneTileService", TileCategory.SETTINGS, "Standard Android", R.drawable.ic_tile_about_phone)
    )

    val ALL_CUSTOM_APP_TILES: List<LabsTileSpec> = (1..4).map { slot ->
        LabsTileSpec(
            id = "tile_custom_app_$slot",
            title = "Custom App $slot",
            subtitle = "Launch any installed app from Quick Settings",
            serviceClassName = "moe.shizuku.manager.tile.CustomAppTile${slot}Service",
            category = TileCategory.CUSTOM_APP,
            privilegeNote = "Standard Android",
            iconRes = R.drawable.ic_tile_custom_app
        )
    }

    fun canRequestAddTile(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun requestAddTile(
        context: Context,
        spec: LabsTileSpec,
        onResult: (String) -> Unit
    ) {
        val icon = Icon.createWithResource(context, spec.iconRes)
        requestAddTileWithIcon(context, spec.serviceClassName, spec.title, icon, onResult)
    }

    fun requestAddTileWithIcon(
        context: Context,
        serviceClassName: String,
        title: String,
        icon: Icon,
        onResult: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult("Pull down Quick Settings, tap Edit (pencil), and drag '$title' into your active tiles.")
            return
        }
        val sbm = context.getSystemService(StatusBarManager::class.java)
        if (sbm == null) {
            onResult("StatusBarManager unavailable on this device.")
            return
        }
        val component = ComponentName(context.packageName, serviceClassName)
        sbm.requestAddTileService(
            component,
            title,
            icon,
            context.mainExecutor
        ) { resultCode ->
            val msg = when (resultCode) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "$title added to Quick Settings."
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "$title is already in Quick Settings."
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> "Tile not added (canceled)."
                else -> "Tile request completed (code $resultCode)."
            }
            onResult(msg)
        }
    }
}
