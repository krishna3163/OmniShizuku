package moe.shizuku.manager.labs.systemuituner

/**
 * Models and pure-logic schemas for the expanded SystemUI Tuner Suite
 * (Level 1 Essential, Level 2 Advanced, and capability-gated Level 3 Experimental).
 *
 * Kept additive to existing SystemUiTunerModels.kt so no existing profile store is broken.
 */
enum class SuiteStatusBarIconSlot(val key: String, val label: String) {
    WIFI("wifi", "Wi-Fi"),
    MOBILE("mobile", "Mobile Data"),
    BLUETOOTH("bluetooth", "Bluetooth"),
    ALARM("alarm_clock", "Alarm"),
    VPN("vpn", "VPN"),
    DND("zen", "Do Not Disturb"),
    HEADSET("headset", "Headphones"),
    NFC("nfc", "NFC"),
    AIRPLANE("airplane", "Airplane Mode"),
    VOLUME("volume", "Volume / Mute"),
    ROTATE("rotate", "Portrait / Rotation Lock"),
    VOLTE("volte", "VoLTE (HD Voice)"),
    VONR("vonr", "VoNR (5G Voice)"),
    HOTSPOT("hotspot", "Hotspot"),
    CAST("cast", "Screen Cast"),
    WORK_PROFILE("managed_profile", "Work Profile"),
    ETHERNET("ethernet", "Ethernet"),
    CLOCK("clock", "Clock")
}

data class StatusBarPreset(
    val id: String,
    val name: String,
    val description: String,
    val hiddenSlots: Set<String>,
    val showSeconds: Boolean = false,
    val showBatteryPercent: Boolean = true
)

enum class AnimationPreset(val label: String, val scale: Float) {
    DISABLED("Disabled", 0.0f),
    FAST("Fast", 0.5f),
    NORMAL("Normal", 1.0f),
    SMOOTH("Smooth", 1.5f),
    SLOW("Slow", 2.0f)
}

enum class SettingsTable(val cliName: String, val label: String) {
    SYSTEM("system", "System"),
    SECURE("secure", "Secure"),
    GLOBAL("global", "Global")
}

enum class SupportStatus(val label: String) {
    SUPPORTED("Supported"),
    SUPPORTED_WITH_SHIZUKU("Supported with Shizuku"),
    PARTIALLY_SUPPORTED("Partially Supported"),
    EXPERIMENTAL("Experimental"),
    UNSUPPORTED("Unsupported")
}

data class DemoModeConfig(
    val clockHhmm: String = "1200",
    val batteryLevel: Int = 100,
    val plugged: Boolean = false,
    val wifiLevel: Int = 4,
    val mobileLevel: Int = 4,
    val mobileDataType: String = "lte",
    val hideNotifications: Boolean = true,
    val showAirplane: Boolean = false
) {
    fun buildCommands(): List<String> {
        val safeClock = clockHhmm.filter { it.isDigit() }.padStart(4, '0').take(4)
        val safeBattery = batteryLevel.coerceIn(0, 100)
        val safeWifi = wifiLevel.coerceIn(0, 4)
        val safeMobile = mobileLevel.coerceIn(0, 4)
        val cmds = mutableListOf(
            "am broadcast -a com.android.systemui.demo -e command enter",
            "am broadcast -a com.android.systemui.demo -e command clock -e hhmm $safeClock",
            "am broadcast -a com.android.systemui.demo -e command battery -e level $safeBattery -e plugged $plugged",
            "am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level $safeWifi",
            "am broadcast -a com.android.systemui.demo -e command network -e mobile show -e datatype $mobileDataType -e level $safeMobile",
            "am broadcast -a com.android.systemui.demo -e command network -e airplane ${if (showAirplane) "show" else "hide"}",
            "am broadcast -a com.android.systemui.demo -e command notifications -e visible ${!hideNotifications}"
        )
        return cmds
    }

    companion object {
        const val EXIT_COMMAND = "am broadcast -a com.android.systemui.demo -e command exit"
    }
}

data class SettingChangeEntry(
    val table: SettingsTable,
    val key: String,
    val previousValue: String?,
    val newValue: String,
    val timestampMs: Long
)

data class QsLayoutBackup(
    val id: String,
    val name: String,
    val tiles: List<String>,
    val createdAtMs: Long
)

