package moe.shizuku.manager.essentials

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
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
import moe.shizuku.manager.essentials.protection.BatteryProtectionManager
import moe.shizuku.manager.essentials.protection.BatteryThresholdMonitor
import moe.shizuku.manager.essentials.protection.ProtectionStatus
import moe.shizuku.manager.R
import moe.shizuku.manager.ktx.isUserUnlockedCompat
import moe.shizuku.manager.utils.runShellCommand
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** What a guard alert is allowed to do: only say something, or also act where that is supported. */
enum class GuardMode {
    ALERT,
    PROTECTION
}

object BatteryGuardPrefs {
    private const val PREFS = "battery_guard_prefs"
    private const val KEY_ENABLED = "guard_enabled"
    private const val KEY_MODE = "guard_mode"
    private const val KEY_LIMIT_PERCENT = "guard_limit_percent"
    private const val KEY_MAX_TEMP_C = "guard_max_temp_c"
    private const val KEY_LOW_PERCENT = "guard_low_percent"
    private const val KEY_SLOW_WATTS = "guard_slow_watts"
    private const val KEY_ALERT_LOW = "guard_alert_low"
    private const val KEY_ALERT_FULL = "guard_alert_full"
    private const val KEY_ALERT_DISCONNECT = "guard_alert_disconnect"
    private const val KEY_ALERT_SLOW = "guard_alert_slow"
    private const val KEY_ALERT_OVERNIGHT = "guard_alert_overnight"
    private const val KEY_SAVER_AUTOMATION = "guard_saver_automation"
    private const val KEY_SAVER_PERCENT = "guard_saver_percent"
    private const val KEY_LAST_ALERT_MS = "guard_last_alert_ms"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getMode(context: Context): GuardMode =
        if (prefs(context).getInt(KEY_MODE, 0) == 1) GuardMode.PROTECTION else GuardMode.ALERT

    fun setMode(context: Context, mode: GuardMode) {
        prefs(context).edit().putInt(KEY_MODE, mode.ordinal).apply()
    }

    fun getLimitPercent(context: Context): Int = prefs(context).getInt(KEY_LIMIT_PERCENT, 80).coerceIn(60, 100)
    fun setLimitPercent(context: Context, percent: Int) {
        prefs(context).edit().putInt(KEY_LIMIT_PERCENT, percent.coerceIn(60, 100)).apply()
    }

    fun getMaxTempC(context: Context): Int = prefs(context).getInt(KEY_MAX_TEMP_C, 42).coerceIn(36, 48)
    fun setMaxTempC(context: Context, tempC: Int) {
        prefs(context).edit().putInt(KEY_MAX_TEMP_C, tempC.coerceIn(36, 48)).apply()
    }

    fun getLowPercent(context: Context): Int = prefs(context).getInt(KEY_LOW_PERCENT, 15).coerceIn(5, 30)
    fun setLowPercent(context: Context, percent: Int) {
        prefs(context).edit().putInt(KEY_LOW_PERCENT, percent.coerceIn(5, 30)).apply()
    }

    fun getSlowChargeWatts(context: Context): Int = prefs(context).getInt(KEY_SLOW_WATTS, 5).coerceIn(1, 30)
    fun setSlowChargeWatts(context: Context, watts: Int) {
        prefs(context).edit().putInt(KEY_SLOW_WATTS, watts.coerceIn(1, 30)).apply()
    }

    fun isAlertEnabled(context: Context, alert: String): Boolean =
        prefs(context).getBoolean(keyFor(alert), true)

    fun setAlertEnabled(context: Context, alert: String, enabled: Boolean) {
        prefs(context).edit().putBoolean(keyFor(alert), enabled).apply()
    }

