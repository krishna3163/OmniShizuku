package moe.shizuku.manager.labs.signallock

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillRow
import moe.shizuku.manager.ui.compose.bounceScale
import moe.shizuku.manager.ui.compose.slidingPillItem

private val SignalMint = Color(0xFF4EE08A)
private val SignalLavender = Color(0xFFD6CEFF)
private val SignalAmber = Color(0xFFF5B06C)
private val SignalCoral = Color(0xFFFF8F85)

/**
 * SignalLock — OmniShizuku's Material 3 Expressive Android Radio HAL & Modem Lock Lab.
 */
@Composable
fun SignalLockScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember {
        mutableStateOf(
            SignalLockUiState(
                turnOffUnlockedNetworks = SignalLockEngine.readTurnOffUnlocked(context)
            )
        )
    }

    fun refresh() {
        if (state.isRefreshing) return
        state = state.copy(isRefreshing = true)
        scope.launch {
            val next = withContext(Dispatchers.IO) { SignalLockEngine.refreshAll(context, state) }
            state = next
        }
    }

    fun pushLog(entry: SignalLogEntry) {
        state = state.copy(logs = (listOf(entry) + state.logs).take(80))
    }

    LaunchedEffect(Unit) { refresh() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: Back + SIM Selector Pill + Refresh
            SignalLockTopBar(
                state = state,
                onBack = onBack,
                onSelectSim = { idx ->
                    state = state.copy(selectedSimIndex = idx)
                    refresh()
                },
                onRefresh = ::refresh
            )

            // Brand header (shown across tabs, matching clean layout)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.ExtraBold)) {
                            append("signal")
                        }
                        withStyle(SpanStyle(color = SignalMint, fontWeight = FontWeight.ExtraBold)) {
                            append("lock")
                        }
                    },
                    fontSize = 30.sp,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    text = "Android radio HAL (${state.modem.accessLabel})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.isRefreshing) {
                    Spacer(Modifier.height(6.dp))
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            // Tab body
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val listBottomPad = bottomPadding + 92.dp
                when (state.selectedTab) {
                    SignalLockTab.HOME -> SignalHomeTab(
                        state = state,
                        bottomPadding = listBottomPad,
                        onOpenBands = { state = state.copy(selectedTab = SignalLockTab.BANDS) },
                        onOpenCell = { state = state.copy(selectedTab = SignalLockTab.CELL_LOCK) }
                    )
                    SignalLockTab.BANDS -> SignalBandsTab(
                        state = state,
                        bottomPadding = listBottomPad,
                        onSelectMode = { mode ->
                            scope.launch {
                                val (ok, entry) = withContext(Dispatchers.IO) {
                                    SignalLockEngine.applyNetworkMode(state.selectedSimIndex, mode)
                                }
                                if (ok) state = state.copy(activeMode = mode)
                                pushLog(entry)
                            }
                        },
                        onToggleBand = { rat, num ->
                            state = when (rat) {
                                RadioRat.LTE -> state.copy(selectedLteBands = toggleSet(state.selectedLteBands, num))
                                RadioRat.NR -> state.copy(selectedNrBands = toggleSet(state.selectedNrBands, num))
                                RadioRat.WCDMA -> state.copy(selectedWcdmaBands = toggleSet(state.selectedWcdmaBands, num))
                                RadioRat.GSM -> state.copy(selectedGsmBands = toggleSet(state.selectedGsmBands, num))
                            }
                        },
                        onSelectAll = { rat ->
                            state = when (rat) {
                                RadioRat.LTE -> state.copy(selectedLteBands = SignalLockCatalog.LTE_BANDS.map { it.number }.toSet())
                                RadioRat.NR -> state.copy(selectedNrBands = SignalLockCatalog.NR_BANDS.map { it.number }.toSet())
                                RadioRat.WCDMA -> state.copy(selectedWcdmaBands = SignalLockCatalog.WCDMA_BANDS.map { it.number }.toSet())
                                RadioRat.GSM -> state.copy(selectedGsmBands = SignalLockCatalog.GSM_BANDS.map { it.number }.toSet())
                            }
                        },
                        onSelectNone = { rat ->
                            state = when (rat) {
                                RadioRat.LTE -> state.copy(selectedLteBands = emptySet())
                                RadioRat.NR -> state.copy(selectedNrBands = emptySet())
                                RadioRat.WCDMA -> state.copy(selectedWcdmaBands = emptySet())
                                RadioRat.GSM -> state.copy(selectedGsmBands = emptySet())
                            }
                        },
                        onLock = { rat ->
                            val bands = when (rat) {
                                RadioRat.LTE -> state.selectedLteBands
                                RadioRat.NR -> state.selectedNrBands
                                RadioRat.WCDMA -> state.selectedWcdmaBands
                                RadioRat.GSM -> state.selectedGsmBands
                            }
                            if (bands.isEmpty()) {
                                Toast.makeText(context, "Select at least one band first.", Toast.LENGTH_SHORT).show()
                            } else {
                                val entry = SignalLockEngine.saveBandLock(state.selectedSimIndex, rat, bands)
                                state = state.copy(lockedRats = state.lockedRats + rat)
                                pushLog(entry)
                                Toast.makeText(context, "${rat.label} locked (${bands.size} bands)", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onUnlock = { rat ->
                            state = state.copy(lockedRats = state.lockedRats - rat)
                            pushLog(SignalLogEntry("now", "${rat.label} unlocked on SIM ${state.selectedSimIndex + 1}."))
                        }
                    )
                    SignalLockTab.CELL_LOCK -> SignalCellTab(
                        state = state,
                        bottomPadding = listBottomPad,
                        onLockCell = { rat, arfcn, pci ->
                            val entry = SignalLockEngine.saveCellLock(context, state.selectedSimIndex, rat, arfcn, pci)
                            state = state.copy(lockedRat = rat, lockedArfcn = arfcn, lockedPci = pci)
                            pushLog(entry)
                        },
                        onUnlockCell = {
                            val entry = SignalLockEngine.clearCellLock(context, state.selectedSimIndex)
                            state = state.copy(lockedArfcn = null, lockedPci = null)
                            pushLog(entry)
                        },
                        onLockPlmn = { mcc, mnc ->
                            val plmn = "$mcc $mnc"
                            state = state.copy(lockedPlmn = plmn)
                            pushLog(SignalLogEntry("now", "PLMN lock requested for $plmn."))
                        },
                        onUnlockPlmn = {
                            state = state.copy(lockedPlmn = null)
                            pushLog(SignalLogEntry("now", "PLMN selection set back to Automatic."))
                        }
                    )
                    SignalLockTab.TOOLS -> SignalToolsTab(
                        state = state,
                        bottomPadding = listBottomPad,
                        onVolteToggle = { enabled ->
                            scope.launch {
                                val (ok, entry) = withContext(Dispatchers.IO) {
                                    SignalLockEngine.setVolte(state.selectedSimIndex, enabled)
                                }
                                if (ok) state = state.copy(volteEnabled = enabled)
                                pushLog(entry)
                            }
                        },
                        onVowifiToggle = { enabled ->
                            scope.launch {
                                val (ok, entry) = withContext(Dispatchers.IO) {
                                    SignalLockEngine.setVowifi(state.selectedSimIndex, enabled)
                                }
                                if (ok) state = state.copy(vowifiEnabled = enabled)
                                pushLog(entry)
                            }
                        },
                        onRestartRadio = {
                            scope.launch {
                                val entry = withContext(Dispatchers.IO) { SignalLockEngine.restartRadio() }
                                pushLog(entry)
                                refresh()
                            }
                        },
                        onRebootModem = {
                            scope.launch {
                                val entry = withContext(Dispatchers.IO) { SignalLockEngine.rebootModem() }
                                pushLog(entry)
                                refresh()
                            }
                        },
                        onSendAt = { port, cmd ->
                            scope.launch {
                                val entry = withContext(Dispatchers.IO) { SignalLockEngine.sendAtCommand(port, cmd) }
                                pushLog(entry)
                            }
                        },
                        onCopyDiagnostics = {
                            SignalLockEngine.copyDiagnostics(context, state)
                            Toast.makeText(context, "Diagnostics copied", Toast.LENGTH_SHORT).show()
                        },
                        onClearLogs = {
                            state = state.copy(logs = emptyList())
                        }
                    )
                    SignalLockTab.SETTINGS -> SignalSettingsTab(
                        state = state,
                        bottomPadding = listBottomPad,
                        onTurnOffUnlockedChange = { enabled ->
                            SignalLockEngine.setTurnOffUnlocked(context, enabled)
                            state = state.copy(turnOffUnlockedNetworks = enabled)
                        }
                    )
                }
            }
        }

        // Floating pill bottom navigation bar
        FloatingPillBottomBar(
            selectedTab = state.selectedTab,
            onSelect = { state = state.copy(selectedTab = it) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomPadding + 14.dp, start = 16.dp, end = 16.dp)
        )
    }
}

