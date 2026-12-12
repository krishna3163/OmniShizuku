package moe.shizuku.manager.search.model

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class SearchEngineRepositoryImpl(
    private val context: Context,
    private val prefs: SharedPreferences
) : SearchEngineRepository {

    private val _currentEngine = MutableStateFlow(SearchEngineType.KEYWORD)
    override val currentEngine: SearchEngineType
        get() = _currentEngine.value

    private val keywordEngine = KeywordSearchEngine()
    private val gemmaEngine = GemmaEmbeddingSearchEngine(context)
    private val geminiEngine = GeminiNanoSearchEngine(context)

    private val engines = mutableMapOf<SearchEngineType, AiSearchEngine>()

    init {
        engines[SearchEngineType.KEYWORD] = keywordEngine
        engines[SearchEngineType.GEMMA_EMBEDDINGS] = gemmaEngine
        engines[SearchEngineType.GEMINI_NANO] = geminiEngine

        loadCurrentEngine()
        initializeEngines()
    }

    private fun loadCurrentEngine() {
        val saved = prefs.getString(KEY_CURRENT_ENGINE, null) ?: return
        _currentEngine.value = runCatching { SearchEngineType.valueOf(saved) }
            .getOrDefault(SearchEngineType.KEYWORD)
    }

    private fun initializeEngines() {
        CoroutineScope(Dispatchers.IO).launch {
            keywordEngine.initialize()
            gemmaEngine.initialize()
            geminiEngine.initialize()
        }
    }

    override val engineInfos: Map<SearchEngineType, SearchEngineInfo>
        get() = mapOf(
            SearchEngineType.KEYWORD to SearchEngineInfo(
                type = SearchEngineType.KEYWORD,
                isAvailable = true,
                downloadStatus = DownloadStatus.DOWNLOADED
            ),
            SearchEngineType.GEMMA_EMBEDDINGS to SearchEngineInfo(
                type = SearchEngineType.GEMMA_EMBEDDINGS,
                isAvailable = gemmaEngine.isAvailable,
                downloadStatus = gemmaEngine.downloadStatus.value
            ),
            SearchEngineType.GEMINI_NANO to SearchEngineInfo(
                type = SearchEngineType.GEMINI_NANO,
                isAvailable = geminiEngine.isAvailable,
                downloadStatus = geminiEngine.downloadStatus.value
            )
        )

    override suspend fun setCurrentEngine(type: SearchEngineType) {
        _currentEngine.value = type
        prefs.edit().putString(KEY_CURRENT_ENGINE, type.name).apply()
    }

    override suspend fun downloadModel(type: SearchEngineType, onProgress: (Float) -> Unit): Boolean {
        val engine = getEngine(type) ?: return false
        val success = engine.downloadModel(onProgress)
        if (success) {
            when (type) {
                SearchEngineType.GEMMA_EMBEDDINGS ->
                    prefs.edit().putBoolean(KEY_GEMMA_DOWNLOADED, true).apply()
                SearchEngineType.GEMINI_NANO ->
                    prefs.edit().putBoolean(KEY_GEMINI_DOWNLOADED, true).apply()
                SearchEngineType.KEYWORD -> Unit
            }
        }
        return success
    }

    override fun getEngine(type: SearchEngineType): AiSearchEngine? = engines[type]

    private companion object {
        const val KEY_CURRENT_ENGINE = "search_engine_current"
        const val KEY_GEMMA_DOWNLOADED = "search_gemma_downloaded"
        const val KEY_GEMINI_DOWNLOADED = "search_gemini_downloaded"
    }
}

class SearchEngineRepositoryProvider {
    companion object {
        fun create(context: Context): SearchEngineRepository {
            val prefs = context.getSharedPreferences("search_engine_prefs", Context.MODE_PRIVATE)
            return SearchEngineRepositoryImpl(context, prefs)
        }
    }
}
