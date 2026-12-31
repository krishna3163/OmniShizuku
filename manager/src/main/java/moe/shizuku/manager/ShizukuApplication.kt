package moe.shizuku.manager

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.work.Configuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.topjohnwu.superuser.Shell
import moe.shizuku.manager.ktx.logd
import moe.shizuku.manager.ktx.isUserUnlockedCompat
import moe.shizuku.manager.utils.FirebaseTelemetry
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.core.util.BuildUtils.atLeast30
import rikka.material.app.LocaleDelegate

val application: ShizukuApplication
    get() = ShizukuApplication.application

class ShizukuApplication : Application(), Configuration.Provider {

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        Companion.application = this
        Companion.appContext = this
    }

    companion object {

        lateinit var application: ShizukuApplication
            private set

        lateinit var appContext: Context
            private set

        private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        init {
            logd("ShizukuApplication", "init")

            Shell.setDefaultBuilder(Shell.Builder.create().setFlags(Shell.FLAG_REDIRECT_STDERR))
            if (Build.VERSION.SDK_INT >= 28) {
                HiddenApiBypass.setHiddenApiExemptions("")
            }
        }
    }

    private fun init(context: Context?) {
        ShizukuSettings.initialize(context)
        LocaleDelegate.defaultLocale = ShizukuSettings.getLocale()
        // Value 3 is a legacy "follow system" constant once shipped in
        // night_mode_value; AppCompat only understands -1/1/2. Normalize once
        // at startup so devices that stored 3 get real FOLLOW_SYSTEM.
        val nightMode = when (ShizukuSettings.getNightMode()) {
            AppCompatDelegate.MODE_NIGHT_YES,
            AppCompatDelegate.MODE_NIGHT_NO,
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM -> ShizukuSettings.getNightMode()
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(nightMode)
    }

    override fun onCreate() {
        super.onCreate()
        application = this
        appContext = applicationContext
        init(this)

        // Capture the handler installed before ours so original crash delivery stays intact.
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (thread.name == "MLHandler" && throwable is NullPointerException) {
                Log.w("ShizukuCrash", "Suppressed non-fatal MLHandler NPE", throwable)
                return@setDefaultUncaughtExceptionHandler
            }
            Log.e("ShizukuCrash", "Uncaught exception", throwable)
            runCatching { FirebaseTelemetry.recordFatalCrash(this, thread, throwable) }
            runCatching {
                moe.shizuku.manager.utils.CrashReporter.capture(this, thread, throwable)
            }
            runCatching { previousHandler?.uncaughtException(thread, throwable) }
        }

        FirebaseTelemetry.init(this)

        // Shizuku may become available after the boot receiver ran. Re-apply persisted
        // per-plugin force-dark settings when its privileged binder is received.
        rikka.shizuku.Shizuku.addBinderReceivedListenerSticky {
            kotlin.concurrent.thread(name = "plugin-force-dark-restore") {
                runCatching {
                    moe.shizuku.manager.feature.plugin.PluginSettingsStore
                        .reapplySavedSettings(this@ShizukuApplication.applicationContext)
                }
            }
        }

        moe.shizuku.manager.service.WatchdogManager.init(this)
        moe.shizuku.manager.notifications.NotificationLifecycleOwner.init(this)
        registerActivityLifecycleCallbacks(moe.shizuku.manager.security.AuthManager)
        moe.shizuku.manager.receiver.UserUnlockedStarter.registerIfLocked(this)

        // Restore pending assistant settings immediately on a dedicated coroutine so
        // unrelated startup work cannot widen the overwrite window.
        startupScope.launch {
            runCatching { moe.shizuku.manager.manage.Activities.restorePending() }
                .onFailure { Log.w("ShizukuApplication", "Failed to restore pending assistant settings", it) }
        }

        // Defer disk I/O, WorkManager SQLite init, Binder IPC, and non-critical module
        // initialization off the main thread onto the shared background scope to keep cold startup fast.
        startupScope.launch {
            if (atLeast30) {
                runCatching { System.loadLibrary("adb") }
                    .onFailure { Log.w("ShizukuApplication", "Failed to preload libadb", it) }
            }
            if (isUserUnlockedCompat()) {
                runCatching {
                    io.sentry.android.core.SentryAndroid.init(this@ShizukuApplication) { options ->
                        if (options.release.isNullOrBlank()) {
                            options.release = "${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"
                        }
                        if (options.environment.isNullOrBlank()) {
                            options.environment = BuildConfig.BUILD_CHANNEL.lowercase(java.util.Locale.ROOT)
                        }
                    }
                }.onFailure { Log.w("ShizukuApplication", "SentryAndroid init failed", it) }
            }
            runCatching { moe.shizuku.manager.service.WatchdogManager.reconcileService(this@ShizukuApplication) }
            runCatching { moe.shizuku.manager.service.SheveryNotificationManager.setup(this@ShizukuApplication) }
            runCatching { moe.shizuku.manager.service.StartupNotificationManager.setup(this@ShizukuApplication) }
            runCatching { moe.shizuku.manager.module.update.SheveryAutoUpdateWorker.maybeSchedule(this@ShizukuApplication) }
            runCatching {
                if (ShizukuSettings.getWatchdog() && isUserUnlockedCompat()) {
                    moe.shizuku.manager.service.WatchdogService.start(this@ShizukuApplication)
                }
            }
            runCatching { moe.shizuku.manager.receiver.WatchdogAlarmReceiver.schedule(this@ShizukuApplication) }
            runCatching { ShizukuSettings.updateBootReceiver(this@ShizukuApplication) }
            if (isUserUnlockedCompat()) {
                runCatching { moe.shizuku.manager.worker.AdbNetworkObserver.register(this@ShizukuApplication) }
            }
            runCatching { getExternalFilesDir(null)?.mkdirs() }
            runCatching { getExternalMediaDirs()?.firstOrNull()?.mkdirs() }
            runCatching { moe.shizuku.manager.legacy.LegacyRishCompatibilityManager.init(this@ShizukuApplication) }
                .onFailure { Log.w("ShizukuApplication", "Legacy Rish compatibility init failed", it) }
            runCatching {
                if (moe.shizuku.manager.manage.Hiding.isActive() || moe.shizuku.manager.manage.ForceDark.hasWorkToDo()) {
                    moe.shizuku.manager.service.HidingWatchService.refresh(this@ShizukuApplication)
                }
            }
        }
    }

}
