package moe.shizuku.manager.essentials

import android.content.Context
import android.os.BatteryManager
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.ui.component.SparklineCanvas
import moe.shizuku.manager.ui.component.appendHistorySample
import moe.shizuku.manager.essentials.protection.BatteryProtectionManager
import moe.shizuku.manager.essentials.protection.DeviceBatteryProfile
import moe.shizuku.manager.essentials.protection.UniversalBatteryProtectionCard
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.ui.theme.OmniDesignTokens
import com.sameerasw.essentials.utils.DeviceUtils
import com.sameerasw.essentials.utils.battery.BatteryInfoUtil
import com.sameerasw.essentials.utils.battery.ChargingMode
import com.sameerasw.essentials.utils.battery.ChargingModeUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryCenterScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var stats by remember { mutableStateOf(RealBatteryStats()) }
    var chargeLimitEnabled by remember { mutableStateOf(false) }
    var chargeModeAllowed by remember { mutableStateOf(false) }
    val supportsPixelChargingMode = remember { DeviceUtils.isGoogleDevice() }

    var guardEnabled by remember { mutableStateOf(BatteryGuardPrefs.isEnabled(context)) }
    var mode by remember { mutableStateOf(BatteryGuardPrefs.getMode(context)) }
    var guardLimitPercent by remember { mutableIntStateOf(BatteryGuardPrefs.getLimitPercent(context)) }
    var guardMaxTempC by remember { mutableIntStateOf(BatteryGuardPrefs.getMaxTempC(context)) }
    var lowPercent by remember { mutableIntStateOf(BatteryGuardPrefs.getLowPercent(context)) }
    var slowWatts by remember { mutableIntStateOf(BatteryGuardPrefs.getSlowChargeWatts(context)) }

    var alertLow by remember { mutableStateOf(BatteryGuardPrefs.isAlertEnabled(context, "low")) }
    var alertFull by remember { mutableStateOf(BatteryGuardPrefs.isAlertEnabled(context, "full")) }
    var alertDisconnect by remember { mutableStateOf(BatteryGuardPrefs.isAlertEnabled(context, "disconnect")) }
    var alertSlow by remember { mutableStateOf(BatteryGuardPrefs.isAlertEnabled(context, "slow")) }
    var alertOvernight by remember { mutableStateOf(BatteryGuardPrefs.isAlertEnabled(context, "overnight")) }

    var saverAutomation by remember { mutableStateOf(BatteryGuardPrefs.isSaverAutomationEnabled(context)) }
    var saverPercent by remember { mutableIntStateOf(BatteryGuardPrefs.getSaverPercent(context)) }

    var sessions by remember { mutableStateOf<List<ChargeSession>>(emptyList()) }
    var drain by remember { mutableStateOf(DrainRates(null, null, 0)) }
    var calibration by remember { mutableStateOf<String?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var usageRange by remember { mutableStateOf(BatteryUsageRange.SINCE_UNPLUGGED) }
    var usageSnapshot by remember { mutableStateOf(BatteryUsageSnapshot()) }

    val levelHistory = remember { mutableStateListOf<Float>() }
    val wattsHistory = remember { mutableStateListOf<Float>() }
    val tempHistory = remember { mutableStateListOf<Float>() }
    val currentHistory = remember { mutableStateListOf<Float>() }

    fun refreshUsage(currentStats: RealBatteryStats = stats, currentRange: BatteryUsageRange = usageRange) {
        scope.launch {
            usageSnapshot = withContext(Dispatchers.IO) {
                BatteryUsageReader.readUsage(context, currentStats, drain, currentRange)
            }
        }
    }

    fun refreshAnalytics() {
        sessions = BatteryAnalytics.sessions(context)
        drain = BatteryAnalytics.drainRates(context)
        calibration = BatteryAnalytics.calibrationWarning(context)
        refreshUsage()
    }

    LaunchedEffect(Unit) {
        val chargeModeState = runCatching {
            withContext(Dispatchers.IO) {
                ChargingModeUtil.hasPermission(context) to
                    (ChargingModeUtil.getMode(context) == ChargingMode.LIMITED)
            }
        }.getOrDefault(false to false)
        chargeModeAllowed = chargeModeState.first
        chargeLimitEnabled = chargeModeState.second
        if (guardEnabled) BatteryGuardWorker.schedule(context)
        refreshAnalytics()
        while (true) {
            runCatching {
                withContext(Dispatchers.IO) { BatteryCenterEngine.getBatteryStats(context) }
            }.onSuccess { sampled ->
                val firstSample = levelHistory.isEmpty()
                stats = sampled
                if (firstSample) {
                    refreshUsage(sampled, usageRange)
                }
                if (levelHistory.isEmpty()) {
                    appendHistorySample(levelHistory, sampled.level.toFloat().coerceIn(0f, 100f))
                    appendHistorySample(wattsHistory, sampled.powerWatts.coerceAtLeast(0f))
                    appendHistorySample(tempHistory, sampled.temperatureCelsius)
                    appendHistorySample(currentHistory, kotlin.math.abs(sampled.currentMa).toFloat())
                }
                appendHistorySample(levelHistory, sampled.level.toFloat().coerceIn(0f, 100f))
                appendHistorySample(wattsHistory, sampled.powerWatts.coerceAtLeast(0f))
                appendHistorySample(tempHistory, sampled.temperatureCelsius)
                appendHistorySample(currentHistory, kotlin.math.abs(sampled.currentMa).toFloat())
            }
            delay(1_500L)
        }
    }

    var showInfoDialog by remember { mutableStateOf(false) }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = { Text("Battery Center & Guard") },
            text = {
                Text("Health, charging telemetry and guard alerts.\n\nNotifications plus the actions this phone allows: the Pixel charging limit and battery saver. Other charging controls need hardware support, and the guard does not pretend to have them.")
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("OK", color = ToolboxPalette.ActivePillBg) }
            }
        )
    }

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Battery Center",
                        color = ToolboxPalette.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextSecondary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showInfoDialog = true }) {
                        Icon(Icons.Outlined.Info, contentDescription = "Info")
                    }
                    IconButton(onClick = {
                        scope.launch {
                            stats = withContext(Dispatchers.IO) {
                                BatteryCenterEngine.getBatteryStats(context)
                            }
                            refreshAnalytics()
                        }
                    }) {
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
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ToolboxPalette.CardSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                ToolboxSegmentedRow(
                    options = listOf("Overview", "Charging", "Apps", "Health"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    modifier = Modifier.padding(4.dp)
                )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        item { BatteryHeroOverviewCard(stats = stats, usage = usageSnapshot) }
                        item {
                            BatteryStatsSinceUnpluggedSection(
                                usage = usageSnapshot,
                                selectedRange = usageRange,
                                onRangeSelected = { range ->
                                    usageRange = range
                                    refreshUsage(stats, range)
                                },
                                onRefresh = { refreshUsage(stats, usageRange) }
                            )
                        }
                    }
                    1 -> {
                        item {
                            val (_, protectionCapability) = remember(stats.level, stats.isCharging, guardEnabled, guardLimitPercent) {
                                BatteryProtectionManager.detectRuntimeCapability(context)
                            }
                            val shizukuPermitted = remember(stats.level, stats.isCharging) {
                                runCatching { ChargingModeUtil.hasPermission(context) }.getOrDefault(false)
                            }
                            val deviceProfile = remember(shizukuPermitted) {
                                DeviceBatteryProfile.fromRuntime(
                                    shizukuAvailable = shizukuPermitted,
                                    shizukuPermissionGranted = shizukuPermitted,
                                    rootAvailable = false
                                )
                            }
                            UniversalBatteryProtectionCard(
                                profile = deviceProfile,
                                capability = protectionCapability,
                                selectedThresholdPercent = guardLimitPercent,
                                onThresholdSelected = { threshold ->
                                    guardLimitPercent = threshold
                                    BatteryGuardPrefs.setLimitPercent(context, threshold)
                                },
                                lastVerifiedLabel = protectionCapability.status.label
                            )
                        }
                        item { BypassChargingCard(stats = stats) }
                        item { TelemetryCard(stats, levelHistory, wattsHistory, tempHistory, currentHistory) }
                        item {
                            GuardCard(
                                enabled = guardEnabled,
                                mode = mode,
                                onEnabled = { enabled ->
                                    guardEnabled = enabled
                                    BatteryGuardPrefs.setEnabled(context, enabled)
                                    if (enabled) BatteryGuardWorker.schedule(context)
                                    else BatteryGuardWorker.cancel(context)
                                },
                                onMode = {
                                    mode = it
                                    BatteryGuardPrefs.setMode(context, it)
                                },
                                limitPercent = guardLimitPercent,
                                onLimit = {
                                    guardLimitPercent = it
                                    BatteryGuardPrefs.setLimitPercent(context, it)
                                },
                                maxTempC = guardMaxTempC,
                                onMaxTemp = {
                                    guardMaxTempC = it
                                    BatteryGuardPrefs.setMaxTempC(context, it)
                                },
                                lowPercent = lowPercent,
                                onLowPercent = {
                                    lowPercent = it
                                    BatteryGuardPrefs.setLowPercent(context, it)
                                },
                                slowWatts = slowWatts,
                                onSlowWatts = {
                                    slowWatts = it
                                    BatteryGuardPrefs.setSlowChargeWatts(context, it)
                                },
                                alertLow = alertLow,
                                onAlertLow = {
                                    alertLow = it
                                    BatteryGuardPrefs.setAlertEnabled(context, "low", it)
                                },
                                alertFull = alertFull,
                                onAlertFull = {
                                    alertFull = it
                                    BatteryGuardPrefs.setAlertEnabled(context, "full", it)
                                },
                                alertDisconnect = alertDisconnect,
                                onAlertDisconnect = {
                                    alertDisconnect = it
                                    BatteryGuardPrefs.setAlertEnabled(context, "disconnect", it)
                                },
                                alertSlow = alertSlow,
                                onAlertSlow = {
                                    alertSlow = it
                                    BatteryGuardPrefs.setAlertEnabled(context, "slow", it)
                                },
                                alertOvernight = alertOvernight,
                                onAlertOvernight = {
                                    alertOvernight = it
                                    BatteryGuardPrefs.setAlertEnabled(context, "overnight", it)
                                }
                            )
                        }
                        item {
                            ProtectionCard(
                                saverAutomation = saverAutomation,
                                onSaverAutomation = {
                                    saverAutomation = it
                                    BatteryGuardPrefs.setSaverAutomationEnabled(context, it)
                                },
                                saverPercent = saverPercent,
                                onSaverPercent = {
                                    saverPercent = it
                                    BatteryGuardPrefs.setSaverPercent(context, it)
                                },
                                supportsPixelChargingMode = supportsPixelChargingMode,
                                chargeLimitEnabled = chargeLimitEnabled,
                                chargeLimitAllowed = chargeModeAllowed,
                                onChargeLimit = { enabled ->
                                    scope.launch {
                                        val requestedMode = if (enabled) ChargingMode.LIMITED else ChargingMode.OFF
                                        val isLimited = withContext(Dispatchers.IO) {
                                            ChargingModeUtil.setMode(context, requestedMode)
                                            ChargingModeUtil.getMode(context) == ChargingMode.LIMITED
                                        }
                                        chargeLimitEnabled = isLimited
                                    }
                                }
                            )
                        }
                    }
                    2 -> {
                        item {
                            BatteryAppsUsageTab(
                                usage = usageSnapshot,
                                onRefresh = { refreshUsage(stats, usageRange) }
                            )
                        }
                    }
                    else -> {
                        item { OverviewCard(stats) }
                        item {
                            AnalyticsCard(
                                drain = drain,
                                sessions = sessions,
                                calibration = calibration,
                                onClear = {
                                    BatteryAnalytics.clear(context)
                                    refreshAnalytics()
                                }
                            )
                        }
                        item {
                            Card(
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Monitoring", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Surface(
                                            shape = CircleShape,
                                            color = if (guardEnabled) OmniDesignTokens.colors.success.copy(alpha = 0.16f)
                                            else MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                if (guardEnabled) "Active · ${drain.samples} samples" else "Screen-only · ${drain.samples} samples",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (guardEnabled) OmniDesignTokens.colors.success else MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        "Background guard checks every ~15 min (batched by Android in deep sleep). Live telemetry above polls every 1.5s while open.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Tracked: ${sessions.size} charge sessions (max 40) · ${drain.samples} readings (max 200). Health is shown when published by kernel.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ToolboxPalette.TextMuted
                                    )
                                }
                            }
                        }
                        item {
                            HowItWorksCard(
                                text = "Live telemetry reads BatteryManager voltage, current, temperature, and kernel properties every 1.5s while this screen is open. Background guard checks run roughly every 15 minutes via WorkManager to track drain rates and charge sessions."
                            )
                        }
                        item {
                            ToolboxTipRow(
                                text = "Keeping daily charge limits between 80%–85% and avoiding sustained temperatures above 42 °C reduces long-term lithium-ion wear."
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewCard(stats: RealBatteryStats) {
    val infiniteTransition = rememberInfiniteTransition(label = "batteryCircleAnim")
    val chargingAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "chargingSweep"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (stats.isCharging) 1100 else 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    val accentColor = if (stats.isCharging) Color(0xFF4ADE80) else Color(0xFF6EE7B7)
    val levelSweep = (stats.level.coerceIn(0, 100) / 100f) * 360f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(248.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = size.minDimension / 2f - 4.dp.toPx()

                // Soft radial glow background
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (stats.isCharging) 0.22f * pulseAlpha else 0.14f),
                            Color(0xFF1A2428).copy(alpha = 0.85f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = outerRadius + 8.dp.toPx()
                    ),
                    radius = outerRadius,
                    center = center
                )

                val ringStroke = 5.dp.toPx()
                val arcSize = Size((outerRadius - ringStroke) * 2f, (outerRadius - ringStroke) * 2f)
                val topLeft = Offset(center.x - (outerRadius - ringStroke), center.y - (outerRadius - ringStroke))

                // Base track ring
                drawArc(
                    color = Color.White.copy(alpha = 0.10f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = ringStroke)
                )

                if (stats.isCharging) {
                    // Charging: level arc + rotating energized sweep arc
                    drawArc(
                        color = accentColor.copy(alpha = 0.45f),
                        startAngle = -90f,
                        sweepAngle = levelSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = ringStroke, cap = StrokeCap.Round)
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(Color.Transparent, accentColor, Color(0xFF38BDF8), Color.Transparent)
                        ),
                        startAngle = chargingAngle - 90f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = ringStroke + 1.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                } else {
                    // Discharging: calm breathing level arc
                    drawArc(
                        color = accentColor.copy(alpha = 0.35f + 0.45f * pulseAlpha),
                        startAngle = -90f,
                        sweepAngle = levelSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = ringStroke, cap = StrokeCap.Round)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 20.dp)
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.12f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (stats.isCharging) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryStd,
                            contentDescription = null,
                            tint = if (stats.isCharging) accentColor else Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Text(
                    "${stats.level}%",
                    fontWeight = FontWeight.Black,
                    fontSize = 44.sp,
                    color = accentColor
                )

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accentColor.copy(alpha = 0.18f)
                ) {
                    Text(
                        buildString {
                            append(stats.statusLabel)
                            if (stats.powerWatts > 0f) append(" · ${"%.1f".format(stats.powerWatts)} W")
                        },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                Text(
                    when {
                        stats.isCharging && stats.chargeTimeRemainingMs != null ->
                            "About ${minutes(stats.chargeTimeRemainingMs)} to full"
                        !stats.isCharging && stats.estimatedRemainingMs != null ->
                            "About ${duration(stats.estimatedRemainingMs)} left at this draw"
                        stats.isCharging -> "Charging · live telemetry active"
                        else -> "Running on battery"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    buildString {
                        append(stats.healthPercent?.let { "Health $it%" } ?: "Health unavailable")
                        append("  ·  ")
                        append(stats.capacityMah?.let { "$it mAh" } ?: "Capacity unavailable")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TelemetryCard(
    stats: RealBatteryStats,
    levelHistory: List<Float>,
    wattsHistory: List<Float>,
    tempHistory: List<Float>,
    currentHistory: List<Float>
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Hardware telemetry", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BatterySparkTile(
                    modifier = Modifier.weight(1f),
                    label = "Power",
                    value = "${"%.1f".format(stats.powerWatts)} W",
                    samples = wattsHistory,
                    color = MaterialTheme.colorScheme.primary,
                    minSpan = 1f
                )
                BatterySparkTile(
                    modifier = Modifier.weight(1f),
                    label = "Temperature",
                    value = "${"%.1f".format(stats.temperatureCelsius)} °C",
                    samples = tempHistory,
                    color = OmniDesignTokens.colors.warning,
                    minSpan = 0.4f
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BatterySparkTile(
                    modifier = Modifier.weight(1f),
                    label = "Current",
                    value = "${stats.currentMa} mA",
                    samples = currentHistory,
                    color = OmniDesignTokens.colors.success,
                    minSpan = 50f
                )
                BatterySparkTile(
                    modifier = Modifier.weight(1f),
                    label = "Level",
                    value = "${stats.level}%",
                    samples = levelHistory,
                    color = MaterialTheme.colorScheme.tertiary,
                    minSpan = 2f
                )
            }
            TelemetryRow("Battery health", stats.health, badgeColor = if (stats.health == "Good") OmniDesignTokens.colors.success else OmniDesignTokens.colors.warning)
            TelemetryRow("Temperature", "${"%.1f".format(stats.temperatureCelsius)} °C")
            TelemetryRow("Voltage", "${stats.voltageMv} mV")
            TelemetryRow("Current", "${stats.currentMa} mA")
            TelemetryRow("Power", "${"%.1f".format(stats.powerWatts)} W")
            TelemetryRow("Chemistry", stats.technology)
            TelemetryRow(
                "Charge cycles",
                if (stats.cycleCount > 0) "${stats.cycleCount}" else "Not published"
            )
            TelemetryRow(
                "Estimated capacity",
                stats.capacityMah?.let { "$it mAh" } ?: "Not published"
            )
            TelemetryRow(
                "Design capacity",
                stats.designCapacityMah?.let { "$it mAh" } ?: "Not published"
            )
            TelemetryRow(
                "Wear",
                stats.wearPercent?.let { "$it% from design capacity" } ?: "Not available",
                valueColor = OmniDesignTokens.colors.warning
            )
        }
    }
}

@Composable
private fun TelemetryRow(
    label: String,
    value: String,
    badgeColor: Color? = null,
    valueColor: Color = Color.Unspecified
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (badgeColor != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeColor
            ) {
                Text(
                    value,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                )
            }
        } else {
            Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = valueColor)
        }
    }
}

