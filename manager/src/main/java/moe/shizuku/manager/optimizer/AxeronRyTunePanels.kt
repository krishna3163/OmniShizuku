package moe.shizuku.manager.optimizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.theme.OmniShapes

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AxeronRyTuneSuiteCard(
    onFeedback: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var boosting by remember { mutableStateOf(false) }
    var showWakelocks by remember { mutableStateOf(false) }
    var showBattery by remember { mutableStateOf(false) }
    var showDeepTweaks by remember { mutableStateOf(false) }
    var showAppOps by remember { mutableStateOf(false) }

    Card(
        shape = OmniShapes.Card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Advanced Tuning Suite",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Deep gaming tweaks, wakelock spotter, battery health & AppOps",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    enabled = !boosting,
                    onClick = {
                        scope.launch {
                            boosting = true
                            val res = AxeronRyTuneEngine.runQuickBoost()
                            boosting = false
                            onFeedback(res.message)
                        }
                    }
                ) {
                    Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (boosting) "Boosting" else "Boost", maxLines = 1)
                }
            }

            if (boosting) {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SuiteActionTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Tune,
                    title = "Deep Tweaks",
                    subtitle = "Game driver, Vulkan, phantom",
                    onClick = { showDeepTweaks = true }
                )
                SuiteActionTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.WarningAmber,
                    title = "Wakelocks",
                    subtitle = "Spot & stop battery drains",
                    onClick = { showWakelocks = true }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SuiteActionTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.HealthAndSafety,
                    title = "Battery Health",
                    subtitle = "Cycles, capacity & current",
                    onClick = { showBattery = true }
                )
                SuiteActionTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Security,
                    title = "AppOps Control",
                    subtitle = "Background & lock limits",
                    onClick = { showAppOps = true }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    enabled = !boosting,
                    onClick = {
                        scope.launch {
                            boosting = true
                            val res = AxeronRyTuneEngine.flushLogBuffers()
                            boosting = false
                            onFeedback(res.message)
                        }
                    }
                ) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Flush Logs", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    enabled = !boosting,
                    onClick = {
                        scope.launch {
                            boosting = true
                            val res = AxeronRyTuneEngine.runFullMaintenance()
                            boosting = false
                            onFeedback(res.message)
                        }
                    }
                ) {
                    Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Full Clean", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    if (showDeepTweaks) {
        DeepGamingTweaksSheet(
            onDismiss = { showDeepTweaks = false },
            onFeedback = onFeedback
        )
    }
    if (showWakelocks) {
        WakelockSpotterSheet(
            onDismiss = { showWakelocks = false },
            onFeedback = onFeedback
        )
    }
    if (showBattery) {
        BatteryHealthSheet(onDismiss = { showBattery = false })
    }
    if (showAppOps) {
        AppOpsQuickSheet(
            onDismiss = { showAppOps = false },
            onFeedback = onFeedback
        )
    }
}

