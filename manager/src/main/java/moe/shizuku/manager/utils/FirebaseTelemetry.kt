package moe.shizuku.manager.utils

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.ShizukuSettings
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Exception wrapper used when forwarding `Diag.error` calls without an explicit Throwable to Crashlytics. */
class NonFatalDiagException(message: String) : RuntimeException(message)

/**
 * Coordinates automatic Firebase Crashlytics and Firebase Analytics reporting for crashes,
 * runtime errors (`Diag.error`), and diagnostic breadcrumbs (`Diag.warn` / `Diag.error`).
 */
object FirebaseTelemetry {

    private const val TAG = "FirebaseTelemetry"
    private const val PREFS_CRASH = "crash_reporter"
    private const val KEY_PENDING_CRASH = "pending_crash"
    private const val KEY_PENDING_STACK = "pending_crash_stack"
    private const val NON_FATAL_COOLDOWN_MS = 5 * 60 * 1000L
    private const val MAX_SESSION_NON_FATALS = 25

    @Volatile
    private var initialized = false

    private val recentNonFatals = ConcurrentHashMap<String, Long>()
    private val sessionNonFatalCount = AtomicInteger(0)

    fun init(context: Context) {
        val appContext = context.applicationContext ?: context
        val enabled = ShizukuSettings.isCrashReportsEnabled()
        runCatching {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.setCrashlyticsCollectionEnabled(enabled)
            crashlytics.setCustomKey("app_version", BuildConfig.VERSION_NAME)
            crashlytics.setCustomKey("version_code", BuildConfig.VERSION_CODE)
            crashlytics.setCustomKey("android_sdk", Build.VERSION.SDK_INT)
            crashlytics.setCustomKey("device_model", "${Build.MANUFACTURER} ${Build.MODEL}")
            crashlytics.setCustomKey("shizuku_running", ShizukuStateMachine.isRunning())
            if (enabled) {
                crashlytics.sendUnsentReports()
            }
            FirebaseAnalytics.getInstance(appContext).setAnalyticsCollectionEnabled(enabled)
            initialized = true
        }.onFailure { err ->
            Log.w(TAG, "Firebase initialization skipped/failed", err)
        }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        ShizukuSettings.setCrashReportsEnabled(enabled)
        ShizukuSettings.setCrashReportsConsentPrompted(true)
        val appContext = context.applicationContext ?: context
        runCatching {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(enabled)
            FirebaseAnalytics.getInstance(appContext).setAnalyticsCollectionEnabled(enabled)
            if (enabled) {
                FirebaseCrashlytics.getInstance().sendUnsentReports()
            }
            initialized = true
        }.onFailure { err ->
            Log.w(TAG, "Failed updating Firebase collection state", err)
        }
    }

    fun onDiagLog(level: Char, tag: String, cleanMessage: String, throwable: Throwable?) {
        if (!initialized || !ShizukuSettings.isCrashReportsEnabled()) return
        if (level != 'W' && level != 'E') return

        runCatching {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.log("$level/$tag: $cleanMessage")
            if (level == 'E' && tag != "ShizukuCrash" && shouldRecordNonFatal(tag, cleanMessage)) {
                crashlytics.setCustomKey("shizuku_running", ShizukuStateMachine.isRunning())
                crashlytics.setCustomKey("last_error_tag", tag)
                crashlytics.recordException(
                    throwable ?: NonFatalDiagException("[$tag] $cleanMessage")
                )
            }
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

        if (!ShizukuSettings.isCrashReportsEnabled()) return

        runCatching {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.setCustomKey("crash_thread", thread.name)
            crashlytics.setCustomKey("shizuku_running", ShizukuStateMachine.isRunning())
            crashlytics.log("FATAL/${thread.name}: ${throwable.javaClass.name}: ${throwable.message}")
            crashlytics.recordException(throwable)
            crashlytics.sendUnsentReports()
        }
        logEvent(context, "app_crash_captured") {
            putString("exception", throwable.javaClass.simpleName)
            putString("thread", thread.name)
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
        if (!initialized || !ShizukuSettings.isCrashReportsEnabled()) return
        runCatching {
            val bundle = Bundle().apply(params)
            FirebaseAnalytics.getInstance(context.applicationContext ?: context).logEvent(name, bundle)
        }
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
