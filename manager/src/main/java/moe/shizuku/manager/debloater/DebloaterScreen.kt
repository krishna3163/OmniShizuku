package moe.shizuku.manager.debloater

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.manage.PackageTools
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.ui.component.AppIconCache
import moe.shizuku.manager.ui.component.rowKey
import moe.shizuku.manager.ui.compose.BounceDefaults
import moe.shizuku.manager.ui.compose.BouncyAssistChip
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillFilterChipRow
import moe.shizuku.manager.ui.compose.bounceScale
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.ShizukuSystemApis
import moe.shizuku.manager.utils.UserHandleCompat
import org.json.JSONArray
import org.json.JSONObject

private enum class DebloatStateFilter(val label: String) {
    ALL("All"),
    INSTALLED("Installed"),
    UNINSTALLED("Uninstalled"),
    DISABLED("Disabled")
}

private enum class DebloatOriginFilter(val label: String) {
    ALL("All Apps"),
    SYSTEM("System"),
    USER("User"),
    PREINSTALLED("Preinstalled")
}

private data class DebloatAppItem(
    val packageInfo: PackageInfo,
    val label: String,
    val isSystem: Boolean,
    val isPreinstalled: Boolean,
    val isInstalledForUser: Boolean,
    val isEnabled: Boolean,
    val installSource: String?,
    val apkSizeBytes: Long,
    val uadEntry: UadEntry?
) {
    val safety: UadSafety get() = uadEntry?.removal ?: UadSafety.UNLISTED
    val riskLevel: DebloatRiskLevel get() = safety.riskLevel
    val category: String get() = uadEntry?.list ?: if (isSystem) "System" else "User"
    val rowKey: String get() = packageInfo.rowKey()
}

