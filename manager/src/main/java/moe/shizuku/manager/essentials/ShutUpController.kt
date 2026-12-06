package moe.shizuku.manager.essentials

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import moe.shizuku.manager.R
import moe.shizuku.manager.utils.runShellCommand
import java.util.concurrent.Executors

/**
 * The part of Shut Up! that actually changes the volume.
 *
 * Android has no per-app audio, so this is the closest an app without an audio policy can get:
 * while a target app is the one in front, the media stream is set to that app's level, and when it
 * is left the level that was there before is put back - after the delay the person configured,
 * so switching between two targets does not make the volume jump twice.
 *
 * The foreground app is reported by the accessibility service; nothing here polls. Everything is
 * a preference read away from being done, and every exit - rules switched off, the app closed, a
 * call starting - goes through the same [release], so the previous volume cannot be lost.
 */
object ShutUpController {

    private const val CHANNEL_ID = "shutup_media_muter"
    private const val NOTIFICATION_ID = 4701

    private val handler = Handler(Looper.getMainLooper())
    private val shell = Executors.newSingleThreadExecutor()

    /** The media volume to put back, and the app whose rules took it. */
    @Volatile private var savedVolume: Int? = null
    @Volatile private var engaged: String? = null

    private var restore: Runnable? = null

    /**
     * Called for every foreground package change.
     *
     * Runs on the caller's background thread: the only work is reading preferences and, when the
     * answer differs from what is already applied, one volume write.
     */
    fun onForegroundPackage(context: Context, packageName: String) {
        val app = context.applicationContext

        if (!ShutUpEngine.isEnabled(app)) {
            release(app)
            return
        }
        // This app's own window is not a target: opening the settings must not be silenced by
        // the rules the settings are being looked at through.
        if (packageName == app.packageName) return

        cancelRestore()

        val level = levelFor(app, packageName)
        if (level != null) {
            engage(app, packageName, level)
        } else if (engaged != null) {
            scheduleRestore(app)
        }
    }

    /**
     * Re-checks what is applied against the rules and the audio route.
     *
     * Used when a switch changes, a headset is plugged in, or a call ends: the target app is still
     * in front, so the answer may be a different level than the one being held.
     */
    fun refresh(context: Context) {
        val app = context.applicationContext
        val current = engaged
        when {
            !ShutUpEngine.isEnabled(app) -> release(app)
            current == null -> Unit
            else -> {
                val level = levelFor(app, current)
                if (level == null) {
                    scheduleRestore(app)
                } else {
                    applyVolume(app, level)
                }
            }
        }
    }

    /** The level [packageName] is to be set to, or null when the rules do not cover it now. */
    private fun levelFor(context: Context, packageName: String): Int? {
        val listed = packageName in ShutUpEngine.getMutedPackages(context)
        val game = ShutUpEngine.isGameModeEnabled(context) && isGame(context, packageName)
        if (!listed && !game) return null

        val audio = audio(context)
        // Calls are the one thing that is never worth interfering with: muting media during a
        // call is sometimes right, but doing it by accident is how a feature gets uninstalled.
        if (ShutUpEngine.isCallGuardEnabled(context) && audio != null && inCall(audio)) return null

        val bluetooth = ShutUpEngine.isBluetoothRuleEnabled(context) &&
            audio != null && hasBluetoothOutput(audio)
        return when {
            bluetooth -> ShutUpEngine.getBluetoothLevel(context)
            listed -> ShutUpEngine.getAppLevel(context, packageName)
            // A game that is not listed: there is no level to read, so it is muted.
            else -> 0
        }
    }

    private fun engage(context: Context, packageName: String, percent: Int) {
        // Only the first app of a run gives the volume back: going from one target to another
        // must restore what was there before the first, not the level the first one set.
        if (engaged == null) {
            savedVolume = audio(context)?.getStreamVolume(AudioManager.STREAM_MUSIC)
        }
        engaged = packageName
        applyVolume(context, percent)
        if (ShutUpEngine.isNotificationEnabled(context)) notifyActive(context, packageName, percent)
    }

    private fun applyVolume(context: Context, percent: Int) {
        val audio = audio(context) ?: return
        val max = runCatching { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
            .getOrDefault(15)
        val target = (max * percent.coerceIn(0, 100) + 50) / 100

        val written = runCatching {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }.isSuccess

        // A Do Not Disturb policy can refuse the write from an app. The shell is the one identity
        // that is never refused, and it is already this app's way of doing privileged things.
        if (!written) {
            shell.execute {
                runCatching {
                    runShellCommand("cmd media_session volume --stream 3 --set $target")
                }
            }
        }
    }

    private fun scheduleRestore(context: Context) {
        cancelRestore()
        if (engaged == null) return
        val delay = ShutUpEngine.getRestoreDelay(context).coerceIn(0, 60) * 1000L
        val task = Runnable { release(context.applicationContext) }
        restore = task
        handler.postDelayed(task, delay)
    }

    private fun cancelRestore() {
        restore?.let { handler.removeCallbacks(it) }
        restore = null
    }

    /** Puts the volume back, once, and forgets it. */
    private fun release(context: Context) {
        cancelRestore()
        val previous = savedVolume
        val audio = audio(context)

        // A call can start in the gap between leaving an app and the restore firing; the volume
        // is kept for later rather than written over the call.
        if (previous != null && audio != null &&
            ShutUpEngine.isCallGuardEnabled(context) && inCall(audio)
        ) {
            scheduleRestore(context)
            return
        }

        if (previous != null && audio != null) {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, previous, 0) }
        }
        savedVolume = null
        engaged = null
        cancelNotification(context)
    }

    private fun inCall(audio: AudioManager): Boolean = when (audio.mode) {
        AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE -> true
        else -> false
    }

    private fun hasBluetoothOutput(audio: AudioManager): Boolean = runCatching {
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { device ->
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
        }
    }.getOrDefault(false)

    private fun isGame(context: Context, packageName: String): Boolean = runCatching {
        context.packageManager.getApplicationInfo(packageName, 0).category ==
            ApplicationInfo.CATEGORY_GAME
    }.getOrDefault(false)

    private fun audio(context: Context): AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private fun notifyActive(context: Context, packageName: String, percent: Int) {
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Shut Up! media muter",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply { setShowBadge(false) }
                )
            }
            val label = runCatching {
                val pm = context.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
            }.getOrDefault(packageName)

            val notification = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_system_icon)
                .setContentTitle("Shut Up! holding the media volume")
                .setContentText("$label is open · ${percent}%")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun cancelNotification(context: Context) {
        runCatching {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
                ?.cancel(NOTIFICATION_ID)
        }
    }
}
