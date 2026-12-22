package moe.shizuku.manager.labs.quicksettings

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.service.quicksettings.TileService
import android.view.KeyEvent
import android.widget.Toast
import rikka.shizuku.Shizuku

/**
 * Cross-OEM, API 24–37 safe helpers backing QuickTilesExtraServices.
 * Never assumes privileged permissions without checking or guarding exceptions.
 */
internal object QuickTilesActionHelpers {

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(QuickTilesCatalogSpec.PREFS_NAME, Context.MODE_PRIVATE)

    fun isShizukuReady(): Boolean = runCatching {
        Shizuku.pingBinder() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun safeLaunch(tile: TileService, vararg intents: () -> Intent, fallbackMessage: String? = null): Boolean {
        for (factory in intents) {
            val intent = runCatching { factory() }.getOrNull() ?: continue
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val resolved = runCatching {
                intent.resolveActivity(tile.packageManager) != null
            }.getOrDefault(false)
            if (!resolved) continue
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pi = PendingIntent.getActivity(
                        tile,
                        intent.hashCode(),
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    tile.startActivityAndCollapse(pi)
                } else {
                    @Suppress("DEPRECATION")
                    tile.startActivityAndCollapse(intent)
                }
                return true
            } catch (_: ActivityNotFoundException) {
                continue
            } catch (_: SecurityException) {
                continue
            }
        }
        if (!fallbackMessage.isNullOrBlank()) {
            toast(tile, fallbackMessage)
        }
        return false
    }

    fun dispatchMediaKey(context: Context, keyCode: Int): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null) {
            val eventTime = SystemClock.uptimeMillis()
            val down = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0)
            val up = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0)
            val dispatched = runCatching {
                am.dispatchMediaKeyEvent(down)
                am.dispatchMediaKeyEvent(up)
            }.isSuccess
            if (dispatched) return true
        }
        return runShizukuShell("input keyevent $keyCode")
    }

    fun hasNotificationPolicyAccess(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        return runCatching { nm.isNotificationPolicyAccessGranted }.getOrDefault(false)
    }

    fun openDndAccessSettings(tile: TileService) {
        safeLaunch(
            tile,
            { Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) },
            { Intent(Settings.ACTION_SOUND_SETTINGS) },
            fallbackMessage = "Grant Do Not Disturb access to change ringer mode"
        )
    }

    fun writeSystemInt(context: Context, key: String, value: Int): Boolean {
        if (Settings.System.canWrite(context)) {
            val ok = runCatching {
                Settings.System.putInt(context.contentResolver, key, value)
            }.getOrDefault(false)
            if (ok) return true
        }
        return runShizukuShell("settings put system $key $value")
    }

    fun writeGlobalInt(context: Context, key: String, value: Int): Boolean {
        val ok = runCatching {
            Settings.Global.putInt(context.contentResolver, key, value)
        }.getOrDefault(false)
        if (ok) return true
        return runShizukuShell("settings put global $key $value")
    }

    fun writeGlobalFloat(context: Context, key: String, value: Float): Boolean {
        val ok = runCatching {
            Settings.Global.putFloat(context.contentResolver, key, value)
        }.getOrDefault(false)
        if (ok) return true
        return runShizukuShell("settings put global $key $value")
    }

    fun readSystemInt(context: Context, key: String, defaultValue: Int): Int = runCatching {
        Settings.System.getInt(context.contentResolver, key, defaultValue)
    }.getOrDefault(defaultValue)

    fun readGlobalInt(context: Context, key: String, defaultValue: Int): Int = runCatching {
        Settings.Global.getInt(context.contentResolver, key, defaultValue)
    }.getOrDefault(defaultValue)

    fun readGlobalFloat(context: Context, key: String, defaultValue: Float): Float = runCatching {
        Settings.Global.getFloat(context.contentResolver, key, defaultValue)
    }.getOrDefault(defaultValue)

    fun openWriteSettingsScreen(tile: TileService) {
        safeLaunch(
            tile,
            { Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS) },
            { Intent(Settings.ACTION_SETTINGS) },
            fallbackMessage = "Grant Modify System Settings or connect Shizuku"
        )
    }

    /**
     * Executes a shell command via Shizuku if binder is alive and permission granted.
     * Uses reflection on Shizuku.newProcess so compilation stays resilient across Shizuku API versions.
     */
    fun runShizukuShell(command: String): Boolean {
        if (!isShizukuReady()) return false
        return runCatching {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val process = method.invoke(null, arrayOf("sh", "-c", command), null, null) as? Process
                ?: return false
            val exitCode = process.waitFor()
            exitCode == 0
        }.getOrDefault(false)
    }

    fun toast(context: Context, message: String) {
        runCatching {
            Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }
}
