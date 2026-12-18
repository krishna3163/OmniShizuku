@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package moe.shizuku.manager.home

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.feature.registry.FeatureRegistry
import moe.shizuku.manager.module.AdbModule
import moe.shizuku.manager.settings.SettingsSection
import moe.shizuku.manager.ui.Detail

data class SearchDestination(
    val key: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val icon: ImageVector,
    val onSelect: () -> Unit
)

/**
 * Context-aware search sheet triggered by the dedicated circular Search button next to
 * the floating pill navigation bar. Adapts its primary results to the active tab:
 * Home (universal), ADB Modules, Labs, Console, or Settings.
 */
@Composable
fun ContextSearchSheet(
    selectedTab: Int,
    modules: List<AdbModule>,
    onOpenDetail: (Detail) -> Unit,
    onOpenSettingsSection: (SettingsSection) -> Unit,
    onOpenTab: (Int) -> Unit,
    onOpenModuleWebUi: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }

    val tabTitle = when (selectedTab) {
        0 -> "Universal Search"
        1 -> "Search ADB Modules"
        2 -> "Search Labs Tools"
        3 -> "Search Console & Commands"
        4 -> "Search Settings"
        else -> "Search"
    }

    val allItems = remember(selectedTab, modules) {
        buildList {
            if (selectedTab == 1 || selectedTab == 0) {
                modules.forEach { mod ->
                    add(
                        SearchDestination(
                            key = "adb:${mod.id}",
                            title = mod.name,
                            subtitle = listOfNotNull(mod.version, mod.author).joinToString(" • "),
                            category = "ADB Module",
                            icon = Icons.Rounded.Extension,
                            onSelect = {
                                onOpenTab(1)
                                if (mod.hasWebUi) onOpenModuleWebUi(mod.id)
                                onDismiss()
                            }
                        )
                    )
                }
            }
            if (selectedTab == 2 || selectedTab == 0) {
                FeatureRegistry.all.forEach { entry ->
                    add(
                        SearchDestination(
                            key = "labs:${entry.category.name}:${entry.title}:${entry.detail}",
                            title = entry.title,
                            subtitle = entry.searchKeywords.take(4).joinToString(", "),
                            category = "Labs • ${entry.category.name}",
                            icon = Icons.Rounded.Science,
                            onSelect = {
                                onOpenDetail(entry.detail)
                                onDismiss()
                            }
                        )
                    )
                }
            }
            if (selectedTab == 3 || selectedTab == 0) {
                val quickCmds = listOf(
                    "pm list packages -3" to "List third-party installed packages",
                    "dumpsys battery" to "Inspect battery & charging state",
                    "dumpsys deviceidle whitelist" to "Show Doze whitelist packages",
                    "settings list global" to "List global Android settings",
                    "wm density" to "Check or override screen DPI"
                )
                quickCmds.forEach { (cmd, desc) ->
                    add(
                        SearchDestination(
                            key = "cmd:$cmd",
                            title = cmd,
                            subtitle = desc,
                            category = "Console Snippet",
                            icon = Icons.Rounded.Terminal,
                            onSelect = {
                                onOpenTab(3)
                                onDismiss()
                            }
                        )
                    )
                }
            }
            if (selectedTab == 4 || selectedTab == 0) {
                SettingsSection.entries.forEach { section ->
                    add(
                        SearchDestination(
                            key = "settings:${section.name}",
                            title = section.name.replace("_", " ").lowercase()
                                .replaceFirstChar { it.uppercase() },
                            subtitle = "Jump to ${section.name.lowercase()} settings",
                            category = "Settings",
                            icon = Icons.Rounded.Settings,
                            onSelect = {
                                onOpenSettingsSection(section)
                                onDismiss()
                            }
                        )
                    )
                }
            }
        }
    }

    val filtered = remember(query, allItems) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) allItems.take(25)
        else allItems.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.category.lowercase().contains(q)
        }.take(30)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = tabTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Type to filter...") },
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
                modifier = Modifier.fillMaxWidth()
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { item -> item.key }) { item ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = item.onSelect)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(item.icon, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (item.subtitle.isNotBlank()) {
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                            Text(
                                text = item.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
