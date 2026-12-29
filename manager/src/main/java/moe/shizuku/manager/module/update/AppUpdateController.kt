package moe.shizuku.manager.module.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.utils.SafeIntentUtils

enum class AppUpdatePhase { Idle, Downloading, Installing, Failed }

data class AppUpdateUiState(
    val phase: AppUpdatePhase = AppUpdatePhase.Idle,
    val progress: Float = -1f,
    val errorMessage: String? = null,
    val targetVersion: String? = null,
    val pendingConfirmIntent: Intent? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val bytesPerSecond: Long = 0L,
    val etaSeconds: Long = -1L
)

/**
 * Application-scoped controller for one-click OmniShizuku self-updates.
 *
 * Runs downloads and PackageInstaller commits on a [SupervisorJob] scope so navigating between
 * tabs, closing the dialog, or backgrounding the app never cancels an active update.
 */
object AppUpdateController {
    private const val CHANNEL_ID = "omnishizuku_app_update"
    private const val NOTIFICATION_ID = 4102

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(AppUpdateUiState())
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    @Volatile
    private var activeJob: Job? = null

    fun startUpdate(context: Context, result: SheveryAppUpdateResult) {
        val current = _state.value
        if (current.phase == AppUpdatePhase.Downloading || current.phase == AppUpdatePhase.Installing) {
            return
        }

        val appContext = context.applicationContext ?: context
        val downloadUrl = result.downloadUrl ?: result.htmlUrl
        if (downloadUrl.isNullOrBlank()) {
            _state.value = AppUpdateUiState(
                phase = AppUpdatePhase.Failed,
                errorMessage = "Download URL is not available",
                targetVersion = result.latestVersion
            )
            return
        }

        val apkFile = File(appContext.cacheDir, "shevery-app-update.apk")
        activeJob = scope.launch {
            val expectedTotal = result.downloadSizeBytes?.takeIf { it > 0L } ?: -1L
            _state.value = AppUpdateUiState(
                phase = AppUpdatePhase.Downloading,
                progress = -1f,
                targetVersion = result.latestVersion,
                totalBytes = expectedTotal
            )
            postNotification(appContext, result.latestVersion, progress = -1, ongoing = true)

            val downloadStartedAtMs = System.currentTimeMillis()
            var lastNotifiedPct = -1
            try {
                AppUpdateDownloader.downloadToFile(
                    url = downloadUrl,
                    targetFile = apkFile,
                    onProgress = { read, total ->
                        val resolvedTotal = total?.takeIf { it > 0L } ?: expectedTotal
                        val frac = if (resolvedTotal > 0L) read.toFloat() / resolvedTotal else -1f
                        val elapsedMs = (System.currentTimeMillis() - downloadStartedAtMs).coerceAtLeast(1L)
                        val speed = if (read > 0L) (read * 1000L) / elapsedMs else 0L
                        val eta = if (resolvedTotal > read && speed > 0L) {
                            (resolvedTotal - read) / speed
                        } else {
                            -1L
                        }
                        _state.value = _state.value.copy(
                            progress = frac,
                            downloadedBytes = read,
                            totalBytes = resolvedTotal,
                            bytesPerSecond = speed,
                            etaSeconds = eta
                        )
                        val pct = if (frac >= 0f) (frac.coerceIn(0f, 1f) * 100).toInt() else -1
                        if (pct < 0 && lastNotifiedPct < 0) {
                            lastNotifiedPct = 0
                            postNotification(appContext, result.latestVersion, progress = -1, ongoing = true)
                        } else if (pct >= 0 && pct - lastNotifiedPct >= 5) {
                            lastNotifiedPct = pct
                            postNotification(appContext, result.latestVersion, progress = pct, ongoing = true)
                        }
                    }
                )

                _state.value = _state.value.copy(
                    phase = AppUpdatePhase.Installing,
                    progress = 1f,
                    etaSeconds = 0L
                )
                postNotification(appContext, result.latestVersion, progress = 100, ongoing = true, installing = true)

                when (val outcome = AppUpdateInstaller.install(appContext, apkFile)) {
                    is AppUpdateInstaller.Result.UserActionRequired -> {
                        val confirm = outcome.confirmIntent
                        val safeConfirm = confirm?.takeIf { SafeIntentUtils.isSafeInstallerIntent(appContext, it) }
                            ?.let { SafeIntentUtils.sanitizeInstallerIntent(it) }
                        if (safeConfirm != null) {
                            val launched = runCatching {
                                appContext.startActivity(safeConfirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                true
                            }.getOrDefault(false)
                            if (launched) {
                                clearNotification(appContext)
                                _state.value = AppUpdateUiState()
                            } else {
                                postInstallPromptNotification(appContext, result.latestVersion, safeConfirm)
                                _state.value = AppUpdateUiState(
                                    phase = AppUpdatePhase.Idle,
                                    targetVersion = result.latestVersion,
                                    pendingConfirmIntent = safeConfirm
                                )
                            }
                        } else {
                            apkFile.delete()
                            clearNotification(appContext)
                            _state.value = AppUpdateUiState(
                                phase = AppUpdatePhase.Failed,
                                errorMessage = appContext.getString(R.string.shevery_update_install_failed_title),
                                targetVersion = result.latestVersion
                            )
                        }
                    }

                    is AppUpdateInstaller.Result.Success -> {
                        clearNotification(appContext)
                        _state.value = AppUpdateUiState()
                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                appContext,
                                R.string.shevery_update_install_success,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }

                    is AppUpdateInstaller.Result.Failed -> {
                        apkFile.delete()
                        clearNotification(appContext)
                        _state.value = AppUpdateUiState(
                            phase = AppUpdatePhase.Failed,
                            errorMessage = outcome.message,
                            targetVersion = result.latestVersion
                        )
                    }
                }
            } catch (e: CancellationException) {
                apkFile.delete()
                clearNotification(appContext)
                _state.value = AppUpdateUiState()
                throw e
            } catch (e: Exception) {
                apkFile.delete()
                clearNotification(appContext)
                _state.value = AppUpdateUiState(
                    phase = AppUpdatePhase.Failed,
                    errorMessage = e.message ?: e.javaClass.simpleName,
                    targetVersion = result.latestVersion
                )
            }
        }
    }

    fun cancelUpdate(context: Context) {
        activeJob?.cancel()
        activeJob = null
        clearNotification(context.applicationContext ?: context)
        _state.value = AppUpdateUiState()
    }

    fun consumePendingConfirmIntent() {
        if (_state.value.pendingConfirmIntent != null) {
            _state.value = _state.value.copy(pendingConfirmIntent = null)
        }
    }

    fun resetError() {
        if (_state.value.phase == AppUpdatePhase.Failed) {
            _state.value = AppUpdateUiState()
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "App Updates",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Background download and install progress for OmniShizuku updates"
            }
        )
    }

