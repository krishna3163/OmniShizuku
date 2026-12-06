package moe.shizuku.manager.wallyou

import android.content.ContentUris
import android.content.Context
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import net.youapps.wallpaper_apis.RetrofitHelper
import net.youapps.wallpaper_apis.bi.BingApi
import net.youapps.wallpaper_apis.im.ImgthApi
import net.youapps.wallpaper_apis.le.LemmyApi
import net.youapps.wallpaper_apis.na.NasaPotdApi
import net.youapps.wallpaper_apis.ow.OwallsApi
import net.youapps.wallpaper_apis.pb.PixabayApi
import net.youapps.wallpaper_apis.pi.PinterestApi
import net.youapps.wallpaper_apis.ps.PicsumApi
import net.youapps.wallpaper_apis.px.GooglePixelApi
import net.youapps.wallpaper_apis.re.RedditApi
import net.youapps.wallpaper_apis.sp.MicrosoftSpotlightApi
import net.youapps.wallpaper_apis.us.UnsplashApi
import net.youapps.wallpaper_apis.wc.WallpaperCaveApi
import net.youapps.wallpaper_apis.wh.WallhavenApi
import net.youapps.wallpaper_apis.wi.WikipediaPotdApi
import net.youapps.wallpaper_apis.ze.ZedgeApi
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class WallpaperSourceType(val title: String) {
    GALLERY_FOLDER("Gallery Folder"),
    DOWNLOADED_WALLPAPERS("Downloaded"),
    ONLINE_SOURCES("Online Sources"),
    FAVORITES_ONLY("Only Favorite Wallpapers")
}

enum class WallpaperNetworkFilter(val title: String) {
    ALL("All Networks"),
    WIFI_ONLY("Wi-Fi Only"),
    MOBILE_ONLY("Mobile Data")
}

data class WallpaperHistoryEntry(
    val source: String,
    val url: String,
    val timestamp: Long
)

object WallYouChangerPrefs {
    private const val PREFS_NAME = "wallyou_changer_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_INTERVAL_MINUTES = "interval_minutes"
    private const val KEY_TARGET_MODE = "target_mode"
    private const val KEY_SOURCE_TYPE = "source_type"
    private const val KEY_FOLDER_URI = "folder_uri"
    private const val KEY_SHUFFLE = "shuffle"
    private const val KEY_LAST_INDEX = "last_index"
    private const val KEY_LAST_URI = "last_uri"
    private const val KEY_LAST_CHANGED = "last_changed"
    private const val KEY_NETWORK_FILTER = "network_filter"
    private const val KEY_ONLINE_SOURCES = "enabled_online_sources"
    private const val KEY_HISTORY = "wallpaper_history"
    private const val KEY_CACHE_LIMIT_MB = "cache_limit_mb"
    private const val KEY_FAVORITES = "wallyou_favorites_json"

    fun getCacheLimitMb(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_CACHE_LIMIT_MB, 100)

