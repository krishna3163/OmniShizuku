package moe.shizuku.manager.ui.screen

import android.widget.Toast
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.feature.custom.CustomLabAction
import moe.shizuku.manager.feature.custom.CustomLabEntry
import moe.shizuku.manager.feature.custom.CustomLabStore
import moe.shizuku.manager.feature.plugin.BuiltInPluginCatalog
import moe.shizuku.manager.feature.plugin.LabPlugin
import moe.shizuku.manager.feature.plugin.LabPluginDefinition
import moe.shizuku.manager.feature.plugin.LabPluginManager
import moe.shizuku.manager.feature.plugin.LabPluginStore
import moe.shizuku.manager.feature.plugin.PluginKind
import moe.shizuku.manager.feature.plugin.PluginSettingsStore
import moe.shizuku.manager.feature.plugin.PluginUpdateStore
import moe.shizuku.manager.feature.plugin.PluginRatingStore
import moe.shizuku.manager.feature.plugin.PluginUsageStore
import moe.shizuku.manager.feature.plugin.PluginBackupStore
import moe.shizuku.manager.ui.Detail
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.components.actions.OmniTonalButton

private enum class AddPluginMode(val label: String) {
    APK("Plugin APK"),
    ADB_MODULE("ADB Module"),
    SHORTCUT("Quick Shortcut"),
}

private enum class FilterCategory(val label: String) {
    ALL("All Categories"),
    ADB_MODULES("ADB Modules"),
    PLUGIN_APK("Plugin APKs"),
    SHORTCUTS("Shortcuts"),
}

private enum class FilterInstalled(val label: String) {
    ALL("All"),
    INSTALLED("Installed"),
    NOT_INSTALLED("Not Installed"),
}

private enum class FilterType(val label: String) {
    ALL("All Types"),
    CURATED("Curated"),
    CUSTOM("Custom"),
    MANIFEST("Manifest"),
}

private enum class PluginSortOption(val label: String) {
    NAME("Name"),
    STARS("My Stars"),
    RECENT("Recent"),
}

