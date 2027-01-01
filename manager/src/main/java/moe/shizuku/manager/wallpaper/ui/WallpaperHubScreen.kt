package moe.shizuku.manager.wallpaper.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import moe.shizuku.manager.ui.compose.BounceDefaults
import moe.shizuku.manager.ui.compose.BouncyActionPill
import moe.shizuku.manager.ui.compose.BouncyAssistChip
import moe.shizuku.manager.ui.compose.BouncyFilledTonalIconButton
import moe.shizuku.manager.ui.compose.BouncyFilterChip
import moe.shizuku.manager.ui.compose.BouncyFloatingActionButton
import moe.shizuku.manager.ui.compose.BouncyIconButton
import moe.shizuku.manager.ui.compose.BouncySuggestionChip
import moe.shizuku.manager.ui.compose.bounceClickable
import moe.shizuku.manager.wallpaper.model.BUILTIN_WALLPAPER_CATEGORIES
import moe.shizuku.manager.wallpaper.model.DownloadStatus
import moe.shizuku.manager.wallpaper.model.WallpaperDownloadItem
import moe.shizuku.manager.wallpaper.model.WallpaperFitMode
import moe.shizuku.manager.wallpaper.model.WallpaperItem
import moe.shizuku.manager.wallpaper.model.WallpaperOrientation
import moe.shizuku.manager.wallpaper.model.WallpaperQuality
import moe.shizuku.manager.wallpaper.model.WallpaperResolutionFilter
import moe.shizuku.manager.wallpaper.model.WallpaperSortBy
import moe.shizuku.manager.wallpaper.model.WallpaperTargetScreen
import moe.shizuku.manager.wallpaper.viewmodel.WallpaperHubTab
import moe.shizuku.manager.wallpaper.viewmodel.WallpaperViewModel

