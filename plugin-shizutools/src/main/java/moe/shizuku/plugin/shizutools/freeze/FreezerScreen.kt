package moe.shizuku.plugin.shizutools.freeze

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import moe.shizuku.plugin.core.ScrollToTopButton

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FreezerScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<FreezableApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf("All") }
    var selectedAppForTags by remember { mutableStateOf<FreezableApp?>(null) }
    var selectedAppForDetails by remember { mutableStateOf<FreezableApp?>(null) }
    var autoFreeze by remember { mutableStateOf(FreezerManager.isAutoFreezeEnabled(context)) }
    var autoUnfreeze by remember { mutableStateOf(FreezerManager.isAutoUnfreezeEnabled(context)) }
    var confirmFreezeTag by remember { mutableStateOf<String?>(null) }
    var confirmUnfreezeTag by remember { mutableStateOf<String?>(null) }
    var confirmEmergencyUnfreeze by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    val selectedPackages = remember { mutableStateListOf<String>() }
    val listState = rememberLazyListState()

    fun refresh() {
        loading = true
        scope.launch {
            apps = FreezerManager.loadApps(context)
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        refresh()
    }

    val availableTags = remember(apps) {
        (listOf("All", "Frozen", "Active", "User Apps", "System Apps", "Excluded", "Auto-Freeze") +
            FreezerManager.getAllCustomTags(context)).distinct()
    }

    val filteredApps = remember(apps, query, selectedTag, autoFreeze) {
        apps.filter { app ->
            val matchQuery = query.isEmpty() ||
                    app.label.contains(query, ignoreCase = true) ||
                    app.packageName.contains(query, ignoreCase = true)

            val matchTag = when (selectedTag) {
                "All" -> true
                "Frozen" -> app.isFrozen
                "Active" -> !app.isFrozen
                "User Apps" -> !app.isSystem
                "System Apps" -> app.isSystem
                "Excluded" -> app.isExcluded
                "Auto-Freeze" -> autoFreeze && app.tags.isNotEmpty() &&
                    app.canFreeze && !app.isExcluded
                else -> selectedTag in app.tags
            }

            matchQuery && matchTag
        }
    }

    Scaffold(
        topBar = {
            var showInfoDialog by remember { mutableStateOf(false) }
            var showSettingsDialog by remember { mutableStateOf(false) }

            if (showInfoDialog) {
                AlertDialog(
                    onDismissRequest = { showInfoDialog = false },
                    title = { Text("App Freezer") },
                    text = { Text("Suspend or restore apps. Availability depends on device and backend.") },
                    confirmButton = {
                        TextButton(onClick = { showInfoDialog = false }) { Text("OK") }
                    }
                )
            }

            if (showSettingsDialog) {
                AlertDialog(
                    onDismissRequest = { showSettingsDialog = false },
                    title = { Text("Freezer Settings") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Freeze tagged apps on screen off", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        "User apps only; protected apps and exclusions are skipped.",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = autoFreeze,
                                    onCheckedChange = {
                                        autoFreeze = it
                                        FreezerManager.setAutoFreezeEnabled(context, it)
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Restore on screen on", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                    Text(
                                        "Only restores apps this freezer suspended during screen-off.",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = autoUnfreeze,
                                    onCheckedChange = {
                                        autoUnfreeze = it
                                        FreezerManager.setAutoUnfreezeEnabled(context, it)
                                    }
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showSettingsDialog = false }) { Text("Done") }
                    }
                )
            }

            TopAppBar(
                title = { Text("App Freezer") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showInfoDialog = true }) {
                        Icon(Icons.Outlined.Info, contentDescription = "Info")
                    }
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                    if (selectionMode) {
                        IconButton(onClick = {
                            if (selectedPackages.size == filteredApps.size) {
                                selectedPackages.clear()
                            } else {
                                selectedPackages.clear()
                                selectedPackages.addAll(filteredApps.map { it.packageName })
                            }
                        }) {
                            Icon(Icons.Outlined.SelectAll, contentDescription = "Select All")
                        }
                        IconButton(onClick = {
                            selectionMode = false
                            selectedPackages.clear()
                        }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Exit Selection")
                        }
                    } else {
                        if (apps.any { it.isFrozenByUs }) {
                            IconButton(onClick = { confirmEmergencyUnfreeze = true }) {
                                Icon(Icons.Outlined.Restore, contentDescription = "Unfreeze all managed apps")
                            }
                        }
                        IconButton(onClick = { selectionMode = true }) {
                            Icon(Icons.Outlined.Checklist, contentDescription = "Batch Select")
                        }
                        IconButton(onClick = { refresh() }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Search and Controls
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Search apps or packages...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            // Screen-state automation
            // Tag Filter Chips
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(availableTags, key = { it }) { tag ->
                    FilterChip(
                        selected = selectedTag == tag,
                        onClick = { selectedTag = tag },
                        label = { Text(tag) }
                    )
                }
            }

            // Batch Action Buttons for Selected Tag
            if (selectedTag in FreezerManager.getAllCustomTags(context) && filteredApps.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { confirmFreezeTag = selectedTag },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Icon(Icons.Outlined.AcUnit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Freeze Tag")
                    }

                    FilledTonalButton(
                        onClick = { confirmUnfreezeTag = selectedTag },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.WbSunny, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unfreeze Tag")
                    }
                }
            }

            // Batch Action Bar for Multi-Select
            if (selectionMode && selectedPackages.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "${selectedPackages.size} selected",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                val targets = selectedPackages.toList()
                                scope.launch {
                                    var count = 0
                                    targets.forEach { pkg ->
                                        if (FreezerManager.freezeApp(context, pkg)) count++
                                    }
                                    Toast.makeText(context, "Froze $count/${targets.size} apps", Toast.LENGTH_SHORT).show()
                                    selectionMode = false
                                    selectedPackages.clear()
                                    refresh()
                                }
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) {
                            Icon(Icons.Outlined.AcUnit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Freeze")
                        }
                        FilledTonalButton(
                            onClick = {
                                val targets = selectedPackages.toList()
                                scope.launch {
                                    var count = 0
                                    targets.forEach { pkg ->
                                        if (FreezerManager.unfreezeApp(context, pkg)) count++
                                    }
                                    Toast.makeText(context, "Unfroze $count/${targets.size} apps", Toast.LENGTH_SHORT).show()
                                    selectionMode = false
                                    selectedPackages.clear()
                                    refresh()
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.WbSunny, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Unfreeze")
                        }
                    }
                }
            }

            // App List
            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                Text(
                    text = "${filteredApps.size} apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 8.dp,
                            end = 16.dp,
                            bottom = bottomPadding + 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val isSelected = app.packageName in selectedPackages
                            FreezerAppCard(
                                app = app,
                                selectionMode = selectionMode,
                                isSelected = isSelected,
                                onClick = {
                                    if (selectionMode) {
                                        if (isSelected) selectedPackages.remove(app.packageName)
                                        else selectedPackages.add(app.packageName)
                                    } else {
                                        selectedAppForDetails = app
                                    }
                                },
                                onLongClick = {
                                    if (!selectionMode) {
                                        selectionMode = true
                                        selectedPackages.add(app.packageName)
                                    }
                                },
                                onToggleFreeze = {
                                    scope.launch {
                                        val success = if (app.isFrozen) {
                                            FreezerManager.unfreezeApp(context, app.packageName)
                                        } else {
                                            FreezerManager.freezeApp(context, app.packageName)
                                        }
                                        if (success) {
                                            refresh()
                                        } else {
                                            Toast.makeText(context, "Action failed", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onManageTags = {
                                    selectedAppForTags = app
                                }
                            )
                        }
                    }
                    ScrollToTopButton(
                        listState = listState,
                        bottomPadding = bottomPadding,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
            }
        }
    }

    // Tag Editor Dialog

    confirmFreezeTag?.let { tag ->
        AlertDialog(
            onDismissRequest = { confirmFreezeTag = null },
            title = { Text("Freeze tag?") },
            text = { Text("Freeze all apps in \"$tag\"? Frozen apps may stop background activity until restored.") },
            confirmButton = { TextButton(onClick = { scope.launch { val count = FreezerManager.freezeTag(context, tag); Toast.makeText(context, "Froze $count apps in $tag", Toast.LENGTH_SHORT).show(); confirmFreezeTag = null; refresh() } }) { Text("Freeze") } },
            dismissButton = { TextButton(onClick = { confirmFreezeTag = null }) { Text("Cancel") } }
        )
    }
    confirmUnfreezeTag?.let { tag ->
        AlertDialog(
            onDismissRequest = { confirmUnfreezeTag = null },
            title = { Text("Unfreeze tag?") },
            text = { Text("Unfreeze all apps in \"$tag\"?") },
            confirmButton = { TextButton(onClick = { scope.launch { val count = FreezerManager.unfreezeTag(context, tag); Toast.makeText(context, "Unfroze $count apps in $tag", Toast.LENGTH_SHORT).show(); confirmUnfreezeTag = null; refresh() } }) { Text("Unfreeze") } },
            dismissButton = { TextButton(onClick = { confirmUnfreezeTag = null }) { Text("Cancel") } }
        )
    }

    if (confirmEmergencyUnfreeze) {
        AlertDialog(
            onDismissRequest = { confirmEmergencyUnfreeze = false },
            title = { Text("Restore managed apps?") },
            text = { Text("Unfreeze only the ${FreezerManager.getOwnedFrozenApps(context).size} apps suspended by this freezer. Apps suspended by other controllers will not be changed.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val count = FreezerManager.emergencyUnfreeze(context)
                        Toast.makeText(context, "Restored $count apps", Toast.LENGTH_SHORT).show()
                        confirmEmergencyUnfreeze = false
                        refresh()
                    }
                }) { Text("Restore apps") }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmergencyUnfreeze = false }) { Text("Cancel") }
            }
        )
    }

    selectedAppForTags?.let { app ->
        TagEditorDialog(
            app = app,
            onDismiss = { selectedAppForTags = null },
            onSave = { updatedTags ->
                FreezerManager.setAppTags(context, app.packageName, updatedTags)
                selectedAppForTags = null
                refresh()
            }
        )
    }

    selectedAppForDetails?.let { app ->
        AlertDialog(
            onDismissRequest = { selectedAppForDetails = null },
            title = { Text(app.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                    Text(
                        when {
                            app.isFrozenByUs -> "Suspended by App Freezer"
                            app.isFrozen -> "Suspended by another controller; this app will not override it"
                            app.isSystem -> "System app - protected from freezing"
                            app.isExcluded -> "Excluded from freezer rules"
                            app.canFreeze -> "Active Â· available to freeze"
                            else -> "Unavailable for safe freezing"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    app.frozenAt?.let {
                        val durationMinutes = ((System.currentTimeMillis() - it) / 60_000L).coerceAtLeast(0L)
                        Text("Frozen for ${durationMinutes / 60}h ${durationMinutes % 60}m")
                    }
                    if (app.tags.isNotEmpty()) Text("Rules: ${app.tags.joinToString()}")
                    if (!app.isSystem) {
                        TextButton(onClick = {
                            FreezerManager.setAppExcluded(context, app.packageName, !app.isExcluded)
                            selectedAppForDetails = app.copy(isExcluded = !app.isExcluded)
                            refresh()
                        }) {
                            Text(if (app.isExcluded) "Remove exclusion" else "Exclude from freeze rules")
                        }
                    }
                }
            },
            confirmButton = {
                if (app.isFrozenByUs || app.canFreeze) {
                    TextButton(onClick = {
                        scope.launch {
                            val success = if (app.isFrozenByUs) {
                                FreezerManager.unfreezeApp(context, app.packageName)
                            } else {
                                FreezerManager.freezeApp(context, app.packageName)
                            }
                            if (!success) {
                                Toast.makeText(context, "Could not change suspension state", Toast.LENGTH_SHORT).show()
                            }
                            selectedAppForDetails = null
                            refresh()
                        }
                    }) {
                        Text(if (app.isFrozenByUs) "Unfreeze" else "Freeze")
                    }
                } else {
                    TextButton(onClick = { selectedAppForDetails = null }) { Text("Done") }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedAppForDetails = null }) { Text("Close") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FreezerAppCard(
    app: FreezableApp,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFreeze: () -> Unit,
    onManageTags: () -> Unit
) {
    val context = LocalContext.current
    val iconBitmap by produceState<ImageBitmap?>(initialValue = null, app.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(app.packageName).toBitmap(96, 96).asImageBitmap()
            }.getOrNull()
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.secondaryContainer
                app.isFrozen -> MaterialTheme.colorScheme.surfaceContainerHigh
                else -> MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val currentIcon = iconBitmap
            if (currentIcon != null) {
                Image(
                    bitmap = currentIcon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Android, contentDescription = null)
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = app.label,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (app.isFrozen) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (app.isFrozenByUs) "SUSPENDED" else "OTHER CONTROLLER",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.errorContainer,
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = app.packageName,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (app.isSystem || app.isExcluded) {
                    Text(
                        text = if (app.isSystem) "System - protected" else "Excluded",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (app.tags.isNotEmpty()) {
                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        app.tags.forEach { tag ->
                            Text(
                                text = tag,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .background(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            if (selectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick() }
                )
            } else {
                IconButton(onClick = onManageTags) {
                    Icon(Icons.Outlined.Label, contentDescription = "Tags")
                }

                FilledIconButton(
                    onClick = onToggleFreeze,
                    enabled = app.canFreeze || app.isFrozenByUs,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (app.isFrozen)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.errorContainer,
                        contentColor = if (app.isFrozen)
                            MaterialTheme.colorScheme.onPrimary
                        else
                            MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Icon(
                        if (app.isFrozen) Icons.Outlined.WbSunny else Icons.Outlined.AcUnit,
                        contentDescription = if (app.isFrozen) "Unfreeze" else "Freeze"
                    )
                }
            }
        }
    }
}

@Composable
private fun TagEditorDialog(
    app: FreezableApp,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit
) {
    val context = LocalContext.current
    val currentTags = remember { mutableStateListOf(*app.tags.toTypedArray()) }
    var newTagInput by remember { mutableStateOf("") }
    val allTags = remember { FreezerManager.getAllCustomTags(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tags for ${app.label}") },
        text = {
            Column {
                Text("Select tags to assign:", fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))

                allTags.forEach { tag ->
                    val checked = tag in currentTags
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (checked) currentTags.remove(tag) else currentTags.add(tag)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                if (isChecked) currentTags.add(tag) else currentTags.remove(tag)
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(tag)
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newTagInput,
                        onValueChange = { newTagInput = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("New Tag") },
                        singleLine = true
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (newTagInput.isNotBlank()) {
                                val t = newTagInput.trim()
                                FreezerManager.addCustomTag(context, t)
                                currentTags.add(t)
                                newTagInput = ""
                            }
                        }
                    ) {
                        Text("Add")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(currentTags.toSet()) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