@Composable
private fun SuiteActionTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(6.dp)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeepGamingTweaksSheet(
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var state by remember { mutableStateOf(AxeronDeepTweaksState()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        state = AxeronRyTuneEngine.readDeepTweaksState()
        loading = false
    }

    fun applyToggle(action: suspend () -> AxeronCommandOutcome) {
        scope.launch {
            loading = true
            val res = action()
            onFeedback(res.message)
            state = AxeronRyTuneEngine.readDeepTweaksState()
            loading = false
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Deep Gaming & System Tweaks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = {
                    scope.launch {
                        loading = true
                        state = AxeronRyTuneEngine.readDeepTweaksState()
                        loading = false
                    }
                }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                }
            }

            if (loading) {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    TweakToggleRow(
                        title = "Force Game Driver",
                        description = "Enable game_driver_all_apps for compatible titles",
                        checked = state.gameDriverForced,
                        enabled = !loading
                    ) { applyToggle { AxeronRyTuneEngine.setGameDriverForced(it) } }
                }
                item {
                    TweakToggleRow(
                        title = "Vulkan HWUI Renderer",
                        description = "Switch UI rendering pipeline to Skia Vulkan",
                        checked = state.vulkanRendererEnabled,
                        enabled = !loading
                    ) { applyToggle { AxeronRyTuneEngine.setVulkanRenderer(it) } }
                }
                item {
                    TweakToggleRow(
                        title = "Bypass Phantom Process Killer",
                        description = "Prevents Android 12+ from killing background processes",
                        checked = state.phantomBypassed,
                        enabled = !loading
                    ) { applyToggle { AxeronRyTuneEngine.bypassPhantomProcessKiller(it) } }
                }
                item {
                    TweakToggleRow(
                        title = "Suppress Telemetry & Error Logging",
                        description = "Reduces dropbox & activity start logging overhead",
                        checked = state.loggingSuppressed,
                        enabled = !loading
                    ) { applyToggle { AxeronRyTuneEngine.setLoggingSuppressed(it) } }
                }
                item {
                    TweakToggleRow(
                        title = "Disable HW Overlays",
                        description = "Force GPU compositing via SurfaceFlinger",
                        checked = state.hwOverlaysDisabled,
                        enabled = !loading
                    ) { applyToggle { AxeronRyTuneEngine.setHwOverlaysDisabled(it) } }
                }
                item {
                    TweakToggleRow(
                        title = "Process Compaction",
                        description = "Compress cached app pages in background RAM",
                        checked = state.processCompactionEnabled,
                        enabled = !loading
                    ) { applyToggle { AxeronRyTuneEngine.setProcessCompaction(it) } }
                }
                item {
                    TweakToggleRow(
                        title = "Userspace Reaper",
                        description = "Reclaim unresponsive background processes quickly",
                        checked = state.userspaceReaperEnabled,
                        enabled = !loading
                    ) { applyToggle { AxeronRyTuneEngine.setUserspaceReaper(it) } }
                }
                item {
                    TweakToggleRow(
                        title = "Disable GPU Profiling",
                        description = "Turn off HWUI profiling overhead during gameplay",
                        checked = state.gpuProfilingDisabled,
                        enabled = !loading
                    ) { applyToggle { AxeronRyTuneEngine.setGpuProfilingDisabled(it) } }
                }
                item {
                    TweakToggleRow(
                        title = "Predictive Back Animation",
                        description = "Enable smooth system predictive back gesture preview",
                        checked = state.predictiveBackEnabled,
                        enabled = !loading
                    ) { applyToggle { AxeronRyTuneEngine.setPredictiveBack(it) } }
                }
                item {
                    TweakToggleRow(
                        title = "Stay Awake While Charging",
                        description = "Keep screen on when connected to AC/USB power",
                        checked = state.stayAwakeCharging,
                        enabled = !loading
                    ) { applyToggle { AxeronRyTuneEngine.setStayAwakeCharging(it) } }
                }
                item {
                    TweakToggleRow(
                        title = "Sticky Battery Saver",
                        description = "Keep battery saver active across screen cycles",
                        checked = state.stickyBatterySaver,
                        enabled = !loading
                    ) { applyToggle { AxeronRyTuneEngine.setStickyBatterySaver(it) } }
                }
            }

            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                enabled = !loading,
                onClick = { applyToggle { AxeronRyTuneEngine.restoreDeepDefaults() } }
            ) {
                Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Restore Deep Tweaks Defaults")
            }
        }
    }
}

