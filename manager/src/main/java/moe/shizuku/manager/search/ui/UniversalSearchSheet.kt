package moe.shizuku.manager.search.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.module.AdbModule
import moe.shizuku.manager.search.indexing.SearchIndexBuilder
import moe.shizuku.manager.search.model.*
import moe.shizuku.manager.settings.SettingsSection
import moe.shizuku.manager.ui.Detail

@Composable
fun UniversalSearchSheet(
    selectedTab: Int,
    modules: List<AdbModule>,
    dolphyEnabled: Boolean,
    searchRepository: SearchEngineRepository,
    onOpenDetail: (Detail) -> Unit,
    onOpenSettingsSection: (SettingsSection) -> Unit,
    onOpenTab: (Int) -> Unit,
    onOpenModuleWebUi: (String) -> Unit,
    onOpenDolphySection: (String) -> Unit,
    onRunShellCommand: (String) -> Unit,
    onToggleSetting: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val searchIndex = remember(selectedTab, modules, dolphyEnabled) {
        SearchIndexBuilder.buildIndex(
            context = context,
            modules = modules,
            dolphyEnabled = dolphyEnabled,
            selectedTab = selectedTab
        )
    }

    val infosMap by searchRepository.engineInfosFlow.collectAsState()
    val currentEngine by searchRepository.currentEngineFlow.collectAsState()
    var dismissAiPrompt by remember { mutableStateOf(searchRepository.isAiPromptDismissed()) }

    val preferredAiEngine = remember(currentEngine, infosMap) {
        when {
            currentEngine != SearchEngineType.KEYWORD && infosMap[currentEngine]?.isAvailable == true ->
                currentEngine
            infosMap[SearchEngineType.GEMINI_NANO]?.downloadStatus == DownloadStatus.DOWNLOADED ->
                SearchEngineType.GEMINI_NANO
            infosMap[SearchEngineType.GEMMA_EMBEDDINGS]?.downloadStatus == DownloadStatus.DOWNLOADED ->
                SearchEngineType.GEMMA_EMBEDDINGS
            infosMap[SearchEngineType.GEMINI_NANO]?.isAvailable == true ->
                SearchEngineType.GEMINI_NANO
            infosMap[SearchEngineType.GEMMA_EMBEDDINGS]?.isAvailable == true ->
                SearchEngineType.GEMMA_EMBEDDINGS
            else -> null
        }
    }
    val preferredAiInfo = preferredAiEngine?.let { infosMap[it] }
    val preferredAiStatus = preferredAiInfo?.downloadStatus ?: DownloadStatus.NOT_DOWNLOADED

    // If an AI engine is selected but not yet installed on this device, install it automatically.
    LaunchedEffect(currentEngine, infosMap[currentEngine]?.downloadStatus) {
        if (currentEngine != SearchEngineType.KEYWORD) {
            val info = infosMap[currentEngine]
            if (info?.isAvailable == true && info.downloadStatus == DownloadStatus.NOT_DOWNLOADED) {
                searchRepository.ensureEngineReady(currentEngine)
            }
        }
    }

    var aiResults by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var keywordResults by remember { mutableStateOf<List<SearchResult>>(emptyList()) }

    LaunchedEffect(query, searchIndex, preferredAiEngine, preferredAiStatus) {
        val q = query.trim()
        if (q.isEmpty()) {
            aiResults = emptyList()
            keywordResults = searchIndex.items.take(20).map { SearchResult(it, 1f, emptyList()) }
        } else {
            val aiEngine = preferredAiEngine?.let { searchRepository.getEngine(it) }
            aiResults = if (aiEngine != null && preferredAiStatus == DownloadStatus.DOWNLOADED) {
                aiEngine.search(q, searchIndex.items, 8)
            } else {
                emptyList()
            }
            keywordResults = KeywordSearchEngine().search(q, searchIndex.items, 30)
        }
    }

    val standardResults = remember(aiResults, keywordResults) {
        if (aiResults.isEmpty()) {
            keywordResults
        } else {
            val aiIds = aiResults.mapTo(HashSet(aiResults.size)) { it.item.id }
            keywordResults.filterNot { it.item.id in aiIds }
        }
    }

    fun handleResultClick(result: SearchResult) {
        val item = result.item
        when (val action = item.action) {
            is SearchAction.OpenScreen -> {
                item.screenRoute?.let { route ->
                    when {
                        route.startsWith("labs_") -> {
                            Detail.entries.firstOrNull { it.name == route.removePrefix("labs_") }
                                ?.let { onOpenDetail(it) }
                        }
                        route.startsWith("settings_") -> {
                            SettingsSection.entries.firstOrNull {
                                it.name.equals(route.removePrefix("settings_"), ignoreCase = true)
                            }?.let { onOpenSettingsSection(it) }
                        }
                        route == "module_webui" -> item.settingsKey?.let { onOpenModuleWebUi(it) }
                        else -> Detail.entries.firstOrNull { it.name == route }?.let { onOpenDetail(it) }
                            ?: onOpenTab(0)
                    }
                }
                onDismiss()
            }
            is SearchAction.OpenTab -> {
                onOpenTab(action.tabIndex)
                onDismiss()
            }
            is SearchAction.ToggleSetting -> {
                onToggleSetting(action.key)
                onDismiss()
            }
            is SearchAction.RunCommand -> {
                item.shellCommand?.let { onRunShellCommand(it) }
                onDismiss()
            }
            is SearchAction.OpenDolphySection -> {
                item.dolphySection?.let { onOpenDolphySection(it) }
                onDismiss()
            }
        }
    }

    var showOmniAiDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = getTabTitle(selectedTab),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                EngineSelectorMenu(
                    currentEngine = currentEngine,
                    repository = searchRepository,
                    infosMap = infosMap,
                    onEngineSelected = { selected ->
                        scope.launch {
                            searchRepository.setCurrentEngine(selected)
                            if (selected != SearchEngineType.KEYWORD) {
                                dismissAiPrompt = false
                                searchRepository.setAiPromptDismissed(false)
                                searchRepository.ensureEngineReady(selected)
                            }
                        }
                    }
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Describe what you want, e.g. \"hide the upgrade button\"") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
            )

            androidx.compose.material3.OutlinedButton(
                onClick = { showOmniAiDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (query.isNotBlank()) "Ask OmniShizuku AI: \"${query.trim()}\""
                    else "Ask OmniShizuku AI (Online Assistant)"
                )
            }

            val trimmedQuery = query.trim()

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (preferredAiEngine != null) {
                    when {
                        preferredAiStatus == DownloadStatus.DOWNLOADING -> {
                            item(key = "ai_downloading") {
                                AiInstallingCard(
                                    engineType = preferredAiEngine,
                                    progress = preferredAiInfo?.downloadProgress ?: 0f,
                                    onCancel = { searchRepository.cancelDownload(preferredAiEngine) }
                                )
                            }
                        }
                        preferredAiStatus != DownloadStatus.DOWNLOADED &&
                            (!dismissAiPrompt || currentEngine != SearchEngineType.KEYWORD) -> {
                            item(key = "ai_install_prompt") {
                                AiInstallCard(
                                    engineType = preferredAiEngine,
                                    failed = preferredAiStatus == DownloadStatus.FAILED,
                                    onInstallClick = {
                                        scope.launch {
                                            dismissAiPrompt = false
                                            searchRepository.setAiPromptDismissed(false)
                                            searchRepository.setCurrentEngine(preferredAiEngine)
                                            searchRepository.ensureEngineReady(preferredAiEngine)
                                        }
                                    },
                                    onDismissClick = {
                                        scope.launch {
                                            searchRepository.setCurrentEngine(SearchEngineType.KEYWORD)
                                            dismissAiPrompt = true
                                            searchRepository.setAiPromptDismissed(true)
                                        }
                                    }
                                )
                            }
                        }
                        preferredAiStatus == DownloadStatus.DOWNLOADED -> {
                            item(key = "ai_header") {
                                SearchSectionHeader(
                                    icon = Icons.Rounded.AutoAwesome,
                                    title = if (trimmedQuery.isEmpty()) {
                                        "AI Search Ready · ${preferredAiEngine.displayName}"
                                    } else {
                                        "AI Search · ${preferredAiEngine.displayName}"
                                    },
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (trimmedQuery.isNotEmpty()) {
                                if (aiResults.isNotEmpty()) {
                                    itemsIndexed(
                                        items = aiResults,
                                        key = { idx, res -> "ai:${res.item.id}#$idx" }
                                    ) { _, result ->
                                        SearchResultItem(
                                            result = result,
                                            onClick = { handleResultClick(result) }
                                        )
                                    }
                                } else {
                                    item(key = "ai_empty") {
                                        Text(
                                            text = "No AI semantic matches for \"$trimmedQuery\"",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (standardResults.isNotEmpty()) {
                    item(key = "standard_header") {
                        SearchSectionHeader(
                            icon = Icons.Rounded.Search,
                            title = if (trimmedQuery.isEmpty()) "Quick Access" else "Search Results",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = if (preferredAiEngine != null) 4.dp else 0.dp)
                        )
                    }
                    itemsIndexed(
                        items = standardResults,
                        key = { idx, res -> "std:${res.item.id}#$idx" }
                    ) { _, result ->
                        SearchResultItem(
                            result = result,
                            onClick = { handleResultClick(result) }
                        )
                    }
                } else if (trimmedQuery.isNotEmpty() && aiResults.isEmpty()) {
                    item(key = "no_results") {
                        Text(
                            text = "No results found for \"$trimmedQuery\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }

            if (query.isEmpty()) {
                Text(
                    text = "Try: \"hide the upgrade button\", \"show plugin\", \"enable dark mode\", \"ir remote\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
            }
        }
    }

    if (showOmniAiDialog) {
        moe.shizuku.manager.ui.screen.OmniAiAssistantDialog(
            initialQuery = query.trim(),
            onDismiss = { showOmniAiDialog = false }
        )
    }
}

@Composable
private fun SearchSectionHeader(
    icon: ImageVector,
    title: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = tint
        )
    }
}

@Composable
private fun AiInstallCard(
    engineType: SearchEngineType,
    failed: Boolean,
    onInstallClick: () -> Unit,
    onDismissClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (failed) "Retry ${engineType.displayName} setup?" else "AI Search (${engineType.displayName})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(
                    onClick = onDismissClick,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = "Model is not installed on this device yet (~${engineType.estimatedSizeMb} MB class). Install once locally so AI search works offline at the top of Universal Search.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(onClick = onInstallClick) {
                    Text(if (failed) "Retry Install" else "Install & Enable")
                }
                TextButton(onClick = onDismissClick) {
                    Text("Keep Word Search")
                }
            }
        }
    }

    if (showOmniAiDialog) {
        moe.shizuku.manager.ui.screen.OmniAiAssistantDialog(
            initialQuery = query.trim(),
            onDismiss = { showOmniAiDialog = false }
        )
    }
}

@Composable
private fun AiInstallingCard(
    engineType: SearchEngineType,
    progress: Float,
    onCancel: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Installing ${engineType.displayName}... ${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = onCancel) {
                    Text("Cancel")
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showOmniAiDialog) {
        moe.shizuku.manager.ui.screen.OmniAiAssistantDialog(
            initialQuery = query.trim(),
            onDismiss = { showOmniAiDialog = false }
        )
    }
}

private fun getTabTitle(selectedTab: Int): String = when (selectedTab) {
    0 -> "Universal Search"
    1 -> "Search ADB Modules"
    2 -> "Search Labs Tools"
    3 -> "Search Console & Commands"
    4 -> "Search Settings"
    else -> "Search"
}

@Composable
fun EngineSelectorMenu(
    currentEngine: SearchEngineType,
    repository: SearchEngineRepository,
    infosMap: Map<SearchEngineType, SearchEngineInfo> = repository.engineInfos,
    onEngineSelected: (SearchEngineType) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val info = infosMap[currentEngine] ?: repository.engineInfos[currentEngine]

    Box {
        TextButton(onClick = { expanded = true }) {
            val glyph = when (info?.downloadStatus) {
                DownloadStatus.DOWNLOADED -> "✓"
                DownloadStatus.DOWNLOADING -> "⬇"
                else -> "○"
            }
            Text(
                text = "${currentEngine.displayName} $glyph",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = "Select search engine",
                modifier = Modifier.size(18.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            SearchEngineType.entries.forEach { type ->
                val typeInfo = infosMap[type] ?: repository.engineInfos[type]
                val isAvailable = type == SearchEngineType.KEYWORD || typeInfo?.isAvailable == true
                val statusText = when {
                    type == SearchEngineType.KEYWORD -> "Ready"
                    !isAvailable -> "Android ${type.minApiLevel}+"
                    typeInfo?.downloadStatus == DownloadStatus.DOWNLOADED -> "Installed"
                    typeInfo?.downloadStatus == DownloadStatus.DOWNLOADING -> "Installing..."
                    else -> "Install ~${type.estimatedSizeMb}MB"
                }

                DropdownMenuItem(
                    enabled = isAvailable,
                    text = {
                        Column {
                            Text(
                                text = type.displayName,
                                fontWeight = if (type == currentEngine) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                text = "${type.description} • $statusText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onEngineSelected(type)
                    },
                    leadingIcon = {
                        if (type == currentEngine) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                )
            }
        }
    }

    if (showOmniAiDialog) {
        moe.shizuku.manager.ui.screen.OmniAiAssistantDialog(
            initialQuery = query.trim(),
            onDismiss = { showOmniAiDialog = false }
        )
    }
}

@Composable
fun SearchResultItem(
    result: SearchResult,
    onClick: () -> Unit
) {
    val item = result.item
    val categoryColor = getCategoryColor(item.category)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = categoryColor,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            CategoryChip(item.category, categoryColor)
        }
    }

    if (showOmniAiDialog) {
        moe.shizuku.manager.ui.screen.OmniAiAssistantDialog(
            initialQuery = query.trim(),
            onDismiss = { showOmniAiDialog = false }
        )
    }
}

@Composable
private fun getCategoryColor(category: SearchCategory): Color {
    return when (category) {
        SearchCategory.LABS -> MaterialTheme.colorScheme.primary
        SearchCategory.SETTINGS -> MaterialTheme.colorScheme.secondary
        SearchCategory.MODULES -> MaterialTheme.colorScheme.tertiary
        SearchCategory.DOLPHY -> MaterialTheme.colorScheme.error
        SearchCategory.CONSOLE -> Color(0xFF00BCD4)
        SearchCategory.HOME -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
private fun CategoryChip(category: SearchCategory, color: Color) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = category.name.lowercase().replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
