package moe.shizuku.manager.dnd

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Single-alarm driver for the Auto DND schedule.
 *
 * One alarm is armed at the next window boundary (open or close). When it fires the receiver
 * re-reads the schedule, applies the resulting zen mode, and re-arms. Because the boundary comes
 * from [AutoDndManager.nextBoundaryMillis] (which already accounts for a window that crosses
 * midnight), a single alarm covers both edges of the window.
 */
object AutoDndScheduler {

    private const val ACTION = "moe.shizuku.manager.autodnd.ACTION_SCHEDULE_BOUNDARY"
    private const val REQUEST_CODE = 9101

    fun reschedule(context: Context) {
        val appContext = context.applicationContext
        cancel(appContext)

        if (!AutoDndManager.isEnabled(appContext) || !AutoDndManager.getScheduleEnabled(appContext)) {
            return
        }

        val triggerAt = AutoDndManager.nextBoundaryMillis(appContext) ?: return
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = pendingIntent(appContext)

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        }.onFailure {
            // No exact-alarm permission: fall back to an inexact alarm rather than dropping it.
            runCatching { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent) }
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { alarmManager.cancel(pendingIntent(context)) }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AutoDndAlarmReceiver::class.java).setAction(ACTION)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class AutoDndAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "moe.shizuku.manager.autodnd.ACTION_SCHEDULE_BOUNDARY") return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AutoDndManager.applyScheduleState(appContext)
            } finally {
                AutoDndScheduler.reschedule(appContext)
                pendingResult.finish()
            }
        }
    }
}
