// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.store

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.module.StoreChannel
import moe.shizuku.manager.module.StoreInstallHistorySheet
import moe.shizuku.manager.module.StoreSortOption
import moe.shizuku.manager.module.UnifiedStoreControlsHeader
import moe.shizuku.manager.module.UnifiedStoreDetailSheet
import moe.shizuku.manager.module.UnifiedStoreItem
import moe.shizuku.manager.module.UnifiedStoreItemCard

/**
 * In-app one-click Dolphy Plugin Store backed by `krishna3163/Dolphy-app-Plugins`.
 * Reuses the exact same unified store UI components as AxManager Store and ADB/Magisk Store.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DolphyPluginStoreScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember(context) { DolphyStoreEngine(context) }
    val state by engine.state.collectAsState()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var selectedChannelName by rememberSaveable { mutableStateOf(StoreChannel.ALL.name) }
    var sortOptionName by rememberSaveable { mutableStateOf(StoreSortOption.POPULAR.name) }
    var selectedPlugin by remember { mutableStateOf<DolphyStorePluginEntry?>(null) }
    var showHistory by remember { mutableStateOf(false) }

    val selectedChannel = remember(selectedChannelName) {
        StoreChannel.entries.firstOrNull { it.name == selectedChannelName } ?: StoreChannel.ALL
    }
    val sortOption = remember(sortOptionName) {
        StoreSortOption.entries.firstOrNull { it.name == sortOptionName } ?: StoreSortOption.POPULAR
    }

    LaunchedEffect(Unit) {
        engine.refreshCatalog(forceNetwork = false)
    }

    val categories = remember(state.plugins) {
        listOf("All") + state.plugins.map { it.category }.distinct().sorted()
    }

    val storePairs = remember(state.plugins, state.installed, searchQuery, selectedCategory, selectedChannel, sortOption) {
        val query = searchQuery.trim()
        val mapped = state.plugins.map { entry ->
            val inst = state.installed[entry.id]
            val hasUpdate = inst != null && inst.version != entry.version
            entry to UnifiedStoreItem(
                id = entry.id,
                title = entry.name,
                developer = entry.author,
                summary = entry.description,
                category = entry.category,
                version = entry.version,
                sizeLabel = DolphyStoreParser.formatBytes(entry.sizeBytes),
                updatedAt = entry.updatedAt,
                compatibility = "Dolphy Plugin",
                projectUrl = entry.projectUrl,
                downloadUrl = entry.downloadUrl,
                channel = entry.channel,
                installed = inst != null,
                installedVersion = inst?.version,
                hasUpdate = hasUpdate,
            )
        }
        val filtered = mapped.filter { (entry, item) ->
            val catOk = selectedCategory == "All" || entry.category.equals(selectedCategory, ignoreCase = true)
            val chanOk = selectedChannel == StoreChannel.ALL || entry.channel == selectedChannel
            val queryOk = query.isEmpty() ||
                item.title.contains(query, ignoreCase = true) ||
                item.developer.contains(query, ignoreCase = true) ||
                item.summary.contains(query, ignoreCase = true) ||
                item.category.contains(query, ignoreCase = true)
            catOk && chanOk && queryOk
        }
        when (sortOption) {
            StoreSortOption.NAME -> filtered.sortedBy { it.second.title.lowercase() }
            StoreSortOption.RECENT -> filtered.sortedByDescending { it.second.updatedAt.orEmpty() }
            StoreSortOption.INSTALLED -> filtered.sortedByDescending { it.second.installed }
            StoreSortOption.POPULAR -> filtered
        }
    }

    val updatableCount = remember(storePairs) { storePairs.count { it.second.hasUpdate } }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Dolphy Plugin Store",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = DolphyStoreParser.REPO_SLUG,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "controls") {
                UnifiedStoreControlsHeader(
                    storeTitle = "Dolphy Plugins",
                    subtitle = "${state.plugins.size} available · ${state.installed.size} installed",
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    categories = categories,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { selectedCategory = it },
                    selectedChannel = selectedChannel,
                    onSelectChannel = { selectedChannelName = it.name },
                    sortOption = sortOption,
                    onSelectSort = { sortOptionName = it.name },
                    updatableCount = updatableCount,
                    checkingUpdates = state.isLoading,
                    onCheckUpdates = { scope.launch { engine.refreshCatalog(forceNetwork = true) } },
                    onUpdateAll = if (updatableCount > 0) {
                        {
                            scope.launch {
                                storePairs.filter { it.second.hasUpdate }.forEach { (entry, _) ->
                                    engine.installOrUpdate(entry)
                                }
                            }
                        }
                    } else null,
                    onShowHistory = { showHistory = true },
                )
            }

            if (state.isLoading) {
                item(key = "loading") {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    )
                }
            }

            state.bannerMessage?.let { msg ->
                item(key = "banner") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }

            if (!state.isLoading && storePairs.isEmpty()) {
                item(key = "empty") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Text(
                            text = "No matching Dolphy plugins found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
            } else {
                items(items = storePairs, key = { it.second.id }) { (entry, item) ->
                    UnifiedStoreItemCard(
                        item = item,
                        progress = state.progressById[entry.id],
                        statusMessage = state.statusById[entry.id],
                        errorMessage = state.errorById[entry.id],
                        onOpenDetails = { selectedPlugin = entry },
                        onInstallOrUpdate = {
                            scope.launch {
                                val ok = engine.installOrUpdate(entry)
                                Toast.makeText(
                                    context,
                                    if (ok) "Installed ${entry.name}" else "Failed to install ${entry.name}",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        onUninstall = if (item.installed) {
                            { scope.launch { engine.uninstall(entry.id) } }
                        } else null,
                        onRetry = {
                            scope.launch { engine.installOrUpdate(entry) }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }

    val activeEntry = selectedPlugin
    if (activeEntry != null) {
        val activeItem = storePairs.firstOrNull { it.first.id == activeEntry.id }?.second
        if (activeItem != null) {
            UnifiedStoreDetailSheet(
                item = activeItem,
                onDismiss = { selectedPlugin = null },
                onInstallOrUpdate = {
                    scope.launch { engine.installOrUpdate(activeEntry) }
                },
                onReinstall = {
                    scope.launch { engine.installOrUpdate(activeEntry) }
                },
                onUninstallConfirmed = {
                    scope.launch {
                        engine.uninstall(activeEntry.id)
                        selectedPlugin = null
                    }
                },
                onOpenExternal = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(activeEntry.projectUrl))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
        }
    }

    if (showHistory) {
        StoreInstallHistorySheet(onDismiss = { showHistory = false })
    }
}
