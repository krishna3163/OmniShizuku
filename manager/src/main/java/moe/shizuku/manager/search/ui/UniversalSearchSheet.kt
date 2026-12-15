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
import androidx.compose.ui.unit.sp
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
    var currentEngine by remember { mutableStateOf(searchRepository.currentEngine) }
    val engine = searchRepository.getEngine(currentEngine)

    val hasAnyAiDownloaded = remember(infosMap) {
        infosMap[SearchEngineType.GEMINI_NANO]?.downloadStatus == DownloadStatus.DOWNLOADED ||
            infosMap[SearchEngineType.GEMMA_EMBEDDINGS]?.downloadStatus == DownloadStatus.DOWNLOADED
    }
    var dismissAiPrompt by remember { mutableStateOf(searchRepository.isAiPromptDismissed()) }

    val filteredResults by produceState<List<SearchResult>>(
        initialValue = emptyList(),
        key1 = query,
        key2 = searchIndex,
        key3 = currentEngine
    ) {
        val q = query.trim().lowercase()
        value = if (q.isEmpty()) {
            searchIndex.items.take(20).map { SearchResult(it, 1f, emptyList()) }
        } else if (engine != null) {
            engine.search(q, searchIndex.items, 30)
        } else {
            KeywordSearchEngine().search(q, searchIndex.items, 30)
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
                            currentEngine = selected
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

            val selectedInfo = infosMap[currentEngine]
            val showDownloadCard = !dismissAiPrompt && (
                (currentEngine == SearchEngineType.KEYWORD && !hasAnyAiDownloaded) ||
                    (selectedInfo != null && selectedInfo.downloadStatus == DownloadStatus.NOT_DOWNLOADED)
                )

            if (showDownloadCard) {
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
                                text = "Download AI search?",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(
                                onClick = {
                                    dismissAiPrompt = true
                                    searchRepository.setAiPromptDismissed(true)
                                },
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
                            text = "~200 MB class · Choose Gemini Nano, Gemma Embeddings, or keep Non-AI Search. Runs on your phone so what you type never leaves it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    onOpenSettingsSection(SettingsSection.SEARCH)
                                    onDismiss()
                                }
                            ) {
                                Text("Setup AI Search")
                            }
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        searchRepository.setCurrentEngine(SearchEngineType.KEYWORD)
                                        currentEngine = SearchEngineType.KEYWORD
                                        dismissAiPrompt = true
                                        searchRepository.setAiPromptDismissed(true)
                                    }
                                }
                            ) {
                                Text("Keep Word Search")
                            }
                        }
                    }
                }
            } else if (engine != null && currentEngine != SearchEngineType.KEYWORD) {
                EngineStatusIndicator(engine)
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(filteredResults, key = { idx, res -> "${res.item.id}#$idx" }) { _, result ->
                    SearchResultItem(
                        result = result,
                        onClick = { handleResultClick(result) }
                    )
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
                val statusText = when {
                    type == SearchEngineType.KEYWORD -> "Ready"
                    typeInfo?.isAvailable != true -> "Android ${type.minApiLevel}+"
                    typeInfo.downloadStatus == DownloadStatus.DOWNLOADED -> "Downloaded"
                    typeInfo.downloadStatus == DownloadStatus.DOWNLOADING -> "Downloading..."
                    else -> "Download ~${type.estimatedSizeMb}MB"
                }

                DropdownMenuItem(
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
}

@Composable
fun EngineStatusIndicator(engine: AiSearchEngine) {
    val status by engine.downloadStatus.collectAsState()
    val progress by engine.downloadProgress.collectAsState(initial = 0f)

    if (status == DownloadStatus.DOWNLOADING) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Preparing ${engine.engineType.displayName}... ${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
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