    private fun keyFor(alert: String): String = when (alert) {
        "low" -> KEY_ALERT_LOW
        "full" -> KEY_ALERT_FULL
        "disconnect" -> KEY_ALERT_DISCONNECT
        "slow" -> KEY_ALERT_SLOW
        "overnight" -> KEY_ALERT_OVERNIGHT
        else -> KEY_ALERT_LOW
    }

    fun isSaverAutomationEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SAVER_AUTOMATION, false)

    fun setSaverAutomationEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SAVER_AUTOMATION, enabled).apply()
    }

    fun getSaverPercent(context: Context): Int = prefs(context).getInt(KEY_SAVER_PERCENT, 20).coerceIn(5, 50)
    fun setSaverPercent(context: Context, percent: Int) {
        prefs(context).edit().putInt(KEY_SAVER_PERCENT, percent.coerceIn(5, 50)).apply()
    }

    fun getLastAlertMs(context: Context, alert: String = ""): Long =
        prefs(context).getLong(if (alert.isEmpty()) KEY_LAST_ALERT_MS else "${KEY_LAST_ALERT_MS}_$alert", 0L)

    fun setLastAlertMs(context: Context, ms: Long, alert: String = "") {
        prefs(context).edit()
            .putLong(if (alert.isEmpty()) KEY_LAST_ALERT_MS else "${KEY_LAST_ALERT_MS}_$alert", ms)
            .apply()
    }
}

/** One charge, from the plug going in to it coming out. */
data class ChargeSession(
    val start: Long,
    val end: Long?,
    val startLevel: Int,
    val endLevel: Int,
    val mahAdded: Int,
    val peakWatts: Float,
    val peakTempC: Float
) {
    val durationMs: Long? get() = end?.let { it - start }
}

/** One periodic reading, kept so drain can be compared with the screen on and off. */
data class DrainSample(
    val at: Long,
    val level: Int,
    val charging: Boolean,
    val screenOn: Boolean
)

data class DrainRates(
    val screenOnPercentPerHour: Float?,
    val screenOffPercentPerHour: Float?,
    val samples: Int
) {
    /** Idle drain above 3%/h is what a phone with something stuck in the background looks like. */
    val idleIsHigh: Boolean get() = (screenOffPercentPerHour ?: 0f) > 3f
}

/**
 * The history behind the analytics: charge sessions, and the level at each check.
 *
 * Stored in shared preferences as JSON because that is what this app already uses for small
 * histories, and a new database for four numbers every fifteen minutes would be worse. Both lists
 * are capped: an unbounded log on a phone is a slow leak of its own.
 */
object BatteryAnalytics {
    private const val PREFS = "battery_analytics"
    private const val KEY_SESSIONS = "sessions"
    private const val KEY_SAMPLES = "samples"
    private const val KEY_SESSION_START = "session_start"
    private const val KEY_SESSION_LEVEL = "session_level"
    private const val KEY_SESSION_PEAK_W = "session_peak_w"
    private const val KEY_SESSION_PEAK_C = "session_peak_c"

