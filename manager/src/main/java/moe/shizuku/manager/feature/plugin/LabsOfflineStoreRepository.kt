package moe.shizuku.manager.feature.plugin

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.asLiveData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import moe.shizuku.manager.feature.plugin.LabsStoreCacheRepository.toStorePluginEntry

object LabsOfflineStoreRepository {
    private const val TAG = "LabsOfflineStoreRepo"
    private const val STALE_THRESHOLD_MS = 24L * 60L * 60L * 1000L // 24 hours

    fun getStoreEntriesFlow(context: Context): Flow<List<StorePluginEntry>> =
        LabsStoreCacheRepository.getAllEntries(context)
            .map { cachedEntries ->
                cachedEntries.map { it.toStorePluginEntry() }
            }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    fun getStoreEntriesLiveData(context: Context): LiveData<List<StorePluginEntry>> =
        getStoreEntriesFlow(context).asLiveData()

    suspend fun isCacheStale(context: Context): Boolean = withContext(Dispatchers.IO) {
        val lastCacheTime = LabsStoreCacheRepository.getLastCacheTime(context) ?: 0
        val age = System.currentTimeMillis() - lastCacheTime
        age > STALE_THRESHOLD_MS
    }

    suspend fun getCacheAge(context: Context): Long = withContext(Dispatchers.IO) {
        val lastCacheTime = LabsStoreCacheRepository.getLastCacheTime(context) ?: 0
        System.currentTimeMillis() - lastCacheTime
    }

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
               capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun syncIfNeeded(context: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!isOnline(context)) {
            Log.d(TAG, "Offline - skipping sync")
            return@withContext false
        }

        val stale = isCacheStale(context)
        if (!stale && !force) {
            Log.d(TAG, "Cache fresh - skipping sync")
            return@withContext false
        }

        val refreshed = LabPluginManager.syncRemoteLabsCatalog(context, forceRefresh = force)
        if (refreshed) {
            val storeEntries = LabsPluginStoreCatalog.loadStore()
            LabsStoreCacheRepository.saveStoreEntries(context, storeEntries)
            Log.d(TAG, "Synced and cached ${storeEntries.size} entries")
            return@withContext true
        }
        false
    }

    fun queueSyncWhenOnline(scope: CoroutineScope, context: Context) {
        scope.launch {
            while (!isOnline(context)) {
                kotlinx.coroutines.delay(5000)
            }
            syncIfNeeded(context)
        }
    }

    // Pending install queue for offline installs
    private const val PREFS_NAME = "pending_installs"
    private const val KEY_PENDING = "pending_installs_json"

    @Serializable
    data class PendingInstall(
        val pluginId: String,
        val pluginName: String,
        val timestamp: Long = System.currentTimeMillis()
    )

    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
    private val pendingSerializer = kotlinx.serialization.builtins.ListSerializer(PendingInstall.serializer())

    suspend fun addPendingInstall(context: Context, pluginId: String, pluginName: String) = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PENDING, "[]") ?: "[]"
        val pending = runCatching { json.decodeFromString(pendingSerializer, raw) }.getOrDefault(emptyList()).toMutableList()
        if (pending.none { it.pluginId == pluginId }) {
            pending.add(PendingInstall(pluginId, pluginName))
            prefs.edit().putString(KEY_PENDING, json.encodeToString(pendingSerializer, pending)).apply()
        }
    }

    suspend fun getPendingInstalls(context: Context): List<PendingInstall> = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PENDING, "[]") ?: "[]"
        runCatching { json.decodeFromString(pendingSerializer, raw) }.getOrDefault(emptyList())
    }

    suspend fun removePendingInstall(context: Context, pluginId: String) = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PENDING, "[]") ?: "[]"
        val pending = runCatching { json.decodeFromString(pendingSerializer, raw) }.getOrDefault(emptyList()).filter { it.pluginId != pluginId }
        prefs.edit().putString(KEY_PENDING, json.encodeToString(pendingSerializer, pending)).apply()
    }

    suspend fun processPendingInstalls(
        context: Context,
        onStatus: (String) -> Unit,
        onResult: (String, PluginOperationResult) -> Unit
    ) = withContext(Dispatchers.IO) {
        val pending = getPendingInstalls(context)
        if (pending.isEmpty()) return@withContext

        for (install in pending) {
            onStatus("Installing ${install.pluginName} (queued)...")
            val plugins = LabPluginManager.loadPlugins(context)
            val plugin = plugins.firstOrNull { it.id == install.pluginId }
            if (plugin != null) {
                val result = LabPluginManager.installPlugin(context, plugin.definition, onStatus)
                onResult(install.pluginName, result)
                if (result is PluginOperationResult.Message && result.success) {
                    removePendingInstall(context, install.pluginId)
                }
            } else {
                onStatus("Plugin ${install.pluginName} no longer available, removing from queue")
                removePendingInstall(context, install.pluginId)
            }
        }
    }
}
