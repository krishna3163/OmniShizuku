package moe.shizuku.manager.debloater

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxPermissionBanner
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.manage.PackageTools
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.ui.component.AppIconCache
import moe.shizuku.manager.ui.component.rowKey
import moe.shizuku.manager.ui.compose.BounceDefaults
import moe.shizuku.manager.ui.compose.bounceScale
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.ShizukuSystemApis
import moe.shizuku.manager.utils.UserHandleCompat
import org.json.JSONArray
import org.json.JSONObject

private enum class DebloatStateFilter(val label: String) {
    INSTALLED("Installed"),
    UNINSTALLED("Removed"),
    DISABLED("Disabled"),
    ALL("All")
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
    bottomPadding: Dp = 0.dp,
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
    var dbCount by remember { mutableIntStateOf(0) }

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
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            icon = {
                Icon(
                    Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = if (hasUnsafe) ToolboxPalette.SwitchOrange else ToolboxPalette.ActivePillBg
                )
            },
            title = { Text("$action ${targets.size} app(s)?") },
            text = {
                Text(
                    if (hasUnsafe) {
                        "Warning: Selection includes Expert/Unsafe system packages. Removing them may break device features. You can restore system apps anytime from the Removed tab."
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
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hasUnsafe) ToolboxPalette.SwitchOrange else ToolboxPalette.ActivePillBg,
                        contentColor = if (hasUnsafe) ToolboxPalette.TextPrimary else ToolboxPalette.ActivePillText
                    )
                ) {
                    Text(action)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmAction = null }) {
                    Text("Cancel", color = ToolboxPalette.TextSecondary)
                }
            }
        )
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = { Text("Debloat Backup & History (${debloatedHistory.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (debloatedHistory.isEmpty()) {
                        Text(
                            "No packages have been uninstalled from Debloater yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ToolboxPalette.TextSecondary
                        )
                    } else {
                        Text(
                            "Previously uninstalled packages can be exported as JSON or restored in one tap.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                        debloatedHistory.take(12).forEach { pkg ->
                            Text("• $pkg", style = MaterialTheme.typography.bodySmall, color = ToolboxPalette.TextPrimary)
                        }
                        if (debloatedHistory.size > 12) {
                            Text("...and ${debloatedHistory.size - 12} more", style = MaterialTheme.typography.labelSmall, color = ToolboxPalette.TextMuted)
                        }
                    }
                }
            },
            confirmButton = {
                if (debloatedHistory.isNotEmpty()) {
                    FilledTonalButton(
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = ToolboxPalette.ActivePillBg,
                            contentColor = ToolboxPalette.ActivePillText
                        ),
                        onClick = {
                            val restoreTargets = items.filter { it.packageInfo.packageName in debloatedHistory && !it.isInstalledForUser }
                            showHistoryDialog = false
                            if (restoreTargets.isEmpty()) {
                                Toast.makeText(context, "All recorded packages are already installed.", Toast.LENGTH_SHORT).show()
                            } else {
                                runBatch("Restore", restoreTargets)
                            }
                        }
                    ) {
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
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = ToolboxPalette.TextPrimary)
                            Spacer(Modifier.width(4.dp))
                            Text("Export JSON", color = ToolboxPalette.TextPrimary)
                        }
                    }
                    TextButton(onClick = { showHistoryDialog = false }) {
                        Text("Close", color = ToolboxPalette.TextSecondary)
                    }
                }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = { Text("Import Debloat Package List") },
            text = {
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    label = { Text("Paste JSON array or { \"packages\": [...] }", color = ToolboxPalette.TextMuted) },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ToolboxPalette.TextPrimary,
                        unfocusedTextColor = ToolboxPalette.TextPrimary,
                        focusedBorderColor = ToolboxPalette.ActivePillBg,
                        unfocusedBorderColor = ToolboxPalette.Divider,
                        cursorColor = ToolboxPalette.ActivePillBg
                    ),
                    modifier = Modifier.fillMaxWidth().height(160.dp)
                )
            },
            confirmButton = {
                Button(
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ToolboxPalette.ActivePillBg,
                        contentColor = ToolboxPalette.ActivePillText
                    ),
                    onClick = {
                        val imported = UadDatabase.importListJson(importJsonText).toSet()
                        val matched = items.filter {
                            it.packageInfo.packageName in imported &&
                                !UadDatabase.isEssentialProtected(it.packageInfo.packageName, it.safety)
                        }.map { it.packageInfo.packageName }.toSet()
                        selectedPackages = matched
                        showImportDialog = false
                        Toast.makeText(context, "Matched ${matched.size} safe packages from list", Toast.LENGTH_SHORT).show()
                    }
                ) { Text("Select Matched") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Cancel", color = ToolboxPalette.TextSecondary)
                }
            }
        )
    }

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            if (!embedded) TopAppBar(
                title = {
                    Text(
                        text = "Universal Debloater",
                        color = ToolboxPalette.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextSecondary
                ),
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
                .background(ToolboxPalette.BgCanvas)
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
                    Text(label, fontSize = 12.sp, color = ToolboxPalette.ActivePillBg)
                    if (batchRunning || (syncingDb && syncProgress != null)) {
                        LinearWavyProgressIndicator(
                            progress = { animProg },
                            color = ToolboxPalette.SwitchOrange,
                            trackColor = ToolboxPalette.CardSurfaceElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    } else {
                        LinearWavyProgressIndicator(
                            color = ToolboxPalette.SwitchOrange,
                            trackColor = ToolboxPalette.CardSurfaceElevated,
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
                    bottom = bottomPadding + 20.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Hero socket banner matching newui.zip
                item(key = "uad-hero-card") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = ToolboxPalette.CardSurface
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HexSocketBadge(
                                icon = Icons.Outlined.CleaningServices,
                                size = 64.dp,
                                containerColor = if (shizukuReady) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                                contentColor = ToolboxPalette.TextPrimary
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "Clean out bloatware",
                                    color = ToolboxPalette.TextPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "${items.count { it.isInstalledForUser }} installed · ${items.count { !it.isInstalledForUser }} removed · $dbCount rules (${if (dbSynced) "Synced" else "Built-in"})",
                                    color = ToolboxPalette.TextSecondary,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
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
                                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .bounceScale(selectInteraction, pressedScale = BounceDefaults.PillPressedScale)
                                ) {
                                    Icon(Icons.Outlined.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Select Safe", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                val syncInteraction = remember { MutableInteractionSource() }
                                FilledTonalButton(
                                    enabled = !syncingDb,
                                    interactionSource = syncInteraction,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = ToolboxPalette.ActivePillBg,
                                        contentColor = ToolboxPalette.ActivePillText,
                                        disabledContainerColor = ToolboxPalette.CardSurfaceElevated,
                                        disabledContentColor = ToolboxPalette.TextMuted
                                    ),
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
                                    Text(if (dbSynced) "Update DB" else "Sync DB", maxLines = 1)
                                }
                            }
                            if (selectedPackages.isNotEmpty()) {
                                TextButton(onClick = { selectedPackages = emptySet() }) {
                                    Text("Clear selection (${selectedPackages.size})", color = ToolboxPalette.SwitchOrange, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                if (!shizukuReady) {
                    item(key = "uad-shizuku-banner") {
                        ToolboxPermissionBanner(
                            text = "Start Shizuku to disable, uninstall, or restore system apps.",
                            onClick = { loadPackages() }
                        )
                    }
                }

                item(key = "uad-filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // State segmented pill bar matching newui.zip
                        val stateEntries = DebloatStateFilter.entries
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = ToolboxPalette.CardSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ToolboxSegmentedRow(
                                options = stateEntries.map { it.label },
                                selectedIndex = stateEntries.indexOf(stateFilter).coerceAtLeast(0),
                                onSelect = { idx -> stateFilter = stateEntries[idx] },
                                modifier = Modifier.padding(4.dp)
                            )
                        }

                        // Rounded search field
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = CircleShape,
                            color = ToolboxPalette.CardSurface
                        ) {
                            TextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = {
                                    Text(
                                        "Search apps, packages, or UAD descriptions",
                                        color = ToolboxPalette.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ToolboxPalette.TextSecondary) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = ToolboxPalette.TextSecondary)
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = CircleShape,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    focusedTextColor = ToolboxPalette.TextPrimary,
                                    unfocusedTextColor = ToolboxPalette.TextPrimary,
                                    cursorColor = ToolboxPalette.ActivePillBg
                                )
                            )
                        }

                        // Origin filter row + Import JSON
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DebloatOriginFilter.entries.forEach { origin ->
                                ToolboxFilterPill(
                                    label = origin.label,
                                    selected = originFilter == origin,
                                    onClick = { originFilter = origin }
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = ToolboxPalette.CardSurfaceElevated,
                                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { showImportDialog = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Outlined.UploadFile, contentDescription = null, tint = ToolboxPalette.TextSecondary, modifier = Modifier.size(14.dp))
                                    Text("Import JSON", color = ToolboxPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }

                        // Safety filter pills with counts
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ToolboxFilterPill(
                                label = "All Safety",
                                selected = safetyFilter == null,
                                onClick = { safetyFilter = null }
                            )
                            UadSafety.entries.forEach { s ->
                                ToolboxFilterPill(
                                    label = "${s.label} (${safetyCounts[s] ?: 0})",
                                    selected = safetyFilter == s,
                                    onClick = { safetyFilter = s }
                                )
                            }
                        }

                        // Category pills
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            categories.forEach { cat ->
                                ToolboxFilterPill(
                                    label = cat,
                                    selected = categoryFilter == cat,
                                    onClick = { categoryFilter = cat }
                                )
                            }
                        }
                    }
                }

                if (!loading && filtered.isEmpty()) {
                    item(key = "uad-empty") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            color = ToolboxPalette.CardSurface
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(36.dp), tint = ToolboxPalette.TextMuted)
                                Text("No matching packages", color = ToolboxPalette.TextPrimary, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Try switching the state or safety filter above.",
                                    color = ToolboxPalette.TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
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

                item(key = "uad-how-it-works") {
                    Spacer(Modifier.height(4.dp))
                    HowItWorksCard(
                        text = "Uninstall removes system apps only for the current user (pm uninstall --user 0) without touching the read-only system partition. Removed system packages can be restored anytime from the Removed tab or Backup & History. Essential system packages are automatically protected."
                    )
                }

                item(key = "uad-tip") {
                    ToolboxTipRow(
                        text = "Start with Recommended packages and prefer Disable before Uninstall if you aren't sure whether another feature depends on an app."
                    )
                }
            }

            AnimatedVisibility(
                visible = selectedPackages.isNotEmpty() && !batchRunning,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                val selectedItems = items.filter { it.packageInfo.packageName in selectedPackages }.distinctBy { it.packageInfo.packageName }
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = ToolboxPalette.CardSurfaceElevated,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${selectedItems.size} selected",
                            color = ToolboxPalette.TextPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        val preferFreeze = !defaultBatchAction.equals("Uninstall", ignoreCase = true)
                        if (preferFreeze) {
                            FilledTonalButton(
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = ToolboxPalette.ActivePillBg,
                                    contentColor = ToolboxPalette.ActivePillText
                                ),
                                onClick = { runBatch("Disable", selectedItems) }
                            ) {
                                Text("Disable")
                            }
                            Button(
                                shape = CircleShape,
                                onClick = { confirmAction = "Uninstall" to selectedItems },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ToolboxPalette.SwitchOrange,
                                    contentColor = ToolboxPalette.TextPrimary
                                )
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Uninstall")
                            }
                        } else {
                            Button(
                                shape = CircleShape,
                                onClick = { confirmAction = "Uninstall" to selectedItems },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ToolboxPalette.SwitchOrange,
                                    contentColor = ToolboxPalette.TextPrimary
                                )
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Uninstall")
                            }
                            FilledTonalButton(
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = ToolboxPalette.ActivePillBg,
                                    contentColor = ToolboxPalette.ActivePillText
                                ),
                                onClick = { runBatch("Disable", selectedItems) }
                            ) {
                                Text("Disable")
                            }
                        }
                        OutlinedButton(
                            shape = CircleShape,
                            border = BorderStroke(1.dp, ToolboxPalette.Divider),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                            onClick = { runBatch("Enable", selectedItems) }
                        ) {
                            Text("Enable")
                        }
                        OutlinedButton(
                            shape = CircleShape,
                            border = BorderStroke(1.dp, ToolboxPalette.Divider),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                            onClick = { runBatch("Restore", selectedItems) }
                        ) {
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
private fun ToolboxFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (selected) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurface,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) ToolboxPalette.ActivePillText else ToolboxPalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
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
        targetValue = if (checked) ToolboxPalette.CardSurfaceElevated else ToolboxPalette.CardSurface,
        animationSpec = tween(durationMillis = 180),
        label = "uadRowBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) ToolboxPalette.ActivePillBg.copy(alpha = 0.65f) else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "uadRowBorder"
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .bounceScale(interactionSource, pressedScale = 0.985f)
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(20.dp),
        color = bgColor,
        border = if (checked) BorderStroke(1.dp, borderColor) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = { onToggleCheck() },
                colors = CheckboxDefaults.colors(
                    checkedColor = ToolboxPalette.ActivePillBg,
                    uncheckedColor = ToolboxPalette.TextMuted,
                    checkmarkColor = ToolboxPalette.ActivePillText
                )
            )
            AppIcon(pi = item.packageInfo, size = 40.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.label,
                    color = ToolboxPalette.TextPrimary,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.packageInfo.packageName,
                    color = ToolboxPalette.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(1.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SafetyBadge(item.safety)
                    if (!item.isInstalledForUser) {
                        SmallTag("Removed", ToolboxPalette.BannerBg, ToolboxPalette.BannerText)
                    } else if (!item.isEnabled) {
                        SmallTag("Disabled", ToolboxPalette.SocketHoleDark, ToolboxPalette.TextSecondary)
                    }
                    SmallTag(item.category, ToolboxPalette.SocketHoleDark, ToolboxPalette.TextMuted)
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
        UadSafety.UNSAFE -> ToolboxPalette.SwitchOrange.copy(alpha = 0.25f) to Color(0xFFFF9A80)
        UadSafety.UNLISTED -> ToolboxPalette.SocketHoleDark to ToolboxPalette.TextSecondary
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
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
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
        containerColor = ToolboxPalette.CardSurfaceElevated,
        titleContentColor = ToolboxPalette.TextPrimary,
        textContentColor = ToolboxPalette.TextSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppIcon(pi = item.packageInfo, size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.label,
                        color = ToolboxPalette.TextPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        item.packageInfo.packageName,
                        color = ToolboxPalette.TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SafetyBadge(item.safety)
                    SmallTag(item.category, ToolboxPalette.SocketHoleDark, ToolboxPalette.TextSecondary)
                    if (item.isSystem) {
                        SmallTag("System", ToolboxPalette.BannerBg, ToolboxPalette.BannerText)
                    }
                }
                Text(
                    text = item.uadEntry?.description?.takeIf { it.isNotBlank() }
                        ?: "No UAD-NG description available for this package yet. Tap 'Sync DB' at the top to fetch all community descriptions.",
                    color = ToolboxPalette.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!item.uadEntry?.dependencies.isNullOrEmpty()) {
                    Text(
                        text = "Dependencies: ${item.uadEntry?.dependencies?.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxPalette.TextMuted
                    )
                }
                if (!item.uadEntry?.neededBy.isNullOrEmpty()) {
                    Text(
                        text = "Needed by: ${item.uadEntry?.neededBy?.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxPalette.SwitchOrange
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!item.isInstalledForUser) {
                    Button(
                        enabled = shizukuReady,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToolboxPalette.ActivePillBg,
                            contentColor = ToolboxPalette.ActivePillText
                        ),
                        onClick = { onAction("Restore") }
                    ) {
                        Text("Restore")
                    }
                } else {
                    if (item.isEnabled) {
                        OutlinedButton(
                            enabled = shizukuReady,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, ToolboxPalette.Divider),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                            onClick = { onAction("Disable") }
                        ) {
                            Text("Disable")
                        }
                    } else {
                        FilledTonalButton(
                            enabled = shizukuReady,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ToolboxPalette.ActivePillBg,
                                contentColor = ToolboxPalette.ActivePillText
                            ),
                            onClick = { onAction("Enable") }
                        ) {
                            Text("Enable")
                        }
                    }
                    Button(
                        enabled = shizukuReady,
                        shape = CircleShape,
                        onClick = { onAction("Uninstall") },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToolboxPalette.SwitchOrange,
                            contentColor = ToolboxPalette.TextPrimary
                        )
                    ) {
                        Text("Uninstall")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = ToolboxPalette.TextSecondary)
            }
        }
    )
}
