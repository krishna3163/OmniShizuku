package moe.shizuku.manager.module.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ktx.isUserUnlockedCompat
import moe.shizuku.manager.module.AxCatalogReliability
import moe.shizuku.manager.module.CatalogCompatibilityStatus
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Persistent background WorkManager worker for downloading and verifying AxManager plugin ZIPs.
 *
 * - Runs completely independently of Activity / Compose lifecycle.
 * - Uses foreground notification progress for user-initiated transfers.
 * - Follows redirects manually, enforcing HTTPS on every hop.
 * - Supports HTTP Range resumption with ETag / Last-Modified validation.
 * - Verifies file size, SHA-256 checksum (when provided), and archive security via
 *   [PluginDownloadVerifier] and [moe.shizuku.manager.module.AxPluginInstallTransaction]
 *   before atomically promoting `.part` to the final `.zip` package.
 */
class PluginDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!applicationContext.isUserUnlockedCompat()) {
            return@withContext Result.retry()
        }
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID)?.trim().orEmpty()
        if (downloadId.isEmpty()) {
            return@withContext Result.failure()
        }

        val repository = PluginDownloadRepository.getInstance(applicationContext)
        val record = repository.get(downloadId) ?: return@withContext Result.failure()

        if (!PluginDownloadKeys.isHttpsUrl(record.downloadUrl)) {
            repository.markFailed(
                downloadId = downloadId,
                errorMessage = "Only HTTPS plugin download URLs are permitted.",
                retryCount = runAttemptCount
            )
            return@withContext Result.failure()
        }

        val (_, assetStatus) = AxCatalogReliability.classifyAsset(record.downloadUrl)
        if (assetStatus == CatalogCompatibilityStatus.UNSUPPORTED_FORMAT) {
            repository.markFailed(
                downloadId = downloadId,
                errorMessage = "Unsupported plugin package format; only valid AxManager ZIP archives can be downloaded.",
                retryCount = runAttemptCount
            )
            return@withContext Result.failure()
        }

        val packagesRoot = repository.packagesDir.canonicalFile
        val destinationFile = File(record.destinationPath).canonicalFile
        val tempFile = File(record.tempPath).canonicalFile
        if (!isChildPath(packagesRoot, destinationFile) || !isChildPath(packagesRoot, tempFile)) {
            repository.markFailed(
                downloadId = downloadId,
                errorMessage = "Invalid plugin download destination path.",
                retryCount = runAttemptCount
            )
            return@withContext Result.failure()
        }
        destinationFile.parentFile?.mkdirs()

        ensureNotificationChannel()
        setForeground(createForegroundInfo(record, progressPercent = -1))

        repository.updateProgress(
            downloadId = downloadId,
            status = PluginDownloadStatus.CONNECTING,
            downloadedBytes = if (tempFile.isFile) tempFile.length() else 0L,
            totalBytes = record.totalBytes,
            errorMessage = null
        )

        var connection: HttpURLConnection? = null
        try {
            val existingBytes = if (tempFile.isFile) tempFile.length() else 0L
            connection = openValidatedHttpsConnection(
                initialUrl = record.downloadUrl,
                existingBytes = existingBytes,
                etag = record.etag,
                lastModified = record.lastModified
            )

            val responseCode = connection.responseCode
            when (responseCode) {
                HttpURLConnection.HTTP_OK,
                HttpURLConnection.HTTP_PARTIAL -> Unit
                416 -> {
                    if (tempFile.isFile && tempFile.length() > 0L) {
                        val verifyExisting = PluginDownloadVerifier.verifyPackage(
                            tempFile = tempFile,
                            expectedSize = record.totalBytes,
                            expectedSha256 = record.expectedSha256
                        )
                        if (verifyExisting is PackageVerificationResult.Verified &&
                            PluginDownloadVerifier.promoteAtomically(tempFile, destinationFile)
                        ) {
                            repository.markCompleted(downloadId, verifyExisting.sha256, verifyExisting.sizeBytes)
                            return@withContext Result.success()
                        }
                    }
                    tempFile.delete()
                    return@withContext retryOrFail(repository, downloadId, "Remote range changed; retrying download.")
                }
                429, in 500..599 -> {
                    return@withContext retryOrFail(
                        repository,
                        downloadId,
                        "Server returned HTTP $responseCode. Will retry automatically."
                    )
                }
                else -> {
                    repository.markFailed(
                        downloadId = downloadId,
                        errorMessage = "Download failed with HTTP $responseCode.",
                        retryCount = runAttemptCount
                    )
                    return@withContext Result.failure()
                }
            }

            val serverEtag = connection.getHeaderField("ETag")
            val serverLastModified = connection.getHeaderField("Last-Modified")
            val contentRange = connection.getHeaderField("Content-Range")
            val acceptRanges = connection.getHeaderField("Accept-Ranges")
            val supportsRange = responseCode == HttpURLConnection.HTTP_PARTIAL ||
                acceptRanges?.equals("bytes", ignoreCase = true) == true

            val rangeDecision = PluginDownloadVerifier.decideRangeResume(
                responseCode = responseCode,
                existingTempBytes = existingBytes,
                contentRangeHeader = contentRange,
                expectedEtag = record.etag,
                serverEtag = serverEtag,
                expectedLastModified = record.lastModified,
                serverLastModified = serverLastModified
            )

            if (!rangeDecision.append && existingBytes > 0L) {
                tempFile.delete()
            }

            val totalBytes = if (rangeDecision.append) {
                PluginDownloadVerifier.parseTotalBytesFromContentRange(contentRange)
                    .takeIf { it > 0L }
                    ?: connection.contentLengthLong.takeIf { it > 0L }?.let { it + rangeDecision.resumeFromByte }
                    ?: record.totalBytes
            } else {
                connection.contentLengthLong.takeIf { it > 0L } ?: record.totalBytes
            }

            var downloaded = if (rangeDecision.append) rangeDecision.resumeFromByte else 0L
            repository.updateProgress(
                downloadId = downloadId,
                status = PluginDownloadStatus.DOWNLOADING,
                downloadedBytes = downloaded,
                totalBytes = totalBytes,
                supportsRange = supportsRange,
                etag = serverEtag,
                lastModified = serverLastModified,
                errorMessage = null
            )

            val buffer = ByteArray(STREAM_BUFFER_SIZE)
            var lastProgressEmitMillis = 0L

            connection.inputStream.use { input ->
                FileOutputStream(tempFile, rangeDecision.append).use { output ->
                    while (true) {
                        if (isStopped) {
                            output.flush()
                            val currentStatus = repository.get(downloadId)?.status
                            val pausedStatus = if (currentStatus == PluginDownloadStatus.CANCELLED) {
                                PluginDownloadStatus.CANCELLED
                            } else {
                                PluginDownloadStatus.PAUSED
                            }
                            repository.updateProgress(
                                downloadId = downloadId,
                                status = pausedStatus,
                                downloadedBytes = downloaded,
                                totalBytes = totalBytes,
                                supportsRange = supportsRange
                            )
                            return@withContext Result.failure()
                        }

                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastProgressEmitMillis >= PROGRESS_EMIT_INTERVAL_MS) {
                            lastProgressEmitMillis = now
                            val pct = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                -1
                            }
                            repository.updateProgress(
                                downloadId = downloadId,
                                status = PluginDownloadStatus.DOWNLOADING,
                                downloadedBytes = downloaded,
                                totalBytes = totalBytes,
                                supportsRange = supportsRange
                            )
                            setForeground(createForegroundInfo(record, pct))
                        }
                    }
                    output.flush()
                }
            }

            repository.updateProgress(
                downloadId = downloadId,
                status = PluginDownloadStatus.VERIFYING,
                downloadedBytes = downloaded,
                totalBytes = if (totalBytes > 0L) totalBytes else downloaded,
                supportsRange = supportsRange
            )

            val verification = PluginDownloadVerifier.verifyPackage(
                tempFile = tempFile,
                expectedSize = if (totalBytes > 0L) totalBytes else -1L,
                expectedSha256 = record.expectedSha256
            )
            when (verification) {
                is PackageVerificationResult.Verified -> {
                    if (!PluginDownloadVerifier.promoteAtomically(tempFile, destinationFile)) {
                        repository.markFailed(
                            downloadId = downloadId,
                            errorMessage = "Verified package could not be moved into persistent storage.",
                            retryCount = runAttemptCount
                        )
                        return@withContext Result.failure()
                    }
                    repository.markCompleted(
                        downloadId = downloadId,
                        computedSha256 = verification.sha256,
                        finalSize = verification.sizeBytes
                    )
                    showCompletionNotification(
                        record.pluginName,
                        success = true,
                        message = "Download complete and verified."
                    )
                    Result.success()
                }
                is PackageVerificationResult.Invalid -> {
                    tempFile.delete()
                    repository.markFailed(
                        downloadId = downloadId,
                        errorMessage = verification.reason,
                        retryCount = runAttemptCount
                    )
                    showCompletionNotification(
                        record.pluginName,
                        success = false,
                        message = verification.reason
                    )
                    Result.failure()
                }
            }
        } catch (e: IOException) {
            if (isStopped) {
                repository.updateProgress(
                    downloadId = downloadId,
                    status = PluginDownloadStatus.PAUSED,
                    downloadedBytes = if (tempFile.isFile) tempFile.length() else 0L,
                    totalBytes = record.totalBytes
                )
                Result.failure()
            } else {
                retryOrFail(
                    repository,
                    downloadId,
                    "Network error: ${e.message ?: e::class.java.simpleName}"
                )
            }
        } catch (e: Exception) {
            repository.markFailed(
                downloadId = downloadId,
                errorMessage = "Download failed: ${e.message ?: e::class.java.simpleName}",
                retryCount = runAttemptCount
            )
            Result.failure()
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Opens an HTTPS connection and follows redirects manually so every redirect target is
     * validated as HTTPS (preventing silent HTTPS-to-HTTP downgrades).
     */
    private fun openValidatedHttpsConnection(
        initialUrl: String,
        existingBytes: Long,
        etag: String?,
        lastModified: String?
    ): HttpURLConnection {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            if (!PluginDownloadKeys.isHttpsUrl(currentUrl)) {
                throw SecurityException("Blocked non-HTTPS redirect target during plugin download.")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "application/zip, application/octet-stream, */*")
                if (existingBytes > 0L) {
                    setRequestProperty("Range", "bytes=$existingBytes-")
                    etag?.let { setRequestProperty("If-Range", it) }
                        ?: lastModified?.let { setRequestProperty("If-Range", it) }
                }
            }
            val code = conn.responseCode
            val isRedirect = code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            if (!isRedirect) {
                return conn
            }
            val location = conn.getHeaderField("Location")?.trim().orEmpty()
            conn.disconnect()
            if (location.isEmpty() || hop == MAX_REDIRECTS) {
                throw IOException("Too many redirects or missing Location header.")
            }
            currentUrl = URL(URL(currentUrl), location).toString()
        }
        throw IOException("Redirect limit exceeded.")
    }

    private fun isChildPath(root: File, candidate: File): Boolean {
        val rootPath = root.path.trimEnd(File.separatorChar) + File.separatorChar
        return candidate.path.startsWith(rootPath)
    }

    private fun retryOrFail(
        repository: PluginDownloadRepository,
        downloadId: String,
        message: String
    ): Result {
        val tempLen = repository.get(downloadId)?.let { rec ->
            File(rec.tempPath).takeIf { it.isFile }?.length() ?: 0L
        } ?: 0L
        return if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
            repository.updateProgress(
                downloadId = downloadId,
                status = PluginDownloadStatus.RETRYING,
                downloadedBytes = tempLen,
                totalBytes = -1L,
                errorMessage = message
            )
            Result.retry()
        } else {
            repository.markFailed(
                downloadId = downloadId,
                errorMessage = "$message (max retries reached)",
                retryCount = runAttemptCount
            )
            Result.failure()
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "AxPlugin Downloads",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent background downloads for AxManager plugin packages"
        }
        manager.createNotificationChannel(channel)
    }

    private fun createForegroundInfo(record: PluginDownloadRecord, progressPercent: Int): ForegroundInfo {
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading ${record.pluginName}")
            .setContentText(
                if (progressPercent in 0..100) "v${record.version} · $progressPercent%" else "v${record.version}"
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPercent.coerceIn(0, 100), progressPercent < 0)

        val notification = builder.build()
        val notificationId = NOTIFICATION_ID_BASE + (record.downloadId.hashCode() and 0x7FFF)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun showCompletionNotification(pluginName: String, success: Boolean, message: String) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(
                if (success) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error
            )
            .setContentTitle(if (success) "$pluginName ready" else "$pluginName download failed")
            .setContentText(message)
            .setAutoCancel(true)
            .build()
        val notificationId = NOTIFICATION_ID_BASE + ((pluginName.hashCode() and 0x7FFF) + 1)
        manager.notify(notificationId, notification)
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
        const val CHANNEL_ID = "axplugin_downloads"
        const val NOTIFICATION_ID_BASE = 41_000
        const val MAX_RETRY_ATTEMPTS = 3

        private const val MAX_REDIRECTS = 5
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val STREAM_BUFFER_SIZE = 16 * 1024
        private const val PROGRESS_EMIT_INTERVAL_MS = 250L

        fun uniqueWorkName(downloadId: String): String = "axplugin_dl_$downloadId"
    }
}
