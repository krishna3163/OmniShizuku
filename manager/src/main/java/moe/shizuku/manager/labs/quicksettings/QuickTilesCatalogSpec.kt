package moe.shizuku.manager.labs.quicksettings

/**
 * Self-contained catalog and pure logic helpers for the expanded QuickTiles suite
 * inside OmniShizuku Labs.
 *
 * Strictly excludes "Credits" and "Open source libraries".
 */
enum class QuickTileGroup(val displayName: String) {
    MEDIA_CONTROL("Media Control"),
    OPEN_APPS("Open Apps"),
    OPEN_SETTINGS("Open Settings"),
    SYSTEM_UTILITIES("System Utilities"),
    MISCELLANEOUS("Miscellaneous"),
    DEVELOPMENT("Development")
}

enum class QuickTilePrivilege(val label: String) {
    STANDARD("Standard Android"),
    WRITE_SETTINGS("WRITE_SETTINGS / Shizuku"),
    WRITE_SECURE_SETTINGS("WRITE_SECURE_SETTINGS / Shizuku"),
    DND_POLICY("Notification Policy Access"),
    ACCESSIBILITY_OR_SHIZUKU("Accessibility / Shizuku"),
    SHIZUKU_OPTIONAL("Standard / Shizuku Fallback")
}

enum class KeepScreenOnConnection(val label: String) {
    ANY("Any"),
    CHARGING("Charging"),
    WIFI("Wi-Fi"),
    MOBILE_DATA("Mobile Data")
}

enum class VolumeRingMode(val label: String) {
    NORMAL("Normal"),
    VIBRATE("Vibrate"),
    SILENT("Silent")
}

data class QuickTileDefinition(
    val id: String,
    val title: String,
    val subtitle: String,
    val serviceClassName: String,
    val group: QuickTileGroup,
    val privilege: QuickTilePrivilege,
    val reusesExisting: Boolean = false
)

object QuickTilesCatalogSpec {
    const val PREFS_NAME = "omnishizuku_quicktiles_prefs"
    const val KEY_COUNTER = "qt_counter_value"
    const val KEY_KEEP_SCREEN_ON_CONNECTION = "qt_keep_screen_on_connection"
    const val KEY_PREV_WINDOW_SCALE = "qt_prev_window_scale"
    const val KEY_PREV_TRANSITION_SCALE = "qt_prev_transition_scale"
    const val KEY_PREV_ANIMATOR_SCALE = "qt_prev_animator_scale"
    const val KEY_SAVED_ROTATION = "qt_saved_rotation"

    /** Timeout presets in milliseconds: 15s, 30s, 1m, 2m, 5m, 10m, 30m. */
    val SCREEN_TIMEOUT_PRESETS_MS: List<Int> = listOf(
        15_000, 30_000, 60_000, 120_000, 300_000, 600_000, 1_800_000
    )

    /** Animation scale presets matching Android Developer Options. */
    val ANIMATION_SCALE_PRESETS: List<Float> = listOf(
        0.0f, 0.5f, 1.0f, 1.5f, 2.0f, 5.0f
    )

    val EXCLUDED_TITLES: Set<String> = setOf(
        "credits",
        "open source libraries"
    )

