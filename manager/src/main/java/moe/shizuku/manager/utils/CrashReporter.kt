package moe.shizuku.manager.utils

import android.content.Context
import android.content.Intent
import android.os.Process
import moe.shizuku.manager.settings.CrashReportActivity

object CrashReporter {
    private const val PREFS = "omnishizuku_crash"
    private const val CRASH_TIMES = "recent_crash_times"
    private const val WINDOW_MS = 30_000L
    private const val MAX_RESTARTS = 3

    fun capture(context: Context, thread: Thread, throwable: Throwable) {
        Diag.error("ShizukuCrash", "Uncaught exception on ${thread.name}", throwable)

        val intent = Intent(context, CrashReportActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            putExtra(CrashReportActivity.EXTRA_ALLOW_RESTART, canRestart(context))
        }
        context.startActivity(intent)
    }

    fun restart(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        if (launch != null) {
            launch.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            context.startActivity(launch)
        }
        Process.killProcess(Process.myPid())
    }

    fun stop() {
        Process.killProcess(Process.myPid())
    }

    private fun canRestart(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val recent = prefs.getString(CRASH_TIMES, "")
            ?.split(',')
            ?.mapNotNull { it.toLongOrNull() }
            ?.filter { now - it in 0 until WINDOW_MS }
            .orEmpty()
            .toMutableList()
        recent.add(now)
        prefs.edit().putString(CRASH_TIMES, recent.joinToString(",")).apply()
        return recent.size < MAX_RESTARTS
    }
}