/**
 * Unified Labs Plugin Hub: install/launch/uninstall external plugin APKs & ADB module ZIPs,
 * add custom plugins or shortcuts, and toggle built-in Labs features on or off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabsPluginHubDialog(
    plugins: List<LabPlugin>,
    customShortcuts: List<CustomLabEntry>,
    builtInItems: List<Pair<Detail, String>>,
    disabledBuiltIns: Set<Detail>,
    hiddenCuratedCount: Int,
    busyPluginId: String?,
    statusMessage: String?,
    onDismiss: () -> Unit,
    onInstallPlugin: (LabPlugin) -> Unit,
    onLaunchPlugin: (LabPlugin) -> Unit,
    onUninstallPlugin: (LabPlugin) -> Unit,
    onRemovePluginEntry: (LabPlugin) -> Unit,
    onInstallLocalZip: (Uri) -> Unit,
    onOpenStore: () -> Unit,
    onAddPluginDefinition: (LabPluginDefinition) -> Unit,
    onRestoreCurated: () -> Unit,
    onAddShortcut: (CustomLabEntry) -> Unit,
    onDeleteShortcut: (CustomLabEntry) -> Unit,
    onToggleBuiltIn: (Detail, Boolean) -> Unit,
    onRestoreAllBuiltIns: () -> Unit,
    onCheckUpdates: () -> Unit,
    onBackupPlugins: (Uri) -> Unit,
    onRestorePlugins: (Uri) -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Plugins", "Add Plugin", "Built-in (${builtInItems.size - disabledBuiltIns.size}/${builtInItems.size})")

    val context = LocalContext.current
    val zipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onInstallLocalZip(uri)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassPillSurface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 560.dp)
                .heightIn(max = 680.dp)
                .padding(vertical = 12.dp),
            shape = RoundedCornerShape(28.dp),
            containerColor = GlassPillDefaults.containerColor(alpha = 0.88f),
            borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.56f),
            borderWidth = 1.dp,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                // Header with close button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 10.dp, top = 14.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Extension,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Labs Plugin Hub",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${plugins.size} plugins · ${builtInItems.size - disabledBuiltIns.size}/${builtInItems.size} built-ins active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.labs_custom_close))
                    }
                }

                // Pill segmented tab selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tabs.forEachIndexed { index, title ->
                        val isSelected = selectedTab == index
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedTab = index },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = GlassPillDefaults.containerColor(alpha = 0.45f),
                                selectedContainerColor = GlassPillDefaults.activePillColor(alpha = 0.36f),
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = GlassPillDefaults.containerBorderColor(alpha = 0.42f),
                                selectedBorderColor = GlassPillDefaults.activePillBorderColor(alpha = 0.65f)
                            ),
                            label = {
                                Text(
                                    text = title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                if (!statusMessage.isNullOrBlank()) {
                    GlassPillSurface(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.56f),
                        borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.4f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                HorizontalDivider(
                    color = GlassPillDefaults.containerBorderColor(alpha = 0.28f),
                    modifier = Modifier.padding(top = 6.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (selectedTab) {
                        0 -> PluginsTabContent(
                            plugins = plugins,
                            busyPluginId = busyPluginId,
                            hiddenCuratedCount = hiddenCuratedCount,
                            onInstallPlugin = onInstallPlugin,
                            onLaunchPlugin = onLaunchPlugin,
                            onUninstallPlugin = onUninstallPlugin,
                            onRemovePluginEntry = onRemovePluginEntry,
                            onInstallLocalZip = {
                                try {
                                    zipPicker.launch(
                                        arrayOf(
                                            "application/zip",
                                            "application/x-zip-compressed",
                                            "application/vnd.android.package-archive",
                                            "application/octet-stream"
                                        )
                                    )
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(context, "No file picker available on this device.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onOpenStore = {
                                onDismiss()
                                onOpenStore()
                            },
                            onRestoreCurated = onRestoreCurated,
                            onCheckUpdates = onCheckUpdates,
                            onBackupPlugins = onBackupPlugins,
                            onRestorePlugins = onRestorePlugins,
                        )

                        1 -> AddPluginTabContent(
                            plugins = plugins,
                            customShortcuts = customShortcuts,
                            onAddPluginDefinition = { def ->
                                onAddPluginDefinition(def)
                                selectedTab = 0
                            },
                            onAddShortcut = onAddShortcut,
                            onDeleteShortcut = onDeleteShortcut,
                        )

                        2 -> BuiltInLabsTabContent(
                            builtInItems = builtInItems,
                            disabledBuiltIns = disabledBuiltIns,
                            onToggleBuiltIn = onToggleBuiltIn,
                            onRestoreAllBuiltIns = onRestoreAllBuiltIns,
                        )
                    }
                }

                HorizontalDivider(color = GlassPillDefaults.containerBorderColor(alpha = 0.28f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    OmniTextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.labs_custom_close))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun PluginsTabContent(
    plugins: List<LabPlugin>,
    busyPluginId: String?,
    hiddenCuratedCount: Int,
    onInstallPlugin: (LabPlugin) -> Unit,
    onLaunchPlugin: (LabPlugin) -> Unit,
    onUninstallPlugin: (LabPlugin) -> Unit,
    onRemovePluginEntry: (LabPlugin) -> Unit,
    onInstallLocalZip: () -> Unit,
    onOpenStore: () -> Unit,
    onRestoreCurated: () -> Unit,
    onCheckUpdates: () -> Unit,
    onBackupPlugins: (Uri) -> Unit,
    onRestorePlugins: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var checkingUpdates by remember { mutableStateOf(false) }
    
    val backupFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onRestorePlugins(uri)
    }
    
    val shareIntent = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onBackupPlugins(uri)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OmniTonalButton(
                onClick = onInstallLocalZip,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Scan ZIP / APK", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OmniOutlinedButton(
                onClick = onOpenStore,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.ShoppingBag, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Labs Store", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OmniOutlinedButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onCheckUpdates()
                },
                enabled = !checkingUpdates,
                modifier = Modifier.weight(1f)
            ) {
                if (checkingUpdates) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Checking...", maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Check Updates", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            GlassPillSurface(
                shape = RoundedCornerShape(999.dp),
                containerColor = GlassPillDefaults.containerColor(alpha = 0.50f),
                borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.42f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        try {
                            shareIntent.launch("omnishizuku_plugins_backup.json")
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, "No file picker available on this device.", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Outlined.Backup, contentDescription = "Backup plugins", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        try {
                            backupFilePicker.launch(arrayOf("application/json"))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, "No file picker available on this device.", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Outlined.Restore, contentDescription = "Restore plugins", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }

    // Search and filter bar
    var searchQuery by remember { mutableStateOf("") }
    var filterCategory by remember { mutableStateOf<FilterCategory>(FilterCategory.ALL) }
    var filterInstalled by remember { mutableStateOf<FilterInstalled>(FilterInstalled.ALL) }
    var filterType by remember { mutableStateOf<FilterType>(FilterType.ALL) }
    var sortOption by remember { mutableStateOf(PluginSortOption.NAME) }

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        // Search field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(999.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = GlassPillDefaults.containerColor(alpha = 0.68f),
                unfocusedContainerColor = GlassPillDefaults.containerColor(alpha = 0.48f),
                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                unfocusedBorderColor = GlassPillDefaults.containerBorderColor(alpha = 0.45f)
            ),
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            placeholder = { Text("Search plugins...") }
        )

        // Filter chips
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = filterCategory == FilterCategory.ALL,
                onClick = { filterCategory = FilterCategory.ALL },
                label = { Text("All Categories") }
            )
            FilterChip(
                selected = filterCategory == FilterCategory.ADB_MODULES,
                onClick = { filterCategory = FilterCategory.ADB_MODULES },
                label = { Text("ADB Modules") }
            )
            FilterChip(
                selected = filterCategory == FilterCategory.PLUGIN_APK,
                onClick = { filterCategory = FilterCategory.PLUGIN_APK },
                label = { Text("Plugin APKs") }
            )
            FilterChip(
                selected = filterCategory == FilterCategory.SHORTCUTS,
                onClick = { filterCategory = FilterCategory.SHORTCUTS },
                label = { Text("Shortcuts") }
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = filterInstalled == FilterInstalled.ALL,
                onClick = { filterInstalled = FilterInstalled.ALL },
                label = { Text("All") }
            )
            FilterChip(
                selected = filterInstalled == FilterInstalled.INSTALLED,
                onClick = { filterInstalled = FilterInstalled.INSTALLED },
                label = { Text("Installed") }
            )
            FilterChip(
                selected = filterInstalled == FilterInstalled.NOT_INSTALLED,
                onClick = { filterInstalled = FilterInstalled.NOT_INSTALLED },
                label = { Text("Not Installed") }
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = filterType == FilterType.ALL,
                onClick = { filterType = FilterType.ALL },
                label = { Text("All Types") }
            )
            FilterChip(
                selected = filterType == FilterType.CURATED,
                onClick = { filterType = FilterType.CURATED },
                label = { Text("Curated") }
            )
            FilterChip(
                selected = filterType == FilterType.CUSTOM,
                onClick = { filterType = FilterType.CUSTOM },
                label = { Text("Custom") }
            )
            FilterChip(
                selected = filterType == FilterType.MANIFEST,
                onClick = { filterType = FilterType.MANIFEST },
                label = { Text("Manifest") }
            )
        }

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Sort:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PluginSortOption.entries.forEach { option ->
                FilterChip(
                    selected = sortOption == option,
                    onClick = { sortOption = option },
                    label = { Text(option.label) }
                )
            }
        }
    }

    val sorted = remember(plugins, searchQuery, filterCategory, filterInstalled, filterType, sortOption) {
        val filtered = LabPluginManager.sortForDisplay(plugins)
            .filter { plugin ->
                val query = searchQuery.trim().lowercase()
                val matchesQuery = query.isEmpty() ||
                    plugin.name.lowercase().contains(query) ||
                    plugin.description.lowercase().contains(query) ||
                    plugin.definition.packageName.orEmpty().lowercase().contains(query) ||
                    plugin.definition.id.lowercase().contains(query)
                val matchesCategory = when (filterCategory) {
                    FilterCategory.ALL -> true
                    FilterCategory.ADB_MODULES -> plugin.kind == PluginKind.ADB_MODULE
                    FilterCategory.PLUGIN_APK -> plugin.kind == PluginKind.COMPANION_APK && !plugin.definition.discoveredViaManifest
                    FilterCategory.SHORTCUTS -> plugin.definition.discoveredViaManifest
                }
                val matchesInstalled = when (filterInstalled) {
                    FilterInstalled.ALL -> true
                    FilterInstalled.INSTALLED -> plugin.installed
                    FilterInstalled.NOT_INSTALLED -> !plugin.installed
                }
                val matchesType = when (filterType) {
                    FilterType.ALL -> true
                    FilterType.CURATED -> plugin.definition.curated
                    FilterType.CUSTOM -> !plugin.definition.curated && !plugin.definition.discoveredViaManifest
                    FilterType.MANIFEST -> plugin.definition.discoveredViaManifest
                }
                matchesQuery && matchesCategory && matchesInstalled && matchesType
            }

        when (sortOption) {
            PluginSortOption.NAME -> filtered.sortedBy { it.name.lowercase() }
            // Plugin Hub stars are the user's local rating, not a fetched GitHub star count.
            PluginSortOption.STARS -> filtered.sortedWith(
                compareByDescending<LabPlugin> {
                    runCatching { PluginRatingStore.getAverageRating(context, it.id) }.getOrDefault(0f)
                }.thenBy { it.name.lowercase() }
            )
            PluginSortOption.RECENT -> filtered.sortedWith(
                compareByDescending<LabPlugin> { PluginUsageStore.getLastUsedAt(context, it.id) }
                    .thenBy { it.name.lowercase() }
            )
        }
    }
    var longPressedPlugin by remember { mutableStateOf<LabPlugin?>(null) }

    if (sorted.isEmpty()) {
        Text(
            text = "No plugins configured yet. Add an external APK plugin, GitHub repo, or install a local ZIP module.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        sorted.forEach { plugin ->
            val isBusy = busyPluginId == plugin.id
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            if (plugin.installed) onLaunchPlugin(plugin) else onInstallPlugin(plugin)
                        },
                        onLongClick = { longPressedPlugin = plugin }
                    )
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = plugin.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            val kindTag = buildString {
                                append(if (plugin.kind == PluginKind.ADB_MODULE) "ADB Module" else "Plugin APK")
                                if (plugin.definition.discoveredViaManifest) append(" \u2022 OmniPlugin")
                                if (plugin.installed && !plugin.installedVersion.isNullOrBlank()) {
                                    append(" \u2022 v").append(plugin.installedVersion.removePrefix("v"))
                                }
                            }
                            Text(
                                text = kindTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (plugin.installed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                         }
                        Surface(
                            color = if (plugin.installed) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = if (plugin.installed) "Installed" else "Available",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (plugin.installed) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    
                    // Show user rating if available
                    val userRating = PluginRatingStore.getUserRating(context, plugin.id)
                    if (userRating != null && plugin.installed) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            (1..5).forEach { star ->
                                Icon(
                                    imageVector = if (star <= userRating.stars) Icons.Filled.Star else Icons.Outlined.Star,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (userRating.review?.isNotBlank() == true) {
                                Text(
                                    text = "\"${userRating.review}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (plugin.description.isNotBlank()) {
                        Text(
                            text = plugin.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Working...", style = MaterialTheme.typography.bodySmall)
                        } else if (plugin.installed) {
                            val hasUpdate = PluginUpdateStore.isUpdateAvailable(context, plugin.id)
                            val updateVersion = PluginUpdateStore.getLastKnownVersion(context, plugin.id)
                            
                            if (hasUpdate) {
                                // Update available indicator
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.SystemUpdate,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Update to v$updateVersion",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                            
                            OmniTonalButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    onLaunchPlugin(plugin)
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open")
                            }
                            
                            if (hasUpdate) {
                                OmniTonalButton(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onInstallPlugin(plugin) // Re-install will trigger update
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Update")
                                }
                            } else {
                                OmniOutlinedButton(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        onUninstallPlugin(plugin)
                                    }
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Uninstall")
                                }
                            }
                        } else {
                            OmniTonalButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    onInstallPlugin(plugin)
                                }
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Install")
                            }
                            IconButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    onRemovePluginEntry(plugin)
                                }
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove plugin entry")
                            }
                        }
                    }
                }
            }
        }
    }

    if (hiddenCuratedCount > 0) {
        OmniTextButton(onClick = onRestoreCurated) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Restore $hiddenCuratedCount hidden suggested plugin(s)")
        }
    }

    longPressedPlugin?.let { target ->
        var isForceDark by remember(target.id) {
            mutableStateOf(
                target.definition.packageName != null &&
                    PluginSettingsStore.isForceDarkModeEnabled(context, target.id)
            )
        }
        var forceDarkStatus by remember(target.id) { mutableStateOf<String?>(null) }
        var isForceDarkApplying by remember(target.id) { mutableStateOf(false) }
        val dependencies = target.definition.dependencies
        val allPlugins = plugins.map { it.definition }
        val depNames = dependencies.mapNotNull { depId ->
            allPlugins.firstOrNull { it.id == depId }?.name
        }
        val userRating = PluginRatingStore.getUserRating(context, target.id)
        var ratingStars by remember { mutableStateOf(userRating?.stars ?: 0) }
        var ratingReview by remember { mutableStateOf(userRating?.review ?: "") }
        var showRatingDialog by remember { mutableStateOf(false) }
        
        AlertDialog(
            onDismissRequest = { longPressedPlugin = null },
            title = { Text(target.name) },
            text = {
                Column(
                    modifier = Modifier.padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        if (target.installed) {
                            "Uninstall ${target.name} from this device?"
                        } else {
                            "Remove ${target.name} from your Labs plugins list?"
                        }
                    )
                    target.definition.packageName?.let { pkg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Force Dark Mode",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = isForceDark,
                                enabled = !isForceDarkApplying,
                                onCheckedChange = { checked ->
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    isForceDark = checked
                                    isForceDarkApplying = true
                                    forceDarkStatus = "Applying..."
                                    scope.launch {
                                        val applied = withContext(Dispatchers.IO) {
                                            PluginSettingsStore.setForceDarkMode(
                                                context = context,
                                                pluginId = target.id,
                                                enabled = checked,
                                                packageName = pkg
                                            )
                                        }
                                        isForceDarkApplying = false
                                        forceDarkStatus = if (applied) {
                                            "Applied through Shizuku or root."
                                        } else {
                                            "Saved. Start Shizuku with permission or grant root access to apply."
                                        }
                                    }
                                }
                            )
                        }
                        forceDarkStatus?.let { message ->
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (dependencies.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Dependencies (${dependencies.size}):",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            depNames.forEach { depName ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = depName,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                    // Rating section
                    if (target.installed) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Your Rating",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                (1..5).forEach { star ->
                                    IconButton(
                                        onClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            ratingStars = star
                                            PluginRatingStore.setUserRating(context, target.id, star, ratingReview.takeIf { it.isNotBlank() })
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (star <= ratingStars) Icons.Filled.Star else Icons.Outlined.Star,
                                            contentDescription = "Rate $star stars",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                if (userRating != null) {
                                    OmniTextButton(onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        PluginRatingStore.removeUserRating(context, target.id)
                                        ratingStars = 0
                                        ratingReview = ""
                                    }) {
                                        Text("Remove")
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = ratingReview,
                                onValueChange = { ratingReview = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = false,
                                maxLines = 3,
                                label = { Text("Write a review (optional)") },
                                placeholder = { Text("What do you think about this plugin?") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                OmniTextButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        longPressedPlugin = null
                        if (target.installed) onUninstallPlugin(target) else onRemovePluginEntry(target)
                    }
                ) {
                    Text(
                        text = if (target.installed) "Uninstall" else "Remove",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                OmniTextButton(onClick = { longPressedPlugin = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AddPluginTabContent(
    plugins: List<LabPlugin>,
    customShortcuts: List<CustomLabEntry>,
    onAddPluginDefinition: (LabPluginDefinition) -> Unit,
    onAddShortcut: (CustomLabEntry) -> Unit,
    onDeleteShortcut: (CustomLabEntry) -> Unit,
) {
    val view = LocalView.current
    var mode by remember { mutableStateOf(AddPluginMode.APK) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AddPluginMode.entries.forEach { option ->
            FilterChip(
                selected = mode == option,
                onClick = { mode = option },
                label = { Text(option.label, maxLines = 1) }
            )
        }
    }

    if (mode == AddPluginMode.SHORTCUT) {
        var label by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var action by remember { mutableStateOf(CustomLabAction.APP) }
        var target by remember { mutableStateOf("") }

        customShortcuts.forEach { entry ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(entry.target, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onDeleteShortcut(entry) }) {
                    Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.labs_custom_delete))
                }
            }
        }
        if (customShortcuts.isNotEmpty()) HorizontalDivider()

        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.labs_custom_name)) }
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.labs_custom_description)) }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CustomLabAction.entries.forEach { option ->
                FilterChip(
                    selected = action == option,
                    onClick = { action = option },
                    label = {
                        Text(
                            stringResource(
                                when (option) {
                                    CustomLabAction.APP -> R.string.labs_custom_kind_app
                                    CustomLabAction.URL -> R.string.labs_custom_kind_url
                                    CustomLabAction.SHELL -> R.string.labs_custom_kind_shell
                                }
                            )
                        )
                    }
                )
            }
        }
        OutlinedTextField(
            value = target,
            onValueChange = { target = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = {
                Text(
                    stringResource(
                        when (action) {
                            CustomLabAction.APP -> R.string.labs_custom_target_app
                            CustomLabAction.URL -> R.string.labs_custom_target_url
                            CustomLabAction.SHELL -> R.string.labs_custom_target_shell
                        }
                    )
                )
            },
            supportingText = {
                Text(
                    stringResource(
                        when (action) {
                            CustomLabAction.APP -> R.string.labs_custom_target_app_hint
                            CustomLabAction.URL -> R.string.labs_custom_target_url_hint
                            CustomLabAction.SHELL -> R.string.labs_custom_target_shell_hint
                        }
                    )
                )
            }
        )
        OmniTonalButton(
            enabled = label.isNotBlank() && target.isNotBlank(),
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onAddShortcut(
                    CustomLabEntry(
                        id = CustomLabStore.newId(),
                        label = label.trim(),
                        description = description.trim(),
                        action = action,
                        target = target.trim()
                    )
                )
                label = ""
                description = ""
                target = ""
            }
        ) {
            Icon(Icons.Outlined.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.labs_custom_add))
        }
    } else {
        var name by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var packageName by remember { mutableStateOf("") }
        var repoOrUrl by remember { mutableStateOf("") }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Plugin name") },
            placeholder = { Text(if (mode == AddPluginMode.APK) "e.g. ShizuTools Suite" else "e.g. Custom Shizuku Module") }
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Description (optional)") }
        )
        if (mode == AddPluginMode.APK) {
            val packageValid = packageName.isBlank() || LabPluginStore.isValidPackageName(packageName)
            OutlinedTextField(
                value = packageName,
                onValueChange = { packageName = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = !packageValid,
                label = { Text("Android package name") },
                placeholder = { Text("e.g. com.example.shizukuplugin") },
                supportingText = if (!packageValid) {
                    { Text("Enter a valid package ID (e.g. com.example.app)") }
                } else null
            )
        }

        // Dependencies selection
        val allPluginDefs = plugins.map { it.definition }
        var selectedDependencies by remember { mutableStateOf(emptySet<String>()) }
        if (allPluginDefs.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Dependencies (optional):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allPluginDefs.forEach { dep ->
                        FilterChip(
                            selected = dep.id in selectedDependencies,
                            onClick = {
                                selectedDependencies = if (dep.id in selectedDependencies) {
                                    selectedDependencies - dep.id
                                } else {
                                    selectedDependencies + dep.id
                                }
                            },
                            label = { Text(dep.name, maxLines = 1) }
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = repoOrUrl,
            onValueChange = { repoOrUrl = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(if (mode == AddPluginMode.APK) "GitHub repo or direct .apk URL" else "GitHub repo or direct .zip URL") },
            placeholder = { Text("owner/repo or https://...") }
        )

        val trimmedSource = repoOrUrl.trim()
        val normalizedRepo = LabPluginStore.normalizeGitHubRepo(trimmedSource)
        val isHttpUrl = moe.shizuku.manager.utils.UrlSecurity.isAllowedNetworkUrl(trimmedSource)
        val canSave = name.isNotBlank() && when (mode) {
            AddPluginMode.APK -> LabPluginStore.isValidPackageName(packageName)
            AddPluginMode.ADB_MODULE -> normalizedRepo != null || isHttpUrl
            AddPluginMode.SHORTCUT -> false
        }

                OmniTonalButton(
            enabled = canSave,
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                val id = LabPluginStore.newId()
                val depList = selectedDependencies.toList()
                val def = if (mode == AddPluginMode.APK) {
                    val pkg = packageName.trim()
                    val directApk = trimmedSource.takeIf { isHttpUrl && it.contains(".apk", ignoreCase = true) }
                    val relUrl = when {
                        trimmedSource.isEmpty() -> null
                        normalizedRepo != null -> "https://github.com/$normalizedRepo/releases"
                        isHttpUrl -> trimmedSource
                        else -> null
                    }
                    LabPluginDefinition(
                        id = id,
                        name = name.trim(),
                        description = description.trim().ifBlank { "External plugin app ($pkg)" },
                        kind = PluginKind.COMPANION_APK,
                        packageName = pkg,
                        githubRepo = normalizedRepo,
                        apkUrl = directApk,
                        releaseUrl = relUrl,
                        category = "Plugins",
                        dependencies = depList,
                    )
                } else {
                    val modId = normalizedRepo?.substringAfter('/') ?: "plugin_${System.currentTimeMillis()}"
                    LabPluginDefinition(
                        id = id,
                        name = name.trim(),
                        description = description.trim().ifBlank { "ADB module plugin" },
                        kind = PluginKind.ADB_MODULE,
                        moduleId = modId,
                        githubRepo = normalizedRepo,
                        zipUrl = trimmedSource.takeIf { isHttpUrl && normalizedRepo == null },
                        releaseUrl = normalizedRepo?.let { "https://github.com/$it/releases" } ?: trimmedSource,
                        category = "ADB Modules",
                        requiresShizuku = true,
                        dependencies = depList,
                    )
                }
                onAddPluginDefinition(def)
                name = ""
                description = ""
                packageName = ""
                repoOrUrl = ""
                selectedDependencies = emptySet()
            }
        ) {
            Icon(Icons.Outlined.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add Plugin")
        }
    }
}

@Composable
private fun BuiltInLabsTabContent(
    builtInItems: List<Pair<Detail, String>>,
    disabledBuiltIns: Set<Detail>,
    onToggleBuiltIn: (Detail, Boolean) -> Unit,
    onRestoreAllBuiltIns: () -> Unit,
) {
    val view = LocalView.current
    var filter by remember { mutableStateOf("") }
    if (disabledBuiltIns.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${disabledBuiltIns.size} hidden from Labs",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OmniTextButton(onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onRestoreAllBuiltIns()
            }) {
                Text("Restore all")
            }
        }
    }

    OutlinedTextField(
        value = filter,
        onValueChange = { filter = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Filter built-in features") }
    )

    val shown = remember(builtInItems, filter) {
        val q = filter.trim()
        if (q.isEmpty()) builtInItems
        else builtInItems.filter { (_, label) -> label.contains(q, ignoreCase = true) }
    }

    shown.forEach { (detail, label) ->
        val enabled = detail !in disabledBuiltIns
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = enabled,
                onCheckedChange = { checked ->
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onToggleBuiltIn(detail, checked)
                }
            )
        }
    }
}