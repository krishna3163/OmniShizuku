// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.shizuku.manager.R
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

// Semantic Material 3 Expressive palette aliases sourced from active ShizukuExpressiveTheme
private val GhostBg: Color @Composable get() = MaterialTheme.colorScheme.background
private val GhostCard: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow
private val GhostCardHigh: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
private val GhostBorder: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
private val GhostPrimary: Color @Composable get() = MaterialTheme.colorScheme.primary
private val GhostPrimaryContainer: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
private val GhostGlow: Color @Composable get() = MaterialTheme.colorScheme.primary
private val GhostMint: Color @Composable get() = MaterialTheme.colorScheme.tertiary
private val GhostError: Color @Composable get() = MaterialTheme.colorScheme.error
private val GhostText: Color @Composable get() = MaterialTheme.colorScheme.onSurface
private val GhostTextMuted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GhostNetworkScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel = remember { GhostNetworkViewModel() }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showSimSheet by remember { mutableStateOf(false) }
    var showNewPresetDialog by remember { mutableStateOf(false) }
    var showAutomationHelpDialog by remember { mutableStateOf(false) }
    var showScheduleSheet by remember { mutableStateOf(false) }
    var tickNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        viewModel.refresh(context)
    }

    DisposableEffect(Unit) {
        val listener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                scope.launch { viewModel.refresh(context) }
            }
        }
        runCatching { Shizuku.addRequestPermissionResultListener(listener) }
        onDispose {
            runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
        }
    }

    // Live elapsed timer tick + auto turn-off check
    LaunchedEffect(state.isGhostOn, state.autoOffAtMs) {
        while (state.isGhostOn) {
            tickNowMs = System.currentTimeMillis()
            if (state.autoOffAtMs > 0L && tickNowMs >= state.autoOffAtMs) {
                viewModel.toggleGhostMode(context)
                break
            }
            delay(15_000L)
        }
    }

    ShizukuExpressiveTheme {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(GhostBg),
            containerColor = GhostBg,
            bottomBar = {
                if (state.subScreen == GhostSubScreen.NONE) {
                    GhostBottomBar(
                        selectedTab = state.selectedTab,
                        onSelectTab = { viewModel.selectTab(it) }
                    )
                }
            },
            floatingActionButton = {
                if (state.subScreen == GhostSubScreen.NONE && state.selectedTab == GhostNetworkTab.PRESETS) {
                    FloatingActionButton(
                        onClick = { showNewPresetDialog = true },
                        containerColor = GhostPrimaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Text("New preset", fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else if (state.subScreen == GhostSubScreen.SCHEDULE) {
                    FloatingActionButton(
                        onClick = { showScheduleSheet = true },
                        containerColor = GhostPrimary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add schedule window")
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = maxOf(innerPadding.calculateBottomPadding(), bottomPadding))
                    .statusBarsPadding()
            ) {
                when (state.subScreen) {
                    GhostSubScreen.DIAGNOSTICS -> GhostDiagnosticsView(
                        state = state,
                        onBack = { viewModel.closeSubScreen() },
                        onRunCheck = { scope.launch { viewModel.runDiagnostics(context) } },
                        onOpenLog = { viewModel.openSubScreen(GhostSubScreen.COMMAND_LOG) }
                    )
                    GhostSubScreen.COMMAND_LOG -> GhostCommandLogView(
                        logs = state.commandLogs,
                        onBack = { viewModel.openSubScreen(GhostSubScreen.DIAGNOSTICS) },
                        onCopyAll = {
                            val text = state.commandLogs.joinToString("\n\n") {
                                "[exit ${it.exitCode}] ${it.command}\n${it.output}".trim()
                            }
                            copyText(context, "Ghost Mode Log", text)
                        },
                        onClear = { viewModel.clearCommandLogs(context) }
                    )
                    GhostSubScreen.STATISTICS -> GhostStatisticsView(
                        state = state,
                        onBack = { viewModel.closeSubScreen() }
                    )
                    GhostSubScreen.SCHEDULE -> GhostScheduleView(
                        schedules = state.schedules,
                        conflictCount = state.scheduleConflictCount,
                        onBack = { viewModel.closeSubScreen() },
                        onAdd = { showScheduleSheet = true },
                        onRemove = { viewModel.removeScheduleWindow(context, it) }
                    )
                    GhostSubScreen.NONE -> when (state.selectedTab) {
                        GhostNetworkTab.HOME -> GhostHomeView(
                            state = state,
                            nowMs = tickNowMs,
                            onToggleGhost = {
                                val rootReady = state.activeMode == moe.shizuku.manager.labs.common.ExecutionMode.ROOT
                                val needsShizukuPerm = !rootReady && runCatching {
                                    Shizuku.pingBinder() &&
                                        Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED
                                }.getOrDefault(false)
                                if (needsShizukuPerm) {
                                    runCatching { Shizuku.requestPermission(0) }
                                } else {
                                    scope.launch { viewModel.toggleGhostMode(context) }
                                }
                            },
                            onRefreshProvider = {
                                val rootReady = state.activeMode == moe.shizuku.manager.labs.common.ExecutionMode.ROOT
                                val needsShizukuPerm = !rootReady && runCatching {
                                    Shizuku.pingBinder() &&
                                        Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED
                                }.getOrDefault(false)
                                if (needsShizukuPerm) {
                                    runCatching { Shizuku.requestPermission(0) }
                                } else {
                                    scope.launch { viewModel.refresh(context) }
                                }
                            },
                            onOpenSimSheet = { showSimSheet = true },
                            onOpenSchedule = { viewModel.openSubScreen(GhostSubScreen.SCHEDULE) },
                            onOpenStats = { viewModel.openSubScreen(GhostSubScreen.STATISTICS) },
                            onOpenDiagnostics = {
                                viewModel.openSubScreen(GhostSubScreen.DIAGNOSTICS)
                                scope.launch { viewModel.runDiagnostics(context) }
                            },
                            onOpenPresets = { viewModel.selectTab(GhostNetworkTab.PRESETS) },
                            onAutoOffMinutes = { viewModel.setAutoTurnOffMinutes(context, it) },
                            onAutoOffUntilMorning = { viewModel.setAutoTurnOffUntilMorning(context) },
                            onExitLabs = onBack
                        )
                        GhostNetworkTab.PRESETS -> GhostPresetsView(
                            state = state,
                            onSelectPreset = { viewModel.selectCommandPreset(context, it) },
                            onCopy = { copyText(context, "Ghost Preset", it) },
                            onDeleteCustom = { viewModel.deleteCustomPreset(context, it) }
                        )
                        GhostNetworkTab.SETTINGS -> GhostSettingsView(
                            state = state,
                            onToggleNotif = { viewModel.toggleStatusNotification(context, it) },
                            onOpenSchedule = { viewModel.openSubScreen(GhostSubScreen.SCHEDULE) },
                            onOpenExactAlarms = { openExactAlarmSettings(context) },
                            onOpenBatteryOpt = { openBatterySettings(context) },
                            onToggleAutomation = { viewModel.toggleAutomation(context, it) },
                            onShowAutomationHelp = { showAutomationHelpDialog = true },
                            onAddTile = { requestAddGhostTile(context) },
                            onPinWidget = { requestPinGhostWidget(context) }
                        )
                    }
                }
            }
        }

        // --- SIM Selection Bottom Sheet ---
        if (showSimSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSimSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = GhostText
            ) {
                val sim1 = state.simCards.getOrNull(0)?.displayName ?: "SIM 1"
                val sim2 = state.simCards.getOrNull(1)?.displayName ?: "SIM 2"
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).navigationBarsPadding()) {
                    Text("SIM cards", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text("Choose which SIM should become unreachable.", color = GhostTextMuted, fontSize = 14.sp)
                    Spacer(Modifier.height(16.dp))
                    SimOptionRow(
                        selected = state.simSlotMode == GhostSimSlotMode.ALL,
                        title = "All SIMs",
                        subtitle = "Calls to all numbers are blocked",
                        badgeText = null,
                        onClick = { viewModel.selectSimMode(context, GhostSimSlotMode.ALL); showSimSheet = false }
                    )
                    SimOptionRow(
                        selected = state.simSlotMode == GhostSimSlotMode.SIM_1,
                        title = sim1,
                        subtitle = "Still reachable: $sim2",
                        badgeText = "1",
                        onClick = { viewModel.selectSimMode(context, GhostSimSlotMode.SIM_1); showSimSheet = false }
                    )
                    SimOptionRow(
                        selected = state.simSlotMode == GhostSimSlotMode.SIM_2,
                        title = sim2,
                        subtitle = "Still reachable: $sim1",
                        badgeText = "2",
                        onClick = { viewModel.selectSimMode(context, GhostSimSlotMode.SIM_2); showSimSheet = false }
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
        }

        // --- New Custom Preset Dialog ---
        if (showNewPresetDialog) {
            NewPresetDialog(
                onDismiss = { showNewPresetDialog = false },
                onSave = { title, desc, onCmds, offCmds ->
                    viewModel.saveCustomPreset(context, title, desc, onCmds, offCmds)
                    showNewPresetDialog = false
                }
            )
        }

        // --- Automation Help Dialog ---
        if (showAutomationHelpDialog) {
            AutomationHelpDialog(
                packageName = context.packageName,
                onDismiss = { showAutomationHelpDialog = false },
                onCopy = { copyText(context, "Ghost Mode Broadcast", it) }
            )
        }

        // --- New Time Window Bottom Sheet ---
        if (showScheduleSheet) {
            NewScheduleWindowSheet(
                onDismiss = { showScheduleSheet = false },
                onSave = { window ->
                    viewModel.addScheduleWindow(context, window)
                    showScheduleSheet = false
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GhostHomeView(
    state: GhostNetworkUiState,
    nowMs: Long,
    onToggleGhost: () -> Unit,
    onRefreshProvider: () -> Unit,
    onOpenSimSheet: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenPresets: () -> Unit,
    onAutoOffMinutes: (Int) -> Unit,
    onAutoOffUntilMorning: () -> Unit,
    onExitLabs: () -> Unit
) {
    val providerReady = state.providerLabel != "Disconnected"
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Ghost Mode",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = GhostText,
                modifier = Modifier.clickable { onExitLabs() }
            )
            Surface(
                onClick = onRefreshProvider,
                shape = RoundedCornerShape(50),
                color = GhostCardHigh
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (providerReady) GhostMint else GhostError)
                    )
                    Text(
                        text = state.providerLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = GhostText
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Hero Concentric-Ring Ghost Button
        GhostHeroCircleButton(
            isOn = state.isGhostOn,
            isBusy = state.isBusy,
            onClick = onToggleGhost
        )

        Spacer(Modifier.height(22.dp))

        Text(
            text = if (state.isGhostOn) "You are unreachable" else "You are reachable",
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 28.sp),
            fontWeight = FontWeight.SemiBold,
            color = GhostText,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (state.isGhostOn) {
                "Callers hear \"subscriber unavailable\". Mobile data keeps working."
            } else {
                "Calls and mobile data work as usual. Tap the ghost to go invisible."
            },
            color = GhostTextMuted,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        Spacer(Modifier.height(18.dp))

        // Info Pills
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GhostInfoPill(Icons.Outlined.Layers, state.activeCommandPreset.title, onOpenPresets)
            GhostInfoPill(Icons.Outlined.SimCard, state.activeSimLabel, onOpenSimSheet)
            if (state.isGhostOn) {
                val mins = if (state.activeSinceMs > 0L) ((nowMs - state.activeSinceMs) / 60_000L).coerceAtLeast(0L) else 0L
                val elapsed = if (mins < 1) "Active for < 1 min" else "Active for $mins min"
                GhostInfoPill(Icons.Outlined.Timer, elapsed) {}
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = state.errorMessage,
                    color = GhostError,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        // Auto Turn-Off Card (visible when ON, matching screenshot)
        AnimatedVisibility(visible = state.isGhostOn) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = GhostCard,
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GhostIconCircle(Icons.Outlined.Timer)
                        Column {
                            Text("Auto turn-off", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = GhostText)
                            Text("Turn Ghost Mode off automatically after:", color = GhostTextMuted, fontSize = 13.sp)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GhostOutlineChip("30 min") { onAutoOffMinutes(30) }
                        GhostOutlineChip("1 hour") { onAutoOffMinutes(60) }
                        GhostOutlineChip("2 hours") { onAutoOffMinutes(120) }
                        GhostOutlineChip("Until 8:00") { onAutoOffUntilMorning() }
                    }
                }
            }
        }

        // 2x2 Status Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GhostStatGridCard(
                icon = Icons.Outlined.SimCard,
                label = "SIM",
                value = state.activeSimLabel,
                modifier = Modifier.weight(1f),
                onClick = onOpenSimSheet
            )
            GhostStatGridCard(
                icon = Icons.Outlined.Schedule,
                label = "Schedule",
                value = if (state.schedules.isEmpty()) "Off" else "${state.schedules.size} window(s)",
                modifier = Modifier.weight(1f),
                onClick = onOpenSchedule
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GhostStatGridCard(
                icon = Icons.Outlined.BarChart,
                label = "Today",
                value = if (state.todayMinutes < 1) "< 1 min" else "${state.todayMinutes} min",
                modifier = Modifier.weight(1f),
                onClick = onOpenStats
            )
            GhostStatGridCard(
                icon = Icons.Outlined.MonitorHeart,
                label = "Diagnostics",
                value = "Check state",
                modifier = Modifier.weight(1f),
                onClick = onOpenDiagnostics
            )
        }

        Spacer(Modifier.height(12.dp))

        // Preset Summary Card
        Surface(
            onClick = onOpenPresets,
            shape = RoundedCornerShape(22.dp),
            color = GhostCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GhostIconCircle(Icons.Outlined.Layers)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Preset", color = GhostTextMuted, fontSize = 13.sp)
                    Text(
                        text = state.activeCommandPreset.title,
                        color = GhostText,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                }
                Text("Change", color = GhostPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GhostHeroCircleButton(
    isOn: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "ghostPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val glowColor = GhostGlow
    val inactiveRingColor = GhostBorder
    val circleTop by animateColorAsState(
        if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "top"
    )
    val circleBottom by animateColorAsState(
        if (isOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        label = "bot"
    )
    val iconTint by animateColorAsState(
        if (isOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "tint"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(256.dp)
            .clip(CircleShape)
            .clickable(enabled = !isBusy, onClick = onClick)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension / 2f
            val ringColor = if (isOn) glowColor else inactiveRingColor
            if (isOn) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor.copy(alpha = 0.34f), Color.Transparent),
                        center = center,
                        radius = baseRadius * pulse
                    ),
                    center = center,
                    radius = baseRadius * pulse
                )
            }
            drawCircle(
                color = ringColor.copy(alpha = if (isOn) 0.35f else 0.45f),
                center = center,
                radius = baseRadius * 0.93f,
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = ringColor.copy(alpha = if (isOn) 0.55f else 0.65f),
                center = center,
                radius = baseRadius * 0.80f,
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                brush = Brush.verticalGradient(listOf(circleTop, circleBottom)),
                center = center,
                radius = baseRadius * 0.68f
            )
        }

        if (isBusy) {
            CircularProgressIndicator(
                color = iconTint,
                strokeWidth = 4.dp,
                modifier = Modifier.size(48.dp)
            )
        } else {
            Icon(
                painter = painterResource(id = R.drawable.ic_ghost_lab),
                contentDescription = if (isOn) "Turn Ghost Mode off" else "Turn Ghost Mode on",
                tint = iconTint,
                modifier = Modifier.size(64.dp)
            )
        }
    }
}

@Composable
private fun GhostPresetsView(
    state: GhostNetworkUiState,
    onSelectPreset: (String) -> Unit,
    onCopy: (String) -> Unit,
    onDeleteCustom: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("Presets", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = GhostText)
        Spacer(Modifier.height(4.dp))
        Text(
            "Command sets for different phones. Start with Universal.",
            color = GhostTextMuted,
            fontSize = 14.sp
        )
        Spacer(Modifier.height(16.dp))

        state.commandPresets.forEach { preset ->
            val isSelected = preset.id == state.selectedPresetId
            var expanded by remember(preset.id) { mutableStateOf(isSelected) }

            Surface(
                onClick = { onSelectPreset(preset.id) },
                shape = RoundedCornerShape(22.dp),
                color = GhostCard,
                border = if (isSelected) BorderStroke(1.5.dp, GhostPrimary) else null,
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelectPreset(preset.id) },
                            colors = RadioButtonDefaults.colors(selectedColor = GhostPrimary, unselectedColor = GhostTextMuted)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(preset.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = GhostText)
                        Spacer(Modifier.width(8.dp))
                        if (preset.isBuiltIn) {
                            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.tertiaryContainer) {
                                Text(
                                    "Built-in",
                                    color = GhostMint,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { onDeleteCustom(preset.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete preset", tint = GhostError)
                            }
                        }
                    }

                    if (preset.description.isNotBlank()) {
                        Text(
                            text = preset.description,
                            color = GhostTextMuted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(start = 48.dp, end = 8.dp, bottom = 10.dp)
                        )
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CommandCodeBlock("Turn on", preset.onCommands)
                            CommandCodeBlock("Turn off", preset.offCommands)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { expanded = !expanded }) {
                            Icon(
                                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = GhostPrimary
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (expanded) "Hide" else "Commands", color = GhostPrimary)
                        }
                        IconButton(onClick = {
                            val block = "Turn on:\n${preset.onCommands.joinToString("\n")}\n\nTurn off:\n${preset.offCommands.joinToString("\n")}"
                            onCopy(block)
                        }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy commands", tint = GhostTextMuted)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun GhostDiagnosticsView(
    state: GhostNetworkUiState,
    onBack: () -> Unit,
    onRunCheck: () -> Unit,
    onOpenLog: () -> Unit
) {
    val report = state.diagnostics
    val blocked = report?.callsLikelyBlocked == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        IconButton(onClick = onBack, modifier = Modifier.padding(top = 4.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = GhostText)
        }
        Text("Diagnostics", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = GhostText)
        Spacer(Modifier.height(16.dp))

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            // Verdict Card
            Surface(shape = RoundedCornerShape(22.dp), color = GhostCard, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(48.dp).clip(CircleShape).background(
                                if (blocked) GhostPrimaryContainer else MaterialTheme.colorScheme.tertiaryContainer
                            )
                        ) {
                            Icon(Icons.Outlined.Call, contentDescription = null, tint = if (blocked) GhostPrimary else GhostMint)
                        }
                        Column {
                            Text("Incoming calls", color = GhostTextMuted, fontSize = 13.sp)
                            Text(
                                text = when {
                                    state.isRunningDiagnostics -> "Checking..."
                                    report == null -> "Not checked yet"
                                    blocked -> "Most likely blocked"
                                    else -> "Most likely allowed"
                                },
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = GhostText
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (blocked) {
                            "2G/3G fallback is off and no IMS service is bound on checked SIMs."
                        } else {
                            "Calls can reach the phone over 2G/3G or VoLTE. This is the normal state when Ghost Mode is off."
                        },
                        color = GhostTextMuted,
                        fontSize = 14.sp
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("DETAILS", color = GhostPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(10.dp))

            Surface(shape = RoundedCornerShape(22.dp), color = GhostCard, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val slots = report?.slots.orEmpty()
                    if (slots.isEmpty()) {
                        Text("Tap \"Check again\" to read live modem and IMS state.", color = GhostTextMuted, fontSize = 14.sp)
                    } else {
                        slots.forEachIndexed { idx, slot ->
                            if (idx > 0) HorizontalDivider(color = GhostBorder)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.Call, contentDescription = null, tint = GhostPrimary, modifier = Modifier.size(18.dp))
                                Text("SIM ${slot.slot + 1} · ${slot.carrierName}", fontWeight = FontWeight.SemiBold, color = GhostText)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Network types", color = GhostTextMuted, fontSize = 14.sp)
                                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 12.dp)) {
                                    Text(
                                        if (slot.blocksLegacyVoice == true) "LTE/5G only" else "2G/3G allowed",
                                        color = if (slot.blocksLegacyVoice == true) GhostPrimary else GhostText,
                                        fontWeight = FontWeight.Medium
                                    )
                                    slot.networkMask?.let {
                                        Text(
                                            GhostNetworkMask.readableLabels(it),
                                            color = GhostTextMuted,
                                            fontSize = 11.sp,
                                            textAlign = TextAlign.End
                                        )
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("IMS (VoLTE) service", color = GhostTextMuted, fontSize = 14.sp)
                                Column(horizontalAlignment = Alignment.End) {
                                    val bound = slot.boundImsPackages.isNotEmpty()
                                    Text(
                                        if (bound) "Bound" else "Unbound / off",
                                        color = if (bound) GhostText else GhostMint,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (bound) {
                                        Text(slot.boundImsPackages.joinToString(", "), color = GhostTextMuted, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                        if (report != null && report.disabledImsPackages.isNotEmpty()) {
                            HorizontalDivider(color = GhostBorder)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Disabled IMS packages", color = GhostTextMuted, fontSize = 14.sp)
                                Text(
                                    report.disabledImsPackages.joinToString(", "),
                                    color = GhostPrimary,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.padding(start = 12.dp)
                                )
                            }
                        }
                        HorizontalDivider(color = GhostBorder)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Mobile data", color = GhostTextMuted, fontSize = 14.sp)
                            Text(report?.mobileDataLabel ?: "Unknown", color = GhostMint, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                "This is a best-effort reading of modem state. The most reliable test is to call yourself from another phone.",
                color = GhostTextMuted,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(16.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onRunCheck,
                enabled = !state.isRunningDiagnostics,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = GhostCardHigh, contentColor = GhostText)
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Check again")
            }
            OutlinedButton(
                onClick = onOpenLog,
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, GhostBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = GhostPrimary)
            ) {
                Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Command log")
            }
        }
    }
}

@Composable
private fun GhostCommandLogView(
    logs: List<GhostCommandLogItem>,
    onBack: () -> Unit,
    onCopyAll: () -> Unit,
    onClear: () -> Unit
) {
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = GhostText)
            }
            Row {
                IconButton(onClick = onCopyAll) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy all", tint = GhostText)
                }
                IconButton(onClick = onClear) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear logs", tint = GhostText)
                }
            }
        }
        Text("Command log", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = GhostText)
        Spacer(Modifier.height(8.dp))
        Text(
            "Safe to share. Phone numbers, IMEI, IMSI, ICCID, IP and MAC addresses and emails are removed automatically. Nothing leaves your phone unless you copy it yourself.",
            color = GhostTextMuted,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(14.dp))

        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (logs.isEmpty()) {
                Surface(shape = RoundedCornerShape(18.dp), color = GhostCard, modifier = Modifier.fillMaxWidth()) {
                    Text("No commands logged yet.", color = GhostTextMuted, modifier = Modifier.padding(20.dp))
                }
            } else {
                logs.forEach { item ->
                    Surface(shape = RoundedCornerShape(18.dp), color = GhostCard, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (item.exitCode == 0) GhostMint else GhostError)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.command,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = GhostText,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(timeFmt.format(Date(item.timestampMs)), color = GhostTextMuted, fontSize = 12.sp)
                                    Text(
                                        "exit ${item.exitCode}",
                                        color = if (item.exitCode == 0) GhostMint else GhostError,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                if (item.output.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = item.output,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        color = GhostTextMuted,
                                        maxLines = 6,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun GhostStatisticsView(
    state: GhostNetworkUiState,
    onBack: () -> Unit
) {
    val maxMin = (state.dailyStats.maxOfOrNull { it.minutes } ?: 0L).coerceAtLeast(1L)

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        IconButton(onClick = onBack, modifier = Modifier.padding(top = 4.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = GhostText)
        }
        Text("Statistics", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = GhostText)
        Spacer(Modifier.height(18.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SimpleStatCard("Today", formatMins(state.todayMinutes), Modifier.weight(1f))
            SimpleStatCard("Last 7 days", formatMins(state.last7DaysMinutes), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SimpleStatCard("All time", formatMins(state.allTimeMinutes), Modifier.weight(1f))
            SimpleStatCard("Sessions", "${state.totalSessions}", Modifier.weight(1f))
        }

        Spacer(Modifier.height(24.dp))
        Text("LAST 7 DAYS", color = GhostPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))

        Surface(shape = RoundedCornerShape(22.dp), color = GhostCard, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                state.dailyStats.forEach { day ->
                    val frac = if (day.minutes <= 0L) 1f else (day.minutes.toFloat() / maxMin.toFloat()).coerceIn(0.12f, 1f)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(130.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (day.minutes > 0L) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height((130f * frac).dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GhostPrimary)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(day.dayLabel, color = GhostTextMuted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun GhostScheduleView(
    schedules: List<GhostScheduleWindow>,
    conflictCount: Int,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit
) {
    val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        IconButton(onClick = onBack, modifier = Modifier.padding(top = 4.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = GhostText)
        }
        Text("Schedule", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = GhostText)
        Spacer(Modifier.height(6.dp))
        Text("Turn on and off automatically on the days you pick", color = GhostTextMuted, fontSize = 14.sp)
        if (conflictCount > 0) {
            Spacer(Modifier.height(10.dp))
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "$conflictCount overlapping schedule window(s) detected.",
                    color = GhostError,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        if (schedules.isEmpty()) {
            Surface(onClick = onAdd, shape = RoundedCornerShape(18.dp), color = GhostCard, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "No windows yet. Add one, for example weekdays 8:00 – 20:00.",
                    color = GhostTextMuted,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(18.dp)
                )
            }
        } else {
            schedules.forEach { w ->
                Surface(shape = RoundedCornerShape(18.dp), color = GhostCard, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${formatTime(w.startHour, w.startMinute)} – ${formatTime(w.endHour, w.endMinute)}",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 17.sp,
                                color = GhostText
                            )
                            Text(
                                w.dayValues.sorted().mapNotNull { dayNames.getOrNull(it - 1) }.joinToString(", "),
                                color = GhostTextMuted,
                                fontSize = 13.sp
                            )
                        }
                        IconButton(onClick = { onRemove(w.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove window", tint = GhostError)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "If the phone was off at the start time, the mode turns on right after boot. A mode you turn on manually is never switched off by a reboot.",
            color = GhostTextMuted,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun GhostSettingsView(
    state: GhostNetworkUiState,
    onToggleNotif: (Boolean) -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenExactAlarms: () -> Unit,
    onOpenBatteryOpt: () -> Unit,
    onToggleAutomation: (Boolean) -> Unit,
    onShowAutomationHelp: () -> Unit,
    onAddTile: () -> Unit,
    onPinWidget: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = GhostText)
        Spacer(Modifier.height(18.dp))

        SectionLabel("MODE")
        Surface(shape = RoundedCornerShape(22.dp), color = GhostCard, modifier = Modifier.fillMaxWidth()) {
            Column {
                SettingsToggleRow(
                    icon = Icons.Outlined.NotificationsNone,
                    title = "Status notification",
                    subtitle = "Ongoing notification with elapsed time and a \"Turn off\" button",
                    checked = state.statusNotificationEnabled,
                    onCheckedChange = onToggleNotif
                )
                HorizontalDivider(color = GhostBorder, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsArrowRow(
                    icon = Icons.Outlined.Schedule,
                    title = "Schedule",
                    subtitle = if (state.schedules.isEmpty()) "Off" else "${state.schedules.size} active window(s)",
                    onClick = onOpenSchedule
                )
                HorizontalDivider(color = GhostBorder, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsArrowRow(
                    icon = Icons.Outlined.Alarm,
                    title = "Alarms & reminders",
                    subtitle = "Allow exact alarms so schedules fire on time",
                    onClick = onOpenExactAlarms
                )
                HorizontalDivider(color = GhostBorder, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsArrowRow(
                    icon = Icons.Outlined.BatteryChargingFull,
                    title = "Background work",
                    subtitle = "Disable battery optimization for reliable schedules",
                    onClick = onOpenBatteryOpt
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("AUTOMATION")
        Surface(shape = RoundedCornerShape(22.dp), color = GhostCard, modifier = Modifier.fillMaxWidth()) {
            Column {
                SettingsToggleRow(
                    icon = Icons.Outlined.Bolt,
                    title = "Automation apps",
                    subtitle = "Let Tasker, Automate, MacroDroid or adb turn Ghost Mode on and off.",
                    checked = state.automationEnabled,
                    onCheckedChange = onToggleAutomation
                )
                HorizontalDivider(color = GhostBorder, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsArrowRow(
                    icon = Icons.Outlined.Terminal,
                    title = "How to set it up",
                    subtitle = "View broadcast package, actions, and timer extras",
                    onClick = onShowAutomationHelp
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("QUICK ACCESS")
        Surface(shape = RoundedCornerShape(22.dp), color = GhostCard, modifier = Modifier.fillMaxWidth()) {
            Column {
                SettingsArrowRow(
                    icon = Icons.Outlined.Dashboard,
                    title = "Add Quick Settings tile",
                    subtitle = "Toggle Ghost Mode from the notification shade",
                    onClick = onAddTile
                )
                HorizontalDivider(color = GhostBorder, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsArrowRow(
                    icon = Icons.Outlined.Widgets,
                    title = "Home screen widget",
                    subtitle = "Long-press the home screen → Widgets → OmniShizuku",
                    onClick = onPinWidget
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GhostBottomBar(selectedTab: GhostNetworkTab, onSelectTab: (GhostNetworkTab) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        GhostNetworkTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    val icon = when (tab) {
                        GhostNetworkTab.HOME -> if (selected) Icons.Default.Home else Icons.Outlined.Home
                        GhostNetworkTab.PRESETS -> if (selected) Icons.Default.Layers else Icons.Outlined.Layers
                        GhostNetworkTab.SETTINGS -> if (selected) Icons.Default.Settings else Icons.Outlined.Settings
                    }
                    Icon(icon, contentDescription = tab.label)
                },
                label = { Text(tab.label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = GhostText,
                    indicatorColor = GhostPrimaryContainer,
                    unselectedIconColor = GhostTextMuted,
                    unselectedTextColor = GhostTextMuted
                )
            )
        }
    }
}

@Composable
private fun CommandCodeBlock(label: String, commands: List<String>) {
    Column(modifier = Modifier.padding(start = 8.dp, end = 8.dp)) {
        Text(label, color = GhostPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = commands.joinToString("\n"),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = GhostText,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            )
        }
    }
}

@Composable
private fun SimOptionRow(selected: Boolean, title: String, subtitle: String, badgeText: String?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = GhostPrimary, unselectedColor = GhostTextMuted)
        )
        Spacer(Modifier.width(6.dp))
        if (badgeText == null) {
            Icon(Icons.Outlined.SimCard, contentDescription = null, tint = GhostTextMuted, modifier = Modifier.size(22.dp))
        } else {
            Surface(shape = RoundedCornerShape(5.dp), border = BorderStroke(1.5.dp, GhostTextMuted), color = Color.Transparent) {
                Text(badgeText, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GhostTextMuted, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, color = GhostText, fontWeight = FontWeight.Medium, fontSize = 16.sp)
            Text(subtitle, color = GhostTextMuted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun GhostIconCircle(icon: ImageVector) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Icon(icon, contentDescription = null, tint = GhostPrimary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun GhostInfoPill(icon: ImageVector, text: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(50), color = GhostCardHigh) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = GhostTextMuted, modifier = Modifier.size(14.dp))
            Text(text, color = GhostText, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun GhostOutlineChip(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        modifier = Modifier.height(36.dp)
    ) {
        Text(text, color = GhostText, fontSize = 13.sp)
    }
}

@Composable
private fun GhostStatGridCard(icon: ImageVector, label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(22.dp), color = GhostCard, modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            GhostIconCircle(icon)
            Spacer(Modifier.height(14.dp))
            Text(label, color = GhostTextMuted, fontSize = 13.sp)
            Text(value, color = GhostText, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SimpleStatCard(label: String, value: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(20.dp), color = GhostCard, modifier = modifier) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(label, color = GhostTextMuted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Text(value, color = GhostText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = GhostPrimary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsToggleRow(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GhostIconCircle(icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = GhostText, fontWeight = FontWeight.Medium, fontSize = 16.sp)
            Text(subtitle, color = GhostTextMuted, fontSize = 13.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = GhostPrimary, checkedThumbColor = MaterialTheme.colorScheme.onPrimary)
        )
    }
}

@Composable
private fun SettingsArrowRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GhostIconCircle(icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = GhostText, fontWeight = FontWeight.Medium, fontSize = 16.sp)
            Text(subtitle, color = GhostTextMuted, fontSize = 13.sp)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = GhostTextMuted)
    }
}

@Composable
private fun NewPresetDialog(onDismiss: () -> Unit, onSave: (String, String, String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var onCmds by remember { mutableStateOf("cmd phone ims disable -s 0\ncmd phone set-allowed-network-types-for-users -s 0 01000001000000000000") }
    var offCmds by remember { mutableStateOf("cmd phone set-allowed-network-types-for-users -s 0 {{SAVED_MASK}}\ncmd phone ims enable -s 0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("New preset", color = GhostText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
                OutlinedTextField(value = onCmds, onValueChange = { onCmds = it }, label = { Text("Turn on commands") }, minLines = 3)
                OutlinedTextField(value = offCmds, onValueChange = { offCmds = it }, label = { Text("Turn off commands") }, minLines = 3)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title, desc, onCmds, offCmds) }) { Text("Save", color = GhostPrimary) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = GhostTextMuted) } }
    )
}

@Composable
private fun AutomationHelpDialog(packageName: String, onDismiss: () -> Unit, onCopy: (String) -> Unit) {
    val snippet = """
        Package: $packageName
        Action: $packageName.action.GHOST_TURN_ON
                $packageName.action.GHOST_TURN_OFF
                $packageName.action.GHOST_TOGGLE
        Timer (optional, pick one):
          minutes = 60  (or 1.5)
          seconds = 90
          until = Unix time, s or ms

        adb shell am broadcast -p $packageName \
          -a $packageName.action.GHOST_TURN_ON --ei minutes 60
    """.trimIndent()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("How to set it up", color = GhostText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Send a broadcast with these values. Set the package explicitly so Android delivers it.",
                    color = GhostTextMuted,
                    fontSize = 14.sp
                )
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                    Text(
                        snippet,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = GhostText,
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onCopy(snippet) }) { Text("Copy", color = GhostPrimary) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = GhostTextMuted) } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewScheduleWindowSheet(onDismiss: () -> Unit, onSave: (GhostScheduleWindow) -> Unit) {
    var startHour by remember { mutableIntStateOf(23) }
    var endHour by remember { mutableIntStateOf(8) }
    var days by remember { mutableStateOf(setOf(1, 2, 3, 4, 5, 6, 7)) }
    val dayChips = listOf(7 to "Sun", 1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat")
    val durationHours = ((endHour - startHour + 24) % 24).let { if (it == 0) 24 else it }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = GhostText
    ) {
        Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).navigationBarsPadding()) {
            Text("New time window", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    onClick = { startHour = (startHour + 1) % 24 },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, GhostBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("From", color = GhostTextMuted, fontSize = 12.sp)
                        Text(formatTime(startHour, 0), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = GhostText)
                    }
                }
                Surface(
                    onClick = { endHour = (endHour + 1) % 24 },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, GhostBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("To", color = GhostTextMuted, fontSize = 12.sp)
                        Text(formatTime(endHour, 0), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = GhostText)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                dayChips.forEach { (value, label) ->
                    val active = value in days
                    Surface(
                        onClick = {
                            days = if (active && days.size > 1) days - value else days + value
                        },
                        shape = RoundedCornerShape(50),
                        color = if (active) GhostPrimary else GhostCardHigh
                    ) {
                        Text(
                            label,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else GhostTextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            val dayOrder = listOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")
            val daySummary = if (days.size == 7) "every day" else "on " + dayOrder.filter { it.first in days }.joinToString(", ") { it.second }
            Text("Ghost Mode will be on for $durationHours h 0 min $daySummary.", color = GhostTextMuted, fontSize = 13.sp)
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = GhostPrimary) }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onSave(
                            GhostScheduleWindow(
                                id = UUID.randomUUID().toString(),
                                label = "Window",
                                startHour = startHour,
                                startMinute = 0,
                                endHour = endHour,
                                endMinute = 0,
                                dayValues = days
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GhostPrimary, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

private fun formatMins(mins: Long): String = when {
    mins < 1L -> "< 1 min"
    mins < 60L -> "$mins min"
    else -> "${mins / 60L}h ${mins % 60L}m"
}

private fun formatTime(hour24: Int, minute: Int): String {
    val suffix = if (hour24 < 12) "am" else "pm"
    val h = when (val mod = hour24 % 12) { 0 -> 12; else -> mod }
    return String.format(Locale.US, "%d:%02d %s", h, minute, suffix)
}

private fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

private fun openExactAlarmSettings(context: Context) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }
}

private fun openBatterySettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}

private fun requestAddGhostTile(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val sbm = context.getSystemService(android.app.StatusBarManager::class.java)
        if (sbm != null) {
            val component = android.content.ComponentName(context, GhostNetworkTileService::class.java)
            sbm.requestAddTileService(
                component,
                "Ghost Mode",
                android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_ghost_lab),
                context.mainExecutor
            ) {}
            return
        }
    }
    Toast.makeText(context, "Pull down Quick Settings, tap Edit, and add Ghost Mode.", Toast.LENGTH_LONG).show()
}

private fun requestPinGhostWidget(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val awm = android.appwidget.AppWidgetManager.getInstance(context)
        if (awm != null && awm.isRequestPinAppWidgetSupported) {
            awm.requestPinAppWidget(
                android.content.ComponentName(context, GhostNetworkWidgetProvider::class.java),
                null,
                null
            )
            return
        }
    }
    Toast.makeText(context, "Long-press home screen → Widgets → OmniShizuku → Ghost Mode.", Toast.LENGTH_LONG).show()
}
