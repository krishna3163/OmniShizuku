package moe.shizuku.manager.essentials

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sameerasw.essentials.utils.battery.ChargingMode
import com.sameerasw.essentials.utils.battery.ChargingModeUtil
import com.sameerasw.essentials.utils.DeviceUtils
import moe.shizuku.manager.R
import java.util.concurrent.TimeUnit

object BatteryGuardPrefs {
    private const val PREFS = "battery_guard_prefs"
    private const val KEY_ENABLED = "guard_enabled"
    private const val KEY_LIMIT_PERCENT = "guard_limit_percent"
    private const val KEY_MAX_TEMP_C = "guard_max_temp_c"
    private const val KEY_LAST_ALERT_MS = "guard_last_alert_ms"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getLimitPercent(context: Context): Int = prefs(context).getInt(KEY_LIMIT_PERCENT, 80).coerceIn(60, 100)
    fun setLimitPercent(context: Context, percent: Int) {
        prefs(context).edit().putInt(KEY_LIMIT_PERCENT, percent.coerceIn(60, 100)).apply()
    }

    fun getMaxTempC(context: Context): Int = prefs(context).getInt(KEY_MAX_TEMP_C, 42).coerceIn(36, 48)
    fun setMaxTempC(context: Context, tempC: Int) {
        prefs(context).edit().putInt(KEY_MAX_TEMP_C, tempC.coerceIn(36, 48)).apply()
    }

    fun getLastAlertMs(context: Context, alert: String = ""): Long =
        prefs(context).getLong(if (alert.isEmpty()) KEY_LAST_ALERT_MS else "${KEY_LAST_ALERT_MS}_$alert", 0L)

    fun setLastAlertMs(context: Context, ms: Long, alert: String = "") {
        prefs(context).edit()
            .putLong(if (alert.isEmpty()) KEY_LAST_ALERT_MS else "${KEY_LAST_ALERT_MS}_$alert", ms)
            .apply()
    }
}

class BatteryGuardWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!BatteryGuardPrefs.isEnabled(applicationContext)) return Result.success()

        val stats = try {
            BatteryCenterEngine.getBatteryStats(applicationContext)
        } catch (_: Exception) {
            return Result.retry()
        }
        val limit = BatteryGuardPrefs.getLimitPercent(applicationContext)
        val maxTemp = BatteryGuardPrefs.getMaxTempC(applicationContext)

        if (stats.isCharging && stats.level >= limit) {
            val limitApplied = if (
                DeviceUtils.isGoogleDevice() && ChargingModeUtil.hasPermission(applicationContext)
            ) {
                runCatching {
                    ChargingModeUtil.setMode(applicationContext, ChargingMode.LIMITED)
                    ChargingModeUtil.getMode(applicationContext) == ChargingMode.LIMITED
                }.getOrDefault(false)
            } else {
                false
            }
            notifyIfNotCooldown(
                alert = "charge",
                title = "Charging Guard: ${stats.level}% reached",
                body = if (limitApplied) {
                    "Target limit ($limit%) reached. Pixel charging limit enabled; unplugging also preserves battery health."
                } else {
                    "Target limit ($limit%) reached. Unplug your charger to preserve battery health."
                }
            )
        }
        if (stats.temperatureCelsius >= maxTemp) {
            notifyIfNotCooldown(
                alert = "temperature",
                title = "Battery Temperature Alert: ${"%.1f".format(stats.temperatureCelsius)} °C",
                body = "Battery exceeded your ${maxTemp}°C threshold. Consider pausing fast charging."
            )
        }

        return Result.success()
    }

    private fun notifyIfNotCooldown(alert: String, title: String, body: String) {
        val now = System.currentTimeMillis()
        if (now - BatteryGuardPrefs.getLastAlertMs(applicationContext, alert) < ALERT_COOLDOWN_MS) return
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) return
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        val nm = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Battery Guard Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()
        try {
            nm.notify(if (alert == "charge") CHARGE_NOTIF_ID else TEMP_NOTIF_ID, notif)
            BatteryGuardPrefs.setLastAlertMs(applicationContext, now, alert)
        } catch (_: SecurityException) {
            return
        }
    }

    companion object {
        private const val WORK_NAME = "battery_guard_monitor"
        private const val CHANNEL_ID = "battery_guard_alerts"
        private const val CHARGE_NOTIF_ID = 4409
        private const val TEMP_NOTIF_ID = 4410
        private const val ALERT_COOLDOWN_MS = 30 * 60 * 1000L

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<BatteryGuardWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