    fun setCacheLimitMb(context: Context, mb: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_CACHE_LIMIT_MB, mb).apply()
    }

    fun exportFavoritesJson(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FAVORITES, "[]") ?: "[]"

    fun importFavoritesJson(context: Context, json: String): Boolean = runCatching {
        org.json.JSONArray(json)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_FAVORITES, json).apply()
        true
    }.getOrDefault(false)

    val ALL_ONLINE_SOURCES = listOf(
        "Wallhaven", "Unsplash", "Unsplash Likes", "Pixabay", "Bing",
        "Reddit", "Windows Spotlight", "WallpaperCave", "Zedge",
        "Google Pixel", "NASA", "OWalls", "Wikipedia", "Picsum",
        "Pinterest", "Lemmy", "Imgth"
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getIntervalMinutes(context: Context): Long =
        prefs(context).getLong(KEY_INTERVAL_MINUTES, 360L)

    fun setIntervalMinutes(context: Context, minutes: Long) {
        prefs(context).edit().putLong(KEY_INTERVAL_MINUTES, minutes).apply()
    }

    fun getTargetMode(context: Context): WallpaperTargetMode {
        val name = prefs(context).getString(KEY_TARGET_MODE, WallpaperTargetMode.HOME.name)
        return runCatching { WallpaperTargetMode.valueOf(name ?: WallpaperTargetMode.HOME.name) }
            .getOrDefault(WallpaperTargetMode.HOME)
    }

    fun setTargetMode(context: Context, mode: WallpaperTargetMode) {
        prefs(context).edit().putString(KEY_TARGET_MODE, mode.name).apply()
    }

    fun getSourceType(context: Context): WallpaperSourceType {
        val name = prefs(context).getString(KEY_SOURCE_TYPE, WallpaperSourceType.GALLERY_FOLDER.name)
        return runCatching { WallpaperSourceType.valueOf(name ?: WallpaperSourceType.GALLERY_FOLDER.name) }
            .getOrDefault(WallpaperSourceType.GALLERY_FOLDER)
    }

    fun setSourceType(context: Context, type: WallpaperSourceType) {
        prefs(context).edit().putString(KEY_SOURCE_TYPE, type.name).apply()
    }

    fun getFolderUri(context: Context): String? =
        prefs(context).getString(KEY_FOLDER_URI, null)

    fun setFolderUri(context: Context, uri: String?) {
        prefs(context).edit().putString(KEY_FOLDER_URI, uri).apply()
    }

    fun isShuffle(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHUFFLE, true)

    fun setShuffle(context: Context, shuffle: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHUFFLE, shuffle).apply()
    }

    fun getLastIndex(context: Context): Int =
        prefs(context).getInt(KEY_LAST_INDEX, -1)

    fun setLastIndex(context: Context, index: Int) {
        prefs(context).edit().putInt(KEY_LAST_INDEX, index).apply()
    }

    fun getLastWallpaperUri(context: Context): String? =
        prefs(context).getString(KEY_LAST_URI, null)

    fun setLastWallpaperUri(context: Context, uri: String?) {
        prefs(context).edit().putString(KEY_LAST_URI, uri).apply()
    }

    fun getLastChangedTime(context: Context): Long =
        prefs(context).getLong(KEY_LAST_CHANGED, 0L)

    fun setLastChangedTime(context: Context, timestamp: Long) {
        prefs(context).edit().putLong(KEY_LAST_CHANGED, timestamp).apply()
    }

    fun getNetworkFilter(context: Context): WallpaperNetworkFilter {
        val name = prefs(context).getString(KEY_NETWORK_FILTER, WallpaperNetworkFilter.ALL.name)
        return runCatching { WallpaperNetworkFilter.valueOf(name ?: WallpaperNetworkFilter.ALL.name) }
            .getOrDefault(WallpaperNetworkFilter.ALL)
    }

    fun setNetworkFilter(context: Context, filter: WallpaperNetworkFilter) {
        prefs(context).edit().putString(KEY_NETWORK_FILTER, filter.name).apply()
    }

    fun getEnabledOnlineSources(context: Context): Set<String> {
        val saved = prefs(context).getStringSet(KEY_ONLINE_SOURCES, null)
        return saved?.toSet() ?: ALL_ONLINE_SOURCES.toSet()
    }

    fun setEnabledOnlineSources(context: Context, sources: Set<String>) {
        prefs(context).edit().putStringSet(KEY_ONLINE_SOURCES, sources).apply()
    }

    fun getHistory(context: Context): List<WallpaperHistoryEntry> {
        val raw = prefs(context).getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    if (url.isNotBlank()) {
                        add(
                            WallpaperHistoryEntry(
                                source = obj.optString("source", "Wallpaper"),
                                url = url,
                                timestamp = obj.optLong("timestamp", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun recordHistory(context: Context, source: String, url: String) {
        val current = getHistory(context).filterNot { it.url == url }
        val updated = (listOf(WallpaperHistoryEntry(source, url, System.currentTimeMillis())) + current).take(20)
        val arr = JSONArray()
        updated.forEach { entry ->
            arr.put(
                JSONObject()
                    .put("source", entry.source)
                    .put("url", entry.url)
                    .put("timestamp", entry.timestamp)
            )
        }
        prefs(context).edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun clearHistory(context: Context) {
        prefs(context).edit().remove(KEY_HISTORY).apply()
    }
}

class WallYouAutoChanger(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val force = inputData.getBoolean(KEY_FORCE, false)
        if (!force && !WallYouChangerPrefs.isEnabled(applicationContext)) {
            return Result.success()
        }

        return try {
            val sourceType = WallYouChangerPrefs.getSourceType(applicationContext)
            if (sourceType == WallpaperSourceType.ONLINE_SOURCES) {
                return runOnlineChange()
            }

            val candidates = when (sourceType) {
                WallpaperSourceType.GALLERY_FOLDER -> queryFolderImages(applicationContext)
                WallpaperSourceType.DOWNLOADED_WALLPAPERS -> queryDownloadedWallpapers(applicationContext)
                WallpaperSourceType.ONLINE_SOURCES -> emptyList()
                WallpaperSourceType.FAVORITES_ONLY -> emptyList()
            }

            if (candidates.isEmpty()) {
                Log.w(TAG, "No wallpaper candidates found")
                return Result.failure()
            }

            val shuffle = WallYouChangerPrefs.isShuffle(applicationContext)
            val lastUri = WallYouChangerPrefs.getLastWallpaperUri(applicationContext)
            val selectedUri = if (shuffle) {
                val pool = if (candidates.size > 1 && lastUri != null) {
                    candidates.filter { it.toString() != lastUri }.ifEmpty { candidates }
                } else {
                    candidates
                }
                pool.random()
            } else {
                val nextIndex = (WallYouChangerPrefs.getLastIndex(applicationContext) + 1) % candidates.size
                WallYouChangerPrefs.setLastIndex(applicationContext, nextIndex)
                candidates[nextIndex]
            }

            val bitmap = applicationContext.contentResolver.openInputStream(selectedUri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }

            if (bitmap == null) {
                Log.e(TAG, "Failed to decode bitmap from $selectedUri")
                return Result.retry()
            }

            val targetMode = WallYouChangerPrefs.getTargetMode(applicationContext)
            val applyResult = WallpaperManagerHelper.applyWallpaper(applicationContext, bitmap, targetMode)
            bitmap.recycle()

            if (applyResult.isSuccess) {
                WallYouChangerPrefs.setLastWallpaperUri(applicationContext, selectedUri.toString())
                WallYouChangerPrefs.setLastChangedTime(applicationContext, System.currentTimeMillis())
                WallYouChangerPrefs.recordHistory(applicationContext, sourceType.title, selectedUri.toString())
                Result.success()
            } else {
                Log.e(TAG, "Failed to apply wallpaper", applyResult.exceptionOrNull())
                Result.retry()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in WallYouAutoChanger", e)
            Result.retry()
        }
    }

    private suspend fun runOnlineChange(): Result {
        val filter = WallYouChangerPrefs.getNetworkFilter(applicationContext)
        if (!matchesNetworkFilter(applicationContext, filter)) {
            Log.i(TAG, "Skipping online wallpaper change due to network filter: $filter")
            return Result.success()
        }
        val enabledSources = WallYouChangerPrefs.getEnabledOnlineSources(applicationContext).toList()
        if (enabledSources.isEmpty()) {
            Log.w(TAG, "No online wallpaper sources are enabled")
            return Result.success()
        }

        val chosenSource = enabledSources.random()
        val api = when (chosenSource) {
            "Wallhaven" -> WallhavenApi()
            "Unsplash" -> UnsplashApi()
            "Unsplash Likes" -> UnsplashApi().apply { collectionId = "LqO9knU9z2A" }
            "Pixabay" -> PixabayApi()
            "Pinterest" -> PinterestApi()
            "Bing" -> BingApi()
            "Reddit" -> RedditApi()
            "Lemmy" -> LemmyApi()
            "Imgth" -> ImgthApi()
            "Windows Spotlight" -> MicrosoftSpotlightApi()
            "WallpaperCave" -> WallpaperCaveApi()
            "Zedge" -> ZedgeApi()
            "Google Pixel" -> GooglePixelApi()
            "NASA" -> NasaPotdApi()
            "OWalls" -> OwallsApi()
            "Wikipedia" -> WikipediaPotdApi()
            "Picsum" -> PicsumApi()
            else -> WallhavenApi()
        }

        val list = runCatching { api.getWallpapers(1) }.getOrNull().orEmpty()
        val picked = list.randomOrNull() ?: return Result.retry()
        val request = Request.Builder().url(picked.imgSrc).build()
        val bytes = RetrofitHelper.okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.bytes()
        } ?: return Result.retry()

        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return Result.retry()
        val targetMode = WallYouChangerPrefs.getTargetMode(applicationContext)
        val applyResult = WallpaperManagerHelper.applyWallpaper(applicationContext, bitmap, targetMode)
        bitmap.recycle()

        return if (applyResult.isSuccess) {
            WallYouChangerPrefs.setLastWallpaperUri(applicationContext, picked.imgSrc)
            WallYouChangerPrefs.setLastChangedTime(applicationContext, System.currentTimeMillis())
            WallYouChangerPrefs.recordHistory(applicationContext, chosenSource, picked.imgSrc)
            Result.success()
        } else {
            Result.retry()
        }
    }

    private fun matchesNetworkFilter(context: Context, filter: WallpaperNetworkFilter): Boolean {
        if (filter == WallpaperNetworkFilter.ALL) return true
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return when (filter) {
            WallpaperNetworkFilter.ALL -> true
            WallpaperNetworkFilter.WIFI_ONLY -> caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            WallpaperNetworkFilter.MOBILE_ONLY -> caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        }
    }

    private fun queryFolderImages(context: Context): List<Uri> {
        val folderUriStr = WallYouChangerPrefs.getFolderUri(context) ?: return emptyList()
        val treeUri = runCatching { Uri.parse(folderUriStr) }.getOrNull() ?: return emptyList()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )

        val result = mutableListOf<Uri>()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val mime = cursor.getString(mimeCol) ?: continue
                    if (mime.startsWith("image/")) {
                        val docId = cursor.getString(idCol)
                        result.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
                    }
                }
            }
        }
        return result.sortedBy { it.toString() }
    }

    private fun queryDownloadedWallpapers(context: Context): List<Uri> {
        val result = mutableListOf<Uri>()
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
        } else {
            "${MediaStore.Images.Media.DATA} LIKE ?"
        }
        val selectionArgs = arrayOf("%WallYou%")

        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    result.add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id))
                }
            }
        }
        return result
    }

    companion object {
        private const val TAG = "WallYou:AutoChanger"
        const val WORK_NAME = "wall_you_changer"
        const val KEY_FORCE = "force_change"

        fun schedule(context: Context, intervalMinutes: Long) {
            val safeMinutes = intervalMinutes.coerceAtLeast(15L)
            val sourceType = WallYouChangerPrefs.getSourceType(context)
            val constraints = Constraints.Builder().apply {
                if (sourceType == WallpaperSourceType.ONLINE_SOURCES) {
                    // WorkManager has no mobile-only or Wi-Fi-only constraint. Check the
                    // selected transport in the worker so metered Wi-Fi remains eligible.
                    setRequiredNetworkType(NetworkType.CONNECTED)
                }
            }.build()
            val request = PeriodicWorkRequestBuilder<WallYouAutoChanger>(
                safeMinutes, TimeUnit.MINUTES
            ).setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<WallYouAutoChanger>()
                .setInputData(workDataOf(KEY_FORCE to true))
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
