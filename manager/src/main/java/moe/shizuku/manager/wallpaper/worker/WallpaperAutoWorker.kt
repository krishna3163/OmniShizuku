package moe.shizuku.manager.wallpaper.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import moe.shizuku.manager.ktx.isUserUnlockedCompat
import moe.shizuku.manager.R
import moe.shizuku.manager.wallpaper.data.WallpaperApiRegistry
import moe.shizuku.manager.wallpaper.data.WallpaperPreferences
import moe.shizuku.manager.wallpaper.data.WallpaperRepository
import moe.shizuku.manager.wallpaper.engine.WallpaperApplyManager
import moe.shizuku.manager.wallpaper.model.WallpaperSettings
import java.util.Calendar
import java.util.concurrent.TimeUnit

class WallpaperAutoWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = WallpaperPreferences(applicationContext)
        val settings = prefs.settingsFlow.first()
        val isManualRun = inputData.getBoolean(KEY_MANUAL_RUN, false)
        if (!settings.autoRotateEnabled && !isManualRun) return Result.success()

        val repo = WallpaperRepository(applicationContext)
        val descriptor = WallpaperApiRegistry.descriptors.firstOrNull { it.key == settings.autoRotateSourceKey }
        val tags = if (descriptor?.supportsTags == true) {
            buildList {
                if (settings.autoRotateCategory != "All") {
                    add(settings.autoRotateCategory)
                }
                if (settings.timeOfDayAware) {
                    add(timeOfDayTag())
                }
            }
        } else {
            emptyList()
        }

        val lastAppliedId = repo.appliedHistoryFlow.first().firstOrNull()?.id
        val taggedItems = repo.loadPage(
            sourceKey = settings.autoRotateSourceKey,
            page = 1,
            tags = tags,
            communityName = descriptor?.defaultCommunity,
            maxRetries = 1
        ).getOrNull().orEmpty()

        val pool = taggedItems.ifEmpty {
            repo.loadPage(
                sourceKey = settings.autoRotateSourceKey,
                page = 1,
                tags = emptyList(),
                communityName = descriptor?.defaultCommunity,
                maxRetries = 1
            ).getOrNull().orEmpty()
        }

        val candidate = pool.filter { it.id != lastAppliedId }.randomOrNull()
            ?: pool.randomOrNull()
            ?: repo.fetchRandomWallpaper(settings.autoRotateSourceKey).getOrNull()
            ?: return Result.retry()

        val applyResult = WallpaperApplyManager.applyFromUrlOrFile(
            context = applicationContext,
            urlOrPath = candidate.imgSrc,
            target = settings.autoRotateTarget,
            fitMode = settings.autoRotateFitMode
        )

        return if (applyResult.isSuccess) {
            repo.markApplied(candidate)
            if (settings.autoChangeNotifications) {
                postAutoChangeNotification(candidate.title)
            }
            Result.success()
        } else {
            Result.retry()
        }
    }

    private fun timeOfDayTag(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..11 -> "morning"
            in 12..17 -> "daylight"
            in 18..20 -> "sunset"
            else -> "night"
        }
    }

    private fun postAutoChangeNotification(wallpaperTitle: String) {
        runCatching {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelId = "omnishizuku_wallpaper_events"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        channelId,
                        "Wallpaper Updates",
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
            val notif = NotificationCompat.Builder(applicationContext, channelId)
                .setSmallIcon(R.drawable.ic_system_icon)
                .setContentTitle("Wallpaper updated")
                .setContentText(wallpaperTitle)
                .setAutoCancel(true)
                .build()
            nm.notify(wallpaperTitle.hashCode(), notif)
        }
    }

    companion object {
        private const val WORK_NAME = "omnishizuku_auto_wallpaper"
        private const val MANUAL_WORK_NAME = "omnishizuku_auto_wallpaper_now"
        const val KEY_MANUAL_RUN = "manual_run"

        fun buildConstraints(settings: WallpaperSettings): Constraints {
            return Constraints.Builder()
                .setRequiredNetworkType(
                    if (settings.autoRotateWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
                )
                .setRequiresBatteryNotLow(settings.autoRotateBatterySafe)
                .build()
        }

        fun syncSchedule(context: Context, settings: WallpaperSettings) {
            if (!context.isUserUnlockedCompat()) return
            val wm = WorkManager.getInstance(context)
            if (!settings.autoRotateEnabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val intervalHours = settings.autoRotateIntervalHours.coerceAtLeast(1).toLong()
            val request = PeriodicWorkRequestBuilder<WallpaperAutoWorker>(intervalHours, TimeUnit.HOURS)
                .setConstraints(buildConstraints(settings))
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun runNow(context: Context) {
            if (!context.isUserUnlockedCompat()) return
            val wm = WorkManager.getInstance(context)
            val request = OneTimeWorkRequestBuilder<WallpaperAutoWorker>()
                .setInputData(androidx.work.workDataOf(KEY_MANUAL_RUN to true))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            wm.enqueueUniqueWork(
                MANUAL_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
