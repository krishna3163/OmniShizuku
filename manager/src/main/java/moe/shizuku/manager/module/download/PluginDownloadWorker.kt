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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ktx.isUserUnlockedCompat
import moe.shizuku.manager.module.AxCatalogReliability
import moe.shizuku.manager.module.AxPluginInstallTransaction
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
 * - Follows redirects manually via [PluginDownloadSecurity], enforcing HTTPS, loop protection,
 *   and a strict 5-hop cap.
 * - Enforces [AxPluginInstallTransaction.DEFAULT_MAX_ARCHIVE_BYTES] before and during streaming.
 * - Supports HTTP Range resumption with ETag / Last-Modified validation.
 * - Verifies file size, SHA-256 checksum (when provided), and archive security via
 *   [PluginDownloadVerifier] and [AxPluginInstallTransaction]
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
        val expectedPackageSize = record.totalBytes.takeIf { it > 0L } ?: -1L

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

        val packagesRoot = repository.packagesDir
        val destinationFile = File(record.destinationPath)
        val tempFile = File(record.tempPath)
        if (!PluginDownloadSecurity.isStrictlyWithinDirectory(packagesRoot, destinationFile) ||
            !PluginDownloadSecurity.isStrictlyWithinDirectory(packagesRoot, tempFile)
        ) {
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
            var existingBytes = if (tempFile.isFile) tempFile.length() else 0L
            connection = openValidatedHttpsConnection(
                initialUrl = record.downloadUrl,
                existingBytes = existingBytes,
                etag = record.etag,
                lastModified = record.lastModified
            )

            var responseCode = connection.responseCode
            when (responseCode) {
                HttpURLConnection.HTTP_OK,
                HttpURLConnection.HTTP_PARTIAL -> Unit
                416 -> {
                    if (tempFile.isFile && tempFile.length() > 0L) {
                        repository.updateProgress(
                            downloadId = downloadId,
                            status = PluginDownloadStatus.DOWNLOADING,
                            downloadedBytes = tempFile.length(),
                            totalBytes = record.totalBytes,
                            errorMessage = null
                        )
                        repository.updateProgress(
                            downloadId = downloadId,
                            status = PluginDownloadStatus.VERIFYING,
                            downloadedBytes = tempFile.length(),
                            totalBytes = record.totalBytes,
                            errorMessage = null
                        )
                        val verifyExisting = PluginDownloadVerifier.verifyPackage(
                            tempFile = tempFile,
                            expectedSize = expectedPackageSize,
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

            var serverEtag = connection.getHeaderField("ETag")
            var serverLastModified = connection.getHeaderField("Last-Modified")
            var contentRange = connection.getHeaderField("Content-Range")
            var acceptRanges = connection.getHeaderField("Accept-Ranges")
            var rangeDecision = PluginDownloadVerifier.decideRangeResume(
                responseCode = responseCode,
                existingTempBytes = existingBytes,
                contentRangeHeader = contentRange,
                expectedEtag = record.etag,
                serverEtag = serverEtag,
                expectedLastModified = record.lastModified,
                serverLastModified = serverLastModified
            )

            // If we requested a Range and rejected the 206 response, close and restart without Range
            if (!rangeDecision.append && responseCode == HttpURLConnection.HTTP_PARTIAL) {
                connection.disconnect()
                tempFile.delete()
                existingBytes = 0L
                connection = openValidatedHttpsConnection(
                    initialUrl = record.downloadUrl,
                    existingBytes = 0L,
                    etag = null,
                    lastModified = null
                )
                responseCode = connection.responseCode
                if (responseCode != HttpURLConnection.HTTP_OK) {
                    if (responseCode == 429 || responseCode in 500..599) {
                        return@withContext retryOrFail(
                            repository,
                            downloadId,
                            "Server returned HTTP $responseCode while restarting download."
                        )
                    }
                    repository.markFailed(
                        downloadId = downloadId,
                        errorMessage = "Failed to restart download (HTTP $responseCode).",
                        retryCount = runAttemptCount
                    )
                    return@withContext Result.failure()
                }
                serverEtag = connection.getHeaderField("ETag")
                serverLastModified = connection.getHeaderField("Last-Modified")
                contentRange = connection.getHeaderField("Content-Range")
                acceptRanges = connection.getHeaderField("Accept-Ranges")
                rangeDecision = RangeDecision(resumeFromByte = 0L, append = false)
            } else if (!rangeDecision.append && existingBytes > 0L) {
                tempFile.delete()
            }

            val supportsRange = responseCode == HttpURLConnection.HTTP_PARTIAL ||
                acceptRanges?.equals("bytes", ignoreCase = true) == true

            val totalBytes = if (rangeDecision.append) {
                PluginDownloadVerifier.parseTotalBytesFromContentRange(contentRange)
                    .takeIf { it > 0L }
                    ?: connection.contentLengthLong.takeIf { it > 0L }?.let { it + rangeDecision.resumeFromByte }
                    ?: expectedPackageSize
            } else {
                connection.contentLengthLong.takeIf { it > 0L } ?: expectedPackageSize
            }

            if (totalBytes > AxPluginInstallTransaction.DEFAULT_MAX_ARCHIVE_BYTES) {
                tempFile.delete()
                repository.markFailed(
                    downloadId = downloadId,
                    errorMessage = "Plugin package exceeds maximum allowed size (${AxPluginInstallTransaction.DEFAULT_MAX_ARCHIVE_BYTES / (1024 * 1024)} MiB).",
                    retryCount = runAttemptCount
                )
                return@withContext Result.failure()
            }

            if (expectedPackageSize > 0L && totalBytes > 0L && totalBytes != expectedPackageSize) {
                tempFile.delete()
                repository.markFailed(
                    downloadId = downloadId,
                    errorMessage = "Remote package size ($totalBytes bytes) does not match expected size ($expectedPackageSize bytes).",
                    retryCount = runAttemptCount
                )
                return@withContext Result.failure()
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
                        if (downloaded + read > AxPluginInstallTransaction.DEFAULT_MAX_ARCHIVE_BYTES) {
                            output.flush()
                            tempFile.delete()
                            repository.markFailed(
                                downloadId = downloadId,
                                errorMessage = "Download exceeded maximum allowed package size (${AxPluginInstallTransaction.DEFAULT_MAX_ARCHIVE_BYTES / (1024 * 1024)} MiB).",
                                retryCount = runAttemptCount
                            )
                            return@withContext Result.failure()
                        }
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
                totalBytes = if (expectedPackageSize > 0L) expectedPackageSize else if (totalBytes > 0L) totalBytes else downloaded,
                supportsRange = supportsRange
            )

            val verification = PluginDownloadVerifier.verifyPackage(
                tempFile = tempFile,
                expectedSize = expectedPackageSize,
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (isStopped) {
                val currentStatus = repository.get(downloadId)?.status
                if (currentStatus != PluginDownloadStatus.CANCELLED && currentStatus != PluginDownloadStatus.PAUSED) {
                    repository.updateProgress(
                        downloadId = downloadId,
                        status = PluginDownloadStatus.PAUSED,
                        downloadedBytes = if (tempFile.isFile) tempFile.length() else 0L,
                        totalBytes = record.totalBytes
                    )
                }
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

    private fun openValidatedHttpsConnection(
        initialUrl: String,
        existingBytes: Long,
        etag: String?,
        lastModified: String?
    ): HttpURLConnection {
        val visited = mutableSetOf<String>()
        var currentUrl = initialUrl
        for (hop in 0..PluginDownloadSecurity.MAX_REDIRECTS) {
            if (!PluginDownloadKeys.isHttpsUrl(currentUrl)) {
                throw SecurityException("Blocked non-HTTPS plugin download URL.")
            }
            visited.add(currentUrl)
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
            if (!PluginDownloadSecurity.isRedirectStatus(code)) {
                return conn
            }
            val location = conn.getHeaderField("Location")
            conn.disconnect()
            when (val resolution = PluginDownloadSecurity.resolveRedirect(currentUrl, location, hop, visited)) {
                is RedirectResolution.Follow -> currentUrl = resolution.nextUrl
                is RedirectResolution.Reject -> throw SecurityException(resolution.reason)
            }
        }
        throw IOException("Redirect limit exceeded.")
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

        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val STREAM_BUFFER_SIZE = 16 * 1024
        private const val PROGRESS_EMIT_INTERVAL_MS = 250L

        fun uniqueWorkName(downloadId: String): String = "axplugin_dl_$downloadId"
    }
}