@Composable
private fun GuardCard(
    enabled: Boolean,
    mode: GuardMode,
    onEnabled: (Boolean) -> Unit,
    onMode: (GuardMode) -> Unit,
    limitPercent: Int,
    onLimit: (Int) -> Unit,
    maxTempC: Int,
    onMaxTemp: (Int) -> Unit,
    lowPercent: Int,
    onLowPercent: (Int) -> Unit,
    slowWatts: Int,
    onSlowWatts: (Int) -> Unit,
    alertLow: Boolean,
    onAlertLow: (Boolean) -> Unit,
    alertFull: Boolean,
    onAlertFull: (Boolean) -> Unit,
    alertDisconnect: Boolean,
    onAlertDisconnect: (Boolean) -> Unit,
    alertSlow: Boolean,
    onAlertSlow: (Boolean) -> Unit,
    alertOvernight: Boolean,
    onAlertOvernight: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Charging Guard", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "Checks about every 15 minutes in the background.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ToolboxPalette.TextPrimary,
                        checkedTrackColor = ToolboxPalette.SwitchOrange,
                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                        uncheckedTrackColor = ToolboxPalette.SwitchOff
                    )
                )
            }

            ToolboxSegmentedRow(
                options = listOf("Alert only", "Protection"),
                selectedIndex = if (mode == GuardMode.ALERT) 0 else 1,
                onSelect = { idx ->
                    onMode(if (idx == 0) GuardMode.ALERT else GuardMode.PROTECTION)
                }
            )
            Text(
                if (mode == GuardMode.ALERT) {
                    "Only notifications. Nothing is changed on the device."
                } else {
                    "Notifications plus the actions this phone allows: the Pixel charging limit and battery saver. Other charging controls need hardware support, and the guard does not pretend to have them."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SliderSetting("Charge limit", "$limitPercent%", limitPercent.toFloat(), 60f, 100f, 7, enabled) { onLimit(it) }
            SliderSetting("Overheat alert", "$maxTempC °C", maxTempC.toFloat(), 36f, 48f, 11, enabled) { onMaxTemp(it) }

            SwitchSetting(
                "Low battery alert",
                "Notify at $lowPercent% or below while discharging.",
                alertLow, enabled, onAlertLow
            )
            if (alertLow) {
                SliderSetting("Low threshold", "$lowPercent%", lowPercent.toFloat(), 5f, 30f, 24, enabled) { onLowPercent(it) }
            }

            SwitchSetting(
                "Full charge alert",
                "Notify when the battery reaches 100% while charging.",
                alertFull, enabled, onAlertFull
            )
            SwitchSetting(
                "Charger disconnect alert",
                "Notify when the cable is pulled.",
                alertDisconnect, enabled, onAlertDisconnect
            )
            SwitchSetting(
                "Slow charging alert",
                "Notify when charging falls below $slowWatts W.",
                alertSlow, enabled, onAlertSlow
            )
            if (alertSlow) {
                SliderSetting("Slow threshold", "$slowWatts W", slowWatts.toFloat(), 1f, 30f, 28, enabled) { onSlowWatts(it) }
            }
            SwitchSetting(
                "Overnight high charge",
                "Notify when held at 90% or more between 22:00 and 07:00.",
                alertOvernight, enabled, onAlertOvernight
            )

            Text(
                "A charge limit alert does not stop charging on its own. Only devices with a system charging limit can be held at a level.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AnalyticsCard(
    drain: DrainRates,
    sessions: List<ChargeSession>,
    calibration: String?,
    onClear: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Battery analytics", fontWeight = FontWeight.Bold, fontSize = 16.sp)

            Text("Drain", fontWeight = FontWeight.Medium)
            Text(
                buildString {
                    append(
                        drain.screenOnPercentPerHour?.let { "Screen on: ${"%.1f".format(it)}%/h" }
                            ?: "Screen on: not enough readings"
                    )
                    append(" · ")
                    append(
                        drain.screenOffPercentPerHour?.let { "Screen off: ${"%.1f".format(it)}%/h" }
                            ?: "Screen off: not enough readings"
                    )
                    append(" (${drain.samples} readings)")
                },
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                if (drain.idleIsHigh) {
                    "Idle drain is above 3%/h; something is waking the phone while the screen is off."
                } else {
                    "Idle drain is within what a healthy phone does at rest."
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (drain.idleIsHigh) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
            )

            calibration?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text("Charging sessions", fontWeight = FontWeight.Medium)
            if (sessions.size >= 2) {
                val peakWattsSeries = sessions.take(12).reversed().map { it.peakWatts }
                val peakTempSeries = sessions.take(12).reversed().map { it.peakTempC }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BatterySparkTile(
                        modifier = Modifier.weight(1f),
                        label = "Session Peak W",
                        value = "${"%.1f".format(peakWattsSeries.last())} W",
                        samples = peakWattsSeries,
                        color = MaterialTheme.colorScheme.primary,
                        minSpan = 1f
                    )
                    BatterySparkTile(
                        modifier = Modifier.weight(1f),
                        label = "Session Peak °C",
                        value = "${"%.1f".format(peakTempSeries.last())} °C",
                        samples = peakTempSeries,
                        color = OmniDesignTokens.colors.warning,
                        minSpan = 0.5f
                    )
                }
            }
            if (sessions.isEmpty()) {
                Text(
                    "None recorded yet. A session is recorded when charging starts and finished when the cable comes out.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val time = remember { SimpleDateFormat("d MMM HH:mm", Locale.getDefault()) }
            sessions.take(6).forEach { session ->
                Text(
                    buildString {
                        append("${session.startLevel}% → ${session.endLevel}%")
                        if (session.mahAdded > 0) append(" · ${session.mahAdded} mAh")
                        append(" · peak ${"%.1f".format(session.peakWatts)} W")
                        append(" · ${"%.1f".format(session.peakTempC)} °C")
                        session.durationMs?.let { append(" · ${duration(it)}") }
                        append(" · ${time.format(Date(session.start))}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            TextButton(onClick = onClear) { Text("Clear history") }
        }
    }
}

@Composable
private fun BatterySparkTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    samples: List<Float>,
    color: Color,
    minSpan: Float
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = ToolboxPalette.CardSurfaceElevated,
        border = BorderStroke(1.dp, ToolboxPalette.Divider)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = color.copy(alpha = 0.16f)
                ) {
                    Text(
                        value,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = color,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            if (samples.size >= 2) {
                SparklineCanvas(
                    samples = samples,
                    lineColor = color,
                    maxScale = null,
                    autoScale = true,
                    minSpan = minSpan,
                    modifier = Modifier.fillMaxWidth().height(24.dp)
                )
            } else {
                Box(modifier = Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.CenterStart) {
                    Box(modifier = Modifier.fillMaxWidth().height(2.dp).clip(CircleShape).background(color.copy(alpha = 0.35f)))
                }
            }
        }
    }
}

@Composable
private fun ProtectionCard(
    saverAutomation: Boolean,
    onSaverAutomation: (Boolean) -> Unit,
    saverPercent: Int,
    onSaverPercent: (Int) -> Unit,
    supportsPixelChargingMode: Boolean,
    chargeLimitEnabled: Boolean,
    chargeLimitAllowed: Boolean,
    onChargeLimit: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Battery protection", fontWeight = FontWeight.Bold, fontSize = 16.sp)

            SwitchSetting(
                "Battery saver automation",
                "In protection mode, turn battery saver on at $saverPercent% while discharging. Needs Shizuku to write the secure setting.",
                saverAutomation, true, onSaverAutomation
            )
            if (saverAutomation) {
                SliderSetting("Saver threshold", "$saverPercent%", saverPercent.toFloat(), 5f, 50f, 9, true) { onSaverPercent(it) }
            }

            if (supportsPixelChargingMode) {
                SwitchSetting(
                    "Pixel charging limit",
                    if (chargeLimitAllowed) {
                        "Uses the device's system charging optimization through Shizuku."
                    } else {
                        "Start Shizuku to allow the app to change this setting."
                    },
                    chargeLimitEnabled, chargeLimitAllowed, onChargeLimit
                )
            } else {
                Text(
                    "No system charging limit is available on this device. Nothing here can hold the charge at a level; the guard only reports it.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SliderSetting(
    label: String,
    valueLabel: String,
    value: Float,
    from: Float,
    to: Float,
    steps: Int,
    enabled: Boolean,
    onChange: (Int) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                valueLabel,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = { onChange(it.toInt()) },
            valueRange = from..to,
            steps = steps,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = ToolboxPalette.ActivePillBg,
                activeTrackColor = ToolboxPalette.SwitchOrange,
                inactiveTrackColor = ToolboxPalette.CardSurfaceElevated
            )
        )
    }
}

@Composable
private fun SwitchSetting(
    title: String,
    summary: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                summary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ToolboxPalette.TextPrimary,
                checkedTrackColor = ToolboxPalette.SwitchOrange,
                uncheckedThumbColor = ToolboxPalette.TextSecondary,
                uncheckedTrackColor = ToolboxPalette.SwitchOff
            )
        )
    }
}

