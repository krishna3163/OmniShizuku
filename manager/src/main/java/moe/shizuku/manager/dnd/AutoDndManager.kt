package moe.shizuku.manager.dnd

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.runShellCommand
import org.json.JSONArray
import java.util.Calendar

/**
 * Persisted Auto DND state plus the two rule engines:
 *
 *  - **Schedule rules**: an enabled day mask and a start/end minute-of-day window. The window may
 *    cross midnight (e.g. 22:00 -> 07:00); [isScheduleActiveNow] and [nextBoundaryMillis] use the
 *    same arithmetic so the alarm and the state can never disagree.
 *  - **App rules**: when an app in [getTargetApps] becomes the foreground app the target zen mode
 *    is applied; leaving the app restores normal interruptions unless a schedule window is active.
 *
 * All zen-mode writes go through Shizuku (`cmd notification` / `settings put`). When the server is
 * not running the shell returns null and nothing is claimed to have happened.
 */
object AutoDndManager {

    private const val PREFS_NAME = "omnishizuku_autodnd"
    private const val KEY_ENABLED = "autodnd_enabled"
    private const val KEY_APPS = "autodnd_target_apps"
    private const val KEY_ZEN_MODE = "autodnd_target_zen_mode" // 1: Priority, 2: Total Silence, 3: Alarms only

    private const val KEY_APP_RULES = "autodnd_app_rules"
    private const val KEY_APP_ENGAGED = "autodnd_app_engaged"
    private const val KEY_LAST_FOREGROUND = "autodnd_last_foreground"

    private const val KEY_SCHEDULE_ENABLED = "autodnd_schedule_enabled"
    private const val KEY_SCHEDULE_START = "autodnd_schedule_start"
    private const val KEY_SCHEDULE_END = "autodnd_schedule_end"
    private const val KEY_SCHEDULE_DAYS = "autodnd_schedule_days"

    /** Bit 0 = Monday ... bit 6 = Sunday. */
    const val ALL_DAYS = 0b1111111
    const val WEEKDAYS = 0b0011111

