// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import moe.shizuku.manager.R
import java.util.Calendar

/**
 * Coordinates background behavior for Ghost Network Controller:
 * - Ongoing status notification with elapsed chronometer and "Turn off" action
 * - AlarmManager scheduling for auto turn-off and recurring schedule windows
 * - Refreshing the Quick Settings tile and Home screen widget
 */
object GhostBackgroundController {
    const val CHANNEL_ID = "ghost_mode_status"
    const val NOTIFICATION_ID = 9410

    const val ACTION_INTERNAL_TURN_OFF = "moe.shizuku.manager.ghost.INTERNAL_TURN_OFF"
    const val ACTION_AUTO_OFF_ALARM = "moe.shizuku.manager.ghost.AUTO_OFF_ALARM"
    const val ACTION_SCHEDULE_ALARM = "moe.shizuku.manager.ghost.SCHEDULE_ALARM"
    const val ACTION_WIDGET_TOGGLE = "moe.shizuku.manager.ghost.WIDGET_TOGGLE"

    private const val REQ_NOTIF_TURN_OFF = 9411
    private const val REQ_AUTO_OFF_ALARM = 9412
    private const val REQ_SCHEDULE_ALARM = 9413
    private const val REQ_OPEN_APP = 9414

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Ghost Mode Status",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows when Ghost Mode is active with a quick Turn off action."
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    fun updateStatusNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val isOn = GhostShellEngine.getIsOn(context)
        val enabled = GhostShellEngine.isStatusNotifEnabled(context)
        if (!isOn || !enabled) {
            nm.cancel(NOTIFICATION_ID)
            return
        }
        ensureNotificationChannel(context)
        val snap = GhostShellEngine.getSnapshot(context)
        val startMs = snap?.appliedAtMs?.takeIf { it > 0L } ?: System.currentTimeMillis()

        val turnOffIntent = Intent(context, GhostAutomationReceiver::class.java).apply {
            action = ACTION_INTERNAL_TURN_OFF
        }
        val turnOffPending = PendingIntent.getBroadcast(
            context,
            REQ_NOTIF_TURN_OFF,
            turnOffIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val contentPending = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                REQ_OPEN_APP,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ghost_lab)
            .setContentTitle("Ghost Mode is active")
            .setContentText("Incoming calls paused. Mobile data stays on.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setWhen(startMs)
            .setUsesChronometer(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Turn off", turnOffPending)
            .apply { if (contentPending != null) setContentIntent(contentPending) }
            .build()

        runCatching { nm.notify(NOTIFICATION_ID, notification) }
    }

    fun scheduleAutoOff(context: Context, triggerAtMs: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_AUTO_OFF_ALARM,
            Intent(context, GhostAutomationReceiver::class.java).apply { action = ACTION_AUTO_OFF_ALARM },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (triggerAtMs <= System.currentTimeMillis()) {
            am.cancel(pi)
            return
        }
        setAlarmCompat(am, triggerAtMs, pi)
    }

    fun cancelAutoOff(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_AUTO_OFF_ALARM,
            Intent(context, GhostAutomationReceiver::class.java).apply { action = ACTION_AUTO_OFF_ALARM },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    fun scheduleNextWindowAlarm(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_SCHEDULE_ALARM,
            Intent(context, GhostAutomationReceiver::class.java).apply { action = ACTION_SCHEDULE_ALARM },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val windows = GhostShellEngine.getSchedules(context).filter { it.enabled }
        if (windows.isEmpty()) {
            am.cancel(pi)
            return
        }
        val nextMs = computeNextBoundaryMs(windows, nowMs)
        if (nextMs == null) {
            am.cancel(pi)
            return
        }
        setAlarmCompat(am, nextMs, pi)
    }

    fun findActiveScheduleWindow(context: Context, nowMs: Long = System.currentTimeMillis()): GhostScheduleWindow? {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val dayOfWeek = calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return GhostShellEngine.getSchedules(context).firstOrNull { window ->
            GhostNetworkManager.isScheduleWindowActive(window, dayOfWeek, hour, minute)
        }
    }

    fun notifyStateChanged(context: Context) {
        updateStatusNotification(context)
        GhostNetworkWidgetProvider.updateAll(context)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, GhostNetworkTileService::class.java)
                )
            }
        }
    }

    private fun setAlarmCompat(am: AlarmManager, triggerAtMs: Long, pi: PendingIntent) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }
        }.onFailure {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi) }
        }
    }

    private fun calendarDayToIso(calendarDay: Int): Int = when (calendarDay) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        else -> 7
    }

    internal fun computeNextBoundaryMs(windows: List<GhostScheduleWindow>, nowMs: Long): Long? {
        var earliest: Long? = null
        val baseCal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        for (w in windows) {
            for (dayOffset in 0..7) {
                val dayCal = (baseCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, dayOffset) }
                val isoDay = calendarDayToIso(dayCal.get(Calendar.DAY_OF_WEEK))
                if (isoDay in w.dayValues) {
                    val startMs = (dayCal.clone() as Calendar).apply {
                        set(Calendar.HOUR_OF_DAY, w.startHour)
                        set(Calendar.MINUTE, w.startMinute)
                    }.timeInMillis
                    if (startMs > nowMs && (earliest == null || startMs < earliest)) {
                        earliest = startMs
                    }
                    val endCal = (dayCal.clone() as Calendar).apply {
                        if (w.isOvernight) add(Calendar.DAY_OF_YEAR, 1)
                        set(Calendar.HOUR_OF_DAY, w.endHour)
                        set(Calendar.MINUTE, w.endMinute)
                    }
                    val endMs = endCal.timeInMillis
                    if (endMs > nowMs && (earliest == null || endMs < earliest)) {
                        earliest = endMs
                    }
                }
            }
        }
        return earliest
    }
}