private enum class LibrarySubTab(val label: String) {
    FAVORITES("Favorites"),
    DOWNLOADS("Downloads"),
    VIEWED("Recently Viewed"),
    APPLIED("Applied"),
    COLLECTIONS("Collections")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WallpaperHubScreen(
    initialTab: WallpaperHubTab = WallpaperHubTab.DISCOVER,
    onBack: () -> Unit,
    vm: WallpaperViewModel = viewModel()
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val filterState by vm.filterState.collectAsStateWithLifecycle()
    val feedState by vm.feedState.collectAsStateWithLifecycle()
    val visibleItems by vm.visibleItems.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val downloadsLib by vm.downloadsLibrary.collectAsStateWithLifecycle()
    val recentlyViewed by vm.recentlyViewed.collectAsStateWithLifecycle()
    val appliedHistory by vm.appliedHistory.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val searchHistory by vm.searchHistory.collectAsStateWithLifecycle()
    val downloadQueue by vm.downloadQueue.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(initialTab) }
    var detailSession by remember { mutableStateOf<Pair<List<WallpaperItem>, Int>?>(null) }
    var editingWallpaper by remember { mutableStateOf<WallpaperItem?>(null) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showNewCollectionDialog by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            vm.importFromGallery(uri) { imported ->
                detailSession = listOf(imported) to 0
            }
        }
    }

    LaunchedEffect(feedState.statusMessage) {
        feedState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.clearStatusMessage()
        }
    }

    // Sub-screen navigation for Editor and Immersive Detail Preview
    val editing = editingWallpaper
    if (editing != null) {
        WallpaperEditorScreen(
            wallpaper = editing,
            onBack = { editingWallpaper = null }
        )
        return
    }

    val detail = detailSession
    if (detail != null) {
        WallpaperDetailScreen(
            items = detail.first,
            initialIndex = detail.second,
            collections = collections,
            onBack = { detailSession = null },
            onToggleFavorite = vm::toggleFavorite,
            onMarkViewed = vm::markViewed,
            onApply = vm::applyWallpaper,
            onRestorePrevious = vm::restorePreviousWallpaper,
            onDownload = vm::enqueueDownload,
            onAddToCollection = vm::addToCollection,
            onOpenEditor = { item -> editingWallpaper = item },
            onShare = { item ->
                runCatching {
                    context.startActivity(
                        android.content.Intent.createChooser(vm.buildShareIntent(item), "Share Wallpaper")
                    )
                }
            }
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (currentTab == WallpaperHubTab.DISCOVER || currentTab == WallpaperHubTab.LIBRARY) {
                BouncyFloatingActionButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) {
                    Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = "Import from Gallery")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BouncyFilledTonalIconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Wallpaper Studio",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (feedState.selectedIds.isNotEmpty()) {
                            "${feedState.selectedIds.size} selected"
                        } else {
                            "Material 3 · ${vm.sources.size} Live Sources"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (feedState.selectedIds.isNotEmpty()) {
                    BouncyIconButton(onClick = { vm.bulkDownloadSelected(visibleItems + favorites + downloadsLib) }) {
                        Icon(Icons.Outlined.Download, contentDescription = "Bulk Download")
                    }
                    BouncyIconButton(onClick = vm::bulkDeleteSelected) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Bulk Delete")
                    }
                    BouncyIconButton(onClick = vm::clearSelection) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear Selection")
                    }
                } else {
                    BouncyFilledTonalIconButton(
                        onClick = {
                            vm.fetchRandomWallpaper { picked ->
                                detailSession = listOf(picked) to 0
                            }
                        }
                    ) {
                        Icon(Icons.Outlined.Shuffle, contentDescription = "Random Wallpaper")
                    }
                }
            }

            // Global Bounce Navigation Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WallpaperHubTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        WallpaperHubTab.DISCOVER -> Icons.Outlined.Explore
                        WallpaperHubTab.CATEGORIES -> Icons.Outlined.Category
                        WallpaperHubTab.LIBRARY -> Icons.Outlined.CollectionsBookmark
                        WallpaperHubTab.DOWNLOADS -> Icons.Outlined.Download
                        WallpaperHubTab.SETTINGS -> Icons.Outlined.Settings
                        WallpaperHubTab.LABS -> Icons.Outlined.Science
                    }
                    BouncyFilterChip(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        label = { Text(tab.label) },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }
            }

            // Active Tab Content
            when (currentTab) {
                WallpaperHubTab.DISCOVER -> {
                    DiscoverContent(
                        vm = vm,
                        items = visibleItems,
                        dailyWallpaper = feedState.dailyWallpaper,
                        isLoading = feedState.isLoading,
                        isRefreshing = feedState.isRefreshing,
                        isLoadingMore = feedState.isLoadingMore,
                        errorMessage = feedState.errorMessage,
                        gridColumns = settings.gridColumns,
                        selectedIds = feedState.selectedIds,
                        searchHistory = searchHistory,
                        activeFilterCount = filterState.activeFilterCount,
                        onOpenFilters = { showFilterSheet = true },
                        onOpenDetail = { list, idx -> detailSession = list to idx },
                        onToggleFavorite = vm::toggleFavorite,
                        onToggleSelect = vm::toggleSelection
                    )
                }

                WallpaperHubTab.CATEGORIES -> {
                    CategoriesContent(
                        selectedCategory = filterState.category,
                        collections = collections,
                        onSelectCategory = { cat ->
                            vm.selectCategory(cat)
                            currentTab = WallpaperHubTab.DISCOVER
                        },
                        onCreateCollection = { showNewCollectionDialog = true },
                        onDeleteCollection = vm::deleteCollection
                    )
                }

                WallpaperHubTab.LIBRARY -> {
                    LibraryContent(
                        favorites = favorites,
                        downloads = downloadsLib,
                        recentlyViewed = recentlyViewed,
                        appliedHistory = appliedHistory,
                        collections = collections,
                        gridColumns = settings.gridColumns,
                        selectedIds = feedState.selectedIds,
                        onOpenDetail = { list, idx -> detailSession = list to idx },
                        onToggleFavorite = vm::toggleFavorite,
                        onToggleSelect = vm::toggleSelection,
                        onCreateCollection = { showNewCollectionDialog = true }
                    )
                }

                WallpaperHubTab.DOWNLOADS -> {
                    DownloadsContent(
                        queue = downloadQueue,
                        isLowStorage = feedState.isLowStorage,
                        cacheSizeBytes = feedState.cacheSizeBytes,
                        onPause = vm::pauseDownload,
                        onResume = vm::resumeDownload,
                        onCancel = vm::cancelDownload,
                        onRetry = vm::retryDownload,
                        onClearCache = vm::clearCache
                    )
                }

                WallpaperHubTab.SETTINGS -> {
                    WallpaperSettingsContent(
                        vm = vm,
                        cacheSizeBytes = feedState.cacheSizeBytes
                    )
                }

                WallpaperHubTab.LABS -> {
                    WallpaperLabsScreen(
                        viewModel = vm,
                        sampleWallpaper = feedState.dailyWallpaper ?: visibleItems.firstOrNull()
                    )
                }
            }
        }
    }

    if (showFilterSheet) {
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Search & Multi-Filters", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

                Text("Orientation", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WallpaperOrientation.entries.forEach { ori ->
                        BouncyFilterChip(
                            selected = filterState.orientation == ori,
                            onClick = { vm.updateFilterState { it.copy(orientation = ori) } },
                            label = { Text(ori.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }

                Text("Minimum Resolution", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WallpaperResolutionFilter.entries.forEach { res ->
                        BouncyFilterChip(
                            selected = filterState.minResolution == res,
                            onClick = { vm.updateFilterState { it.copy(minResolution = res) } },
                            label = { Text(res.label) }
                        )
                    }
                }

                Text("Sort By", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WallpaperSortBy.entries.forEach { sort ->
                        BouncyFilterChip(
                            selected = filterState.sortBy == sort,
                            onClick = { vm.updateFilterState { it.copy(sortBy = sort) } },
                            label = { Text(sort.label) }
                        )
                    }
                }

                Text("Format", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "JPG", "PNG", "WEBP", "GIF").forEach { fmt ->
                        BouncyFilterChip(
                            selected = filterState.formatFilter == fmt,
                            onClick = { vm.updateFilterState { it.copy(formatFilter = fmt) } },
                            label = { Text(fmt) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = {
                        vm.updateFilterState {
                            it.copy(
                                category = "All",
                                orientation = WallpaperOrientation.ALL,
                                minResolution = WallpaperResolutionFilter.ANY,
                                formatFilter = "All",
                                sortBy = WallpaperSortBy.LATEST
                            )
                        }
                    }) {
                        Text("Reset Filters")
                    }
                    BouncyActionPill(onClick = { showFilterSheet = false }) {
                        Text("Apply")
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showNewCollectionDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewCollectionDialog = false },
            title = { Text("New Collection") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Collection Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description (optional)") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.createCollection(name, desc)
                    showNewCollectionDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewCollectionDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscoverContent(
    vm: WallpaperViewModel,
    items: List<WallpaperItem>,
    dailyWallpaper: WallpaperItem?,
    isLoading: Boolean,
    isRefreshing: Boolean,
    isLoadingMore: Boolean,
    errorMessage: String?,
    gridColumns: Int,
    selectedIds: Set<String>,
    searchHistory: List<String>,
    activeFilterCount: Int,
    onOpenFilters: () -> Unit,
    onOpenDetail: (List<WallpaperItem>, Int) -> Unit,
    onToggleFavorite: (WallpaperItem) -> Unit,
    onToggleSelect: (String) -> Unit
) {
    val filterState by vm.filterState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            items.isNotEmpty() && lastVisible >= items.lastIndex - 4
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) vm.loadNextPage()
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { vm.refreshFeed(isPullToRefresh = true) },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(gridColumns.coerceIn(1, 4)),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Search & Filter Bar
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = filterState.query,
                            onValueChange = { vm.updateSearchQuery(it, submit = false) },
                            placeholder = { Text("Search wallpapers, tags, authors...") },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            singleLine = true,
                            shape = CircleShape,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                vm.updateSearchQuery(filterState.query, submit = true)
                            }),
                            modifier = Modifier.weight(1f)
                        )
                        BouncyFilledTonalIconButton(onClick = onOpenFilters) {
                            Icon(Icons.Outlined.FilterList, contentDescription = "Filters ($activeFilterCount)")
                        }
                    }

                    if (searchHistory.isNotEmpty() && filterState.query.isBlank()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            searchHistory.take(6).forEach { prev ->
                                BouncySuggestionChip(
                                    onClick = { vm.updateSearchQuery(prev, submit = true) },
                                    label = { Text(prev) }
                                )
                            }
                        }
                    }

                    // Source provider pills
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        vm.sources.forEach { src ->
                            BouncyFilterChip(
                                selected = filterState.sourceKey == src.key,
                                onClick = { vm.selectSource(src.key) },
                                label = { Text(src.name) }
                            )
                        }
                    }

                    // Category pills
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BUILTIN_WALLPAPER_CATEGORIES.take(10).forEach { cat ->
                            BouncyFilterChip(
                                selected = filterState.category == cat,
                                onClick = { vm.selectCategory(cat) },
                                label = { Text(cat) }
                            )
                        }
                    }
                }
            }

            // Daily Wallpaper Hero Card
            if (dailyWallpaper != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .bounceClickable(pressedScale = BounceDefaults.CardPressedScale) {
                                onOpenDetail(listOf(dailyWallpaper), 0)
                            }
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AsyncImage(
                                model = dailyWallpaper.previewUrl,
                                contentDescription = dailyWallpaper.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(16.dp)
                            ) {
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                                    Text(
                                        text = "Daily Featured · ${dailyWallpaper.sourceName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = dailyWallpaper.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (isLoading && items.isEmpty()) {
                items(6) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.66f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }
            } else if (errorMessage != null && items.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(errorMessage, style = MaterialTheme.typography.bodyMedium)
                        BouncyActionPill(onClick = { vm.refreshFeed(isPullToRefresh = false) }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                }
            } else {
                itemsIndexed(items, key = { idx, item -> "${item.id}#$idx" }) { idx, item ->
                    WallpaperGridCard(
                        item = item,
                        selected = item.id in selectedIds,
                        onClick = {
                            if (selectedIds.isNotEmpty()) {
                                onToggleSelect(item.id)
                            } else {
                                onOpenDetail(items, idx)
                            }
                        },
                        onLongClick = { onToggleSelect(item.id) },
                        onToggleFavorite = { onToggleFavorite(item) }
                    )
                }
            }

            if (isLoadingMore) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WallpaperGridCard(
    item: WallpaperItem,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.66f)
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = item.previewUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f))
                        )
                    )
            )
            BouncyIconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                Icon(
                    imageVector = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (item.isFavorite) MaterialTheme.colorScheme.error else Color.White
                )
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                item.resolution?.let { res ->
                    Text(
                        text = res,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoriesContent(
    selectedCategory: String,
    collections: List<moe.shizuku.manager.wallpaper.model.WallpaperCollection>,
    onSelectCategory: (String) -> Unit,
    onCreateCollection: () -> Unit,
    onDeleteCollection: (Long) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Wallpaper Categories", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BUILTIN_WALLPAPER_CATEGORIES.forEach { cat ->
                    BouncyFilterChip(
                        selected = selectedCategory == cat,
                        onClick = { onSelectCategory(cat) },
                        label = { Text(cat) }
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Custom Collections", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                BouncyAssistChip(
                    onClick = onCreateCollection,
                    label = { Text("New Collection") },
                    leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null) }
                )
            }
        }

        if (collections.isEmpty()) {
            item {
                Text(
                    "Create custom collections to organize your favorite wallpapers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(collections, key = { it.id }) { col ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(col.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${col.itemIds.size} wallpapers",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BouncyIconButton(onClick = { onDeleteCollection(col.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete Collection")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryContent(
    favorites: List<WallpaperItem>,
    downloads: List<WallpaperItem>,
    recentlyViewed: List<WallpaperItem>,
    appliedHistory: List<WallpaperItem>,
    collections: List<moe.shizuku.manager.wallpaper.model.WallpaperCollection>,
    gridColumns: Int,
    selectedIds: Set<String>,
    onOpenDetail: (List<WallpaperItem>, Int) -> Unit,
    onToggleFavorite: (WallpaperItem) -> Unit,
    onToggleSelect: (String) -> Unit,
    onCreateCollection: () -> Unit
) {
    var subTab by remember { mutableStateOf(LibrarySubTab.FAVORITES) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibrarySubTab.entries.forEach { tab ->
                BouncyFilterChip(
                    selected = subTab == tab,
                    onClick = { subTab = tab },
                    label = { Text(tab.label) }
                )
            }
        }

        if (subTab == LibrarySubTab.COLLECTIONS) {
            CategoriesContent(
                selectedCategory = "All",
                collections = collections,
                onSelectCategory = {},
                onCreateCollection = onCreateCollection,
                onDeleteCollection = {}
            )
            return
        }

        val items = when (subTab) {
            LibrarySubTab.FAVORITES -> favorites
            LibrarySubTab.DOWNLOADS -> downloads
            LibrarySubTab.VIEWED -> recentlyViewed
            LibrarySubTab.APPLIED -> appliedHistory
            LibrarySubTab.COLLECTIONS -> emptyList()
        }

        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No wallpapers in ${subTab.label} yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns.coerceIn(1, 4)),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(items, key = { idx, item -> "${item.id}#$idx" }) { idx, item ->
                    WallpaperGridCard(
                        item = item,
                        selected = item.id in selectedIds,
                        onClick = {
                            if (selectedIds.isNotEmpty()) onToggleSelect(item.id)
                            else onOpenDetail(items, idx)
                        },
                        onLongClick = { onToggleSelect(item.id) },
                        onToggleFavorite = { onToggleFavorite(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadsContent(
    queue: List<WallpaperDownloadItem>,
    isLowStorage: Boolean,
    cacheSizeBytes: Long,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onClearCache: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isLowStorage) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Low device storage (< 150 MB free). Consider clearing image cache.",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Storage & Cache", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            String.format("Used: %.1f MB", cacheSizeBytes / (1024f * 1024f)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BouncyAssistChip(
                        onClick = onClearCache,
                        label = { Text("Clear Cache") },
                        leadingIcon = { Icon(Icons.Outlined.CleaningServices, contentDescription = null) }
                    )
                }
            }
        }

        if (queue.isEmpty()) {
            item {
                Text(
                    "No active or recent downloads.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(queue, key = { it.id }) { dl ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dl.wallpaper.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${dl.quality.label} · ${dl.status.name}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row {
                                when (dl.status) {
                                    DownloadStatus.DOWNLOADING -> {
                                        BouncyIconButton(onClick = { onPause(dl.id) }) {
                                            Icon(Icons.Outlined.Pause, contentDescription = "Pause")
                                        }
                                        BouncyIconButton(onClick = { onCancel(dl.id) }) {
                                            Icon(Icons.Outlined.Cancel, contentDescription = "Cancel")
                                        }
                                    }
                                    DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
                                        BouncyIconButton(onClick = { onResume(dl.id) }) {
                                            Icon(Icons.Outlined.PlayArrow, contentDescription = "Resume")
                                        }
                                        BouncyIconButton(onClick = { onRetry(dl.id) }) {
                                            Icon(Icons.Outlined.Refresh, contentDescription = "Retry")
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        }
                        if (dl.status == DownloadStatus.DOWNLOADING || dl.status == DownloadStatus.PAUSED) {
                            LinearWavyProgressIndicator(
                                progress = { dl.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        dl.errorMessage?.let { err ->
                            Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WallpaperSettingsContent(
    vm: WallpaperViewModel,
    cacheSizeBytes: Long
) {
    val settings by vm.settings.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Automatic Wallpaper Management
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Automatic Wallpaper Changer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Switch(
                            checked = settings.autoRotateEnabled,
                            onCheckedChange = { enabled -> vm.updateSettings { it.copy(autoRotateEnabled = enabled) } }
                        )
                    }

                    Text("Interval", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(6 to "6h", 12 to "12h", 24 to "Daily", 168 to "Weekly").forEach { (hrs, label) ->
                            BouncyFilterChip(
                                selected = settings.autoRotateIntervalHours == hrs,
                                onClick = { vm.updateSettings { it.copy(autoRotateIntervalHours = hrs) } },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text("Source", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        vm.sources.take(8).forEach { src ->
                            BouncyFilterChip(
                                selected = settings.autoRotateSourceKey == src.key,
                                onClick = { vm.updateSettings { it.copy(autoRotateSourceKey = src.key) } },
                                label = { Text(src.name) }
                            )
                        }
                    }

                    Text("Target Screen", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WallpaperTargetScreen.entries.forEach { target ->
                            BouncyFilterChip(
                                selected = settings.autoRotateTarget == target,
                                onClick = { vm.updateSettings { it.copy(autoRotateTarget = target) } },
                                label = { Text(target.label) }
                            )
                        }
                    }

                    Text("Fit Mode", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WallpaperFitMode.entries.forEach { mode ->
                            BouncyFilterChip(
                                selected = settings.autoRotateFitMode == mode,
                                onClick = { vm.updateSettings { it.copy(autoRotateFitMode = mode) } },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    SettingToggleRow(
                        title = "Wi-Fi Only Automation",
                        checked = settings.autoRotateWifiOnly,
                        onCheckedChange = { v -> vm.updateSettings { it.copy(autoRotateWifiOnly = v) } }
                    )
                    SettingToggleRow(
                        title = "Battery-Aware (Skip on Low Battery)",
                        checked = settings.autoRotateBatterySafe,
                        onCheckedChange = { v -> vm.updateSettings { it.copy(autoRotateBatterySafe = v) } }
                    )
                    SettingToggleRow(
                        title = "Time-of-Day Aware (Morning / Sunset / Night)",
                        checked = settings.timeOfDayAware,
                        onCheckedChange = { v -> vm.updateSettings { it.copy(timeOfDayAware = v) } }
                    )

                    BouncyActionPill(
                        onClick = { vm.runAutoChangeNow() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Change Wallpaper Now")
                    }
                }
            }
        }

        // Display & Grid Preferences
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Grid & Preferences", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Grid Columns", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 4).forEach { cols ->
                            BouncyFilterChip(
                                selected = settings.gridColumns == cols,
                                onClick = { vm.updateSettings { it.copy(gridColumns = cols) } },
                                label = { Text("$cols Col") }
                            )
                        }
                    }
                    Text("Default Download Quality", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WallpaperQuality.entries.forEach { q ->
                            BouncyFilterChip(
                                selected = settings.defaultQuality == q,
                                onClick = { vm.updateSettings { it.copy(defaultQuality = q) } },
                                label = { Text(q.label) }
                            )
                        }
                    }
                    SettingToggleRow(
                        title = "Data Saver Mode",
                        checked = settings.dataSaver,
                        onCheckedChange = { v -> vm.updateSettings { it.copy(dataSaver = v) } }
                    )
                    SettingToggleRow(
                        title = "Download Notifications",
                        checked = settings.downloadNotifications,
                        onCheckedChange = { v -> vm.updateSettings { it.copy(downloadNotifications = v) } }
                    )
                    SettingToggleRow(
                        title = "Auto-Change Notifications",
                        checked = settings.autoChangeNotifications,
                        onCheckedChange = { v -> vm.updateSettings { it.copy(autoChangeNotifications = v) } }
                    )
                }
            }
        }

        // Privacy & Storage Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BouncyAssistChip(
                    onClick = vm::clearCache,
                    label = { Text(String.format("Clear Cache (%.1f MB)", cacheSizeBytes / (1024f * 1024f))) }
                )
                BouncyAssistChip(
                    onClick = vm::clearHistory,
                    label = { Text("Clear History") }
                )
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