    fun isEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getTargetZenMode(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_ZEN_MODE, 1)
    }

    fun setTargetZenMode(context: Context, mode: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_ZEN_MODE, mode).apply()
    }

    fun getTargetApps(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_APPS, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(jsonStr)
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                set.add(arr.getString(i))
            }
            set
        }.getOrDefault(emptySet())
    }

    fun setTargetApps(context: Context, apps: Set<String>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val arr = JSONArray()
        apps.forEach { arr.put(it) }
        prefs.edit().putString(KEY_APPS, arr.toString()).apply()
    }

    // ---- App rules -------------------------------------------------------------------------

    fun isAppRulesEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_APP_RULES, false)

    fun setAppRulesEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_APP_RULES, enabled).apply()
    }

    private fun isAppEngaged(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_APP_ENGAGED, false)

    private fun setAppEngaged(context: Context, engaged: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_APP_ENGAGED, engaged).apply()
    }

    /**
     * Called from the accessibility window-state callback. Cheap when rules are off: only two
     * preference reads before returning. The last package is remembered so repeated window
     * changes inside the same app do not re-run the shell commands.
     */
    suspend fun onForegroundPackage(context: Context, packageName: String) {
        if (packageName.isBlank()) return
        if (!isEnabled(context) || !isAppRulesEnabled(context)) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_LAST_FOREGROUND, null) == packageName) return
        prefs.edit().putString(KEY_LAST_FOREGROUND, packageName).apply()

        val watched = getTargetApps(context)
        val engaged = isAppEngaged(context)
        val isWatched = watched.contains(packageName)

        when {
            isWatched && !engaged -> {
                if (setZenMode(getTargetZenMode(context))) setAppEngaged(context, true)
            }
            !isWatched && engaged -> {
                // Do not lift the schedule's zen mode just because the app was closed.
                val scheduleHolds = getScheduleEnabled(context) && isScheduleActiveNow(context)
                if (!scheduleHolds) setZenMode(0)
                setAppEngaged(context, false)
            }
        }
    }

    // ---- Schedule rules --------------------------------------------------------------------

    fun getScheduleEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SCHEDULE_ENABLED, false)

    fun setScheduleEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SCHEDULE_ENABLED, enabled).apply()
    }

    fun getScheduleStartMinute(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SCHEDULE_START, 22 * 60)

    fun setScheduleStartMinute(context: Context, minuteOfDay: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_SCHEDULE_START, minuteOfDay.coerceIn(0, 1439)).apply()
    }

    fun getScheduleEndMinute(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SCHEDULE_END, 7 * 60)

    fun setScheduleEndMinute(context: Context, minuteOfDay: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_SCHEDULE_END, minuteOfDay.coerceIn(0, 1439)).apply()
    }

    fun getScheduleDays(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SCHEDULE_DAYS, ALL_DAYS)

    fun setScheduleDays(context: Context, mask: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_SCHEDULE_DAYS, mask and ALL_DAYS).apply()
    }

    /** Bit index for a [Calendar.DAY_OF_WEEK] value, or -1 when the day cannot be mapped. */
    fun dayBit(dayOfWeek: Int): Int = when (dayOfWeek) {
        Calendar.MONDAY -> 0
        Calendar.TUESDAY -> 1
        Calendar.WEDNESDAY -> 2
        Calendar.THURSDAY -> 3
        Calendar.FRIDAY -> 4
        Calendar.SATURDAY -> 5
        Calendar.SUNDAY -> 6
        else -> -1
    }

    /** True when [now] falls inside the configured window on an enabled day. */
    fun isScheduleActiveNow(context: Context, now: Calendar = Calendar.getInstance()): Boolean {
        val days = getScheduleDays(context)
        if (days == 0) return false
        val start = getScheduleStartMinute(context)
        val end = getScheduleEndMinute(context)
        if (start == end) return false

        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val todayBit = dayBit(now.get(Calendar.DAY_OF_WEEK))
        val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterdayBit = dayBit(yesterday.get(Calendar.DAY_OF_WEEK))

        val todayOn = todayBit >= 0 && (days and (1 shl todayBit)) != 0
        val yesterdayOn = yesterdayBit >= 0 && (days and (1 shl yesterdayBit)) != 0

        return if (start < end) {
            todayOn && minute >= start && minute < end
        } else {
            // Crosses midnight: the window opened on an enabled day and closes the next morning.
            (todayOn && minute >= start) || (yesterdayOn && minute < end)
        }
    }

    /**
     * Milliseconds from [nowMillis] to the next moment the schedule turns on or off, or null when
     * the schedule is off / has no days. Used by [AutoDndScheduler] to arm a single alarm.
     */
    fun nextBoundaryMillis(context: Context, nowMillis: Long = System.currentTimeMillis()): Long? {
        if (!getScheduleEnabled(context)) return null
        val days = getScheduleDays(context)
        if (days == 0) return null
        val start = getScheduleStartMinute(context)
        val end = getScheduleEndMinute(context)
        if (start == end) return null

        val duration = if (end > start) end - start else 1440 - start + end
        val base = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        var best: Long? = null
        for (offset in 0..7) {
            val day = (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            val bit = dayBit(day.get(Calendar.DAY_OF_WEEK))
            if (bit < 0 || (days and (1 shl bit)) == 0) continue

            val startAt = (day.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, start / 60)
                set(Calendar.MINUTE, start % 60)
            }.timeInMillis
            if (startAt > nowMillis && (best == null || startAt < best)) best = startAt

            val endAt = startAt + duration * 60_000L
            if (endAt > nowMillis && (best == null || endAt < best)) best = endAt
        }
        return best
    }

    /** Applies the current schedule state (target mode inside the window, off outside it). */
    suspend fun applyScheduleState(context: Context): Boolean {
        if (!isEnabled(context) || !getScheduleEnabled(context)) return false
        val target = if (isScheduleActiveNow(context)) getTargetZenMode(context) else 0
        return setZenMode(target)
    }

    // ---- Shell -----------------------------------------------------------------------------

    suspend fun getCurrentZenMode(): Int = withContext(Dispatchers.IO) {
        val out = runShellCommand("settings get global zen_mode")?.trim()
        out?.toIntOrNull() ?: 0
    }

    suspend fun setZenMode(mode: Int): Boolean = withContext(Dispatchers.IO) {
        val c1 = runShellCommand("cmd notification set_zen_mode $mode") != null
        val c2 = runShellCommand("settings put global zen_mode $mode") != null
        c1 || c2
    }
}
