package moe.shizuku.manager.optimizer

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.component.SparklineCanvas
import moe.shizuku.manager.ui.component.appendHistorySample
import moe.shizuku.manager.ui.compose.SlidingPillTabBar
import moe.shizuku.manager.ui.theme.OmniDesignTokens
import moe.shizuku.manager.ui.theme.OmniShapes
import moe.shizuku.manager.ui.theme.OmniTokens
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptimizerScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf<SystemSnapshot?>(null) }
    var activeProfile by remember { mutableStateOf<PerformanceProfile?>(null) }
    var confirmingProfile by remember { mutableStateOf<PerformanceProfile?>(null) }
    var confirmingAction by remember { mutableStateOf<String?>(null) }
    var compileTarget by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var optimizingAll by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    var gameDetection by remember { mutableStateOf(false) }
    var games by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var gameProfiles by remember { mutableStateOf<Map<String, PerformanceProfile>>(emptyMap()) }

    var governors by remember { mutableStateOf<List<String>>(emptyList()) }
    var currentGovernor by remember { mutableStateOf<String?>(null) }
    var customScale by remember { mutableFloatStateOf(0.5f) }

    var showHistory by remember { mutableStateOf(false) }
    var showCompatibility by remember { mutableStateOf(false) }
    var compatibility by remember { mutableStateOf<List<CompatibilityCheck>>(emptyList()) }
    var lastBenchmark by remember { mutableStateOf<Long?>(null) }
    var previousBenchmark by remember { mutableStateOf<Long?>(null) }

    var featureStates by remember { mutableStateOf<List<OptimizationFeatureState>>(emptyList()) }
    var scoreReport by remember { mutableStateOf<OptimizationScoreReport?>(null) }
    var previewHardwareProfile by remember { mutableStateOf<ProfilePreviewReport?>(null) }
    var selectedCategory by remember { mutableStateOf(OptimizationCategory.DISPLAY_ANIMATIONS) }
    var featureFeedback by remember { mutableStateOf<Map<String, FeatureExecResult>>(emptyMap()) }
    var selectedMainTab by rememberSaveable { mutableIntStateOf(0) }
    var showUnsupportedTweaks by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val cpuHistory = remember { mutableStateListOf<Float>() }
    val gpuHistory = remember { mutableStateListOf<Float>() }
    val ramHistory = remember { mutableStateListOf<Float>() }
    val thermalHistory = remember { mutableStateListOf<Float>() }
    val batteryHistory = remember { mutableStateListOf<Float>() }
    val scoreHistory = remember { mutableStateListOf<Float>() }
    val benchmarkHistory = remember { mutableStateListOf<Float>() }

    LaunchedEffect(Unit) {
        activeProfile = withContext(Dispatchers.IO) { OptimizerManager.getActiveProfile(context) }
        gameDetection = OptimizerManager.isGameDetectionEnabled(context)
        customScale = OptimizerManager.getCustomScale(context)
        lastBenchmark = OptimizerManager.lastBenchmark(context)?.scoreKiBps
        previousBenchmark = OptimizerManager.previousBenchmark(context)
        previousBenchmark?.let { appendHistorySample(benchmarkHistory, it.toFloat()) }
        lastBenchmark?.let { appendHistorySample(benchmarkHistory, it.toFloat()) }
        withContext(Dispatchers.IO) {
            games = OptimizerManager.installedGames(context)
            governors = OptimizerManager.availableCpuGovernors()
            currentGovernor = OptimizerManager.currentCpuGovernor()
        }
        gameProfiles = OptimizerManager.getGameProfiles(context)
        val initialScore = DeviceOptimizations.evaluateOptimizationScore(context)
        scoreReport = initialScore
        initialScore.previousScore?.let { appendHistorySample(scoreHistory, it.toFloat()) }
        appendHistorySample(scoreHistory, initialScore.overallScore.toFloat())
        featureStates = DeviceOptimizations.loadStates(context)
    }

    // The dashboard is a live reading, not a snapshot from when the screen opened: the numbers
    // are only worth showing if they answer what the phone is doing now.
    // Pause polling while scrolling or on non-telemetry tabs to eliminate scroll jank.
    LaunchedEffect(Unit) {
        while (true) {
            if (!listState.isScrollInProgress && (selectedMainTab == 0 || selectedMainTab == 3)) {
                val snap = SystemStats.snapshot(context)
                snapshot = snap
                appendHistorySample(cpuHistory, snap.cpu.usagePercent.toFloat())
                val gpuSample = snap.gpu.busyPercent?.toFloat() ?: snap.gpu.currentMhz?.toFloat()
                if (gpuSample != null) appendHistorySample(gpuHistory, gpuSample)
                appendHistorySample(ramHistory, snap.memory.usedPercent.toFloat())
                snap.thermal.hottestC?.let { appendHistorySample(thermalHistory, it) }
                if (snap.battery.level >= 0) appendHistorySample(batteryHistory, snap.battery.level.toFloat())
            }
            delay(3_000)
        }
    }

    fun record(message: String) {
        result = message
    }

    fun runAction(action: String) {
        scope.launch {
            busy = true
            var compileOutput: String? = null
            val outcome: Boolean = withContext(Dispatchers.IO) {
                when {
                    action == "trim" -> OptimizerManager.clearSystemCaches(context)
                    action == "flush" -> OptimizerManager.flushFilesystem()
                    action == "restore" -> OptimizerManager.oneTapRestore(context)
                    action.startsWith("governor:") ->
                        OptimizerManager.applyCpuGovernor(context, action.removePrefix("governor:"))
                    action.startsWith("compile:") -> {
                        val output = OptimizerManager.compilePackage(action.removePrefix("compile:"))
                        compileOutput = output
                        output != null
                    }
                    else -> false
                }
            }
            busy = false
            if (action.startsWith("governor:")) {
                currentGovernor = OptimizerManager.currentCpuGovernor()
            }
            if (action == "trim" || action == "flush" || action == "restore") {
                activeProfile = OptimizerManager.getActiveProfile(context)
            }
            if (!action.startsWith("compile:")) {
                record(
                    if (outcome) "Done." else
                        "The device refused that, or the shell is not running."
                )
            } else {
                record(compileOutput?.let { "dexopt: ${it.ifBlank { "no output" }}" }
                    ?: "The device refused the compile, or the shell is not running.")
            }
            Toast.makeText(
                context,
                if (outcome) "Done" else "Not applied",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("System Tuning & Optimizer")
                        Text(
                            "Live readings from the kernel. Only controls this phone supports are offered.",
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
                    TextButton(
                        enabled = !busy,
                        onClick = { confirmingAction = "restore" }
                    ) {
                        Text("Restore")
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
            SlidingPillTabBar(
                tabs = listOf("Overview", "Profiles", "Tweaks", "Hardware"),
                selectedIndex = selectedMainTab,
                onTabSelected = { selectedMainTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            if (busy) {
                LinearWavyProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )
            }

            result?.let { message ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = OmniShapes.CardCompact,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { result = null },
                            modifier = Modifier.size(20.dp)
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Dismiss", modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPadding + 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (selectedMainTab == 0) {
                item { SectionHeader("DASHBOARD") }
            item {
                val hot = snapshot?.thermal?.hottestC ?: 0f
                if (hot >= 45f) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = MaterialTheme.shapes.extraLarge
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Thermostat, contentDescription = null)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "Thermal warning: ${oneDecimal(hot)} °C. The phone is throttling; a gaming profile will not override that.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
            item {
                DashboardCard(
                    snapshot = snapshot,
                    cpuHistory = cpuHistory,
                    gpuHistory = gpuHistory,
                    ramHistory = ramHistory,
                    thermalHistory = thermalHistory,
                    batteryHistory = batteryHistory
                )
            }

            item { SectionHeader("ADVANCED TUNING SUITE") }
            item {
                AxeronRyTuneSuiteCard(onFeedback = { msg -> record(msg) })
            }

            item { SectionHeader("OPTIMIZATION SCORE") }
            scoreReport?.let { rep ->
                item {
                    val animatedScore by animateFloatAsState(
                        targetValue = rep.overallScore / 100f,
                        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
                        label = "scoreProgress"
                    )
                    Card(
                        shape = OmniShapes.Card,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val scoreColor = when {
                                    rep.overallScore >= 80 -> OmniDesignTokens.colors.success
                                    rep.overallScore >= 55 -> OmniDesignTokens.colors.warning
                                    else -> MaterialTheme.colorScheme.error
                                }
                                Box(
                                    modifier = Modifier.size(64.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        progress = { animatedScore.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxSize(),
                                        color = scoreColor,
                                        trackColor = scoreColor.copy(alpha = 0.18f),
                                        strokeWidth = 6.dp
                                    )
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            "${rep.overallScore}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Black,
                                            color = scoreColor
                                        )
                                        Text(
                                            rep.statusLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 8.sp,
                                            color = scoreColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            "Optimization Score",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        rep.previousScore?.let { prev ->
                                            val delta = rep.overallScore - prev
                                            Surface(
                                                shape = CircleShape,
                                                color = if (delta >= 0) OmniDesignTokens.colors.success.copy(alpha = 0.16f)
                                                else MaterialTheme.colorScheme.errorContainer
                                            ) {
                                                Text(
                                                    if (delta >= 0) "+$delta" else "$delta",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (delta >= 0) OmniDesignTokens.colors.success else MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        "Tap to optimize System, Bloatware, Battery & Memory",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    enabled = !optimizingAll && !busy,
                                    onClick = {
                                        optimizingAll = true
                                        scope.launch {
                                            val optResult = runCatching {
                                                DeviceOptimizations.runOptimizeAll(context)
                                            }.getOrNull()
                                            optimizingAll = false
                                            if (optResult != null) {
                                                scoreReport = optResult.report.copy(previousScore = optResult.beforeScore)
                                                appendHistorySample(scoreHistory, optResult.afterScore.toFloat())
                                                featureStates = DeviceOptimizations.loadStates(context)
                                                val deltaStr = when {
                                                    optResult.delta > 0 -> "+${optResult.delta}"
                                                    optResult.delta < 0 -> "${optResult.delta}"
                                                    else -> "no change"
                                                }
                                                val msg = buildString {
                                                    append("Optimize All: ${optResult.beforeScore} -> ${optResult.afterScore} ($deltaStr)")
                                                    if (optResult.appliedActions.isNotEmpty()) {
                                                        append(" • Applied: ${optResult.appliedActions.joinToString(", ")}")
                                                    }
                                                    if (optResult.skippedActions.isNotEmpty()) {
                                                        append(" • Skipped: ${optResult.skippedActions.joinToString(", ")}")
                                                    }
                                                }
                                                record(msg)
                                                Toast.makeText(
                                                    context,
                                                    if (optResult.appliedActions.isNotEmpty()) {
                                                        "Optimized (${optResult.appliedActions.size} applied, ${optResult.beforeScore} -> ${optResult.afterScore})"
                                                    } else {
                                                        "Nothing applied — start Shizuku or Root"
                                                    },
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            } else {
                                                record("Optimize All failed unexpectedly.")
                                                Toast.makeText(context, "Optimize All failed", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    if (optimizingAll) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (optimizingAll) "Optimizing..." else "Optimize All")
                                }
                            }
                            LinearWavyProgressIndicator(
                                progress = { animatedScore.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                            )
                            if (scoreHistory.size >= 2) {
                                SparklineCanvas(
                                    samples = scoreHistory.toList(),
                                    lineColor = MaterialTheme.colorScheme.primary,
                                    maxScale = 100f,
                                    autoScale = true,
                                    minSpan = 5f,
                                    modifier = Modifier.fillMaxWidth().height(26.dp)
                                )
                            }
                            rep.categories.forEach { cat ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${cat.categoryName} (${cat.score}/100)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        Text(cat.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    LinearWavyProgressIndicator(
                                        progress = { (cat.score / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)
                                    )
                                }
                            }
                            if (rep.recommendations.isNotEmpty()) {
                                rep.recommendations.forEach { rec ->
                                    Text("• $rec", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = OmniShapes.Card,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Hardware-Aware Presets", fontWeight = FontWeight.Bold)
                                Text(
                                    "Tap a preset to inspect exact kernel & system changes before applying.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HardwareAwareProfile.entries.forEach { hp ->
                                Surface(
                                    shape = OmniShapes.CardCompact,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .widthIn(min = 148.dp, max = 190.dp)
                                        .clickable {
                                            scope.launch {
                                                previewHardwareProfile = DeviceOptimizations.previewHardwareProfile(context, hp)
                                            }
                                        }
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(hp.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                        Text(hp.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            } // end Overview score card

            if (selectedMainTab == 1) {
                item {
                    SectionHeader("HARDWARE-AWARE PRESETS")
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HardwareAwareProfile.entries.forEach { preset ->
                            Surface(
                                modifier = Modifier
                                    .width(210.dp)
                                    .clickable(enabled = !busy) {
                                        scope.launch {
                                            previewHardwareProfile = DeviceOptimizations.previewHardwareProfile(context, preset)
                                        }
                                    },
                                shape = OmniShapes.CardCompact,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(preset.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        preset.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (selectedMainTab == 2) {
            item { SectionHeader("DEVICE OPTIMIZATION FEATURES") }
            val allCategoryItems = featureStates.filter { it.spec.category == selectedCategory }
            val unsupportedCount = allCategoryItems.count { !it.supported }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OptimizationCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.title) }
                            )
                        }
                    }
                    if (unsupportedCount > 0) {
                        FilterChip(
                            selected = showUnsupportedTweaks,
                            onClick = { showUnsupportedTweaks = !showUnsupportedTweaks },
                            label = {
                                Text(
                                    if (showUnsupportedTweaks) "Hiding unsupported: OFF ($unsupportedCount shown)"
                                    else "Show unsupported ($unsupportedCount)"
                                )
                            }
                        )
                    }
                }
            }
            val categoryItems = if (showUnsupportedTweaks) allCategoryItems else allCategoryItems.filter { it.supported }
            items(categoryItems.size) { idx ->
                val state = categoryItems[idx]
                val exec = featureFeedback[state.spec.id]
                val safetyColor = when (state.spec.safety) {
                    SafetyLevel.SAFE -> OmniDesignTokens.colors.success
                    SafetyLevel.MODERATE -> OmniDesignTokens.colors.warning
                    SafetyLevel.ADVANCED -> MaterialTheme.colorScheme.error
                }
                Card(
                    shape = OmniShapes.Card,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(state.spec.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(shape = CircleShape, color = safetyColor.copy(alpha = 0.14f)) {
                                    Text(
                                        state.spec.safety.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = safetyColor,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                                    Text(
                                        state.spec.privilege.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(state.spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(
                            shape = OmniShapes.CardCompact,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest
                        ) {
                            Text(
                                "Current: ${exec?.currentValue ?: state.currentValue} · ${state.compatibilityNote}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        AnimatedVisibility(visible = exec != null) {
                            exec?.let { res ->
                                Text(
                                    if (res.success) res.message else "${res.message} (${res.errorDetails ?: ""})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (res.success) OmniDesignTokens.colors.success else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.spec.applyCommand != null) {
                                Button(
                                    enabled = state.supported && !busy,
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            val r = DeviceOptimizations.executeFeature(context, state.spec, reset = false)
                                            featureFeedback = featureFeedback + (state.spec.id to r)
                                            val updated = DeviceOptimizations.evaluateOptimizationScore(context)
                                            scoreReport = updated
                                            appendHistorySample(scoreHistory, updated.overallScore.toFloat())
                                            busy = false
                                        }
                                    }
                                ) { Text("Apply") }
                            }
                            if (state.spec.resetCommand != null) {
                                OutlinedButton(
                                    enabled = state.supported && !busy,
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            val r = DeviceOptimizations.executeFeature(context, state.spec, reset = true)
                                            featureFeedback = featureFeedback + (state.spec.id to r)
                                            val updated = DeviceOptimizations.evaluateOptimizationScore(context)
                                            scoreReport = updated
                                            appendHistorySample(scoreHistory, updated.overallScore.toFloat())
                                            busy = false
                                        }
                                    }
                                ) { Text("Reset") }
                            }
                        }
                    }
                }
            }
            } // end Tweaks tab

            if (selectedMainTab == 1) {
            item { SectionHeader("PERFORMANCE PROFILES") }
            items(PerformanceProfile.entries.size) { index ->
                val profile = PerformanceProfile.entries[index]
                val selected = activeProfile == profile
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (activeProfile != profile) confirmingProfile = profile },
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { if (activeProfile != profile) confirmingProfile = profile }
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                profile.title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                profile.desc,
                                fontSize = 13.sp,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (profile == PerformanceProfile.CUSTOM) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Animation scale: ${oneDecimal(customScale)}x",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Slider(
                                    value = customScale,
                                    onValueChange = {
                                        customScale = (it * 10).toInt() / 10f
                                        OptimizerManager.setCustomScale(context, customScale)
                                    },
                                    valueRange = 0f..1.5f,
                                    steps = 14
                                )
                            }
                        }
                    }
                }
            }

            item { SectionHeader("GAMING CENTER") }
            item {
                Card(shape = MaterialTheme.shapes.extraLarge) {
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
                                Text("Game detection", fontWeight = FontWeight.Bold)
                                Text(
                                    "Applies a game's profile when it comes to the front and restores the previous one when you leave.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = gameDetection,
                                onCheckedChange = {
                                    gameDetection = it
                                    OptimizerManager.setGameDetectionEnabled(context, it)
                                }
                            )
                        }

                        if (games.isEmpty()) {
                            Text(
                                "No installed app is marked as a game on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        games.forEach { (packageName, label) ->
                            GameRow(
                                label = label,
                                packageName = packageName,
                                profile = gameProfiles[packageName],
                                enabled = gameDetection
                            ) { chosen ->
                                OptimizerManager.setGameProfile(context, packageName, chosen)
                                gameProfiles = OptimizerManager.getGameProfiles(context)
                            }
                        }
                    }
                }
            }
            } // end Profiles tab

            if (selectedMainTab == 3) {
            item { SectionHeader("CPU & GPU") }
            item {
                Card(
                    shape = OmniShapes.Card,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val cpu = snapshot?.cpu
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OptimizerTelemetryTile(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.Memory,
                                label = "CPU Load",
                                value = cpu?.let { "${it.usagePercent}%" } ?: "—",
                                accentColor = MaterialTheme.colorScheme.primary,
                                samples = cpuHistory.toList(),
                                maxScale = 100f,
                                autoScale = true,
                                minSpan = 10f,
                                footer = cpu?.let {
                                    if (it.cores.isEmpty()) "No cpufreq"
                                    else "${it.cores.size} cores · ${it.minMhz}–${it.maxMhz} MHz"
                                } ?: "Sampling…"
                            )
                            val gpu = snapshot?.gpu
                            OptimizerTelemetryTile(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.Speed,
                                label = "GPU",
                                value = gpu?.currentMhz?.let { "$it MHz" } ?: "—",
                                accentColor = OmniDesignTokens.colors.success,
                                samples = gpuHistory.toList(),
                                maxScale = gpu?.maxMhz?.toFloat() ?: 100f,
                                autoScale = true,
                                minSpan = 15f,
                                footer = listOfNotNull(
                                    gpu?.maxMhz?.let { "max $it MHz" },
                                    gpu?.governor,
                                    gpu?.busyPercent?.let { "$it% busy" }
                                ).joinToString(" · ").ifEmpty { "Kernel telemetry" }
                            )
                        }

                        HorizontalDivider()

                        Text("CPU Governor", fontWeight = FontWeight.Bold)
                        Text(
                            if (governors.isEmpty()) {
                                "This kernel does not expose scaling_governor."
                            } else {
                                "Current: ${currentGovernor ?: "unknown"} (writing usually requires root)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (governors.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                governors.forEach { governor ->
                                    val isCurrent = governor == currentGovernor
                                    if (isCurrent) {
                                        FilledTonalButton(
                                            onClick = { confirmingAction = "governor:$governor" },
                                            enabled = !busy
                                        ) { Text("$governor ✓") }
                                    } else {
                                        OutlinedButton(
                                            onClick = { confirmingAction = "governor:$governor" },
                                            enabled = !busy
                                        ) { Text(governor) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { SectionHeader("MEMORY MANAGER") }
            item { MemoryCard(snapshot?.memory, ramHistory) }
            item {
                val mem = snapshot?.memory
                Card(
                    shape = OmniShapes.Card,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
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
                            Text("Reclaim & Cache Trim", fontWeight = FontWeight.Bold)
                            mem?.let {
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                                    Text(
                                        "${gigabytes(it.availableKb)} free (${100 - it.usedPercent}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            "Trim asks Android to drop rebuildable caches. Flush writes syncs dirty buffers safely without killing cached apps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { confirmingAction = "trim" },
                                enabled = !busy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Trim caches")
                            }
                            OutlinedButton(
                                onClick = { confirmingAction = "flush" },
                                enabled = !busy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Flush writes")
                            }
                        }
                    }
                }
            }

            item { SectionHeader("THERMAL & BATTERY") }
            item { ThermalBatteryCard(snapshot, thermalHistory, batteryHistory) }

            item { SectionHeader("ADVANCED") }
            item {
                Card(
                    shape = OmniShapes.Card,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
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
                            Text("Benchmark", fontWeight = FontWeight.Bold)
                            val currBench = lastBenchmark
                            val prevBench = previousBenchmark
                            if (currBench != null && prevBench != null) {
                                val delta = currBench - prevBench
                                Surface(
                                    shape = CircleShape,
                                    color = if (delta >= 0) OmniDesignTokens.colors.success.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        if (delta >= 0) "+$delta KiB/s" else "$delta KiB/s",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (delta >= 0) OmniDesignTokens.colors.success else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            "Two seconds of in-app SHA-256 throughput to compare profiles on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (benchmarkHistory.size >= 2) {
                            SparklineCanvas(
                                samples = benchmarkHistory.toList(),
                                lineColor = MaterialTheme.colorScheme.primary,
                                maxScale = null,
                                autoScale = true,
                                minSpan = 500f,
                                modifier = Modifier.fillMaxWidth().height(28.dp)
                            )
                        }
                        Text(
                            buildString {
                                append("Last: ${lastBenchmark?.let { "$it KiB/s" } ?: "not run"}")
                                previousBenchmark?.let { append(" · previous: $it KiB/s") }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    val run = OptimizerManager.runBenchmark(context)
                                    previousBenchmark = OptimizerManager.previousBenchmark(context)
                                    lastBenchmark = run.scoreKiBps
                                    appendHistorySample(benchmarkHistory, run.scoreKiBps.toFloat())
                                    busy = false
                                    record("Benchmark: ${run.scoreKiBps} KiB/s")
                                }
                            },
                            enabled = !busy
                        ) { Text(if (busy) "Running…" else "Run benchmark") }
                    }
                }
            }

            item {
                Card(
                    shape = OmniShapes.Card,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Restore Everything",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    "Reverts animation scales, CPU governor, and returns to the balanced profile in one tap.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                        Button(
                            onClick = { confirmingAction = "restore" },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("One-Tap Restore Everything", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item {
                Card(
                    shape = OmniShapes.Card,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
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
                            Text("Compatibility Checker", fontWeight = FontWeight.Bold)
                            FilledTonalButton(onClick = {
                                showCompatibility = !showCompatibility
                                if (showCompatibility && compatibility.isEmpty()) {
                                    scope.launch {
                                        compatibility = OptimizerManager.compatibility(context)
                                    }
                                }
                            }) { Text(if (showCompatibility) "Hide" else "Run Check") }
                        }
                        AnimatedVisibility(
                            visible = showCompatibility,
                            enter = expandVertically(tween(320)) + fadeIn(tween(260)),
                            exit = shrinkVertically(tween(240)) + fadeOut(tween(180))
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val supportedCount = compatibility.count { it.supported }
                                val totalCount = compatibility.size.coerceAtLeast(1)
                                val passRatio by animateFloatAsState(
                                    targetValue = if (compatibility.isEmpty()) 0f else supportedCount.toFloat() / totalCount,
                                    animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                                    label = "compatPassRatio"
                                )
                                if (compatibility.isNotEmpty()) {
                                    Text(
                                        "$supportedCount of ${compatibility.size} capabilities supported",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    LinearWavyProgressIndicator(
                                        progress = { passRatio },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                                    )
                                }
                                compatibility.forEachIndexed { idx, check ->
                                    var rowVisible by remember(check.label) { mutableStateOf(false) }
                                    LaunchedEffect(showCompatibility, check.label) {
                                        if (showCompatibility) {
                                            delay(idx * 45L)
                                            rowVisible = true
                                        }
                                    }
                                    AnimatedVisibility(
                                        visible = rowVisible,
                                        enter = expandVertically(tween(220)) + fadeIn(tween(220))
                                    ) {
                                        val iconScale by animateFloatAsState(
                                            targetValue = if (rowVisible) 1f else 0.6f,
                                            animationSpec = tween(260),
                                            label = "compatIcon$idx"
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                if (check.supported) Icons.Outlined.CheckCircle
                                                else Icons.Outlined.RemoveCircleOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp).scale(iconScale),
                                                tint = if (check.supported) OmniDesignTokens.colors.success
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text(check.label, style = MaterialTheme.typography.bodyMedium)
                                                Text(
                                                    check.note,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                val entries = remember(showHistory, result) { OptimizerManager.history(context) }
                Card(
                    shape = OmniShapes.Card,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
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
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Optimisation History", fontWeight = FontWeight.Bold)
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                                    Text(
                                        "${entries.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            TextButton(onClick = { showHistory = !showHistory }) {
                                Text(if (showHistory) "Hide" else "Show")
                            }
                        }
                        AnimatedVisibility(
                            visible = showHistory,
                            enter = expandVertically(tween(260)) + fadeIn(tween(220)),
                            exit = shrinkVertically(tween(200)) + fadeOut(tween(160))
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (entries.isEmpty()) {
                                    Text(
                                        "Nothing applied yet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    entries.take(15).forEach { entry ->
                                        Surface(
                                            shape = OmniShapes.CardCompact,
                                            color = MaterialTheme.colorScheme.surfaceContainerLow
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    entry.text,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    OptimizerManager.formatTime(entry.at),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = OmniShapes.Card,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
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
                            Text("Compile App (dexopt)", fontWeight = FontWeight.Bold)
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                                Text(
                                    "speed-profile",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            "Pre-compiles an installed package with Android's speed-profile filter to speed up cold launches without clearing app data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = compileTarget,
                            onValueChange = { compileTarget = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Package name") },
                            placeholder = { Text("com.example.app") },
                            trailingIcon = {
                                if (compileTarget.isNotEmpty()) {
                                    IconButton(onClick = { compileTarget = "" }) {
                                        Icon(Icons.Outlined.Close, contentDescription = "Clear package")
                                    }
                                }
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val quickPkgs = listOf(context.packageName) + games.take(3).map { it.first }
                            quickPkgs.distinct().forEach { pkg ->
                                FilterChip(
                                    selected = compileTarget.trim() == pkg,
                                    onClick = { compileTarget = pkg },
                                    label = { Text(pkg.substringAfterLast('.'), fontSize = 11.sp) }
                                )
                            }
                        }
                        Button(
                            onClick = { confirmingAction = "compile:${compileTarget.trim()}" },
                            enabled = !busy &&
                                compileTarget.trim().matches(OPTIMIZER_PACKAGE_REGEX),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (busy) "Working…" else "Compile app") }
                    }
                }
            }

            } // end Hardware tab
            }
        }
    }

    previewHardwareProfile?.let { preview ->
        AlertDialog(
            onDismissRequest = { previewHardwareProfile = null },
            title = { Text("Preview: ${preview.profile.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(preview.profile.subtitle, style = MaterialTheme.typography.bodySmall)
                    preview.changes.forEach { ch ->
                        Text(
                            "${ch.featureTitle}: ${ch.previousValue} -> ${ch.nextValue}" +
                                if (!ch.supported) " (${ch.note})" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ch.supported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val target = preview
                    previewHardwareProfile = null
                    scope.launch {
                        busy = true
                        val (ok, total) = DeviceOptimizations.applyHardwareProfile(context, target)
                        featureStates = DeviceOptimizations.loadStates(context)
                        scoreReport = DeviceOptimizations.evaluateOptimizationScore(context)
                        busy = false
                        Toast.makeText(context, "Applied $ok/$total supported changes", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Apply Supported") }
            },
            dismissButton = {
                TextButton(onClick = { previewHardwareProfile = null }) { Text("Cancel") }
            }
        )
    }

    confirmingProfile?.let { profile ->
        AlertDialog(
            onDismissRequest = { confirmingProfile = null },
            title = { Text("Apply ${profile.title}?") },
            text = {
                Text(
                    "Animation scales are changed and the platform power mode is asked for. The previous values are stored so one-tap restore can put them back. Results vary by device."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmingProfile = null
                    scope.launch {
                        busy = true
                        val ok = withContext(Dispatchers.IO) {
                            OptimizerManager.applyProfile(context, profile)
                        }
                        busy = false
                        activeProfile = OptimizerManager.getActiveProfile(context)
                        record(if (ok) "${profile.title} applied." else "The device refused part of that profile.")
                    }
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingProfile = null }) { Text("Cancel") }
            }
        )
    }

    confirmingAction?.let { action ->
        val title = when {
            action == "trim" -> "Trim system caches?"
            action == "flush" -> "Flush pending writes?"
            action == "restore" -> "Restore the original settings?"
            action.startsWith("governor:") -> "Change the CPU governor?"
            action.startsWith("compile:") -> "Compile this app?"
            else -> "Continue?"
        }
        val message = when {
            action == "trim" -> "Android decides which cached files can go. Anything it drops is rebuilt on demand, so the next launch of an app may be slower."
            action == "flush" -> "Waits for the filesystem to finish its pending writes. It does not free memory."
            action == "restore" -> "The stored animation scales and governor are written back, and the balanced profile is selected."
            action.startsWith("governor:") -> "Every core is set to ${action.removePrefix("governor:")}. This is a kernel setting: if the phone becomes unstable, restore and reboot."
            action.startsWith("compile:") -> "Runs dexopt for ${action.removePrefix("compile:")}. This can take a minute and does not clear app data."
            else -> ""
        }
        AlertDialog(
            onDismissRequest = { confirmingAction = null },
            title = { Text(title) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingAction = null
                    runAction(action)
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingAction = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = OmniTokens.brandPrimary()
    )
}

/** Every live number the kernel publishes, in one Home-style telemetry dashboard card. */
@Composable
private fun DashboardCard(
    snapshot: SystemSnapshot?,
    cpuHistory: List<Float>,
    gpuHistory: List<Float>,
    ramHistory: List<Float>,
    thermalHistory: List<Float>,
    batteryHistory: List<Float>
) {
    val successColor = OmniDesignTokens.colors.success
    val warningColor = OmniDesignTokens.colors.warning
    Card(
        shape = OmniShapes.Card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (snapshot == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Reading the kernel…", style = MaterialTheme.typography.bodySmall)
                }
                return@Column
            }

            val cpu = snapshot.cpu
            val gpu = snapshot.gpu
            val memory = snapshot.memory
            val thermal = snapshot.thermal
            val battery = snapshot.battery

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptimizerTelemetryTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Memory,
                    label = "CPU",
                    value = "${cpu.usagePercent}%",
                    accentColor = MaterialTheme.colorScheme.primary,
                    samples = cpuHistory,
                    maxScale = 100f,
                    autoScale = true,
                    minSpan = 10f,
                    footer = if (cpu.cores.isEmpty()) "no cpufreq"
                    else "${cpu.cores.size} cores · ${cpu.minMhz}–${cpu.maxMhz} MHz"
                )
                OptimizerTelemetryTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Speed,
                    label = "GPU",
                    value = gpu.currentMhz?.let { "$it MHz" } ?: "—",
                    accentColor = successColor,
                    samples = gpuHistory,
                    maxScale = gpu.maxMhz?.toFloat() ?: 100f,
                    autoScale = true,
                    minSpan = 15f,
                    footer = listOfNotNull(
                        gpu.maxMhz?.let { "max $it" },
                        gpu.busyPercent?.let { "$it% busy" }
                    ).joinToString(" · ").ifEmpty { gpu.governor ?: "Kernel" }
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptimizerTelemetryTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Storage,
                    label = "RAM",
                    value = "${memory.usedPercent}%",
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    samples = ramHistory,
                    maxScale = 100f,
                    autoScale = true,
                    minSpan = 4f,
                    footer = "${gigabytes(memory.usedKb)} / ${gigabytes(memory.totalKb)}"
                )
                OptimizerTelemetryTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Thermostat,
                    label = "Thermal",
                    value = thermal.hottestC?.let { "${oneDecimal(it)} °C" } ?: "—",
                    accentColor = warningColor,
                    samples = thermalHistory,
                    maxScale = 70f,
                    autoScale = true,
                    minSpan = 0.4f,
                    footer = "Status: ${thermalStatus(thermal.status)}"
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptimizerTelemetryTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.BatteryChargingFull,
                    label = "Battery",
                    value = if (battery.level >= 0) "${battery.level}%" else "—",
                    accentColor = successColor,
                    samples = batteryHistory,
                    maxScale = 100f,
                    autoScale = true,
                    minSpan = 2f,
                    footer = listOfNotNull(
                        if (battery.charging) "charging" else "on battery",
                        battery.currentMa?.let { "$it mA" }
                    ).joinToString(" · ")
                )
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = OmniShapes.CardCompact,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text("Uptime", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(
                            formatUptime(snapshot.uptimeMillis),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "since last boot",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OptimizerTelemetryTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    value: String,
    accentColor: Color,
    samples: List<Float>,
    maxScale: Float?,
    autoScale: Boolean = false,
    minSpan: Float = 1f,
    footer: String
) {
    Surface(
        modifier = modifier,
        shape = OmniShapes.CardCompact,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                    Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(4.dp))
                Text(value, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = accentColor, maxLines = 1)
            }
            if (samples.size >= 2) {
                SparklineCanvas(
                    samples = samples,
                    lineColor = accentColor,
                    maxScale = maxScale,
                    autoScale = autoScale,
                    minSpan = minSpan,
                    modifier = Modifier.fillMaxWidth().height(24.dp)
                )
            } else {
                Box(modifier = Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.CenterStart) {
                    Box(modifier = Modifier.fillMaxWidth().height(2.dp).clip(CircleShape).background(accentColor.copy(alpha = 0.3f)))
                }
            }
            Text(footer, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MemoryCard(memory: MemoryState?, ramHistory: List<Float>) {
    Card(
        shape = OmniShapes.Card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (memory == null) {
                Text("Reading /proc/meminfo…", style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("RAM (${memory.usedPercent}%)", fontWeight = FontWeight.Bold)
                Text(
                    "${gigabytes(memory.usedKb)} / ${gigabytes(memory.totalKb)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            LinearWavyProgressIndicator(
                progress = { (memory.usedPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
            )
            if (ramHistory.size >= 2) {
                SparklineCanvas(
                    samples = ramHistory,
                    lineColor = MaterialTheme.colorScheme.tertiary,
                    maxScale = 100f,
                    autoScale = true,
                    minSpan = 4f,
                    modifier = Modifier.fillMaxWidth().height(24.dp)
                )
            }
            Text(
                "${gigabytes(memory.availableKb)} available",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text("Swap / ZRAM", fontWeight = FontWeight.Bold)
            val swapUsed = memory.swapTotalKb - memory.swapFreeKb
            Text(
                if (memory.swapTotalKb <= 0) "No swap on this device."
                else "${gigabytes(swapUsed)} of ${gigabytes(memory.swapTotalKb)} swap in use",
                style = MaterialTheme.typography.bodySmall
            )
            memory.zramUsedKb?.let { used ->
                Text(
                    "zram0: ${gigabytes(used)} compressed" +
                        (memory.zramOriginalKb?.let { " · ${gigabytes(it)} original" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text("Memory Pressure", fontWeight = FontWeight.Bold)
            Text(
                memory.pressurePercent?.let {
                    "${oneDecimal(it)}% of the last 10 s was spent stalled on memory"
                } ?: "Not published by this kernel (/proc/pressure missing).",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun ThermalBatteryCard(
    snapshot: SystemSnapshot?,
    thermalHistory: List<Float>,
    batteryHistory: List<Float>
) {
    val warningColor = OmniDesignTokens.colors.warning
    val successColor = OmniDesignTokens.colors.success
    Card(
        shape = OmniShapes.Card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (snapshot == null) {
                Text("Reading sensors…", style = MaterialTheme.typography.bodySmall)
                return@Column
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptimizerTelemetryTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Thermostat,
                    label = "Thermal",
                    value = snapshot.thermal.hottestC?.let { "${oneDecimal(it)} °C" } ?: "—",
                    accentColor = warningColor,
                    samples = thermalHistory,
                    maxScale = 70f,
                    autoScale = true,
                    minSpan = 0.4f,
                    footer = "Status: ${thermalStatus(snapshot.thermal.status)}"
                )
                OptimizerTelemetryTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.BatteryChargingFull,
                    label = "Battery",
                    value = if (snapshot.battery.level >= 0) "${snapshot.battery.level}%" else "—",
                    accentColor = successColor,
                    samples = batteryHistory,
                    maxScale = 100f,
                    autoScale = true,
                    minSpan = 2f,
                    footer = listOfNotNull(
                        if (snapshot.battery.charging) "charging" else "discharging",
                        snapshot.battery.currentMa?.let { "$it mA" }
                    ).joinToString(" · ")
                )
            }

            if (snapshot.thermal.zones.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    snapshot.thermal.zones.forEach { (zone, celsius) ->
                        Surface(
                            shape = OmniShapes.CardCompact,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Text(
                                "$zone: ${oneDecimal(celsius)} °C",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            val battery = snapshot.battery
            Text(
                listOfNotNull(
                    battery.temperatureC?.let { "Battery ${oneDecimal(it)} °C" },
                    batteryHealth(battery.health),
                    battery.currentMa?.let { "$it mA" }
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GameRow(
    label: String,
    packageName: String,
    profile: PerformanceProfile?,
    enabled: Boolean,
    onPick: (PerformanceProfile?) -> Unit
) {
    var open by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                packageName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            TextButton(onClick = { open = true }, enabled = enabled) {
                Text(profile?.title ?: "No profile")
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text("No profile") },
                    onClick = { open = false; onPick(null) }
                )
                PerformanceProfile.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.title) },
                        onClick = { open = false; onPick(option) }
                    )
                }
            }
        }
    }
}

private fun gigabytes(kb: Long): String =
    String.format(Locale.US, "%.1f GB", kb / 1024.0 / 1024.0)

private fun oneDecimal(value: Float): String =
    String.format(Locale.US, "%.1f", value)

private fun formatUptime(millis: Long): String {
    val hours = millis / 3_600_000
    val minutes = (millis % 3_600_000) / 60_000
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}

private fun thermalStatus(status: Int): String = when (status) {
    0 -> "none"
    1 -> "light"
    2 -> "moderate"
    3 -> "severe"
    4 -> "critical"
    5 -> "emergency"
    6 -> "shutdown"
    else -> "unknown"
}

private fun batteryHealth(health: Int): String = when (health) {
    android.os.BatteryManager.BATTERY_HEALTH_GOOD -> "health good"
    android.os.BatteryManager.BATTERY_HEALTH_OVERHEAT -> "overheating"
    android.os.BatteryManager.BATTERY_HEALTH_DEAD -> "health dead"
    android.os.BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "over voltage"
    android.os.BatteryManager.BATTERY_HEALTH_COLD -> "too cold"
    android.os.BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "health failure"
    else -> "health unknown"
}

private val OPTIMIZER_PACKAGE_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")
}
