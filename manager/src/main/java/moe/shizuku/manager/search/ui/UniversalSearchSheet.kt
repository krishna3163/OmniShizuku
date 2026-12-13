package moe.shizuku.manager.search.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.search.model.*
import moe.shizuku.manager.search.indexing.SearchIndexBuilder
import moe.shizuku.manager.module.AdbModule
import moe.shizuku.manager.settings.SettingsSection
import moe.shizuku.manager.ui.Detail
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import kotlinx.coroutines.launch

@Composable
fun UniversalSearchSheet(
    selectedTab: Int,
    modules: List<AdbModule>,
    dolphyEnabled: Boolean,
    searchRepository: moe.shizuku.manager.search.model.SearchEngineRepository,
    onOpenDetail: (Detail) -> Unit,
    onOpenSettingsSection: (SettingsSection) -> Unit,
    onOpenTab: (Int) -> Unit,
    onOpenModuleWebUi: (String) -> Unit,
    onOpenDolphySection: (String) -> Unit,
    onRunShellCommand: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val searchIndex = remember(selectedTab, modules, dolphyEnabled) {
        SearchIndexBuilder.buildIndex(
            context = context,
            modules = modules,
            dolphyEnabled = dolphyEnabled
        )
    }

    var currentEngine by remember { mutableStateOf(searchRepository.currentEngine) }
    val engine = searchRepository.getEngine(currentEngine)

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
            searchIndex.items.filter { it.title.lowercase().contains(q) }
                .take(30)
                .map { SearchResult(it, 1f, emptyList()) }
        }
    }

    fun handleResultClick(result: SearchResult) {
        val item = result.item
        when (item.action) {
            is SearchAction.OpenScreen -> {
                item.screenRoute?.let { route ->
                    when {
                        route.startsWith("labs_") || route == "shizuku_start" || route == "shizuku_stop" -> {
                            Detail.entries.firstOrNull { it.name == route.removePrefix("labs_") }?.let { onOpenDetail(it) }
                        }
                        route.startsWith("settings_") -> {
                            SettingsSection.entries.firstOrNull { it.name.lowercase() == route.removePrefix("settings_") }?.let { onOpenSettingsSection(it) }
                        }
                        route == "module_webui" -> item.settingsKey?.let { onOpenModuleWebUi(it) }
                        else -> Detail.entries.firstOrNull { it.name == route }?.let { onOpenDetail(it) } ?: onOpenTab(0)
                    }
                }
                onDismiss()
            }
            is SearchAction.ToggleSetting -> {
                // TODO: Implement settings toggle via Shizuku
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header with engine selector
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
                
                // Engine selector dropdown
                EngineSelectorMenu(
                    currentEngine = currentEngine,
                    repository = searchRepository,
                    onEngineSelected = { type ->
                        scope.launch {
                            searchRepository.setCurrentEngine(type)
                            currentEngine = type
                        }
                    }
                )
            }
            
            // Search input
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search everywhere... (try: 'hide upgrade button', 'enable dark mode')") },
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
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Search
                )
            )
            
            // Engine status / AI download prompt
            var dismissAiPrompt by remember { mutableStateOf(false) }
            val aiEngine = engine as? AiSearchEngine
            if (aiEngine != null) {
                val status = aiEngine.downloadStatus.value
                if (status == DownloadStatus.NOT_DOWNLOADED && !dismissAiPrompt) {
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
                                    onClick = { dismissAiPrompt = true },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = "~200 MB · Downloads once and runs on your phone so what you type never leaves it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        onOpenSettingsSection(SettingsSection.SEARCH)
                                        onDismiss()
                                    }
                                ) {
                                    Text("Download in Settings")
                                }
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            searchRepository.setCurrentEngine(SearchEngineType.KEYWORD)
                                            currentEngine = SearchEngineType.KEYWORD
                                        }
                                    }
                                ) {
                                    Text("Use Word Search")
                                }
                            }
                        }
                    }
                } else {
                    EngineStatusIndicator(aiEngine)
                }
            }
            
            // Results
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredResults) { result ->
                    SearchResultItem(
                        result = result,
                        onClick = { handleResultClick(result) }
                    )
                }
            }
            
            // Help text
            if (query.isEmpty()) {
                Text(
                    text = "Try natural language: \"hide upgrade button\", \"enable dark mode\", \"spam bluetooth\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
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
    repository: moe.shizuku.manager.search.model.SearchEngineRepository,
    onEngineSelected: (SearchEngineType) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val engineInfos = repository.engineInfos
    val info = engineInfos[currentEngine]!!

    Box {
        TextButton(onClick = { expanded = true }) {
            Text(
                text = "${currentEngine.displayName} ${if (info.downloadStatus == DownloadStatus.DOWNLOADED) "✓" else if (info.downloadStatus == DownloadStatus.DOWNLOADING) "⬇" else "○"}",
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
                val typeInfo = engineInfos[type]
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(type.displayName, fontWeight = if (type == currentEngine) FontWeight.Bold else FontWeight.Normal)
                            if (typeInfo != null && type != SearchEngineType.KEYWORD) {
                                Text(
                                    text = if (typeInfo.downloadStatus == DownloadStatus.DOWNLOADED) "Ready on device" else "~200 MB · On-device",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    onClick = {
                        onEngineSelected(type)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun EngineStatusIndicator(engine: AiSearchEngine) {
    val status = engine.downloadStatus.value
    val progress = engine.downloadProgress.collectAsState(initial = 0f).value
    
    if (status == DownloadStatus.DOWNLOADING) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(16.dp))
            Text("Downloading model... ${(progress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
        }
    } else if (status == DownloadStatus.FAILED) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Error, contentDescription = null, tint = Color.Red, modifier = Modifier.size(16.dp))
            Text("Model download failed. Tap to retry.", style = MaterialTheme.typography.bodySmall, color = Color.Red)
        }
    } else if (status == DownloadStatus.NOT_DOWNLOADED) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
            Text("Model not downloaded. Go to Settings > Search to download.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun SearchResultItem(
    result: SearchResult,
    onClick: () -> Unit
) {
    val item = result.item
    val categoryColor = when (item.category) {
        SearchCategory.LABS -> MaterialTheme.colorScheme.primary
        SearchCategory.SETTINGS -> MaterialTheme.colorScheme.tertiary
        SearchCategory.MODULES -> MaterialTheme.colorScheme.secondary
        SearchCategory.DOLPHY -> MaterialTheme.colorScheme.error
        SearchCategory.CONSOLE -> MaterialTheme.colorScheme.outline
        SearchCategory.HOME -> MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(item.icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = categoryColor)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = item.category.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = categoryColor
                    )
                }
                if (item.description.isNotBlank()) {
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
                if (result.matchedFields.isNotEmpty()) {
                    Text(
                        text = "Matched: ${result.matchedFields.take(3).joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}