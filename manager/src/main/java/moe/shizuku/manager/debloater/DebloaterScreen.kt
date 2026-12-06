package moe.shizuku.manager.debloater

import androidx.compose.animation.AnimatedVisibility

import android.widget.Toast
import android.content.Intent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import moe.shizuku.manager.ui.theme.OmniTokens
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.launch
import moe.shizuku.manager.ui.component.ScrollToTopButton
import java.text.DateFormat
import java.util.Date

private const val RECENT_INSTALL_WINDOW_MS = 7L * 24 * 60 * 60 * 1000
private const val LARGE_APK_SIZE_BYTES = 100L * 1024 * 1024

private enum class BatchAction {
    DISABLE,
    UNINSTALL
}

private enum class FilterTab(val label: String) {
    ALL("All"),
    RECOMMENDED("Recommended"),
    ADVANCED("Advanced"),
    EXPERT("Expert"),
    UNSAFE("Unsafe"),
    SYSTEM("UAD System"),
    USER_APPS("User apps"),
    SYSTEM_APPS("System apps"),
    OEM("OEM / ROM"),
    GOOGLE("Google"),
    CARRIER("Carrier"),
    DISABLED("Disabled"),
    UNINSTALLED("Uninstalled"),
    RECENTLY_INSTALLED("Recently installed"),
    LOW_RISK("Low risk"),
    MEDIUM_RISK("Medium risk"),
    HIGH_RISK("High risk"),
    CRITICAL("Critical"),
    UNRATED("Unrated"),
    LARGE("Large APKs")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DebloaterScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var apps by remember { mutableStateOf<List<DebloatApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(FilterTab.ALL) }
    var selectedApp by remember { mutableStateOf<DebloatApp?>(null) }
    var updatingDatabase by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    val selectedPackages = remember { mutableStateListOf<String>() }
    var batchAction by remember { mutableStateOf<BatchAction?>(null) }
    var batchExecuting by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    fun refreshApps() {
        scope.launch {
            loading = true
            apps = DebloaterManager.getInstalledApps(context)
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        refreshApps()
    }

    val filteredApps = remember(apps, searchQuery, selectedFilter) {
        apps.filter { app ->
            val matchesQuery = searchQuery.isBlank() ||
                    app.label.contains(searchQuery, ignoreCase = true) ||
                    app.packageName.contains(searchQuery, ignoreCase = true) ||
                    (app.uadEntry?.description?.contains(searchQuery, ignoreCase = true) == true)

            val matchesFilter = when (selectedFilter) {
                FilterTab.ALL -> true
                FilterTab.RECOMMENDED -> app.uadEntry?.removal == UadRemoval.RECOMMENDED
                FilterTab.ADVANCED -> app.uadEntry?.removal == UadRemoval.ADVANCED
                FilterTab.EXPERT -> app.uadEntry?.removal == UadRemoval.EXPERT
                FilterTab.UNSAFE -> app.uadEntry?.removal == UadRemoval.UNSAFE
                FilterTab.SYSTEM -> app.uadEntry?.removal == UadRemoval.SYSTEM
                FilterTab.USER_APPS -> !app.isSystem && app.state != AppState.UNINSTALLED
                FilterTab.SYSTEM_APPS -> app.isSystem
                FilterTab.OEM -> app.uadEntry?.list.equals("Oem", ignoreCase = true)
                FilterTab.GOOGLE -> app.uadEntry?.list.equals("Google", ignoreCase = true)
                FilterTab.CARRIER -> app.uadEntry?.list.equals("Carrier", ignoreCase = true)
                FilterTab.DISABLED -> app.state == AppState.DISABLED
                FilterTab.UNINSTALLED -> app.state == AppState.UNINSTALLED
                FilterTab.RECENTLY_INSTALLED ->
                    app.firstInstallTime > 0 &&
                        System.currentTimeMillis() - app.firstInstallTime <= RECENT_INSTALL_WINDOW_MS
                FilterTab.LOW_RISK -> app.removalRisk == RemovalRisk.LOW
                FilterTab.MEDIUM_RISK -> app.removalRisk == RemovalRisk.MEDIUM
                FilterTab.HIGH_RISK -> app.removalRisk == RemovalRisk.HIGH
                FilterTab.CRITICAL -> app.removalRisk == RemovalRisk.CRITICAL
                FilterTab.UNRATED -> app.removalRisk == RemovalRisk.UNKNOWN
                FilterTab.LARGE -> app.apkSizeBytes >= LARGE_APK_SIZE_BYTES
            }

            matchesQuery && matchesFilter
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Universal Debloater (UAD)")
                        Text(
                            "Inspect packages and review risk before making changes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (selectionMode) {
                        IconButton(onClick = {
                            val visiblePackages = filteredApps
                                .filterNot { it.state == AppState.UNINSTALLED }
                                .map { it.packageName }
                            if (visiblePackages.all { it in selectedPackages }) {
                                selectedPackages.removeAll(visiblePackages.toSet())
                            } else {
                                selectedPackages.addAll(visiblePackages.filterNot { it in selectedPackages })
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
                        IconButton(onClick = { selectionMode = true }) {
                            Icon(Icons.Outlined.Checklist, contentDescription = "Batch Select")
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    updatingDatabase = true
                                    Toast.makeText(context, "Updating UAD list from GitHub...", Toast.LENGTH_SHORT).show()
                                    val result = UadRepository.updateFromRemote(context)
                                    updatingDatabase = false
                                    result.onSuccess { count ->
                                        Toast.makeText(context, "Updated $count UAD definitions", Toast.LENGTH_SHORT).show()
                                        refreshApps()
                                    }.onFailure { e ->
                                        Toast.makeText(context, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            enabled = !updatingDatabase
                        ) {
                            if (updatingDatabase) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Outlined.CloudDownload, contentDescription = "Update UAD Database")
                            }
                        }
                        IconButton(onClick = { refreshApps() }, enabled = !loading) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                        }
                    }
                }
            )
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .padding(bottom = bottomPadding)
        ) {
            // Search Input
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Search apps, packages, or descriptions...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )

            // Filter Chips
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(FilterTab.entries, key = { it.name }) { tab ->
                    FilterChip(
                        selected = selectedFilter == tab,
                        onClick = { selectedFilter = tab },
                        label = { Text(tab.label) }
                    )
                }
            }

            val showOverview by remember {
                derivedStateOf {
                    listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
                }
            }
            AnimatedVisibility(visible = showOverview) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text("Package overview", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${apps.size} packages · ${apps.count { it.uadEntry?.removal == UadRemoval.RECOMMENDED }} UAD-recommended · " +
                                "${apps.count { it.state == AppState.DISABLED }} disabled · " +
                                "${apps.count { it.state == AppState.UNINSTALLED }} removed for this user",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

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
                        OutlinedButton(
                            onClick = { batchAction = BatchAction.DISABLE },
                            enabled = !batchExecuting
                        ) {
                            Text("Disable")
                        }
                        Button(
                            onClick = { batchAction = BatchAction.UNINSTALL },
                            enabled = !batchExecuting,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("Uninstall")
                        }
                    }
                }
            }

            if (loading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Auditing installed packages with UAD database...")
                    }
                }
            } else {
                Text(
                    text = "${filteredApps.size} packages listed",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val isSelected = app.packageName in selectedPackages
                            DebloatAppCard(
                                app = app,
                                selectionMode = selectionMode,
                                isSelected = isSelected,
                                onClick = {
                                    if (selectionMode) {
                                            if (app.state != AppState.UNINSTALLED) {
                                                if (isSelected) selectedPackages.remove(app.packageName)
                                                else selectedPackages.add(app.packageName)
                                            }
                                    } else {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        selectedApp = app
                                    }
                                },
                                onLongClick = {
                                    if (!selectionMode && app.state != AppState.UNINSTALLED) {
                                        selectionMode = true
                                        selectedPackages.add(app.packageName)
                                    }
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

    batchAction?.let { action ->
        val targets = apps.filter {
            it.packageName in selectedPackages && it.state != AppState.UNINSTALLED
        }
        val blockedByCritical = targets.any { it.removalRisk == RemovalRisk.CRITICAL }
        AlertDialog(
            onDismissRequest = { if (!batchExecuting) batchAction = null },
            title = {
                Text(
                    if (action == BatchAction.UNINSTALL) "Review ${targets.size} removals"
                    else "Review ${targets.size} disables"
                )
            },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        if (action == BatchAction.UNINSTALL) {
                            "Uninstall for the current Android user only. System packages may be restorable if they remain on the image."
                        } else {
                            "Disable for the current Android user. Re-enable from the Disabled filter."
                        }
                    )
                    Text("UAD tiers are advisory and do not replace device-specific dependency analysis.")
                    targets.forEach { target ->
                        Text("${target.label} — ${target.removalRisk.displayName}")
                        val neededBy = target.uadEntry?.neededBy.orEmpty()
                        if (neededBy.isNotEmpty()) {
                            Text(
                                "Possible dependents: ${neededBy.joinToString()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    if (blockedByCritical) {
                        Text(
                            "Batch action blocked: remove Critical packages from the selection and review them individually.",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            batchExecuting = true
                            var ok = 0
                            val failures = mutableListOf<String>()
                            targets.forEach { target ->
                                val result = when (action) {
                                    BatchAction.DISABLE ->
                                        DebloaterManager.disablePackage(target.packageName)
                                    BatchAction.UNINSTALL ->
                                        DebloaterManager.uninstallForCurrentUser(target.packageName)
                                }
                                if (result.isSuccess) ok++
                                else {
                                    failures += "${target.packageName}: ${
                                        result.exceptionOrNull()?.message ?: "operation failed"
                                    }"
                                }
                            }
                            batchExecuting = false
                            batchAction = null
                            val verb = if (action == BatchAction.DISABLE) "Disabled" else "Uninstalled"
                            val summary = if (failures.isEmpty()) {
                                "$verb $ok/${targets.size} packages for this user"
                            } else {
                                "$verb $ok/${targets.size}; failed: ${failures.take(2).joinToString()}"
                            }
                            Toast.makeText(context, summary, Toast.LENGTH_LONG).show()
                            selectionMode = false
                            selectedPackages.clear()
                            refreshApps()
                        }
                    },
                    enabled = !batchExecuting && targets.isNotEmpty() && !blockedByCritical
                ) {
                    Text(if (action == BatchAction.UNINSTALL) "Uninstall for user" else "Disable")
                }
            },
            dismissButton = {
                TextButton(onClick = { batchAction = null }, enabled = !batchExecuting) { Text("Cancel") }
            }
        )
    }

    selectedApp?.let { app ->
        AppActionBottomSheet(
            app = app,
            onDismiss = { selectedApp = null },
            onRefresh = {
                selectedApp = null
                refreshApps()
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DebloatAppCard(
    app: DebloatApp,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected)
                MaterialTheme.colorScheme.secondaryContainer
            else
                MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick() },
                    enabled = app.state != AppState.UNINSTALLED
                )
            }

            val bitmap = remember(app.icon) {
                app.icon?.let { runCatching { it.toBitmap(96, 96).asImageBitmap() }.getOrNull() }
            }

            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (app.isSystem) Icons.Outlined.Android else Icons.Outlined.Apps,
                        contentDescription = null,
                        tint = OmniTokens.brandPrimary()
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    val risk = app.removalRisk
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = risk.color.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = risk.displayName,
                            color = risk.color,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "${app.versionName ?: "Version unknown"} · " +
                        if (app.apkSizeBytes > 0) {
                            android.text.format.Formatter.formatShortFileSize(
                                LocalContext.current,
                                app.apkSizeBytes
                            ) + " APK"
                        } else {
                            "APK size unavailable"
                        },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val desc = app.uadEntry?.description
                if (!desc.isNullOrBlank()) {
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            if (app.state != AppState.ACTIVE) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = app.state.color.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = app.state.label,
                        color = app.state.color,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppActionBottomSheet(
    app: DebloatApp,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var executing by remember { mutableStateOf(false) }
    var confirmDebloat by remember { mutableStateOf(false) }
    var confirmClearData by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            val removal = app.uadEntry?.removal ?: if (app.isSystem) UadRemoval.SYSTEM else UadRemoval.UNKNOWN
            val risk = app.removalRisk
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = risk.color.copy(alpha = 0.15f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Risk: ${risk.displayName} · UAD tier: ${removal.displayName} (${app.uadEntry?.list ?: "Unrated"})",
                        fontWeight = FontWeight.Bold,
                        color = risk.color
                    )
                    Text(
                        text = "This estimate comes from the UAD package list and is not a device-specific dependency scan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Package information",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Version: ${app.versionName ?: "Unknown"} · " +
                    "APK: ${if (app.apkSizeBytes > 0) android.text.format.Formatter.formatShortFileSize(context, app.apkSizeBytes) else "Unavailable"}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "Installed by: ${app.installerPackage ?: "Unknown or preinstalled"}",
                style = MaterialTheme.typography.bodySmall
            )
            if (app.firstInstallTime > 0) {
                Text(
                    text = "First installed: ${DateFormat.getDateTimeInstance().format(Date(app.firstInstallTime))}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(
                text = if (app.isSystem) "System package" else "User-installed package",
                style = MaterialTheme.typography.bodySmall
            )

            if (!app.uadEntry?.description.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Possible removal impact",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                val desc = app.uadEntry?.description
                if (!desc.isNullOrBlank()) {
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            val deps = app.uadEntry?.dependencies
            val neededBy = app.uadEntry?.neededBy
            Spacer(modifier = Modifier.height(8.dp))
            if (!deps.isNullOrEmpty()) {
                Text(
                    text = "UAD dependencies: ${deps.joinToString()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (!neededBy.isNullOrEmpty()) {
                Text(
                    text = "Packages listed as depending on this: ${neededBy.joinToString()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (deps.isNullOrEmpty() && neededBy.isNullOrEmpty()) {
                Text(
                    text = "No dependency entries are listed. This does not prove that no installed app depends on it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Suggested action: " + when (risk) {
                    RemovalRisk.LOW -> "UAD recommends removal; verify the package's role first."
                    RemovalRisk.MEDIUM -> "Remove only if you do not use the related feature; disable first when unsure."
                    RemovalRisk.HIGH -> "Prefer disabling and verify OEM, carrier, and system dependencies."
                    RemovalRisk.CRITICAL -> "Do not remove or disable this critical package."
                    RemovalRisk.UNKNOWN -> "No curated rating is available; do not assume it is safe to remove."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (risk == RemovalRisk.CRITICAL || risk == RemovalRisk.HIGH) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (app.state == AppState.UNINSTALLED) {
                    Button(
                        onClick = {
                            scope.launch {
                                executing = true
                                val res = DebloaterManager.restoreForCurrentUser(app.packageName)
                                executing = false
                                res.onSuccess {
                                    Toast.makeText(context, "Restored for this user", Toast.LENGTH_SHORT).show()
                                    onRefresh()
                                }.onFailure {
                                    Toast.makeText(context, "Failed: ${it.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = !executing,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Restore, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore for this user")
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                executing = true
                                val res = if (app.state == AppState.DISABLED) {
                                    DebloaterManager.enablePackage(app.packageName)
                                } else {
                                    DebloaterManager.disablePackage(app.packageName)
                                }
                                executing = false
                                res.onSuccess {
                                    Toast.makeText(context, "State updated", Toast.LENGTH_SHORT).show()
                                    onRefresh()
                                }.onFailure {
                                    Toast.makeText(context, "Failed: ${it.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = !executing &&
                            (app.state == AppState.DISABLED || risk != RemovalRisk.CRITICAL),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            if (app.state == AppState.DISABLED) Icons.Outlined.CheckCircle else Icons.Outlined.Block,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (app.state == AppState.DISABLED) "Enable" else "Disable")
                    }

                    Button(
                        onClick = { confirmDebloat = true },
                        enabled = !executing && risk != RemovalRisk.CRITICAL,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Uninstall for user")
                    }
                }
            }

            if (risk == RemovalRisk.CRITICAL && app.state != AppState.UNINSTALLED) {
                Text(
                    text = "Disable, uninstall, and data-clear actions are blocked for critical UAD entries.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { confirmClearData = true },
                enabled = !executing &&
                    app.state != AppState.UNINSTALLED &&
                    risk != RemovalRisk.CRITICAL,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.CleaningServices, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Clear App Data & Cache")
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            executing = true
                            val result = DebloaterManager.forceStopForCurrentUser(app.packageName)
                            executing = false
                            result.onSuccess {
                                Toast.makeText(context, "App stopped", Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(context, "Failed: ${it.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = !executing && app.state != AppState.UNINSTALLED,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Block, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Force stop")
                }
                OutlinedButton(
                    onClick = {
                        val report = buildString {
                            appendLine("Application: ${app.label}")
                            appendLine("Package: ${app.packageName}")
                            appendLine("Version: ${app.versionName ?: "Unknown"}")
                            appendLine("System package: ${app.isSystem}")
                            appendLine("State: ${app.state.label}")
                            appendLine("Install source: ${app.installerPackage ?: "Unknown"}")
                            appendLine("APK size: ${app.apkSizeBytes}")
                            appendLine("UAD category: ${app.uadEntry?.list ?: "Unrated"}")
                            appendLine("Risk estimate: ${app.removalRisk.displayName}")
                            appendLine("Impact: ${app.uadEntry?.description ?: "No UAD impact data"}")
                            appendLine("Dependencies: ${app.uadEntry?.dependencies.orEmpty().joinToString()}")
                            appendLine("Needed by: ${app.uadEntry?.neededBy.orEmpty().joinToString()}")
                        }
                        context.startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND)
                                    .setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, report),
                                "Export package info"
                            )
                        )
                    },
                    enabled = app.state != AppState.UNINSTALLED,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export info")
                }
            }
        }
    }

    if (confirmDebloat) {
        AlertDialog(
            onDismissRequest = { if (!executing) confirmDebloat = false },
            title = { Text("Pre-removal safety check") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Uninstall ${app.label} for the current Android user?")
                    Text("Package: ${app.packageName}")
                    Text("Risk: ${app.removalRisk.displayName} · UAD tier: ${app.uadEntry?.removal?.displayName ?: "Unrated"}")
                    Text(app.uadEntry?.description?.takeIf(String::isNotBlank)
                        ?: "No device-specific removal impact information is available.")
                    val dependents = app.uadEntry?.neededBy.orEmpty()
                    if (dependents.isNotEmpty()) {
                        Text("UAD lists these dependents: ${dependents.joinToString()}")
                    } else {
                        Text("No UAD dependent packages are listed; runtime dependencies have not been checked.")
                    }
                    Text(
                        if (app.isSystem) {
                            "Recovery may be possible with install-existing if the package remains on the system image."
                        } else {
                            "This is a user-installed app. Reinstall it from its original source if needed."
                        }
                    )
                    Text("Only this user is targeted. App data is kept where Android supports it.")
                }
            },
            confirmButton = { TextButton(onClick = { scope.launch { executing = true; val res = DebloaterManager.uninstallForCurrentUser(app.packageName); executing = false; confirmDebloat = false; res.onSuccess { Toast.makeText(context, "Uninstalled for this user", Toast.LENGTH_SHORT).show(); onRefresh() }.onFailure { Toast.makeText(context, "Failed: ${it.message}", Toast.LENGTH_LONG).show() } } }, enabled = !executing && app.removalRisk != RemovalRisk.CRITICAL) { Text("Uninstall for user") } },
            dismissButton = { TextButton(onClick = { confirmDebloat = false }, enabled = !executing) { Text("Cancel") } }
        )
    }
    if (confirmClearData) {
        AlertDialog(
            onDismissRequest = { if (!executing) confirmClearData = false },
            title = { Text("Clear data and cache?") },
            text = { Text("Clear app data and cache for ${app.label} (${app.packageName})? This cannot be undone.") },
            confirmButton = { TextButton(onClick = { scope.launch { executing = true; val res = DebloaterManager.clearData(app.packageName); executing = false; confirmClearData = false; res.onSuccess { Toast.makeText(context, "Data cleared", Toast.LENGTH_SHORT).show(); onRefresh() }.onFailure { Toast.makeText(context, "Failed: ${it.message}", Toast.LENGTH_LONG).show() } } }, enabled = !executing) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClearData = false }, enabled = !executing) { Text("Cancel") } }
        )
    }
}
