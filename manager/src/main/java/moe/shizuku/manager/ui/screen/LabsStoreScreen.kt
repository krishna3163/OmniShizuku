package moe.shizuku.manager.ui.screen

import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.material3.TopAppBarDefaults
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.feature.plugin.LabPlugin
import moe.shizuku.manager.feature.plugin.LabPluginManager
import moe.shizuku.manager.feature.plugin.PluginOperationResult
import moe.shizuku.manager.feature.plugin.LabPluginStore
import moe.shizuku.manager.feature.plugin.LabsPluginStoreCatalog
import moe.shizuku.manager.feature.plugin.AppUpdateMatch
import moe.shizuku.manager.feature.plugin.MultiSourceAppUpdateChecker
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.SystemUpdate
import moe.shizuku.manager.feature.plugin.PluginKind
import moe.shizuku.manager.feature.plugin.PreparedPluginScan
import moe.shizuku.manager.feature.plugin.StorePluginEntry
import moe.shizuku.manager.module.ModuleWebViewActivity
import moe.shizuku.manager.security.safety.AntivirusVerdict
import java.util.Locale
import androidx.compose.foundation.layout.wrapContentSize
import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniTonalButton
import moe.shizuku.manager.ui.components.communication.OmniLinearProgress

private enum class StoreFilter(val label: String) {
    ALL("All"),
    HIGH_STARS("50+ Stars"),
    ADB_MODULES("ADB Modules"),
    APK_PLUGINS("APK Plugins"),
    VERIFIED("Verified"),
}

