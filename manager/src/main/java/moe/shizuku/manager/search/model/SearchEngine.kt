package moe.shizuku.manager.search.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface AiSearchEngine {
    val engineType: SearchEngineType
    val isAvailable: Boolean
    val downloadStatus: StateFlow<DownloadStatus>
    val downloadProgress: Flow<Float>

    suspend fun initialize(): Boolean
    suspend fun downloadModel(onProgress: (Float) -> Unit): Boolean
    suspend fun search(query: String, items: List<SearchableItem>, maxResults: Int): List<SearchResult>
    fun cancelDownload()
    fun deleteModel(): Boolean = false
}

interface SearchEngineRepository {
    val currentEngine: SearchEngineType
    val currentEngineFlow: StateFlow<SearchEngineType>
    val engineInfos: Map<SearchEngineType, SearchEngineInfo>
    val engineInfosFlow: StateFlow<Map<SearchEngineType, SearchEngineInfo>>

    suspend fun setCurrentEngine(type: SearchEngineType)
    suspend fun ensureEngineReady(type: SearchEngineType): Boolean
    suspend fun downloadModel(type: SearchEngineType, onProgress: (Float) -> Unit): Boolean
    fun cancelDownload(type: SearchEngineType)
    fun deleteModel(type: SearchEngineType): Boolean
    fun getEngine(type: SearchEngineType): AiSearchEngine?
    fun isAiPromptDismissed(): Boolean
    fun setAiPromptDismissed(dismissed: Boolean)
}
