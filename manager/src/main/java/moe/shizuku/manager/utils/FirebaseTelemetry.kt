package moe.shizuku.manager.utils

import android.content.Context
import android.os.Bundle
import android.util.Log
import moe.shizuku.manager.ShizukuSettings
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Exception wrapper used when recording non-fatal `Diag.error` calls locally. */
class NonFatalDiagException(message: String) : RuntimeException(message)

/**
 * Local-only, privacy-respecting crash and diagnostic capture helper.
 *
 * Keeps crash summaries and non-fatal diagnostics strictly on-device (never bundled with
 * Google Firebase Crashlytics/Analytics or third-party telemetry SDKs) so the user can
 * inspect or share them manually via Gmail or GitHub bug reports.
 */
object FirebaseTelemetry {

    private const val TAG = "LocalCrashCapture"
    private const val PREFS_CRASH = "crash_reporter"
    private const val KEY_PENDING_CRASH = "pending_crash"
    private const val KEY_PENDING_STACK = "pending_crash_stack"
    private const val KEY_LAST_NON_FATAL = "last_non_fatal"
    private const val NON_FATAL_COOLDOWN_MS = 5 * 60 * 1000L
    private const val MAX_SESSION_NON_FATALS = 25

    @Volatile
    private var appContextRef: Context? = null

    private val recentNonFatals = ConcurrentHashMap<String, Long>()
    private val sessionNonFatalCount = AtomicInteger(0)

    fun init(context: Context) {
        appContextRef = context.applicationContext ?: context
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        appContextRef = context.applicationContext ?: context
        ShizukuSettings.setCrashReportsEnabled(enabled)
        ShizukuSettings.setCrashReportsConsentPrompted(true)
        if (!enabled) {
            runCatching {
                (appContextRef ?: context).getSharedPreferences(PREFS_CRASH, Context.MODE_PRIVATE)
                    .edit()
                    .remove(KEY_LAST_NON_FATAL)
                    .apply()
            }
        }
    }

    fun onDiagLog(level: Char, tag: String, cleanMessage: String, throwable: Throwable?) {
        val ctx = appContextRef ?: return
        if (!ShizukuSettings.isCrashReportsEnabled()) return
        if (level != 'E') return
        if (tag == "ShizukuCrash" || !shouldRecordNonFatal(tag, cleanMessage)) return

        runCatching {
            val detail = throwable?.let { "${it.javaClass.simpleName}: ${it.message}" } ?: cleanMessage
            ctx.getSharedPreferences(PREFS_CRASH, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_NON_FATAL, "[$tag] ${detail.take(500)}")
                .apply()
        }
    }

    fun recordFatalCrash(context: Context, thread: Thread, throwable: Throwable) {
        val stack = Log.getStackTraceString(throwable)
        runCatching {
            context.getSharedPreferences(PREFS_CRASH, Context.MODE_PRIVATE).edit()
                .putString(KEY_PENDING_CRASH, "${throwable.javaClass.simpleName}: ${throwable.message}")
                .putString(KEY_PENDING_STACK, stack.take(4000))
                .apply()
        }
    }

    fun readPendingCrashSummary(context: Context): String? =
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_CRASH, Context.MODE_PRIVATE)
            val headline = prefs.getString(KEY_PENDING_CRASH, null)?.takeIf { it.isNotBlank() }
                ?: return@runCatching null
            val stack = prefs.getString(KEY_PENDING_STACK, null)?.takeIf { it.isNotBlank() }
            if (stack != null) "$headline\n$stack" else headline
        }.getOrNull()

    fun logEvent(context: Context, name: String, params: Bundle.() -> Unit = {}) {
        // Intentionally a privacy-preserving local no-op: no third-party analytics SDKs.
        Bundle().apply(params)
    }

    internal fun shouldRecordNonFatal(
        tag: String,
        message: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (sessionNonFatalCount.get() >= MAX_SESSION_NON_FATALS) return false
        val key = "$tag:${message.take(80)}"
        val prev = recentNonFatals[key]
        if (prev != null && nowMs - prev < NON_FATAL_COOLDOWN_MS) return false
        recentNonFatals[key] = nowMs
        sessionNonFatalCount.incrementAndGet()
        return true
    }

    internal fun resetRateLimiterForTests() {
        recentNonFatals.clear()
        sessionNonFatalCount.set(0)
    }
}
