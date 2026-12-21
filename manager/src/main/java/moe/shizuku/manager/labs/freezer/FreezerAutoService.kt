package moe.shizuku.manager.labs.freezer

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
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.labs.common.LabOperationResult

/**
 * Background lifecycle-managed service for App Freezer automation:
 * - Screen-off delayed freezing
 * - Charging bypass
 * - Critical/alarm/messaging/navigation/user exclusions
 * - Quick notification action to pause/disable automation
 */
class FreezerAutoService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pendingFreezeJob: Job? = null
    private var screenReceiver: BroadcastReceiver? = null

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
                    Intent.ACTION_SCREEN_OFF -> scheduleScreenOffFreeze()
                    Intent.ACTION_SCREEN_ON -> {
                        pendingFreezeJob?.cancel()
                        pendingFreezeJob = null
                    }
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
                startForeground(
                    NOTIFICATION_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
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
        if (intent?.action == ACTION_STOP_AUTO_FREEZER) {
            FreezerRepository.updateState(this) {
                it.copy(autoConfig = it.autoConfig.copy(enabled = false))
            }
            stopSelf()
            return START_NOT_STICKY
        }
        val config = FreezerRepository.loadState(this).autoConfig
        if (!config.enabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        pendingFreezeJob?.cancel()
        screenReceiver?.let { runCatching { unregisterReceiver(it) } }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun scheduleScreenOffFreeze() {
        val config = FreezerRepository.loadState(this).autoConfig
        if (!config.enabled || !config.freezeOnScreenOff) return
        pendingFreezeJob?.cancel()
        pendingFreezeJob = scope.launch {
            delay(config.screenOffDelaySeconds.coerceIn(0, 3600) * 1000L)
            if (config.skipWhileCharging && isCharging()) return@launch
            val targets = filterAutoFreezeTargets(this@FreezerAutoService, config)
            for (pkg in targets) {
                FreezerRepository.freezePackage(this@FreezerAutoService, pkg)
            }
        }
    }

    private fun isCharging(): Boolean {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "App Freezer Automation",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Active while automatic screen-off freezing is enabled."
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, FreezerAutoService::class.java).apply {
            action = ACTION_STOP_AUTO_FREEZER
        }
        val stopPending = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle("App Freezer Automation Active")
            .setContentText("Monitoring screen-off freeze rules")
            .setOngoing(true)
            .addAction(0, "Disable", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "omnishizuku_freezer_auto"
        private const val NOTIFICATION_ID = 4201
        const val ACTION_STOP_AUTO_FREEZER = "moe.shizuku.manager.labs.freezer.STOP_AUTO"

        fun sync(context: Context, enabled: Boolean) {
            val intent = Intent(context, FreezerAutoService::class.java)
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

        fun filterAutoFreezeTargets(context: Context, config: FreezerAutoConfig): List<String> {
            return config.targetPackages.filter { pkg ->
                if (pkg == context.packageName) return@filter false
                if (pkg in config.excludedPackages) return@filter false
                if (ProtectedSystemPackages.isCritical(pkg, context.packageName)) return@filter false
                if (config.excludeAlarmApps && pkg in ProtectedSystemPackages.ALARM_PACKAGES) return@filter false
                if (config.excludeMessagingApps && pkg in ProtectedSystemPackages.MESSAGING_PACKAGES) return@filter false
                if (config.excludeNavigationApps && pkg in ProtectedSystemPackages.NAVIGATION_PACKAGES) return@filter false
                true
            }
        }
    }
}

/**
 * Trampoline Activity for pinned home-screen shortcuts:
 * - Defrost & Launch a frozen app
 * - Freeze a configured app group
 */
class FreezerShortcutActivity : ComponentActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = intent?.action
        val pkg = intent?.getStringExtra(EXTRA_PACKAGE_NAME)
        val groupId = intent?.getStringExtra(EXTRA_GROUP_ID)

        scope.launch {
            val message = when (action) {
                ACTION_DEFROST_AND_LAUNCH -> {
                    if (pkg.isNullOrBlank()) {
                        "Missing package name"
                    } else {
                        when (val res = FreezerRepository.defrostAndLaunch(this@FreezerShortcutActivity, pkg)) {
                            is LabOperationResult.Success -> res.message
                            is LabOperationResult.Failure -> res.message
                        }
                    }
                }
                ACTION_FREEZE_GROUP -> {
                    val state = FreezerRepository.loadState(this@FreezerShortcutActivity)
                    val group = state.customGroups.firstOrNull { it.id == groupId }
                    if (group == null) {
                        "Group not found"
                    } else {
                        var count = 0
                        for (target in group.packages) {
                            if (!ProtectedSystemPackages.isCritical(target, packageName)) {
                                if (FreezerRepository.freezePackage(this@FreezerShortcutActivity, target) is LabOperationResult.Success) {
                                    count++
                                }
                            }
                        }
                        "Froze $count app(s) in ${group.name}"
                    }
                }
                else -> "Unsupported freezer shortcut"
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(this@FreezerShortcutActivity, message, Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_DEFROST_AND_LAUNCH = "moe.shizuku.manager.labs.freezer.DEFROST_AND_LAUNCH"
        const val ACTION_FREEZE_GROUP = "moe.shizuku.manager.labs.freezer.FREEZE_GROUP"
        const val EXTRA_PACKAGE_NAME = "package_name"
        const val EXTRA_GROUP_ID = "group_id"
    }
}