private fun toggleSet(source: Set<Int>, item: Int): Set<Int> =
    if (item in source) source - item else source + item

@Composable
private fun SignalLockTopBar(
    state: SignalLockUiState,
    onBack: () -> Unit,
    onSelectSim: (Int) -> Unit,
    onRefresh: () -> Unit
) {
    var simMenuExpanded by remember { mutableStateOf(false) }
    val activeSim = state.activeSim

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box {
                GlassPillSurface(
                    shape = CircleShape,
                    onClick = { simMenuExpanded = true },
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(SignalLavender),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${(activeSim?.slotIndex ?: 0) + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF1F1638)
                            )
                        }
                        Text(
                            text = activeSim?.carrierName ?: "SIM 1",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            Icons.Outlined.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = simMenuExpanded,
                    onDismissRequest = { simMenuExpanded = false }
                ) {
                    state.sims.ifEmpty { listOf(SimSlotInfo(0, "SIM 1", "", "", true)) }.forEach { sim ->
                        DropdownMenuItem(
                            text = { Text("SIM ${sim.slotIndex + 1} · ${sim.carrierName}") },
                            onClick = {
                                simMenuExpanded = false
                                onSelectSim(sim.slotIndex)
                            }
                        )
                    }
                }
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FloatingPillBottomBar(
    selectedTab: SignalLockTab,
    onSelect: (SignalLockTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = GlassPillDefaults.containerColor(0.86f),
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, GlassPillDefaults.containerBorderBrush())
    ) {
        CompositionLocalProvider(LocalRippleConfiguration provides null) {
            SlidingPillRow(
                selectedIndex = SignalLockTab.entries.indexOf(selectedTab).coerceAtLeast(0),
                modifier = Modifier
                    .background(GlassPillDefaults.glassSheenBrush())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                pillColor = GlassPillDefaults.activePillColor(useSecondary = true, alpha = 0.85f),
                pillBorderColor = GlassPillDefaults.activePillBorderColor(useSecondary = true, alpha = 0.40f),
                showIndicatorDot = false,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { pillState ->
                SignalLockTab.entries.forEachIndexed { index, tab ->
                    val selected = tab == selectedTab
                    val interactionSource = remember { MutableInteractionSource() }
                    val icon: ImageVector = when (tab) {
                        SignalLockTab.HOME -> Icons.Outlined.Home
                        SignalLockTab.BANDS -> Icons.Outlined.Tune
                        SignalLockTab.CELL_LOCK -> Icons.Outlined.CellTower
                        SignalLockTab.TOOLS -> Icons.Outlined.Build
                        SignalLockTab.SETTINGS -> Icons.Outlined.Settings
                    }
                    Box(
                        modifier = Modifier
                            .slidingPillItem(pillState, index)
                            .clip(CircleShape)
                            .bounceScale(interactionSource)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) { onSelect(tab) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (selected) 14.dp else 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tab.label,
                                tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            AnimatedVisibility(
                                visible = selected,
                                enter = fadeIn() + expandHorizontally(),
                                exit = fadeOut() + shrinkHorizontally()
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalHomeTab(
    state: SignalLockUiState,
    bottomPadding: Dp,
    onOpenBands: () -> Unit,
    onOpenCell: () -> Unit
) {
    val serving = state.servingCell
    val activeSim = state.activeSim

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Lock Status Card
        item {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (state.isAnythingPinned) "Pinned" else "Free",
                                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (state.isAnythingPinned) {
                                    buildString {
                                        if (state.lockedRats.isNotEmpty()) append(state.lockedRats.joinToString { it.badge })
                                        if (state.lockedArfcn != null) {
                                            if (isNotEmpty()) append(" · ")
                                            append("ARFCN ${state.lockedArfcn}")
                                        }
                                    }.ifBlank { "Custom radio pin active." }
                                } else "Nothing is pinned.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (state.isAnythingPinned) SignalMint.copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isAnythingPinned) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                contentDescription = null,
                                tint = if (state.isAnythingPinned) SignalMint else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenBands,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(50)
                        ) { Text("Bands") }
                        FilledTonalButton(
                            onClick = onOpenCell,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(50)
                        ) { Text("Cell") }
                    }
                }
            }
        }

        // Connection Telemetry Card
        item { SectionHeader("Connection") }
        item {
            val rsrp = serving?.rsrpDbm ?: -97
            val rsrq = serving?.rsrqDb ?: -13
            val sinr = serving?.sinrDb ?: 1
            val bw = serving?.bandwidthMhz ?: 20
            val signalFraction = ((rsrp + 140) / 70f).coerceIn(0.08f, 1f)

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Text(
                                text = activeSim?.carrierName ?: "SIM 1",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "${serving?.rat?.badge ?: "LTE"}, ${state.cells.count { it.isServing }.coerceAtLeast(1)} carrier",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "$bw MHz",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium)
                            )
                            Text(
                                text = "total bandwidth",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    LinearWavyProgressIndicator(
                        progress = { signalFraction },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        MetricReadout("RSRP", "$rsrp dBm", rsrpColor(rsrp))
                        MetricReadout("RSRQ", "$rsrq dB", SignalMint)
                        MetricReadout("SINR", "$sinr dB", if (sinr >= 10) SignalMint else SignalAmber)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniPill(if (state.volteEnabled) "VoLTE on" else "VoLTE off", state.volteEnabled)
                        MiniPill(if (state.vowifiEnabled) "VoWiFi on" else "VoWiFi off", state.vowifiEnabled)
                    }
                }
            }
        }

        // Carrier Card
        item { SectionHeader("Carrier") }
        item {
            val c = serving ?: CellTowerInfo(RadioRat.LTE, "B1", "2100", 290, 80, 20, -96, isServing = true)
            CellRowCard(cell = c, tagLabel = "Primary", onClick = onOpenCell)
        }

        // Modem Info
        item { SectionHeader("Modem") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SpecRow("Chipset", state.modem.chipset, roundedTop = true)
                SpecStackedRow("Device", state.modem.device)
                SpecRow("Platform", state.modem.platform)
                SpecStackedRow("Baseband", state.modem.baseband, roundedBottom = true)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignalBandsTab(
    state: SignalLockUiState,
    bottomPadding: Dp,
    onSelectMode: (NetworkModePreset) -> Unit,
    onToggleBand: (RadioRat, Int) -> Unit,
    onSelectAll: (RadioRat) -> Unit,
    onSelectNone: (RadioRat) -> Unit,
    onLock: (RadioRat) -> Unit,
    onUnlock: (RadioRat) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SectionHeader("Network mode") }
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                FlowRow(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NetworkModePreset.entries.forEach { preset ->
                        val selected = preset == state.activeMode
                        GlassPillSurface(
                            shape = CircleShape,
                            containerColor = if (selected) SignalLavender.copy(alpha = 0.88f) else GlassPillDefaults.containerColor(0.70f),
                            borderBrush = SolidColor(
                                if (selected) SignalLavender else GlassPillDefaults.containerBorderColor(0.50f)
                            ),
                            tonalElevation = if (selected) 4.dp else 1.dp,
                            onClick = { onSelectMode(preset) }
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = if (selected) Color(0xFF1F1638) else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            BandGroupCard(
                rat = RadioRat.LTE,
                catalog = SignalLockCatalog.LTE_BANDS,
                selected = state.selectedLteBands,
                isLocked = RadioRat.LTE in state.lockedRats,
                onToggle = { onToggleBand(RadioRat.LTE, it) },
                onAll = { onSelectAll(RadioRat.LTE) },
                onNone = { onSelectNone(RadioRat.LTE) },
                onLock = { onLock(RadioRat.LTE) },
                onUnlock = { onUnlock(RadioRat.LTE) }
            )
        }
        item {
            BandGroupCard(
                rat = RadioRat.NR,
                catalog = SignalLockCatalog.NR_BANDS,
                selected = state.selectedNrBands,
                isLocked = RadioRat.NR in state.lockedRats,
                onToggle = { onToggleBand(RadioRat.NR, it) },
                onAll = { onSelectAll(RadioRat.NR) },
                onNone = { onSelectNone(RadioRat.NR) },
                onLock = { onLock(RadioRat.NR) },
                onUnlock = { onUnlock(RadioRat.NR) }
            )
        }
        item {
            BandGroupCard(
                rat = RadioRat.WCDMA,
                catalog = SignalLockCatalog.WCDMA_BANDS,
                selected = state.selectedWcdmaBands,
                isLocked = RadioRat.WCDMA in state.lockedRats,
                onToggle = { onToggleBand(RadioRat.WCDMA, it) },
                onAll = { onSelectAll(RadioRat.WCDMA) },
                onNone = { onSelectNone(RadioRat.WCDMA) },
                onLock = { onLock(RadioRat.WCDMA) },
                onUnlock = { onUnlock(RadioRat.WCDMA) }
            )
        }
        item {
            BandGroupCard(
                rat = RadioRat.GSM,
                catalog = SignalLockCatalog.GSM_BANDS,
                selected = state.selectedGsmBands,
                isLocked = RadioRat.GSM in state.lockedRats,
                onToggle = { onToggleBand(RadioRat.GSM, it) },
                onAll = { onSelectAll(RadioRat.GSM) },
                onNone = { onSelectNone(RadioRat.GSM) },
                onLock = { onLock(RadioRat.GSM) },
                onUnlock = { onUnlock(RadioRat.GSM) }
            )
        }
    }
}

@Composable
private fun BandGroupCard(
    rat: RadioRat,
    catalog: List<BandSpec>,
    selected: Set<Int>,
    isLocked: Boolean,
    onToggle: (Int) -> Unit,
    onAll: () -> Unit,
    onNone: () -> Unit,
    onLock: () -> Unit,
    onUnlock: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(rat.label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                        "${selected.size} of ${catalog.size} selected",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        Icons.Outlined.StarOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isLocked) SignalMint.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                            contentDescription = null,
                            tint = if (isLocked) SignalMint else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 4-column band chip grid
            catalog.chunked(4).forEach { rowBands ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowBands.forEach { band ->
                        val active = band.number in selected
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onToggle(band.number) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) SignalLavender else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = band.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) Color(0xFF1F1638) else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = band.freqLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) Color(0xFF3E3168) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    repeat(4 - rowBands.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onAll) { Text("All") }
                    TextButton(onClick = onNone) { Text("None") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onUnlock, enabled = isLocked) { Text("Unlock") }
                    IconButton(
                        onClick = onLock,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(SignalLavender)
                    ) {
                        Icon(Icons.Outlined.Lock, contentDescription = "Lock", tint = Color(0xFF1F1638))
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalCellTab(
    state: SignalLockUiState,
    bottomPadding: Dp,
    onLockCell: (RadioRat, Int, Int?) -> Unit,
    onUnlockCell: () -> Unit,
    onLockPlmn: (String, String) -> Unit,
    onUnlockPlmn: () -> Unit
) {
    var mcc by remember { mutableStateOf(state.activeSim?.mcc.orEmpty()) }
    var mnc by remember { mutableStateOf(state.activeSim?.mnc.orEmpty()) }
    var targetRat by remember { mutableStateOf(RadioRat.LTE) }
    var arfcnText by remember { mutableStateOf(state.lockedArfcn?.toString().orEmpty()) }
    var pciText by remember { mutableStateOf(state.lockedPci?.toString().orEmpty()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Network (PLMN)
        item { SectionHeader("Network (PLMN)") }
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (state.lockedPlmn != null) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                contentDescription = null,
                                tint = if (state.lockedPlmn != null) SignalMint else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column {
                            Text(
                                text = state.lockedPlmn ?: "Automatic",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Connected to ${state.activeSim?.plmn?.ifBlank { "404 15" }} (${state.activeSim?.carrierName ?: "SIM 1"}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = mcc,
                            onValueChange = { mcc = it.filter(Char::isDigit).take(3) },
                            label = { Text("MCC") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = mnc,
                            onValueChange = { mnc = it.filter(Char::isDigit).take(3) },
                            label = { Text("MNC") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onUnlockPlmn,
                            modifier = Modifier.weight(1f)
                        ) { Text("Automatic") }
                        Button(
                            onClick = { if (mcc.length >= 3 && mnc.isNotEmpty()) onLockPlmn(mcc, mnc) },
                            enabled = mcc.length >= 3 && mnc.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Lock")
                        }
                    }
                }
            }
        }

        // Current Cell Lock
        item { SectionHeader("Current cell lock") }
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (state.lockedArfcn != null) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                contentDescription = null,
                                tint = if (state.lockedArfcn != null) SignalMint else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column {
                            Text(
                                text = if (state.lockedArfcn != null) "${state.lockedRat.label} · ARFCN ${state.lockedArfcn}" else "Not locked",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (state.lockedArfcn != null) {
                                    "PCI ${state.lockedPci ?: "Any"}"
                                } else "The modem picks cells on its own.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (state.lockedArfcn != null) {
                        TextButton(onClick = onUnlockCell) { Text("Clear") }
                    }
                }
            }
        }

        // Lock to form
        item { SectionHeader("Lock to") }
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(4.dp)
                    ) {
                        listOf(RadioRat.LTE, RadioRat.NR).forEach { rat ->
                            val selected = targetRat == rat
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .clickable { targetRat = rat },
                                shape = RoundedCornerShape(50),
                                color = if (selected) SignalLavender else Color.Transparent
                            ) {
                                Text(
                                    text = if (rat == RadioRat.LTE) "LTE" else "5G NR",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) Color(0xFF1F1638) else MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = arfcnText,
                            onValueChange = { arfcnText = it.filter(Char::isDigit).take(7) },
                            label = { Text("EARFCN") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = pciText,
                            onValueChange = { pciText = it.filter(Char::isDigit).take(4) },
                            label = { Text("PCIs") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "Locks the frequency (ARFCN) through the radio HAL. Some stock modems apply the band and ignore the PCI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            val arfcn = arfcnText.toIntOrNull() ?: return@Button
                            onLockCell(targetRat, arfcn, pciText.toIntOrNull())
                        },
                        enabled = arfcnText.toIntOrNull() != null,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalLavender,
                            contentColor = Color(0xFF1F1638)
                        )
                    ) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Lock", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }

        // Visible cells list
        item { SectionHeader("Visible cells (tap one to fill in)") }
        val displayCells = state.cells.ifEmpty {
            listOf(
                CellTowerInfo(RadioRat.LTE, "B1", "2100", 290, 80, 20, -95, isServing = true)
            )
        }
        items(displayCells) { cell ->
            CellRowCard(
                cell = cell,
                tagLabel = if (cell.isServing) "Serving" else null,
                onClick = {
                    targetRat = if (cell.rat == RadioRat.NR) RadioRat.NR else RadioRat.LTE
                    arfcnText = cell.arfcn.toString()
                    pciText = cell.pci.toString()
                }
            )
        }
    }
}

@Composable
private fun SignalToolsTab(
    state: SignalLockUiState,
    bottomPadding: Dp,
    onVolteToggle: (Boolean) -> Unit,
    onVowifiToggle: (Boolean) -> Unit,
    onRestartRadio: () -> Unit,
    onRebootModem: () -> Unit,
    onSendAt: (String, String) -> Unit,
    onCopyDiagnostics: () -> Unit,
    onClearLogs: () -> Unit
) {
    var atPort by remember(state.selectedAtPort) { mutableStateOf(state.selectedAtPort) }
    var atCommand by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SectionHeader("Calling on SIM ${state.selectedSimIndex + 1}") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ToggleRow(
                    title = "VoLTE",
                    subtitle = "Calls go over 4G instead of dropping to 2G or 3G.",
                    checked = state.volteEnabled,
                    onCheckedChange = onVolteToggle,
                    roundedTop = true
                )
                ToggleRow(
                    title = "VoWiFi",
                    subtitle = "Calls go over Wi-Fi when the mobile signal is weak.",
                    checked = state.vowifiEnabled,
                    onCheckedChange = onVowifiToggle,
                    roundedBottom = true
                )
            }
        }

        item { SectionHeader("Radio") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ActionRow(
                    icon = Icons.Outlined.RestartAlt,
                    title = "Restart radio",
                    subtitle = "Turns airplane mode on and off again.",
                    onClick = onRestartRadio,
                    roundedTop = true
                )
                ActionRow(
                    icon = Icons.Outlined.WarningAmber,
                    title = "Reboot modem",
                    subtitle = "Requires root access on most devices.",
                    onClick = onRebootModem,
                    roundedBottom = true
                )
            }
        }

        item { SectionHeader("AT console") }
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = atPort,
                        onValueChange = { atPort = it },
                        label = { Text("AT port") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.atPorts.isNotEmpty()) {
                        Text(
                            text = "Found ${state.atPorts.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = atCommand,
                        onValueChange = { atCommand = it },
                        label = { Text("Command") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    if (atCommand.isNotBlank()) {
                                        onSendAt(atPort, atCommand)
                                        atCommand = ""
                                    }
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SignalLockCatalog.AT_QUICK_COMMANDS.forEach { cmd ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { atCommand = cmd }
                            ) {
                                Text(
                                    text = cmd,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item { SectionHeader("Device") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ActionRow(
                    icon = Icons.Outlined.ContentCopy,
                    title = "Copy diagnostics",
                    subtitle = "Device details, passthrough check and log",
                    onClick = onCopyDiagnostics,
                    roundedTop = true
                )
                SpecRow("Access", state.modem.accessLabel)
                SpecStackedRow("Modem command passthrough", state.modem.passthroughStatus)
                SpecRow("Services checked", "${state.modem.servicesChecked}")
                SpecRow("Modem", state.modem.chipset)
                SpecRow("SoC", state.modem.soc)
                SpecRow("Platform", state.modem.platform)
                SpecRow("RIL", state.modem.ril)
                SpecStackedRow("Baseband", state.modem.baseband)
                SpecRow("Android SDK", "${state.modem.androidSdk}")
                SpecRow("QMI over QRTR", if (state.modem.qmiAvailable) "Yes" else "No")
                SpecRow("HAL channel-lock API", if (state.modem.halChannelLockPresent) "Present" else "Missing", roundedBottom = true)
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader("Log")
                TextButton(onClick = onClearLogs) { Text("Clear") }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.logs.isEmpty()) {
                        Text(
                            text = "No log entries yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.logs.take(25).forEach { entry ->
                            Text(
                                text = "${entry.timestamp}  ${entry.message}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp
                                ),
                                color = if (entry.isError) SignalCoral else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalSettingsTab(
    state: SignalLockUiState,
    bottomPadding: Dp,
    onTurnOffUnlockedChange: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SectionHeader("Backend") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SpecStackedRow("Qualcomm QMI", "Needs root", roundedTop = true)
                Surface(
                    shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp, topStart = 4.dp, topEnd = 4.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Android radio HAL", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                            Text("Detected for this device", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Outlined.Check, contentDescription = null, tint = SignalMint)
                    }
                }
            }
        }

        item { SectionHeader("Band locks") }
        item {
            ToggleRow(
                title = "Turn off networks without a lock",
                subtitle = "Locking bands turns off every network without a band lock of its own. Unlocking turns them back on.",
                checked = state.turnOffUnlockedNetworks,
                onCheckedChange = onTurnOffUnlockedChange,
                roundedTop = true,
                roundedBottom = true
            )
        }

        item { SectionHeader("Appearance") }
        item {
            SpecStackedRow(
                "Inherits OmniShizuku Theme",
                "Uses your active Material 3, Dynamic Color, and OLED Black settings.",
                roundedTop = true,
                roundedBottom = true
            )
        }

        item { SectionHeader("About") }
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = SignalMint)
                    }
                    Column {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append("signal") }
                                withStyle(SpanStyle(color = SignalMint, fontWeight = FontWeight.ExtraBold)) { append("lock") }
                            },
                            fontSize = 20.sp
                        )
                        Text(
                            text = "OmniShizuku Radio HAL Lab",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 2.dp)
    )
}

@Composable
private fun MetricReadout(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color)
    }
}

