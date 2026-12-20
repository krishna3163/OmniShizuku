package moe.shizuku.manager.essentials

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import moe.shizuku.manager.essentials.service.EssentialsAccessibilityService
import moe.shizuku.manager.essentials.service.IslandOverlayController
import moe.shizuku.manager.essentials.service.IslandStateStore
import moe.shizuku.manager.notifications.NotificationRegistry

/**
 * Fallback foreground host for [IslandOverlayController] when overlay permission is granted
 * without [EssentialsAccessibilityService]. Replaces the old empty notification-only stub.
 */
class IslandService : Service() {

    private var overlayController: IslandOverlayController? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> overlayController?.onScreenOff()
                Intent.ACTION_SCREEN_ON -> overlayController?.onScreenOn()
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val pct = if (level >= 0) (level * 100) / scale else -1
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL ||
                        plugged != 0
                    if (pct in 0..100) {
                        IslandStateStore.updateBattery(pct, charging, plugged)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        if (!promoteToForeground()) {
            stopSelf()
            return
        }
        overlayController = IslandOverlayController(
            context = this,
            useAccessibilityOverlay = { false },
        )
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always satisfy startForegroundService() contract on repeated starts before any early stopSelf().
        if (!promoteToForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (EssentialsAccessibilityService.isConnected()) {
            stopSelf()
            return START_NOT_STICKY
        }
        overlayController?.refreshFromPrefs()
        return START_STICKY
    }

    private fun promoteToForeground(): Boolean {
        val notification = createNotification()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        }.isSuccess
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        overlayController?.destroy()
        overlayController = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Dynamic Island",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Dynamic Island")
            .setContentText("Floating cutout pill active")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = NotificationRegistry.Channels.ISLAND
        private const val NOTIF_ID = NotificationRegistry.Ids.ISLAND

        fun start(context: Context) {
            val intent = Intent(context, IslandService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { context.startForegroundService(intent) }
            } else {
                runCatching { context.startService(intent) }
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, IslandService::class.java)) }
        }
    }
}
