package moe.shizuku.manager.wallpaper.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.StatFs
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.wallpaper.data.WallpaperDatabase
import moe.shizuku.manager.wallpaper.data.WallpaperItemEntity
import moe.shizuku.manager.wallpaper.model.DownloadStatus
import moe.shizuku.manager.wallpaper.model.WallpaperDownloadItem
import moe.shizuku.manager.wallpaper.model.WallpaperItem
import moe.shizuku.manager.wallpaper.model.WallpaperQuality
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

class WallpaperDownloadManager private constructor(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client: OkHttpClient
        get() = moe.shizuku.manager.utils.SharedHttpClient.instance
    private val dao = WallpaperDatabase.getInstance(context).wallpaperDao()
    private val jobs = mutableMapOf<String, Job>()

    private val _downloads = MutableStateFlow<List<WallpaperDownloadItem>>(emptyList())
    val downloads: StateFlow<List<WallpaperDownloadItem>> = _downloads.asStateFlow()

    val downloadsDir: File
        get() = File(context.filesDir, "wallpapers/downloads").apply { mkdirs() }

    fun getAvailableStorageBytes(): Long = runCatching {
        val stat = StatFs(context.filesDir.absolutePath)
        stat.availableBytes
    }.getOrDefault(Long.MAX_VALUE)

    fun isLowStorage(): Boolean = getAvailableStorageBytes() < 150L * 1024L * 1024L

    fun getCacheSizeBytes(): Long {
        val dirSize = dirSize(File(context.cacheDir, "image_cache"))
        val wpDirSize = dirSize(downloadsDir)
        return dirSize + wpDirSize
    }

    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        val imageCache = File(context.cacheDir, "image_cache")
        val freed = dirSize(imageCache)
        imageCache.deleteRecursively()
        freed
    }

    fun findDuplicateFile(wallpaper: WallpaperItem, quality: WallpaperQuality): File? {
        val target = targetFileFor(wallpaper, quality)
        return if (target.exists() && target.length() > 0L) target else null
    }

    fun enqueue(
        wallpaper: WallpaperItem,
        quality: WallpaperQuality = WallpaperQuality.ORIGINAL,
        notifyOnComplete: Boolean = true
    ): WallpaperDownloadItem {
        val existing = _downloads.value.firstOrNull {
            it.wallpaper.id == wallpaper.id &&
                it.quality == quality &&
                (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED)
        }
        if (existing != null) return existing

        val duplicate = findDuplicateFile(wallpaper, quality)
        if (duplicate != null) {
            val done = WallpaperDownloadItem(
                id = "${wallpaper.id}_${quality.name}",
                wallpaper = wallpaper,
                quality = quality,
                status = DownloadStatus.COMPLETED,
                progress = 1f,
                bytesDownloaded = duplicate.length(),
                totalBytes = duplicate.length(),
                localPath = duplicate.absolutePath
            )
            upsertState(done)
            return done
        }

        val item = WallpaperDownloadItem(
            id = "${wallpaper.id}_${quality.name}",
            wallpaper = wallpaper,
            quality = quality,
            status = DownloadStatus.QUEUED
        )
        upsertState(item)
        startJob(item, notifyOnComplete)
        return item
    }

    fun pause(downloadId: String) {
        jobs.remove(downloadId)?.cancel()
        updateItem(downloadId) {
            if (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED) {
                it.copy(status = DownloadStatus.PAUSED)
            } else it
        }
    }

    fun resume(downloadId: String, notifyOnComplete: Boolean = true) {
        val item = _downloads.value.firstOrNull { it.id == downloadId } ?: return
        if (item.status == DownloadStatus.PAUSED || item.status == DownloadStatus.FAILED) {
            startJob(item.copy(status = DownloadStatus.QUEUED, errorMessage = null), notifyOnComplete)
        }
    }

    fun cancel(downloadId: String) {
        jobs.remove(downloadId)?.cancel()
        val item = _downloads.value.firstOrNull { it.id == downloadId }
        if (item != null) {
            runCatching { partFileFor(item.wallpaper, item.quality).delete() }
        }
        updateItem(downloadId) { it.copy(status = DownloadStatus.CANCELLED, progress = 0f) }
    }

    fun retry(downloadId: String, notifyOnComplete: Boolean = true) {
        val item = _downloads.value.firstOrNull { it.id == downloadId } ?: return
        startJob(item.copy(status = DownloadStatus.QUEUED, errorMessage = null, progress = 0f), notifyOnComplete)
    }

    private fun startJob(item: WallpaperDownloadItem, notifyOnComplete: Boolean) {
        jobs.remove(item.id)?.cancel()
        val job = scope.launch {
            updateItem(item.id) { it.copy(status = DownloadStatus.DOWNLOADING, errorMessage = null) }
            val result = runCatching {
                val partFile = partFileFor(item.wallpaper, item.quality)
                val destFile = targetFileFor(item.wallpaper, item.quality)
                val existingBytes = if (partFile.exists()) partFile.length() else 0L

                val reqBuilder = Request.Builder().url(item.wallpaper.imgSrc)
                if (existingBytes > 0L) {
                    reqBuilder.addHeader("Range", "bytes=$existingBytes-")
                }

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        error("HTTP ${resp.code}: ${resp.message}")
                    }
                    val append = resp.code == 206 && existingBytes > 0L
                    val bodyLen = resp.body.contentLength()
                    val total = if (bodyLen > 0) (if (append) existingBytes + bodyLen else bodyLen) else -1L
                    var downloaded = if (append) existingBytes else 0L

                    resp.body.byteStream().use { input ->
                        FileOutputStream(partFile, append).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (isActive) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val pct = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0.5f
                                updateItem(item.id) {
                                    it.copy(
                                        status = DownloadStatus.DOWNLOADING,
                                        progress = pct,
                                        bytesDownloaded = downloaded,
                                        totalBytes = total
                                    )
                                }
                            }
                        }
                    }

                    if (!isActive) return@launch
                    if (item.quality != WallpaperQuality.ORIGINAL) {
                        val decoded = WallpaperImageProcessor.decodeSampledBitmap(partFile)
                        if (decoded != null) {
                            val scaled = WallpaperImageProcessor.scaleForQuality(decoded, item.quality)
                            FileOutputStream(destFile).use { out ->
                                scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
                            }
                            if (scaled !== decoded) scaled.recycle()
                            decoded.recycle()
                            partFile.delete()
                        } else {
                            partFile.renameTo(destFile)
                        }
                    } else {
                        partFile.renameTo(destFile)
                    }
                    destFile
                }
            }

            result.onSuccess { file ->
                val existingDb = dao.getById(item.wallpaper.id)
                if (existingDb == null) {
                    dao.upsert(
                        WallpaperItemEntity.fromModel(
                            item.wallpaper.copy(
                                isDownloaded = true,
                                localPath = file.absolutePath,
                                fileSize = file.length(),
                                downloadCount = item.wallpaper.downloadCount + 1
                            )
                        )
                    )
                } else {
                    dao.markDownloaded(item.wallpaper.id, true, file.absolutePath)
                }
                updateItem(item.id) {
                    it.copy(
                        status = DownloadStatus.COMPLETED,
                        progress = 1f,
                        bytesDownloaded = file.length(),
                        totalBytes = file.length(),
                        localPath = file.absolutePath
                    )
                }
                if (notifyOnComplete) {
                    showDownloadNotification(
                        title = "Wallpaper downloaded",
                        body = "${item.wallpaper.title} (${item.quality.label})",
                        success = true
                    )
                }
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) return@onFailure
                updateItem(item.id) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        errorMessage = err.message ?: "Download failed"
                    )
                }
                if (notifyOnComplete) {
                    showDownloadNotification(
                        title = "Wallpaper download failed",
                        body = err.message ?: item.wallpaper.title,
                        success = false
                    )
                }
            }
        }
        jobs[item.id] = job
    }

    private fun upsertState(item: WallpaperDownloadItem) {
        _downloads.update { current ->
            val filtered = current.filterNot { it.id == item.id }
            listOf(item) + filtered
        }
    }

    private fun updateItem(id: String, transform: (WallpaperDownloadItem) -> WallpaperDownloadItem) {
        _downloads.update { list ->
            list.map { if (it.id == id) transform(it) else it }
        }
    }

    private fun targetFileFor(wallpaper: WallpaperItem, quality: WallpaperQuality): File {
        val ext = wallpaper.inferredFormat.lowercase()
        val safeExt = if (ext in listOf("png", "webp", "jpg", "jpeg", "gif")) ext else "jpg"
        return File(downloadsDir, "${wallpaper.id}_${quality.name}.$safeExt")
    }

    private fun partFileFor(wallpaper: WallpaperItem, quality: WallpaperQuality): File {
        return File(downloadsDir, "${wallpaper.id}_${quality.name}.part")
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun showDownloadNotification(title: String, body: String, success: Boolean) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelId = "omnishizuku_wallpaper_events"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    channelId,
                    "Wallpaper Updates",
                    NotificationManager.IMPORTANCE_LOW
                )
                nm.createNotificationChannel(channel)
            }
            val notif = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_system_icon)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .build()
            nm.notify((title + body).hashCode(), notif)
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: WallpaperDownloadManager? = null

        fun getInstance(context: Context): WallpaperDownloadManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: WallpaperDownloadManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
