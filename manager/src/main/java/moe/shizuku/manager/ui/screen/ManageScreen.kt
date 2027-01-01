package moe.shizuku.manager.ui.screen

import moe.shizuku.manager.ui.components.actions.OmniTextButton

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.Log
import moe.shizuku.manager.ui.component.televisionTextInput
import moe.shizuku.manager.ui.theme.OmniTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxActions
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.AppConstants
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TopAppBar
import moe.shizuku.manager.ui.component.RefreshBox
import moe.shizuku.manager.ui.component.TelevisionRefreshButton
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.manage.AppAudit
import moe.shizuku.manager.manage.AppOp
import moe.shizuku.manager.manage.InstalledPackages
import moe.shizuku.manager.manage.OpMode
import moe.shizuku.manager.manage.PackageTools
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.ui.component.AppFilterChip
import moe.shizuku.manager.ui.component.appLabel
import moe.shizuku.manager.ui.component.packageLine
import moe.shizuku.manager.ui.component.rowKey
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.ui.component.AppRowLine
import moe.shizuku.manager.ui.component.AppStatusChips
import moe.shizuku.manager.ui.component.CollapsingScrollHeader
import moe.shizuku.manager.ui.component.ScrollToTopButton
import moe.shizuku.manager.ui.component.rememberScrollHeaderExpanded
import moe.shizuku.manager.ui.component.CenteredMessage
import moe.shizuku.manager.ui.component.ChipEmphasis
import moe.shizuku.manager.ui.component.SegmentedCard
import moe.shizuku.manager.ui.component.SegmentedListItem
import moe.shizuku.manager.ui.component.StatusChip

/** Which slice of the installed apps to list. */
enum class ManageFilter {
    ALL,

    /** Apps the user brought, which are the safe ones to change. */
    USER,

    /** Apps that came with the system image, where changing anything is riskier. */
    SYSTEM,

    /**
     * Apps that are installed but not running: disabled with the package manager, or
     * suspended. Both mean the same thing to whoever is looking for them here.
     */
    DISABLED,

    /**
     * Apps with no launcher entry, so they never appear in the app drawer services,
     * system pieces and background components. The same meaning the Apps tab gives it.
     */
    HIDDEN,

    /** Apps with a process alive right now, read from the shell's process list. */
    RUNNING,

    /** Apps installed in /system/priv-app, which hold permissions no ordinary app can. */
    PRIVILEGED,

    /** Apps holding overlay, notification listener or accessibility access. */
    SPECIAL
}

enum class SortOrder {
    /** Most recently installed first: when the app first appeared on the device. */
    RECENTLY_INSTALLED,

    /** Most recently updated first: when the APK last changed. */
    RECENTLY_UPDATED,

    ALPHABETICAL
}

