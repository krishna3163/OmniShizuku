/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Background Services & Receivers
 * File: CaffeinateWakeLockService.kt
 * Description: Background service component for CaffeinateWakeLockService.kt.
 */

package moe.shizuku.manager.essentials

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import moe.shizuku.manager.MainActivity
import moe.shizuku.manager.R

class CaffeinateWakeLockService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var abortWithScreenOff = true
    private var timeoutMinutes = -1
    private var remainingMillis = 0L
    private var startElapsedRealtime = 0L
    private var generation = 0L

    private val handler = Handler(Looper.getMainLooper())
    private val countdownRunnable = object : Runnable {
        override fun run() {
            if (timeoutMinutes == -1) return

            val elapsed = SystemClock.elapsedRealtime() - startElapsedRealtime
            remainingMillis = (timeoutMinutes * 60 * 1000L) - elapsed

            if (remainingMillis <= 0) {
                CaffeinateController.coordinator.transition(
                    CaffeinateEvent.ActiveExpired(generation)
                )
                stopSelf()
                return
            }

            CaffeinateController.coordinator.transition(
                CaffeinateEvent.ActiveTick(remainingMillis)
            )
            updateNotification()
            handler.postDelayed(this, 1000)
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF && abortWithScreenOff) {
                CaffeinateController.coordinator.onScreenOff(SystemClock.elapsedRealtime())
                stopSelf()
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        updatePrefs()

        val pm = getSystemService(POWER_SERVICE) as PowerManager
        @Suppress("DEPRECATION")
        wakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "Caffeinate::WakeLock",
        )

        androidx.core.content.ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED
        )
        startForegroundCompat()
    }

    private fun startForegroundCompat() {
        val notification = createNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(2, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(2, notification)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(countdownRunnable)
        runCatching { unregisterReceiver(screenOffReceiver) }

        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }.onFailure { e ->
            android.util.Log.w("CaffeinateWakeLockService", "Failed releasing WakeLock on destroy", e)
        }
        wakeLock = null

        CaffeinateController.coordinator.onWakeLockStateChanged(false)
        CaffeinateController.coordinator.stop("Service stopped")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        runCatching { startForegroundCompat() }
        when (intent?.action) {
            "STOP" -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            "UPDATE_PREFS" -> {
                updatePrefs()
            }

            else -> {
                generation = intent?.getLongExtra("generation", CaffeinateController.coordinator.generation)
                    ?: CaffeinateController.coordinator.generation
                val newTimeout = intent?.getIntExtra(
                    "timeout_minutes",
                    getSharedPreferences("caffeinate_prefs", MODE_PRIVATE).getInt("active_timeout", -1)
                ) ?: getSharedPreferences("caffeinate_prefs", MODE_PRIVATE).getInt("active_timeout", -1)

                timeoutMinutes = newTimeout
                val safetyTimeoutMs = if (timeoutMinutes > 0) {
                    timeoutMinutes.toLong() * 60_000L + 15_000L
                } else {
                    24 * 60 * 60 * 1000L
                }

                runCatching {
                    if (wakeLock?.isHeld != true) {
                        wakeLock?.acquire(safetyTimeoutMs)
                    }
                }.onFailure { e ->
                    android.util.Log.w("CaffeinateWakeLockService", "Failed acquiring WakeLock", e)
                }
                CaffeinateController.coordinator.onWakeLockStateChanged(true)

                if (timeoutMinutes != -1) {
                    startElapsedRealtime = SystemClock.elapsedRealtime()
                    remainingMillis = timeoutMinutes.toLong() * 60_000L
                    handler.removeCallbacks(countdownRunnable)
                    updateNotification()
                    handler.post(countdownRunnable)
                } else {
                    remainingMillis = 0L
                    handler.removeCallbacks(countdownRunnable)
                    updateNotification()
                }
            }
        }
        return START_STICKY
    }

    private fun updatePrefs() {
        val prefs = getSharedPreferences("caffeinate_prefs", MODE_PRIVATE)
        abortWithScreenOff = prefs.getBoolean("abort_screen_off", true)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            "caffeinate_live",
            "Caffeinate",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Persistent notification while the screen is kept awake"
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun createNotification(): Notification {
        val stopIntent = Intent(this, CaffeinateWakeLockService::class.java).apply { action = "STOP" }
        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val mainIntent = Intent(this, MainActivity::class.java)
        val mainPendingIntent = PendingIntent.getActivity(
            this,
            1,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val activeText = if (timeoutMinutes == -1) {
            "∞"
        } else {
            formatRemainingTime(remainingMillis)
        }

        val descText = if (timeoutMinutes == -1) {
            "Screen is being kept awake"
        } else {
            "${formatRemainingTime(remainingMillis)} remaining"
        }

        if (Build.VERSION.SDK_INT >= 35) {
            val builder = Notification.Builder(this, "caffeinate_live")
                .setSmallIcon(R.drawable.ic_system_icon)
                .setContentTitle("Caffeinate Active")
                .setContentText(descText)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(mainPendingIntent)
                .addAction(
                    Notification.Action.Builder(
                        android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_system_icon),
                        "Stop",
                        stopPendingIntent,
                    ).build(),
                )

            try {
                val extras = android.os.Bundle()
                extras.putBoolean("android.requestPromotedOngoing", true)
                extras.putString("android.shortCriticalText", activeText)
                builder.addExtras(extras)

                Notification.Builder::class.java
                    .getMethod("setRequestPromotedOngoing", Boolean::class.javaPrimitiveType)
                    .invoke(builder, true)
                Notification.Builder::class.java
                    .getMethod("setShortCriticalText", CharSequence::class.java)
                    .invoke(builder, activeText)
            } catch (e: Throwable) {
                android.util.Log.d("CaffeinateWakeLockService", "Promoted notification APIs unavailable", e)
            }

            return builder.build()
        }

        val builder = NotificationCompat.Builder(this, "caffeinate_live")
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle("Caffeinate Active")
            .setContentText(descText)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(mainPendingIntent)
            .addAction(
                R.drawable.ic_system_icon,
                "Stop",
                stopPendingIntent,
            )

        val extras = android.os.Bundle()
        extras.putBoolean("android.requestPromotedOngoing", true)
        extras.putString("android.shortCriticalText", activeText)
        builder.addExtras(extras)

        return builder.build()
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(2, createNotification())
    }

    private fun formatRemainingTime(remainingMs: Long): String {
        val totalSeconds = (remainingMs.coerceAtLeast(0L) + 999L) / 1000L
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return buildList {
            if (hours > 0) add("${hours}h")
            if (minutes > 0) add("${minutes}m")
            if (seconds > 0 || isEmpty()) add("${seconds}s")
        }.joinToString(" ")
    }
}
