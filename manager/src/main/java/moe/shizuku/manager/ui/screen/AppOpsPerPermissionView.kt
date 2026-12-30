package moe.shizuku.manager.ui.screen

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.manage.AppOp
import moe.shizuku.manager.manage.OpMode
import moe.shizuku.manager.manage.PackageTools
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.ui.component.appLabel
import moe.shizuku.manager.utils.ShizukuStateMachine

private enum class AppOpFilter(val label: String) {
    ALL("All"),
    USER("User apps"),
    SYSTEM("System apps"),
    RESTRICTED("Restricted")
}

private val SENSITIVE_OPS = setOf(
    "RECORD_AUDIO",
    "CAMERA",
    "READ_CLIPBOARD",
    "SYSTEM_ALERT_WINDOW",
    "REQUEST_INSTALL_PACKAGES",
    "PROJECT_MEDIA",
    "MOCK_LOCATION",
    "RUN_ANY_IN_BACKGROUND"
)

/**
 * Per-permission tab inside App ops: lists the curated ops from [PackageTools.supportedOps]
 * with search, icons, descriptions, risk badges, and live restricted counts.
 */
@Composable
fun AppOpsPerPermissionView(
    apps: List<PackageInfo>,
    bottomPadding: Dp,
    onSelectOp: (AppOp) -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }

    val allOps = remember { PackageTools.supportedOps() }
    val opEntries = allOps.map { op ->
        Triple(op, stringResource(op.label), stringResource(op.note))
    }

    val installedPkgs = remember(apps) { apps.mapTo(mutableSetOf()) { it.packageName } }
    val shizukuRunning = remember { ShizukuStateMachine.isRunning() }
    var restrictedCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }

    LaunchedEffect(allOps, installedPkgs, shizukuRunning) {
        if (!shizukuRunning) {
            restrictedCounts = emptyMap()
            return@LaunchedEffect
        }
        val counts = withContext(Dispatchers.IO) {
            buildMap {
                for (op in allOps) {
                    val restricted = runCatching { PackageTools.readOpRestricted(op.name) }
                        .getOrDefault(emptySet())
                    put(op.name, (restricted intersect installedPkgs).size)
                }
            }
        }
        restrictedCounts = counts
    }

    val filtered = remember(opEntries, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            opEntries
        } else {
            opEntries.filter { (op, title, note) ->
                title.contains(q, ignoreCase = true) ||
                    note.contains(q, ignoreCase = true) ||
                    op.name.contains(q, ignoreCase = true)
            }
        }
    }

    val showScrollTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 2 }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!shizukuRunning) {
                ShizukuRequiredBanner(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp)
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search ops") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedBorderColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching ops",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = bottomPadding + 80.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.first.name }) { (op, title, note) ->
                        AppOpCard(
                            opName = op.name,
                            title = title,
                            note = note,
                            icon = iconForAppOp(op.name),
                            isSensitive = op.name in SENSITIVE_OPS,
                            restrictedCount = if (shizukuRunning) restrictedCounts[op.name] else null,
                            onClick = { onSelectOp(op) }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showScrollTop,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = bottomPadding + 16.dp)
        ) {
            SmallFloatingActionButton(
                onClick = {
                    scope.launch { listState.animateScrollToItem(0) }
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ArrowUpward,
                    contentDescription = "Scroll to top"
                )
            }
        }
    }
}

