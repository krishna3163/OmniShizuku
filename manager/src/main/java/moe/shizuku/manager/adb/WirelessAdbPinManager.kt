package moe.shizuku.manager.adb

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import moe.shizuku.manager.ShizukuSettings

/**
 * Whether the manager may step in and enter the wireless ADB pairing PIN for the user through
 * an accessibility service, instead of leaving them to type it by hand.
 *
 * Off   - the pairing dialog is shown as normal, the user types the PIN themselves.
 * Manual - the manager tells the user the pairing dialog is up and waits for them to enter it.
 * Automatic - an accessibility service enters the PIN into the pairing dialog when it appears.
 *
 * The user must opt in: nothing is wired up until they switch it on in settings, and they can
 * switch it off again at any time.
 *
 * Automatic mode requires the accessibility service to be enabled. If it is not enabled,
 * selecting Automatic will open the system Accessibility settings so the user can grant it.
 */
enum class WirelessAdbPinMode {
    Off, Manual, Automatic
}

object WirelessAdbPinManager {

    private const val PREFS_KEY_MODE = "wireless_adb_auto_pin_mode"
    private const val PREFS_KEY_PIN = "wireless_adb_auto_pin"

    fun mode(context: Context): WirelessAdbPinMode {
        return ShizukuSettings.getPreferences()
            .getString(PREFS_KEY_MODE, WirelessAdbPinMode.Off.name)
            ?.let { WirelessAdbPinMode.valueOf(it) }
            ?: WirelessAdbPinMode.Off
    }

    fun setMode(context: Context, mode: WirelessAdbPinMode) {
        ShizukuSettings.getPreferences().edit()
            .putString(PREFS_KEY_MODE, mode.name)
            .apply()
    }

    fun pin(context: Context): String? = ShizukuSettings.getPreferences()
        .getString(PREFS_KEY_PIN, null)

    fun setPin(context: Context, pin: String?) {
        ShizukuSettings.getPreferences().edit()
            .putString(PREFS_KEY_PIN, pin)
            .apply()
    }

    /** Whether an accessibility service should be listening for the pairing dialog. */
    fun isAutomatic(context: Context): Boolean = mode(context) == WirelessAdbPinMode.Automatic

    /**
     * Whether the pairing and launcher accessibility service (which hosts PIN entry) is currently enabled.
     */
    fun isAccessibilityEnabled(context: Context): Boolean {
        // Hosted by the pairing and launcher accessibility service.
        val target = android.content.ComponentName(
            context,
            moe.shizuku.manager.accessibility.PairingLauncherAccessibilityService::class.java
        )
        return Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )?.split(":")?.any { android.content.ComponentName.unflattenFromString(it) == target } == true
    }

    /**
     * Opens the system Accessibility settings page so the user can enable the
     * pairing and launcher accessibility service.
     */
    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
