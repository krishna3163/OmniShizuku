package moe.shizuku.manager.ui.screen

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import moe.shizuku.manager.ui.Detail

/**
 * Central Labs category architecture: 9 functional categories based on what users want to do.
 */
enum class LabCategory(
    val title: String,
    val description: String
) {
    APP_MANAGEMENT(
        title = "App Management",
        description = "Manage installed apps and their behavior."
    ),
    DEVICE_POWER(
        title = "Device & Power",
        description = "Battery, performance and hardware controls."
    ),
    NETWORK_CONNECTIVITY(
        title = "Network & Connectivity",
        description = "Internet, DNS, Wi-Fi and connectivity management."
    ),
    AUDIO_MEDIA(
        title = "Audio & Media",
        description = "Audio processing and media experiences."
    ),
    DISPLAY_PERSONALIZATION(
        title = "Display & Personalization",
        description = "Customize the Android visual experience."
    ),
    PRIVACY_SECURITY(
        title = "Privacy & Security",
        description = "Protect device access and manage permissions."
    ),
    AUTOMATION(
        title = "Automation & Smart Controls",
        description = "Automate device behavior and shortcuts."
    ),
    DEVELOPER_DIAGNOSTICS(
        title = "Developer & Diagnostics",
        description = "Inspect, debug and troubleshoot Android."
    ),
    PLUGINS_EXTENSIONS(
        title = "Plugins & Extensions",
        description = "Extend OmniShizuku with additional modules."
    )
}

/**
 * Central metadata model for any Labs tool or plugin.
 */
data class LabTool(
    val id: String,
    val title: String,
    val description: String,
    val category: LabCategory,
    val tags: List<String>,
    val isBeta: Boolean,
    val isInstalled: Boolean,
    val isCompatible: Boolean
)

enum class LabStatusFilter(val label: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    INSTALLED("Installed"),
    AVAILABLE("Available"),
    BETA("Beta"),
    COMPATIBLE("Compatible")
}

enum class LabSortOption(val label: String) {
    DEFAULT("Default"),
    AZ("A–Z"),
    MOST_USED("Most Used"),
    RECENT("Recently Used")
}

/**
 * Central Labs Registry for tool compatibility, smart search synonyms,
 * pinned favorites, recently used history, and usage counts.
 */
object LabsRegistry {
    private const val PREFS_NAME = "labs_registry_prefs"
    private const val KEY_FAVORITES = "favorites_set"
    private const val KEY_RECENTS = "recents_csv"
    private const val KEY_USAGE_PREFIX = "usage_"
    private const val MAX_RECENTS = 12

    fun loadFavorites(context: Context): Set<String> =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_FAVORITES, emptySet())
            ?.toSet()
            ?: emptySet()

    fun toggleFavorite(context: Context, id: String): Set<String> {
        val current = loadFavorites(context).toMutableSet()
        if (!current.add(id)) current.remove(id)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_FAVORITES, current)
            .apply()
        return current
    }

    fun loadRecents(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RECENTS, "")
            .orEmpty()
        return if (raw.isBlank()) emptyList() else raw.split('\u001F').filter { it.isNotBlank() }
    }

    fun loadUsageCounts(context: Context): Map<String, Int> {
        val all = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).all
        return buildMap {
            for ((k, v) in all) {
                if (k.startsWith(KEY_USAGE_PREFIX) && v is Int) {
                    put(k.removePrefix(KEY_USAGE_PREFIX), v)
                }
            }
        }
    }

    fun recordUse(context: Context, id: String) {
        if (id.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nextRecents = (listOf(id) + loadRecents(context).filterNot { it == id }).take(MAX_RECENTS)
        val countKey = "$KEY_USAGE_PREFIX$id"
        val nextCount = prefs.getInt(countKey, 0) + 1
        prefs.edit()
            .putString(KEY_RECENTS, nextRecents.joinToString("\u001F"))
            .putInt(countKey, nextCount)
            .apply()
    }

    fun isCompatible(context: Context, detail: Detail?): Boolean {
        if (detail == null) return true
        return when (detail) {
            Detail.POCKET_MODE -> {
                val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
                sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null
            }
            Detail.PRIVATE_DNS -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
            Detail.UNIVERSAL_PIP -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            else -> true
        }
    }

    fun synonymsFor(detail: Detail?): String = when (detail) {
        Detail.APP_OPS -> "permissions privacy camera mic location"
        Detail.FIREWALL, Detail.SHIZUWALL -> "block internet wifi mobile data network"
        Detail.AUTOSTART -> "boot background restrict battery drain"
        Detail.HIDING -> "hide developer options usb debugging"
        Detail.FORCE_DARK -> "night mode dark theme oled"
        Detail.DEBLOATER -> "uninstall remove bloat system apps uad"
        Detail.FREEZER -> "disable hibernate suspend sleep"
        Detail.BATTERY_CENTER -> "mah temperature charging health"
        Detail.GAME_BOOST -> "fps cpu gpu ram thermal optimize"
        Detail.ENFORCE_DOZE -> "deep sleep standby idle battery"
        Detail.PRIVATE_DNS -> "adblock cloudflare nextdns dot"
        Detail.LOCAL_VPN -> "vpn dns doh dot adblock tracker filter split tunnel"
        Detail.WIFI_PASSWORDS -> "saved wifi qr key"
        Detail.SOUND_MASTER, Detail.AUDIO_MASTER, Detail.MIXED_AUDIO -> "equalizer eq volume sound"
        Detail.UNIVERSAL_PIP -> "floating video window"
        Detail.THEME_SETTINGS, Detail.THEME_PATCHER -> "material you colors dark amoled"
        Detail.SHELL, Detail.LOCAL_SHELL, Detail.TERMINAL -> "adb bash command line cli"
        else -> ""
    }
}