    private const val MAX_SESSIONS = 40
    private const val MAX_SAMPLES = 200

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun recordSample(context: Context, stats: RealBatteryStats, screenOn: Boolean) {
        val store = prefs(context)
        val now = System.currentTimeMillis()

        if (stats.isCharging) {
            if (store.getLong(KEY_SESSION_START, 0L) == 0L) {
                store.edit()
                    .putLong(KEY_SESSION_START, now)
                    .putInt(KEY_SESSION_LEVEL, stats.level)
                    .putFloat(KEY_SESSION_PEAK_W, stats.powerWatts)
                    .putFloat(KEY_SESSION_PEAK_C, stats.temperatureCelsius)
                    .apply()
            } else {
                store.edit()
                    .putFloat(
                        KEY_SESSION_PEAK_W,
                        maxOf(store.getFloat(KEY_SESSION_PEAK_W, 0f), stats.powerWatts)
                    )
                    .putFloat(
                        KEY_SESSION_PEAK_C,
                        maxOf(store.getFloat(KEY_SESSION_PEAK_C, 0f), stats.temperatureCelsius)
                    )
                    .apply()
            }
        } else {
            val start = store.getLong(KEY_SESSION_START, 0L)
            if (start > 0L) {
                val startLevel = store.getInt(KEY_SESSION_LEVEL, stats.level)
                val added = ((stats.level - startLevel) * (stats.capacityMah ?: 0)) / 100
                appendSession(
                    context,
                    ChargeSession(
                        start = start,
                        end = now,
                        startLevel = startLevel,
                        endLevel = stats.level,
                        mahAdded = added.coerceAtLeast(0),
                        peakWatts = store.getFloat(KEY_SESSION_PEAK_W, 0f),
                        peakTempC = store.getFloat(KEY_SESSION_PEAK_C, 0f)
                    )
                )
                store.edit()
                    .remove(KEY_SESSION_START)
                    .remove(KEY_SESSION_LEVEL)
                    .remove(KEY_SESSION_PEAK_W)
                    .remove(KEY_SESSION_PEAK_C)
                    .apply()
            }
        }

        val samples = JSONArray(store.getString(KEY_SAMPLES, "[]"))
        samples.put(
            JSONObject()
                .put("at", now)
                .put("level", stats.level)
                .put("charging", stats.isCharging)
                .put("screenOn", screenOn)
        )
        val trimmed = JSONArray()
        val from = (samples.length() - MAX_SAMPLES).coerceAtLeast(0)
        for (index in from until samples.length()) trimmed.put(samples.get(index))
        store.edit().putString(KEY_SAMPLES, trimmed.toString()).apply()
    }

    private fun appendSession(context: Context, session: ChargeSession) {
        val store = prefs(context)
        val sessions = JSONArray(store.getString(KEY_SESSIONS, "[]"))
        sessions.put(
            JSONObject()
                .put("start", session.start)
                .put("end", session.end)
                .put("startLevel", session.startLevel)
                .put("endLevel", session.endLevel)
                .put("mah", session.mahAdded)
                .put("peakWatts", session.peakWatts.toDouble())
                .put("peakTempC", session.peakTempC.toDouble())
        )
        val trimmed = JSONArray()
        val from = (sessions.length() - MAX_SESSIONS).coerceAtLeast(0)
        for (index in from until sessions.length()) trimmed.put(sessions.get(index))
        store.edit().putString(KEY_SESSIONS, trimmed.toString()).apply()
    }

