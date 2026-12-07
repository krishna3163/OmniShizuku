package moe.shizuku.manager.ui.screen

import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.R
import moe.shizuku.manager.feature.custom.CustomLabAction
import moe.shizuku.manager.feature.custom.CustomLabEntry
import moe.shizuku.manager.feature.custom.CustomLabStore
import moe.shizuku.manager.feature.plugin.LabPlugin
import moe.shizuku.manager.feature.plugin.LabPluginDefinition
import moe.shizuku.manager.feature.plugin.LabPluginManager
import moe.shizuku.manager.feature.plugin.LabPluginStore
import moe.shizuku.manager.feature.plugin.PluginKind
import moe.shizuku.manager.ui.Detail

private enum class AddPluginMode(val label: String) {
    APK("Plugin APK"),
    ADB_MODULE("ADB Module"),
    SHORTCUT("Quick Shortcut"),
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
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Plugins", "Add Plugin", "Built-in (${builtInItems.size - disabledBuiltIns.size}/${builtInItems.size})")

    val zipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onInstallLocalZip(uri)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Labs Plugin Hub") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = {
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
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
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
                                zipPicker.launch(
                                    arrayOf(
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "application/vnd.android.package-archive",
                                        "application/octet-stream"
                                    )
                                )
                            },
                            onOpenStore = {
                                onDismiss()
                                onOpenStore()
                            },
                            onRestoreCurated = onRestoreCurated,
                        )

                        1 -> AddPluginTabContent(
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
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.labs_custom_close))
            }
        }
    )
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
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilledTonalButton(
            onClick = onInstallLocalZip,
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Scan ZIP / APK", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(
            onClick = onOpenStore,
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Outlined.ShoppingBag, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Labs Store", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    val sorted = remember(plugins) { LabPluginManager.sortForDisplay(plugins) }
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
                                if (plugin.definition.discoveredViaManifest) append(" • OmniPlugin")
                                if (plugin.installed && !plugin.installedVersion.isNullOrBlank()) {
                                    append(" • v").append(plugin.installedVersion.removePrefix("v"))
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
                            FilledTonalButton(onClick = { onLaunchPlugin(plugin) }) {
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open")
                            }
                            OutlinedButton(onClick = { onUninstallPlugin(plugin) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Uninstall")
                            }
                        } else {
                            FilledTonalButton(onClick = { onInstallPlugin(plugin) }) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Install")
                            }
                            IconButton(onClick = { onRemovePluginEntry(plugin) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove plugin entry")
                            }
                        }
                    }
                }
            }
        }
    }

    if (hiddenCuratedCount > 0) {
        TextButton(onClick = onRestoreCurated) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Restore $hiddenCuratedCount hidden suggested plugin(s)")
        }
    }

    longPressedPlugin?.let { target ->
        AlertDialog(
            onDismissRequest = { longPressedPlugin = null },
            title = { Text(target.name) },
            text = {
                Text(
                    if (target.installed) {
                        "Uninstall ${target.name} from this device?"
                    } else {
                        "Remove ${target.name} from your Labs plugins list?"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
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
                TextButton(onClick = { longPressedPlugin = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AddPluginTabContent(
    customShortcuts: List<CustomLabEntry>,
    onAddPluginDefinition: (LabPluginDefinition) -> Unit,
    onAddShortcut: (CustomLabEntry) -> Unit,
    onDeleteShortcut: (CustomLabEntry) -> Unit,
) {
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
        FilledTonalButton(
            enabled = label.isNotBlank() && target.isNotBlank(),
            onClick = {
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
        val isHttpUrl = trimmedSource.startsWith("https://", ignoreCase = true) ||
            trimmedSource.startsWith("http://", ignoreCase = true)
        val canSave = name.isNotBlank() && when (mode) {
            AddPluginMode.APK -> LabPluginStore.isValidPackageName(packageName)
            AddPluginMode.ADB_MODULE -> normalizedRepo != null || isHttpUrl
            AddPluginMode.SHORTCUT -> false
        }

        FilledTonalButton(
            enabled = canSave,
            onClick = {
                val id = LabPluginStore.newId()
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
                    )
                }
                onAddPluginDefinition(def)
                name = ""
                description = ""
                packageName = ""
                repoOrUrl = ""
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
            TextButton(onClick = onRestoreAllBuiltIns) {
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
                onCheckedChange = { checked -> onToggleBuiltIn(detail, checked) }
            )
        }
    }
}