    private fun postNotification(
        context: Context,
        version: String?,
        progress: Int,
        ongoing: Boolean,
        installing: Boolean = false
    ) {
        runCatching {
            ensureChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val title = when {
                installing -> context.getString(R.string.shevery_update_installing)
                version != null -> "${context.getString(R.string.shevery_update_downloading_title)} (v$version)"
                else -> context.getString(R.string.shevery_update_downloading_title)
            }
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_outline_info_24)
                .setContentTitle(title)
                .setOnlyAlertOnce(true)
                .setOngoing(ongoing)
            if (installing || progress < 0) {
                builder.setProgress(0, 0, true)
            } else {
                builder.setProgress(100, progress, false)
                builder.setContentText("$progress%")
            }
            nm.notify(NOTIFICATION_ID, builder.build())
        }
    }

    private fun postInstallPromptNotification(context: Context, version: String?, confirmIntent: Intent) {
        runCatching {
            ensureChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pi = PendingIntent.getActivity(context, 0, confirmIntent, flags)
            val title = version?.let { "OmniShizuku v$it ready to install" }
                ?: "OmniShizuku update ready to install"
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_outline_info_24)
                .setContentTitle(title)
                .setContentText("Tap to complete installation")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIFICATION_ID, notif)
        }
    }

    private fun clearNotification(context: Context) {
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
    }
}
