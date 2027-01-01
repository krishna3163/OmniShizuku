package moe.shizuku.manager.wallpaper.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import moe.shizuku.manager.wallpaper.data.WallpaperApiRegistry
import moe.shizuku.manager.wallpaper.data.WallpaperPreferences
import moe.shizuku.manager.wallpaper.data.WallpaperRepository
import moe.shizuku.manager.wallpaper.engine.WallpaperApplyManager
import moe.shizuku.manager.wallpaper.engine.WallpaperDownloadManager
import moe.shizuku.manager.wallpaper.model.ExperimentSupportStatus
import moe.shizuku.manager.wallpaper.model.WallpaperCollection
import moe.shizuku.manager.wallpaper.model.WallpaperCompatibilityInfo
import moe.shizuku.manager.wallpaper.model.WallpaperDownloadItem
import moe.shizuku.manager.wallpaper.model.WallpaperFilterState
import moe.shizuku.manager.wallpaper.model.WallpaperFitMode
import moe.shizuku.manager.wallpaper.model.WallpaperItem
import moe.shizuku.manager.wallpaper.model.WallpaperLabConfig
import moe.shizuku.manager.wallpaper.model.WallpaperLabExperiment
import moe.shizuku.manager.wallpaper.model.WallpaperQuality
import moe.shizuku.manager.wallpaper.model.WallpaperSettings
import moe.shizuku.manager.wallpaper.model.WallpaperSourceDescriptor
import moe.shizuku.manager.wallpaper.model.WallpaperTargetScreen
import moe.shizuku.manager.wallpaper.worker.WallpaperAutoWorker
import java.io.File

enum class WallpaperHubTab(val label: String) {
    DISCOVER("Discover"),
    CATEGORIES("Categories"),
    LIBRARY("Library"),
    DOWNLOADS("Downloads"),
    SETTINGS("Auto & More"),
    LABS("Labs")
}

data class WallpaperFeedUiState(
    val items: List<WallpaperItem> = emptyList(),
    val dailyWallpaper: WallpaperItem? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val currentPage: Int = 1,
    val canLoadMore: Boolean = true,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val activeFilters: Map<String, String> = emptyMap(),
    val selectedIds: Set<String> = emptySet(),
    val cacheSizeBytes: Long = 0L,
    val isLowStorage: Boolean = false
)

class WallpaperViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = WallpaperRepository(application)
    private val prefs = WallpaperPreferences(application)
    private val downloadManager = WallpaperDownloadManager.getInstance(application)

    val sources: List<WallpaperSourceDescriptor> = WallpaperApiRegistry.descriptors
    val compatibility: WallpaperCompatibilityInfo = WallpaperApplyManager.queryCompatibility(application)

    private val _filterState = MutableStateFlow(WallpaperFilterState())
    val filterState: StateFlow<WallpaperFilterState> = _filterState.asStateFlow()

    private val _feedState = MutableStateFlow(WallpaperFeedUiState())
    val feedState: StateFlow<WallpaperFeedUiState> = _feedState.asStateFlow()

    val favorites: StateFlow<List<WallpaperItem>> = repo.favoritesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadsLibrary: StateFlow<List<WallpaperItem>> = repo.downloadsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyViewed: StateFlow<List<WallpaperItem>> = repo.recentlyViewedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val appliedHistory: StateFlow<List<WallpaperItem>> = repo.appliedHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val collections: StateFlow<List<WallpaperCollection>> = repo.collectionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchHistory: StateFlow<List<String>> = repo.searchHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadQueue: StateFlow<List<WallpaperDownloadItem>> = downloadManager.downloads

    val settings: StateFlow<WallpaperSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WallpaperSettings())

    val labConfig: StateFlow<WallpaperLabConfig> = prefs.labConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WallpaperLabConfig())

    val visibleItems: StateFlow<List<WallpaperItem>> = combine(
        _feedState,
        _filterState,
        favorites
    ) { feed, filter, favs ->
        val favIds = favs.map { it.id }.toSet()
        val synced = feed.items.map { item ->
            if (item.id in favIds) item.copy(isFavorite = true) else item
        }
        filter.applyTo(synced)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val labExperiments: StateFlow<List<WallpaperLabExperiment>> = labConfig.combine(_feedState) { cfg, _ ->
        buildList {
            add(
                WallpaperLabExperiment(
                    id = "dynamic_palette",
                    title = "Material You Dynamic Palette Extraction",
                    description = "Extracts dominant, vibrant, muted, and dark/light tonal swatches from any wallpaper using AndroidX Palette.",
                    status = if (compatibility.dynamicColorSupported) ExperimentSupportStatus.SUPPORTED else ExperimentSupportStatus.EXPERIMENTAL,
                    enabled = cfg.dynamicPaletteEnabled,
                    availabilityReason = if (compatibility.dynamicColorSupported) {
                        "Android ${compatibility.androidVersion} (API ${compatibility.sdkInt}) supports Material You dynamic color."
                    } else {
                        "Android < 12 uses app-level Palette extraction fallback."
                    }
                )
            )
            add(
                WallpaperLabExperiment(
                    id = "parallax_motion",
                    title = "Gyroscope / Rotation Parallax Depth",
                    description = "Drives real-time wallpaper layer translation from hardware rotation/accelerometer sensors.",
                    status = if (compatibility.rotationSensorAvailable) ExperimentSupportStatus.EXPERIMENTAL else ExperimentSupportStatus.UNSUPPORTED,
                    enabled = cfg.parallaxMotionEnabled && compatibility.rotationSensorAvailable,
                    availabilityReason = if (compatibility.rotationSensorAvailable) {
                        "Hardware motion sensor detected on this device."
                    } else {
                        "No rotation or accelerometer sensor detected on this device."
                    }
                )
            )
            add(
                WallpaperLabExperiment(
                    id = "render_effect_blur",
                    title = "GPU RenderEffect & Stack Blur Pipeline",
                    description = "Tests hardware RenderEffect blur (API 31+) and off-main-thread CPU stack blur with live radius control.",
                    status = if (compatibility.renderEffectSupported) ExperimentSupportStatus.SUPPORTED else ExperimentSupportStatus.EXPERIMENTAL,
                    enabled = cfg.renderEffectBlurEnabled,
                    availabilityReason = if (compatibility.renderEffectSupported) {
                        "API ${compatibility.sdkInt} supports native RenderEffect."
                    } else {
                        "Running CPU stack-blur fallback on API ${compatibility.sdkInt}."
                    }
                )
            )
            add(
                WallpaperLabExperiment(
                    id = "home_lock_overlay",
                    title = "Home & Lock Screen Legibility Overlay",
                    description = "Simulates system clock, date, and launcher icon grid contrast over candidate wallpapers before applying.",
                    status = ExperimentSupportStatus.SUPPORTED,
                    enabled = cfg.homeLockOverlayEnabled,
                    availabilityReason = "Available on all Android versions."
                )
            )
            add(
                WallpaperLabExperiment(
                    id = "live_media_preview",
                    title = "Video & GIF Live Wallpaper Lab",
                    description = "Muted looping playback for imported MP4/GIF clips and system Live Wallpaper picker integration.",
                    status = if (compatibility.liveWallpaperSupported) ExperimentSupportStatus.EXPERIMENTAL else ExperimentSupportStatus.UNSUPPORTED,
                    enabled = cfg.liveMediaPreviewEnabled,
                    availabilityReason = if (compatibility.liveWallpaperSupported) {
                        "Device declares FEATURE_LIVE_WALLPAPER; in-app video/GIF preview + system chooser available."
                    } else {
                        "Device does not declare FEATURE_LIVE_WALLPAPER; in-app preview only."
                    }
                )
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshFeed(isPullToRefresh = false)
        loadDailyWallpaper()
        refreshStorageStats()
    }

    fun refreshStorageStats() {
        _feedState.update {
            it.copy(
                cacheSizeBytes = downloadManager.getCacheSizeBytes(),
                isLowStorage = downloadManager.isLowStorage()
            )
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            val freed = downloadManager.clearCache()
            refreshStorageStats()
            val mb = String.format("%.1f MB", freed / (1024f * 1024f))
            _feedState.update { it.copy(statusMessage = "Cleared $mb of cached images") }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repo.clearHistory()
            repo.clearSearchHistory()
            _feedState.update { it.copy(statusMessage = "Cleared view, apply, and search history") }
        }
    }

    fun loadDailyWallpaper() {
        viewModelScope.launch {
            repo.fetchDailyWallpaper().onSuccess { daily ->
                _feedState.update { it.copy(dailyWallpaper = daily) }
            }
        }
    }

    fun fetchRandomWallpaper(onLoaded: (WallpaperItem) -> Unit) {
        viewModelScope.launch {
            val source = _filterState.value.sourceKey
            repo.fetchRandomWallpaper(source)
                .onSuccess(onLoaded)
                .onFailure { err ->
                    _feedState.update { it.copy(statusMessage = err.message ?: "Failed to load random wallpaper") }
                }
        }
    }

    fun refreshFeed(isPullToRefresh: Boolean = true) {
        viewModelScope.launch {
            val filter = _filterState.value
            val descriptor = sources.firstOrNull { it.key == filter.sourceKey }
            val tags = buildList {
                if (filter.query.isNotBlank()) add(filter.query.trim())
                if (filter.category != "All" && descriptor?.supportsTags == true) add(filter.category)
            }
            _feedState.update {
                it.copy(
                    isLoading = !isPullToRefresh && it.items.isEmpty(),
                    isRefreshing = isPullToRefresh,
                    errorMessage = null,
                    currentPage = 1,
                    canLoadMore = true
                )
            }
            repo.loadPage(
                sourceKey = filter.sourceKey,
                page = 1,
                filters = _feedState.value.activeFilters,
                tags = tags,
                communityName = descriptor?.defaultCommunity
            ).onSuccess { items ->
                _feedState.update {
                    it.copy(
                        items = items,
                        isLoading = false,
                        isRefreshing = false,
                        currentPage = 1,
                        canLoadMore = items.isNotEmpty(),
                        errorMessage = if (items.isEmpty()) "No wallpapers found for this filter." else null
                    )
                }
            }.onFailure { err ->
                _feedState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = err.message ?: "Failed to load wallpapers"
                    )
                }
            }
        }
    }

    fun loadNextPage() {
        val current = _feedState.value
        if (current.isLoading || current.isLoadingMore || !current.canLoadMore) return
        viewModelScope.launch {
            val nextPage = current.currentPage + 1
            val filter = _filterState.value
            val descriptor = sources.firstOrNull { it.key == filter.sourceKey }
            val tags = buildList {
                if (filter.query.isNotBlank()) add(filter.query.trim())
                if (filter.category != "All" && descriptor?.supportsTags == true) add(filter.category)
            }
            _feedState.update { it.copy(isLoadingMore = true) }
            repo.loadPage(
                sourceKey = filter.sourceKey,
                page = nextPage,
                filters = current.activeFilters,
                tags = tags,
                communityName = descriptor?.defaultCommunity
            ).onSuccess { nextItems ->
                _feedState.update { state ->
                    val existingIds = state.items.mapTo(HashSet()) { it.id }
                    val uniqueNew = nextItems.filterNot { it.id in existingIds }
                    state.copy(
                        items = state.items + uniqueNew,
                        isLoadingMore = false,
                        currentPage = nextPage,
                        canLoadMore = uniqueNew.isNotEmpty()
                    )
                }
            }.onFailure {
                _feedState.update { it.copy(isLoadingMore = false, canLoadMore = false) }
            }
        }
    }

    fun selectSource(sourceKey: String) {
        if (_filterState.value.sourceKey == sourceKey) return
        _filterState.update { it.copy(sourceKey = sourceKey) }
        _feedState.update { it.copy(activeFilters = emptyMap(), items = emptyList()) }
        refreshFeed(isPullToRefresh = false)
    }

    fun selectCategory(category: String) {
        _filterState.update { it.copy(category = category) }
        val descriptor = sources.firstOrNull { it.key == _filterState.value.sourceKey }
        if (descriptor?.supportsTags == true) {
            refreshFeed(isPullToRefresh = false)
        }
    }

    fun updateSearchQuery(query: String, submit: Boolean = false) {
        _filterState.update { it.copy(query = query) }
        if (submit) {
            viewModelScope.launch {
                repo.recordSearchQuery(query)
            }
            refreshFeed(isPullToRefresh = false)
        }
    }

    fun updateFilterState(transform: (WallpaperFilterState) -> WallpaperFilterState) {
        _filterState.update(transform)
    }

    fun setApiFilter(key: String, value: String) {
        _feedState.update { state ->
            state.copy(activeFilters = state.activeFilters + (key to value))
        }
        refreshFeed(isPullToRefresh = false)
    }

    fun toggleFavorite(item: WallpaperItem) {
        viewModelScope.launch {
            val fav = repo.toggleFavorite(item)
            _feedState.update { state ->
                state.copy(
                    items = state.items.map { if (it.id == item.id) it.copy(isFavorite = fav) else it }
                )
            }
        }
    }

    fun markViewed(item: WallpaperItem) {
        viewModelScope.launch {
            repo.markViewed(item)
        }
    }

    fun applyWallpaper(
        item: WallpaperItem,
        target: WallpaperTargetScreen,
        fitMode: WallpaperFitMode = WallpaperFitMode.FILL
    ) {
        viewModelScope.launch {
            _feedState.update { it.copy(statusMessage = "Applying wallpaper...") }
            val result = WallpaperApplyManager.applyFromUrlOrFile(
                context = getApplication(),
                urlOrPath = item.localPath ?: item.imgSrc,
                target = target,
                fitMode = fitMode
            )
            result.onSuccess { msg ->
                repo.markApplied(item)
                _feedState.update { it.copy(statusMessage = msg) }
            }.onFailure { err ->
                _feedState.update { it.copy(statusMessage = "Apply failed: ${err.message ?: "Unknown error"}") }
            }
        }
    }

    fun restorePreviousWallpaper(target: WallpaperTargetScreen) {
        viewModelScope.launch {
            WallpaperApplyManager.restorePreviousWallpaper(getApplication(), target)
                .onSuccess { msg -> _feedState.update { it.copy(statusMessage = msg) } }
                .onFailure { err -> _feedState.update { it.copy(statusMessage = err.message ?: "Restore failed") } }
        }
    }

    fun enqueueDownload(item: WallpaperItem, quality: WallpaperQuality = settings.value.defaultQuality) {
        downloadManager.enqueue(
            wallpaper = item,
            quality = quality,
            notifyOnComplete = settings.value.downloadNotifications
        )
        _feedState.update { it.copy(statusMessage = "Queued ${quality.label} download") }
    }

    fun pauseDownload(id: String) = downloadManager.pause(id)
    fun resumeDownload(id: String) = downloadManager.resume(id, settings.value.downloadNotifications)
    fun cancelDownload(id: String) = downloadManager.cancel(id)
    fun retryDownload(id: String) = downloadManager.retry(id, settings.value.downloadNotifications)

    fun importFromGallery(uri: Uri, onImported: (WallpaperItem) -> Unit = {}) {
        viewModelScope.launch {
            repo.importFromUri(uri)
                .onSuccess { item ->
                    _feedState.update { it.copy(statusMessage = "Imported image to Personal Library") }
                    onImported(item)
                }
                .onFailure { err ->
                    _feedState.update { it.copy(statusMessage = "Import failed: ${err.message}") }
                }
        }
    }

    fun createCollection(name: String, description: String = "") {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.createCollection(name, description)
            _feedState.update { it.copy(statusMessage = "Created collection \"$name\"") }
        }
    }

    fun deleteCollection(id: Long) {
        viewModelScope.launch {
            repo.deleteCollection(id)
        }
    }

    fun addToCollection(collectionId: Long, item: WallpaperItem) {
        viewModelScope.launch {
            repo.addToCollection(collectionId, item)
            _feedState.update { it.copy(statusMessage = "Added to collection") }
        }
    }

    fun toggleSelection(id: String) {
        _feedState.update { state ->
            val next = if (id in state.selectedIds) state.selectedIds - id else state.selectedIds + id
            state.copy(selectedIds = next)
        }
    }

    fun clearSelection() {
        _feedState.update { it.copy(selectedIds = emptySet()) }
    }

    fun bulkDeleteSelected() {
        val ids = _feedState.value.selectedIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repo.deleteItems(ids)
            _feedState.update { it.copy(selectedIds = emptySet(), statusMessage = "Deleted ${ids.size} items") }
        }
    }

    fun bulkDownloadSelected(allAvailable: List<WallpaperItem>) {
        val ids = _feedState.value.selectedIds
        val targets = allAvailable.filter { it.id in ids }
        targets.forEach { enqueueDownload(it) }
        _feedState.update { it.copy(selectedIds = emptySet(), statusMessage = "Queued ${targets.size} downloads") }
    }

    fun updateSettings(transform: (WallpaperSettings) -> WallpaperSettings) {
        viewModelScope.launch {
            val updated = prefs.updateSettings(transform)
            WallpaperAutoWorker.syncSchedule(getApplication(), updated)
        }
    }

    fun runAutoChangeNow() {
        WallpaperAutoWorker.runNow(getApplication())
        _feedState.update { it.copy(statusMessage = "Auto wallpaper change queued") }
    }

    fun setExperimentEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch {
            prefs.updateLabConfig { cfg ->
                when (id) {
                    "dynamic_palette" -> cfg.copy(dynamicPaletteEnabled = enabled)
                    "parallax_motion" -> cfg.copy(parallaxMotionEnabled = enabled)
                    "render_effect_blur" -> cfg.copy(renderEffectBlurEnabled = enabled)
                    "home_lock_overlay" -> cfg.copy(homeLockOverlayEnabled = enabled)
                    "live_media_preview" -> cfg.copy(liveMediaPreviewEnabled = enabled)
                    else -> cfg
                }
            }
        }
    }

    fun updateLabConfig(transform: (WallpaperLabConfig) -> WallpaperLabConfig) {
        viewModelScope.launch {
            prefs.updateLabConfig(transform)
        }
    }

    fun resetLabConfig() {
        viewModelScope.launch {
            prefs.resetLabConfig()
            _feedState.update { it.copy(statusMessage = "Wallpaper Labs settings reset to defaults") }
        }
    }

    fun buildShareIntent(item: WallpaperItem): Intent {
        val localFile = item.localPath?.let { File(it) }?.takeIf { it.exists() }
        if (localFile != null) {
            val app = getApplication<Application>()
            val uri = runCatching {
                FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", localFile)
            }.getOrNull()
            if (uri != null) {
                return Intent(Intent.ACTION_SEND).apply {
                    type = "image/*"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "${item.title} (${item.sourceName})")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.url ?: item.imgSrc}")
        }
    }

    fun clearStatusMessage() {
        _feedState.update { it.copy(statusMessage = null) }
    }
}
