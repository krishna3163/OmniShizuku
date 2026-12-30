@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package moe.shizuku.manager.feature.dolphy

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.dolphy.DolphyCatalogPlugin
import moe.shizuku.manager.dolphy.DolphyPluginsRepository
import moe.shizuku.manager.ui.theme.OmniTokens
import java.io.File

@Composable
fun DolphyDashboardSection(
    onNavigateTab: (Int) -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        DolphyPluginManager.ensureLoaded(context)
        DolphySafeModeManager.init(context)
        DolphyAuditLogStore.ensureLoaded(context)
    }

    val installed by DolphyPluginManager.installed.collectAsStateWithLifecycle()
    val safeMode by DolphySafeModeManager.safeMode.collectAsStateWithLifecycle()
    val logs by DolphyAuditLogStore.logs.collectAsStateWithLifecycle()
    var capabilities by remember { mutableStateOf<List<DolphyCapabilityRow>>(emptyList()) }

    LaunchedEffect(Unit) {
        capabilities = DolphyDeviceBridge.buildCapabilityMatrix(context)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (safeMode) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Shield, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Safe Mode is active. Third-party .dolphyplugin execution is paused.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCard(
                    title = "Installed Plugins",
                    value = installed.size.toString(),
                    subtitle = "${installed.count { it.enabled && !it.quarantined }} active",
                    modifier = Modifier.weight(1f).clickable { onNavigateTab(3) }
                )
                StatCard(
                    title = "NFC Reference",
                    value = DolphyNfcCardCatalog.all(context).size.toString(),
                    subtitle = "Card families",
                    modifier = Modifier.weight(1f).clickable { onNavigateTab(4) }
                )
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Quick Access", fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(selected = false, onClick = { onNavigateTab(1) }, label = { Text("Hardware Tools") })
                        FilterChip(selected = false, onClick = { onNavigateTab(2) }, label = { Text("Plugin Store") })
                        FilterChip(selected = false, onClick = { onNavigateTab(3) }, label = { Text("Installed (${installed.size})") })
                        FilterChip(selected = false, onClick = { onNavigateTab(4) }, label = { Text("NFC & Wordlists") })
                        FilterChip(selected = false, onClick = { onNavigateTab(5) }, label = { Text("AI & Dev Tools") })
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Hardware & Privilege Capability Matrix", fontWeight = FontWeight.Bold)
                    capabilities.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(row.capability, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Text(row.statusDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(
                                if (row.available) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
                                contentDescription = null,
                                tint = if (row.available) OmniTokens.semanticSuccess() else OmniTokens.semanticWarning(),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Recent Activity", fontWeight = FontWeight.Bold)
                    if (logs.isEmpty()) {
                        Text("No plugin or tool events recorded yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        logs.take(8).forEach { log ->
                            Text(
                                "[${log.pluginId}] ${log.action}: ${log.detail}",
                                style = OmniTokens.terminalTypography(),
                                color = if (log.isError) OmniTokens.semanticError() else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, subtitle: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun DolphyPluginStoreAndInstalledSection(
    showInstalledOnly: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        DolphyPluginManager.ensureLoaded(context)
    }

    val installed by DolphyPluginManager.installed.collectAsStateWithLifecycle()
    val bundledExamples = remember(context) { DolphyPluginManager.listBundledExamples(context) }
    var catalog by remember { mutableStateOf<List<DolphyCatalogPlugin>>(bundledExamples) }
    var catalogWarning by remember { mutableStateOf<String?>(null) }
    var loadingCatalog by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    var previewTarget by remember { mutableStateOf<Pair<DolphyCatalogPlugin?, String>?>(null) }
    var previewSha by remember { mutableStateOf<String?>(null) }
    var previewLoading by remember { mutableStateOf(false) }
    var activeRuntimePlugin by remember { mutableStateOf<DolphyInstalledPlugin?>(null) }
    var sourceViewerPlugin by remember { mutableStateOf<DolphyInstalledPlugin?>(null) }

    fun refreshCatalog(force: Boolean) {
        scope.launch {
            loadingCatalog = true
            val res = DolphyPluginsRepository.fetchCatalogWithCache(context, forceRefresh = force)
            res.onSuccess { data ->
                val seen = bundledExamples.map { it.id.lowercase() }.toSet()
                catalog = bundledExamples + data.plugins.filterNot { it.id.lowercase() in seen }
                catalogWarning = data.warningMessage
            }.onFailure { err ->
                catalog = bundledExamples
                catalogWarning = err.message ?: "Failed to load catalog"
            }
            loadingCatalog = false
        }
    }

    LaunchedEffect(Unit) {
        if (!showInstalledOnly) refreshCatalog(false)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(if (showInstalledOnly) "Search installed plugins..." else "Search Dolphy-app-Plugins...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            if (!showInstalledOnly) {
                IconButton(onClick = { refreshCatalog(true) }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh Catalog")
                }
            }
        }

        if (loadingCatalog || previewLoading) {
            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        val warning = catalogWarning
        if (warning != null && !showInstalledOnly) {
            Text(
                warning,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = OmniTokens.semanticWarning()
            )
        }

        if (showInstalledOnly) {
            val filtered = installed.filter {
                query.isBlank() || it.manifest.name.contains(query, true) || it.manifest.id.contains(query, true)
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            "No plugins installed yet. Browse the Plugin Store tab to inspect and install .dolphyplugin modules.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(filtered, key = { it.manifest.id }) { plugin ->
                    val updateEntry = remember(catalog, plugin) { DolphyPluginManager.hasUpdate(plugin, catalog) }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${plugin.manifest.name} v${plugin.manifest.version}", fontWeight = FontWeight.Bold)
                                    Text(
                                        "${plugin.manifest.author} • ${plugin.compatibility.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = plugin.enabled && !plugin.quarantined,
                                    onCheckedChange = { DolphyPluginManager.setEnabled(context, plugin.manifest.id, it) }
                                )
                            }
                            if (plugin.quarantined) {
                                Text(
                                    "Quarantined after ${plugin.crashCount} errors: ${plugin.lastError ?: ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OmniTokens.semanticError()
                                )
                            }
                            Text(
                                "SHA-256: ${plugin.sha256.take(16)}… • Perms: ${plugin.grantedPermissions.ifEmpty { listOf("None") }.joinToString()}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { activeRuntimePlugin = plugin },
                                    enabled = plugin.enabled && !plugin.quarantined && plugin.compatibility.canRun
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Open")
                                }
                                OutlinedButton(onClick = { sourceViewerPlugin = plugin }) {
                                    Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Source")
                                }
                                if (updateEntry != null) {
                                    OutlinedButton(onClick = {
                                        scope.launch {
                                            previewLoading = true
                                            DolphyPluginManager.downloadSourceForPreview(updateEntry.downloadUrl)
                                                .onSuccess { (src, sha) ->
                                                    previewSha = sha
                                                    previewTarget = updateEntry to src
                                                }
                                                .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                                            previewLoading = false
                                        }
                                    }) { Text("Update") }
                                }
                                IconButton(onClick = {
                                    DolphyPluginManager.rollback(context, plugin.manifest.id)
                                        .onSuccess { Toast.makeText(context, "Rolled back to .bak", Toast.LENGTH_SHORT).show() }
                                        .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_SHORT).show() }
                                }) {
                                    Icon(Icons.Outlined.Restore, contentDescription = "Rollback")
                                }
                                IconButton(onClick = { DolphyPluginManager.uninstall(context, plugin.manifest.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Uninstall", tint = OmniTokens.semanticError())
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val filtered = catalog.filter {
                query.isBlank() || it.name.contains(query, true) || it.description.contains(query, true) || it.author.contains(query, true)
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    val alreadyInstalled = installed.any {
                        it.manifest.name.equals(item.name, ignoreCase = true) || it.manifest.id.equals(item.id, ignoreCase = true)
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${item.name} v${item.version}", fontWeight = FontWeight.Bold)
                                    Text(
                                        "${item.author} • ${item.category}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        previewLoading = true
                                        val loader = if (item.downloadUrl.startsWith(DolphyPluginManager.ASSET_URL_PREFIX)) {
                                            DolphyPluginManager.loadBundledExampleSource(context, item.downloadUrl)
                                        } else {
                                            DolphyPluginManager.downloadSourceForPreview(item.downloadUrl)
                                        }
                                        loader
                                            .onSuccess { (src, sha) ->
                                                previewSha = sha
                                                previewTarget = item to src
                                            }
                                            .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                                        previewLoading = false
                                    }
                                }) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (alreadyInstalled) "Inspect / Reinstall" else "Inspect & Install")
                                }
                            }
                            if (item.description.isNotBlank()) {
                                Text(item.description, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    previewTarget?.let { (catalogItem, sourceCode) ->
        DolphySourceReviewInstallDialog(
            title = catalogItem?.name ?: "Local / Generated Plugin",
            sourceCode = sourceCode,
            sha256 = previewSha ?: DolphyPluginManifestParser.computeSha256(sourceCode.toByteArray()),
            fallbackId = catalogItem?.id,
            onDismiss = { previewTarget = null },
            onConfirmInstall = { grantedPerms, installAnyway ->
                DolphyPluginManager.installFromSource(
                    context = context,
                    sourceCode = sourceCode,
                    expectedSha256 = previewSha,
                    grantedPermissions = grantedPerms,
                    fallbackId = catalogItem?.id,
                    allowOverride = installAnyway
                ).onSuccess { installedPlugin ->
                    previewTarget = null
                    Toast.makeText(context, "Installed ${installedPlugin.manifest.name}", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Install rejected", Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    sourceViewerPlugin?.let { plugin ->
        val src = remember(plugin) { DolphyPluginManager.readSource(plugin) }
        AlertDialog(
            onDismissRequest = { sourceViewerPlugin = null },
            title = { Text("${plugin.manifest.name} Source") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(src.take(12000), style = OmniTokens.terminalTypography())
                }
            },
            confirmButton = {
                TextButton(onClick = { sourceViewerPlugin = null }) { Text("Close") }
            }
        )
    }

    activeRuntimePlugin?.let { plugin ->
        DolphyPluginHostDialog(
            plugin = plugin,
            onDismiss = { activeRuntimePlugin = null }
        )
    }
}

@Composable
fun DolphySourceReviewInstallDialog(
    title: String,
    sourceCode: String,
    sha256: String,
    fallbackId: String?,
    onDismiss: () -> Unit,
    onConfirmInstall: (Set<String>, Boolean) -> Unit
) {
    val parsed = remember(sourceCode) { DolphyPluginManifestParser.parseAndValidate(sourceCode, fallbackId) }
    val manifest = parsed.getOrNull()
    val compat = remember(manifest, sourceCode) {
        manifest?.let { DolphyPluginManifestParser.evaluateCompatibility(it, sourceCode) }
            ?: DolphyCompatibilityStatus.UNSUPPORTED_RUNTIME
    }
    val safetyReason = remember(manifest, sourceCode) {
        manifest?.let { DolphySafetyPolicy.evaluateSafetyBlockReason(it.id, it.name, it.permissions, sourceCode) }
    }
    var selectedPerms by remember(manifest) {
        mutableStateOf(manifest?.permissions?.map(DolphyPermissionManager::normalizePermission)?.toSet() ?: emptySet())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Security & Source Review: $title") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (parsed.isFailure) {
                    Text("Manifest Error: ${parsed.exceptionOrNull()?.message}", color = OmniTokens.semanticError())
                } else if (manifest != null) {
                    Text("ID: ${manifest.id} • v${manifest.version} • ${manifest.runtime.label}", style = MaterialTheme.typography.bodySmall)
                    Text("Compatibility: ${compat.label}", fontWeight = FontWeight.SemiBold)
                    Text("SHA-256: $sha256", style = OmniTokens.terminalTypography())
                    Text(
                        "Warning: Compatible plugins run in an in-process interpreter (not an OS sandbox). Review the source code below before installing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmniTokens.semanticWarning()
                    )
                    if (safetyReason != null) {
                        Text(safetyReason, color = OmniTokens.semanticError(), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    }
                    if (manifest.permissions.isNotEmpty()) {
                        Text("Requested Permissions:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        manifest.permissions.map(DolphyPermissionManager::normalizePermission).distinct().forEach { perm ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    selectedPerms = if (perm in selectedPerms) selectedPerms - perm else selectedPerms + perm
                                }
                            ) {
                                Checkbox(
                                    checked = perm in selectedPerms,
                                    onCheckedChange = { checked ->
                                        selectedPerms = if (checked) selectedPerms + perm else selectedPerms - perm
                                    }
                                )
                                Text(perm, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("Source Preview:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    Text(sourceCode.take(6000), style = OmniTokens.terminalTypography())
                }
            }
        },
        confirmButton = {
            if (parsed.isSuccess && compat.canRun && safetyReason == null) {
                Button(
                    onClick = { onConfirmInstall(selectedPerms, false) }
                ) { Text("Confirm & Install") }
            } else if (parsed.isSuccess) {
                OutlinedButton(
                    onClick = { onConfirmInstall(selectedPerms, true) }
                ) { Text("Install anyway") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun DolphyPluginHostDialog(
    plugin: DolphyInstalledPlugin,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session = remember(plugin.manifest.id) { DolphyPluginSession(context, plugin) }
    val source = remember(plugin) { DolphyPluginManager.readSource(plugin) }
    var result by remember { mutableStateOf<DolphyExecutionResult?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(session) {
        session.setOnRefreshListener { refreshTick++ }
        onDispose {
            session.setOnRefreshListener(null)
            session.close()
        }
    }

    LaunchedEffect(refreshTick) {
        result = session.render(source)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(plugin.manifest.name) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val res = result
                if (res == null) {
                    CircularProgressIndicator()
                } else {
                    RenderDolphyUiNode(
                        node = res.uiRoot,
                        onAction = { id, value ->
                            session.onAction(id, value)
                            refreshTick++
                        }
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                session.close()
                onDismiss()
            }) { Text("Stop") }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun RenderDolphyUiNode(
    node: DolphyUiNode,
    onAction: (String, String?) -> Unit
) {
    when (node) {
        is DolphyUiNode.ColumnNode -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            node.children.forEach { RenderDolphyUiNode(it, onAction) }
        }
        is DolphyUiNode.RowNode -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            node.children.forEach { RenderDolphyUiNode(it, onAction) }
        }
        is DolphyUiNode.CardNode -> Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (node.title != null) {
                    Text(node.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                }
                node.children.forEach { RenderDolphyUiNode(it, onAction) }
            }
        }
        is DolphyUiNode.TextNode -> Text(
            node.text,
            style = if (node.isMonospace) OmniTokens.terminalTypography()
            else if (node.isTitle) MaterialTheme.typography.titleSmall
            else MaterialTheme.typography.bodySmall,
            fontWeight = if (node.isTitle) FontWeight.Bold else FontWeight.Normal
        )
        is DolphyUiNode.ButtonNode -> Button(
            onClick = { onAction(node.id, null) },
            enabled = node.enabled,
            modifier = Modifier.fillMaxWidth()
        ) { Text(node.label) }
        is DolphyUiNode.SwitchNode -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(node.label, style = MaterialTheme.typography.bodyMedium)
                if (!node.subtitle.isNullOrBlank()) {
                    Text(
                        node.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = node.checked,
                enabled = node.enabled,
                onCheckedChange = { onAction(node.id, it.toString()) }
            )
        }
        is DolphyUiNode.SliderNode -> {
            var sliderValue by remember(node.id, node.value) { mutableStateOf(node.value) }
            Column(modifier = Modifier.fillMaxWidth()) {
                if (node.label.isNotBlank()) {
                    Text(
                        "${node.label}: ${sliderValue.toInt()}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Slider(
                    value = sliderValue.coerceIn(node.min, node.max),
                    onValueChange = { sliderValue = it },
                    onValueChangeFinished = { onAction(node.id, sliderValue.toString()) },
                    valueRange = node.min..node.max,
                    steps = node.steps,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        is DolphyUiNode.DropdownNode -> {
            var expanded by remember(node.id) { mutableStateOf(false) }
            val currentLabel = node.options.getOrNull(node.selectedIndex) ?: "None"
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { expanded = true },
                    enabled = node.enabled && node.options.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (node.label.isNotBlank()) "${node.label}: $currentLabel" else currentLabel)
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    node.options.forEachIndexed { idx, opt ->
                        DropdownMenuItem(
                            text = { Text(opt) },
                            onClick = {
                                expanded = false
                                onAction(node.id, idx.toString())
                            }
                        )
                    }
                }
            }
        }
        is DolphyUiNode.LogPanelNode -> Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp, max = node.maxHeightDp.dp),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest
        ) {
            Text(
                text = node.text.ifBlank { "(no output yet)" },
                style = OmniTokens.terminalTypography(),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp)
            )
        }
        is DolphyUiNode.TextFieldNode -> {
            var text by remember(node.id, node.value) { mutableStateOf(node.value) }
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    onAction(node.id, it)
                },
                label = { Text(node.label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        is DolphyUiNode.ProgressNode -> Column {
            if (node.label != null) Text(node.label, style = MaterialTheme.typography.bodySmall)
            if (node.progress != null) LinearWavyProgressIndicator(progress = { node.progress }, modifier = Modifier.fillMaxWidth())
            else LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        DolphyUiNode.DividerNode -> HorizontalDivider()
    }
}

@Composable
fun DolphyNfcAndWordlistsSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var subTab by rememberSaveable { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = subTab == 0,
                onClick = { subTab = 0 },
                leadingIcon = { Icon(Icons.Outlined.Nfc, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("NFC/RFID Reference") }
            )
            FilterChip(
                selected = subTab == 1,
                onClick = { subTab = 1 },
                leadingIcon = { Icon(Icons.Outlined.TextSnippet, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Wordlists & Packs") }
            )
        }

        if (subTab == 0) {
            var nfcQuery by rememberSaveable { mutableStateOf("") }
            var selectedCat by rememberSaveable { mutableStateOf<String?>(null) }
            val categories = remember { DolphyNfcCardCatalog.categories(context) }
            val cards = remember(nfcQuery, selectedCat) {
                DolphyNfcCardCatalog.search(context, nfcQuery, selectedCat)
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = nfcQuery,
                        onValueChange = { nfcQuery = it },
                        placeholder = { Text("Search MIFARE, NTAG, DESFire, ATQA, SAK, AID...") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(selected = selectedCat == null, onClick = { selectedCat = null }, label = { Text("All") })
                        categories.forEach { cat ->
                            FilterChip(selected = selectedCat == cat, onClick = { selectedCat = cat }, label = { Text(cat) })
                        }
                    }
                }
                items(cards, key = { it.id }) { card ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(card.name, fontWeight = FontWeight.Bold)
                            Text("${card.category} • ${card.standard} • ${card.freq}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            if (card.atqa.isNotBlank() || card.sak.isNotBlank() || card.aid.isNotBlank()) {
                                Text(
                                    listOfNotNull(
                                        card.atqa.takeIf { it.isNotBlank() }?.let { "ATQA=$it" },
                                        card.sak.takeIf { it.isNotBlank() }?.let { "SAK=$it" },
                                        card.aid.takeIf { it.isNotBlank() }?.let { "AID=$it" }
                                    ).joinToString(" • "),
                                    style = OmniTokens.terminalTypography()
                                )
                            }
                            if (card.notes.isNotBlank()) {
                                Text(card.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        } else {
            var wordlists by remember { mutableStateOf(DolphyWordlistManager.listWordlists(context)) }
            var selectedWordlist by remember { mutableStateOf<DolphyWordlistInfo?>(wordlists.firstOrNull()) }
            var wlQuery by rememberSaveable { mutableStateOf("") }
            var pageOffset by rememberSaveable { mutableIntStateOf(0) }
            var pageResult by remember { mutableStateOf<WordlistPageResult?>(null) }

            val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    scope.launch(Dispatchers.IO) {
                        val dest = File(DolphyWordlistManager.userWordlistsDir(context), "imported_${System.currentTimeMillis()}.txt")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            dest.outputStream().use { out -> input.copyTo(out) }
                        }
                        val refreshed = DolphyWordlistManager.listWordlists(context)
                        withContext(Dispatchers.Main) {
                            wordlists = refreshed
                            Toast.makeText(context, "Imported ${dest.name}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            LaunchedEffect(selectedWordlist, wlQuery, pageOffset) {
                val wl = selectedWordlist ?: return@LaunchedEffect
                pageResult = withContext(Dispatchers.IO) {
                    DolphyWordlistManager.readPage(context, wl, offset = pageOffset, limit = 80, query = wlQuery)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { importLauncher.launch(arrayOf("text/plain", "*/*")) }) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import .txt")
                        }
                        OutlinedButton(onClick = {
                            scope.launch(Dispatchers.IO) {
                                val f = DolphyWordlistManager.generateNumericPinList(context, 4)
                                val refreshed = DolphyWordlistManager.listWordlists(context)
                                withContext(Dispatchers.Main) {
                                    wordlists = refreshed
                                    Toast.makeText(context, "Generated ${f.name} (10,000 PINs)", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }) {
                            Text("Generate 4-Digit PINs")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        wordlists.forEach { wl ->
                            FilterChip(
                                selected = selectedWordlist?.id == wl.id,
                                onClick = {
                                    selectedWordlist = wl
                                    pageOffset = 0
                                },
                                label = { Text("${wl.name} (${wl.sizeBytes / 1024 + 1} KB)") }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = wlQuery,
                        onValueChange = {
                            wlQuery = it
                            pageOffset = 0
                        },
                        placeholder = { Text("Stream-filter entries...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val page = pageResult
                if (page != null) {
                    items(page.lines) { entry ->
                        Text(entry, style = OmniTokens.terminalTypography())
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            OutlinedButton(
                                onClick = { pageOffset = (pageOffset - 80).coerceAtLeast(0) },
                                enabled = pageOffset > 0
                            ) { Text("Previous") }
                            OutlinedButton(
                                onClick = { pageOffset += 80 },
                                enabled = page.hasMore
                            ) { Text("Next 80") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DolphyDeveloperAndAiSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        DolphySafeModeManager.init(context)
        DolphyAuditLogStore.ensureLoaded(context)
    }

    val safeMode by DolphySafeModeManager.safeMode.collectAsStateWithLifecycle()
    val logs by DolphyAuditLogStore.logs.collectAsStateWithLifecycle()

    var aiConfig by remember { mutableStateOf(DolphyAiModuleGenerator.loadConfig(context)) }
    var prompt by rememberSaveable { mutableStateOf("") }
    var generating by remember { mutableStateOf(false) }
    var generatedSource by remember { mutableStateOf<String?>(null) }
    var localPluginSource by remember { mutableStateOf<String?>(null) }

    val localImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val src = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                withContext(Dispatchers.Main) {
                    localPluginSource = src
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Safe Mode", fontWeight = FontWeight.Bold)
                            Text("Disable all third-party .dolphyplugin execution", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = safeMode,
                            onCheckedChange = { DolphySafeModeManager.setSafeMode(context, it) }
                        )
                    }
                    OutlinedButton(
                        onClick = { localImport.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import & Validate Local .dolphyplugin")
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("AI Module Generator", fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "API keys are stored locally using EncryptedSharedPreferences and sent only to your configured endpoint when you tap Generate.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = aiConfig.baseUrl,
                        onValueChange = { aiConfig = aiConfig.copy(baseUrl = it) },
                        label = { Text("OpenAI-compatible / Ollama Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = aiConfig.model,
                        onValueChange = { aiConfig = aiConfig.copy(model = it) },
                        label = { Text("Model") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = aiConfig.apiKey,
                        onValueChange = { aiConfig = aiConfig.copy(apiKey = it) },
                        label = { Text("API Key (optional for local Ollama)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            DolphyAiModuleGenerator.saveConfig(context, aiConfig)
                            Toast.makeText(context, "AI endpoint saved securely", Toast.LENGTH_SHORT).show()
                        }) { Text("Save Endpoint") }
                        OutlinedButton(onClick = {
                            aiConfig = aiConfig.copy(baseUrl = "http://127.0.0.1:11434/v1", model = "llama3.2", apiKey = "")
                        }) { Text("Ollama Preset") }
                    }
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("Describe the .dolphyplugin to generate") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            DolphyAiModuleGenerator.saveConfig(context, aiConfig)
                            scope.launch {
                                generating = true
                                DolphyAiModuleGenerator.generatePlugin(context, prompt)
                                    .onSuccess { generatedSource = it }
                                    .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                                generating = false
                            }
                        },
                        enabled = !generating && prompt.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (generating) "Generating..." else "Generate & Inspect Plugin")
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Plugin Audit & Error Logs", fontWeight = FontWeight.Bold)
                        TextButton(onClick = { DolphyAuditLogStore.clear(context) }) { Text("Clear") }
                    }
                    logs.take(20).forEach { entry ->
                        Text(
                            "[${entry.pluginId}] ${entry.action}: ${entry.detail}",
                            style = OmniTokens.terminalTypography(),
                            color = if (entry.isError) OmniTokens.semanticError() else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    val reviewSource = generatedSource ?: localPluginSource
    if (reviewSource != null) {
        DolphySourceReviewInstallDialog(
            title = if (generatedSource != null) "AI Generated Plugin" else "Local Plugin Import",
            sourceCode = reviewSource,
            sha256 = DolphyPluginManifestParser.computeSha256(reviewSource.toByteArray()),
            fallbackId = null,
            onDismiss = {
                generatedSource = null
                localPluginSource = null
            },
            onConfirmInstall = { grantedPerms, installAnyway ->
                DolphyPluginManager.installFromSource(
                    context = context,
                    sourceCode = reviewSource,
                    grantedPermissions = grantedPerms,
                    sourceRepo = if (generatedSource != null) "AI Generator" else "Local Import"
                ).onSuccess { p ->
                    generatedSource = null
                    localPluginSource = null
                    Toast.makeText(context, "Installed ${p.manifest.name}", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Validation failed", Toast.LENGTH_LONG).show()
                }
            }
        )
    }
}
