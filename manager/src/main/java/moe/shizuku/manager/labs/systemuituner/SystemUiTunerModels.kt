package moe.shizuku.manager.labs.systemuituner

import kotlinx.serialization.Serializable

enum class StatusBarIconSlot(
    val key: String,
    val label: String,
    val aliases: List<String> = emptyList()
) {
    CLOCK("clock", "Clock"),
    BATTERY("battery", "Battery Icon"),
    WIFI("wifi", "Wi-Fi"),
    MOBILE("mobile", "Mobile Signal"),
    BLUETOOTH("bluetooth", "Bluetooth"),
    ALARM("alarm_clock", "Alarm"),
    VOLUME("volume", "Volume / Vibrate"),
    DND("zen", "Do Not Disturb"),
    CAST("cast", "Cast"),
    HOTSPOT("hotspot", "Hotspot"),
    NFC("nfc", "NFC"),
    VPN("vpn", "VPN"),
    HEADSET("headset", "Headset"),
    AIRPLANE("airplane", "Airplane Mode"),
    LOCATION("location", "Location"),
    ROTATE("rotate", "Portrait / Rotation Lock"),
    VOLTE("volte", "VoLTE (HD Voice)", listOf("ims", "hd", "volte_call", "ims_volte", "hd_voice", "moto_volte")),
    VONR("vonr", "VoNR (5G Voice)", listOf("vonr_call", "5g_voice", "ims_vonr"));

    val allKeys: List<String>
        get() = listOf(key) + aliases
}

@Serializable
enum class ImmersiveModeOption(val label: String, val policyValue: String) {
    NONE("Off (Default)", "null"),
    FULL("Hide Both Bars", "immersive.full=*"),
    STATUS("Hide Status Bar", "immersive.status=*"),
    NAVIGATION("Hide Navigation Bar", "immersive.navigation=*")
}

@Serializable
data class SystemUiProfile(
    val id: String,
    val name: String,
    val description: String,
    val hiddenIcons: Set<String> = emptySet(),
    val showClockSeconds: Boolean = false,
    val showBatteryPercent: Boolean = true,
    val immersiveMode: ImmersiveModeOption = ImmersiveModeOption.NONE,
    val windowAnimationScale: Float = 1.0f,
    val transitionAnimationScale: Float = 1.0f,
    val animatorDurationScale: Float = 1.0f,
    val isBuiltIn: Boolean = false
)

@Serializable
data class SystemUiSnapshot(
    val iconBlacklist: String = "",
    val clockSeconds: Int = 0,
    val batteryPercent: Int = 0,
    val policyControl: String = "",
    val windowAnimationScale: Float = 1.0f,
    val transitionAnimationScale: Float = 1.0f,
    val animatorDurationScale: Float = 1.0f,
    val screenOffTimeoutMs: Int = 60_000,
    val fontScale: Float = 1.0f
)

@Serializable
data class SystemUiTunerStore(
    val originalSnapshot: SystemUiSnapshot? = null,
    val customProfiles: List<SystemUiProfile> = emptyList(),
    val activeProfileId: String? = null
)

data class NavigationModeInfo(
    val modeCode: Int,
    val label: String,
    val guidance: String
)
