package moe.shizuku.manager.search.model

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SearchEngineRepositoryImpl(
    private val context: Context,
    private val prefs: SharedPreferences
) : SearchEngineRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _currentEngine = MutableStateFlow(SearchEngineType.KEYWORD)
    override val currentEngine: SearchEngineType
        get() = _currentEngine.value
    override val currentEngineFlow: StateFlow<SearchEngineType> = _currentEngine

    private val keywordEngine = KeywordSearchEngine()
    private val gemmaEngine = GemmaEmbeddingSearchEngine(context)
    private val geminiEngine = GeminiNanoSearchEngine(context)

    private val engines = mutableMapOf<SearchEngineType, AiSearchEngine>()
    private val _engineInfosFlow = MutableStateFlow<Map<SearchEngineType, SearchEngineInfo>>(emptyMap())
    override val engineInfosFlow: StateFlow<Map<SearchEngineType, SearchEngineInfo>> = _engineInfosFlow

    init {
        engines[SearchEngineType.KEYWORD] = keywordEngine
        engines[SearchEngineType.GEMMA_EMBEDDINGS] = gemmaEngine
        engines[SearchEngineType.GEMINI_NANO] = geminiEngine

        loadCurrentEngine()
        refreshInfos()
        initializeEngines()
    }

    private fun loadCurrentEngine() {
        val saved = prefs.getString(KEY_CURRENT_ENGINE, null) ?: return
        _currentEngine.value = runCatching { SearchEngineType.valueOf(saved) }
            .getOrDefault(SearchEngineType.KEYWORD)
    }

    private fun initializeEngines() {
        scope.launch {
            keywordEngine.initialize()
            gemmaEngine.initialize()
            geminiEngine.initialize()
            refreshInfos()
        }
    }

    private fun snapshotInfos(): Map<SearchEngineType, SearchEngineInfo> = mapOf(
        SearchEngineType.KEYWORD to SearchEngineInfo(
            type = SearchEngineType.KEYWORD,
            isAvailable = true,
            downloadStatus = DownloadStatus.DOWNLOADED,
            downloadProgress = 1f
        ),
        SearchEngineType.GEMMA_EMBEDDINGS to SearchEngineInfo(
            type = SearchEngineType.GEMMA_EMBEDDINGS,
            isAvailable = gemmaEngine.isAvailable,
            downloadStatus = gemmaEngine.downloadStatus.value,
            downloadProgress = gemmaEngine.downloadProgress.value
        ),
        SearchEngineType.GEMINI_NANO to SearchEngineInfo(
            type = SearchEngineType.GEMINI_NANO,
            isAvailable = geminiEngine.isAvailable,
            downloadStatus = geminiEngine.downloadStatus.value,
            downloadProgress = geminiEngine.downloadProgress.value
        )
    )

    private fun refreshInfos() {
        _engineInfosFlow.value = snapshotInfos()
    }

    override val engineInfos: Map<SearchEngineType, SearchEngineInfo>
        get() = snapshotInfos()

    override suspend fun setCurrentEngine(type: SearchEngineType) {
        _currentEngine.value = type
        prefs.edit().putString(KEY_CURRENT_ENGINE, type.name).apply()
        refreshInfos()
    }

    override suspend fun ensureEngineReady(type: SearchEngineType): Boolean {
        if (type == SearchEngineType.KEYWORD) return true
        val engine = getEngine(type) ?: return false
        if (!engine.isAvailable) return false
        if (engine.initialize()) {
            refreshInfos()
            return true
        }
        return downloadModel(type) {}
    }

    override suspend fun downloadModel(type: SearchEngineType, onProgress: (Float) -> Unit): Boolean {
        val engine = getEngine(type) ?: return false
        refreshInfos()
        var lastNotifiedProgress = -1f
        val success = engine.downloadModel { progress ->
            if (progress >= 1f || progress - lastNotifiedProgress >= 0.05f || lastNotifiedProgress < 0f) {
                lastNotifiedProgress = progress
                refreshInfos()
            }
            onProgress(progress)
        }
        if (success) {
            when (type) {
                SearchEngineType.GEMMA_EMBEDDINGS ->
                    prefs.edit().putBoolean(KEY_GEMMA_DOWNLOADED, true).apply()
                SearchEngineType.GEMINI_NANO ->
                    prefs.edit().putBoolean(KEY_GEMINI_DOWNLOADED, true).apply()
                SearchEngineType.KEYWORD -> Unit
            }
            if (_currentEngine.value == type) {
                setCurrentEngine(type)
            }
        }
        refreshInfos()
        return success
    }

    override fun cancelDownload(type: SearchEngineType) {
        getEngine(type)?.cancelDownload()
        refreshInfos()
    }

    override fun deleteModel(type: SearchEngineType): Boolean {
        val deleted = getEngine(type)?.deleteModel() ?: false
        when (type) {
            SearchEngineType.GEMMA_EMBEDDINGS ->
                prefs.edit().putBoolean(KEY_GEMMA_DOWNLOADED, false).apply()
            SearchEngineType.GEMINI_NANO ->
                prefs.edit().putBoolean(KEY_GEMINI_DOWNLOADED, false).apply()
            SearchEngineType.KEYWORD -> Unit
        }
        if (_currentEngine.value == type && type != SearchEngineType.KEYWORD) {
            _currentEngine.value = SearchEngineType.KEYWORD
            prefs.edit().putString(KEY_CURRENT_ENGINE, SearchEngineType.KEYWORD.name).apply()
        }
        refreshInfos()
        return deleted
    }

    override fun getEngine(type: SearchEngineType): AiSearchEngine? = engines[type]

    override fun isAiPromptDismissed(): Boolean =
        prefs.getBoolean(KEY_AI_PROMPT_DISMISSED, false)

    override fun setAiPromptDismissed(dismissed: Boolean) {
        prefs.edit().putBoolean(KEY_AI_PROMPT_DISMISSED, dismissed).apply()
    }

    private companion object {
        const val KEY_CURRENT_ENGINE = "search_engine_current"
        const val KEY_GEMMA_DOWNLOADED = "search_gemma_downloaded"
        const val KEY_GEMINI_DOWNLOADED = "search_gemini_downloaded"
        const val KEY_AI_PROMPT_DISMISSED = "search_ai_prompt_dismissed"
    }
}

class SearchEngineRepositoryProvider {
    companion object {
        @Volatile
        private var instance: SearchEngineRepository? = null

        fun create(context: Context): SearchEngineRepository {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: run {
                    val appContext = context.applicationContext ?: context
                    val prefs = appContext.getSharedPreferences("search_engine_prefs", Context.MODE_PRIVATE)
                    SearchEngineRepositoryImpl(appContext, prefs).also { instance = it }
                }
            }
        }
    }
}