private const val DEBLOAT_PREFS = "uad_debloater_prefs"
private const val KEY_DEBLOATED_HISTORY = "debloated_packages"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebloaterScreen(
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    embedded: Boolean = false,
    defaultBatchAction: String = "Disable",
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var items by remember { mutableStateOf<List<DebloatAppItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var shizukuReady by remember { mutableStateOf(ShizukuStateMachine.isRunning()) }
    var searchQuery by remember { mutableStateOf("") }
    var stateFilter by remember { mutableStateOf(DebloatStateFilter.INSTALLED) }
    var originFilter by remember { mutableStateOf(DebloatOriginFilter.ALL) }
    var safetyFilter by remember { mutableStateOf<UadSafety?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf("All") }
    var selectedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var detailItem by remember { mutableStateOf<DebloatAppItem?>(null) }
    var confirmAction by remember { mutableStateOf<Pair<String, List<DebloatAppItem>>?>(null) }
    var showHistoryDialog by remember { mutableStateOf(false) }

    var syncingDb by remember { mutableStateOf(false) }
    var syncProgress by remember { mutableStateOf<Float?>(null) }
    var dbSynced by remember { mutableStateOf(UadDatabase.hasSyncedDatabase(context)) }
    var dbCount by remember { androidx.compose.runtime.mutableIntStateOf(0) }

    var batchRunning by remember { mutableStateOf(false) }
    var batchProgress by remember { mutableStateOf(0f) }
    var batchStatus by remember { mutableStateOf<String?>(null) }

    var debloatedHistory by remember {
        val set = context.getSharedPreferences(DEBLOAT_PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_DEBLOATED_HISTORY, emptySet())
            ?.toSet() ?: emptySet()
        mutableStateOf(set)
    }

    fun recordDebloated(pkgs: Collection<String>, removed: Boolean) {
        val next = if (removed) debloatedHistory + pkgs else debloatedHistory - pkgs.toSet()
        debloatedHistory = next
        context.getSharedPreferences(DEBLOAT_PREFS, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_DEBLOATED_HISTORY, next).apply()
    }

    fun loadPackages() {
        scope.launch {
            loading = true
            val running = ShizukuStateMachine.isRunning()
            shizukuReady = running
            val loaded = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val db = UadDatabase.getDatabase(context)
                dbCount = db.size
                val flags = PackageManager.MATCH_UNINSTALLED_PACKAGES
                val raw = if (running) {
                    ShizukuSystemApis.getInstalledPackages(flags.toLong(), UserHandleCompat.myUserId())
                } else emptyList()
                val list = if (raw.isNotEmpty()) raw else runCatching { pm.getInstalledPackages(flags) }.getOrDefault(emptyList())
                AppIconCache.preloadLabels(pm, list)
                list.distinctBy { it.rowKey() }
                    .mapNotNull { pi ->
                        val ai = pi.applicationInfo ?: return@mapNotNull null
                        val installedForUser = (ai.flags and ApplicationInfo.FLAG_INSTALLED) != 0
                        val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                        val isPreinstalled = isSystem || (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                        val label = AppIconCache.getLabel(pm, pi)
                        val sourcePkg = runCatching {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                                pm.getInstallSourceInfo(pi.packageName).installingPackageName
                            } else {
                                @Suppress("DEPRECATION")
                                pm.getInstallerPackageName(pi.packageName)
                            }
                        }.getOrNull()
                        val apkSize = runCatching {
                            ai.sourceDir?.let { java.io.File(it).takeIf { f -> f.isFile }?.length() } ?: 0L
                        }.getOrDefault(0L)
                        DebloatAppItem(
                            packageInfo = pi,
                            label = label,
                            isSystem = isSystem,
                            isPreinstalled = isPreinstalled,
                            isInstalledForUser = installedForUser,
                            isEnabled = ai.enabled,
                            installSource = sourcePkg,
                            apkSizeBytes = apkSize,
                            uadEntry = db[pi.packageName]
                        )
                    }
                    .sortedWith(compareBy<DebloatAppItem> { it.safety.rank }.thenBy { it.label.lowercase() })
            }
            items = loaded
            loading = false
        }
    }

    LaunchedEffect(Unit) { loadPackages() }

    val categories = remember(items) {
        listOf("All") + items.map { it.category }.distinct().sorted()
    }

    val filtered = remember(items, searchQuery, stateFilter, originFilter, safetyFilter, categoryFilter) {
        val q = searchQuery.trim().lowercase()
        items.filter { item ->
            val stateOk = when (stateFilter) {
                DebloatStateFilter.ALL -> true
                DebloatStateFilter.INSTALLED -> item.isInstalledForUser
                DebloatStateFilter.UNINSTALLED -> !item.isInstalledForUser
                DebloatStateFilter.DISABLED -> item.isInstalledForUser && !item.isEnabled
            }
            val originOk = when (originFilter) {
                DebloatOriginFilter.ALL -> true
                DebloatOriginFilter.SYSTEM -> item.isSystem
                DebloatOriginFilter.USER -> !item.isSystem
                DebloatOriginFilter.PREINSTALLED -> item.isPreinstalled
            }
            val safetyOk = safetyFilter == null || item.safety == safetyFilter
            val catOk = categoryFilter == "All" || item.category == categoryFilter
            val queryOk = q.isEmpty() ||
                item.label.lowercase().contains(q) ||
                item.packageInfo.packageName.lowercase().contains(q) ||
                (item.uadEntry?.description?.lowercase()?.contains(q) == true)
            stateOk && originOk && safetyOk && catOk && queryOk
        }
    }

    val safetyCounts = remember(items, stateFilter) {
        val base = items.filter { item ->
            when (stateFilter) {
                DebloatStateFilter.ALL -> true
                DebloatStateFilter.INSTALLED -> item.isInstalledForUser
                DebloatStateFilter.UNINSTALLED -> !item.isInstalledForUser
                DebloatStateFilter.DISABLED -> item.isInstalledForUser && !item.isEnabled
            }
        }
        UadSafety.entries.associateWith { safety -> base.count { it.safety == safety } }
    }

    fun runBatch(action: String, targets: List<DebloatAppItem>) {
        if (batchRunning || targets.isEmpty()) return
        if (!ShizukuStateMachine.isRunning()) {
            Toast.makeText(context, "Start Shizuku first to run debloat actions.", Toast.LENGTH_SHORT).show()
            return
        }
        batchRunning = true
        batchProgress = 0f
        scope.launch {
            var successCount = 0
            var skippedProtected = 0
            var lastFailureMessage: String? = null
            val succeededPkgs = mutableListOf<String>()
            val total = targets.size
            withContext(Dispatchers.IO) {
                targets.forEachIndexed { index, item ->
                    val pkg = item.packageInfo.packageName
                    if ((action == "Uninstall" || action == "Disable") && UadDatabase.isEssentialProtected(pkg, item.safety)) {
                        skippedProtected++
                        batchProgress = (index + 1).toFloat() / total.toFloat()
                        return@forEachIndexed
                    }
                    batchStatus = "$action ${item.label} (${index + 1}/$total)"
                    val ok = when (action) {
                        "Uninstall" -> {
                            val res = CantaPackageOperations.uninstall(context, pkg, resetToFactory = true)
                            if (!res.success && res.message.isNotBlank()) lastFailureMessage = res.message
                            res.success
                        }
                        "Disable" -> PackageTools.setDisabled(context, pkg, true)
                        "Enable" -> PackageTools.setDisabled(context, pkg, false)
                        "Restore" -> {
                            val res = CantaPackageOperations.reinstall(context, pkg)
                            if (!res.success && res.message.isNotBlank()) lastFailureMessage = res.message
                            res.success
                        }
                        else -> false
                    }
                    if (ok) {
                        successCount++
                        succeededPkgs += pkg
                    }
                    batchProgress = (index + 1).toFloat() / total.toFloat()
                }
            }
            when (action) {
                "Uninstall" -> recordDebloated(succeededPkgs, removed = true)
                "Restore" -> recordDebloated(succeededPkgs, removed = false)
            }
            batchRunning = false
            batchStatus = null
            selectedPackages = emptySet()
            val msg = when {
                successCount == 0 && skippedProtected == total && total > 0 ->
                    "Skipped $skippedProtected protected essential package(s)"
                successCount == 0 && total > 0 && !lastFailureMessage.isNullOrBlank() ->
                    "$action failed (0 / $total): $lastFailureMessage"
                successCount == 0 && total > 0 ->
                    "$action failed (0 / $total) — check Shizuku connection"
                skippedProtected > 0 ->
                    "$action completed: $successCount / $total ($skippedProtected protected skipped)"
                else ->
                    "$action completed: $successCount / $total"
            }
            Toast.makeText(context, msg, if (successCount == 0) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
            loadPackages()
        }
    }

    detailItem?.let { item ->
        DebloatAppDetailDialog(
            item = item,
            shizukuReady = shizukuReady,
            onDismiss = { detailItem = null },
            onAction = { action ->
                detailItem = null
                if (action == "Uninstall" && (item.safety == UadSafety.EXPERT || item.safety == UadSafety.UNSAFE)) {
                    confirmAction = action to listOf(item)
                } else {
                    runBatch(action, listOf(item))
                }
            }
        )
    }

    confirmAction?.let { (action, targets) ->
        val hasUnsafe = targets.any { it.safety == UadSafety.UNSAFE || it.safety == UadSafety.EXPERT }
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            icon = {
                Icon(
                    Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = if (hasUnsafe) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("$action ${targets.size} app(s)?") },
            text = {
                Text(
                    if (hasUnsafe) {
                        "Warning: Selection includes Expert/Unsafe system packages. Removing them may break device features. You can restore system apps anytime from the Uninstalled tab."
                    } else {
                        "Proceed with $action on ${targets.size} selected package(s)? System packages can be restored anytime via Restore."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmAction = null
                        runBatch(action, targets)
                    },
                    colors = if (hasUnsafe) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors()
                ) {
                    Text(action)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmAction = null }) { Text("Cancel") }
            }
        )
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Debloat Backup & History (${debloatedHistory.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (debloatedHistory.isEmpty()) {
                        Text(
                            "No packages have been uninstalled from Debloater yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            "Previously uninstalled packages can be exported as JSON or restored in one tap.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        debloatedHistory.take(12).forEach { pkg ->
                            Text("• $pkg", style = MaterialTheme.typography.bodySmall)
                        }
                        if (debloatedHistory.size > 12) {
                            Text("...and ${debloatedHistory.size - 12} more", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = {
                if (debloatedHistory.isNotEmpty()) {
                    FilledTonalButton(onClick = {
                        val restoreTargets = items.filter { it.packageInfo.packageName in debloatedHistory && !it.isInstalledForUser }
                        showHistoryDialog = false
                        if (restoreTargets.isEmpty()) {
                            Toast.makeText(context, "All recorded packages are already installed.", Toast.LENGTH_SHORT).show()
                        } else {
                            runBatch("Restore", restoreTargets)
                        }
                    }) {
                        Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Restore All")
                    }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (debloatedHistory.isNotEmpty()) {
                        TextButton(onClick = {
                            val json = JSONObject().put("debloated", JSONArray(debloatedHistory.toList())).toString(2)
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("UAD Debloat Backup", json))
                            Toast.makeText(context, "Backup JSON copied to clipboard", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export JSON")
                        }
                    }
                    TextButton(onClick = { showHistoryDialog = false }) { Text("Close") }
                }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Debloat Package List") },
            text = {
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    label = { Text("Paste JSON array or { \"packages\": [...] }") },
                    modifier = Modifier.fillMaxWidth().height(160.dp)
                )
            },
            confirmButton = {
                Button(onClick = {
                    val imported = UadDatabase.importListJson(importJsonText).toSet()
                    val matched = items.filter {
                        it.packageInfo.packageName in imported &&
                            !UadDatabase.isEssentialProtected(it.packageInfo.packageName, it.safety)
                    }.map { it.packageInfo.packageName }.toSet()
                    selectedPackages = matched
                    showImportDialog = false
                    Toast.makeText(context, "Matched ${matched.size} safe packages from list", Toast.LENGTH_SHORT).show()
                }) { Text("Select Matched") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            if (!embedded) TopAppBar(
                title = { Text("Universal Debloater (UAD)") },
                windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showHistoryDialog = true }) {
                        Icon(Icons.Outlined.History, contentDescription = "Backup & Restore History")
                    }
                    IconButton(onClick = { loadPackages() }, enabled = !loading && !batchRunning) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh packages")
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
            AnimatedVisibility(visible = loading || syncingDb || batchRunning, enter = fadeIn(), exit = fadeOut()) {
                val target = when {
                    batchRunning -> batchProgress
                    syncingDb -> syncProgress ?: 0f
                    else -> 0f
                }
                val animProg by animateFloatAsState(
                    targetValue = target.coerceIn(0f, 1f),
                    animationSpec = tween(durationMillis = 150),
                    label = "uadProgress"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val label = when {
                        batchRunning -> batchStatus ?: "Processing..."
                        syncingDb -> syncProgress?.let { "Syncing UAD-NG database... ${(it * 100).toInt()}%" } ?: "Syncing UAD-NG database..."
                        else -> "Loading packages..."
                    }
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    if (batchRunning || (syncingDb && syncProgress != null)) {
                        LinearWavyProgressIndicator(
                            progress = { animProg },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    } else {
                        LinearWavyProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = bottomPadding + 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "uad-header-card") {
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        containerColor = GlassPillDefaults.containerColor(alpha = 0.72f),
                        borderBrush = GlassPillDefaults.containerBorderBrush(),
                        tonalElevation = 4.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (shizukuReady) "Built-in UAD-NG Ready" else "Shizuku Not Running",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (shizukuReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = "${items.count { it.isInstalledForUser }} installed · ${items.count { !it.isInstalledForUser }} uninstalled · $dbCount UAD rules (${if (dbSynced) "Synced" else "Built-in"})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val syncInteraction = remember { MutableInteractionSource() }
                                FilledTonalButton(
                                    enabled = !syncingDb,
                                    interactionSource = syncInteraction,
                                    shape = CircleShape,
                                    modifier = Modifier.bounceScale(syncInteraction, pressedScale = BounceDefaults.PillPressedScale),
                                    onClick = {
                                        syncingDb = true
                                        syncProgress = null
                                        scope.launch {
                                            val res = UadDatabase.syncOnlineDatabase(context) { p -> syncProgress = p }
                                            syncingDb = false
                                            syncProgress = null
                                            res.fold(
                                                onSuccess = { count ->
                                                    dbSynced = true
                                                    dbCount = count
                                                    Toast.makeText(context, "Synced $count UAD-NG rules", Toast.LENGTH_SHORT).show()
                                                    loadPackages()
                                                },
                                                onFailure = { err ->
                                                    Toast.makeText(context, "Sync failed: ${err.message}", Toast.LENGTH_LONG).show()
                                                }
                                            )
                                        }
                                    }
                                ) {
                                    Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (dbSynced) "Update DB" else "Sync Full DB", maxLines = 1)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val selectInteraction = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = {
                                        val recKeys = filtered
                                            .filter { it.safety == UadSafety.RECOMMENDED && it.isInstalledForUser }
                                            .map { it.packageInfo.packageName }
                                            .toSet()
                                        selectedPackages = if (selectedPackages.containsAll(recKeys) && recKeys.isNotEmpty()) {
                                            selectedPackages - recKeys
                                        } else {
                                            selectedPackages + recKeys
                                        }
                                    },
                                    interactionSource = selectInteraction,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, GlassPillDefaults.containerBorderColor(alpha = 0.55f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .bounceScale(selectInteraction, pressedScale = BounceDefaults.PillPressedScale)
                                ) {
                                    Icon(Icons.Outlined.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Select Recommended", maxLines = 1)
                                }
                                if (selectedPackages.isNotEmpty()) {
                                    BouncyAssistChip(
                                        onClick = { selectedPackages = emptySet() },
                                        shape = CircleShape,
                                        label = { Text("Clear (${selectedPackages.size})", maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "uad-filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = CircleShape,
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.68f),
                            borderBrush = GlassPillDefaults.containerBorderBrush(),
                            tonalElevation = 2.dp
                        ) {
                            TextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Search apps, packages, or UAD descriptions", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = CircleShape,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                )
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val origins = DebloatOriginFilter.entries
                            SlidingPillFilterChipRow(
                                chips = origins.map { it.label },
                                selectedIndex = origins.indexOf(originFilter).coerceAtLeast(0),
                                onChipSelected = { idx -> originFilter = origins[idx] },
                                scrollable = true,
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.weight(1f)
                            )
                            BouncyAssistChip(
                                onClick = { showImportDialog = true },
                                shape = CircleShape,
                                label = { Text("Import JSON", maxLines = 1) }
                            )
                        }

                        val stateEntries = DebloatStateFilter.entries
                        SlidingPillFilterChipRow(
                            chips = stateEntries.map { it.label },
                            selectedIndex = stateEntries.indexOf(stateFilter).coerceAtLeast(0),
                            onChipSelected = { idx -> stateFilter = stateEntries[idx] },
                            scrollable = true,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        val safetyChips = listOf("All Safety") + UadSafety.entries.map { s -> "${s.label} (${safetyCounts[s] ?: 0})" }
                        val safetySelectedIdx = safetyFilter?.let { UadSafety.entries.indexOf(it) + 1 } ?: 0
                        SlidingPillFilterChipRow(
                            chips = safetyChips,
                            selectedIndex = safetySelectedIdx,
                            onChipSelected = { idx ->
                                safetyFilter = if (idx == 0) null else UadSafety.entries[idx - 1]
                            },
                            scrollable = true,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        SlidingPillFilterChipRow(
                            chips = categories,
                            selectedIndex = categories.indexOf(categoryFilter).coerceAtLeast(0),
                            onChipSelected = { idx -> categoryFilter = categories[idx] },
                            scrollable = true,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (!loading && filtered.isEmpty()) {
                    item(key = "uad-empty") {
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.66f),
                            borderBrush = GlassPillDefaults.containerBorderBrush(),
                            tonalElevation = 2.dp
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("No matching packages", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Try switching the state or safety filter above.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.rowKey }) { item ->
                        val pkg = item.packageInfo.packageName
                        val checked = pkg in selectedPackages
                        DebloatRow(
                            item = item,
                            checked = checked,
                            modifier = Modifier.animateItem(),
                            onToggleCheck = {
                                selectedPackages = if (checked) selectedPackages - pkg else selectedPackages + pkg
                            },
                            onClick = { detailItem = item }
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = selectedPackages.isNotEmpty() && !batchRunning,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                val selectedItems = items.filter { it.packageInfo.packageName in selectedPackages }.distinctBy { it.packageInfo.packageName }
                GlassPillSurface(
                    shape = RoundedCornerShape(24.dp),
                    containerColor = GlassPillDefaults.containerColor(alpha = 0.86f),
                    borderBrush = GlassPillDefaults.containerBorderBrush(),
                    tonalElevation = 8.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${selectedItems.size} selected",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        val preferFreeze = !defaultBatchAction.equals("Uninstall", ignoreCase = true)
                        if (preferFreeze) {
                            FilledTonalButton(onClick = { runBatch("Disable", selectedItems) }) {
                                Text("Disable (Default)")
                            }
                            OutlinedButton(
                                onClick = { confirmAction = "Uninstall" to selectedItems },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Uninstall")
                            }
                        } else {
                            Button(
                                onClick = { confirmAction = "Uninstall" to selectedItems },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Uninstall (Default)")
                            }
                            FilledTonalButton(onClick = { runBatch("Disable", selectedItems) }) {
                                Text("Disable")
                            }
                        }
                        FilledTonalButton(onClick = { runBatch("Enable", selectedItems) }) {
                            Text("Enable")
                        }
                        OutlinedButton(onClick = { runBatch("Restore", selectedItems) }) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restore")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DebloatRow(
    item: DebloatAppItem,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onToggleCheck: () -> Unit,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (checked) {
            GlassPillDefaults.activePillColor(useSecondary = false, alpha = 0.24f)
        } else {
            GlassPillDefaults.containerColor(alpha = 0.66f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "uadRowBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) {
            GlassPillDefaults.activePillBorderColor(useSecondary = false, alpha = 0.65f)
        } else {
            GlassPillDefaults.containerBorderColor(alpha = 0.48f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "uadRowBorder"
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .bounceScale(interactionSource, pressedScale = 0.985f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Checkbox(checked = checked, onCheckedChange = { onToggleCheck() })
            AppIcon(pi = item.packageInfo, size = 40.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.packageInfo.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SafetyBadge(item.safety)
                    if (!item.isInstalledForUser) {
                        SmallTag("Uninstalled", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                    } else if (!item.isEnabled) {
                        SmallTag("Disabled", MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SmallTag(item.category, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SafetyBadge(safety: UadSafety) {
    val (bg, fg) = when (safety) {
        UadSafety.RECOMMENDED -> Color(0x2E2E7D32) to Color(0xFF81C784)
        UadSafety.ADVANCED -> Color(0x2E1976D2) to Color(0xFF64B5F6)
        UadSafety.EXPERT -> Color(0x2EF57C00) to Color(0xFFFFB74D)
        UadSafety.UNSAFE -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        UadSafety.UNLISTED -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    SmallTag(safety.label, bg, fg)
}

@Composable
private fun SmallTag(text: String, bg: Color, fg: Color) {
    Surface(shape = CircleShape, color = bg) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun DebloatAppDetailDialog(
    item: DebloatAppItem,
    shizukuReady: Boolean,
    onDismiss: () -> Unit,
    onAction: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppIcon(pi = item.packageInfo, size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.label, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(item.packageInfo.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SafetyBadge(item.safety)
                    SmallTag(item.category, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                    if (item.isSystem) {
                        SmallTag("System", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
                Text(
                    text = item.uadEntry?.description?.takeIf { it.isNotBlank() }
                        ?: "No UAD-NG description available for this package yet. Tap 'Sync Full DB' at the top to fetch all community descriptions.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!item.uadEntry?.dependencies.isNullOrEmpty()) {
                    Text(
                        text = "Dependencies: ${item.uadEntry?.dependencies?.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!item.uadEntry?.neededBy.isNullOrEmpty()) {
                    Text(
                        text = "Needed by: ${item.uadEntry?.neededBy?.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!item.isInstalledForUser) {
                    Button(enabled = shizukuReady, onClick = { onAction("Restore") }) {
                        Text("Restore")
                    }
                } else {
                    if (item.isEnabled) {
                        OutlinedButton(enabled = shizukuReady, onClick = { onAction("Disable") }) {
                            Text("Disable")
                        }
                    } else {
                        FilledTonalButton(enabled = shizukuReady, onClick = { onAction("Enable") }) {
                            Text("Enable")
                        }
                    }
                    Button(
                        enabled = shizukuReady,
                        onClick = { onAction("Uninstall") },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Uninstall")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
