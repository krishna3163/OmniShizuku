package moe.shizuku.manager.labs.enforcedoze

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Power
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.component.SparklineCanvas
import moe.shizuku.manager.ui.component.appendHistorySample
import moe.shizuku.manager.ui.theme.OmniDesignTokens
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityBanner
import moe.shizuku.manager.labs.common.LabConfirmationDialog
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationHistoryDialog
import moe.shizuku.manager.labs.common.LabOperationHistoryStore
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.manage.InstalledPackages
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.ui.theme.OmniTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnforceDozeScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember { mutableStateOf(EnforceDozeManager.loadConfig(context)) }
    var capability by remember { mutableStateOf<LabCapability?>(null) }
    var battery by remember { mutableStateOf(EnforceDozeManager.readBatterySnapshot(context)) }
    var dozeStatus by remember { mutableStateOf<DozeSystemStatus?>(null) }
    var sensors by remember { mutableStateOf<List<MotionSensorInfo>>(emptyList()) }
    var installedApps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showHistory by remember { mutableStateOf(false) }
    var showSensorWarning by remember { mutableStateOf(false) }
    val dozeBatteryHistory = remember { androidx.compose.runtime.mutableStateListOf<Float>() }
    val dozeTempHistory = remember { androidx.compose.runtime.mutableStateListOf<Float>() }

    LaunchedEffect(selectedTab) {
        if (selectedTab != 0) return@LaunchedEffect
        while (isActive) {
            val snap = withContext(Dispatchers.IO) { EnforceDozeManager.readBatterySnapshot(context) }
            battery = snap
            if (snap.levelPercent >= 0) appendHistorySample(dozeBatteryHistory, snap.levelPercent.toFloat())
            snap.temperatureCelsius?.let { appendHistorySample(dozeTempHistory, it) }
            delay(3_000L)
        }
    }

    val historyEntries by LabOperationHistoryStore.entries.collectAsStateWithLifecycle()
    val dozeHistory = remember(historyEntries) { historyEntries.filter { it.toolId == LabToolId.ENFORCE_DOZE } }

    fun refresh() {
        scope.launch {
            loading = true
            LabOperationHistoryStore.ensureLoaded(context)
            config = EnforceDozeManager.loadConfig(context)
            capability = EnforceDozeManager.checkCapability(context)
            battery = EnforceDozeManager.readBatterySnapshot(context)
            dozeStatus = EnforceDozeManager.readDozeSystemStatus()
            sensors = EnforceDozeManager.listMotionSensors(context)
            installedApps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                InstalledPackages.all(context, PackageManager.GET_META_DATA)
                    .filter { (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM == 0 }
                    .map { info ->
                        val label = info.applicationInfo?.loadLabel(pm)?.toString() ?: info.packageName
                        info.packageName to label
                    }
                    .sortedBy { it.second.lowercase() }
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    if (showHistory) {
        LabOperationHistoryDialog(
            title = "EnforceDoze Activity Log",
            entries = dozeHistory,
            onClear = { LabOperationHistoryStore.clear(context, LabToolId.ENFORCE_DOZE) },
            onDismiss = { showHistory = false }
        )
    }

    if (showSensorWarning) {
        LabConfirmationDialog(
            title = "Restrict Motion Sensors in Doze?",
            message = "Restricting motion sensors during Doze prevents wake-on-motion, step counting, and auto-rotate until the screen turns back on. Sensors are automatically restored on screen-on or service stop.",
            confirmLabel = "Enable Sensor Restriction",
            isDestructive = true,
            onConfirm = {
                showSensorWarning = false
                config = EnforceDozeManager.updateConfig(context) { it.copy(disableMotionSensorsInDoze = true) }
            },
            onDismiss = { showSensorWarning = false }
        )
    }

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Enforce Doze",
                        color = ToolboxPalette.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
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
                    IconButton(onClick = { showHistory = true }) {
                        Icon(Icons.Outlined.History, contentDescription = "Activity Log")
                    }
                    IconButton(onClick = { refresh() }, enabled = !loading) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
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
                .padding(horizontal = 16.dp)
                .padding(bottom = bottomPadding)
        ) {
            capability?.let { cap ->
                LabCapabilityBanner(
                    capability = cap,
                    actionLabel = "Grant Shizuku",
                    onAction = { LabOperationEngine.requestShizukuPermissionIfNeeded() }
                )
                Spacer(Modifier.height(8.dp))
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = ToolboxPalette.CardSurface
            ) {
                ToolboxSegmentedRow(
                    options = listOf("Dashboard", "Whitelist", "Sensors", "Advanced"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    modifier = Modifier.padding(4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))

            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                when (selectedTab) {
                    0 -> DozeDashboardTab(
                        config = config,
                        battery = battery,
                        status = dozeStatus,
                        levelHistory = dozeBatteryHistory,
                        tempHistory = dozeTempHistory,
                        onToggleEnabled = { enabled ->
                            config = EnforceDozeManager.updateConfig(context) { it.copy(enabled = enabled) }
                            EnforceDozeService.sync(context, enabled)
                        },
                        onForceIdle = {
                            scope.launch {
                                val res = EnforceDozeManager.forceIdleNow(context)
                                Toast.makeText(context, dozeMsg(res), Toast.LENGTH_SHORT).show()
                                refresh()
                            }
                        },
                        onUnforceIdle = {
                            scope.launch {
                                val res = EnforceDozeManager.unforceIdleSafely(context)
                                Toast.makeText(context, dozeMsg(res), Toast.LENGTH_SHORT).show()
                                refresh()
                            }
                        }
                    )
                    1 -> DozeWhitelistTab(
                        apps = installedApps,
                        whitelisted = dozeStatus?.whitelistedPackages.orEmpty(),
                        onAdd = { pkg ->
                            scope.launch {
                                val res = EnforceDozeManager.addToWhitelist(context, pkg)
                                Toast.makeText(context, dozeMsg(res), Toast.LENGTH_SHORT).show()
                                refresh()
                            }
                        },
                        onRemove = { pkg ->
                            scope.launch {
                                val res = EnforceDozeManager.removeFromWhitelist(context, pkg)
                                Toast.makeText(context, dozeMsg(res), Toast.LENGTH_SHORT).show()
                                refresh()
                            }
                        },
                        onRestoreOriginal = {
                            scope.launch {
                                val res = EnforceDozeManager.restoreOriginalWhitelist(context)
                                Toast.makeText(context, dozeMsg(res), Toast.LENGTH_SHORT).show()
                                refresh()
                            }
                        }
                    )
                    2 -> DozeSensorsAndNetworkTab(
                        config = config,
                        sensors = sensors,
                        onToggleSensors = { enable ->
                            if (enable) {
                                showSensorWarning = true
                            } else {
                                config = EnforceDozeManager.updateConfig(context) { it.copy(disableMotionSensorsInDoze = false) }
                                scope.launch { EnforceDozeManager.setMotionSensorsEnabled(context, true) }
                            }
                        },
                        onToggleWifi = { enable ->
                            config = EnforceDozeManager.updateConfig(context) { it.copy(disableWifiInDoze = enable) }
                        },
                        onToggleMobileData = { enable ->
                            config = EnforceDozeManager.updateConfig(context) { it.copy(disableMobileDataInDozeRootOnly = enable) }
                        }
                    )
                    3 -> DozeAdvancedTab(
                        config = config,
                        onUpdate = { next ->
                            config = EnforceDozeManager.updateConfig(context) { next }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DozeDashboardTab(
    config: EnforceDozeConfig,
    battery: BatterySnapshot,
    status: DozeSystemStatus?,
    levelHistory: List<Float>,
    tempHistory: List<Float>,
    onToggleEnabled: (Boolean) -> Unit,
    onForceIdle: () -> Unit,
    onUnforceIdle: () -> Unit
) {
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ToolboxPalette.CardSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HexSocketBadge(
                    icon = Icons.Outlined.Shield,
                    size = 46.dp,
                    containerColor = if (config.enabled) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                    contentColor = ToolboxPalette.TextPrimary
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("EnforceDoze Service", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (config.enabled) OmniDesignTokens.colors.success else MaterialTheme.colorScheme.error)
                        )
                        Text(
                            if (config.enabled) "Active · ${config.screenOffDelaySeconds}s screen-off delay" else "Disabled",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(checked = config.enabled, onCheckedChange = onToggleEnabled, colors = SwitchDefaults.colors(
                        checkedThumbColor = ToolboxPalette.TextPrimary,
                        checkedTrackColor = ToolboxPalette.SwitchOrange,
                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                        uncheckedTrackColor = ToolboxPalette.SwitchOff
                    ))
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ToolboxPalette.CardSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Live Battery & Doze Telemetry", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = OmniDesignTokens.colors.success.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, OmniDesignTokens.colors.success.copy(alpha = 0.25f))
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Battery", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    if (battery.levelPercent >= 0) "${battery.levelPercent}%" else "—",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = OmniDesignTokens.colors.success
                                )
                            }
                            if (levelHistory.size >= 2) {
                                SparklineCanvas(
                                    samples = levelHistory,
                                    lineColor = OmniDesignTokens.colors.success,
                                    maxScale = 100f,
                                    autoScale = true,
                                    minSpan = 2f,
                                    modifier = Modifier.fillMaxWidth().height(20.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(OmniDesignTokens.colors.success.copy(alpha = 0.2f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((battery.levelPercent.coerceIn(0, 100) / 100f))
                                            .height(8.dp)
                                            .clip(CircleShape)
                                            .background(OmniDesignTokens.colors.success)
                                    )
                                }
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = OmniDesignTokens.colors.warning.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, OmniDesignTokens.colors.warning.copy(alpha = 0.25f))
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Thermal", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    battery.temperatureCelsius?.let { "%.1f °C".format(it) } ?: "—",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = OmniDesignTokens.colors.warning
                                )
                            }
                            if (tempHistory.size >= 2) {
                                SparklineCanvas(
                                    samples = tempHistory,
                                    lineColor = OmniDesignTokens.colors.warning,
                                    maxScale = 70f,
                                    autoScale = true,
                                    minSpan = 0.4f,
                                    modifier = Modifier.fillMaxWidth().height(20.dp)
                                )
                            } else {
                                val tempRatio = ((battery.temperatureCelsius ?: 25f) / 60f).coerceIn(0.1f, 1f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(OmniDesignTokens.colors.warning.copy(alpha = 0.2f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(tempRatio)
                                            .height(8.dp)
                                            .clip(CircleShape)
                                            .background(OmniDesignTokens.colors.warning)
                                    )
                                }
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Power, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                    Text("Source: ${battery.chargeSource} · Battery Saver: ${if (battery.isBatterySaverOn) "On" else "Off"}", style = MaterialTheme.typography.bodySmall)
                }
                val deep = status?.deepState ?: if (battery.isDeviceIdleMode) "IDLE" else "ACTIVE"
                val light = status?.lightState ?: if (battery.isLightDeviceIdleMode) "IDLE" else "ACTIVE"
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                    Text("Deep Doze:", style = MaterialTheme.typography.bodySmall)
                    Surface(shape = RoundedCornerShape(999.dp), color = Color(0xFF166534)) {
                        Text(deep, style = MaterialTheme.typography.labelSmall, color = Color(0xFFDCFCE7), modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                    }
                    Text("· Light Doze:", style = MaterialTheme.typography.bodySmall)
                    Surface(shape = RoundedCornerShape(999.dp), color = Color(0xFF78350F)) {
                        Text(light, style = MaterialTheme.typography.labelSmall, color = Color(0xFFFEF3C7), modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                    }
                }
                status?.nextMaintenanceWindow?.let { Text("Next maintenance window: $it", style = MaterialTheme.typography.bodySmall) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                    Text("Whitelisted apps: ${status?.whitelistedPackages?.size ?: 0}", style = MaterialTheme.typography.bodySmall)
                }
                config.lastActivationTimestampMs?.let {
                    Text("Last forced activation: ${fmt.format(Date(it))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onForceIdle,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ToolboxPalette.SwitchOrange,
                    contentColor = ToolboxPalette.TextPrimary
                ),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Force Idle Now")
            }
            OutlinedButton(
                onClick = onUnforceIdle,
                shape = CircleShape,
                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Exit Idle Safely")
            }
        }
        Spacer(Modifier.height(4.dp))
        HowItWorksCard(
            text = "Enforce Doze triggers Android's Deep Doze idle state right after screen-off (via dumpsys deviceidle force-idle) using Shizuku, cutting background wakeups and standby drain."
        )
        ToolboxTipRow(
            text = "Keep messaging and alarm apps in the Whitelist tab so delayed notifications don't interrupt important alerts."
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun DozeWhitelistTab(
    apps: List<Pair<String, String>>,
    whitelisted: Set<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    onRestoreOriginal: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(apps, query) {
        apps.filter { (pkg, name) ->
            query.isBlank() || name.contains(query, ignoreCase = true) || pkg.contains(query, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${whitelisted.size} whitelisted", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            OutlinedButton(onClick = onRestoreOriginal) { Text("Restore Original") }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search apps to whitelist/unwhitelist", color = ToolboxPalette.TextMuted) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = ToolboxPalette.TextSecondary) },
            singleLine = true,
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = ToolboxPalette.CardSurface,
                unfocusedContainerColor = ToolboxPalette.CardSurface,
                focusedBorderColor = ToolboxPalette.ActivePillBg,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = ToolboxPalette.TextPrimary,
                unfocusedTextColor = ToolboxPalette.TextPrimary,
                cursorColor = ToolboxPalette.ActivePillBg
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filtered, key = { it.first }) { (pkg, name) ->
                val isWhitelisted = pkg in whitelisted
                val isRecommended = pkg in EnforceDozeManager.RECOMMENDED_EXCLUSIONS
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (isWhitelisted) onRemove(pkg) else onAdd(pkg) }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isWhitelisted,
                            onCheckedChange = { if (it) onAdd(pkg) else onRemove(pkg) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = ToolboxPalette.ActivePillBg,
                                uncheckedColor = ToolboxPalette.TextMuted,
                                checkmarkColor = ToolboxPalette.ActivePillText
                            )
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = if (isRecommended) "$pkg · Recommended exclusion" else pkg,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isRecommended) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DozeSensorsAndNetworkTab(
    config: EnforceDozeConfig,
    sensors: List<MotionSensorInfo>,
    onToggleSensors: (Boolean) -> Unit,
    onToggleWifi: (Boolean) -> Unit,
    onToggleMobileData: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Motion Sensors (${sensors.size} detected)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                sensors.take(6).forEach { s ->
                    Text("• ${s.name} (${s.vendor})", style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Restrict motion sensors during Doze", modifier = Modifier.weight(1f))
                    Switch(checked = config.disableMotionSensorsInDoze, onCheckedChange = onToggleSensors, colors = SwitchDefaults.colors(
                        checkedThumbColor = ToolboxPalette.TextPrimary,
                        checkedTrackColor = ToolboxPalette.SwitchOrange,
                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                        uncheckedTrackColor = ToolboxPalette.SwitchOff
                    ))
                }
            }
        }

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Network Management During Doze", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Disable Wi-Fi in Doze (restored on screen-on)", modifier = Modifier.weight(1f))
                    Switch(checked = config.disableWifiInDoze, onCheckedChange = onToggleWifi, colors = SwitchDefaults.colors(
                        checkedThumbColor = ToolboxPalette.TextPrimary,
                        checkedTrackColor = ToolboxPalette.SwitchOrange,
                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                        uncheckedTrackColor = ToolboxPalette.SwitchOff
                    ))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Disable Mobile Data in Doze (Root only)")
                        Text(
                            "Non-root devices restrict `svc data`; only active when Root is available.",
                            style = MaterialTheme.typography.labelSmall,
                            color = OmniTokens.semanticWarning()
                        )
                    }
                    Switch(checked = config.disableMobileDataInDozeRootOnly, onCheckedChange = onToggleMobileData, colors = SwitchDefaults.colors(
                        checkedThumbColor = ToolboxPalette.TextPrimary,
                        checkedTrackColor = ToolboxPalette.SwitchOrange,
                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                        uncheckedTrackColor = ToolboxPalette.SwitchOff
                    ))
                }
            }
        }
    }
}

@Composable
private fun DozeAdvancedTab(
    config: EnforceDozeConfig,
    onUpdate: (EnforceDozeConfig) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Screen-off delay: ${config.screenOffDelaySeconds}s", style = MaterialTheme.typography.labelLarge)
        Slider(
            value = config.screenOffDelaySeconds.toFloat(),
            onValueChange = { onUpdate(config.copy(screenOffDelaySeconds = it.toInt())) },
            valueRange = 0f..300f,
            colors = SliderDefaults.colors(
                thumbColor = ToolboxPalette.ActivePillBg,
                activeTrackColor = ToolboxPalette.SwitchOrange,
                inactiveTrackColor = ToolboxPalette.CardSurfaceElevated
            )
        )

        DozeSwitchRow("Trigger Doze on screen-off", config.triggerOnScreenOff) {
            onUpdate(config.copy(triggerOnScreenOff = it))
        }
        DozeSwitchRow("Ignore Doze while charging", config.ignoreWhileCharging) {
            onUpdate(config.copy(ignoreWhileCharging = it))
        }
        DozeSwitchRow("Notification-preserving mode", config.preserveNotifications) {
            onUpdate(config.copy(preserveNotifications = it))
        }
        DozeSwitchRow("Music-preserving mode (skip if audio playing)", config.preserveMusicPlayback) {
            onUpdate(config.copy(preserveMusicPlayback = it))
        }
        DozeSwitchRow("Hotspot-preserving mode (skip if SoftAP active)", config.preserveHotspot) {
            onUpdate(config.copy(preserveHotspot = it))
        }
        DozeSwitchRow("Scheduled optimization window", config.scheduledEnabled) {
            onUpdate(config.copy(scheduledEnabled = it))
        }

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Tasker / Automation Intent", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Broadcast: com.krishna.omnishizuku.ACTION_ENFORCE_DOZE\nExtras: enabled (boolean), force_idle_now (boolean)",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun DozeSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = ToolboxPalette.TextPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchDefaults.colors(
                        checkedThumbColor = ToolboxPalette.TextPrimary,
                        checkedTrackColor = ToolboxPalette.SwitchOrange,
                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                        uncheckedTrackColor = ToolboxPalette.SwitchOff
                    ))
    }
}

private fun dozeMsg(res: LabOperationResult<*>): String = when (res) {
    is LabOperationResult.Success -> res.message
    is LabOperationResult.Failure -> res.message
}