data class AppImmersiveRule(
    val packageName: String,
    val hideStatusBar: Boolean,
    val hideNavigationBar: Boolean
) {
    fun toPolicyFragment(): String? = when {
        hideStatusBar && hideNavigationBar -> "immersive.full=$packageName"
        hideStatusBar -> "immersive.status=$packageName"
        hideNavigationBar -> "immersive.navigation=$packageName"
        else -> null
    }
}

data class SystemUiDiagnosticsReport(
    val androidVersion: String,
    val apiLevel: Int,
    val manufacturer: String,
    val model: String,
    val systemUiInstalled: Boolean,
    val hasWriteSecureSettings: Boolean,
    val hasDumpPermission: Boolean,
    val hasWriteSettings: Boolean,
    val shizukuRunning: Boolean,
    val shizukuPermissionGranted: Boolean,
    val rootBinaryPresent: Boolean
)

data class ExperimentalTweakSpec(
    val id: String,
    val title: String,
    val description: String,
    val settingKey: String,
    val table: SettingsTable,
    val status: SupportStatus,
    val note: String
)

object SystemUiTunerPresets {
    val STATUS_BAR_PRESETS: List<StatusBarPreset> = listOf(
        StatusBarPreset(
            id = "default",
            name = "Default",
            description = "Show all standard status bar icons.",
            hiddenSlots = emptySet(),
            showSeconds = false,
            showBatteryPercent = true
        ),
        StatusBarPreset(
            id = "minimal",
            name = "Minimal",
            description = "Hide VPN, alarm, NFC, volume, rotate, and cast icons.",
            hiddenSlots = setOf("vpn", "alarm_clock", "nfc", "volume", "rotate", "cast"),
            showSeconds = false,
            showBatteryPercent = true
        ),
        StatusBarPreset(
            id = "clean_screenshot",
            name = "Clean Screenshot",
            description = "Hide noisy secondary icons for crisp screenshots.",
            hiddenSlots = setOf("vpn", "alarm_clock", "nfc", "volume", "rotate", "cast", "headset", "bluetooth"),
            showSeconds = false,
            showBatteryPercent = true
        ),
        StatusBarPreset(
            id = "battery_focus",
            name = "Battery Focus",
            description = "Show seconds & battery percentage with minimal clutter.",
            hiddenSlots = setOf("nfc", "cast", "volume", "rotate"),
            showSeconds = true,
            showBatteryPercent = true
        )
    )

    /** Keys that warrant an explicit confirmation dialog before editing in the Settings Editor. */
    val DANGEROUS_KEYS: Set<String> = setOf(
        "adb_enabled",
        "adb_wifi_enabled",
        "development_settings_enabled",
        "device_provisioned",
        "user_setup_complete",
        "android_id",
        "airplane_mode_on",
        "policy_control",
        "accessibility_enabled",
        "enabled_accessibility_services",
        "default_input_method",
        "install_non_market_apps",
        "lockscreen.disabled"
    )

    val EXPERIMENTAL_TWEAKS: List<ExperimentalTweakSpec> = listOf(
        ExperimentalTweakSpec(
            id = "nav_mode_inspect",
            title = "Navigation Mode",
            description = "Inspect active navigation mode (0=3-button, 1=2-button, 2=gesture).",
            settingKey = "navigation_mode",
            table = SettingsTable.SECURE,
            status = SupportStatus.PARTIALLY_SUPPORTED,
            note = "OEM launchers may override or lock navigation mode switching."
        ),
        ExperimentalTweakSpec(
            id = "doze_enabled",
            title = "Ambient Display (Doze)",
            description = "Toggle system ambient display setting.",
            settingKey = "doze_enabled",
            table = SettingsTable.SECURE,
            status = SupportStatus.EXPERIMENTAL,
            note = "OEM Always-On Display implementations vary widely."
        ),
        ExperimentalTweakSpec(
            id = "doze_pickup",
            title = "Pick-up to Wake",
            description = "Toggle lift/pick-up ambient pulse.",
            settingKey = "doze_pulse_on_pick_up",
            table = SettingsTable.SECURE,
            status = SupportStatus.EXPERIMENTAL,
            note = "Requires hardware sensor support and compatible SystemUI."
        ),
        ExperimentalTweakSpec(
            id = "lock_charging_info",
            title = "Lock Screen Charging Info",
            description = "Show charging info on lock screen where supported.",
            settingKey = "charging_info_always_on_lock_screen",
            table = SettingsTable.SYSTEM,
            status = SupportStatus.UNSUPPORTED,
            note = "Not honored on most Android 13+ OEM skins without vendor APIs."
        )
    )
}
