package moe.shizuku.manager.module.download

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.StateFlow
import moe.shizuku.manager.ktx.isUserUnlockedCompat
import moe.shizuku.manager.module.AxCatalogReliability
import moe.shizuku.manager.module.CatalogCompatibilityStatus
import java.io.File
import java.util.concurrent.TimeUnit

sealed class EnqueueDownloadResult {
    data class Enqueued(val record: PluginDownloadRecord, val deduplicated: Boolean) : EnqueueDownloadResult()
    data class AlreadyCompleted(val record: PluginDownloadRecord) : EnqueueDownloadResult()
    data class Rejected(val reason: String) : EnqueueDownloadResult()
}

/**
 * Application-scoped manager for persistent AxManager plugin downloads.
 *
 * Completely decoupled from Activity / Compose lifecycles: navigation, rotation,
 * accidental taps, and backgrounding cannot interrupt enqueued WorkManager jobs.
 */
object PluginDownloadManager {

    fun observeDownloads(context: Context): StateFlow<List<PluginDownloadRecord>> =
        PluginDownloadRepository.getInstance(context).downloads

    fun enqueue(
        context: Context,
        pluginId: String,
        pluginName: String,
        version: String,
        downloadUrl: String,
        expectedSha256: String? = null,
        expectedSize: Long = -1L
    ): EnqueueDownloadResult {
        val appContext = context.applicationContext
        if (!appContext.isUserUnlockedCompat()) {
            return EnqueueDownloadResult.Rejected("Device storage is locked. Unlock your device and try again.")
        }
        val cleanUrl = downloadUrl.trim()
        if (!PluginDownloadKeys.isHttpsUrl(cleanUrl)) {
            return EnqueueDownloadResult.Rejected("Plugin download URL must use HTTPS.")
        }
        val (_, status) = AxCatalogReliability.classifyAsset(cleanUrl)
        if (status == CatalogCompatibilityStatus.UNSUPPORTED_FORMAT) {
            return EnqueueDownloadResult.Rejected(
                "Unsupported asset format. Only AxManager plugin ZIP packages can be downloaded."
            )
        }

        val repository = PluginDownloadRepository.getInstance(appContext)
        repository.findCompletedForPluginVersion(pluginId, version)?.let { existing ->
            return EnqueueDownloadResult.AlreadyCompleted(existing)
        }
        repository.findActiveForPluginVersion(pluginId, version)?.let { active ->
            return EnqueueDownloadResult.Enqueued(active, deduplicated = true)
        }

        val downloadId = PluginDownloadKeys.dedupeKey(pluginId, version)
        val destinationFile = repository.destinationFileFor(pluginId, version)
        val tempFile = repository.tempFileFor(destinationFile)
        val existingPartialBytes = if (tempFile.isFile) tempFile.length() else 0L

        val record = repository.upsert(
            PluginDownloadRecord(
                downloadId = downloadId,
                pluginId = pluginId.trim(),
                pluginName = pluginName.trim().ifEmpty { pluginId.trim() },
                version = version.trim().ifEmpty { "unknown" },
                downloadUrl = cleanUrl,
                destinationPath = destinationFile.absolutePath,
                tempPath = tempFile.absolutePath,
                downloadedBytes = existingPartialBytes,
                totalBytes = expectedSize,
                expectedSha256 = expectedSha256?.trim()?.lowercase()?.takeIf { it.isNotEmpty() },
                status = PluginDownloadStatus.QUEUED,
                retryCount = 0,
                errorMessage = null
            )
        )

        enqueueWorker(appContext, downloadId, ExistingWorkPolicy.KEEP)
        return EnqueueDownloadResult.Enqueued(record, deduplicated = false)
    }

    fun pause(context: Context, downloadId: String) {
        val appContext = context.applicationContext
        if (!appContext.isUserUnlockedCompat()) return
        val repository = PluginDownloadRepository.getInstance(appContext)
        repository.update(downloadId) { it.copy(status = PluginDownloadStatus.PAUSED, errorMessage = null) }
        WorkManager.getInstance(appContext).cancelUniqueWork(PluginDownloadWorker.uniqueWorkName(downloadId))
    }

    fun resume(context: Context, downloadId: String): EnqueueDownloadResult {
        val appContext = context.applicationContext
        if (!appContext.isUserUnlockedCompat()) {
            return EnqueueDownloadResult.Rejected("Device storage is locked. Unlock your device and try again.")
        }
        val repository = PluginDownloadRepository.getInstance(appContext)
        val record = repository.get(downloadId)
            ?: return EnqueueDownloadResult.Rejected("Download record not found.")
        val updated = repository.update(downloadId) {
            it.copy(
                status = PluginDownloadStatus.QUEUED,
                errorMessage = null
            )
        } ?: record
        enqueueWorker(appContext, downloadId, ExistingWorkPolicy.REPLACE)
        return EnqueueDownloadResult.Enqueued(updated, deduplicated = false)
    }

    fun retry(context: Context, downloadId: String): EnqueueDownloadResult =
        resume(context, downloadId)

    fun cancel(context: Context, downloadId: String) {
        val appContext = context.applicationContext
        if (!appContext.isUserUnlockedCompat()) return
        val repository = PluginDownloadRepository.getInstance(appContext)
        val record = repository.update(downloadId) {
            it.copy(status = PluginDownloadStatus.CANCELLED, errorMessage = null)
        }
        WorkManager.getInstance(appContext).cancelUniqueWork(PluginDownloadWorker.uniqueWorkName(downloadId))
        if (record != null) {
            runCatching { File(record.tempPath).delete() }
        }
    }

    fun remove(context: Context, downloadId: String, deleteFiles: Boolean = true): Boolean {
        val appContext = context.applicationContext
        if (!appContext.isUserUnlockedCompat()) return false
        WorkManager.getInstance(appContext).cancelUniqueWork(PluginDownloadWorker.uniqueWorkName(downloadId))
        return PluginDownloadRepository.getInstance(appContext).remove(downloadId, deleteFiles = deleteFiles)
    }

    private fun enqueueWorker(
        appContext: Context,
        downloadId: String,
        policy: ExistingWorkPolicy
    ) {
        if (!appContext.isUserUnlockedCompat()) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<PluginDownloadWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .setInputData(workDataOf(PluginDownloadWorker.KEY_DOWNLOAD_ID to downloadId))
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            PluginDownloadWorker.uniqueWorkName(downloadId),
            policy,
            request
        )
    }
}
