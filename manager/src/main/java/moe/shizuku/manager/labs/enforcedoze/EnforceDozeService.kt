package moe.shizuku.manager.labs.enforcedoze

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
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.shizuku.manager.R

/**
 * Lifecycle-managed Foreground Service for EnforceDoze:
 * - Triggers Doze after screen-off delay
 * - Safely unforces Doze and restores Wi-Fi / mobile data / sensors on screen-on
 * - Respects charging, active music, and hotspot preservation rules
 */
class EnforceDozeService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var screenOffJob: Job? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var wifiDisabledByDoze = false
    private var mobileDataDisabledByDoze = false
    private var sensorsDisabledByDoze = false

    override fun onCreate() {
        super.onCreate()
        promoteToForeground()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> onScreenOff()
                    Intent.ACTION_SCREEN_ON -> onScreenOn()
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
    }

    private fun promoteToForeground(): Boolean {
        return try {
            ensureChannel()
            val notif = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notif)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always satisfy startForegroundService() contract on repeated starts before any early stopSelf().
        if (!promoteToForeground()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            EnforceDozeManager.updateConfig(this) { it.copy(enabled = false) }
            stopSelf()
            return START_NOT_STICKY
        }
        if (!EnforceDozeManager.loadConfig(this).enabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        screenOffJob?.cancel()
        screenReceiver?.let { runCatching { unregisterReceiver(it) } }
        scope.launch { restoreAll() }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun onScreenOff() {
        val cfg = EnforceDozeManager.loadConfig(this)
        if (!cfg.enabled || !cfg.triggerOnScreenOff) return
        screenOffJob?.cancel()
        screenOffJob = scope.launch {
            delay(cfg.screenOffDelaySeconds.coerceIn(0, 1800) * 1000L)
            val snap = EnforceDozeManager.readBatterySnapshot(this@EnforceDozeService)
            if (cfg.ignoreWhileCharging && snap.isCharging) return@launch
            if (cfg.preserveMusicPlayback && EnforceDozeManager.isMusicPlaying(this@EnforceDozeService)) return@launch
            if (cfg.preserveHotspot && EnforceDozeManager.isHotspotActive(this@EnforceDozeService)) return@launch

            EnforceDozeManager.forceIdleNow(this@EnforceDozeService)

            if (cfg.disableWifiInDoze) {
                val wm = applicationContext.getSystemService(WifiManager::class.java)
                if (wm?.isWifiEnabled == true) {
                    EnforceDozeManager.setWifiEnabled(this@EnforceDozeService, false)
                    wifiDisabledByDoze = true
                }
            }
            if (cfg.disableMobileDataInDozeRootOnly) {
                EnforceDozeManager.setMobileDataEnabledRootOnly(this@EnforceDozeService, false)
                mobileDataDisabledByDoze = true
            }
            if (cfg.disableMotionSensorsInDoze) {
                EnforceDozeManager.setMotionSensorsEnabled(this@EnforceDozeService, false)
                sensorsDisabledByDoze = true
            }
        }
    }

    private fun onScreenOn() {
        screenOffJob?.cancel()
        screenOffJob = null
        scope.launch { restoreAll() }
    }

    private suspend fun restoreAll() {
        EnforceDozeManager.unforceIdleSafely(this)
        if (wifiDisabledByDoze) {
            EnforceDozeManager.setWifiEnabled(this, true)
            wifiDisabledByDoze = false
        }
        if (mobileDataDisabledByDoze) {
            EnforceDozeManager.setMobileDataEnabledRootOnly(this, true)
            mobileDataDisabledByDoze = false
        }
        if (sensorsDisabledByDoze) {
            EnforceDozeManager.setMotionSensorsEnabled(this, true)
            sensorsDisabledByDoze = false
        }
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "EnforceDoze Controller",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Manages Deep Doze transitions on screen-off and restoration on screen-on."
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, EnforceDozeService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle("EnforceDoze Active")
            .setContentText("Optimizing idle transitions on screen-off")
            .setOngoing(true)
            .addAction(0, "Disable", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "omnishizuku_enforcedoze"
        private const val NOTIFICATION_ID = 4202
        const val ACTION_STOP = "moe.shizuku.manager.labs.enforcedoze.STOP"

        fun sync(context: Context, enabled: Boolean) {
            val intent = Intent(context, EnforceDozeService::class.java)
            if (enabled) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } else {
                context.stopService(intent)
            }
        }
    }
}

/**
 * Automation / Tasker receiver for EnforceDoze.
 * Action: `com.krishna.omnishizuku.ACTION_ENFORCE_DOZE`
 * Extras: `enabled` (boolean), `force_idle_now` (boolean)
 */
class EnforceDozeAutomationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ENFORCE_DOZE) return
        if (intent.hasExtra("enabled")) {
            val enabled = intent.getBooleanExtra("enabled", false)
            EnforceDozeManager.updateConfig(context) { it.copy(enabled = enabled) }
            EnforceDozeService.sync(context, enabled)
        }
        if (intent.getBooleanExtra("force_idle_now", false)) {
            val pending = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    EnforceDozeManager.forceIdleNow(context)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_ENFORCE_DOZE = "com.krishna.omnishizuku.ACTION_ENFORCE_DOZE"
    }
}