    val ALL_TILES: List<QuickTileDefinition> = listOf(
        // Media Control (5)
        QuickTileDefinition(
            id = "qt_media_play_pause",
            title = "Play/Pause",
            subtitle = "Toggle media playback",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.MediaPlayPauseTileService",
            group = QuickTileGroup.MEDIA_CONTROL,
            privilege = QuickTilePrivilege.SHIZUKU_OPTIONAL
        ),
        QuickTileDefinition(
            id = "qt_media_next",
            title = "Next",
            subtitle = "Skip to next track",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.MediaNextTileService",
            group = QuickTileGroup.MEDIA_CONTROL,
            privilege = QuickTilePrivilege.SHIZUKU_OPTIONAL
        ),
        QuickTileDefinition(
            id = "qt_media_previous",
            title = "Previous",
            subtitle = "Return to previous track",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.MediaPreviousTileService",
            group = QuickTileGroup.MEDIA_CONTROL,
            privilege = QuickTilePrivilege.SHIZUKU_OPTIONAL
        ),
        QuickTileDefinition(
            id = "qt_media_volume",
            title = "Media Volume",
            subtitle = "Show media volume slider",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.MediaVolumeTileService",
            group = QuickTileGroup.MEDIA_CONTROL,
            privilege = QuickTilePrivilege.STANDARD
        ),
        QuickTileDefinition(
            id = "qt_volume_panel",
            title = "Volume Panel",
            subtitle = "Open system volume panel",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.VolumePanelTileService",
            group = QuickTileGroup.MEDIA_CONTROL,
            privilege = QuickTilePrivilege.STANDARD
        ),

        // Open Apps (13 — including 5 Custom App slots)
        QuickTileDefinition(
            id = "qt_new_alarm",
            title = "New Alarm",
            subtitle = "Create a new alarm",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.NewAlarmTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD
        ),
        QuickTileDefinition(
            id = "qt_new_timer",
            title = "New Timer",
            subtitle = "Start a new timer",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.NewTimerTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD
        ),
        QuickTileDefinition(
            id = "qt_new_event",
            title = "New Event",
            subtitle = "Add a calendar event",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.NewEventTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD
        ),
        QuickTileDefinition(
            id = "qt_make_call",
            title = "Make Call",
            subtitle = "Open phone dialer",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.MakeCallTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD
        ),
        QuickTileDefinition(
            id = "qt_take_photo",
            title = "Take Photo",
            subtitle = "Launch camera in photo mode",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.TakePhotoTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD
        ),
        QuickTileDefinition(
            id = "qt_record_video",
            title = "Record Video",
            subtitle = "Launch camera in video mode",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.RecordVideoTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD
        ),
        QuickTileDefinition(
            id = "qt_calculator",
            title = "Calculator",
            subtitle = "Open calculator app",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.CalculatorTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD
        ),
        QuickTileDefinition(
            id = "qt_file_manager",
            title = "File Manager",
            subtitle = "Open device files",
            serviceClassName = "moe.shizuku.manager.labs.quicksettings.FileManagerTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD
        ),
        QuickTileDefinition(
            id = "qt_custom_app_1",
            title = "Custom App 1",
            subtitle = "Launch configured app slot 1",
            serviceClassName = "moe.shizuku.manager.tile.CustomAppTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD,
            reusesExisting = true
        ),
        QuickTileDefinition(
            id = "qt_custom_app_2",
            title = "Custom App 2",
            subtitle = "Launch configured app slot 2",
            serviceClassName = "moe.shizuku.manager.tile.CustomAppTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD,
            reusesExisting = true
        ),
        QuickTileDefinition(
            id = "qt_custom_app_3",
            title = "Custom App 3",
            subtitle = "Launch configured app slot 3",
            serviceClassName = "moe.shizuku.manager.tile.CustomAppTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD,
            reusesExisting = true
        ),
        QuickTileDefinition(
            id = "qt_custom_app_4",
            title = "Custom App 4",
            subtitle = "Launch configured app slot 4",
            serviceClassName = "moe.shizuku.manager.tile.CustomAppTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD,
            reusesExisting = true
        ),
        QuickTileDefinition(
            id = "qt_custom_app_5",
            title = "Custom App 5",
            subtitle = "Launch configured app slot 5",
            serviceClassName = "moe.shizuku.manager.tile.CustomAppTileService",
            group = QuickTileGroup.OPEN_APPS,
            privilege = QuickTilePrivilege.STANDARD,
            reusesExisting = true
        ),

        // Open Settings (12 — reusing existing Settings*TileService classes)
        QuickTileDefinition("qt_settings_search", "Search Settings", "Search system settings", "moe.shizuku.manager.tile.SettingsSearchTileService", QuickTileGroup.OPEN_SETTINGS, QuickTilePrivilege.STANDARD, reusesExisting = true),
        QuickTileDefinition("qt_settings_languages", "Languages", "System language preferences", "moe.shizuku.manager.tile.SettingsLanguagesTileService", QuickTileGroup.OPEN_SETTINGS, QuickTilePrivilege.STANDARD, reusesExisting = true),
        QuickTileDefinition("qt_settings_personal_dictionary", "Personal Dictionary", "Keyboard dictionary", "moe.shizuku.manager.tile.SettingsPersonalDictionaryTileService", QuickTileGroup.OPEN_SETTINGS, QuickTilePrivilege.STANDARD, reusesExisting = true),
        QuickTileDefinition("qt_settings_privacy", "Privacy", "Privacy controls", "moe.shizuku.manager.tile.SettingsPrivacyTileService", QuickTileGroup.OPEN_SETTINGS, QuickTilePrivilege.STANDARD, reusesExisting = true),
        QuickTileDefinition("qt_settings_display", "Display", "Brightness and display", "moe.shizuku.manager.tile.SettingsDisplayTileService", QuickTileGroup.OPEN_SETTINGS, QuickTilePrivilege.STANDARD, reusesExisting = true),
        QuickTileDefinition("qt_settings_home_app", "Home App", "Default launcher", "moe.shizuku.manager.tile.SettingsHomeAppTileService", QuickTileGroup.OPEN_SETTINGS, QuickTilePrivilege.STANDARD, reusesExisting = true),
        QuickTileDefinition("qt_settings_notification_history", "Notification History", "Recent notifications", "moe.shizuku.manager.tile.SettingsNotificationHistoryTileService", QuickTileGroup.OPEN_SETTINGS, QuickTilePrivilege.STANDARD, reusesExisting = true),
        QuickTileDefinition("qt_settings_vpn", "VPN", "VPN configurations", "moe.shizuku.manager.tile.SettingsVpnTileService", QuickTileGroup.OPEN_SETTINGS, QuickTilePrivilege.STANDARD, reusesExisting = true),
        QuickTileDefinition("qt_settings_data_usage", "Data Usage", "Mobile & Wi-Fi data usage", "moe.shizuku.manager.tile.SettingsDataUsageTileService", QuickTileGroup.OPEN_SETTINGS, QuickTilePrivilege.STANDARD, reusesExisting = true),
        QuickTileDefinition("qt_settings_cast", "Screen Cast", "Wireless display casting", "moe.shizuku.manager.tile.SettingsCastTileService", QuickTileGroup.OPEN_SETTINGS, QuickTilePrivilege.STANDARD, reusesExisting = true),
        QuickTileDefinition("qt_settings_connected_devices", "Connected Devices", "Bluetooth & pairing", "moe.shizuku.manager.tile.SettingsConnectedDevicesTileService", QuickTileGroup.OPEN_SETTINGS, QuickTilePrivilege.STANDARD, reusesExisting = true),
        QuickTileDefinition("qt_settings_about_phone", "About Phone", "Device info & build", "moe.shizuku.manager.tile.SettingsAboutPhoneTileService", QuickTileGroup.OPEN_SETTINGS, QuickTilePrivilege.STANDARD, reusesExisting = true),

        // System Utilities (16)
        QuickTileDefinition("qt_screen_timeout", "Screen Timeout", "Cycle screen sleep timeout", "moe.shizuku.manager.labs.quicksettings.ScreenTimeoutTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.WRITE_SETTINGS),
        QuickTileDefinition("qt_keep_screen_on", "Keep Screen On", "Caffeinate / wake lock toggle", "moe.shizuku.manager.tile.CaffeinateTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.STANDARD, reusesExisting = true),
        QuickTileDefinition("qt_keep_screen_on_connection", "On which Connection", "Cycle Keep Screen On condition", "moe.shizuku.manager.labs.quicksettings.KeepScreenOnConnectionTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.STANDARD),
        QuickTileDefinition("qt_switch_volume_modes", "Switch Volume Modes", "Cycle Normal / Vibrate / Silent", "moe.shizuku.manager.labs.quicksettings.SwitchVolumeModesTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.DND_POLICY),
        QuickTileDefinition("qt_loud_silence", "Switch between Loud and Silence", "Toggle Loud and Silent modes", "moe.shizuku.manager.labs.quicksettings.LoudSilenceTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.DND_POLICY),
        QuickTileDefinition("qt_adjust_brightness", "Adjust Brightness", "Cycle screen brightness", "moe.shizuku.manager.labs.quicksettings.AdjustBrightnessTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.WRITE_SETTINGS),
        QuickTileDefinition("qt_adaptive_brightness", "Adaptive Brightness", "Toggle auto brightness", "moe.shizuku.manager.labs.quicksettings.AdaptiveBrightnessTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.WRITE_SETTINGS),
        QuickTileDefinition("qt_screenshot", "Screenshot", "Capture screen via Shizuku", "moe.shizuku.manager.labs.quicksettings.ScreenshotTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.ACCESSIBILITY_OR_SHIZUKU),
        QuickTileDefinition("qt_force_rotation", "Force Rotation", "Cycle fixed screen orientation", "moe.shizuku.manager.labs.quicksettings.ForceRotationTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.WRITE_SETTINGS),
        QuickTileDefinition("qt_fix_rotation", "Fix Rotation", "Lock/unlock auto-rotate", "moe.shizuku.manager.labs.quicksettings.FixRotationTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.WRITE_SETTINGS),
        QuickTileDefinition("qt_lock_screen", "Lock Screen", "Turn off & lock screen", "moe.shizuku.manager.labs.quicksettings.LockScreenTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.ACCESSIBILITY_OR_SHIZUKU),
        QuickTileDefinition("qt_split_screen", "Split Screen", "Open split-screen notice/action", "moe.shizuku.manager.labs.quicksettings.SplitScreenTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.ACCESSIBILITY_OR_SHIZUKU),
        QuickTileDefinition("qt_vibrate_on_calls", "Vibrate On Calls", "Toggle vibrate when ringing", "moe.shizuku.manager.labs.quicksettings.VibrateOnCallsTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.WRITE_SETTINGS),
        QuickTileDefinition("qt_power_menu", "Power Menu", "Open system power menu", "moe.shizuku.manager.labs.quicksettings.PowerMenuTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.ACCESSIBILITY_OR_SHIZUKU),
        QuickTileDefinition("qt_battery_level", "Battery Level", "Show live battery percentage", "moe.shizuku.manager.labs.quicksettings.BatteryLevelTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.STANDARD),
        QuickTileDefinition("qt_heads_up", "Heads-up", "Toggle heads-up notifications", "moe.shizuku.manager.labs.quicksettings.HeadsUpTileService", QuickTileGroup.SYSTEM_UTILITIES, QuickTilePrivilege.WRITE_SECURE_SETTINGS),

        // Miscellaneous (2)
        QuickTileDefinition("qt_counter", "Counter", "Tap to increment counter", "moe.shizuku.manager.labs.quicksettings.CounterTileService", QuickTileGroup.MISCELLANEOUS, QuickTilePrivilege.STANDARD),
        QuickTileDefinition("qt_reset_counter", "Reset Counter", "Reset counter back to 0", "moe.shizuku.manager.labs.quicksettings.ResetCounterTileService", QuickTileGroup.MISCELLANEOUS, QuickTilePrivilege.STANDARD),

        // Development (7)
        QuickTileDefinition("qt_usb_debugging", "USB Debugging", "Toggle ADB USB debugging", "moe.shizuku.manager.quicktiles.UsbDebuggingTileService", QuickTileGroup.DEVELOPMENT, QuickTilePrivilege.WRITE_SECURE_SETTINGS, reusesExisting = true),
        QuickTileDefinition("qt_wireless_debugging", "Wireless USB Debugging", "Toggle ADB over Wi-Fi", "moe.shizuku.manager.tile.WirelessAdbTile", QuickTileGroup.DEVELOPMENT, QuickTilePrivilege.WRITE_SECURE_SETTINGS, reusesExisting = true),
        QuickTileDefinition("qt_demo_mode", "Demo Mode", "Toggle SystemUI demo mode", "moe.shizuku.manager.labs.quicksettings.DemoModeTileService", QuickTileGroup.DEVELOPMENT, QuickTilePrivilege.WRITE_SECURE_SETTINGS),
        QuickTileDefinition("qt_developer_options", "Developer Options", "Open Developer Options", "moe.shizuku.manager.labs.quicksettings.DeveloperOptionsTileService", QuickTileGroup.DEVELOPMENT, QuickTilePrivilege.STANDARD),
        QuickTileDefinition("qt_animator_duration_scale", "Animator Duration Scale", "Cycle animator duration scale", "moe.shizuku.manager.labs.quicksettings.AnimatorDurationScaleTileService", QuickTileGroup.DEVELOPMENT, QuickTilePrivilege.WRITE_SECURE_SETTINGS),
        QuickTileDefinition("qt_disable_all_animations", "Disable All Animations", "Toggle all 3 animation scales", "moe.shizuku.manager.labs.quicksettings.DisableAllAnimationsTileService", QuickTileGroup.DEVELOPMENT, QuickTilePrivilege.WRITE_SECURE_SETTINGS),
        QuickTileDefinition("qt_always_finish_activities", "Always Finish Activities", "Toggle don't keep activities", "moe.shizuku.manager.labs.quicksettings.AlwaysFinishActivitiesTileService", QuickTileGroup.DEVELOPMENT, QuickTilePrivilege.WRITE_SECURE_SETTINGS)
    )

    fun nextScreenTimeoutMs(currentMs: Int): Int {
        val idx = SCREEN_TIMEOUT_PRESETS_MS.indexOfFirst { it > currentMs }
        return if (idx >= 0) SCREEN_TIMEOUT_PRESETS_MS[idx] else SCREEN_TIMEOUT_PRESETS_MS.first()
    }

    fun formatTimeoutLabel(ms: Int): String = when {
        ms < 60_000 -> "${ms / 1000}s"
        else -> "${ms / 60_000}m"
    }

    fun nextAnimationScale(current: Float): Float {
        val idx = ANIMATION_SCALE_PRESETS.indexOfFirst { it > current + 0.01f }
        return if (idx >= 0) ANIMATION_SCALE_PRESETS[idx] else ANIMATION_SCALE_PRESETS.first()
    }

    fun formatScaleLabel(scale: Float): String {
        return if (scale % 1.0f == 0f) "${scale.toInt()}x" else "${scale}x"
    }

    fun nextVolumeMode(current: VolumeRingMode): VolumeRingMode = when (current) {
        VolumeRingMode.NORMAL -> VolumeRingMode.VIBRATE
        VolumeRingMode.VIBRATE -> VolumeRingMode.SILENT
        VolumeRingMode.SILENT -> VolumeRingMode.NORMAL
    }

    fun nextConnection(current: KeepScreenOnConnection): KeepScreenOnConnection {
        val values = KeepScreenOnConnection.entries
        return values[(current.ordinal + 1) % values.size]
    }
}