/**
 * The Manage tab: every installed app, and behind each one the things that are normally
 * only reachable from a computer system permissions, app ops, run state and battery
 * policy.
 *
 * Unlike the Apps tab this list is read straight from the local package manager, so it
 * works with Shizuku stopped; only the rows that change something need the server, and
 * they say so instead of failing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageScreen(
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val pm = context.packageManager
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<PackageInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    // Pull-to-refresh. While this is set the list is being read again behind the rows
    // already on screen, so the gesture's own indicator stands in for the page spinner
    // and the list never blinks back to blank.
    var refreshing by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(SortOrder.ALPHABETICAL) }
    var sortMenu by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(ManageFilter.ALL) }
    // The open app is remembered across rotation, like the tab itself: coming back should
    // not drop you out of the app you were reading.
    var openPackage by rememberSaveable { mutableStateOf<String?>(null) }
    // Bumped whenever something changed, to re-read the list (a removed app belongs under
    // a different filter afterwards).
    var version by remember { mutableIntStateOf(0) }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    // The audit and its app rows share this screen's navigation, so opening an app from the
    // audit lands on the same detail page the list uses.
    var auditOpen by rememberSaveable { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedOpName by rememberSaveable { mutableStateOf<String?>(null) }
    var runningPackages by remember { mutableStateOf<Set<String>?>(null) }
    var privilegedPackages by remember { mutableStateOf(emptySet<String>()) }
    var specialPackages by remember { mutableStateOf(emptySet<String>()) }
    val selectedPackages = remember { mutableStateListOf<String>() }
    val batchOps = remember { PackageTools.supportedOps() }
    var selectedBatchOp by remember { mutableStateOf(batchOps.firstOrNull()) }
    var selectedBatchMode by remember { mutableStateOf(OpMode.ALLOW) }
    var showBatchDialog by remember { mutableStateOf(false) }
    var showBatchConfirm by remember { mutableStateOf(false) }
    var batchRunning by remember { mutableStateOf(false) }
    var batchMessage by remember { mutableStateOf<String?>(null) }

    fun toggleSelected(packageName: String) {
        if (packageName in selectedPackages) selectedPackages.remove(packageName)
        else selectedPackages.add(packageName)
    }

    fun applyBatchOp() {
        val op = selectedBatchOp ?: return
        if (selectedPackages.isEmpty() || batchRunning) return
        val targets = selectedPackages.toList()
        val mode = selectedBatchMode
        batchRunning = true
        batchMessage = null
        scope.launch {
            val results = withContext(Dispatchers.IO) {
                targets.map { packageName ->
                    packageName to runCatching {
                        PackageTools.setOp(context, packageName, op.name, mode)
                    }.getOrDefault(false)
                }
            }
            val succeeded = results.count { it.second }
            batchMessage = "$succeeded of ${targets.size} apps updated"
            batchRunning = false
            selectedPackages.clear()
            selectionMode = false
            version++
        }
    }

    // Which version the list has been read for, so that opening this screen twice cannot read
    // it twice: the second read would put the cost back on a screen that already has an
    // answer.
    var loadedFor by remember { mutableIntStateOf(-1) }

    // Reading every installed package, and then asking about each one, is the most expensive
    // thing this app does, which is why it happens on open rather than for a page nobody asked
    // for: this screen is a tile on the Labs tab, so it exists only once somebody opened it,
    // and the placeholder rows stand in while it reads.
    LaunchedEffect(version, refreshKey) {
        // A pull starts from a list that is already on screen, so it is the one case that
        // skips the guard: reading again is the whole point of the gesture. Every other
        // trigger still waits until its version is the one that was read.
        if (!refreshing && loadedFor == version) return@LaunchedEffect

        loading = true
        Log.d(AppConstants.TAG, "Manage: reading the installed packages")
        apps = withContext(Dispatchers.IO) {
            InstalledPackages.all(context, 0)
                .filter { it.applicationInfo?.let { info -> (info.flags and ApplicationInfo.FLAG_INSTALLED) != 0 } == true }
                .distinctBy { it.packageName }
        }
        loadedFor = version
        loading = false
        refreshing = false
    }

    // An app that is no longer installed keeps its row but has no application record, so it
    // belongs to neither half it stays reachable through All, where its row says so.
    val systemPackages = remember(apps) {
        apps.filter { (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM != 0 }
            .map { it.packageName }.toSet()
    }
    val userPackages = remember(apps, systemPackages) {
        apps.filter { it.applicationInfo != null && it.packageName !in systemPackages }
            .map { it.packageName }.toSet()
    }
    val disabledPackages = remember(apps) {
        apps.filter {
            val ai = it.applicationInfo ?: return@filter false
            !ai.enabled || (ai.flags and ApplicationInfo.FLAG_SUSPENDED) != 0
        }.map { it.packageName }.toSet()
    }
    val removedPackages = remember(apps) {
        apps.filter { it.applicationInfo == null }.map { it.packageName }.toSet()
    }

    // Worked out off the main thread, and once per loaded list: it is a package manager
    // question per app, and the chip needs its size before anyone picks it.
    var launcherless by remember { mutableStateOf(emptySet<String>()) }
    var derivedFor by remember { mutableIntStateOf(-1) }
    LaunchedEffect(apps, version) {
        if (apps.isEmpty()) {
            launcherless = emptySet()
            return@LaunchedEffect
        }
        if (derivedFor == version) return@LaunchedEffect
        val derived = withContext(Dispatchers.IO) {
            Triple(
                InstalledPackages.launcherless(context, apps),
                InstalledPackages.runningPackages(),
                AppAudit.privileged(apps)
            )
        }
        launcherless = derived.first
        runningPackages = derived.second
        privilegedPackages = derived.third
        specialPackages = withContext(Dispatchers.IO) { AppAudit.specialAccess(context, apps) }
        derivedFor = version
    }

    val shown = remember(
        apps, query, sortOrder, filter,
        systemPackages, userPackages, disabledPackages, launcherless,
        runningPackages, privilegedPackages, specialPackages
    ) {
        val byFilter = when (filter) {
            ManageFilter.ALL -> apps
            ManageFilter.USER -> apps.filter { it.packageName in userPackages }
            ManageFilter.SYSTEM -> apps.filter { it.packageName in systemPackages }
            ManageFilter.DISABLED -> apps.filter { it.packageName in disabledPackages }
            ManageFilter.HIDDEN -> apps.filter { it.packageName in launcherless }
            ManageFilter.RUNNING -> apps.filter { it.packageName in runningPackages.orEmpty() }
            ManageFilter.PRIVILEGED -> apps.filter { it.packageName in privilegedPackages }
            ManageFilter.SPECIAL -> apps.filter { it.packageName in specialPackages }
        }
        val trimmed = query.trim()
        val filtered = if (trimmed.isBlank()) {
            byFilter
        } else {
            byFilter.filter {
                appLabel(pm, it).contains(trimmed, ignoreCase = true) ||
                    it.packageName.contains(trimmed, ignoreCase = true)
            }
        }
        when (sortOrder) {
            SortOrder.RECENTLY_INSTALLED -> filtered.sortedByDescending { it.firstInstallTime }
            SortOrder.RECENTLY_UPDATED -> filtered.sortedByDescending { it.lastUpdateTime }
            SortOrder.ALPHABETICAL -> filtered.sortedBy { appLabel(pm, it).lowercase() }
        }
    }

    val open = openPackage
    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedPackages.clear()
    }
    if (auditOpen) {
        BackHandler { auditOpen = false }
        AppAuditScreen(
            bottomPadding = bottomPadding,
            onBack = { auditOpen = false },
            onOpenApp = { packageName ->
                auditOpen = false
                openPackage = packageName
            }
        )
        return
    }

    val activeOp = selectedOpName?.let { name -> batchOps.firstOrNull { it.name == name } }
    if (activeOp != null) {
        AppOpPerAppDetailScreen(
            op = activeOp,
            apps = apps,
            bottomPadding = bottomPadding,
            onBack = { selectedOpName = null }
        )
        return
    }

    if (open != null) {
        BackHandler { openPackage = null }
        AppDetailScreen(
            packageName = open,
            bottomPadding = bottomPadding,
            onBack = { openPackage = null },
            onChanged = { version++ }
        )
        return
    }

    val refresh: () -> Unit = {
        refreshing = true
        // The hidden set is worked out per list, so a re-read has to ask for it
        // again too: a pull is how you pick up an app installed elsewhere.
        derivedFor = -1
        refreshKey++
    }

    var favorites by remember { mutableStateOf(ToolboxActions.loadFavorites(context)) }
    val isAppOpsFavorite = "app_ops" in favorites

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxPalette.BgCanvas)
    ) {
        // Minimal newui.zip-style Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = ToolboxPalette.TextPrimary,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            TelevisionRefreshButton(refreshing, refresh)
            IconButton(onClick = { auditOpen = true }) {
                Icon(
                    Icons.Outlined.Security,
                    contentDescription = "Permission audit",
                    tint = ToolboxPalette.TextSecondary,
                )
            }
            Surface(
                color = if (selectionMode) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurfaceElevated,
                shape = CircleShape,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .clickable {
                        selectionMode = !selectionMode
                        selectedPackages.clear()
                        batchMessage = null
                    },
            ) {
                Text(
                    text = if (selectionMode) "Cancel" else "Select",
                    color = if (selectionMode) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            IconButton(onClick = { sortMenu = true }) {
                Icon(
                    Icons.Filled.Sort,
                    contentDescription = "Sort",
                    tint = ToolboxPalette.TextSecondary,
                )
            }
            IconButton(onClick = { favorites = ToolboxActions.toggleFavorite(context, "app_ops") }) {
                Icon(
                    imageVector = if (isAppOpsFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (isAppOpsFavorite) ToolboxPalette.AmberTint else ToolboxPalette.TextSecondary,
                )
            }
            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.app_management_sort_alphabetical)) },
                    onClick = { sortOrder = SortOrder.ALPHABETICAL; sortMenu = false }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.app_management_sort_last_added)) },
                    onClick = { sortOrder = SortOrder.RECENTLY_INSTALLED; sortMenu = false }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.app_management_sort_updated)) },
                    onClick = { sortOrder = SortOrder.RECENTLY_UPDATED; sortMenu = false }
                )
            }
        }

        // newui.zip Hero Socket Header Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(ToolboxPalette.CardSurface)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HexSocketBadge(
                icon = Icons.Outlined.AdminPanelSettings,
                size = 50.dp,
                containerColor = ToolboxPalette.SocketStripBg.copy(alpha = 0.75f),
                contentColor = ToolboxPalette.TextPrimary,
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.tab_manage),
                    color = ToolboxPalette.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = stringResource(R.string.labs_app_ops_desc),
                    color = ToolboxPalette.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Pill Segmented Tab Switcher (Per-app | Per-permission)
        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            ToolboxSegmentedRow(
                options = listOf("Per-app", "Per-permission"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
            )
        }
        Spacer(Modifier.height(6.dp))

        if (selectedTab == 1) {
            AppOpsPerPermissionView(
                apps = apps,
                bottomPadding = bottomPadding,
                onSelectOp = { op -> selectedOpName = op.name }
            )
            return@Column
        }

        val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
        val headerExpanded = rememberScrollHeaderExpanded(listState = listState, forceExpanded = query.isNotBlank())
        CollapsingScrollHeader(visible = headerExpanded) {
            Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ManageFilter.entries.forEach { option ->
                val count = when (option) {
                    ManageFilter.ALL -> apps.size
                    ManageFilter.USER -> userPackages.size
                    ManageFilter.SYSTEM -> systemPackages.size
                    ManageFilter.DISABLED -> disabledPackages.size
                    ManageFilter.HIDDEN -> launcherless.size
                    ManageFilter.RUNNING -> runningPackages?.size ?: 0
                    ManageFilter.PRIVILEGED -> privilegedPackages.size
                    ManageFilter.SPECIAL -> specialPackages.size
                }
                AppFilterChip(
                    label = stringResource(
                        when (option) {
                            ManageFilter.ALL -> R.string.manage_filter_all
                            ManageFilter.USER -> R.string.manage_filter_user
                            ManageFilter.SYSTEM -> R.string.manage_filter_system
                            ManageFilter.DISABLED -> R.string.manage_filter_disabled
                            ManageFilter.HIDDEN -> R.string.manage_filter_hidden
                            ManageFilter.RUNNING -> R.string.manage_filter_running
                            ManageFilter.PRIVILEGED -> R.string.manage_filter_privileged
                            ManageFilter.SPECIAL -> R.string.manage_filter_special
                        }
                    ),
                    count = count,
                    selected = filter == option,
                    fill = false,
                    onClick = { filter = option }
                )
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .televisionTextInput(MaterialTheme.shapes.extraLarge),
            placeholder = { Text(stringResource(R.string.manage_search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(android.R.string.cancel))
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedBorderColor = OmniTokens.brandPrimary()
            )
        )

            }
        }

        if (selectionMode) {
            val visiblePackages = shown.asSequence()
                .map { it.packageName }
                .filterNot { it in removedPackages }
                .toList()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${selectedPackages.size} selected", style = MaterialTheme.typography.labelLarge)
                OmniTextButton(
                    onClick = {
                        if (visiblePackages.all { it in selectedPackages }) {
                            selectedPackages.removeAll(visiblePackages.toSet())
                        } else {
                            selectedPackages.addAll(visiblePackages.filterNot { it in selectedPackages })
                        }
                    },
                    enabled = visiblePackages.isNotEmpty()
                ) { Text("Select visible") }
                OmniTextButton(
                    onClick = { showBatchDialog = true },
                    enabled = selectedPackages.isNotEmpty() && !batchRunning
                ) { Text(if (batchRunning) "Applying…" else "Set app op") }
            }
        }
        batchMessage?.let { message ->
            Text(
                message,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {

            RefreshBox(
                isRefreshing = refreshing,
                onRefresh = refresh,
                modifier = Modifier.fillMaxSize()
            ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = shown,
                    key = { it.rowKey() },
                    contentType = { "manage_app_row" }
                ) { pi: PackageInfo ->
                    val removed = pi.packageName in removedPackages

                    SegmentedCard {
                        SegmentedListItem(
                            onClick = {
                                if (removed) return@SegmentedListItem
                                if (selectionMode) toggleSelected(pi.packageName)
                                else openPackage = pi.packageName
                            },
                            enabled = !removed,
                            leadingContent = {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = pi.packageName in selectedPackages,
                                        onCheckedChange = { if (!removed) toggleSelected(pi.packageName) },
                                        enabled = !removed
                                    )
                                } else if (removed) {
                                    // A removed app has no icon to load the row keeps the
                                    // space so the labels stay aligned with the rest.
                                    Box(modifier = Modifier.padding(20.dp))
                                } else {
                                    AppIcon(pi)
                                }
                            },
                            headlineContent = {
                                val label = remember(pi.packageName) { appLabel(pm, pi) }
                                Text(label)
                            },
                            // The name has the whole first line now; the package, the chips and
                            // the arrow share the line under it, and the package gives way.
                            supportingContent = {
                                AppRowLine(pi.packageLine()) {
                                    // The same chips every app list carries, worked out in one
                                    // place: what kind of app it is, and what is worth
                                    // knowing about it.
                                    AppStatusChips(
                                        pi,
                                        hidden = pi.packageName in launcherless,
                                        removed = removed
                                    )
                                    if (!selectionMode) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            // Centred, so the chip and the arrow sit against the row rather than
                            // level with its first line, and the row's own padding keeps them off
                            // the card's edge.
                            centerSlots = true
                        )
                    }
                }
            }

            // While the first read is in flight the rows are stood in for rather than left
            // as a blank page with a spinner over it; the list keeps its shape and the wait
            // is spent looking at where the content will be. A pull is not this case: the
            // rows already there stay, which is why the skeleton asks for an empty list too.
            if (loading && shown.isEmpty()) {
                CenteredMessage { LoadingIndicator() }
            }

            if (!loading && shown.isEmpty()) {
                CenteredMessage {
                    when {
                        query.isNotBlank() -> Text(
                            text = stringResource(R.string.apps_no_match),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )

                        filter == ManageFilter.RUNNING && runningPackages == null -> Text(
                            text = stringResource(R.string.manage_filter_running_unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )

                        filter != ManageFilter.ALL -> Text(
                            text = stringResource(R.string.manage_filter_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )

                        else -> Text(
                            text = stringResource(R.string.manage_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            }

            ScrollToTopButton(
                listState = listState,
                bottomPadding = bottomPadding,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
    }

    if (showBatchDialog) {
        AlertDialog(
            onDismissRequest = { showBatchDialog = false },
            title = { Text("Set app operation") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Operation", style = MaterialTheme.typography.labelLarge)
                    batchOps.forEach { op ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedBatchOp?.name == op.name,
                                onClick = { selectedBatchOp = op }
                            )
                            Text(stringResource(op.label), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text("New mode", style = MaterialTheme.typography.labelLarge)
                    OpMode.entries.forEach { mode ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedBatchMode == mode,
                                onClick = { selectedBatchMode = mode }
                            )
                            Text(mode.id.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                OmniTextButton(
                    onClick = {
                        showBatchDialog = false
                        showBatchConfirm = true
                    },
                    enabled = selectedBatchOp != null
                ) { Text("Continue") }
            },
            dismissButton = {
                OmniTextButton(onClick = { showBatchDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    if (showBatchConfirm) {
        val op = selectedBatchOp
        AlertDialog(
            onDismissRequest = { showBatchConfirm = false },
            title = { Text("Confirm bulk change") },
            text = {
                Text(
                    "Set ${op?.name ?: "the selected operation"} to ${selectedBatchMode.id} for ${selectedPackages.size} apps? Selected system apps are included."
                )
            },
            confirmButton = {
                OmniTextButton(
                    onClick = {
                        showBatchConfirm = false
                        applyBatchOp()
                    },
                    enabled = op != null && selectedPackages.isNotEmpty() &&
                        !batchRunning && ShizukuStateMachine.isRunning()
                ) { Text(if (batchRunning) "Applying…" else "Apply") }
            },
            dismissButton = {
                OmniTextButton(onClick = { showBatchConfirm = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }
}