/**
 * In-app Labs Plugin Store sorted by most-starred repositories first, with mandatory
 * "Download ZIP -> Audit with AI Agent" safety guidance, local ZIP sideloading, `(i)` AI/MCP
 * guide, and community plugin upload.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabsStoreScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit,
    onOpenModuleWebUi: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val hapticView = androidx.compose.ui.platform.LocalView.current

    var storeEntries by remember { mutableStateOf(LabsPluginStoreCatalog.seedEntries()) }
    var installedPlugins by remember { mutableStateOf<List<LabPlugin>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(StoreFilter.ALL) }
    var busyEntryId by remember { mutableStateOf<String?>(null) }
    var busyProgress by remember { mutableStateOf<Float?>(null) }
    var busyStatus by remember { mutableStateOf<String?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    var pendingAuditEntry by remember { mutableStateOf<StorePluginEntry?>(null) }
    var pendingAntivirusScan by remember { mutableStateOf<PreparedPluginScan.Scanned?>(null) }
    var pendingSystemInstall by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showGuideDialog by remember { mutableStateOf(false) }
    var showUploadDialog by remember { mutableStateOf(false) }
    var checkingUpdates by remember { mutableStateOf(false) }
    var updateMatches by remember { mutableStateOf<List<AppUpdateMatch>?>(null) }

    val openWebUi: (String) -> Unit = { moduleId ->
        if (onOpenModuleWebUi != null) {
            onOpenModuleWebUi(moduleId)
        } else {
            runCatching {
                context.startActivity(
                    Intent(context, ModuleWebViewActivity::class.java)
                        .putExtra(ModuleWebViewActivity.EXTRA_MODULE_ID, moduleId)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun refreshAll() {
        scope.launch {
            loading = true
            installedPlugins = LabPluginManager.loadPlugins(context)
            storeEntries = LabsPluginStoreCatalog.loadStore()
            loading = false
        }
    }

    LaunchedEffect(Unit) { refreshAll() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch {
            installedPlugins = LabPluginManager.loadPlugins(context)
        }
        // Check if any pending system installer confirmation completed
        pendingSystemInstall?.let { (pkgName, pluginName) ->
            if (LabPluginManager.checkPendingInstall(context, pkgName)) {
                Log.d("LabsStoreScreen", "Pending system install completed: $pkgName ($pluginName)")
                Toast.makeText(context, "$pluginName installed successfully!", Toast.LENGTH_SHORT).show()
                pendingSystemInstall = null
                scope.launch {
                    installedPlugins = LabPluginManager.loadPlugins(context)
                }
            }
        }
    }

    val zipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && busyEntryId == null) {
            busyEntryId = "local-scan"
            statusBanner = "Scanning local file with Antivirus..."
            scope.launch {
                val prep = LabPluginManager.prepareAndScanLocalUri(
                    context = context,
                    uri = uri,
                    displayName = uri.lastPathSegment ?: "plugin.zip"
                )
                busyEntryId = null
                when (prep) {
                    is PreparedPluginScan.Scanned -> {
                        statusBanner = null
                        pendingAntivirusScan = prep
                    }
                    is PreparedPluginScan.Error -> statusBanner = prep.message
                    else -> statusBanner = null
                }
            }
        }
    }

    val installedByRepo = remember(installedPlugins) {
        installedPlugins.filter { it.installed }
            .associateBy { it.definition.canonicalKey() }
    }

    val filteredEntries = remember(storeEntries, query, selectedFilter) {
        val q = query.trim().lowercase(Locale.ROOT)
        storeEntries.filter { entry ->
            when (selectedFilter) {
                StoreFilter.ALL -> true
                StoreFilter.HIGH_STARS -> entry.isHighTrustStars
                StoreFilter.ADB_MODULES -> entry.kind == PluginKind.ADB_MODULE
                StoreFilter.APK_PLUGINS -> entry.kind == PluginKind.COMPANION_APK
                StoreFilter.VERIFIED -> entry.verifiedByCurator
            }
        }.filter { entry ->
            if (q.isEmpty()) true
            else entry.name.lowercase(Locale.ROOT).contains(q) ||
                entry.description.lowercase(Locale.ROOT).contains(q) ||
                entry.repoFullName.lowercase(Locale.ROOT).contains(q) ||
                entry.category.lowercase(Locale.ROOT).contains(q)
        }
    }

    fun executeInstall(entry: StorePluginEntry) {
        if (busyEntryId != null) return
        busyEntryId = entry.id
        busyProgress = null
        busyStatus = "Downloading ${entry.name}..."
        statusBanner = "Downloading & scanning ${entry.name}..."
        scope.launch {
            val def = entry.toLabPluginDefinition()
            LabPluginStore.upsertCustom(context, def)
            val prep = LabPluginManager.prepareAndScanPlugin(
                context = context,
                plugin = def,
                onProgress = { busyProgress = it },
                onStatus = { msg ->
                    busyStatus = msg
                    statusBanner = msg
                }
            )
            busyEntryId = null
            busyProgress = null
            busyStatus = null
            when (prep) {
                is PreparedPluginScan.Scanned -> {
                    statusBanner = null
                    pendingAntivirusScan = prep
                }
                is PreparedPluginScan.FallbackBrowser -> {
                    statusBanner = null
                    moe.shizuku.manager.utils.CustomTabsHelper.launchUrlOrCopy(context, prep.url)
                }
                is PreparedPluginScan.InstalledDirectly -> {
                    statusBanner = prep.message
                    Toast.makeText(context, prep.message, Toast.LENGTH_LONG).show()
                }
                is PreparedPluginScan.Error -> {
                    statusBanner = prep.message
                    Toast.makeText(context, prep.message, Toast.LENGTH_LONG).show()
                }
            }
            installedPlugins = LabPluginManager.loadPlugins(context)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(ToolboxPalette.BgCanvas)) {
        TopAppBar(
            title = { Text("Labs Store") },
            windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = ToolboxPalette.BgCanvas,
                titleContentColor = ToolboxPalette.TextPrimary,
                navigationIconContentColor = ToolboxPalette.TextPrimary,
                actionIconContentColor = ToolboxPalette.TextPrimary
            ),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                IconButton(onClick = { showGuideDialog = true }) {
                    Icon(Icons.Outlined.Info, contentDescription = "Plugin maker, MCP & AI guide")
                }
                IconButton(onClick = { showUploadDialog = true }) {
                    Icon(Icons.Outlined.CloudUpload, contentDescription = "Upload plugin")
                }
                IconButton(onClick = { refreshAll() }, enabled = !loading) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh store")
                }
            }
        )

        if (loading) {
            OmniLinearProgress(progress = null, modifier = Modifier.fillMaxWidth())
        }

        Box(modifier = Modifier.weight(1f)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomPadding + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "store-safety-banner") {
                GlassPillSurface(
                    shape = RoundedCornerShape(22.dp),
                    containerColor = ToolboxPalette.PlugActiveBlueGrey.copy(alpha = 0.44f),
                    borderBrush = SolidColor(ToolboxPalette.Divider),
                    borderWidth = 0.85.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Security,
                            contentDescription = null,
                            tint = ToolboxPalette.TextPrimary
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Safety first: audit before installing",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Store plugins are sorted by GitHub stars. Prefer most-starred plugins, download the ZIP first, and ask an AI agent to check it before installing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ToolboxPalette.TextPrimary
                            )
                        }
                    }
                }
            }

            item(key = "store-actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OmniTonalButton(
                        enabled = busyEntryId == null,
                        onClick = {
                            zipPicker.launch(
                                arrayOf(
                                    "application/zip",
                                    "application/x-zip-compressed",
                                    "application/vnd.android.package-archive",
                                    "application/octet-stream"
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan ZIP / APK", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OmniOutlinedButton(
                        onClick = { showUploadDialog = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload Plugin", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(6.dp))
                OmniOutlinedButton(
                    enabled = !checkingUpdates,
                    onClick = {
                        checkingUpdates = true
                        statusBanner = "Checking updates from F-Droid, ShizuStore, awesome-shizuku & best_shizuku_apps..."
                        scope.launch {
                            val results = MultiSourceAppUpdateChecker.checkForUpdates(context, storeEntries)
                            checkingUpdates = false
                            statusBanner = if (results.any { it.isNewer }) {
                                "${results.count { it.isNewer }} update(s) available!"
                            } else {
                                "Checked ${results.size} indexed source match(es)."
                            }
                            updateMatches = results
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (checkingUpdates) "Checking F-Droid / ShizuStore / GitHub..." else "Check App Updates",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            statusBanner?.let { banner ->
                item(key = "store-status") {
                    GlassPillSurface(
                        containerColor = ToolboxPalette.ActivePillBg.copy(alpha = 0.56f),
                        borderBrush = SolidColor(ToolboxPalette.PlugActiveLight.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.ActivePillText,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            item(key = "store-search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ToolboxPalette.SocketHoleDark,
                        unfocusedContainerColor = ToolboxPalette.SocketHoleDark,
                        focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
                        unfocusedBorderColor = ToolboxPalette.Divider,
                        focusedTextColor = ToolboxPalette.TextPrimary,
                        unfocusedTextColor = ToolboxPalette.TextPrimary,
                        focusedPlaceholderColor = ToolboxPalette.TextSecondary,
                        unfocusedPlaceholderColor = ToolboxPalette.TextSecondary,
                        focusedLeadingIconColor = ToolboxPalette.TextSecondary,
                        unfocusedLeadingIconColor = ToolboxPalette.TextSecondary,
                        focusedTrailingIconColor = ToolboxPalette.TextSecondary,
                        unfocusedTrailingIconColor = ToolboxPalette.TextSecondary,
                        cursorColor = ToolboxPalette.SwitchOrange
                    ),
                    placeholder = { Text("Search Labs plugins, repos, or Shizuku apps") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    } else null
                )
            }

            item(key = "store-filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StoreFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ToolboxPalette.SocketHoleDark,
                                selectedContainerColor = ToolboxPalette.ActivePillBg,
                                labelColor = ToolboxPalette.TextSecondary,
                                selectedLabelColor = ToolboxPalette.ActivePillText
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedFilter == filter,
                                borderColor = ToolboxPalette.Divider,
                                selectedBorderColor = ToolboxPalette.ActivePillBg
                            ),
                            label = { Text(filter.label, maxLines = 1) }
                        )
                    }
                }
            }

            items(items = filteredEntries, key = { it.id }) { entry ->
                val def = entry.toLabPluginDefinition()
                val directPkgVersion = remember(entry.packageName, installedPlugins) {
                    val pkg = entry.packageName?.takeIf { it.isNotBlank() } ?: return@remember null
                    runCatching {
                        val info = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            context.packageManager.getPackageInfo(
                                pkg,
                                android.content.pm.PackageManager.PackageInfoFlags.of(0)
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            context.packageManager.getPackageInfo(pkg, 0)
                        }
                        info.versionName ?: "installed"
                    }.getOrNull()
                }
                val installedMatch = installedByRepo[def.canonicalKey()]
                    ?: installedPlugins.firstOrNull {
                        it.installed && (
                            (!entry.repoFullName.isBlank() &&
                                it.definition.githubRepo.equals(entry.repoFullName, ignoreCase = true)) ||
                                (!entry.moduleId.isNullOrBlank() &&
                                    it.definition.moduleId.equals(entry.moduleId, ignoreCase = true)) ||
                                (!entry.packageName.isNullOrBlank() &&
                                    it.definition.packageName.equals(entry.packageName, ignoreCase = true))
                            )
                    }
                    ?: directPkgVersion?.let { ver ->
                        LabPlugin(
                            definition = def,
                            installed = true,
                            enabled = true,
                            installedVersion = ver
                        )
                    }
                val isBusy = busyEntryId == entry.id
                val canSwipeDismiss = installedMatch != null && !isBusy && !LabPluginManager.isSystemPackage(context, installedMatch)

                if (canSwipeDismiss) {
                    val dismissState = rememberSwipeToDismissBoxState()
                    LaunchedEffect(dismissState.currentValue) {
                        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
                            val target = installedMatch ?: run {
                                dismissState.reset()
                                return@LaunchedEffect
                            }
                            hapticView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                            val undo = snackbarHostState.showSnackbar(
                                message = "Uninstall ${target.name}?",
                                actionLabel = "Undo",
                                withDismissAction = false,
                                duration = SnackbarDuration.Short
                            )
                            if (undo != SnackbarResult.ActionPerformed) {
                                val res = LabPluginManager.uninstallPlugin(context, target)
                                val msg = LabPluginManager.handleResultInUi(context, res, openWebUi)
                                if (!msg.isNullOrBlank()) statusBanner = msg
                                installedPlugins = LabPluginManager.loadPlugins(context)
                            }
                            dismissState.reset()
                        }
                    }
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        backgroundContent = {
                            Surface(
                                color = ToolboxPalette.SwitchOrange.copy(alpha = 0.22f),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .wrapContentSize(Alignment.CenterEnd)
                                    .padding(end = 24.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = "Uninstall",
                                        tint = ToolboxPalette.TextPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Uninstall",
                                        color = ToolboxPalette.TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        },
                    ) {
                            GlassPillSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                containerColor = ToolboxPalette.CardSurface,
                                borderBrush = SolidColor(ToolboxPalette.Divider),
                                borderWidth = 0.85.dp
                            ) {
                                PluginCardContent(
                                    entry = entry,
                                    installedMatch = installedMatch,
                                    isBusy = isBusy,
                    busyProgress = if (isBusy) busyProgress else null,
                    busyStatus = if (isBusy) busyStatus else null,
                                    onInstall = { pendingAuditEntry = entry },
                                    onLaunch = {
                                        val target = installedMatch ?: return@PluginCardContent
                                        scope.launch {
                                            val res = LabPluginManager.launchPlugin(context, target)
                                            val msg = LabPluginManager.handleResultInUi(context, res, openWebUi)
                                            if (!msg.isNullOrBlank()) {
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    onUninstall = {
                                        val target = installedMatch ?: return@PluginCardContent
                                        scope.launch {
                                            val res = LabPluginManager.uninstallPlugin(context, target)
                                            val msg = LabPluginManager.handleResultInUi(context, res, openWebUi)
                                            if (!msg.isNullOrBlank()) statusBanner = msg
                                            installedPlugins = LabPluginManager.loadPlugins(context)
                                        }
                                    }
                                )
                            }
                        }
                } else {
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        containerColor = ToolboxPalette.CardSurface,
                        borderBrush = SolidColor(ToolboxPalette.Divider),
                        borderWidth = 0.85.dp
                    ) {
                        PluginCardContent(
                            entry = entry,
                            installedMatch = installedMatch,
                            isBusy = isBusy,
                    busyProgress = if (isBusy) busyProgress else null,
                    busyStatus = if (isBusy) busyStatus else null,
                            onInstall = { pendingAuditEntry = entry },
                            onLaunch = {
                                val target = installedMatch ?: return@PluginCardContent
                                scope.launch {
                                    val res = LabPluginManager.launchPlugin(context, target)
                                    val msg = LabPluginManager.handleResultInUi(context, res, openWebUi)
                                    if (!msg.isNullOrBlank()) {
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onUninstall = {
                                val target = installedMatch ?: return@PluginCardContent
                                scope.launch {
                                    val res = LabPluginManager.uninstallPlugin(context, target)
                                    val msg = LabPluginManager.handleResultInUi(context, res, openWebUi)
                                    if (!msg.isNullOrBlank()) statusBanner = msg
                                    installedPlugins = LabPluginManager.loadPlugins(context)
                                }
                            }
                        )
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp)
        )
        }
    }

    pendingAuditEntry?.let { entry ->
        PluginSafetyAuditDialog(
            entry = entry,
            onDismiss = { pendingAuditEntry = null },
            onConfirmInstall = { executeInstall(entry) }
        )
    }

    pendingAntivirusScan?.let { scanned ->
        PluginAntivirusDialog(
            scanned = scanned,
            onDismiss = {
                scanned.stagedFile.delete()
                pendingAntivirusScan = null
            },
            onConfirmInstall = {
                pendingAntivirusScan = null
                busyEntryId = scanned.plugin.id
                statusBanner = "Installing ${scanned.plugin.name}..."
                scope.launch {
                    val result = LabPluginManager.installScannedFile(
                        context = context,
                        scanned = scanned,
                        allowUnsafeOverride = scanned.report.verdict == AntivirusVerdict.MALICIOUS,
                    ) { msg ->
                        statusBanner = msg
                    }
                    val msg = LabPluginManager.handleResultInUi(context, result, openWebUi)
                    statusBanner = msg
                    if (!msg.isNullOrBlank()) {
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                    // Check if this was a system installer confirmation needed
                    if (result is PluginOperationResult.NeedsUserAction) {
                        result.pendingPackageName?.let { pkgName ->
                            result.pendingPluginName?.let { pluginName ->
                                pendingSystemInstall = pkgName to pluginName
                                Log.d("LabsStoreScreen", "Pending system install: $pkgName ($pluginName)")
                            }
                        }
                        // Don't reload immediately - wait for user to confirm in system dialog
                        busyEntryId = null
                    } else {
                        busyEntryId = null
                        installedPlugins = LabPluginManager.loadPlugins(context)
                    }
                }
            }
        )
    }

    if (showGuideDialog) {
        LabsAiGuideDialog(
            onDismiss = { showGuideDialog = false },
            onOpenUploadPlugin = { showUploadDialog = true }
        )
    }

    if (showUploadDialog) {
        PluginUploadDialog(
            onDismiss = { showUploadDialog = false },
            onAddLocally = { def ->
                LabPluginStore.upsertCustom(context, def)
                Toast.makeText(context, "${def.name} added to Labs Plugins", Toast.LENGTH_SHORT).show()
                refreshAll()
            }
        )
    }

    updateMatches?.let { matches ->
        AlertDialog(
            onDismissRequest = { updateMatches = null },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = { Text("App Updates (4 Sources)") },
            text = {
                if (matches.isEmpty()) {
                    Text(
                        text = "No matching installed apps found in F-Droid, ShizuStore, awesome-shizuku, or best_shizuku_apps.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        matches.take(12).forEach { match ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (match.isNewer) {
                                    ToolboxPalette.ActivePillBg.copy(alpha = 0.6f)
                                } else {
                                    ToolboxPalette.SocketHoleDark
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = match.appName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${match.sourceName} · ${match.installedVersionName} → ${match.latestVersionLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ToolboxPalette.TextSecondary
                                        )
                                    }
                                    OmniTonalButton(
                                        onClick = {
                                            moe.shizuku.manager.utils.CustomTabsHelper.launchUrlOrCopy(context, match.updateUrl)
                                        }
                                    ) {
                                        Text(if (match.isNewer) "Update" else "Open", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                OmniOutlinedButton(onClick = { updateMatches = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun PluginCardContent(
    entry: StorePluginEntry,
    installedMatch: LabPlugin?,
    isBusy: Boolean,
    busyProgress: Float? = null,
    busyStatus: String? = null,
    onInstall: () -> Unit,
    onLaunch: () -> Unit,
    onUninstall: () -> Unit,
) {
    val hapticView = LocalView.current
    Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.verifiedByCurator) {
                        Icon(
                            imageVector = Icons.Outlined.Verified,
                            contentDescription = "Verified",
                            modifier = Modifier.size(16.dp),
                            tint = ToolboxPalette.PlugActiveLight
                        )
                    }
                }
                Text(
                    text = "${entry.repoFullName.ifBlank { entry.author }} • ${
                        if (entry.kind == PluginKind.ADB_MODULE) "ADB Module" else "Plugin APK"
                    }",
                    style = MaterialTheme.typography.labelSmall,
                    color = ToolboxPalette.TextSecondary
                )
            }

            GlassPillSurface(
                containerColor = if (entry.isHighTrustStars) {
                    ToolboxPalette.ActivePillBg
                } else {
                    ToolboxPalette.SocketHoleDark
                },
                borderBrush = SolidColor(
                    if (entry.isHighTrustStars) {
                        ToolboxPalette.ActivePillBg
                    } else {
                        ToolboxPalette.Divider
                    }
                ),
                borderWidth = 0.75.dp,
                shape = RoundedCornerShape(999.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = ToolboxPalette.PlugActiveLight
                    )
                    Text(
                        text = entry.stars.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (entry.description.isNotBlank()) {
            Text(
                text = entry.description,
                style = MaterialTheme.typography.bodySmall,
                color = ToolboxPalette.TextSecondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isBusy) {
                val animatedProg by animateFloatAsState(
                    targetValue = (busyProgress ?: 0f).coerceIn(0f, 1f),
                    animationSpec = tween(durationMillis = 150),
                    label = "storeEntryDownloadProgress"
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = busyStatus ?: "Downloading...",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.PlugActiveLight,
                            modifier = Modifier.weight(1f)
                        )
                        busyProgress?.let { prog ->
                            Text(
                                text = "${(prog * 100).toInt().coerceIn(0, 100)}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ToolboxPalette.PlugActiveLight
                            )
                        }
                    }
                    if (busyProgress != null) {
                        OmniLinearProgress(progress = animatedProg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    } else {
                        OmniLinearProgress(
                            progress = null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            } else if (installedMatch != null) {
                OmniTonalButton(onClick = {
                    hapticView.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                    onLaunch()
                }) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open")
                }
                OmniOutlinedButton(onClick = {
                    hapticView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    onUninstall()
                }) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Uninstall")
                }
            } else {
                OmniTonalButton(onClick = {
                    hapticView.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                    onInstall()
                }) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Audit & Install")
                }
            }
        }
    }
}
