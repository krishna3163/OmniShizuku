package moe.shizuku.manager.tile

import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import moe.shizuku.manager.R

@RequiresApi(Build.VERSION_CODES.N)
abstract class BaseSystemSettingsTileService(
    private val labelText: String,
    private val subtitleText: String,
    @DrawableRes private val iconRes: Int,
    private val primaryIntent: () -> Intent,
    private val fallbackIntents: List<() -> Intent> = emptyList()
) : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        tile.state = Tile.STATE_INACTIVE
        tile.label = labelText
        tile.icon = Icon.createWithResource(this, iconRes)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitleText
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        SettingsTileUtils.open(this, primaryIntent, *fallbackIntents.toTypedArray())
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class SettingsWifiTileService : BaseSystemSettingsTileService(
    labelText = "Wi-Fi Settings",
    subtitleText = "Saved & nearby networks",
    iconRes = R.drawable.ic_tile_wifi,
    primaryIntent = { Intent(Settings.ACTION_WIFI_SETTINGS) },
    fallbackIntents = listOf({ Intent(Settings.ACTION_WIRELESS_SETTINGS) })
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsBluetoothTileService : BaseSystemSettingsTileService(
    labelText = "Bluetooth",
    subtitleText = "Pair & manage devices",
    iconRes = R.drawable.ic_tile_bluetooth,
    primaryIntent = { Intent(Settings.ACTION_BLUETOOTH_SETTINGS) },
    fallbackIntents = listOf({ Intent(Settings.ACTION_SETTINGS) })
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsBatteryTileService : BaseSystemSettingsTileService(
    labelText = "Battery",
    subtitleText = "Usage & battery saver",
    iconRes = R.drawable.ic_tile_battery,
    primaryIntent = { Intent(Intent.ACTION_POWER_USAGE_SUMMARY) },
    fallbackIntents = listOf({ Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS) })
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsSoundTileService : BaseSystemSettingsTileService(
    labelText = "Sound & Vibration",
    subtitleText = "Volumes & ringtones",
    iconRes = R.drawable.ic_tile_sound,
    primaryIntent = { Intent(Settings.ACTION_SOUND_SETTINGS) }
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsStorageTileService : BaseSystemSettingsTileService(
    labelText = "Storage",
    subtitleText = "Free up space",
    iconRes = R.drawable.ic_tile_storage,
    primaryIntent = { Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) },
    fallbackIntents = listOf({ Intent(Settings.ACTION_MEMORY_CARD_SETTINGS) })
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsAppsTileService : BaseSystemSettingsTileService(
    labelText = "Apps",
    subtitleText = "Installed & default apps",
    iconRes = R.drawable.ic_tile_apps,
    primaryIntent = { Intent(Settings.ACTION_APPLICATION_SETTINGS) },
    fallbackIntents = listOf({ Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS) })
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsSecurityTileService : BaseSystemSettingsTileService(
    labelText = "Security",
    subtitleText = "Screen lock & encryption",
    iconRes = R.drawable.ic_tile_security,
    primaryIntent = { Intent(Settings.ACTION_SECURITY_SETTINGS) }
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsLocationTileService : BaseSystemSettingsTileService(
    labelText = "Location",
    subtitleText = "GPS & app permissions",
    iconRes = R.drawable.ic_tile_location,
    primaryIntent = { Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS) }
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsAccessibilityTileService : BaseSystemSettingsTileService(
    labelText = "Accessibility",
    subtitleText = "Services & display aids",
    iconRes = R.drawable.ic_tile_accessibility,
    primaryIntent = { Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsDeveloperTileService : BaseSystemSettingsTileService(
    labelText = "Developer Options",
    subtitleText = "Debugging & system tweaks",
    iconRes = R.drawable.ic_tile_developer,
    primaryIntent = { Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsDateTimeTileService : BaseSystemSettingsTileService(
    labelText = "Date & Time",
    subtitleText = "Clock & time zone",
    iconRes = R.drawable.ic_tile_date_time,
    primaryIntent = { Intent(Settings.ACTION_DATE_SETTINGS) }
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsNfcTileService : BaseSystemSettingsTileService(
    labelText = "NFC & Payments",
    subtitleText = "Tap & pay settings",
    iconRes = R.drawable.ic_tile_nfc,
    primaryIntent = { Intent(Settings.ACTION_NFC_SETTINGS) },
    fallbackIntents = listOf({ Intent(Settings.ACTION_WIRELESS_SETTINGS) })
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsNetworkTileService : BaseSystemSettingsTileService(
    labelText = "Network & Internet",
    subtitleText = "SIMs, Wi-Fi & airplane",
    iconRes = R.drawable.ic_tile_network,
    primaryIntent = { Intent(Settings.ACTION_WIRELESS_SETTINGS) }
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsNotificationsTileService : BaseSystemSettingsTileService(
    labelText = "Notifications",
    subtitleText = "App alerts & DND",
    iconRes = R.drawable.ic_tile_notifications,
    primaryIntent = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent("android.settings.ALL_APPS_NOTIFICATION_SETTINGS")
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
    },
    fallbackIntents = listOf({ Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) })
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsBiometricTileService : BaseSystemSettingsTileService(
    labelText = "Biometrics",
    subtitleText = "Fingerprint & face unlock",
    iconRes = R.drawable.ic_tile_biometric,
    primaryIntent = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_BIOMETRIC_ENROLL)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    },
    fallbackIntents = listOf({ Intent(Settings.ACTION_SECURITY_SETTINGS) })
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsNightDisplayTileService : BaseSystemSettingsTileService(
    labelText = "Night Light",
    subtitleText = "Blue light & eye comfort",
    iconRes = R.drawable.ic_tile_night_light,
    primaryIntent = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_NIGHT_DISPLAY_SETTINGS)
        } else {
            Intent(Settings.ACTION_DISPLAY_SETTINGS)
        }
    },
    fallbackIntents = listOf({ Intent(Settings.ACTION_DISPLAY_SETTINGS) })
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsInputMethodTileService : BaseSystemSettingsTileService(
    labelText = "Keyboard & Input",
    subtitleText = "Virtual keyboards & IME",
    iconRes = R.drawable.ic_tile_keyboard,
    primaryIntent = { Intent(Settings.ACTION_INPUT_METHOD_SETTINGS) }
)

@RequiresApi(Build.VERSION_CODES.N)
class SettingsManageUnknownAppsTileService : BaseSystemSettingsTileService(
    labelText = "Install Unknown Apps",
    subtitleText = "APK install permissions",
    iconRes = R.drawable.ic_tile_unknown_apps,
    primaryIntent = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    },
    fallbackIntents = listOf({ Intent(Settings.ACTION_SECURITY_SETTINGS) })
)
