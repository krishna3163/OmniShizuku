package moe.shizuku.manager.module

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.WebView
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Image
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.BitmapFactory
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.authorization.AuthorizationManager
import moe.shizuku.manager.module.postinstall.AppLaunchManager
import moe.shizuku.manager.module.postinstall.InstalledPackageDetector
import moe.shizuku.manager.module.postinstall.PostInstallActionResolver
import moe.shizuku.manager.module.postinstall.PostInstallActionType
import moe.shizuku.manager.module.postinstall.StoreInstallationState
import moe.shizuku.manager.module.postinstall.StorePackageType
import moe.shizuku.manager.ui.component.rowKey
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.ui.component.CollapsingScrollHeader
import moe.shizuku.manager.ui.component.rememberScrollHeaderExpanded
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.components.actions.OmniTonalButton
import moe.shizuku.manager.ui.components.communication.OmniEmptyState
import moe.shizuku.manager.ui.components.communication.OmniLoadingState
import moe.shizuku.manager.ui.components.communication.OmniStatusBadge
import moe.shizuku.manager.ui.components.communication.OmniStatusTone
import moe.shizuku.manager.ui.components.containment.OmniConfirmDialog
import moe.shizuku.manager.ui.components.containment.OmniExpressiveCard
import moe.shizuku.manager.ui.components.containment.OmniFilledCard
import moe.shizuku.manager.ui.theme.OmniShapes
import moe.shizuku.manager.ui.theme.OmniSpacing

