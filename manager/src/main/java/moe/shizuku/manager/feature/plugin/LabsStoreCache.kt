package moe.shizuku.manager.feature.plugin

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

@Entity(tableName = "labs_store_cache", indices = [Index(value = ["repoFullName"], unique = true)])
data class CachedStoreEntry(
    @PrimaryKey
    val id: String,
    val name: String,
    val description: String,
    val author: String,
    val repoFullName: String,
    val htmlUrl: String,
    val category: String,
    val kind: String,
    val packageName: String?,
    val moduleId: String?,
    val zipUrl: String?,
    val apkUrl: String?,
    val sourceArchiveUrl: String,
    val license: String,
    val requiresShizuku: Boolean,
    val verifiedByCurator: Boolean,
    val stars: Int,
    val updatedAt: String,
    val cachedAt: Long = System.currentTimeMillis(),
    val rawJson: String = ""
)

@Dao
interface LabsStoreCacheDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<CachedStoreEntry>)

    @Query("SELECT * FROM labs_store_cache ORDER BY stars DESC, verifiedByCurator DESC, name ASC")
    fun getAll(): kotlinx.coroutines.flow.Flow<List<CachedStoreEntry>>

    @Query("SELECT * FROM labs_store_cache WHERE id = :id")
    suspend fun getById(id: String): CachedStoreEntry?

    @Query("SELECT cachedAt FROM labs_store_cache ORDER BY cachedAt DESC LIMIT 1")
    suspend fun getLastCacheTime(): Long?

    @Query("DELETE FROM labs_store_cache")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM labs_store_cache")
    suspend fun count(): Int
}

@Database(entities = [CachedStoreEntry::class], version = 1, exportSchema = false)
abstract class LabsStoreCacheDatabase : RoomDatabase() {
    abstract fun labsStoreCacheDao(): LabsStoreCacheDao

    companion object {
        @Volatile private var INSTANCE: LabsStoreCacheDatabase? = null

        fun getDatabase(context: Context): LabsStoreCacheDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    LabsStoreCacheDatabase::class.java,
                    "labs_store_cache.db"
                )
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

object LabsStoreCacheRepository {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun saveStoreEntries(context: Context, entries: List<StorePluginEntry>) = withContext(Dispatchers.IO) {
        val cachedEntries = entries.map { entry ->
            CachedStoreEntry(
                id = entry.id,
                name = entry.name,
                description = entry.description,
                author = entry.author,
                repoFullName = entry.repoFullName,
                htmlUrl = entry.htmlUrl,
                category = entry.category,
                kind = entry.kind.name,
                packageName = entry.packageName,
                moduleId = entry.moduleId,
                zipUrl = entry.zipUrl,
                apkUrl = entry.apkUrl,
                sourceArchiveUrl = entry.sourceArchiveUrl,
                license = entry.license,
                requiresShizuku = entry.requiresShizuku,
                verifiedByCurator = entry.verifiedByCurator,
                stars = entry.stars,
                updatedAt = entry.updatedAt,
                cachedAt = System.currentTimeMillis(),
                rawJson = json.encodeToString(StorePluginRecord.serializer(), entry.toRecord())
            )
        }
        runCatching {
            LabsStoreCacheDatabase.getDatabase(context).labsStoreCacheDao().insertAll(cachedEntries)
        }
    }

    fun getAllEntries(context: Context): Flow<List<CachedStoreEntry>> =
        LabsStoreCacheDatabase.getDatabase(context).labsStoreCacheDao().getAll()
            .catch { emit(emptyList()) }

    suspend fun getLastCacheTime(context: Context): Long? = withContext(Dispatchers.IO) {
        runCatching {
            LabsStoreCacheDatabase.getDatabase(context).labsStoreCacheDao().getLastCacheTime()
        }.getOrNull()
    }

    suspend fun clearCache(context: Context) = withContext(Dispatchers.IO) {
        runCatching {
            LabsStoreCacheDatabase.getDatabase(context).labsStoreCacheDao().clearAll()
        }
    }

    suspend fun getEntryById(context: Context, id: String): StorePluginEntry? = withContext(Dispatchers.IO) {
        runCatching {
            LabsStoreCacheDatabase.getDatabase(context).labsStoreCacheDao().getById(id)?.toStorePluginEntry()
        }.getOrNull()
    }

    internal fun CachedStoreEntry.toStorePluginEntry(): StorePluginEntry {
        return StorePluginEntry(
            id = id,
            name = name,
            description = description,
            author = author,
            repoFullName = repoFullName,
            htmlUrl = htmlUrl,
            category = category,
            kind = runCatching { PluginKind.valueOf(kind) }.getOrDefault(PluginKind.ADB_MODULE),
            packageName = packageName,
            moduleId = moduleId,
            zipUrl = zipUrl,
            apkUrl = apkUrl,
            sourceArchiveUrl = sourceArchiveUrl,
            license = license,
            requiresShizuku = requiresShizuku,
            verifiedByCurator = verifiedByCurator,
            stars = stars,
            updatedAt = updatedAt,
        )
    }
}

fun StorePluginRecord.toStorePluginEntry(): StorePluginEntry = StorePluginEntry(
    id = id,
    name = name,
    description = description,
    author = author,
    repoFullName = repoFullName,
    htmlUrl = if (repoFullName.isNotBlank()) "https://github.com/$repoFullName" else "",
    category = category,
    kind = kind,
    packageName = packageName,
    moduleId = moduleId,
    zipUrl = zipUrl,
    apkUrl = apkUrl,
    sourceArchiveUrl = zipUrl ?: "https://github.com/$repoFullName/archive/refs/heads/main.zip",
    license = license,
    requiresShizuku = requiresShizuku,
    verifiedByCurator = verifiedByCurator,
    stars = stars,
)

fun StorePluginEntry.toRecord(): StorePluginRecord = StorePluginRecord(
    id = id,
    name = name,
    description = description,
    author = author,
    repoFullName = repoFullName,
    category = category,
    kind = kind,
    packageName = packageName,
    moduleId = moduleId,
    zipUrl = zipUrl,
    apkUrl = apkUrl,
    license = license,
    requiresShizuku = requiresShizuku,
    verifiedByCurator = verifiedByCurator,
    stars = stars,
)
