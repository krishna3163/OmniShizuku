/*
 * Adapted from ShizuWall (https://github.com/AhmetCanArslan/ShizuWall)
 * Licensed under GNU General Public License v3.0 (GPL-3.0).
 * Tracker signatures use the offline Exodus Privacy database (ODbL v1.0).
 */

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package moe.shizuku.manager.shizuwall

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.manage.InstalledPackages
import moe.shizuku.manager.manage.PackageTools
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.ui.component.CollapsingScrollHeader
import moe.shizuku.manager.ui.component.rememberScrollHeaderExpanded
import moe.shizuku.manager.ui.component.rowKey

private enum class ShizuWallFilter {
    ALL, BLOCKED, ALLOWED, TRACKERS, SYSTEM
}

private data class ShizuWallAppItem(
    val pkg: PackageInfo,
    val label: String,
    val isSystem: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShizuWallScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val pm = context.packageManager
    val scope = rememberCoroutineScope()

    var isMasterActive by remember { mutableStateOf(ShizuWallManager.isMasterEnabled(context)) }
    var apps by remember { mutableStateOf<List<ShizuWallAppItem>>(emptyList()) }
    var blockedSet by remember { mutableStateOf<Set<String>>(emptySet()) }
    var trackersMap by remember { mutableStateOf<Map<String, List<Tracker>>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(ShizuWallFilter.ALL) }
    var selectedAppForTrackers by remember { mutableStateOf<ShizuWallAppItem?>(null) }
    var scanningTrackersFor by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()

    fun refreshState() {
        scope.launch {
            loading = true
            isMasterActive = ShizuWallManager.isMasterEnabled(context)
            val pkgList = withContext(Dispatchers.IO) {
                InstalledPackages.all(context, 0).map { pkg ->
                    val appInfo = pkg.applicationInfo
                    val isSystem = (appInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM != 0
                    val label = appInfo?.loadLabel(pm)?.toString() ?: pkg.packageName
                    ShizuWallAppItem(pkg = pkg, label = label, isSystem = isSystem)
                }.sortedBy { it.label.lowercase() }
            }
            // Show installed apps immediately instead of blocking on 200+ sequential shell checks.
            apps = pkgList
            loading = false

            val blockedList = withContext(Dispatchers.IO) {
                val gate = Semaphore(8)
                coroutineScope {
                    pkgList.map { item ->
                        async {
                            gate.withPermit {
                                val pkgName = item.pkg.packageName
                                if (PackageTools.readNetworkBlocked(context, pkgName) == true) pkgName else null
                            }
                        }
                    }.awaitAll().filterNotNull().toSet()
                }
            }
            blockedSet = blockedList
        }
    }

    LaunchedEffect(Unit) {
        refreshState()
    }

    val filteredApps = remember(apps, blockedSet, trackersMap, searchQuery, activeFilter) {
        apps.filter { item ->
            val pkg = item.pkg
            val matchesQuery = searchQuery.isBlank() ||
                item.label.contains(searchQuery, ignoreCase = true) ||
                pkg.packageName.contains(searchQuery, ignoreCase = true)

            if (!matchesQuery) return@filter false

            when (activeFilter) {
                ShizuWallFilter.ALL -> true
                ShizuWallFilter.BLOCKED -> pkg.packageName in blockedSet
                ShizuWallFilter.ALLOWED -> pkg.packageName !in blockedSet
                ShizuWallFilter.TRACKERS -> trackersMap[pkg.packageName]?.isNotEmpty() == true
                ShizuWallFilter.SYSTEM -> item.isSystem
            }
        }
    }

    val filterTabs = listOf(
        ShizuWallFilter.ALL,
        ShizuWallFilter.BLOCKED,
        ShizuWallFilter.ALLOWED,
        ShizuWallFilter.SYSTEM
    )
    val selectedFilterIndex = filterTabs.indexOf(activeFilter).coerceAtLeast(0)

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    titleContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextPrimary
                ),
                title = {
                    Column {
                        Text(
                            "ShizuWall Firewall",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            color = ToolboxPalette.TextPrimary
                        )
                        Text(
                            if (isMasterActive) "Active · ${blockedSet.size} apps blocked"
                            else "Inactive · Rules preserved",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Switch(
                        checked = isMasterActive,
                        onCheckedChange = { enable ->
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    ShizuWallManager.setMasterEnabled(context, enable)
                                }
                                if (ok) {
                                    isMasterActive = enable
                                } else {
                                    Toast.makeText(context, "Failed to toggle firewall chain", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ToolboxPalette.TextPrimary,
                            checkedTrackColor = ToolboxPalette.SwitchOrange,
                            uncheckedThumbColor = ToolboxPalette.TextSecondary,
                            uncheckedTrackColor = ToolboxPalette.SwitchOff
                        ),
                        modifier = Modifier.padding(end = 12.dp)
                    )
                },
                windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)
            )
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
        ) {
            // Master banner / Mode Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                color = ToolboxPalette.CardSurface,
                border = BorderStroke(
                    1.dp,
                    if (isMasterActive) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider
                ),
                shape = RoundedCornerShape(24.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HexSocketBadge(
                        icon = if (isMasterActive) Icons.Outlined.Security else Icons.Outlined.Shield,
                        size = 44.dp,
                        containerColor = if (isMasterActive) {
                            ToolboxPalette.PlugActiveBlueGrey
                        } else {
                            ToolboxPalette.SocketHoleDark
                        },
                        contentColor = ToolboxPalette.TextPrimary,
                        showSocketPins = true
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (isMasterActive) "Chain 3 Firewall Protection Enabled"
                            else "Firewall Protection Disabled",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleSmall,
                            color = ToolboxPalette.TextPrimary
                        )
                        Text(
                            "Direct kernel/connectivity socket denial without battery-draining VPN loops.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                        Text(
                            "Tracker data: Exodus Privacy (ODbL v1.0) · ShizuWall (GPL-3.0)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ToolboxPalette.TextMuted
                        )
                    }
                }
            }

            val headerExpanded = rememberScrollHeaderExpanded(listState = listState, forceExpanded = searchQuery.isNotBlank())
            CollapsingScrollHeader(visible = headerExpanded) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Search Bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search apps or packages…") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = ToolboxPalette.TextPrimary,
                            unfocusedTextColor = ToolboxPalette.TextPrimary,
                            focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
                            unfocusedBorderColor = ToolboxPalette.Divider,
                            focusedPlaceholderColor = ToolboxPalette.TextMuted,
                            unfocusedPlaceholderColor = ToolboxPalette.TextMuted,
                            focusedLeadingIconColor = ToolboxPalette.BannerText,
                            unfocusedLeadingIconColor = ToolboxPalette.TextSecondary,
                            focusedTrailingIconColor = ToolboxPalette.TextPrimary,
                            unfocusedTrailingIconColor = ToolboxPalette.TextSecondary,
                            cursorColor = ToolboxPalette.SwitchOrange,
                            focusedContainerColor = ToolboxPalette.CardSurfaceElevated,
                            unfocusedContainerColor = ToolboxPalette.SocketHoleDark
                        )
                    )

                    // Filter Bar
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = ToolboxPalette.CardSurface,
                        border = BorderStroke(1.dp, ToolboxPalette.Divider)
                    ) {
                        ToolboxSegmentedRow(
                            options = listOf(
                                "All (${apps.size})",
                                "Blocked (${blockedSet.size})",
                                "Allowed (${apps.size - blockedSet.size})",
                                "System"
                            ),
                            selectedIndex = selectedFilterIndex,
                            onSelect = { idx -> activeFilter = filterTabs[idx] },
                            modifier = Modifier.padding(6.dp)
                        )
                    }
                }
            }

            // App list
            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = ToolboxPalette.SwitchOrange)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = bottomPadding + 16.dp
                    )
                ) {
                    items(filteredApps, key = { it.pkg.rowKey() }) { item ->
                        val pkg = item.pkg
                        val isBlocked = pkg.packageName in blockedSet
                        val label = item.label
                        val detectedTrackers = trackersMap[pkg.packageName]
                        val isScanning = scanningTrackersFor == pkg.packageName

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = if (isBlocked) {
                                ToolboxPalette.CardSurfaceElevated
                            } else {
                                ToolboxPalette.CardSurface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isBlocked) {
                                    ToolboxPalette.SwitchOrange.copy(alpha = 0.55f)
                                } else {
                                    ToolboxPalette.Divider
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val targetBlocked = !isBlocked
                                        scope.launch {
                                            val success = withContext(Dispatchers.IO) {
                                                PackageTools.setNetworkBlocked(context, pkg.packageName, targetBlocked)
                                            }
                                            if (success) {
                                                blockedSet = if (targetBlocked) blockedSet + pkg.packageName
                                                else blockedSet - pkg.packageName
                                            } else {
                                                Toast.makeText(context, "Failed to update ${pkg.packageName}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                ) {
                                    AppIcon(pkg)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ToolboxPalette.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = pkg.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ToolboxPalette.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    if (detectedTrackers != null && detectedTrackers.isNotEmpty()) {
                                        Text(
                                            text = "${detectedTrackers.size} trackers found",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ToolboxPalette.SwitchOrange
                                        )
                                    }
                                }

                                // Tracker inspect button
                                IconButton(
                                    onClick = {
                                        if (detectedTrackers == null && !isScanning) {
                                            scanningTrackersFor = pkg.packageName
                                            scope.launch {
                                                val res = TrackerScanner.scan(context, pkg.packageName)
                                                if (res is TrackerScanner.ScanResult.Success) {
                                                    trackersMap = trackersMap + (pkg.packageName to res.trackers)
                                                    selectedAppForTrackers = item
                                                } else {
                                                    Toast.makeText(context, "No trackers detected", Toast.LENGTH_SHORT).show()
                                                }
                                                scanningTrackersFor = null
                                            }
                                        } else {
                                            selectedAppForTrackers = item
                                        }
                                    }
                                ) {
                                    if (isScanning) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = ToolboxPalette.SwitchOrange
                                        )
                                    } else {
                                        Icon(
                                            Icons.Outlined.BugReport,
                                            contentDescription = "Scan Trackers",
                                            tint = if (detectedTrackers?.isNotEmpty() == true) {
                                                ToolboxPalette.SwitchOrange
                                            } else {
                                                ToolboxPalette.TextSecondary
                                            }
                                        )
                                    }
                                }

                                Spacer(Modifier.width(4.dp))

                                // Toggle Switch
                                Switch(
                                    checked = isBlocked,
                                    onCheckedChange = { targetBlocked ->
                                        scope.launch {
                                            val success = withContext(Dispatchers.IO) {
                                                PackageTools.setNetworkBlocked(context, pkg.packageName, targetBlocked)
                                            }
                                            if (success) {
                                                blockedSet = if (targetBlocked) blockedSet + pkg.packageName
                                                else blockedSet - pkg.packageName
                                            } else {
                                                Toast.makeText(context, "Failed to update ${pkg.packageName}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ToolboxPalette.TextPrimary,
                                        checkedTrackColor = ToolboxPalette.SwitchOrange,
                                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                                        uncheckedTrackColor = ToolboxPalette.SwitchOff
                                    )
                                )
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(4.dp))
                        ToolboxTipRow(
                            text = "Tap the bug icon on any app to scan for embedded Exodus Privacy tracker signatures before blocking its network access."
                        )
                    }
                }
            }
        }
    }

    // Tracker details dialog
    selectedAppForTrackers?.let { appItem ->
        val trackers = trackersMap[appItem.pkg.packageName].orEmpty()
        AlertDialog(
            onDismissRequest = { selectedAppForTrackers = null },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = {
                Text(
                    text = "${appItem.label} Trackers",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (trackers.isEmpty()) {
                        Text(
                            "No known advertising or telemetry trackers detected in this APK.",
                            color = ToolboxPalette.TextSecondary
                        )
                    } else {
                        Text(
                            text = "Found ${trackers.size} tracker signatures embedded:",
                            fontWeight = FontWeight.Medium,
                            color = ToolboxPalette.TextPrimary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        HorizontalDivider(color = ToolboxPalette.Divider)
                        LazyColumn(modifier = Modifier.height(200.dp)) {
                            items(trackers, key = { t -> t.name }) { t ->
                                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                    Text(
                                        t.name,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ToolboxPalette.TextPrimary
                                    )
                                    if (t.categories.isNotEmpty()) {
                                        Text(
                                            t.categories.joinToString(", "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ToolboxPalette.TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedAppForTrackers = null }) {
                    Text(
                        "Close",
                        color = ToolboxPalette.SwitchOrange,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }
}