@Composable
private fun ShizukuRequiredBanner(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Shizuku is not running — AppOps states cannot be read or changed right now.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun AppOpCard(
    opName: String,
    title: String,
    note: String,
    icon: ImageVector,
    isSensitive: Boolean,
    restrictedCount: Int?,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isSensitive) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Text(
                            text = if (isSensitive) "Sensitive" else "Safe",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSensitive) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = opName,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (restrictedCount != null && restrictedCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = "$restrictedCount restricted",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Per-app mode picker screen for a single selected AppOp via [PackageTools].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppOpPerAppDetailScreen(
    op: AppOp,
    apps: List<PackageInfo>,
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val pm = context.packageManager
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AppOpFilter.ALL) }
    var opModes by remember { mutableStateOf<Map<String, OpMode>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var shizukuAvailable by remember { mutableStateOf(ShizukuStateMachine.isRunning()) }
    var busyPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pickerTarget by remember { mutableStateOf<PackageInfo?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var pendingBulkAction by remember { mutableStateOf<String?>(null) }
    var bulkBusy by remember { mutableStateOf(false) }

    // Precompute app labels once per apps list so search & sorting stay smooth.
    val labelsByPkg = remember(apps) {
        apps.associate { it.packageName to appLabel(pm, it) }
    }
    val installedPkgs = remember(apps) { apps.mapTo(mutableSetOf()) { it.packageName } }

    fun loadModes() {
        scope.launch {
            loading = true
            val running = ShizukuStateMachine.isRunning()
            shizukuAvailable = running
            if (!running) {
                opModes = emptyMap()
                loading = false
                return@launch
            }
            opModes = withContext(Dispatchers.IO) {
                val denied = runCatching { PackageTools.readOpDenied(op.name) }.getOrDefault(emptySet())
                val restricted = runCatching { PackageTools.readOpRestricted(op.name) }.getOrDefault(emptySet())
                val modes = mutableMapOf<String, OpMode>()
                (restricted intersect installedPkgs).forEach { pkg ->
                    modes[pkg] = if (pkg in denied) OpMode.DENY else OpMode.IGNORE
                }
                modes
            }
            loading = false
        }
    }

    LaunchedEffect(op.name, installedPkgs) {
        loadModes()
    }

    val restrictedCount = remember(opModes) {
        opModes.values.count { it == OpMode.IGNORE || it == OpMode.DENY }
    }

    val sortedApps = remember(apps, labelsByPkg, query, filter, opModes) {
        val q = query.trim()
        val filtered = apps.filter { info ->
            val pkg = info.packageName
            val isSystem = ((info.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
            val mode = opModes[pkg] ?: OpMode.DEFAULT
            val matchesFilter = when (filter) {
                AppOpFilter.ALL -> true
                AppOpFilter.USER -> !isSystem
                AppOpFilter.SYSTEM -> isSystem
                AppOpFilter.RESTRICTED -> mode == OpMode.IGNORE || mode == OpMode.DENY
            }
            val matchesQuery = q.isEmpty() ||
                (labelsByPkg[pkg] ?: pkg).contains(q, ignoreCase = true) ||
                pkg.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
        filtered.sortedWith(
            compareByDescending<PackageInfo> {
                val m = opModes[it.packageName]
                m == OpMode.DENY || m == OpMode.IGNORE
            }.thenBy(String.CASE_INSENSITIVE_ORDER) { labelsByPkg[it.packageName] ?: it.packageName }
        )
    }

    fun applyMode(pkg: String, label: String, mode: OpMode) {
        if (pkg in busyPackages || bulkBusy) return
        if (!ShizukuStateMachine.isRunning()) {
            shizukuAvailable = false
            Toast.makeText(context, "Shizuku is not running.", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            busyPackages = busyPackages + pkg
            val ok = withContext(Dispatchers.IO) {
                PackageTools.setOp(context, pkg, op.name, mode)
            }
            if (ok) {
                opModes = if (mode == OpMode.DEFAULT) {
                    opModes - pkg
                } else {
                    opModes + (pkg to mode)
                }
                Toast.makeText(context, "$label → ${modeLabel(mode)}", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    context,
                    "Failed to set ${op.name} to ${modeLabel(mode)} for $label",
                    Toast.LENGTH_SHORT
                ).show()
            }
            busyPackages = busyPackages - pkg
        }
    }

    fun runBulkAction(action: String) {
        if (bulkBusy) return
        if (!ShizukuStateMachine.isRunning()) {
            shizukuAvailable = false
            Toast.makeText(context, "Shizuku is not running.", Toast.LENGTH_SHORT).show()
            return
        }
        val targets = when (action) {
            "reset_all" -> apps.filter { it.packageName in opModes.keys }
            "ignore_user" -> apps.filter {
                ((it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) == 0
            }
            else -> emptyList()
        }
        if (targets.isEmpty()) {
            Toast.makeText(context, "No matching apps to update.", Toast.LENGTH_SHORT).show()
            return
        }
        val targetMode = if (action == "reset_all") OpMode.DEFAULT else OpMode.IGNORE
        scope.launch {
            bulkBusy = true
            var succeeded = 0
            var failed = 0
            val updated = opModes.toMutableMap()
            withContext(Dispatchers.IO) {
                for (info in targets) {
                    val ok = PackageTools.setOp(context, info.packageName, op.name, targetMode)
                    if (ok) {
                        succeeded++
                        if (targetMode == OpMode.DEFAULT) {
                            updated.remove(info.packageName)
                        } else {
                            updated[info.packageName] = targetMode
                        }
                    } else {
                        failed++
                    }
                }
            }
            opModes = updated
            bulkBusy = false
            val msg = if (failed == 0) {
                "Updated $succeeded apps to ${modeLabel(targetMode)}."
            } else {
                "Updated $succeeded apps, $failed failed."
            }
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    BackHandler(onBack = onBack)

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back"
                    )
                }
            },
            title = {
                Column {
                    Text(
                        text = stringResource(op.label),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (shizukuAvailable) {
                            "${op.name} • $restrictedCount restricted"
                        } else {
                            "${op.name} • Shizuku stopped"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            actions = {
                Box {
                    IconButton(onClick = { menuExpanded = true }, enabled = shizukuAvailable && !bulkBusy) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More actions")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Reset all to Default") },
                            onClick = {
                                menuExpanded = false
                                pendingBulkAction = "reset_all"
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Ignore all user apps") },
                            onClick = {
                                menuExpanded = false
                                pendingBulkAction = "ignore_user"
                            }
                        )
                    }
                }
            }
        )

        if (!shizukuAvailable && !loading) {
            ShizukuRequiredBanner(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search apps") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppOpFilter.entries.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { filter = option },
                    label = { Text(option.label) }
                )
            }
        }

        if (loading || bulkBusy) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator()
            }
        } else if (!shizukuAvailable) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Start Shizuku to view and modify ${op.name} states.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (sortedApps.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No apps match the current filter.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPadding + 16.dp)
            ) {
                itemsIndexed(sortedApps, key = { index, info -> "${info.packageName}#$index" }) { _, info ->
                    val pkg = info.packageName
                    val mode = opModes[pkg] ?: OpMode.DEFAULT
                    val isBusy = pkg in busyPackages
                    val isSystem = ((info.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
                    val label = labelsByPkg[pkg] ?: pkg

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isBusy && !bulkBusy) { pickerTarget = info }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIcon(pi = info)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isSystem) "$pkg • System" else pkg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = when (mode) {
                                    OpMode.DENY, OpMode.IGNORE -> MaterialTheme.colorScheme.errorContainer
                                    OpMode.ALLOW -> MaterialTheme.colorScheme.primaryContainer
                                    OpMode.DEFAULT -> MaterialTheme.colorScheme.surfaceContainerHighest
                                }
                            ) {
                                Text(
                                    text = modeLabel(mode),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when (mode) {
                                        OpMode.DENY, OpMode.IGNORE -> MaterialTheme.colorScheme.onErrorContainer
                                        OpMode.ALLOW -> MaterialTheme.colorScheme.onPrimaryContainer
                                        OpMode.DEFAULT -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pickerTarget?.let { target ->
        val pkg = target.packageName
        val label = labelsByPkg[pkg] ?: pkg
        val currentMode = opModes[pkg] ?: OpMode.DEFAULT
        AlertDialog(
            onDismissRequest = { pickerTarget = null },
            title = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${op.name} mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    listOf(OpMode.ALLOW, OpMode.IGNORE, OpMode.DENY, OpMode.DEFAULT).forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pickerTarget = null
                                    applyMode(pkg, label, option)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = currentMode == option,
                                onClick = {
                                    pickerTarget = null
                                    applyMode(pkg, label, option)
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(modeLabel(option), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    modeDescription(option),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickerTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingBulkAction?.let { action ->
        val isReset = action == "reset_all"
        AlertDialog(
            onDismissRequest = { pendingBulkAction = null },
            title = { Text(if (isReset) "Reset all to Default?" else "Ignore all user apps?") },
            text = {
                Text(
                    if (isReset) {
                        "This resets ${op.name} back to Android's system default for all restricted apps."
                    } else {
                        "This sets ${op.name} to Ignore for every installed user app. Some apps may stop working properly until reverted."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingBulkAction = null
                    runBulkAction(action)
                }) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBulkAction = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun modeLabel(mode: OpMode): String = when (mode) {
    OpMode.ALLOW -> "Allow"
    OpMode.IGNORE -> "Ignore"
    OpMode.DENY -> "Deny"
    OpMode.DEFAULT -> "Default"
}

private fun modeDescription(mode: OpMode): String = when (mode) {
    OpMode.ALLOW -> "Explicitly permit this operation"
    OpMode.IGNORE -> "Silently block and return empty data"
    OpMode.DENY -> "Hard deny this operation"
    OpMode.DEFAULT -> "Reset to Android system default"
}

private fun iconForAppOp(opName: String): ImageVector = when (opName) {
    "RUN_IN_BACKGROUND" -> Icons.Outlined.History
    "RUN_ANY_IN_BACKGROUND" -> Icons.Outlined.PowerSettingsNew
    "START_FOREGROUND" -> Icons.Outlined.PlayArrow
    "WAKE_LOCK" -> Icons.Outlined.Coffee
    "POST_NOTIFICATION" -> Icons.Outlined.Notifications
    "READ_CLIPBOARD" -> Icons.Outlined.ContentPaste
    "SYSTEM_ALERT_WINDOW" -> Icons.Outlined.Layers
    "REQUEST_INSTALL_PACKAGES" -> Icons.Outlined.InstallMobile
    "TOAST_WINDOW" -> Icons.Outlined.Info
    "PROJECT_MEDIA" -> Icons.Outlined.ScreenshotMonitor
    "RECORD_AUDIO" -> Icons.Outlined.MusicNote
    "CAMERA" -> Icons.Outlined.Visibility
    "VIBRATE" -> Icons.Outlined.Vibration
    "MOCK_LOCATION" -> Icons.Outlined.MyLocation
    "PICTURE_IN_PICTURE" -> Icons.Outlined.PictureInPictureAlt
    else -> Icons.Outlined.Info
}
