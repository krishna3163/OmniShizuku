package moe.shizuku.manager.tuner

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.runShellCommand

object SystemSettingsManager {

    enum class Table(val arg: String) {
        GLOBAL("global"),
        SECURE("secure"),
        SYSTEM("system")
    }

    data class SettingItem(
        val table: Table,
        val key: String,
        val value: String
    )

    data class StatusBarIcon(
        val slot: String,
        val label: String
    )

    val STATUS_BAR_ICONS = listOf(
        StatusBarIcon("battery", "Battery"),
        StatusBarIcon("clock", "Clock"),
        StatusBarIcon("alarm_clock", "Alarm Clock"),
        StatusBarIcon("wifi", "Wi-Fi"),
        StatusBarIcon("mobile", "Mobile Data / Cellular"),
        StatusBarIcon("bluetooth", "Bluetooth"),
        StatusBarIcon("headset", "Headphones / Headset"),
        StatusBarIcon("location", "Location (GPS)"),
        StatusBarIcon("nfc", "NFC"),
        StatusBarIcon("hotspot", "Hotspot"),
        StatusBarIcon("volume", "Volume / Vibrate"),
        StatusBarIcon("cast", "Cast / Screen Mirror"),
        StatusBarIcon("vpn", "VPN"),
        StatusBarIcon("rotate", "Auto-Rotate"),
        StatusBarIcon("zen", "Do Not Disturb (Zen)")
    )

    enum class ImmersiveMode(val value: String?, val label: String) {
        NORMAL(null, "Standard (No override)"),
        FULL("immersive.full=*", "Full Screen (Hide Status & Nav Bar)"),
        STATUS("immersive.status=*", "Hide Status Bar Only"),
        NAVIGATION("immersive.navigation=*", "Hide Navigation Bar Only")
    }

    suspend fun getSetting(table: Table, key: String): String? = withContext(Dispatchers.IO) {
        val out = runShellCommand("settings get ${table.arg} $key")?.trim()
        if (out == "null" || out.isNullOrBlank()) null else out
    }

    suspend fun putSetting(table: Table, key: String, value: String): Boolean = withContext(Dispatchers.IO) {
        val cmd = "settings put ${table.arg} $key $value"
        runShellCommand(cmd) != null
    }

    suspend fun deleteSetting(table: Table, key: String): Boolean = withContext(Dispatchers.IO) {
        val cmd = "settings delete ${table.arg} $key"
        runShellCommand(cmd) != null
    }