@Composable
private fun MiniPill(text: String, active: Boolean) {
    GlassPillSurface(
        shape = CircleShape,
        containerColor = if (active) SignalMint.copy(alpha = 0.18f) else GlassPillDefaults.containerColor(0.72f),
        borderBrush = SolidColor(
            if (active) SignalMint.copy(alpha = 0.45f) else GlassPillDefaults.containerBorderColor(0.45f)
        ),
        tonalElevation = 1.dp
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = if (active) SignalMint else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CellRowCard(
    cell: CellTowerInfo,
    tagLabel: String?,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(SignalLavender),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = cell.rat.badge,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color(0xFF1F1638)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${cell.bandLabel} ${cell.freqMhz}".trim(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    if (tagLabel != null) {
                        GlassPillSurface(
                            shape = CircleShape,
                            containerColor = GlassPillDefaults.containerColor(0.72f),
                            tonalElevation = 1.dp
                        ) {
                            Text(
                                text = tagLabel,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "EARFCN ${cell.arfcn} · PCI ${cell.pci} · ${cell.bandwidthMhz} MHz",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            GlassPillSurface(
                shape = CircleShape,
                containerColor = rsrpColor(cell.rsrpDbm).copy(alpha = 0.18f),
                borderBrush = SolidColor(rsrpColor(cell.rsrpDbm).copy(alpha = 0.40f)),
                tonalElevation = 1.dp
            ) {
                Text(
                    text = "${cell.rsrpDbm} dBm",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = rsrpColor(cell.rsrpDbm),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

private fun rsrpColor(rsrpDbm: Int): Color = when {
    rsrpDbm >= -90 -> SignalMint
    rsrpDbm >= -102 -> SignalAmber
    else -> SignalCoral
}

@Composable
private fun SpecRow(
    label: String,
    value: String,
    roundedTop: Boolean = false,
    roundedBottom: Boolean = false
) {
    val shape = RoundedCornerShape(
        topStart = if (roundedTop) 20.dp else 4.dp,
        topEnd = if (roundedTop) 20.dp else 4.dp,
        bottomStart = if (roundedBottom) 20.dp else 4.dp,
        bottomEnd = if (roundedBottom) 20.dp else 4.dp
    )
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SpecStackedRow(
    label: String,
    value: String,
    roundedTop: Boolean = false,
    roundedBottom: Boolean = false
) {
    val shape = RoundedCornerShape(
        topStart = if (roundedTop) 20.dp else 4.dp,
        topEnd = if (roundedTop) 20.dp else 4.dp,
        bottomStart = if (roundedBottom) 20.dp else 4.dp,
        bottomEnd = if (roundedBottom) 20.dp else 4.dp
    )
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    roundedTop: Boolean = false,
    roundedBottom: Boolean = false
) {
    val shape = RoundedCornerShape(
        topStart = if (roundedTop) 20.dp else 4.dp,
        topEnd = if (roundedTop) 20.dp else 4.dp,
        bottomStart = if (roundedBottom) 20.dp else 4.dp,
        bottomEnd = if (roundedBottom) 20.dp else 4.dp
    )
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    roundedTop: Boolean = false,
    roundedBottom: Boolean = false
) {
    val shape = RoundedCornerShape(
        topStart = if (roundedTop) 20.dp else 4.dp,
        topEnd = if (roundedTop) 20.dp else 4.dp,
        bottomStart = if (roundedBottom) 20.dp else 4.dp,
        bottomEnd = if (roundedBottom) 20.dp else 4.dp
    )
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
