package moe.shizuku.manager.search.model

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.rx3.RxDataStore
import androidx.datastore.rx3.RxDataStoreBuilder
import io.reactivex.rxjava3.core.Flowable
import io.reactivex.rxjava3.core.Single
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class SearchEngineRepositoryImpl(
    private val context: Context,
    private val dataStore: RxDataStore<Preferences>
) : SearchEngineRepository {

    private val KEY_CURRENT_ENGINE = stringPreferencesKey("search_engine_current")
    private val KEY_GEMMA_DOWNLOADED = preferencesKey<Boolean>("search_gemma_downloaded")
    private val KEY_GEMINI_DOWNLOADED = preferencesKey<Boolean>("search_gemini_downloaded")

    private val _currentEngine = MutableStateFlow<SearchEngineType>(SearchEngineType.KEYWORD)
    override val currentEngine: SearchEngineType
        get() = _currentEngine.value

    private val keywordEngine = KeywordSearchEngine()
    private val gemmaEngine: GemmaEmbeddingSearchEngine
    private val geminiEngine: GeminiNanoSearchEngine

    private val engines = mutableMapOf<SearchEngineType, AiSearchEngine>()

    init {
        gemmaEngine = GemmaEmbeddingSearchEngine(context)
        geminiEngine = GeminiNanoSearchEngine(context)
        
        engines[SearchEngineType.KEYWORD] = keywordEngine
        engines[SearchEngineType.GEMMA_EMBEDDINGS] = gemmaEngine
        engines[SearchEngineType.GEMINI_NANO] = geminiEngine

        loadCurrentEngine()
        initializeEngines()
    }

    private fun loadCurrentEngine() {
        CoroutineScope(Dispatchers.IO).launch {
            val engineName = dataStore.data
                .map { prefs -> prefs[KEY_CURRENT_ENGINE] ?: SearchEngineType.KEYWORD.name }
                .firstOrNull()
                .await()
            _currentEngine.value = SearchEngineType.valueOf(engineName)
        }
    }

    private fun initializeEngines() {
        CoroutineScope(Dispatchers.IO).launch {
            keywordEngine.initialize()
            gemmaEngine.initialize()
            geminiEngine.initialize()
        }
    }

    override val engineInfos: Map<SearchEngineType, SearchModels.SearchEngineInfo>
        get() = mapOf(
            SearchEngineType.KEYWORD to SearchModels.SearchEngineInfo(
                type = SearchEngineType.KEYWORD,
                isAvailable = true,
                downloadStatus = SearchModels.DownloadStatus.DOWNLOADED
            ),
            SearchEngineType.GEMMA_EMBEDDINGS to SearchModels.SearchEngineInfo(
                type = SearchEngineType.GEMMA_EMBEDDINGS,
                isAvailable = gemmaEngine.isAvailable,
                downloadStatus = gemmaEngine.downloadStatus.value
            ),
            SearchEngineType.GEMINI_NANO to SearchModels.SearchEngineInfo(
                type = SearchEngineType.GEMINI_NANO,
                isAvailable = geminiEngine.isAvailable,
                downloadStatus = geminiEngine.downloadStatus.value
            )
        )

    override suspend fun setCurrentEngine(type: SearchEngineType) {
        _currentEngine.value = type
        dataStore.updateDataAsync { prefs ->
            prefs.putString(KEY_CURRENT_ENGINE, type.name)
        }.await()
    }

    override suspend fun downloadModel(type: SearchEngineType, onProgress: (Float) -> Unit): Boolean {
        val engine = getEngine(type) ?: return false
        val success = engine.downloadModel(onProgress)
        if (success) {
            when (type) {
                SearchEngineType.GEMMA_EMBEDDINGS -> {
                    dataStore.updateDataAsync { prefs ->
                        prefs.putBoolean(KEY_GEMMA_DOWNLOADED, true)
                    }.await()
                }
                SearchEngineType.GEMINI_NANO -> {
                    dataStore.updateDataAsync { prefs ->
                        prefs.putBoolean(KEY_GEMINI_DOWNLOADED, true)
                    }.await()
                }
            }
        }
        return success
    }

    override fun getEngine(type: SearchEngineType): AiSearchEngine? = engines[type]
}

class SearchEngineRepositoryProvider {
    companion object {
        @Suppress("UNUSED_PARAMETER")
        fun create(context: Context): SearchEngineRepository {
            val dataStore = RxDataStoreBuilder(context, "search_engine_prefs").build()
            return SearchEngineRepositoryImpl(context, dataStore)
        }
    }
}