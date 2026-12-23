package moe.shizuku.manager.wallpaper.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import moe.shizuku.manager.wallpaper.model.WallpaperCollection
import moe.shizuku.manager.wallpaper.model.WallpaperItem

@Entity(tableName = "wallpaper_items")
data class WallpaperItemEntity(
    @PrimaryKey val id: String,
    val imgSrc: String,
    val thumbUrl: String,
    val title: String,
    val url: String?,
    val author: String?,
    val category: String?,
    val resolution: String?,
    val width: Int?,
    val height: Int?,
    val fileSize: Long?,
    val format: String?,
    val sourceKey: String,
    val sourceName: String,
    val creationDate: String?,
    val description: String?,
    val tagsCsv: String,
    val dominantColorArgb: Int?,
    val localPath: String?,
    val isFavorite: Boolean,
    val isDownloaded: Boolean,
    val isLocalImport: Boolean,
    val viewedAt: Long,
    val appliedAt: Long,
    val downloadCount: Int,
    val cachedAt: Long
) {
    fun toModel(): WallpaperItem = WallpaperItem(
        id = id,
        imgSrc = imgSrc,
        thumbUrl = thumbUrl,
        title = title,
        url = url,
        author = author,
        category = category,
        resolution = resolution,
        width = width,
        height = height,
        fileSize = fileSize,
        format = format,
        sourceKey = sourceKey,
        sourceName = sourceName,
        creationDate = creationDate,
        description = description,
        tags = if (tagsCsv.isBlank()) emptyList() else tagsCsv.split("|"),
        dominantColorArgb = dominantColorArgb,
        localPath = localPath,
        isFavorite = isFavorite,
        isDownloaded = isDownloaded,
        isLocalImport = isLocalImport,
        viewedAt = viewedAt,
        appliedAt = appliedAt,
        downloadCount = downloadCount
    )

    companion object {
        fun fromModel(item: WallpaperItem, cachedAt: Long = System.currentTimeMillis()): WallpaperItemEntity =
            WallpaperItemEntity(
                id = item.id,
                imgSrc = item.imgSrc,
                thumbUrl = item.thumbUrl,
                title = item.title,
                url = item.url,
                author = item.author,
                category = item.category,
                resolution = item.resolution,
                width = item.width,
                height = item.height,
                fileSize = item.fileSize,
                format = item.format,
                sourceKey = item.sourceKey,
                sourceName = item.sourceName,
                creationDate = item.creationDate,
                description = item.description,
                tagsCsv = item.tags.joinToString("|"),
                dominantColorArgb = item.dominantColorArgb,
                localPath = item.localPath,
                isFavorite = item.isFavorite,
                isDownloaded = item.isDownloaded,
                isLocalImport = item.isLocalImport,
                viewedAt = item.viewedAt,
                appliedAt = item.appliedAt,
                downloadCount = item.downloadCount,
                cachedAt = cachedAt
            )
    }
}

@Entity(tableName = "wallpaper_collections")
data class WallpaperCollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String,
    val createdAt: Long
)

@Entity(
    tableName = "wallpaper_collection_items",
    primaryKeys = ["collectionId", "wallpaperId"]
)
data class WallpaperCollectionCrossRef(
    val collectionId: Long,
    val wallpaperId: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "wallpaper_search_history")
data class WallpaperSearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis()
)

@Dao
interface WallpaperDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<WallpaperItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WallpaperItemEntity)

    @Query("SELECT * FROM wallpaper_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WallpaperItemEntity?

    @Query("SELECT * FROM wallpaper_items WHERE sourceKey = :sourceKey ORDER BY cachedAt DESC LIMIT :limit")
    suspend fun getCachedBySource(sourceKey: String, limit: Int = 60): List<WallpaperItemEntity>

    @Query("SELECT * FROM wallpaper_items WHERE isFavorite = 1 ORDER BY cachedAt DESC")
    fun observeFavorites(): Flow<List<WallpaperItemEntity>>

    @Query("SELECT * FROM wallpaper_items WHERE isDownloaded = 1 ORDER BY cachedAt DESC")
    fun observeDownloads(): Flow<List<WallpaperItemEntity>>

    @Query("SELECT * FROM wallpaper_items WHERE viewedAt > 0 ORDER BY viewedAt DESC LIMIT 50")
    fun observeRecentlyViewed(): Flow<List<WallpaperItemEntity>>

    @Query("SELECT * FROM wallpaper_items WHERE appliedAt > 0 ORDER BY appliedAt DESC LIMIT 50")
    fun observeAppliedHistory(): Flow<List<WallpaperItemEntity>>

    @Query("UPDATE wallpaper_items SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE wallpaper_items SET viewedAt = :timestamp WHERE id = :id")
    suspend fun markViewed(id: String, timestamp: Long)

    @Query("UPDATE wallpaper_items SET appliedAt = :timestamp WHERE id = :id")
    suspend fun markApplied(id: String, timestamp: Long)

    @Query("UPDATE wallpaper_items SET isDownloaded = :downloaded, localPath = :localPath, downloadCount = downloadCount + 1 WHERE id = :id")
    suspend fun markDownloaded(id: String, downloaded: Boolean, localPath: String?)

    @Query("DELETE FROM wallpaper_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("UPDATE wallpaper_items SET viewedAt = 0, appliedAt = 0")
    suspend fun clearHistory()

    // Collections
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollection(collection: WallpaperCollectionEntity): Long

    @Query("DELETE FROM wallpaper_collections WHERE id = :collectionId")
    suspend fun deleteCollection(collectionId: Long)

    @Query("SELECT * FROM wallpaper_collections ORDER BY createdAt DESC")
    fun observeCollections(): Flow<List<WallpaperCollectionEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addToCollection(ref: WallpaperCollectionCrossRef)

    @Query("DELETE FROM wallpaper_collection_items WHERE collectionId = :collectionId AND wallpaperId = :wallpaperId")
    suspend fun removeFromCollection(collectionId: Long, wallpaperId: String)

    @Query("SELECT * FROM wallpaper_collection_items")
    fun observeCollectionRefs(): Flow<List<WallpaperCollectionCrossRef>>

    // Search history
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSearchQuery(entry: WallpaperSearchHistoryEntity)

    @Query("SELECT * FROM wallpaper_search_history ORDER BY searchedAt DESC LIMIT 15")
    fun observeSearchHistory(): Flow<List<WallpaperSearchHistoryEntity>>

    @Query("DELETE FROM wallpaper_search_history")
    suspend fun clearSearchHistory()
}

@Database(
    entities = [
        WallpaperItemEntity::class,
        WallpaperCollectionEntity::class,
        WallpaperCollectionCrossRef::class,
        WallpaperSearchHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class WallpaperDatabase : RoomDatabase() {
    abstract fun wallpaperDao(): WallpaperDao

    companion object {
        @Volatile
        private var INSTANCE: WallpaperDatabase? = null

        fun getInstance(context: Context): WallpaperDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WallpaperDatabase::class.java,
                    "omnishizuku_wallpapers.db"
                ).fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