    suspend fun getBlacklistedIcons(): Set<String> = withContext(Dispatchers.IO) {
        val blacklist = getSetting(Table.SECURE, "icon_blacklist") ?: return@withContext emptySet()
        blacklist.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    suspend fun setIconVisibility(slot: String, visible: Boolean): Boolean = withContext(Dispatchers.IO) {
        val currentBlacklist = getBlacklistedIcons().toMutableSet()
        if (visible) {
            currentBlacklist.remove(slot)
        } else {
            currentBlacklist.add(slot)
        }
        val newValue = currentBlacklist.joinToString(",")
        putSetting(Table.SECURE, "icon_blacklist", newValue)
    }

    suspend fun applyStatusBarPreset(hiddenSlots: Set<String>): Boolean = withContext(Dispatchers.IO) {
        // Keep vendor-specific entries from the user's existing blacklist intact.
        val knownSlots = STATUS_BAR_ICONS.mapTo(mutableSetOf()) { it.slot }
        val updated = getBlacklistedIcons().filterNot { it in knownSlots }.toMutableSet()
        updated.addAll(hiddenSlots.intersect(knownSlots))
        putSetting(Table.SECURE, "icon_blacklist", updated.joinToString(","))
    }

    suspend fun getImmersiveMode(): ImmersiveMode = withContext(Dispatchers.IO) {
        val value = getSetting(Table.GLOBAL, "policy_control")
        when (value) {
            "immersive.full=*" -> ImmersiveMode.FULL
            "immersive.status=*" -> ImmersiveMode.STATUS
            "immersive.navigation=*" -> ImmersiveMode.NAVIGATION
            else -> ImmersiveMode.NORMAL
        }
    }

    suspend fun setImmersiveMode(mode: ImmersiveMode): Boolean = withContext(Dispatchers.IO) {
        if (mode.value == null) {
            deleteSetting(Table.GLOBAL, "policy_control")
        } else {
            putSetting(Table.GLOBAL, "policy_control", mode.value)
        }
    }

    suspend fun listSettings(table: Table): List<SettingItem> = withContext(Dispatchers.IO) {
        val output = runShellCommand("settings list ${table.arg}") ?: return@withContext emptyList()
        output.lines()
            .mapNotNull { line ->
                val eqIdx = line.indexOf('=')
                if (eqIdx > 0) {
                    val key = line.substring(0, eqIdx).trim()
                    val value = line.substring(eqIdx + 1).trim()
                    SettingItem(table, key, value)
                } else null
            }
            .sortedBy { it.key }
    }

    /**
     * Writes a value and reads it back, because the setting existing and SystemUI using it are two
     * different things. True means the store took the value - nothing more is claimed.
     */
    suspend fun putVerified(table: Table, key: String, value: String): Boolean =
        withContext(Dispatchers.IO) {
            if (runShellCommand("settings put ${table.arg} $key $value") == null) {
                return@withContext false
            }
            getSetting(table, key) == value
        }

    fun isShellAvailable(): Boolean = runCatching {
        rikka.shizuku.Shizuku.pingBinder()
    }.getOrDefault(false)

    // ------------------------------------------------------------- status bar

    suspend fun getClockSeconds(): Boolean? = withContext(Dispatchers.IO) {
        getSetting(Table.SECURE, "clock_seconds")?.let { it == "1" }
    }

    suspend fun setClockSeconds(enabled: Boolean): Boolean =
        putVerified(Table.SECURE, "clock_seconds", if (enabled) "1" else "0")

    suspend fun getBatteryPercent(): Boolean? = withContext(Dispatchers.IO) {
        getSetting(Table.SECURE, "status_bar_show_battery_percent")?.let { it == "1" }
    }

    suspend fun setBatteryPercent(enabled: Boolean): Boolean =
        putVerified(Table.SECURE, "status_bar_show_battery_percent", if (enabled) "1" else "0")

    /**
     * Clock side, as custom ROMs store it. AOSP has no key for this, so a write that does not read
     * back is reported as unsupported instead of being pretended.
     */
    enum class ClockPosition(val keyValue: String, val label: String) {
        RIGHT("0", "Right"),
        CENTER("1", "Center"),
        LEFT("2", "Left")
    }

    suspend fun getClockPosition(): ClockPosition? = withContext(Dispatchers.IO) {
        getSetting(Table.SECURE, "status_bar_clock")?.let { value ->
            ClockPosition.entries.firstOrNull { it.keyValue == value }
        }
    }

    suspend fun setClockPosition(position: ClockPosition): Boolean =
        putVerified(Table.SECURE, "status_bar_clock", position.keyValue)

    // ------------------------------------------------------------ navigation

    /** 0 is the three-button bar, 2 is gesture navigation. 1 was the two-button bar. */
    suspend fun getGestureNavigation(): Boolean? = withContext(Dispatchers.IO) {
        getSetting(Table.SECURE, "navigation_mode")?.let { it.trim() == "2" }
    }

    suspend fun setGestureNavigation(gestures: Boolean): Boolean =
        putVerified(Table.SECURE, "navigation_mode", if (gestures) "2" else "0")

    // --------------------------------------------------------------- advanced

    suspend fun getAnimationScale(): Float? = withContext(Dispatchers.IO) {
        getSetting(Table.GLOBAL, "animator_duration_scale")?.toFloatOrNull()
    }

    suspend fun setAnimationScale(scale: Float): Boolean = withContext(Dispatchers.IO) {
        val value = if (scale == 0f) "0.0" else scale.toString()
        var ok = true
        listOf(
            "window_animation_scale",
            "transition_animation_scale",
            "animator_duration_scale"
        ).forEach { key ->
            ok = putVerified(Table.GLOBAL, key, value) && ok
        }
        ok
    }

    /**
     * Restarts SystemUI. The shell cannot kill another app's process, so this is root's own task;
     * it answers false where there is no root rather than pretending the interface restarted.
     */
    suspend fun restartSystemUi(): Boolean = withContext(Dispatchers.IO) {
        val rooted = runCatching {
            com.topjohnwu.superuser.Shell.isAppGrantedRoot() == true ||
                java.io.File("/system/bin/su").exists()
        }.getOrDefault(false)
        if (!rooted) return@withContext false
        runCatching {
            com.topjohnwu.superuser.Shell.cmd("pkill -f com.android.systemui").exec().isSuccess
        }.getOrDefault(false)
    }

    /** Puts every setting this screen touches back to what Android starts with. */
    suspend fun restoreDefaults(): Boolean = withContext(Dispatchers.IO) {
        var ok = true
        ok = deleteSetting(Table.SECURE, "icon_blacklist") && ok
        ok = putVerified(Table.SECURE, "clock_seconds", "0") && ok
        ok = putVerified(Table.SECURE, "status_bar_show_battery_percent", "0") && ok
        ok = putVerified(Table.GLOBAL, "animator_duration_scale", "1.0") && ok
        ok = putVerified(Table.GLOBAL, "window_animation_scale", "1.0") && ok
        ok = putVerified(Table.GLOBAL, "transition_animation_scale", "1.0") && ok
        deleteSetting(Table.GLOBAL, "policy_control")
        ok
    }
}
