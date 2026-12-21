package moe.shizuku.manager.settings

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.shizuku.manager.R

class UsbDebuggingHideService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        // Keep a lock-screen restriction in force across a service restart. The saved journal is
        // still restored as soon as the device is unlocked or the restriction is turned off.
        if (!shouldKeepUsbDebuggingHiddenWhileLocked()) {
            UsbDebuggingHideManager.recoverFromCrashIfPending(this)
        }
        UsbDebuggingHideManager.dispatchEvent(UsbDebuggingEvent.StartMonitoring)
        watchJob = serviceScope.launch { watch() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always satisfy startForegroundService() contract on repeated starts.
        if (!runCatching { startAsForeground() }.isSuccess) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        watchJob?.cancel()
        val preserveLockscreenRestriction = shouldKeepUsbDebuggingHiddenWhileLocked()
        if (!preserveLockscreenRestriction) {
            UsbDebuggingHideManager.restore(applicationContext)
            UsbDebuggingHideManager.dispatchEvent(UsbDebuggingEvent.StopMonitoring)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun watch() {
        while (serviceScope.isActive) {
            val targets = runCatching { UsbDebuggingHideManager.targetPackages() }.getOrDefault(emptySet())
            val lockscreenRestriction = UsbDebuggingHideManager.isLockscreenRestrictionEnabled()
            if (targets.isEmpty() && !lockscreenRestriction) {
                if (UsbDebuggingHideManager.restore(this)) {
                    stopSelf()
                    return
                }
                delay(5_000)
                continue
            }

            val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
            if (targets.isNotEmpty() &&
                !(locked && lockscreenRestriction) &&
                !runCatching { UsbDebuggingHideManager.hasUsageAccess(this) }.getOrDefault(false)
            ) {
                if (UsbDebuggingHideManager.restore(this) && !lockscreenRestriction) {
                    stopSelf()
                    return
                }
                delay(5_000)
                continue
            }

            val foreground = if (!locked) {
                runCatching { foregroundPackage() }.getOrNull()
            } else {
                null
            }
            val shouldHide = UsbDebuggingStateMachine.shouldHide(
                isDeviceLocked = locked,
                lockscreenRestrictionEnabled = lockscreenRestriction,
                targetAppForeground = foreground != null && foreground in targets
            )
            val target = when {
                locked && lockscreenRestriction -> "lockscreen"
                shouldHide -> foreground
                else -> null
            }

            runCatching {
                if (shouldHide && target != null) {
                    val currentSnapshot = UsbDebuggingHideManager.snapshot
                    if (currentSnapshot.activeTargetPackage != target) {
                        UsbDebuggingHideManager.dispatchEvent(UsbDebuggingEvent.TargetAppForeground(target))
                    }
                    UsbDebuggingHideManager.hide(this, target)
                } else {
                    val currentSnapshot = UsbDebuggingHideManager.snapshot
                    if (currentSnapshot.isHidden ||
                        currentSnapshot.activeTargetPackage != null ||
                        UsbDebuggingHideManager.hasPendingRestore()
                    ) {
                        UsbDebuggingHideManager.dispatchEvent(UsbDebuggingEvent.TargetAppBackground)
                        UsbDebuggingHideManager.restore(this)
                    }
                }

            }
            delay(1_000)
        }
    }

    private fun shouldKeepUsbDebuggingHiddenWhileLocked(): Boolean =
        UsbDebuggingHideManager.isLockscreenRestrictionEnabled() &&
            getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun foregroundPackage(): String? {
        val now = System.currentTimeMillis()
        val stats = getSystemService(UsageStatsManager::class.java)
            ?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 24 * 60 * 60 * 1000L, now)
        return stats?.maxByOrNull { it.lastTimeUsed }
            ?.takeIf { now - it.lastTimeUsed < 24 * 60 * 60 * 1000L }
            ?.packageName
    }

    private fun startAsForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager?.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.usb_debugging_hide_notification_channel),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_adb_24dp)
            .setContentTitle(getString(R.string.usb_debugging_hide_notification_title))
            .setContentText(getString(R.string.usb_debugging_hide_notification_summary))
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    NOTIFICATION_ID,
                    Intent(this, UsbDebuggingHideActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .setOngoing(true)
            .setSilent(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val CHANNEL_ID = "usb_debugging_hide"
        private const val NOTIFICATION_ID = 1453

        fun refresh(context: Context) {
            val appContext = context.applicationContext
            if (UsbDebuggingHideManager.targetPackages().isEmpty() &&
                !UsbDebuggingHideManager.isLockscreenRestrictionEnabled() &&
                !UsbDebuggingHideManager.hasPendingRestore()
            ) {
                appContext.stopService(Intent(appContext, UsbDebuggingHideService::class.java))
                return
            }
            runCatching {
                ContextCompat.startForegroundService(
                    appContext,
                    Intent(appContext, UsbDebuggingHideService::class.java)
                )
            }
        }
    }
}
