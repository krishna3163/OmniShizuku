package moe.shizuku.manager.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.ShizukuSettings
import rikka.shizuku.Shizuku

private const val TAG = "AppUpdateRestart"
private const val RESTART_TIMEOUT_MS = 8_000L

/**
 * Restarts the Shizuku server after the manager APK is updated (Shizuku+ parity).
 * Opt-in via [ShizukuSettings.getAutoRestartAfterUpdate].
 */
class AppUpdateRestartReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val replacedPackage = intent.data?.schemeSpecificPart
        if (replacedPackage != null && replacedPackage != context.packageName) return

        val appContext = context.applicationContext ?: context
        ShizukuSettings.initialize(appContext)
        if (!ShizukuSettings.getAutoRestartAfterUpdate()) return

        val controller = AppUpdateRestartController(
            isEnabled = ShizukuSettings::getAutoRestartAfterUpdate,
            serverStatus = ServerStatus::current,
            appVersionCode = { BuildConfig.VERSION_CODE },
            start = {
                ShizukuReceiverStarter.start(
                    context = appContext,
                    forceStart = true,
                    reason = "app-update-restart"
                )
            },
        )

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val restarted = withTimeoutOrNull(RESTART_TIMEOUT_MS) { controller.restartIfNeeded() }
                if (restarted == null) {
                    Log.w(TAG, "restart check timed out after ${RESTART_TIMEOUT_MS}ms")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "restart after update failed", t)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

internal data class ServerStatus(val alive: Boolean, val version: Int?) {
    companion object {
        fun current(): ServerStatus {
            val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
            val version = if (!alive) null else runCatching { Shizuku.getVersion() }.getOrNull()
            return ServerStatus(alive, version)
        }
    }
}

internal class AppUpdateRestartController(
    private val isEnabled: () -> Boolean,
    private val serverStatus: () -> ServerStatus,
    private val appVersionCode: () -> Int,
    private val start: () -> Unit,
    private val logInfo: (String) -> Unit = { Log.i(TAG, it) },
) {
    fun restartIfNeeded(): Boolean {
        if (!isEnabled()) return false
        val server = serverStatus()
        if (!needsRestart(server, appVersionCode())) return false
        logInfo("restarting server (alive=${server.alive}, version=${server.version})")
        start()
        return true
    }

    companion object {
        fun needsRestart(server: ServerStatus, appVersionCode: Int): Boolean = when {
            !server.alive -> true
            server.version == null -> true
            else -> server.version < appVersionCode
        }
    }
}