    fun sessions(context: Context): List<ChargeSession> {
        val raw = prefs(context).getString(KEY_SESSIONS, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                ChargeSession(
                    start = item.optLong("start"),
                    end = item.optLong("end").takeIf { it > 0 },
                    startLevel = item.optInt("startLevel"),
                    endLevel = item.optInt("endLevel"),
                    mahAdded = item.optInt("mah"),
                    peakWatts = item.optDouble("peakWatts").toFloat(),
                    peakTempC = item.optDouble("peakTempC").toFloat()
                )
            }.reversed()
        }.getOrDefault(emptyList())
    }

    fun samples(context: Context): List<DrainSample> {
        val raw = prefs(context).getString(KEY_SAMPLES, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                DrainSample(
                    at = item.optLong("at"),
                    level = item.optInt("level"),
                    charging = item.optBoolean("charging"),
                    screenOn = item.optBoolean("screenOn")
                )
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Percent per hour while the screen was on and while it was off.
     *
     * Only pairs of consecutive, discharging readings are used: a session that crossed a charge
     * would otherwise report the charge itself as negative drain.
     */
    fun drainRates(context: Context): DrainRates {
        val samples = samples(context)
        var onDrain = 0f
        var onHours = 0f
        var offDrain = 0f
        var offHours = 0f

        samples.zipWithNext { a, b ->
            if (a.charging || b.charging) return@zipWithNext
            val hours = (b.at - a.at) / 3_600_000f
            if (hours <= 0f || hours > 2f) return@zipWithNext
            val drop = (a.level - b.level).coerceAtLeast(0)
            if (b.screenOn) {
                onDrain += drop
                onHours += hours
            } else {
                offDrain += drop
                offHours += hours
            }
        }

        return DrainRates(
            screenOnPercentPerHour = if (onHours > 0f) onDrain / onHours else null,
            screenOffPercentPerHour = if (offHours > 0f) offDrain / offHours else null,
            samples = samples.size
        )
    }

    fun lastSample(context: Context): DrainSample? = samples(context).lastOrNull()

    /** Detects a sudden drop the fuel gauge could not have measured honestly. */
    fun calibrationWarning(context: Context): String? {
        val samples = samples(context).takeLast(12)
        val drop = samples.zipWithNext().mapNotNull { (a, b) ->
            val hours = (b.at - a.at) / 3_600_000f
            if (a.charging || b.charging || hours <= 0f || hours > 2f) null
            else (a.level - b.level) to hours
        }.maxByOrNull { it.first }
        return drop?.takeIf { it.first >= 15 && it.second < 0.5f }?.let {
            "Level fell ${it.first}% in under half an hour. That is faster than the battery can discharge; the gauge may be out of calibration."
        }
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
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

        val screenOn = runCatching {
            (applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager)
                ?.isInteractive == true
        }.getOrDefault(true)

        val previous = BatteryAnalytics.lastSample(applicationContext)
        BatteryAnalytics.recordSample(applicationContext, stats, screenOn)

        val limit = BatteryGuardPrefs.getLimitPercent(applicationContext)
        val maxTemp = BatteryGuardPrefs.getMaxTempC(applicationContext)
        val protection = BatteryGuardPrefs.getMode(applicationContext) == GuardMode.PROTECTION

        val (_, capability) = BatteryProtectionManager.detectRuntimeCapability(applicationContext)
        val evaluation = BatteryThresholdMonitor.evaluate(
            levelPercent = stats.level,
            isCharging = stats.isCharging,
            temperatureC = stats.temperatureCelsius,
            limitPercent = limit,
            maxTempC = maxTemp,
            lowPercent = BatteryGuardPrefs.getLowPercent(applicationContext),
            protectionRequested = protection,
            capability = capability
        )

        if (evaluation.shouldNotifyLimit) {
            val verifiedStatus = if (evaluation.shouldApplyLimitAction) {
                BatteryProtectionManager.tryApplyProtectionAndVerify(
                    context = applicationContext,
                    expectedMode = ChargingMode.LIMITED,
                    targetLimitPercent = limit
                )
            } else {
                capability.status
            }
            notifyIfNotCooldown(
                alert = "charge",
                title = "Charge limit: ${stats.level}% reached",
                body = when (verifiedStatus) {
                    ProtectionStatus.HARDWARE_PROTECTION_ACTIVE,
                    ProtectionStatus.SYSTEM_PROTECTION_ACTIVE ->
                        "Target limit ($limit%) reached (${verifiedStatus.label}). Charging was limited on this device."
                    ProtectionStatus.VERIFICATION_FAILED ->
                        "Target limit ($limit%) reached, but charging protection could not be verified. Please unplug."
                    ProtectionStatus.PERMISSION_REQUIRED ->
                        "Target limit ($limit%) reached. Grant Shizuku permission to enable system charging control, or unplug."
                    ProtectionStatus.MONITORING_ONLY,
                    ProtectionStatus.UNSUPPORTED_DEVICE ->
                        "Target limit ($limit%) reached (Monitoring Only). This device does not expose a verified charging-stop interface; please unplug."
                }
            )
        }

        if (stats.temperatureCelsius >= maxTemp) {
            notifyIfNotCooldown(
                alert = "temperature",
                title = "Battery temperature: ${"%.1f".format(stats.temperatureCelsius)} °C",
                body = "Battery exceeded your ${maxTemp}°C threshold. Pause fast charging or heavy use."
            )
        }

        if (BatteryGuardPrefs.isAlertEnabled(applicationContext, "low") &&
            !stats.isCharging && stats.level in 1..BatteryGuardPrefs.getLowPercent(applicationContext)
        ) {
            notifyIfNotCooldown(
                alert = "low",
                title = "Battery low: ${stats.level}%",
                body = "Charge soon. The phone will shut down when the level reaches zero."
            )
        }

        if (BatteryGuardPrefs.isAlertEnabled(applicationContext, "full") &&
            stats.isCharging && stats.level >= 100
        ) {
            notifyIfNotCooldown(
                alert = "full",
                title = "Battery full",
                body = "Charging is complete. Unplug the cable to avoid holding the battery at 100%."
            )
        }

        // Unplugging is a change of state, so the previous reading is what makes it detectable.
        if (BatteryGuardPrefs.isAlertEnabled(applicationContext, "disconnect") &&
            previous?.charging == true && !stats.isCharging
        ) {
            notifyIfNotCooldown(
                alert = "disconnect",
                title = "Charger disconnected",
                body = "The phone is running on battery at ${stats.level}%."
            )
        }

        if (BatteryGuardPrefs.isAlertEnabled(applicationContext, "slow") &&
            stats.isCharging && stats.level < limit &&
            stats.powerWatts > 0f &&
            stats.powerWatts < BatteryGuardPrefs.getSlowChargeWatts(applicationContext)
        ) {
            notifyIfNotCooldown(
                alert = "slow",
                title = "Slow charging: ${"%.1f".format(stats.powerWatts)} W",
                body = "Charging is below your ${BatteryGuardPrefs.getSlowChargeWatts(applicationContext)} W threshold. Check the cable, or the charger may be negotiating a lower rate because of heat."
            )
        }

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (BatteryGuardPrefs.isAlertEnabled(applicationContext, "overnight") &&
            stats.isCharging && stats.level >= 90 && (hour >= 22 || hour < 7)
        ) {
            notifyIfNotCooldown(
                alert = "overnight",
                title = "Charging overnight at ${stats.level}%",
                body = "The battery has been held near full charge overnight. Many phones delay the last 20% on their own; unplugging is still kinder to it."
            )
        }

        if (BatteryGuardPrefs.isSaverAutomationEnabled(applicationContext)) {
            val threshold = BatteryGuardPrefs.getSaverPercent(applicationContext)
            if (!stats.isCharging && stats.level <= threshold) {
                // Battery saver is a secure setting; the shell is the identity allowed to write it.
                runShellCommand("settings put global low_power 1")
                BatteryGuardPrefs.setLastAlertMs(applicationContext, System.currentTimeMillis(), "saver")
            }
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
            nm.notify(notificationId(alert), notif)
            BatteryGuardPrefs.setLastAlertMs(applicationContext, now, alert)
        } catch (_: SecurityException) {
            return
        } catch (_: IllegalStateException) {
            return
        }
    }

    private fun notificationId(alert: String): Int = CHARGE_NOTIF_ID +
        when (alert) {
            "charge" -> 0
            "temperature" -> 1
            "low" -> 2
            "full" -> 3
            "disconnect" -> 4
            "slow" -> 5
            "overnight" -> 6
            else -> 7
        }

    companion object {
        private const val WORK_NAME = "battery_guard_monitor"
        private const val CHANNEL_ID = "battery_guard_alerts"
        private const val CHARGE_NOTIF_ID = 4409
        private const val ALERT_COOLDOWN_MS = 30 * 60 * 1000L

        fun schedule(context: Context) {
            if (!context.isUserUnlockedCompat()) return
            val request = PeriodicWorkRequestBuilder<BatteryGuardWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            if (!context.isUserUnlockedCompat()) return
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