@Composable
fun StoreCategoryView(
    slugs: List<String>,
    websiteUrl: String? = null,
    disclaimerText: String? = null,
    emptyMessage: String = "No items found.",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember(slugs) { mutableStateOf<List<StoreCategoryItem>>(emptyList()) }
    var loading by remember(slugs) { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedChannel by remember { mutableStateOf(StoreChannel.ALL) }
    var sortOption by remember { mutableStateOf(StoreSortOption.POPULAR) }
    var selectedItem by remember { mutableStateOf<StoreCategoryItem?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var installedModuleIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var disclaimerDismissed by remember(disclaimerText) {
        val prefs = context.getSharedPreferences("store_prefs", android.content.Context.MODE_PRIVATE)
        mutableStateOf(disclaimerText == null || prefs.getBoolean("ax_disclaimer_seen", false))
    }

    if (!disclaimerDismissed && !disclaimerText.isNullOrBlank()) {
        val acknowledgeDisclaimer = {
            context.getSharedPreferences("store_prefs", android.content.Context.MODE_PRIVATE)
                .edit().putBoolean("ax_disclaimer_seen", true).apply()
            disclaimerDismissed = true
        }
        OmniConfirmDialog(
            title = "Disclaimer",
            message = disclaimerText,
            confirmLabel = "I Understand",
            dismissLabel = "Close",
            onConfirm = acknowledgeDisclaimer,
            onDismiss = acknowledgeDisclaimer
        )
    }

    fun load(force: Boolean = false) {
        scope.launch {
            loading = true
            val merged = slugs.flatMap { MagiskModuleStore.fetchCategory(it, forceRefresh = force, context = context) }
                .distinctBy { it.id }
            installedModuleIds = withContext(Dispatchers.IO) {
                runCatching { AdbModuleManager.listModules(context).map { it.id.lowercase() }.toSet() }
                    .getOrDefault(emptySet())
            }
            items = merged
            loading = false
        }
    }

    LaunchedEffect(slugs) { load() }

    fun startInAppInstall(item: StoreCategoryItem) {
        selectedItem = null
        val isAxStore = slugs.contains(MagiskModuleStore.CAT_AXMANAGER_PLUGIN)
        AdbModuleManager.launchInstallFromUrl(
            context = context,
            title = item.title,
            zipUrl = item.link,
            axManagerSource = isAxStore
        ) { res ->
            res.onSuccess { installed ->
                StoreHistoryStore.record(
                    context = context,
                    title = installed.name,
                    targetId = installed.id,
                    storeName = slugs.firstOrNull() ?: "Module Store",
                    version = installed.version ?: "latest",
                    status = "Installed",
                    backend = "In-App"
                )
                installedModuleIds = installedModuleIds + installed.id.lowercase()
            }.onFailure { err ->
                StoreHistoryStore.record(
                    context = context,
                    title = item.title,
                    targetId = item.id.toString(),
                    storeName = slugs.firstOrNull() ?: "Module Store",
                    version = "latest",
                    status = "Failed: ${err.message ?: "error"}",
                    backend = "In-App"
                )
            }
        }
    }

    selectedItem?.let { item ->
        val isDirectZip = AxCatalogReliability.isDirectPluginZipUrl(item.link)
        val openExternal: () -> Unit = {
            StoreHistoryStore.record(
                context = context,
                title = item.title,
                targetId = item.id.toString(),
                storeName = slugs.firstOrNull() ?: "Module Store",
                version = "latest",
                status = "Opened in browser",
                backend = "External Link"
            )
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.link)))
            }
        }
        StoreItemDetailDialog(
            item = item,
            onDismiss = { selectedItem = null },
            onInstallOrUpdate = if (isDirectZip) { { startInAppInstall(item) } } else openExternal,
            onOpenLink = openExternal
        )
    }

    if (showHistory) {
        StoreInstallHistorySheet(onDismiss = { showHistory = false })
    }

    val useSmartCategories = slugs.size <= 1
    fun categoryFor(item: StoreCategoryItem): String {
        if (!useSmartCategories) {
            return item.categorySlug.replace('-', ' ').replaceFirstChar { c -> c.uppercase() }
        }
        val haystack = "${item.title} ${item.summary}".lowercase()
        return when {
            listOf("game", "gaming", "fps", "120hz", "codm", "bgmi", "pubg", "driver", "gpu", "render").any { it in haystack } -> "Gaming"
            listOf("battery", "power", "charge", "doze", "saver", "thermal", "cool").any { it in haystack } -> "Battery"
            listOf("audio", "sound", "dolby", "bass", "eq", "mic", "speaker").any { it in haystack } -> "Audio"
            listOf("display", "screen", "refresh", "hz", "amoled", "color", "font", "ui", "theme").any { it in haystack } -> "Display"
            listOf("network", "wifi", "dns", "ping", "5g", "lte", "ims", "volte", "signal").any { it in haystack } -> "Network"
            listOf("boost", "perf", "ram", "cpu", "tweaks", "kernel", "smooth", "speed", "optimi").any { it in haystack } -> "Performance"
            else -> item.categorySlug.replace('-', ' ').replaceFirstChar { c -> c.uppercase() }
        }
    }

    val categories = remember(items, useSmartCategories) {
        val derived = items.map { categoryFor(it) }.distinct().sorted()
        listOf("All") + derived
    }

    val filtered = remember(items, query, selectedCategory, selectedChannel, sortOption, installedModuleIds, useSmartCategories) {
        val indexed = items.mapIndexed { idx, item -> idx to item }
        val matching = indexed.filter { (_, item) ->
            val qOk = query.isBlank() ||
                item.title.contains(query, true) ||
                item.summary.contains(query, true) ||
                item.categorySlug.contains(query, true)
            val catOk = selectedCategory == "All" || categoryFor(item) == selectedCategory
            val channelOk = selectedChannel == StoreChannel.ALL || inferStoreChannel(item) == selectedChannel
            qOk && catOk && channelOk
        }
        val sorted = when (sortOption) {
            StoreSortOption.POPULAR -> matching.sortedWith(
                compareByDescending<Pair<Int, StoreCategoryItem>> { (_, item) ->
                    AxCatalogReliability.isDirectPluginZipUrl(item.link)
                }.thenByDescending { (_, item) ->
                    installedModuleIds.any { id -> item.title.contains(id, true) }
                }.thenByDescending { (_, item) ->
                    item.summary.length
                }
            )
            StoreSortOption.NAME -> matching.sortedBy { (_, item) -> item.title.lowercase() }
            StoreSortOption.RECENT -> matching.sortedWith(
                compareByDescending<Pair<Int, StoreCategoryItem>> { (_, item) ->
                    extractVersionRank(item)
                }.thenByDescending { (idx, _) -> idx }
            )
            StoreSortOption.INSTALLED -> matching.sortedWith(
                compareByDescending<Pair<Int, StoreCategoryItem>> { (_, item) ->
                    installedModuleIds.any { id -> item.title.contains(id, true) }
                }.thenBy { (_, item) -> item.title.lowercase() }
            )
        }
        sorted.map { it.second }
    }

    LaunchedEffect(categories) {
        if (selectedCategory !in categories) {
            selectedCategory = "All"
        }
    }

    val listState = rememberLazyListState()
    val headerExpanded = rememberScrollHeaderExpanded(
        listState = listState,
        forceExpanded = query.isNotBlank()
    )

    Column(modifier = modifier.fillMaxSize()) {
        CollapsingScrollHeader(visible = headerExpanded) {
        UnifiedStoreControlsHeader(
            storeTitle = if (slugs.contains(MagiskModuleStore.CAT_AXMANAGER_PLUGIN)) "AxManager Plugin Store" else "ADB & Magisk Module Store",
            subtitle = "${filtered.size} item(s) available",
            searchQuery = query,
            onSearchChange = { query = it },
            categories = categories,
            selectedCategory = selectedCategory,
            onSelectCategory = { selectedCategory = it },
            selectedChannel = selectedChannel,
            onSelectChannel = { selectedChannel = it },
            sortOption = sortOption,
            onSelectSort = { sortOption = it },
            updatableCount = 0,
            checkingUpdates = loading,
            onCheckUpdates = { load(force = true) },
            onShowHistory = { showHistory = true }
        )
        }
        if (!disclaimerText.isNullOrBlank()) {
            Text(
                text = disclaimerText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        if (loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                OmniLoadingState(message = "Loading store catalog...")
            }
        } else if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                OmniEmptyState(
                    title = "Nothing here yet",
                    description = emptyMessage,
                    actionLabel = "Refresh",
                    onAction = { load(force = true) }
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = OmniSpacing.ScreenHorizontal, end = OmniSpacing.ScreenHorizontal, top = OmniSpacing.Sm, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(OmniSpacing.Md)
            ) {
                items(filtered, key = { it.id }) { item ->
                    val matchedModuleId = installedModuleIds.firstOrNull { id -> item.title.contains(id, true) }
                    val pkgType = when {
                        item.categorySlug == MagiskModuleStore.CAT_AXMANAGER_PLUGIN -> StorePackageType.AX_PLUGIN_INTERNAL
                        item.categorySlug == MagiskModuleStore.CAT_ROOT_MODULES -> StorePackageType.MAGISK_MODULE
                        else -> StorePackageType.ROOT_MODULE
                    }
                    val resolvedState = if (matchedModuleId != null) {
                        val companionState = InstalledPackageDetector.resolveApkState(context, matchedModuleId)
                        if (companionState is StoreInstallationState.InstalledLaunchable) {
                            companionState
                        } else {
                            StoreInstallationState.InstalledModule(
                                moduleId = matchedModuleId,
                                packageType = pkgType,
                                requiresReboot = pkgType == StorePackageType.MAGISK_MODULE
                            )
                        }
                    } else {
                        StoreInstallationState.NotInstalled
                    }
                    val postAction = PostInstallActionResolver.resolve(resolvedState)
                    val unified = UnifiedStoreItem(
                        id = item.id.toString(),
                        title = item.title,
                        developer = item.summary.substringBefore(" · ").ifBlank { "Community" },
                        summary = item.summary,
                        category = categoryFor(item),
                        compatibility = if (item.categorySlug == MagiskModuleStore.CAT_ROOT_MODULES) "Root / Magisk / KernelSU" else "Shizuku / ADB",
                        iconUrl = item.imageUrl,
                        projectUrl = item.link,
                        channel = inferStoreChannel(item),
                        installed = matchedModuleId != null
                    )
                    UnifiedStoreItemCard(
                        item = unified,
                        onOpenDetails = { selectedItem = item },
                        onInstallOrUpdate = {
                            when (postAction.type) {
                                PostInstallActionType.OPEN ->
                                    postAction.targetPackage?.let { AppLaunchManager.launchApp(context, it) }
                                PostInstallActionType.APP_INFO ->
                                    postAction.targetPackage?.let { AppLaunchManager.openAppInfo(context, it) }
                                PostInstallActionType.MANAGE,
                                PostInstallActionType.REBOOT_REQUIRED -> selectedItem = item
                                else -> {
                                    if (AxCatalogReliability.isDirectPluginZipUrl(item.link)) {
                                        startInAppInstall(item)
                                    } else {
                                        selectedItem = item
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

private val DETAIL_IMG_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""<img[^>]+(?:data-src|src)=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
}
private val DETAIL_VERSION_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""(?i)Version\s*\n+\s*([^\n]+)""")
}
private val DETAIL_SIZE_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""(?i)Size\s*\n+\s*([^\n]+)""")
}
private val DETAIL_UPDATED_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""(?i)Updated\s*\n+\s*([^\n]+)""")
}
private val DETAIL_AUTHOR_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""(?i)\bby\s+(@?[A-Za-z0-9_.-]+)""")
}

@Composable
fun StoreItemDetailDialog(
    item: StoreCategoryItem,
    onDismiss: () -> Unit,
    onInstallOrUpdate: () -> Unit = {},
    onOpenLink: () -> Unit
) {
    var loadedHtml by remember(item.link) { mutableStateOf(item.contentHtml) }
    var loadingDetail by remember(item.link) { mutableStateOf(item.contentHtml.isBlank()) }

    LaunchedEffect(item.link) {
        if (loadedHtml.isBlank()) {
            loadingDetail = true
            loadedHtml = MagiskModuleStore.fetchPostHtml(item.link)
            loadingDetail = false
        }
    }

    val sanitizedHtml = remember(loadedHtml) { sanitizeStoreDescription(loadedHtml) }
    val cleanNotes = remember(sanitizedHtml, item.summary) {
        sanitizedHtml.ifBlank { sanitizeStoreDescription(item.summary) }
    }
    val photos = remember(loadedHtml) {
        DETAIL_IMG_REGEX
            .findAll(loadedHtml)
            .map { it.groupValues[1].trim() }
            .filterNot {
                it.contains("shields.io", true) ||
                    it.contains("gravatar.com", true) ||
                    it.contains("badge", true) ||
                    it.endsWith(".svg", true)
            }
            .distinct()
            .take(6)
            .toList()
    }
    val metaVersion = remember(sanitizedHtml) {
        DETAIL_VERSION_REGEX.find(sanitizedHtml)?.groupValues?.get(1)?.trim()
    }
    val metaSize = remember(sanitizedHtml) {
        DETAIL_SIZE_REGEX.find(sanitizedHtml)?.groupValues?.get(1)?.trim()
    }
    val metaUpdated = remember(sanitizedHtml) {
        DETAIL_UPDATED_REGEX.find(sanitizedHtml)?.groupValues?.get(1)?.trim()
    }
    val metaAuthor = remember(sanitizedHtml, item.summary) {
        DETAIL_AUTHOR_REGEX.find(sanitizedHtml)?.groupValues?.get(1)
            ?: item.summary.substringBefore(" · ").ifBlank { "Community" }
    }

    val unified = UnifiedStoreItem(
        id = item.id.toString(),
        title = item.title,
        developer = metaAuthor,
        summary = if (loadingDetail && cleanNotes.isBlank()) "Loading module details..." else cleanNotes,
        category = item.categorySlug.replace('-', ' '),
        version = metaVersion,
        sizeLabel = metaSize,
        updatedAt = metaUpdated,
        compatibility = if (item.categorySlug == MagiskModuleStore.CAT_ROOT_MODULES) "Root / Magisk / KernelSU" else "Shizuku / AxManager / ADB",
        iconUrl = item.imageUrl,
        screenshotUrls = photos,
        projectUrl = item.link
    )

    UnifiedStoreDetailSheet(
        item = unified,
        onDismiss = onDismiss,
        onInstallOrUpdate = onInstallOrUpdate,
        onReinstall = onInstallOrUpdate,
        onUninstallConfirmed = onDismiss,
        onOpenExternal = onOpenLink
    )
}

@Composable
fun ShizukuAuthorizedAppsView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val pm = context.packageManager
    val scope = rememberCoroutineScope()
    var packages by remember { mutableStateOf<List<android.content.pm.PackageInfo>>(emptyList()) }
    var packageLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var updatableByPkg by remember { mutableStateOf<Map<String, moe.shizuku.manager.feature.plugin.LabPlugin>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var serviceRunning by remember { mutableStateOf(false) }
    var checkingUpdates by remember { mutableStateOf(false) }

    suspend fun refreshAuthorizedAndUpdates(forceRemote: Boolean) {
        val (running, pkgs, labels) = withContext(Dispatchers.IO) {
            val isRunning = ShizukuStateMachine.isRunning()
            val list = if (!isRunning) {
                emptyList()
            } else {
                runCatching { AuthorizationManager.getPackages() }
                    .getOrDefault(emptyList())
                    .filterNot { it.packageName == moe.shizuku.manager.dolphy.DOLPHY_COMPANION_PACKAGE }
                    .distinctBy { it.packageName to it.applicationInfo?.uid }
            }
            val resolvedLabels = list.associate { pi ->
                pi.rowKey() to moe.shizuku.manager.ui.component.AppIconCache.getLabel(pm, pi)
            }
            Triple(isRunning, list, resolvedLabels)
        }
        serviceRunning = running
        val plugins = withContext(Dispatchers.IO) {
            moe.shizuku.manager.feature.plugin.LabPluginManager.loadPlugins(context)
        }
        if (forceRemote) {
            withContext(Dispatchers.IO) {
                runCatching {
                    moe.shizuku.manager.feature.plugin.PluginUpdateStore.checkForUpdates(context, plugins)
                }
            }
        }
        val updatesMap = plugins.mapNotNull { plugin ->
            val pkg = plugin.definition.packageName ?: return@mapNotNull null
            if (moe.shizuku.manager.feature.plugin.PluginUpdateStore.isUpdateAvailable(context, plugin.id)) {
                pkg to plugin
            } else null
        }.toMap()
        packages = pkgs
        packageLabels = labels
        updatableByPkg = updatesMap
    }

    LaunchedEffect(Unit) {
        loading = true
        refreshAuthorizedAndUpdates(forceRemote = false)
        loading = false
    }

    if (loading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            OmniLoadingState(message = "Loading authorized apps...")
        }
    } else if (packages.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(OmniSpacing.Xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            Spacer(Modifier.height(48.dp))

            OmniExpressiveCard(
                modifier = Modifier.fillMaxWidth(),
                shape = OmniShapes.ExtraLarge
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(OmniSpacing.Xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(OmniSpacing.Md)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Extension,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )

                    Text(
                        text = if (serviceRunning)
                            "No authorized apps yet"
                        else
                            "Shizuku isn't running",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )

                    Text(
                        text = if (serviceRunning)
                            "Apps that request Shizuku permission will appear here."
                        else
                            "Start the Shizuku service from the Home screen to manage authorized apps.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OmniTonalButton(
                        onClick = {
                            scope.launch {
                                loading = true
                                refreshAuthorizedAndUpdates(forceRemote = false)
                                loading = false
                            }
                        }
                    ) {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = null
                        )
                        Spacer(Modifier.size(8.dp))
                        Text("Refresh")
                    }
                }
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            item(key = "auth_updates_header") {
                OmniFilledCard(
                    shape = OmniShapes.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = OmniSpacing.Md, vertical = OmniSpacing.Xs)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = OmniSpacing.Lg, vertical = OmniSpacing.Md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(OmniSpacing.Xs)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(OmniSpacing.Sm)
                            ) {
                                Text(
                                    text = "Authorized Apps & Updates",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (updatableByPkg.isNotEmpty()) {
                                    OmniStatusBadge(
                                        label = "${updatableByPkg.size} update(s)",
                                        tone = OmniStatusTone.WARNING
                                    )
                                }
                            }
                            Text(
                                text = if (updatableByPkg.isEmpty()) {
                                    "${packages.size} authorized • Tap check for plugin/app updates"
                                } else {
                                    "${packages.size} authorized • Updates ready"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OmniTextButton(
                            enabled = !checkingUpdates,
                            onClick = {
                                scope.launch {
                                    checkingUpdates = true
                                    refreshAuthorizedAndUpdates(forceRemote = true)
                                    checkingUpdates = false
                                }
                            }
                        ) {
                            Text(if (checkingUpdates) "Checking..." else "Check Updates")
                        }
                    }
                }
            }

            if (updatableByPkg.isNotEmpty()) {
                updatableByPkg.values.forEach { plugin ->
                    item(key = "update_${plugin.id}") {
                        OmniExpressiveCard(
                            shape = OmniShapes.CardCompact,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = OmniSpacing.Md, vertical = OmniSpacing.Xs)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(OmniSpacing.Md),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(OmniSpacing.Xs)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(OmniSpacing.Sm)
                                    ) {
                                        Text(
                                            text = plugin.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        OmniStatusBadge(
                                            label = "Update",
                                            tone = OmniStatusTone.INFO
                                        )
                                    }
                                    Text(
                                        text = plugin.definition.packageName.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OmniTonalButton(
                                    onClick = {
                                        scope.launch {
                                            val prep = moe.shizuku.manager.feature.plugin.LabPluginManager
                                                .prepareAndScanPlugin(context, plugin.definition) {}
                                            if (prep is moe.shizuku.manager.feature.plugin.PreparedPluginScan.Scanned) {
                                                moe.shizuku.manager.feature.plugin.LabPluginManager
                                                    .installScannedFile(context, prep, false) {}
                                                refreshAuthorizedAndUpdates(forceRemote = false)
                                            } else if (prep is moe.shizuku.manager.feature.plugin.PreparedPluginScan.FallbackBrowser) {
                                                moe.shizuku.manager.utils.CustomTabsHelper.launchUrlOrCopy(context, prep.url)
                                            }
                                        }
                                    }
                                ) {
                                    Text("Update")
                                }
                            }
                        }
                    }
                }
            }

            items(packages, key = { it.rowKey() }) { pi ->
                val appInfo = pi.applicationInfo
                val label = packageLabels[pi.rowKey()]
                    ?: appInfo?.nonLocalizedLabel?.toString()?.takeIf { it.isNotBlank() }
                    ?: pi.packageName
                var granted by remember(pi.rowKey()) {
                    mutableStateOf(
                        appInfo != null && AuthorizationManager.granted(pi.packageName, appInfo.uid)
                    )
                }
                ListItem(
                    leadingContent = {
                        if (appInfo != null) {
                            AppIcon(pi = pi, size = 40.dp)
                        }
                    },
                    headlineContent = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(pi.packageName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingContent = {
                        Switch(
                            checked = granted,
                            onCheckedChange = { checked ->
                                if (appInfo != null) {
                                    scope.launch(Dispatchers.IO) {
                                        if (checked) AuthorizationManager.grant(pi.packageName, appInfo.uid)
                                        else AuthorizationManager.revoke(pi.packageName, appInfo.uid)
                                    }
                                    granted = checked
                                }
                            }
                        )
                    }
                )
            }
        }
    }
}

private val VERSION_NUMBER_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""(?i)\bv?(\d+)(?:\.(\d+))?(?:\.(\d+))?""")
}

private fun inferStoreChannel(item: StoreCategoryItem): StoreChannel {
    val haystack = "${item.title} ${item.summary} ${item.link}".lowercase()
    return when {
        listOf("alpha", "nightly", "canary", "-dev", " dev ", "dev build").any { it in haystack } -> StoreChannel.DEV
        listOf("beta", "-beta").any { it in haystack } -> StoreChannel.BETA
        listOf("pre-release", "prerelease", "preview", " rc", "-rc").any { it in haystack } -> StoreChannel.PRE_RELEASE
        else -> StoreChannel.STABLE
    }
}

private fun extractVersionRank(item: StoreCategoryItem): Long {
    val match = VERSION_NUMBER_REGEX.find("${item.title} ${item.summary}") ?: return 0L
    val major = match.groupValues.getOrNull(1)?.toLongOrNull() ?: 0L
    val minor = match.groupValues.getOrNull(2)?.toLongOrNull() ?: 0L
    val patch = match.groupValues.getOrNull(3)?.toLongOrNull() ?: 0L
    return (major.coerceAtMost(9999L) * 1_000_000L) +
        (minor.coerceAtMost(999L) * 1_000L) +
        patch.coerceAtMost(999L)
}
