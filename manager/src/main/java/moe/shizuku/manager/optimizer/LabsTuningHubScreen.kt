package moe.shizuku.manager.optimizer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import moe.shizuku.manager.debloater.DebloaterScreen
import moe.shizuku.manager.install.engine.InstallProfileStore
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationHistoryStore
import moe.shizuku.manager.ui.Detail
import moe.shizuku.manager.ui.theme.LabsTuningTheme
import java.util.Locale

private enum class LabsHubTab(
    val label: String,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector
) {
    DASHBOARD("Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    OPTIMIZE("Optimize", Icons.Filled.Tune, Icons.Outlined.Tune),
    DEBLOAT("Debloat", Icons.Filled.CleaningServices, Icons.Outlined.CleaningServices),
    TERMINAL("Terminal", Icons.Filled.Terminal, Icons.Outlined.Terminal),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabsTuningHubScreen(
    bottomPadding: Dp,
    onBack: () -> Unit,
    onOpenDetail: (Detail) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by rememberSaveable { mutableStateOf(LabsHubTab.DASHBOARD) }

    val dashboardVm: DashboardViewModel = viewModel()
    val optimizeVm: OptimizeViewModel = viewModel()
    val terminalVm: LabsTerminalViewModel = viewModel()

    val dashState by dashboardVm.uiState.collectAsStateWithLifecycle()
    val optState by optimizeVm.uiState.collectAsStateWithLifecycle()
    val termState by terminalVm.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        dashboardVm.refreshAll(context)
        optimizeVm.loadAll(context)
        terminalVm.refreshStatus()
    }

    // Lifecycle-aware polling: pauses automatically when app/screen is in background.
    LaunchedEffect(lifecycleOwner, selectedTab) {
        if (selectedTab == LabsHubTab.DASHBOARD) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    dashboardVm.pollTelemetryTick(context)
                    delay(2_000)
                }
            }
        }
    }

    LabsTuningTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = when (selectedTab) {
                                    LabsHubTab.DASHBOARD -> "Device Dashboard"
                                    LabsHubTab.OPTIMIZE -> "Performance Optimizer"
                                    LabsHubTab.DEBLOAT -> "Debloat Manager"
                                    LabsHubTab.TERMINAL -> "Labs Terminal"
                                    LabsHubTab.SETTINGS -> "Labs Settings"
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "OmniShizuku Labs Tuning Engine",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = { onOpenDetail(Detail.INSTALL) }) {
                            Icon(Icons.Outlined.InstallMobile, contentDescription = "App Installer")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    LabsHubTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { selectedTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = {
                                Text(
                                    tab.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    LabsHubTab.DASHBOARD -> DashboardTabContent(
                        state = dashState,
                        bottomPadding = bottomPadding,
                        onRefresh = { dashboardVm.refreshAll(context) },
                        onQuickAction = { actionId ->
                            when (actionId) {
                                "debloat" -> selectedTab = LabsHubTab.DEBLOAT
                                "battery_analysis", "wakelock_analysis" -> dashboardVm.runBatteryAnalysis(context)
                                else -> dashboardVm.runQuickAction(context, actionId)
                            }
                        },
                        onDismissQuickAction = { dashboardVm.clearQuickActionMessage() }
                    )

                    LabsHubTab.OPTIMIZE -> OptimizeTabContent(
                        state = optState,
                        bottomPadding = bottomPadding,
                        onSelectCategory = { optimizeVm.selectCategory(it) },
                        onPreviewProfile = { optimizeVm.previewProfile(context, it) },
                        onDismissPreview = { optimizeVm.dismissPreview() },
                        onConfirmApplyProfile = { optimizeVm.applyPreviewedProfile(context) },
                        onExecuteFeature = { spec, reset -> optimizeVm.executeFeature(context, spec, reset) },
                        onSetRefreshRate = { optimizeVm.setRefreshRate(context, it) },
                        onSetAnimScale = { optimizeVm.setAnimationScale(context, it) },
                        onSetResolutionScale = { optimizeVm.setResolutionScale(context, it) },
                        onSetDnsPreset = { optimizeVm.setDnsPreset(context, it) },
                        onSetBatteryTrigger = { optimizeVm.setBatterySaverTrigger(context, it) },
                        onCompactZram = { optimizeVm.compactZram(context) },
                        onCleanCaches = { optimizeVm.cleanCaches(context) },
                        onCompilePackage = { pkg, mode -> optimizeVm.compilePackage(pkg, mode) },
                        onClearStatus = { optimizeVm.clearStatus() }
                    )

                    LabsHubTab.DEBLOAT -> DebloaterScreen(
                        bottomPadding = bottomPadding,
                        embedded = true,
                        onBack = { selectedTab = LabsHubTab.DASHBOARD }
                    )

                    LabsHubTab.TERMINAL -> TerminalTabContent(
                        state = termState,
                        bottomPadding = bottomPadding,
                        onInputChange = { terminalVm.updateInput(it) },
                        onRun = { terminalVm.executeCommand() },
                        onRunHistory = { terminalVm.executeCommand(it) },
                        onAcknowledgeWarning = { terminalVm.acknowledgeWarning() },
                        onClear = { terminalVm.clearTerminal() },
                        onCopyAll = {
                            val text = terminalVm.combinedOutputText()
                            if (text.isNotBlank()) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Labs Terminal Output", text))
                                Toast.makeText(context, "Terminal output copied", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )

                    LabsHubTab.SETTINGS -> LabsSettingsTabContent(
                        hardware = dashState.hardware,
                        bottomPadding = bottomPadding,
                        onOpenInstaller = { onOpenDetail(Detail.INSTALL) },
                        onRequestShizuku = { LabOperationEngine.requestShizukuPermissionIfNeeded() },
                        onResetStock = {
                            selectedTab = LabsHubTab.OPTIMIZE
                            optimizeVm.previewProfile(context, HardwareAwareProfile.RESET_STOCK)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LabsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
private fun DashboardTabContent(
    state: DashboardUiState,
    bottomPadding: Dp,
    onRefresh: () -> Unit,
    onQuickAction: (String) -> Unit,
    onDismissQuickAction: () -> Unit
) {
    if (state.loading && state.hardware == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPadding + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        state.quickActionMessage?.let { msg ->
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onDismissQuickAction) { Text("Dismiss") }
                    }
                }
            }
        }

        // 1. Optimization Score
        state.score?.let { rep ->
            item {
                LabsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Optimization Score: ${rep.overallScore}/100 · ${rep.statusLabel}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                rep.healthSummary.ifBlank { "${rep.appliedCount} applied · ${rep.pendingCount} pending" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = onRefresh) { Text("Refresh") }
                    }
                    rep.categories.forEach { cat ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${cat.categoryName} (${cat.score}/100)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text(cat.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            LinearProgressIndicator(
                                progress = { cat.score / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    if (rep.recommendations.isNotEmpty()) {
                        Text("Recommended Improvements", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        rep.recommendations.forEach { rec ->
                            Text("• $rec", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        // 2. Quick Actions
        item {
            LabsCard {
                Text("Quick Actions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (state.quickActionBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                val actions = listOf(
                    "debloat" to "Debloat Manager",
                    "optimize_device" to "Optimize Device",
                    "cache_clean" to "Storage & Cache Cleaner",
                    "trim_ram" to "Trim Runtime RAM",
                    "fstrim" to "Hardware Storage TRIM",
                    "battery_analysis" to "Battery Analysis",
                    "memory_analysis" to "Memory Analysis",
                    "wakelock_analysis" to "Wakelock Analysis"
                )
                actions.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (id, title) ->
                            OutlinedButton(
                                onClick = { onQuickAction(id) },
                                enabled = !state.quickActionBusy,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // 3. Live Hardware Telemetry
        state.telemetry?.let { snap ->
            item {
                val hw = state.hardware
                LabsCard {
                    Text("Live Hardware Telemetry", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val ramUsedMb = snap.memory.usedKb / 1024
                    val ramAvailMb = snap.memory.availableKb / 1024
                    val ramTotalMb = snap.memory.totalKb / 1024
                    MetricRow("CPU Load & Peak", "${snap.cpu.usagePercent}% · ${snap.cpu.maxMhz ?: "?"} MHz (${snap.cpu.governor ?: "unknown"})")
                    MetricRow("RAM Usage", "$ramUsedMb MB / $ramTotalMb MB (${snap.memory.usedPercent}% · $ramAvailMb MB free)")
                    MetricRow(
                        "Battery",
                        "${snap.battery.level}% · ${snap.battery.temperatureC?.let { "${it}°C" } ?: "N/A"} · ${hw?.batteryHealthLabel ?: "Unknown"}" +
                            (hw?.batteryCycleCount?.let { " · $it cycles" } ?: "")
                    )
                    if (hw != null) {
                        val usedGb = String.format(Locale.US, "%.1f", hw.storage.usedBytes / (1024f * 1024f * 1024f))
                        val totalGb = String.format(Locale.US, "%.1f", hw.storage.totalBytes / (1024f * 1024f * 1024f))
                        MetricRow("Storage", "$usedGb GB / $totalGb GB (${hw.storage.usedPercent}% used)")
                        MetricRow("Display", "${hw.display.widthPx}×${hw.display.heightPx} @ ${hw.display.currentRefreshRateHz} Hz")
                    }
                }
            }
        }

        // 4. Device Information
        state.hardware?.let { hw ->
            item {
                LabsCard {
                    Text("Device & Authorization Info", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    MetricRow("Device", "${hw.manufacturer} ${hw.model}")
                    MetricRow("Android", "Android ${hw.androidVersion} (API ${hw.apiLevel}) · Patch ${hw.securityPatch}")
                    MetricRow("Kernel", hw.kernelVersion)
                    MetricRow("CPU / GPU", "${hw.cpuInfo} · ${hw.gpuInfo}")
                    MetricRow("Supported Refresh Rates", hw.display.supportedRefreshRatesHz.joinToString(", ") { "$it Hz" })
                    MetricRow("Authorization", "${hw.authorizationStatus} · App UID ${hw.appUid}")
                }
            }
        }

        // 5. Wakelock & Drain Spotter
        state.wakelockReport?.let { wake ->
            item {
                LabsCard {
                    Text("Wakelock & Drain Spotter", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    MetricRow(
                        "Current Draw (${wake.currentSource.label})",
                        wake.currentMa?.let { "$it mA" } ?: "Unavailable on this device"
                    )
                    MetricRow("Wake Locks (${wake.wakelockSource.label})", wake.wakelockNote)
                    MetricRow("Wakeup Alarms (${wake.alarmSource.label})", wake.alarmNote)
                    wake.wakelocks.take(5).forEach { wl ->
                        Text(
                            "• ${wl.type}: ${wl.tag} (uid=${wl.uid}${wl.packageName?.let { ", $it" }.orEmpty()})",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    wake.wakeupAlarms.take(5).forEach { al ->
                        Text(
                            "• Alarm: ${al.packageName} (${al.wakeups} wakeups)",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    val suspicious = wake.backgroundProcesses.filter { it.suspicious }
                    if (suspicious.isNotEmpty()) {
                        Text("Suspicious Background Activity", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                        suspicious.take(5).forEach { proc ->
                            Text("• ${proc.processName} — ${proc.detail}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    wake.recommendations.forEach { rec ->
                        Text("• $rec", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun OptimizeTabContent(
    state: OptimizeUiState,
    bottomPadding: Dp,
    onSelectCategory: (OptimizationCategory) -> Unit,
    onPreviewProfile: (HardwareAwareProfile) -> Unit,
    onDismissPreview: () -> Unit,
    onConfirmApplyProfile: () -> Unit,
    onExecuteFeature: (OptimizationFeatureSpec, Boolean) -> Unit,
    onSetRefreshRate: (Int?) -> Unit,
    onSetAnimScale: (Float) -> Unit,
    onSetResolutionScale: (Int) -> Unit,
    onSetDnsPreset: (DnsPresetOption) -> Unit,
    onSetBatteryTrigger: (Int) -> Unit,
    onCompactZram: () -> Unit,
    onCleanCaches: () -> Unit,
    onCompilePackage: (String, String) -> Unit,
    onClearStatus: () -> Unit
) {
    var tooltipSpec by remember { mutableStateOf<OptimizationFeatureSpec?>(null) }
    var pendingDnsConfirm by remember { mutableStateOf<DnsPresetOption?>(null) }
    var pendingResolutionConfirm by remember { mutableStateOf<Int?>(null) }
    var selectedArtMode by remember { mutableStateOf("speed-profile") }
    var selectedArtPackage by remember { mutableStateOf("") }

    state.previewProfile?.let { preview ->
        AlertDialog(
            onDismissRequest = onDismissPreview,
            title = { Text("Preview: ${preview.profile.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    preview.changes.forEach { ch ->
                        Text(
                            text = if (ch.supported) {
                                "• ${ch.featureTitle}: ${ch.previousValue} → ${ch.nextValue}"
                            } else {
                                "• ${ch.featureTitle}: Skipped (${ch.note})"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ch.supported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = onConfirmApplyProfile) { Text("Apply Supported") }
            },
            dismissButton = {
                TextButton(onClick = onDismissPreview) { Text("Cancel") }
            }
        )
    }

    tooltipSpec?.let { spec ->
        AlertDialog(
            onDismissRequest = { tooltipSpec = null },
            title = { Text(spec.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(spec.description, style = MaterialTheme.typography.bodySmall)
                    Text("Required Auth: ${spec.privilege.label}", style = MaterialTheme.typography.labelMedium)
                    Text("Expected Impact: ${spec.expectedImpact}", style = MaterialTheme.typography.bodySmall)
                    Text("Potential Drawbacks: ${spec.potentialDrawbacks}", style = MaterialTheme.typography.bodySmall)
                    if (spec.experimental) {
                        Text("Status: Experimental setting", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { tooltipSpec = null }) { Text("Close") } }
        )
    }

    pendingDnsConfirm?.let { dns ->
        AlertDialog(
            onDismissRequest = { pendingDnsConfirm = null },
            title = { Text("Change Private DNS?") },
            text = { Text("Update system Private DNS mode to ${dns.label}? This modifies device network resolution.") },
            confirmButton = {
                Button(onClick = {
                    val chosen = dns
                    pendingDnsConfirm = null
                    onSetDnsPreset(chosen)
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { pendingDnsConfirm = null }) { Text("Cancel") } }
        )
    }

    pendingResolutionConfirm?.let { pct ->
        AlertDialog(
            onDismissRequest = { pendingResolutionConfirm = null },
            title = { Text("Change Render Resolution?") },
            text = { Text("Scale display render resolution to $pct%? You can restore native resolution anytime.") },
            confirmButton = {
                Button(onClick = {
                    val chosen = pct
                    pendingResolutionConfirm = null
                    onSetResolutionScale(chosen)
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { pendingResolutionConfirm = null }) { Text("Cancel") } }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPadding + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        state.statusMessage?.let { msg ->
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onClearStatus) { Text("OK") }
                    }
                }
            }
        }

        // Hardware-Aware Profiles
        item {
            LabsCard {
                Text("Hardware-Aware Optimization Profiles", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Inspect exact before/after changes before applying. Original values are backed up for rollback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HardwareAwareProfile.entries.forEach { profile ->
                        FilledTonalButton(
                            onClick = { onPreviewProfile(profile) },
                            enabled = !state.busy
                        ) {
                            Text(profile.title)
                        }
                    }
                }
                state.lastProfileResult?.let { res ->
                    Text(
                        "Last run (${res.profile.title}): ${res.succeeded.size} succeeded, ${res.failed.size} failed",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Category Selector
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OptimizationCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = state.selectedCategory == cat,
                        onClick = { onSelectCategory(cat) },
                        label = { Text(cat.title) }
                    )
                }
            }
        }

        // Category-specific rich controls
        when (state.selectedCategory) {
            OptimizationCategory.DISPLAY_ANIMATIONS -> {
                item {
                    LabsCard {
                        Text("Display Refresh Rate (Supported Modes)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.supportedRefreshRates.forEach { hz ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onSetRefreshRate(hz) },
                                    label = { Text("$hz Hz") }
                                )
                            }
                            FilterChip(
                                selected = false,
                                onClick = { onSetRefreshRate(null) },
                                label = { Text("Restore Dynamic") }
                            )
                        }
                        Text("Animation Speed (Window, Transition & Animator)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0.0f to "0.0x Instant", 0.25f to "0.25x Fast", 0.5f to "0.50x Fluid", 1.0f to "1.0x Stock").forEach { (scale, label) ->
                                FilledTonalButton(onClick = { onSetAnimScale(scale) }, enabled = !state.busy) {
                                    Text(label)
                                }
                            }
                        }
                        Text(
                            "Render Resolution Scaling (Native ${state.nativeResolution.first}×${state.nativeResolution.second})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(100, 90, 85, 75).forEach { pct ->
                                OutlinedButton(onClick = { pendingResolutionConfirm = pct }, enabled = !state.busy) {
                                    Text(if (pct == 100) "100% Native" else "$pct%")
                                }
                            }
                        }
                    }
                }
            }

            OptimizationCategory.NETWORK_LATENCY -> {
                item {
                    LabsCard {
                        Text("Private Encrypted DNS (Confirmation Required)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DnsPresetOption.entries.forEach { preset ->
                                FilledTonalButton(
                                    onClick = { pendingDnsConfirm = preset },
                                    enabled = !state.busy
                                ) {
                                    Text(preset.label)
                                }
                            }
                        }
                    }
                }
            }

            OptimizationCategory.SYSTEM_POWER -> {
                item {
                    LabsCard {
                        Text("Automatic Battery Saver Trigger", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0 to "Off", 15 to "15%", 30 to "30%", 50 to "50%").forEach { (pct, label) ->
                                FilledTonalButton(onClick = { onSetBatteryTrigger(pct) }, enabled = !state.busy) {
                                    Text(label)
                                }
                            }
                        }
                    }
                }
            }

            OptimizationCategory.STORAGE_MEMORY -> {
                item {
                    LabsCard {
                        Text("ZRAM & Cache Maintenance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        state.cleanableStorage?.let { clean ->
                            val totalMb = String.format(Locale.US, "%.2f MB", clean.totalRecoverableBytes / (1024f * 1024f))
                            Text("Estimated recoverable cache & diagnostics: $totalMb", style = MaterialTheme.typography.bodySmall)
                            Text(clean.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        state.zramResult?.let { zram ->
                            Text(
                                "${zram.message} (${zram.beforeUsedKb?.div(1024) ?: "?"} MB → ${zram.afterUsedKb?.div(1024) ?: "?"} MB)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = onCompactZram, enabled = !state.busy) {
                                Text("Compact ZRAM")
                            }
                            OutlinedButton(onClick = onCleanCaches, enabled = !state.busy) {
                                Text("Clean Caches")
                            }
                        }
                    }
                }
            }

            OptimizationCategory.ART_RUNTIME -> {
                item {
                    LabsCard {
                        Text("Package-Specific ART Compilation", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("speed-profile", "speed", "quicken", "verify").forEach { mode ->
                                FilterChip(
                                    selected = selectedArtMode == mode,
                                    onClick = { selectedArtMode = mode },
                                    label = { Text(mode) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = selectedArtPackage,
                            onValueChange = { selectedArtPackage = it },
                            label = { Text("Target Package Name (e.g. com.example.app)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (state.thirdPartyPackages.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.thirdPartyPackages.take(12).forEach { (pkg, label) ->
                                    FilterChip(
                                        selected = selectedArtPackage == pkg,
                                        onClick = { selectedArtPackage = pkg },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = { onCompilePackage(selectedArtPackage, selectedArtMode) },
                            enabled = !state.busy && selectedArtPackage.isNotBlank()
                        ) {
                            Text("Compile Package ($selectedArtMode)")
                        }
                        state.compileResult?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }

            else -> Unit
        }

        val categoryFeatures = state.featureStates.filter { it.spec.category == state.selectedCategory }
        items(categoryFeatures, key = { it.spec.id }) { itemState ->
            val spec = itemState.spec
            val feedback = state.featureFeedback[spec.id]
            LabsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(spec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            if (spec.experimental) {
                                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.errorContainer) {
                                    Text(
                                        "Experimental",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { tooltipSpec = spec }) {
                        Icon(Icons.Outlined.Info, contentDescription = "Feature Details")
                    }
                }
                MetricRow("Current State", itemState.currentValue)
                MetricRow("Support & Auth", "${if (itemState.supported) "Supported" else "Unsupported"} · ${spec.privilege.label}")
                if (feedback != null) {
                    Text(
                        feedback.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (feedback.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (spec.applyCommand != null) {
                        Button(
                            onClick = { onExecuteFeature(spec, false) },
                            enabled = !state.busy && itemState.supported
                        ) { Text("Apply") }
                    }
                    if (spec.resetCommand != null) {
                        OutlinedButton(
                            onClick = { onExecuteFeature(spec, true) },
                            enabled = !state.busy && itemState.supported
                        ) { Text("Restore") }
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalTabContent(
    state: LabsTerminalUiState,
    bottomPadding: Dp,
    onInputChange: (String) -> Unit,
    onRun: () -> Unit,
    onRunHistory: (String) -> Unit,
    onAcknowledgeWarning: () -> Unit,
    onClear: () -> Unit,
    onCopyAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPadding + 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Status & UID Header
        LabsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = when {
                            state.shizukuRunning -> "Shizuku Connected (UID ${state.shizukuUid ?: "?"})"
                            state.rootAvailable -> "Root Shell Ready"
                            else -> "Shizuku Disconnected"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (state.shizukuRunning || state.rootAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Text("App UID: ${state.appUid} · Secrets auto-redacted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row {
                    IconButton(onClick = onCopyAll, enabled = state.entries.isNotEmpty()) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy Output")
                    }
                    IconButton(onClick = onClear, enabled = state.entries.isNotEmpty()) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear Terminal")
                    }
                }
            }
        }

        if (!state.warningAcknowledged) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Privileged Shell Warning: Commands run with Shizuku/ADB/Root privileges. Verify commands before executing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onAcknowledgeWarning) { Text("Acknowledge") }
                }
            }
        }

        if (state.history.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.history.take(10).forEach { cmd ->
                    FilterChip(
                        selected = false,
                        onClick = { onRunHistory(cmd) },
                        label = { Text(cmd, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }

        // Output Viewer
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            if (state.entries.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Run a shell command below (e.g., `getprop ro.build.version.release`, `dumpsys battery`, `pm list packages`).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                SelectionContainer {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.entries, key = { it.id }) { entry ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    "$ ${entry.command}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "${entry.backendLabel} · exit ${entry.exitCode} · ${entry.durationMs} ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.exitCode == 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    entry.output,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.commandInput,
                onValueChange = onInputChange,
                placeholder = { Text("Enter shell command...") },
                singleLine = true,
                enabled = !state.running,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onRun() }),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onRun,
                enabled = !state.running && state.commandInput.isNotBlank()
            ) {
                if (state.running) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Execute")
                }
            }
        }
    }
}

@Composable
private fun LabsSettingsTabContent(
    hardware: DeviceHardwareProfile?,
    bottomPadding: Dp,
    onOpenInstaller: () -> Unit,
    onRequestShizuku: () -> Unit,
    onResetStock: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { LabOperationHistoryStore.ensureLoaded(context) }
    val history by LabOperationHistoryStore.entries.collectAsStateWithLifecycle()
    val activeProfile = remember { InstallProfileStore.getActive(context) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPadding + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LabsCard {
                Text("Authorization & Capabilities", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                MetricRow("Active Backend", hardware?.authorizationStatus ?: "Checking...")
                MetricRow("App UID", hardware?.appUid?.toString() ?: "Unknown")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = onRequestShizuku) { Text("Request Shizuku Permission") }
                    OutlinedButton(onClick = onResetStock) { Text("Rollback to Stock") }
                }
            }
        }

        item {
            LabsCard {
                Text("App Installer Integration", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                MetricRow("Active Profile", "${activeProfile.name} (${activeProfile.backend.title})")
                MetricRow("Toast Mode", activeProfile.effectiveToastPreference().label)
                Button(onClick = onOpenInstaller) {
                    Text("Open App Installer")
                }
            }
        }

        item {
            LabsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Operation History (${history.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (history.isNotEmpty()) {
                        TextButton(onClick = { LabOperationHistoryStore.clear(context) }) { Text("Clear") }
                    }
                }
                if (history.isEmpty()) {
                    Text("No recorded Labs operations yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    history.take(15).forEach { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "${entry.action} · ${entry.mode.displayName} (${if (entry.success) "Success" else "Failed"})",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (entry.success) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                            )
                            Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.58f)
        )
    }
}
