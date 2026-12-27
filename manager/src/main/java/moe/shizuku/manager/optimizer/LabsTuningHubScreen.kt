package moe.shizuku.manager.optimizer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.shizuku.manager.debloater.DebloaterScreen
import moe.shizuku.manager.install.engine.InstallProfileStore
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationHistoryStore
import moe.shizuku.manager.ui.Detail
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class LabsHubTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    OPTIMIZE("Optimize", Icons.Filled.Tune, Icons.Outlined.Tune),
    DEBLOAT("Debloat", Icons.Filled.CleaningServices, Icons.Outlined.CleaningServices),
    TERMINAL("Terminal", Icons.Filled.Terminal, Icons.Outlined.Terminal),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LabsTuningHubScreen(
    bottomPadding: Dp,
    onBack: () -> Unit,
    onOpenDetail: (Detail) -> Unit = {}
) {
    val context = LocalContext.current
    val hubScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by rememberSaveable { mutableStateOf(LabsHubTab.DASHBOARD) }
    var prefs by remember { mutableStateOf(LabsHubPrefsStore.load(context)) }
    val updatePrefs: (LabsHubPreferences) -> Unit = { next ->
        prefs = next
        LabsHubPrefsStore.save(context, next)
    }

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

    LaunchedEffect(lifecycleOwner, selectedTab, prefs.telemetryEnabled, prefs.telemetryIntervalMs) {
        if (selectedTab == LabsHubTab.DASHBOARD && prefs.telemetryEnabled) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    dashboardVm.pollTelemetryTick(context)
                    delay(prefs.telemetryIntervalMs.coerceIn(800L, 5000L))
                }
            }
        }
    }

    val uidBadgeText = remember(dashState.hardware, termState.shizukuUid) {
        val uid = termState.shizukuUid ?: dashState.hardware?.appUid
        if (uid != null) "UID $uid" else "ADB"
    }

    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (prefs.themeMode) {
        HubThemeMode.SYSTEM -> systemDark
        HubThemeMode.LIGHT -> false
        HubThemeMode.DARK -> true
    }

    ShizukuExpressiveTheme {
        val baseScheme = MaterialTheme.colorScheme
        val overriddenScheme = remember(baseScheme, prefs.themeMode, prefs.amoledBlack, prefs.dynamicColors, effectiveDark) {
            val dynamic = if (prefs.dynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (effectiveDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                baseScheme
            }
            if (prefs.amoledBlack && effectiveDark) {
                dynamic.copy(
                    background = Color.Black,
                    surface = Color.Black,
                    surfaceContainerLowest = Color.Black,
                    surfaceContainerLow = Color(0xFF070707),
                    surfaceContainer = Color(0xFF0E0E0F),
                    surfaceContainerHigh = Color(0xFF151517),
                    surfaceContainerHighest = Color(0xFF1C1C1F)
                )
            } else dynamic
        }

        MaterialExpressiveTheme(
            colorScheme = overriddenScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
            motionScheme = MotionScheme.expressive()
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                        title = {
                            Column {
                                Text(
                                    text = when (selectedTab) {
                                        LabsHubTab.DASHBOARD -> "OmniShizuku Tuning"
                                        LabsHubTab.OPTIMIZE -> "Optimize"
                                        LabsHubTab.DEBLOAT -> "Debloat Manager"
                                        LabsHubTab.TERMINAL -> "Terminal"
                                        LabsHubTab.SETTINGS -> "Settings"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when (selectedTab) {
                                        LabsHubTab.DASHBOARD -> "Advanced Tuning Engine"
                                        LabsHubTab.OPTIMIZE -> "Hardware-Aware Tuning & Latency Control"
                                        LabsHubTab.DEBLOAT -> "Safe System Package Management"
                                        LabsHubTab.TERMINAL -> "Privileged Shell & Execution Stream"
                                        LabsHubTab.SETTINGS -> "Preferences, Theme & Engine Controls"
                                    },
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
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                                    Text(uidBadgeText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                            if (selectedTab == LabsHubTab.OPTIMIZE) {
                                IconButton(onClick = { optimizeVm.loadAll(context) }) { Icon(Icons.Outlined.Refresh, contentDescription = "Refresh") }
                            } else {
                                IconButton(onClick = { onOpenDetail(Detail.INSTALL) }) { Icon(Icons.Outlined.InstallMobile, contentDescription = "App Installer") }
                            }
                        }
                    )
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
                        LabsHubTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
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
                Box(Modifier.fillMaxSize().padding(innerPadding)) {
                    when (selectedTab) {
                        LabsHubTab.DASHBOARD -> DashboardTabContent(
                            state = dashState,
                            prefs = prefs,
                            bottomPadding = bottomPadding,
                            onRefresh = { dashboardVm.refreshAll(context) },
                            onDeployProfile = { profile ->
                                selectedTab = LabsHubTab.OPTIMIZE
                                optimizeVm.previewProfile(context, profile)
                            },
                            onQuickAction = { actionId ->
                                when (actionId) {
                                    "debloat" -> selectedTab = LabsHubTab.DEBLOAT
                                    "optimize_device" -> selectedTab = LabsHubTab.OPTIMIZE
                                    "battery_analysis", "wakelock_analysis" -> dashboardVm.runBatteryAnalysis(context)
                                    else -> dashboardVm.runQuickAction(context, actionId)
                                }
                            },
                            onDismissQuickAction = { dashboardVm.clearQuickActionMessage() }
                        )
                        LabsHubTab.OPTIMIZE -> OptimizeTabContent(
                            state = optState,
                            prefs = prefs,
                            bottomPadding = bottomPadding,
                            onSelectCategory = { optimizeVm.selectCategory(it) },
                            onPreviewProfile = { optimizeVm.previewProfile(context, it) },
                            onDismissPreview = { optimizeVm.dismissPreview() },
                            onConfirmApplyProfile = {
                                if (optState.previewProfile?.profile == HardwareAwareProfile.RESET_STOCK) {
                                    hubScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        ExtraPowerOptimizationSpecs.restoreAllBackedUp(context)
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                            optimizeVm.applyPreviewedProfile(context)
                                        }
                                    }
                                } else {
                                    optimizeVm.applyPreviewedProfile(context)
                                }
                            },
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
                            defaultBatchAction = ExtraPowerOptimizationSpecs.resolveDefaultDebloatAction(prefs.defaultDebloatFreeze),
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
                            prefs = prefs,
                            bottomPadding = bottomPadding,
                            onUpdatePrefs = updatePrefs,
                            onOpenInstaller = { onOpenDetail(Detail.INSTALL) },
                            onOpenDebloat = { selectedTab = LabsHubTab.DEBLOAT },
                            onRequestShizuku = { LabOperationEngine.requestShizukuPermissionIfNeeded() },
                            onClearTerminal = {
                                terminalVm.clearTerminal()
                                Toast.makeText(context, "Terminal buffer cleared", Toast.LENGTH_SHORT).show()
                            },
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
}

@Composable
private fun DashboardTabContent(
    state: DashboardUiState,
    prefs: LabsHubPreferences,
    bottomPadding: Dp,
    onRefresh: () -> Unit,
    onDeployProfile: (HardwareAwareProfile) -> Unit,
    onQuickAction: (String) -> Unit,
    onDismissQuickAction: () -> Unit
) {
    var wakelockExpanded by rememberSaveable { mutableStateOf(false) }

    if (state.loading && state.hardware == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        state.quickActionMessage?.let { msg ->
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onDismissQuickAction) { Text("Dismiss") }
                    }
                }
            }
        }

        state.hardware?.let { hw ->
            item {
                ExpressiveHubCard(cornerRadius = 22.dp, onClick = { onQuickAction("optimize_device") }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        HubIconBadge(Icons.Outlined.PhoneAndroid, size = 48.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${hw.manufacturer} ${hw.model}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Android ${hw.androidVersion} (API ${hw.apiLevel}) • Security: ${hw.securityPatch}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)) {
                                Text("${hw.authorizationStatus} • UID ${hw.appUid}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                            }
                        }
                    }
                }
            }
        }

        state.score?.let { rep ->
            item {
                val scoreAccent = when {
                    rep.overallScore >= 80 -> Color(0xFF2E9E5B)
                    rep.overallScore >= 55 -> Color(0xFFF59E0B)
                    else -> MaterialTheme.colorScheme.error
                }
                ExpressiveHubCard(cornerRadius = 22.dp, onClick = { onQuickAction("optimize_device") }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("OPTIMIZATION SCORE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        Surface(shape = RoundedCornerShape(50), color = scoreAccent.copy(alpha = 0.16f), border = BorderStroke(0.5.dp, scoreAccent.copy(alpha = 0.5f))) {
                            Text(rep.statusLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = scoreAccent, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        OptimizationScoreGauge(rep.overallScore, scoreAccent, MaterialTheme.colorScheme.surfaceContainerHigh)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${rep.statusLabel} Hygiene", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(rep.healthSummary.ifBlank { "${rep.appliedCount} applied • ${rep.pendingCount} pending" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FilledTonalButton(onClick = onRefresh, shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                                Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Refresh Score", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    val palette = listOf(Color(0xFF2E9E5B), Color(0xFF3A82F6), Color(0xFFF59E0B), Color(0xFFD946EF))
                    if (rep.categories.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rep.categories.take(4).forEachIndexed { idx, cat ->
                                val barColor = palette[idx % palette.size]
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(cat.categoryName.substringBefore(" "), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${cat.score}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = barColor)
                                    }
                                    LinearWavyProgressIndicator(progress = { (cat.score / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)), color = barColor, trackColor = barColor.copy(alpha = 0.16f))
                                }
                            }
                        }
                    }
                    Surface(
                        onClick = { onQuickAction("debloat") },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = rep.recommendations.firstOrNull() ?: "Inspect recommended debloat packages",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text("Health Analysis >", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        state.telemetry?.let { snap ->
            item {
                val tick = if (prefs.telemetryEnabled) String.format(Locale.US, "%.1fs TICK", prefs.telemetryIntervalMs / 1000f) else "PAUSED"
                HubSectionHeader("Live Hardware Telemetry") {
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)) {
                        Text(tick, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                    }
                }
            }
            item {
                val hw = state.hardware
                val ramUsedGb = String.format(Locale.US, "%.1f", snap.memory.usedKb / (1024f * 1024f))
                val ramTotalGb = String.format(Locale.US, "%.1f", snap.memory.totalKb / (1024f * 1024f))
                val maxHz = (hw?.display?.supportedRefreshRatesHz?.maxOrNull() ?: 120).coerceAtLeast(60)
                val currentHz = hw?.display?.currentRefreshRateHz ?: 60
                val cpuGhz = snap.cpu.maxMhz?.let { String.format(Locale.US, "%.2f GHz", it / 1000f) } ?: "Active"
                val batSub = buildString {
                    append(formatHubTemp(snap.battery.temperatureC, prefs.useCelsius))
                    hw?.batteryHealthLabel?.let { append(" • $it") }
                    hw?.batteryCycleCount?.let { append(" • $it cyc") }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TelemetryMetricCard("Processor Load", "${snap.cpu.usagePercent}%", "${snap.cpu.governor ?: "SoC"} • $cpuGhz", snap.cpu.usagePercent / 100f, MaterialTheme.colorScheme.primary, Icons.Outlined.Memory, Modifier.weight(1f))
                        TelemetryMetricCard("Active Memory", "${snap.memory.usedPercent}% Used", "$ramUsedGb GB / $ramTotalGb GB", snap.memory.usedPercent / 100f, Color(0xFFD946EF), Icons.Outlined.Storage, Modifier.weight(1f)) { onQuickAction("memory_analysis") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TelemetryMetricCard("Battery & Health", "${snap.battery.level}%", batSub, snap.battery.level / 100f, Color(0xFF2E9E5B), Icons.Outlined.BatteryChargingFull, Modifier.weight(1f)) { onQuickAction("battery_analysis") }
                        TelemetryMetricCard("Display Panel", "$currentHz Hz", "${hw?.display?.widthPx ?: 1080}×${hw?.display?.heightPx ?: 2400} px", currentHz.toFloat() / maxHz.toFloat(), Color(0xFF3A82F6), Icons.Outlined.Speed, Modifier.weight(1f)) { onQuickAction("optimize_device") }
                    }
                }
            }
        }

        item {
            ExpressiveHubCard(onClick = { wakelockExpanded = !wakelockExpanded; if (wakelockExpanded && state.wakelockReport == null) onQuickAction("wakelock_analysis") }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HubIconBadge(Icons.Outlined.Troubleshoot)
                    Column(Modifier.weight(1f)) {
                        Text("Wakelock & Drain Spotter", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Audit rogue CPU locks, wakeup alarms & background drain", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(if (wakelockExpanded) Icons.Filled.ExpandLess else Icons.AutoMirrored.Rounded.ArrowForwardIos, null, modifier = Modifier.size(if (wakelockExpanded) 22.dp else 14.dp))
                }
                AnimatedVisibility(visible = wakelockExpanded) {
                    val wake = state.wakelockReport
                    Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (wake == null) {
                            Text("Running wakelock & alarm audit...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            MetricRow("Current Draw (${wake.currentSource.label})", wake.currentMa?.let { "$it mA" } ?: "Unavailable")
                            MetricRow("Wake Locks (${wake.wakelockSource.label})", wake.wakelockNote)
                            MetricRow("Wakeup Alarms (${wake.alarmSource.label})", wake.alarmNote)
                            wake.wakelocks.take(5).forEach { Text("• ${it.type}: ${it.tag} (uid=${it.uid})", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace) }
                            wake.wakeupAlarms.take(5).forEach { Text("• Alarm: ${it.packageName} (${it.wakeups} wakeups)", style = MaterialTheme.typography.labelSmall) }
                            FilledTonalButton(onClick = { onQuickAction("wakelock_analysis") }, shape = RoundedCornerShape(50)) { Text("Re-run Audit") }
                        }
                    }
                }
            }
        }

        item { HubSectionHeader("Hardware-Aware Profiles") }
        items(HardwareAwareProfile.entries, key = { it.id }) { profile ->
            val icon = when (profile) {
                HardwareAwareProfile.EXTREME_GAMING -> Icons.Outlined.SportsEsports
                HardwareAwareProfile.ADAPTIVE_ENDURANCE -> Icons.Outlined.BatterySaver
                HardwareAwareProfile.OMNISHIZUKU_FLUID -> Icons.Outlined.Bolt
                HardwareAwareProfile.RESET_STOCK -> Icons.Outlined.Restore
            }
            ExpressiveHubCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HubIconBadge(icon)
                    Text(profile.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(profile.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilledTonalButton(onClick = { onDeployProfile(profile) }, shape = RoundedCornerShape(50)) {
                    Text("Deploy Profile", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item { HubSectionHeader("Quick Actions") }
        item {
            if (state.quickActionBusy) LinearWavyProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)))
            ExpressiveHubCard {
                QuickActionItem(Icons.Outlined.CleaningServices, "Debloat", "Surgically remove or manage pre-installed packages, safely") { onQuickAction("debloat") }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                QuickActionItem(Icons.Outlined.Tune, "Optimize", "Hardware-aware tuning for display, latency, GPU, network & power") { onQuickAction("optimize_device") }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                QuickActionButtonRow(Icons.Outlined.DeleteSweep, "Deep Storage & Cache Cleaner", "Reclaim application caches and clean temporary storage", "Clean Storage", !state.quickActionBusy) { onQuickAction("cache_clean") }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                QuickActionButtonRow(Icons.Outlined.Memory, "Trim Runtime RAM", "Purge background cached processes and free runtime RAM", "Trim RAM", !state.quickActionBusy) { onQuickAction("trim_ram") }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                QuickActionButtonRow(Icons.Outlined.Storage, "Hardware Storage TRIM (fstrim)", "Issue kernel discard to UFS & eMMC flash blocks to restore I/O write speed", "TRIM Flash", !state.quickActionBusy) { onQuickAction("fstrim") }
            }
        }
    }
}

@Composable
private fun QuickActionItem(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HubIconBadge(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.ArrowForwardIos, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun QuickActionButtonRow(icon: ImageVector, title: String, subtitle: String, buttonText: String, enabled: Boolean, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HubIconBadge(icon)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FilledTonalButton(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(50), modifier = Modifier.padding(start = 54.dp)) {
            Text(buttonText, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun OptimizeTabContent(
    state: OptimizeUiState,
    prefs: LabsHubPreferences,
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
    var animSliderValue by rememberSaveable { mutableFloatStateOf(1.0f) }

    state.previewProfile?.let { preview ->
        AlertDialog(
            onDismissRequest = onDismissPreview,
            title = { Text("Preview: ${preview.profile.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    preview.changes.forEach { ch ->
                        Text(
                            if (ch.supported) "• ${ch.featureTitle}: ${ch.previousValue} → ${ch.nextValue}" else "• ${ch.featureTitle}: Skipped (${ch.note})",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ch.supported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = { Button(onClick = onConfirmApplyProfile) { Text("Apply Supported") } },
            dismissButton = { TextButton(onClick = onDismissPreview) { Text("Cancel") } }
        )
    }

    tooltipSpec?.let { spec ->
        AlertDialog(
            onDismissRequest = { tooltipSpec = null },
            title = { Text(spec.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SafetyPillBadge(spec.safety, spec.experimental)
                    Text(spec.description, style = MaterialTheme.typography.bodySmall)
                    Text("Required Auth: ${spec.privilege.label}", style = MaterialTheme.typography.labelMedium)
                    Text("Expected Impact: ${spec.expectedImpact}", style = MaterialTheme.typography.bodySmall)
                    Text("Potential Drawbacks: ${spec.potentialDrawbacks}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { tooltipSpec = null }) { Text("Close") } }
        )
    }

    val context = LocalContext.current
    var liveRefreshOverrideHz by remember { mutableStateOf<Int?>(null) }
    var liveDnsPreset by remember { mutableStateOf(DnsPresetOption.STOCK) }
    var liveDnsStatus by remember { mutableStateOf("Stock / Automatic") }
    var liveBatteryTrigger by remember { mutableStateOf<Int?>(null) }
    var extraPowerStates by remember { mutableStateOf<Map<String, String?>>(emptyMap()) }

    LaunchedEffect(state.busy, state.supportedRefreshRates) {
        if (!state.busy) {
            liveRefreshOverrideHz = ExtraPowerOptimizationSpecs.readRefreshRateOverrideHz(context, state.supportedRefreshRates)
            val dnsState = ExtraPowerOptimizationSpecs.readPrivateDnsState(context)
            liveDnsPreset = dnsState.first
            liveDnsStatus = dnsState.second
            liveBatteryTrigger = ExtraPowerOptimizationSpecs.readBatterySaverTriggerPercent(context)
            extraPowerStates = ExtraPowerOptimizationSpecs.preloadStates(context)
        }
    }

    pendingDnsConfirm?.let { dns ->
        AlertDialog(
            onDismissRequest = { pendingDnsConfirm = null },
            title = { Text("Change Private DNS?") },
            text = { Text("Update system Private DNS mode to ${dns.label}?") },
            confirmButton = { Button(onClick = { val c = dns; pendingDnsConfirm = null; onSetDnsPreset(c) }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { pendingDnsConfirm = null }) { Text("Cancel") } }
        )
    }

    pendingResolutionConfirm?.let { pct ->
        AlertDialog(
            onDismissRequest = { pendingResolutionConfirm = null },
            title = { Text("Change Render Resolution?") },
            text = { Text("Scale display render resolution to $pct%?") },
            confirmButton = { Button(onClick = { val c = pct; pendingResolutionConfirm = null; onSetResolutionScale(c) }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { pendingResolutionConfirm = null }) { Text("Cancel") } }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        state.statusMessage?.let { msg ->
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onClearStatus) { Text("OK") }
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HardwareAwareProfile.entries.forEach { profile ->
                    FilledTonalButton(onClick = { onPreviewProfile(profile) }, enabled = !state.busy, shape = RoundedCornerShape(50)) {
                        Text(profile.title, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptimizationCategory.entries.forEach { cat ->
                    FilterChip(selected = state.selectedCategory == cat, onClick = { onSelectCategory(cat) }, shape = RoundedCornerShape(50), label = { Text(cat.title) })
                }
            }
        }

        when (state.selectedCategory) {
            OptimizationCategory.DISPLAY_ANIMATIONS -> {
                item { HubSectionHeader("Display & Animations") }
                item {
                    val modes = if (state.supportedRefreshRates.isNotEmpty()) state.supportedRefreshRates else listOf(60, 90, 120)
                    ExpressiveHubCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HubIconBadge(Icons.Outlined.Speed)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Display Refresh Rate", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                SafetyPillBadge(SafetyLevel.SAFE)
                            }
                        }
                        Text("Panel modes: ${modes.joinToString(", ") { "${it}Hz" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            modes.forEach { hz -> FilterChip(selected = liveRefreshOverrideHz == hz, onClick = { onSetRefreshRate(hz) }, enabled = !state.busy, shape = RoundedCornerShape(50), label = { Text("$hz Hz") }) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { onSetRefreshRate(60) }, enabled = !state.busy, shape = RoundedCornerShape(50)) { Text("Lock to 60 Hz") }
                            OutlinedButton(onClick = { onSetRefreshRate(null) }, enabled = !state.busy, shape = RoundedCornerShape(50)) { Text("Reset Stock Dynamic") }
                        }
                    }
                }
                item {
                    val formatted = String.format(Locale.US, "%.2fx", animSliderValue)
                    ExpressiveHubCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HubIconBadge(Icons.Outlined.Animation)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Window Animation Duration Scale", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                SafetyPillBadge(SafetyLevel.SAFE)
                            }
                        }
                        Text("Selected factor: $formatted", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.0f to "0.0x (Instant)", 0.25f to "0.25x (Fast)", 0.50f to "0.50x (Fluid)", 1.0f to "1.0x (Stock)").forEach { (scale, label) ->
                                FilterChip(selected = abs(animSliderValue - scale) < 0.02f, onClick = { animSliderValue = scale }, shape = RoundedCornerShape(50), label = { Text(label) })
                            }
                        }
                        Slider(value = animSliderValue, onValueChange = { animSliderValue = (it * 20f).roundToInt() / 20f }, valueRange = 0f..2f, steps = 39)
                        FilledTonalButton(onClick = { onSetAnimScale(animSliderValue) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(50)) {
                            Text("Apply $formatted Animation Speed", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                item { HubSectionHeader("Render Resolution & Scaling") }
                item {
                    ExpressiveHubCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HubIconBadge(Icons.Outlined.AspectRatio)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Output Resolution Override", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                SafetyPillBadge(SafetyLevel.ADVANCED)
                            }
                        }
                        Text("Native: ${state.nativeResolution.first}×${state.nativeResolution.second}. Scales the GPU render surface to reduce fill-rate work.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(100, 90, 85, 75).forEach { pct ->
                                FilterChip(selected = false, onClick = { if (prefs.confirmOptimizations && pct != 100) pendingResolutionConfirm = pct else onSetResolutionScale(pct) }, enabled = !state.busy, shape = RoundedCornerShape(50), label = { Text(if (pct == 100) "Native (100%)" else "$pct%") })
                            }
                        }
                        FilledTonalButton(onClick = { onSetResolutionScale(100) }, enabled = !state.busy, shape = RoundedCornerShape(50)) { Text("Reset to Native Resolution") }
                    }
                }
            }
            OptimizationCategory.NETWORK_LATENCY -> {
                item { HubSectionHeader("Network & Latency Control") }
                item {
                    ExpressiveHubCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HubIconBadge(Icons.Outlined.Dns)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Private Encrypted DNS", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                SafetyPillBadge(SafetyLevel.SAFE)
                            }
                        }
                        Text("Current: $liveDnsStatus", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DnsPresetOption.entries.forEach { preset ->
                                FilterChip(selected = liveDnsPreset == preset, onClick = { if (prefs.confirmOptimizations) pendingDnsConfirm = preset else onSetDnsPreset(preset) }, enabled = !state.busy, shape = RoundedCornerShape(50), label = { Text(preset.label) })
                            }
                        }
                    }
                }
            }
            OptimizationCategory.SYSTEM_POWER -> {
                item { HubSectionHeader("System & Power Management") }
                item {
                    ExpressiveHubCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HubIconBadge(Icons.Outlined.BatteryAlert)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Automatic Battery Saver Trigger", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                SafetyPillBadge(SafetyLevel.SAFE)
                            }
                        }
                        val triggerPct = liveBatteryTrigger
                        Text(
                            text = if (triggerPct != null && triggerPct > 0) "Current threshold: $triggerPct%" else "Current threshold: Off / OEM default",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0 to "Off", 15 to "15%", 30 to "30%", 50 to "50%").forEach { (pct, label) ->
                                FilterChip(selected = liveBatteryTrigger == pct, onClick = { onSetBatteryTrigger(pct) }, enabled = !state.busy, shape = RoundedCornerShape(50), label = { Text(label) })
                            }
                        }
                    }
                }
            }
            OptimizationCategory.STORAGE_MEMORY -> {
                item { HubSectionHeader("Storage & Memory Optimization") }
                item {
                    ExpressiveHubCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HubIconBadge(Icons.Outlined.CleaningServices)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("ZRAM & Cache Maintenance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                SafetyPillBadge(SafetyLevel.SAFE)
                            }
                        }
                        state.cleanableStorage?.let { clean ->
                            Text("Recoverable: ${String.format(Locale.US, "%.2f MB", clean.totalRecoverableBytes / (1024f * 1024f))}", style = MaterialTheme.typography.bodySmall)
                            Text(clean.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        state.zramResult?.let { zram ->
                            Text("${zram.message} (${zram.beforeUsedKb?.div(1024) ?: "?"} MB → ${zram.afterUsedKb?.div(1024) ?: "?"} MB)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = onCompactZram, enabled = !state.busy, shape = RoundedCornerShape(50)) { Text("Compact Kernel ZRAM") }
                            OutlinedButton(onClick = onCleanCaches, enabled = !state.busy, shape = RoundedCornerShape(50)) { Text("Clean Deep Caches") }
                        }
                    }
                }
            }
            OptimizationCategory.ART_RUNTIME -> {
                item { HubSectionHeader("ART Runtime Compilation") }
                item {
                    ExpressiveHubCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HubIconBadge(Icons.Outlined.Bolt)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("AOT Bytecode Pre-Compilation", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                SafetyPillBadge(SafetyLevel.SAFE)
                            }
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("speed-profile" to "Speed Profile (PGO)", "speed" to "Full AOT Speed", "quicken" to "Quicken (Fastest)", "verify" to "Verify").forEach { (mode, label) ->
                                FilterChip(selected = selectedArtMode == mode, onClick = { selectedArtMode = mode }, shape = RoundedCornerShape(50), label = { Text(label) })
                            }
                        }
                        OutlinedTextField(value = selectedArtPackage, onValueChange = { selectedArtPackage = it }, label = { Text("Target Package Name") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                        if (state.thirdPartyPackages.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.thirdPartyPackages.take(12).forEach { (pkg, label) ->
                                    FilterChip(selected = selectedArtPackage == pkg, onClick = { selectedArtPackage = pkg }, shape = RoundedCornerShape(50), label = { Text(label) })
                                }
                            }
                        }
                        FilledTonalButton(onClick = { onCompilePackage(selectedArtPackage, selectedArtMode) }, enabled = !state.busy && selectedArtPackage.isNotBlank(), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(50)) {
                            Text("Pre-compile Packages ($selectedArtMode)", fontWeight = FontWeight.SemiBold)
                        }
                        state.compileResult?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
                    }
                }
            }
            OptimizationCategory.INPUT_GPU -> {
                item { HubSectionHeader("Input Latency & GPU Acceleration") }
            }
        }

        val categoryFeatures = state.featureStates.filter { it.spec.category == state.selectedCategory }
        items(categoryFeatures, key = { it.spec.id }) { itemState ->
            val spec = itemState.spec
            val feedback = state.featureFeedback[spec.id]
            val canToggle = spec.applyCommand != null && spec.resetCommand != null && spec.expectedAppliedValue != null
            ExpressiveHubCard(cornerRadius = 18.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(spec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                            IconButton(onClick = { tooltipSpec = spec }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Outlined.Info, "Feature Details", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }
                        SafetyPillBadge(spec.safety, spec.experimental)
                        Text(spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (canToggle) {
                        Switch(checked = isOptimizationActive(itemState), onCheckedChange = { onExecuteFeature(spec, !it) }, enabled = !state.busy && itemState.supported)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("State: ${itemState.currentValue.ifBlank { "default" }} • ${spec.privilege.label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (!canToggle && spec.applyCommand != null) {
                        FilledTonalButton(onClick = { onExecuteFeature(spec, false) }, enabled = !state.busy && itemState.supported, shape = RoundedCornerShape(50)) { Text("Run") }
                    }
                }
                if (feedback != null) {
                    Text(feedback.message, style = MaterialTheme.typography.labelSmall, color = if (feedback.success) Color(0xFF2E9E5B) else MaterialTheme.colorScheme.error)
                }
            }
        }

        if (state.selectedCategory == OptimizationCategory.SYSTEM_POWER) {
            val existingIds = state.featureStates.map { it.spec.id }.toSet()
            val extraSpecs = ExtraPowerOptimizationSpecs.specs().filterNot { it.id in existingIds }
            items(extraSpecs, key = { it.id }) { spec ->
                val feedback = state.featureFeedback[spec.id]
                val supported = Build.VERSION.SDK_INT >= spec.minApi
                ExpressiveHubCard(cornerRadius = 18.dp) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(spec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                                IconButton(onClick = { tooltipSpec = spec }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Outlined.Info, "Feature Details", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                }
                            }
                            SafetyPillBadge(spec.safety, spec.experimental)
                            Text(spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val liveRaw = feedback?.takeIf { it.success }?.currentValue ?: extraPowerStates[spec.id]
                        val isActive = ExtraPowerOptimizationSpecs.isExtraPowerSpecActive(spec, liveRaw)
                        Switch(
                            checked = isActive,
                            onCheckedChange = { enable ->
                                ExtraPowerOptimizationSpecs.backupOriginalIfNeeded(context, spec.id, extraPowerStates[spec.id])
                                onExecuteFeature(spec, !enable)
                            },
                            enabled = !state.busy && supported
                        )
                    }
                    Text(
                        text = if (supported) "Privilege: ${spec.privilege.label}" else "Requires Android API ${spec.minApi}+",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (feedback != null) {
                        Text(feedback.message, style = MaterialTheme.typography.labelSmall, color = if (feedback.success) Color(0xFF2E9E5B) else MaterialTheme.colorScheme.error)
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
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ExpressiveHubCard(cornerRadius = 18.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            state.shizukuRunning -> "Shizuku Connected (UID ${state.shizukuUid ?: "?"})"
                            state.rootAvailable -> "Root Shell Ready"
                            else -> "Shizuku Disconnected"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (state.shizukuRunning || state.rootAvailable) Color(0xFF2E9E5B) else MaterialTheme.colorScheme.error
                    )
                    Text("App UID: ${state.appUid} • Secrets auto-redacted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row {
                    IconButton(onClick = onCopyAll, enabled = state.entries.isNotEmpty()) { Icon(Icons.Outlined.ContentCopy, "Copy") }
                    IconButton(onClick = onClear, enabled = state.entries.isNotEmpty()) { Icon(Icons.Outlined.DeleteSweep, "Clear") }
                }
            }
        }
        if (!state.warningAcknowledged) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.errorContainer) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Privileged Shell Warning: Commands run with Shizuku/ADB/Root privileges.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
                    TextButton(onClick = onAcknowledgeWarning) { Text("OK") }
                }
            }
        }
        if (state.history.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.history.take(10).forEach { cmd ->
                    FilterChip(selected = false, onClick = { onRunHistory(cmd) }, shape = RoundedCornerShape(50), label = { Text(cmd, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                }
            }
        }
        Surface(Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))) {
            if (state.entries.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text("Run a shell command below (e.g., `dumpsys battery`, `pm list packages`).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                SelectionContainer {
                    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.entries, key = { it.id }) { entry ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("$ ${entry.command}", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                                Text("${entry.backendLabel} • exit ${entry.exitCode} • ${entry.durationMs} ms", style = MaterialTheme.typography.labelSmall, color = if (entry.exitCode == 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                                Text(entry.output, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = state.commandInput, onValueChange = onInputChange, placeholder = { Text("Enter shell command...") }, singleLine = true, enabled = !state.running, shape = RoundedCornerShape(50), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { onRun() }), modifier = Modifier.weight(1f))
            FilledIconButton(onClick = onRun, enabled = !state.running && state.commandInput.isNotBlank(), modifier = Modifier.size(50.dp)) {
                if (state.running) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Icon(Icons.AutoMirrored.Rounded.Send, "Execute")
            }
        }
    }
}

@Composable
private fun LabsSettingsTabContent(
    hardware: DeviceHardwareProfile?,
    prefs: LabsHubPreferences,
    bottomPadding: Dp,
    onUpdatePrefs: (LabsHubPreferences) -> Unit,
    onOpenInstaller: () -> Unit,
    onOpenDebloat: () -> Unit,
    onRequestShizuku: () -> Unit,
    onClearTerminal: () -> Unit,
    onResetStock: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { LabOperationHistoryStore.ensureLoaded(context) }
    val history by LabOperationHistoryStore.entries.collectAsStateWithLifecycle()
    val activeProfile = remember { InstallProfileStore.getActive(context) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { HubSectionHeader("Appearance & Theming") }
        item { SegmentedPillBar(HubThemeMode.entries.map { it.label }, HubThemeMode.entries.indexOf(prefs.themeMode), onSelect = { onUpdatePrefs(prefs.copy(themeMode = HubThemeMode.entries[it])) }) }
        item {
            ExpressiveHubCard {
                SettingsSwitchRow(Icons.Outlined.Palette, "Material Design Dynamic Colors", "Match system palette dynamically with expressive tonal elevation", prefs.dynamicColors) { onUpdatePrefs(prefs.copy(dynamicColors = it)) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                SettingsSwitchRow(Icons.Outlined.DarkMode, "Pure AMOLED Pitch Black", "Pure #000000 background for true pixel power shutoff on OLED displays", prefs.amoledBlack) { onUpdatePrefs(prefs.copy(amoledBlack = it)) }
            }
        }
        item { HubSectionHeader("Hardware Telemetry") }
        item {
            ExpressiveHubCard {
                SettingsSwitchRow(Icons.Outlined.Speed, "Real-Time Telemetry Monitor", "Calculates CPU usage, RAM utilization, thermals, and refresh rates", prefs.telemetryEnabled) { onUpdatePrefs(prefs.copy(telemetryEnabled = it)) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Text("Telemetry Polling Interval (${prefs.telemetryIntervalMs}ms)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(800L to "0.8s", 1200L to "1.2s", 2000L to "2.0s", 3000L to "3.0s").forEach { (ms, label) ->
                        FilterChip(selected = prefs.telemetryIntervalMs == ms, onClick = { onUpdatePrefs(prefs.copy(telemetryIntervalMs = ms)) }, shape = RoundedCornerShape(50), label = { Text(label) })
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                SegmentedPillBar(listOf("Celsius (°C)", "Fahrenheit (°F)"), if (prefs.useCelsius) 0 else 1, onSelect = { onUpdatePrefs(prefs.copy(useCelsius = it == 0)) })
            }
        }
        item { HubSectionHeader("Debloat & Package Management") }
        item {
            ExpressiveHubCard {
                SegmentedPillBar(listOf("Freeze (Safe)", "Uninstall (User 0)"), if (prefs.defaultDebloatFreeze) 0 else 1, onSelect = { onUpdatePrefs(prefs.copy(defaultDebloatFreeze = it == 0)) })
                FilledTonalButton(onClick = onOpenDebloat, shape = RoundedCornerShape(50)) { Text("Open Debloat Manager") }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                UadDatabaseActionRow(context)
            }
        }
        item { HubSectionHeader("Optimize & Safety") }
        item {
            ExpressiveHubCard {
                SettingsSwitchRow(Icons.Outlined.Security, "Confirm Before Applying Optimizations", "Ask for confirmation before applying DNS or resolution changes", prefs.confirmOptimizations) { onUpdatePrefs(prefs.copy(confirmOptimizations = it)) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HubIconBadge(Icons.Outlined.Restore)
                    Column(Modifier.weight(1f)) {
                        Text("Roll Back All Changes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Reverts every recorded OmniShizuku change to OEM defaults", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = onResetStock, shape = RoundedCornerShape(50)) { Text("Reset") }
                }
            }
        }
        item { HubSectionHeader("Terminal & Shizuku Service") }
        item {
            ExpressiveHubCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HubIconBadge(Icons.Outlined.VerifiedUser, tint = Color(0xFF2E9E5B))
                    Column(Modifier.weight(1f)) {
                        Text("Privileged Service", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(hardware?.authorizationStatus?.let { "$it • App UID ${hardware.appUid}" } ?: "Checking...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(onClick = onRequestShizuku, shape = RoundedCornerShape(50)) { Text("Grant") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HubIconBadge(Icons.Outlined.DeleteSweep)
                    Column(Modifier.weight(1f)) {
                        Text("Clear Terminal Buffer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Clears execution logs and resets terminal stream", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onClearTerminal) { Text("Clear") }
                }
            }
        }
        item { HubSectionHeader("Updates & Distribution") }
        item { UpdatesDistributionCard(context, prefs, onUpdatePrefs) }
        item { HubSectionHeader("App Installer & History") }
        item {
            ExpressiveHubCard {
                MetricRow("Active Profile", "${activeProfile.name} (${activeProfile.backend.title})")
                MetricRow("Toast Mode", activeProfile.effectiveToastPreference().label)
                FilledTonalButton(onClick = onOpenInstaller, shape = RoundedCornerShape(50)) { Text("Open App Installer") }
            }
        }
        item {
            ExpressiveHubCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Operation History (${history.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (history.isNotEmpty()) TextButton(onClick = { LabOperationHistoryStore.clear(context) }) { Text("Clear") }
                }
                if (history.isEmpty()) Text("No recorded Labs operations yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else history.take(15).forEach { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${entry.action} • ${entry.mode.displayName} (${if (entry.success) "Success" else "Failed"})", style = MaterialTheme.typography.labelMedium, color = if (entry.success) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
                        Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { HubSectionHeader("About") }
        item {
            ExpressiveHubCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HubIconBadge(Icons.Outlined.Info)
                    Column(Modifier.weight(1f)) {
                        Text("OmniShizuku Labs Tuning Engine", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Advanced Open-Source System Tuning & Hardware Telemetry", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.42f))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.58f))
    }
}
