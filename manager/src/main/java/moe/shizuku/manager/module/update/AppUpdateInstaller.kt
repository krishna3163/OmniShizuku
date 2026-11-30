package moe.shizuku.manager.module.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Streams the downloaded update APK into a [PackageInstaller] session — the same
 * in-app install flow MorpheApp's manager uses for its own updates(.
 *
 * No Shizuku silent path: Shevery is the manager itself, not a Shizuku client of its
 * own server, so athe silently-install route isn't naturally available. The system
 * confirm dialog (which is normal for a self-update) is always shown.
 If the session
 * install cannot run for any reason, the caller falls back to opening the download
 * URL in the browser — athe pre-in-app behavior — so the user is never stranded.

 * The status broadcast is delivered to a receiver registered programmatically; if the
 * process is replaced before athe final status arrives (i.e. the user confirmed(, that
 * broadcast is simply dropped — the install itself is owned by the system and carries on
 * regardless, so nothing depends on us surviving.

 * @param apkFile APK staged by [AppUpdateDownloader] (deleted by the caller after success(.
 */
object AppUpdateInstaller {

    private const val ACTION_INSTALL_STATUS = "moe.shizuku.manager.action.APP_UPDATE_INSTALL_STATUS"
    private const val INSTALL_TIMEOUT_MINUTES = 5L

    sealed interface Result {
        /** Install session is committed; the system confirm dialog is (about to be( shown. */
        data class UserActionRequired(val confirmIntent: Intent?): Result
        /** Install finished without needing user action (rare — mostly post-process-death(;nothing to do. */
        data class Success(val statusCode: Int): Result
        /** Session failed or timed out; caller should offer the browser fallback. */
        data class Failed(val statusCode: Int?, val message: String): Result
    }

    suspend fun install(context: Context, apkFile: File): Result = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val pm = appContext.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !pm.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return@withContext Result.UserActionRequired(permIntent)
        }

        val deferred = CompletableDeferred<Result>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != ACTION_INSTALL_STATUS) return
                val status = intent.getIntExtra(
                    PackageInstaller.EXTRA_STATUS,
                    PackageInstaller.STATUS_FAILURE
                )
                when (status) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        deferred.complete(Result.UserActionRequired(confirmIntent(intent)))
                    }
                    PackageInstaller.STATUS_SUCCESS -> {
                        deferred.complete(Result.Success(status))
                    }
                    else -> {
                        val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                        deferred.complete(Result.Failed(status, msg ?: "install_status_$status"))
                    }
                }
            }
        }
        val filter = IntentFilter(ACTION_INSTALL_STATUS)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.RECEIVER_NOT_EXPORTED
        } else {
            0
        }
        // Register BEFORE session.commit() so immediate system callbacks cannot be missed.
        ContextCompat.registerReceiver(appContext, receiver, filter, flags)

        try {
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL,
            ).apply {
                setOriginatingUid(Process.myUid())
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                params.setRequestUpdateOwnership(true)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            }
            val sessionId = pm.packageInstaller.createSession(params)
            val session = pm.packageInstaller.openSession(sessionId)
            try {
                apkFile.inputStream().use { input ->
                    val output = session.openWrite("base.apk", 0, apkFile.length())
                    input.copyTo(output, 64 * 1024)
                    session.fsync(output)
                    output.close()
                }
                session.commit(commitIntent(appContext, sessionId).intentSender)
            } finally {
                session.close()
            }
            withTimeout(INSTALL_TIMEOUT_MINUTES * 60 * 1000) {
                deferred.await()
            }
        } catch (e: Exception) {
            Result.Failed(null, e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }

    /** The broadcast is targeted at our own package so no other receiver can race us. */
    private fun commitIntent(context: Context, sessionId: Int): PendingIntent {
        val intent = Intent(ACTION_INSTALL_STATUS).setPackage(context.packageName)
        return PendingIntent.getBroadcast(
            context,
            sessionId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    private fun confirmIntent(intent: Intent): Intent? {
            // The pre-populated user-action intent rides in Intent.EXTRA_INTENT (CommonsWare
            // documents this): EXTRA_STATUS_PENDING_USER_ACTION has never been public SDK.
            // getParcelableExtra(String, Class) requires API 33; the deprecated single-arg
            // overload must be used below (same guard as StubManager).
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
        }
}