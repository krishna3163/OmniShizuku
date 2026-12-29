// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.common

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import moe.shizuku.manager.MainActivity
import moe.shizuku.manager.R

/**
 * Lightweight foreground service that keeps active AudioEffect sessions alive
 * when the user switches to media apps such as YouTube or Spotify.
 */
class AudioDspForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val label = intent?.getStringExtra(EXTRA_LABEL) ?: "Audio DSP active"
        ensureChannel()
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_equalizer)
            .setContentTitle("OmniShizuku Audio DSP")
            .setContentText(label)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Audio DSP Service",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps SoundMaster, Bass Booster, and Volume Booster active in background"
                    setShowBadge(false)
                }
            )
        }
    }

    companion object {
        private const val CHANNEL_ID = "omni_audio_dsp_channel"
        private const val NOTIFICATION_ID = 44210
        private const val ACTION_STOP = "moe.shizuku.manager.labs.common.STOP_AUDIO_DSP"
        private const val EXTRA_LABEL = "extra_label"

        fun sync(context: Context, active: Boolean, label: String = "Audio DSP active") {
            val appCtx = context.applicationContext
            runCatching {
                if (active) {
                    val intent = Intent(appCtx, AudioDspForegroundService::class.java)
                        .putExtra(EXTRA_LABEL, label)
                    ContextCompat.startForegroundService(appCtx, intent)
                } else {
                    appCtx.stopService(Intent(appCtx, AudioDspForegroundService::class.java))
                }
            }
        }
    }
}
