package moe.shizuku.manager.feature.plugin

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LabsStoreSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val TAG = "LabsStoreSyncWorker"
        const val WORK_NAME = "labs_store_sync"
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        return@withContext try {
            val refreshed = LabPluginManager.syncRemoteLabsCatalog(applicationContext, forceRefresh = true)
            if (refreshed) {
                val storeEntries = LabsPluginStoreCatalog.loadStore()
                LabsStoreCacheRepository.saveStoreEntries(applicationContext, storeEntries)
                Log.d(TAG, "Labs store synced and cached: ${storeEntries.size} entries")
                Result.success()
            } else {
                Log.d(TAG, "Labs store sync skipped (cache still fresh)")
                Result.success()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Labs store sync failed", e)
            Result.retry()
        }
    }
}