@Composable
private fun TweakToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WakelockSpotterSheet(
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var scanning by remember { mutableStateOf(true) }
    var report by remember { mutableStateOf<AxeronWakelockReport?>(null) }

    fun scan() {
        scope.launch {
            scanning = true
            report = AxeronRyTuneEngine.scanWakelocks(context)
            scanning = false
        }
    }

    LaunchedEffect(Unit) { scan() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Wakelock & Drain Spotter", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FilledTonalButton(enabled = !scanning, onClick = ::scan) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan")
                }
            }

            if (scanning) {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            report?.let { rep ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatChip(Modifier.weight(1f), "Active Locks", rep.activeLocksCount.toString())
                    StatChip(Modifier.weight(1f), "Wakeups", rep.totalWakeupsCount.toString())
                    StatChip(
                        Modifier.weight(1f),
                        "Deep Sleep",
                        if (rep.isDeepSleepBlocked) "Blocked" else "OK"
                    )
                }

                if (rep.items.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No active wakelocks or heavy wakeup alarms detected right now.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(rep.items, key = { it.packageName }) { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(item.appLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(item.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = when (item.severity) {
                                                AxeronDrainSeverity.CRITICAL -> MaterialTheme.colorScheme.errorContainer
                                                AxeronDrainSeverity.HIGH -> MaterialTheme.colorScheme.tertiaryContainer
                                                else -> MaterialTheme.colorScheme.secondaryContainer
                                            }
                                        ) {
                                            Text(
                                                text = if (item.hasStuckWakelock) "STUCK" else item.severity.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${item.activeWakelocks.size} lock(s) • ${item.totalWakeups} wakeups",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val res = AxeronRyTuneEngine.forceStopPackage(item.packageName)
                                                    onFeedback(res.message)
                                                    scan()
                                                }
                                            }
                                        ) { Text("Stop", style = MaterialTheme.typography.labelSmall) }
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val res = AxeronRyTuneEngine.setWakelockPermission(item.packageName, allow = false)
                                                    onFeedback(res.message)
                                                }
                                            }
                                        ) { Text("Block Lock", style = MaterialTheme.typography.labelSmall) }
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val res = AxeronRyTuneEngine.restrictAppBackground(item.packageName, restrict = true)
                                                    onFeedback(res.message)
                                                }
                                            }
                                        ) { Text("Restrict BG", style = MaterialTheme.typography.labelSmall) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BatteryHealthSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var loading by remember { mutableStateOf(true) }
    var info by remember { mutableStateOf<AxeronBatteryHealth?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            info = AxeronRyTuneEngine.readBatteryHealth(context)
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Hardware Battery Health", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = ::refresh) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                }
            }

            if (loading) {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            info?.let { b ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatChip(Modifier.weight(1f), "Level", if (b.levelPercent >= 0) "${b.levelPercent}%" else "—")
                    StatChip(Modifier.weight(1f), "Health", b.healthPercent?.let { "$it%" } ?: b.healthLabel)
                    StatChip(Modifier.weight(1f), "Cycles", b.cycleCount?.toString() ?: "N/A")
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricLine("Status", b.statusLabel)
                        MetricLine("Temperature", "${b.temperatureC} °C")
                        MetricLine("Voltage", "${b.voltageMv} mV")
                        MetricLine("Live Current", "${b.currentMa} mA")
                        MetricLine("Technology", b.technology)
                        b.designCapacityMah?.let { MetricLine("Design Capacity", "$it mAh") }
                        b.fullCapacityMah?.let { MetricLine("Full Charge Capacity", "$it mAh") }
                        b.chargeCounterMah?.let { MetricLine("Charge Counter", "$it mAh") }
                        b.wearPercent?.let { MetricLine("Estimated Wear", "$it%") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppOpsQuickSheet(
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var packageName by remember { mutableStateOf("") }
    var selectedAppName by remember { mutableStateOf("") }
    var installedApps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var ops by remember { mutableStateOf<List<AxeronAppOpEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                pm.getInstalledApplications(0)
                    .map { app -> app.packageName to (pm.getApplicationLabel(app).toString().ifBlank { app.packageName }) }
                    .sortedBy { it.second.lowercase() }
            }.getOrDefault(emptyList())
        }
    }

    val matchingApps = remember(query, installedApps, packageName) {
        val q = query.trim().lowercase()
        if (q.isEmpty() || q == packageName.lowercase()) {
            emptyList()
        } else {
            installedApps.filter { (pkg, label) ->
                label.lowercase().contains(q) || pkg.lowercase().contains(q)
            }.take(6)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("AppOps Quick Control", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        packageName = it.trim()
                        selectedAppName = installedApps.firstOrNull { (pkg, _) -> pkg == it.trim() }?.second ?: ""
                    },
                    label = { Text("App name or package") },
                    placeholder = { Text("WhatsApp or com.whatsapp") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = packageName.isNotBlank() && !loading,
                    onClick = {
                        scope.launch {
                            loading = true
                            ops = AxeronRyTuneEngine.getAppOps(packageName)
                            loading = false
                        }
                    }
                ) {
                    Text("Load")
                }
            }
            if (matchingApps.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(matchingApps, key = { it.first }) { (pkg, label) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    packageName = pkg
                                    selectedAppName = label
                                    query = pkg
                                    scope.launch {
                                        loading = true
                                        ops = AxeronRyTuneEngine.getAppOps(pkg)
                                        loading = false
                                    }
                                }
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(pkg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            } else if (selectedAppName.isNotBlank() && packageName.isNotBlank()) {
                Text(
                    "$selectedAppName / $packageName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (loading) {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (ops.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ops, key = { it.opCode }) { entry ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(entry.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(entry.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(AxeronAppOpMode.ALLOW, AxeronAppOpMode.IGNORE, AxeronAppOpMode.DEFAULT).forEach { mode ->
                                        FilterChip(
                                            selected = entry.currentMode == mode,
                                            onClick = {
                                                scope.launch {
                                                    loading = true
                                                    val res = AxeronRyTuneEngine.setAppOp(packageName, entry.opCode, mode)
                                                    onFeedback(res.message)
                                                    ops = AxeronRyTuneEngine.getAppOps(packageName)
                                                    loading = false
                                                }
                                            },
                                            label = { Text(mode.label, maxLines = 1) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !loading,
                    onClick = {
                        scope.launch {
                            loading = true
                            val res = AxeronRyTuneEngine.resetAppOps(packageName)
                            onFeedback(res.message)
                            ops = AxeronRyTuneEngine.getAppOps(packageName)
                            loading = false
                        }
                    }
                ) {
                    Text("Reset All AppOps for Package")
                }
            }
        }
    }
}

@Composable
private fun StatChip(modifier: Modifier = Modifier, label: String, value: String) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun MetricLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
}
