package moe.shizuku.manager.rotation

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.ScreenLockLandscape
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.essentials.service.EssentialsAccessibilityService
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.tuner.RotationPerApp

private enum class AppFilter(val label: String) {
    ALL("All apps"),
    USER("User apps"),
    SYSTEM("System apps"),
    CONFIGURED("Configured only")
}

private data class RotationAppItem(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val icon: Drawable?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RotationScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var enabled by remember { mutableStateOf(RotationPerApp.isEnabled(context)) }
    var rules by remember { mutableStateOf(RotationPerApp.getRules(context)) }
    var apps by remember { mutableStateOf<List<RotationAppItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(AppFilter.ALL) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var selectedApp by remember { mutableStateOf<RotationAppItem?>(null) }

    LaunchedEffect(context) {
        val loaded = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val installed = runCatching { pm.getInstalledApplications(PackageManager.GET_META_DATA) }
                .getOrDefault(emptyList())
            installed
                .filter { it.packageName != context.packageName }
                .map { info ->
                    val label = runCatching { pm.getApplicationLabel(info).toString() }
                        .getOrDefault(info.packageName)
                    val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val icon = runCatching { pm.getApplicationIcon(info) }.getOrNull()
                    RotationAppItem(
                        packageName = info.packageName,
                        label = label,
                        isSystem = isSystem,
                        icon = icon
                    )
                }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
        }
        apps = loaded
        isLoading = false
    }

    val filteredApps = remember(apps, searchQuery, activeFilter, rules) {
        val q = searchQuery.trim()
        apps.filter { app ->
            val matchesFilter = when (activeFilter) {
                AppFilter.ALL -> true
                AppFilter.USER -> !app.isSystem
                AppFilter.SYSTEM -> app.isSystem
                AppFilter.CONFIGURED -> rules.containsKey(app.packageName)
            }
            val matchesQuery = q.isEmpty() ||
                app.label.contains(q, ignoreCase = true) ||
                app.packageName.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    val configuredCount = rules.size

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
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Rotation",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "$configuredCount configured",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                },
                actions = {
                    Switch(
                        checked = enabled,
                        onCheckedChange = { checked ->
                            enabled = checked
                            scope.launch {
                                RotationPerApp.setEnabled(context, checked)
                            }
                        },
                        thumbContent = {
                            if (enabled) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ToolboxPalette.TextPrimary,
                            checkedTrackColor = ToolboxPalette.SwitchOrange,
                            uncheckedThumbColor = ToolboxPalette.TextSecondary,
                            uncheckedTrackColor = ToolboxPalette.SwitchOff
                        ),
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    Box {
                        IconButton(onClick = { showFilterMenu = true }) {
                            Icon(
                                imageVector = Icons.Outlined.FilterList,
                                contentDescription = "Filter apps",
                                tint = if (activeFilter != AppFilter.ALL) {
                                    ToolboxPalette.SwitchOrange
                                } else {
                                    ToolboxPalette.TextSecondary
                                }
                            )
                        }
                        DropdownMenu(
                            expanded = showFilterMenu,
                            onDismissRequest = { showFilterMenu = false },
                            containerColor = ToolboxPalette.CardSurfaceElevated
                        ) {
                            AppFilter.entries.forEach { filter ->
                                DropdownMenuItem(
                                    text = { Text(filter.label) },
                                    trailingIcon = if (activeFilter == filter) {
                                        {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = null
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        activeFilter = filter
                                        showFilterMenu = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Rotation settings",
                            tint = ToolboxPalette.TextSecondary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(bottom = bottomPadding)
        ) {
            Text(
                text = "Auto follows the system rotation. Portrait and Landscape hold the display while the app is open and put it back when you leave.",
                style = MaterialTheme.typography.bodyMedium,
                color = ToolboxPalette.TextSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search apps") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = ToolboxPalette.TextSecondary
                    )
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = ToolboxPalette.TextPrimary,
                    unfocusedTextColor = ToolboxPalette.TextPrimary,
                    unfocusedBorderColor = ToolboxPalette.Divider,
                    focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
                    focusedContainerColor = ToolboxPalette.CardSurfaceElevated,
                    unfocusedContainerColor = ToolboxPalette.SocketHoleDark,
                    focusedPlaceholderColor = ToolboxPalette.TextMuted,
                    unfocusedPlaceholderColor = ToolboxPalette.TextMuted,
                    cursorColor = ToolboxPalette.SwitchOrange
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Loading apps…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ToolboxPalette.TextSecondary
                    )
                }
            } else if (filteredApps.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching apps",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ToolboxPalette.TextSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(filteredApps, key = { index, app -> "${app.packageName}#$index" }) { _, app ->
                        val mode = rules[app.packageName]
                        RotationAppRow(
                            app = app,
                            mode = mode,
                            onClick = { selectedApp = app }
                        )
                    }
                }
            }
        }
    }

    selectedApp?.let { app ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val currentMode = rules[app.packageName]

        ModalBottomSheet(
            onDismissRequest = { selectedApp = null },
            sheetState = sheetState,
            containerColor = ToolboxPalette.CardSurfaceElevated,
            contentColor = ToolboxPalette.TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = ToolboxPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(16.dp))

                RotationOptionRow(
                    title = "Default (No override)",
                    subtitle = "Leave display rotation unchanged for this app",
                    icon = Icons.Outlined.Block,
                    selected = currentMode == null,
                    onClick = {
                        RotationPerApp.setAppMode(context, app.packageName, null)
                        rules = RotationPerApp.getRules(context)
                        selectedApp = null
                    }
                )

                RotationPerApp.Mode.entries.forEach { mode ->
                    RotationOptionRow(
                        title = mode.label,
                        subtitle = mode.description,
                        icon = iconForMode(mode),
                        selected = currentMode == mode,
                        onClick = {
                            RotationPerApp.setAppMode(context, app.packageName, mode)
                            rules = RotationPerApp.getRules(context)
                            selectedApp = null
                        }
                    )
                }
            }
        }
    }

    if (showSettingsDialog) {
        val accEnabled = EssentialsAccessibilityService.isConnected()
        val canWriteSettings = RotationPerApp.canWriteSystemSettings(context)

        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = { Text("Rotation settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatusLine(
                        title = "Accessibility service",
                        value = if (accEnabled) "Active" else "Not running",
                        ok = accEnabled
                    )
                    if (!accEnabled) {
                        TextButton(
                            onClick = {
                                showSettingsDialog = false
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        ) {
                            Text("Open Accessibility Settings")
                        }
                    }

                    StatusLine(
                        title = "Modify system settings",
                        value = if (canWriteSettings) "Granted" else "Using Shizuku fallback",
                        ok = canWriteSettings
                    )
                    if (!canWriteSettings) {
                        TextButton(
                            onClick = {
                                showSettingsDialog = false
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                            Uri.parse("package:${context.packageName}")
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        ) {
                            Text("Grant Modify System Settings")
                        }
                    }

                    HorizontalDivider(color = ToolboxPalette.Divider)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = rules.isNotEmpty()) {
                                scope.launch {
                                    RotationPerApp.clearAllRules(context)
                                    rules = RotationPerApp.getRules(context)
                                    showSettingsDialog = false
                                }
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = if (rules.isNotEmpty()) {
                                ToolboxPalette.SwitchOrange
                            } else {
                                ToolboxPalette.TextSecondary.copy(alpha = 0.4f)
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Clear all rules ($configuredCount)",
                            color = if (rules.isNotEmpty()) {
                                ToolboxPalette.SwitchOrange
                            } else {
                                ToolboxPalette.TextSecondary.copy(alpha = 0.4f)
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun RotationAppRow(
    app: RotationAppItem,
    mode: RotationPerApp.Mode?,
    onClick: () -> Unit
) {
    val isConfigured = mode != null
    val iconBitmap = remember(app.packageName) {
        runCatching { app.icon?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (isConfigured) ToolboxPalette.CardSurfaceElevated else ToolboxPalette.CardSurface,
        border = BorderStroke(1.dp, if (isConfigured) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider),
        modifier = Modifier.fillMaxWidth()
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = app.label,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ToolboxPalette.SocketHoleDark),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = app.label.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = ToolboxPalette.TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isConfigured) {
                    ToolboxPalette.TextPrimary
                } else {
                    ToolboxPalette.TextPrimary.copy(alpha = 0.65f)
                },
                fontWeight = if (isConfigured) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = ToolboxPalette.TextSecondary.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
                AppTypeBadge(isSystem = app.isSystem)
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (mode != null) {
                Text(
                    text = mode.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = ToolboxPalette.SwitchOrange,
                    modifier = Modifier.padding(end = 6.dp)
                )
                Icon(
                    imageVector = iconForMode(mode),
                    contentDescription = mode.label,
                    tint = ToolboxPalette.SwitchOrange,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Block,
                    contentDescription = "Not configured",
                    tint = ToolboxPalette.TextSecondary.copy(alpha = 0.65f),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = ToolboxPalette.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
    }
}

@Composable
private fun AppTypeBadge(isSystem: Boolean) {
    val bgColor = if (isSystem) {
        Color(0xFF4A2024)
    } else {
        Color(0xFF1E3A24)
    }
    val textColor = if (isSystem) {
        Color(0xFFF2B8B5)
    } else {
        Color(0xFFA6E3A1)
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bgColor
    ) {
        Text(
            text = if (isSystem) "System" else "User",
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun RotationOptionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) ToolboxPalette.PlugActiveBlueGrey.copy(alpha = 0.45f)
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) ToolboxPalette.SwitchOrange
            else ToolboxPalette.TextSecondary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = ToolboxPalette.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ToolboxPalette.TextSecondary
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selected",
                tint = ToolboxPalette.SwitchOrange,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun StatusLine(title: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = if (ok) Color(0xFF81C784) else ToolboxPalette.SwitchOrange
        )
    }
}

private fun iconForMode(mode: RotationPerApp.Mode): ImageVector = when (mode) {
    RotationPerApp.Mode.AUTO -> Icons.Outlined.ScreenRotation
    RotationPerApp.Mode.PORTRAIT,
    RotationPerApp.Mode.REVERSE_PORTRAIT -> Icons.Outlined.ScreenLockPortrait
    RotationPerApp.Mode.LANDSCAPE,
    RotationPerApp.Mode.REVERSE_LANDSCAPE -> Icons.Outlined.ScreenLockLandscape
}
