package moe.shizuku.manager.wallpaper.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import moe.shizuku.manager.wallpaper.model.WallpaperCollection
import moe.shizuku.manager.wallpaper.model.WallpaperItem
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class WallpaperRepository(private val context: Context) {

    private val db = WallpaperDatabase.getInstance(context)
    private val dao = db.wallpaperDao()

    val favoritesFlow: Flow<List<WallpaperItem>> =
        dao.observeFavorites().map { list -> list.map { it.toModel() } }

    val downloadsFlow: Flow<List<WallpaperItem>> =
        dao.observeDownloads().map { list -> list.map { it.toModel() } }

    val recentlyViewedFlow: Flow<List<WallpaperItem>> =
        dao.observeRecentlyViewed().map { list -> list.map { it.toModel() } }

    val appliedHistoryFlow: Flow<List<WallpaperItem>> =
        dao.observeAppliedHistory().map { list -> list.map { it.toModel() } }

    val searchHistoryFlow: Flow<List<String>> =
        dao.observeSearchHistory().map { list -> list.map { it.query } }

    val collectionsFlow: Flow<List<WallpaperCollection>> = combine(
        dao.observeCollections(),
        dao.observeCollectionRefs()
    ) { cols, refs ->
        val grouped = refs.groupBy { it.collectionId }
        cols.map { c ->
            WallpaperCollection(
                id = c.id,
                name = c.name,
                description = c.description,
                itemIds = grouped[c.id].orEmpty().map { it.wallpaperId },
                createdAt = c.createdAt
            )
        }
    }

    suspend fun loadPage(
        sourceKey: String,
        page: Int,
        filters: Map<String, String> = emptyMap(),
        tags: List<String> = emptyList(),
        communityName: String? = null,
        maxRetries: Int = 2
    ): Result<List<WallpaperItem>> = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        repeat(maxRetries + 1) { attempt ->
            val result = WallpaperApiRegistry.fetchWallpapers(
                sourceKey = sourceKey,
                page = page,
                filters = filters,
                tags = tags,
                communityName = communityName
            )
            if (result.isSuccess) {
                val items = result.getOrThrow()
                if (items.isNotEmpty()) {
                    // Merge local favorite/download flags before caching
                    val merged = items.map { item ->
                        val existing = dao.getById(item.id)
                        if (existing != null) {
                            item.copy(
                                isFavorite = existing.isFavorite,
                                isDownloaded = existing.isDownloaded,
                                localPath = existing.localPath,
                                viewedAt = existing.viewedAt,
                                appliedAt = existing.appliedAt,
                                downloadCount = existing.downloadCount
                            )
                        } else item
                    }
                    dao.upsertAll(merged.map { WallpaperItemEntity.fromModel(it) })
                    return@withContext Result.success(merged)
                }
            } else {
                lastError = result.exceptionOrNull()
            }
            if (attempt < maxRetries) {
                delay(400L * (attempt + 1))
            }
        }

        // Offline fallback to Room cache on page 1
        if (page == 1 && tags.isEmpty()) {
            val cached = dao.getCachedBySource(sourceKey).map { it.toModel() }
            if (cached.isNotEmpty()) {
                return@withContext Result.success(cached)
            }
        }
        Result.failure(lastError ?: IllegalStateException("No wallpapers returned from $sourceKey"))
    }

    suspend fun fetchDailyWallpaper(): Result<WallpaperItem> = withContext(Dispatchers.IO) {
        val dailySources = listOf("bing", "nasa", "spotlight", "wikipedia")
        for (src in dailySources) {
            val res = loadPage(sourceKey = src, page = 1, maxRetries = 1)
            val first = res.getOrNull()?.firstOrNull()
            if (first != null) return@withContext Result.success(first)
        }
        Result.failure(IllegalStateException("Unable to fetch daily wallpaper"))
    }

    suspend fun fetchRandomWallpaper(sourceKey: String): Result<WallpaperItem> = withContext(Dispatchers.IO) {
        val listRes = loadPage(sourceKey = sourceKey, page = (1..4).random(), maxRetries = 1)
        val picked = listRes.getOrNull()?.randomOrNull()
        if (picked != null) return@withContext Result.success(picked)
        val urlRes = WallpaperApiRegistry.fetchRandomWallpaperUrl(sourceKey)
        val url = urlRes.getOrNull()
        if (!url.isNullOrBlank()) {
            val item = WallpaperItem(
                id = "${sourceKey}_rand_${url.hashCode().toUInt().toString(16)}",
                imgSrc = url,
                thumbUrl = url,
                title = "Random $sourceKey Wallpaper",
                sourceKey = sourceKey,
                sourceName = sourceKey
            )
            dao.upsert(WallpaperItemEntity.fromModel(item))
            return@withContext Result.success(item)
        }
        Result.failure(urlRes.exceptionOrNull() ?: IllegalStateException("No random wallpaper available"))
    }

    suspend fun toggleFavorite(item: WallpaperItem): Boolean = withContext(Dispatchers.IO) {
        val existing = dao.getById(item.id)
        val nextFav = !(existing?.isFavorite ?: item.isFavorite)
        val updated = item.copy(isFavorite = nextFav)
        dao.upsert(WallpaperItemEntity.fromModel(updated))
        nextFav
    }

    suspend fun markViewed(item: WallpaperItem) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = dao.getById(item.id)
        if (existing != null) {
            dao.markViewed(item.id, now)
        } else {
            dao.upsert(WallpaperItemEntity.fromModel(item.copy(viewedAt = now)))
        }
    }

    suspend fun markApplied(item: WallpaperItem) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = dao.getById(item.id)
        if (existing != null) {
            dao.markApplied(item.id, now)
        } else {
            dao.upsert(WallpaperItemEntity.fromModel(item.copy(appliedAt = now)))
        }
    }

    suspend fun recordSearchQuery(query: String) = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            dao.insertSearchQuery(WallpaperSearchHistoryEntity(trimmed))
        }
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        dao.clearSearchHistory()
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        dao.clearHistory()
    }

    suspend fun createCollection(name: String, description: String = ""): Long = withContext(Dispatchers.IO) {
        dao.insertCollection(
            WallpaperCollectionEntity(
                name = name.trim(),
                description = description.trim(),
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteCollection(collectionId: Long) = withContext(Dispatchers.IO) {
        dao.deleteCollection(collectionId)
    }

    suspend fun addToCollection(collectionId: Long, item: WallpaperItem) = withContext(Dispatchers.IO) {
        if (dao.getById(item.id) == null) {
            dao.upsert(WallpaperItemEntity.fromModel(item))
        }
        dao.addToCollection(WallpaperCollectionCrossRef(collectionId, item.id))
    }

    suspend fun removeFromCollection(collectionId: Long, wallpaperId: String) = withContext(Dispatchers.IO) {
        dao.removeFromCollection(collectionId, wallpaperId)
    }

    suspend fun deleteItems(ids: List<String>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        ids.forEach { id ->
            dao.getById(id)?.localPath?.let { path ->
                runCatching { File(path).delete() }
            }
        }
        dao.deleteByIds(ids)
    }

    suspend fun importFromUri(uri: Uri): Result<WallpaperItem> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "wallpapers/imports").apply { mkdirs() }
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            val ext = when {
                mime.contains("png") -> "png"
                mime.contains("webp") -> "webp"
                mime.contains("gif") -> "gif"
                else -> "jpg"
            }
            val dest = File(dir, "import_${UUID.randomUUID()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: error("Unable to open selected image")

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(dest.absolutePath, bounds)
            val w = bounds.outWidth.takeIf { it > 0 }
            val h = bounds.outHeight.takeIf { it > 0 }
            val item = WallpaperItem(
                id = "local_${dest.nameWithoutExtension}",
                imgSrc = dest.absolutePath,
                thumbUrl = dest.absolutePath,
                title = "Imported Image",
                resolution = if (w != null && h != null) "${w}x${h}" else null,
                width = w,
                height = h,
                fileSize = dest.length(),
                format = ext.uppercase(),
                sourceKey = "local",
                sourceName = "Device Gallery",
                localPath = dest.absolutePath,
                isDownloaded = true,
                isLocalImport = true
            )
            dao.upsert(WallpaperItemEntity.fromModel(item))
            item
        }
    }
}