private fun duration(ms: Long): String {
    val minutes = ms / 60_000
    return when {
        minutes < 60 -> "${minutes}m"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }
}

private fun minutes(ms: Long): String = duration(ms)


@Composable
private fun BypassChargingCard(stats: RealBatteryStats) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bypassState by remember { mutableStateOf(BypassChargingState()) }
    var busy by remember { mutableStateOf(false) }

    fun refreshProbe() {
        scope.launch {
            busy = true
            bypassState = BypassChargingEngine.probe(context)
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        refreshProbe()
    }

    val badgeColor = when (bypassState.status) {
        BypassChargingStatus.ACTIVE -> MaterialTheme.colorScheme.primaryContainer
        BypassChargingStatus.INACTIVE -> MaterialTheme.colorScheme.secondaryContainer
        BypassChargingStatus.ROOT_REQUIRED, BypassChargingStatus.UNSUPPORTED -> MaterialTheme.colorScheme.surfaceContainerHighest
        BypassChargingStatus.ERROR -> MaterialTheme.colorScheme.errorContainer
    }
    val badgeTextColor = when (bypassState.status) {
        BypassChargingStatus.ACTIVE -> MaterialTheme.colorScheme.onPrimaryContainer
        BypassChargingStatus.INACTIVE -> MaterialTheme.colorScheme.onSecondaryContainer
        BypassChargingStatus.ROOT_REQUIRED, BypassChargingStatus.UNSUPPORTED -> MaterialTheme.colorScheme.onSurfaceVariant
        BypassChargingStatus.ERROR -> MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Bypass Charging",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = badgeColor
                        ) {
                            Text(
                                text = bypassState.status.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeTextColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (bypassState.supported) {
                            "Powers phone directly from charger without charging the battery"
                        } else {
                            "Verified root sysfs control (no fake toggle)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = bypassState.enabled,
                    enabled = bypassState.supported && !busy,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ToolboxPalette.TextPrimary,
                        checkedTrackColor = ToolboxPalette.SwitchOrange,
                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                        uncheckedTrackColor = ToolboxPalette.SwitchOff
                    ),
                    onCheckedChange = { enable ->
                        scope.launch {
                            busy = true
                            val (ok, updated) = BypassChargingEngine.setEnabled(context, enable)
                            bypassState = updated
                            busy = false
                            val msg = if (ok) {
                                if (enable) "Bypass charging enabled (verified)" else "Bypass charging disabled (charging resumed)"
                            } else {
                                updated.detail
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }

            if (bypassState.enabled && !stats.isCharging) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Charger not detected — plug in AC power to avoid battery drain while bypass is active.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Text(
                text = bypassState.detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { refreshProbe() },
                    enabled = !busy
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (busy) "Checking..." else "Re-check Node")
                }
                Text(
                    text = "Temp: ${"%.1f".format(Locale.ROOT, stats.temperatureCelsius)}°C",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
