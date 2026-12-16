package moe.shizuku.manager.labs.assistant

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import moe.shizuku.manager.feature.plugin.LabPluginManager
import moe.shizuku.manager.module.AdbModuleManager

data class SettingsAssistantUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val results: List<AssistantSearchResult> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val suggestedQueries: List<String> = SettingsCatalog.suggestedQueries,
    val fallbackNote: String? = null,
    val searchError: String? = null,
    val modelState: ModelManagerState = ModelManagerState(),
    val allEntries: List<AssistantSettingEntry> = SettingsCatalog.baseEntries
)

class SettingsAssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val keywordEngine = KeywordAssistantEngine()
    private val geminiEngine = GeminiNanoAssistantEngine(appContext)
    private val embeddingEngine = EmbeddingGemmaAssistantEngine(appContext)

    private val coordinator = AssistantSearchCoordinator(
        keywordEngine = keywordEngine,
        geminiSearcher = { q, entries, limit -> geminiEngine.search(q, entries, limit) },
        embeddingSearcher = { q, entries, limit -> embeddingEngine.search(q, entries, limit) }
    )

    private val _uiState = MutableStateFlow(
        SettingsAssistantUiState(
            recentSearches = loadRecentSearches(),
            modelState = ModelManagerState(
                preference = loadEnginePreference(),
                isOffline = !hasNetworkConnection()
            )
        )
    )
    val uiState: StateFlow<SettingsAssistantUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var downloadJob: Job? = null

    init {
        observeEmbeddingState()
        refreshCatalogAndModels()
    }

    private fun observeEmbeddingState() {
        viewModelScope.launch {
            embeddingEngine.status.collect { embStatus ->
                updateModelState {
                    it.copy(
                        embeddingStatus = embStatus,
                        storageUsedBytes = embeddingEngine.storageUsedBytes()
                    )
                }
            }
        }
        viewModelScope.launch {
            embeddingEngine.progress.collect { prog ->
                updateModelState { it.copy(embeddingProgress = prog) }
            }
        }
        viewModelScope.launch {
            embeddingEngine.error.collect { err ->
                updateModelState { it.copy(embeddingError = err) }
            }
        }
    }

    fun refreshCatalogAndModels() {
        viewModelScope.launch {
            val modules = runCatching { AdbModuleManager.listModules(appContext) }.getOrDefault(emptyList())
            val plugins = runCatching { LabPluginManager.loadPlugins(appContext) }.getOrDefault(emptyList())
            val entries = SettingsCatalog.buildEntries(modules, plugins)
            _uiState.update { it.copy(allEntries = entries) }

            updateModelState { it.copy(isOffline = !hasNetworkConnection()) }

            val nanoStatus = geminiEngine.checkAvailability()
            updateModelState {
                it.copy(
                    geminiNanoStatus = nanoStatus,
                    geminiNanoDetail = geminiEngine.lastDetail
                )
            }

            if (embeddingEngine.isModelInstalled()) {
                embeddingEngine.initialize(entries)
            } else if (!embeddingEngine.isSupportedDevice()) {
                updateModelState { it.copy(embeddingStatus = EmbeddingModelStatus.UNSUPPORTED) }
            }
            recomputeActiveEngine()
        }
    }

    fun onQueryChanged(newQuery: String) {
        _uiState.update { it.copy(query = newQuery, searchError = null) }
        searchJob?.cancel()

        if (newQuery.isBlank()) {
            _uiState.update { it.copy(isSearching = false, results = emptyList(), fallbackNote = null) }
            return
        }

        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            executeSearch(newQuery)
        }
    }

    fun submitSearch(query: String = _uiState.value.query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        searchJob?.cancel()
        _uiState.update { it.copy(query = trimmed, searchError = null) }
        recordRecentSearch(trimmed)
        searchJob = viewModelScope.launch {
            executeSearch(trimmed)
        }
    }

    fun clearQuery() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(query = "", isSearching = false, results = emptyList(), fallbackNote = null, searchError = null)
        }
    }

    fun clearRecentSearches() {
        prefs.edit().remove(KEY_RECENT_SEARCHES).apply()
        _uiState.update { it.copy(recentSearches = emptyList()) }
    }

    fun setEnginePreference(preference: EnginePreference) {
        prefs.edit().putString(KEY_ENGINE_PREF, preference.name).apply()
        updateModelState { it.copy(preference = preference) }
        recomputeActiveEngine()
        val currentQuery = _uiState.value.query
        if (currentQuery.isNotBlank()) {
            submitSearch(currentQuery)
        }
    }

    fun downloadEmbeddingModel() {
        if (downloadJob?.isActive == true) return
        updateModelState { it.copy(isOffline = !hasNetworkConnection(), embeddingError = null) }
        if (_uiState.value.modelState.isOffline) {
            updateModelState {
                it.copy(
                    embeddingStatus = EmbeddingModelStatus.FAILED,
                    embeddingError = "No internet connection. Connect to Wi-Fi or mobile data and retry."
                )
            }
            return
        }
        downloadJob = viewModelScope.launch {
            val ok = embeddingEngine.downloadAndInstall(_uiState.value.allEntries)
            recomputeActiveEngine()
            if (ok && _uiState.value.query.isNotBlank()) {
                executeSearch(_uiState.value.query)
            }
        }
    }

    fun cancelEmbeddingDownload() {
        downloadJob?.cancel()
        downloadJob = null
        embeddingEngine.cancelDownload()
        recomputeActiveEngine()
    }

    fun deleteEmbeddingModel() {
        downloadJob?.cancel()
        downloadJob = null
        embeddingEngine.deleteModel()
        recomputeActiveEngine()
        if (_uiState.value.query.isNotBlank()) {
            submitSearch(_uiState.value.query)
        }
    }

    private suspend fun executeSearch(query: String) {
        _uiState.update { it.copy(isSearching = true, searchError = null) }
        val state = _uiState.value
        val modelState = state.modelState
        val geminiAvailable = modelState.geminiNanoStatus == GeminiNanoStatus.AVAILABLE
        val embeddingReady = modelState.embeddingStatus == EmbeddingModelStatus.READY

        val report = runCatching {
            coordinator.search(
                query = query,
                entries = state.allEntries,
                preference = modelState.preference,
                geminiAvailable = geminiAvailable,
                embeddingReady = embeddingReady
            )
        }.getOrElse { err ->
            val fallback = keywordEngine.search(query, state.allEntries)
            _uiState.update {
                it.copy(
                    isSearching = false,
                    results = fallback,
                    searchError = err.message ?: "Search failed; showing keyword results",
                    modelState = it.modelState.copy(activeEngine = ActiveSearchEngine.KEYWORD)
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isSearching = false,
                results = report.results,
                fallbackNote = report.fallbackNote,
                modelState = it.modelState.copy(activeEngine = report.activeEngine)
            )
        }
    }

    private fun recomputeActiveEngine() {
        updateModelState { ms ->
            val effective = coordinator.resolveEffectiveEngine(
                preference = ms.preference,
                geminiAvailable = ms.geminiNanoStatus == GeminiNanoStatus.AVAILABLE,
                embeddingReady = ms.embeddingStatus == EmbeddingModelStatus.READY
            )
            ms.copy(activeEngine = effective, storageUsedBytes = embeddingEngine.storageUsedBytes())
        }
    }

    private inline fun updateModelState(transform: (ModelManagerState) -> ModelManagerState) {
        _uiState.update { it.copy(modelState = transform(it.modelState)) }
    }

    private fun hasNetworkConnection(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun loadEnginePreference(): EnginePreference {
        val saved = prefs.getString(KEY_ENGINE_PREF, null) ?: return EnginePreference.AUTO
        return runCatching { EnginePreference.valueOf(saved) }.getOrDefault(EnginePreference.AUTO)
    }

    private fun loadRecentSearches(): List<String> {
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
        return raw.split("\u001F").filter { it.isNotBlank() }.take(MAX_RECENT_SEARCHES)
    }

    private fun recordRecentSearch(query: String) {
        val updated = (listOf(query) + _uiState.value.recentSearches.filterNot { it.equals(query, ignoreCase = true) })
            .take(MAX_RECENT_SEARCHES)
        prefs.edit().putString(KEY_RECENT_SEARCHES, updated.joinToString("\u001F")).apply()
        _uiState.update { it.copy(recentSearches = updated) }
    }

    override fun onCleared() {
        super.onCleared()
        searchJob?.cancel()
        downloadJob?.cancel()
        geminiEngine.close()
        embeddingEngine.closeEngine()
    }

    private companion object {
        const val PREFS_NAME = "labs_settings_assistant_prefs"
        const val KEY_ENGINE_PREF = "engine_preference"
        const val KEY_RECENT_SEARCHES = "recent_searches"
        const val MAX_RECENT_SEARCHES = 6
        const val SEARCH_DEBOUNCE_MS = 250L
    }
}
