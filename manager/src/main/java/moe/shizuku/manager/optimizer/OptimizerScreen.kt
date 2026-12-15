package moe.shizuku.manager.optimizer

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    LaunchedEffect(Unit) {
        activeProfile = withContext(Dispatchers.IO) { OptimizerManager.getActiveProfile(context) }
        gameDetection = OptimizerManager.isGameDetectionEnabled(context)
        customScale = OptimizerManager.getCustomScale(context)
        lastBenchmark = OptimizerManager.lastBenchmark(context)?.scoreKiBps
        previousBenchmark = OptimizerManager.previousBenchmark(context)
        withContext(Dispatchers.IO) {
            games = OptimizerManager.installedGames(context)
            governors = OptimizerManager.availableCpuGovernors()
            currentGovernor = OptimizerManager.currentCpuGovernor()
        }
        gameProfiles = OptimizerManager.getGameProfiles(context)
        scoreReport = DeviceOptimizations.evaluateOptimizationScore(context)
        featureStates = DeviceOptimizations.loadStates(context)
    }

    // The dashboard is a live reading, not a snapshot from when the screen opened: the numbers
    // are only worth showing if they answer what the phone is doing now.
    LaunchedEffect(Unit) {
        while (true) {
            snapshot = SystemStats.snapshot(context)
            delay(1_500)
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
                        Text("Axeron Gaming & CPU Optimizer")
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
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
            item { DashboardCard(snapshot) }

            item { SectionHeader("OPTIMIZATION SCORE & PROFILES") }
            scoreReport?.let { rep ->
                item {
                    Card(shape = MaterialTheme.shapes.extraLarge) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        "Optimization Score: ${rep.overallScore}/100" +
                                            (rep.previousScore?.let { prev ->
                                                val delta = rep.overallScore - prev
                                                if (delta >= 0) " (+$delta)" else " ($delta)"
                                            }.orEmpty()),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text("Measured across System, Bloatware, Battery & Memory", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        scoreReport = DeviceOptimizations.evaluateOptimizationScore(context)
                                    }
                                }) { Text("Re-check") }
                            }
                            rep.categories.forEach { cat ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${cat.categoryName} (${cat.score}/100)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        Text(cat.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    LinearProgressIndicator(progress = { cat.score / 100f }, modifier = Modifier.fillMaxWidth())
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
                Card(shape = MaterialTheme.shapes.extraLarge) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Hardware-Aware Presets (Inspect Before Applying)", fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HardwareAwareProfile.entries.forEach { hp ->
                                FilledTonalButton(onClick = {
                                    scope.launch {
                                        previewHardwareProfile = DeviceOptimizations.previewHardwareProfile(context, hp)
                                    }
                                }) {
                                    Text(hp.title)
                                }
                            }
                        }
                    }
                }
            }

            item { SectionHeader("DEVICE OPTIMIZATION FEATURES") }
            item {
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
            }
            val categoryItems = featureStates.filter { it.spec.category == selectedCategory }
            items(categoryItems.size) { idx ->
                val state = categoryItems[idx]
                val exec = featureFeedback[state.spec.id]
                Card(shape = MaterialTheme.shapes.extraLarge) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(state.spec.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(
                                "${state.spec.safety.label} • ${state.spec.privilege.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(state.spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "Current: ${exec?.currentValue ?: state.currentValue} · ${state.compatibilityNote}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        exec?.let { res ->
                            Text(
                                if (res.success) res.message else "${res.message} (${res.errorDetails ?: ""})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (res.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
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
                                            scoreReport = DeviceOptimizations.evaluateOptimizationScore(context)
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
                                            scoreReport = DeviceOptimizations.evaluateOptimizationScore(context)
                                            busy = false
                                        }
                                    }
                                ) { Text("Reset") }
                            }
                        }
                    }
                }
            }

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

            item { SectionHeader("CPU & GPU") }
            item {
                Card(shape = MaterialTheme.shapes.extraLarge) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("CPU governor", fontWeight = FontWeight.Bold)
                        Text(
                            if (governors.isEmpty()) {
                                "This kernel does not expose scaling_governor."
                            } else {
                                "Current: ${currentGovernor ?: "unknown"}. Writing a governor usually needs root."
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
                                    OutlinedButton(
                                        onClick = { confirmingAction = "governor:$governor" },
                                        enabled = !busy
                                    ) { Text(governor) }
                                }
                            }
                        }

                        HorizontalDivider()

                        val gpu = snapshot?.gpu
                        Text("GPU", fontWeight = FontWeight.Bold)
                        Text(
                            when {
                                gpu?.currentMhz == null -> "No readable GPU frequency on this kernel."
                                else -> buildString {
                                    append("${gpu.currentMhz} MHz")
                                    gpu.maxMhz?.let { append(" of $it MHz") }
                                    gpu.governor?.let { append(" · $it") }
                                    gpu.busyPercent?.let { append(" · $it% busy") }
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { SectionHeader("MEMORY MANAGER") }
            item { MemoryCard(snapshot?.memory) }
            item {
                Card(shape = MaterialTheme.shapes.extraLarge) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Reclaim", fontWeight = FontWeight.Bold)
                        Text(
                            "Trim asks Android to drop cached data it can rebuild. Flushing writes only waits for pending writes to land - dropping the page cache is not offered, because it slows the next launch instead of freeing anything useful.",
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
            item { ThermalBatteryCard(snapshot) }

            item { SectionHeader("ADVANCED") }
            item {
                Card(shape = MaterialTheme.shapes.extraLarge) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Benchmark", fontWeight = FontWeight.Bold)
                        Text(
                            "Two seconds of in-app SHA-256 throughput. It compares this phone with itself before and after a profile, not with other phones.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            buildString {
                                append("Last: ${lastBenchmark?.let { "$it KiB/s" } ?: "not run"}")
                                previousBenchmark?.let { append(" · previous: $it KiB/s") }
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    val run = OptimizerManager.runBenchmark(context)
                                    previousBenchmark = OptimizerManager.previousBenchmark(context)
                                    lastBenchmark = run.scoreKiBps
                                    busy = false
                                    record("Benchmark: ${run.scoreKiBps} KiB/s")
                                }
                            },
                            enabled = !busy
                        ) { Text("Run benchmark") }
                    }
                }
            }

            item {
                Card(shape = MaterialTheme.shapes.extraLarge) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Restore everything", fontWeight = FontWeight.Bold)
                        Text(
                            "Puts the animation scales and the CPU governor back to what they were before this screen changed anything, and returns to the balanced profile.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { confirmingAction = "restore" },
                            enabled = !busy
                        ) { Text("One-tap restore") }
                    }
                }
            }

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
                            Text("Compatibility checker", fontWeight = FontWeight.Bold)
                            TextButton(onClick = {
                                showCompatibility = !showCompatibility
                                if (showCompatibility && compatibility.isEmpty()) {
                                    scope.launch {
                                        compatibility = OptimizerManager.compatibility(context)
                                    }
                                }
                            }) { Text(if (showCompatibility) "Hide" else "Check") }
                        }
                        if (showCompatibility) {
                            compatibility.forEach { check ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        if (check.supported) Icons.Outlined.CheckCircle
                                        else Icons.Outlined.RemoveCircleOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (check.supported) OmniTokens.brandPrimary()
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
                            Text("Optimisation history", fontWeight = FontWeight.Bold)
                            TextButton(onClick = { showHistory = !showHistory }) {
                                Text(if (showHistory) "Hide" else "Show")
                            }
                        }
                        if (showHistory) {
                            val entries = OptimizerManager.history(context)
                            if (entries.isEmpty()) {
                                Text(
                                    "Nothing applied yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            entries.take(15).forEach { entry ->
                                Text(
                                    "${OptimizerManager.formatTime(entry.at)} · ${entry.text}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(shape = MaterialTheme.shapes.extraLarge) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Compile app (dexopt)", fontWeight = FontWeight.Bold)
                        Text(
                            "Compile one installed package with Android's speed-profile filter. Android may recompile it later.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = compileTarget,
                            onValueChange = { compileTarget = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Package name") },
                            placeholder = { Text("com.example.app") }
                        )
                        Button(
                            onClick = { confirmingAction = "compile:${compileTarget.trim()}" },
                            enabled = !busy &&
                                compileTarget.trim().matches(Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (busy) "Working…" else "Compile app") }
                    }
                }
            }

            result?.let { message ->
                item {
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            if (busy) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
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

/** Every live number the kernel publishes, in one card. */
@Composable
private fun DashboardCard(snapshot: SystemSnapshot?) {
    Card(shape = MaterialTheme.shapes.extraLarge) {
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
            StatRow(
                "CPU",
                "${cpu.usagePercent}%",
                buildString {
                    append(
                        if (cpu.cores.isEmpty()) "no cpufreq"
                        else "${cpu.cores.size} cores · ${cpu.minMhz}–${cpu.maxMhz} MHz"
                    )
                    cpu.peakMhz?.let { append(" of $it") }
                    cpu.governor?.let { append(" · $it") }
                }
            )

            val gpu = snapshot.gpu
            StatRow(
                "GPU",
                gpu.currentMhz?.let { "$it MHz" } ?: "—",
                listOfNotNull(
                    gpu.maxMhz?.let { "max $it MHz" },
                    gpu.governor,
                    gpu.busyPercent?.let { "$it% busy" }
                ).joinToString(" · ").ifEmpty { "not published by this kernel" }
            )

            val memory = snapshot.memory
            StatRow(
                "RAM",
                "${memory.usedPercent}%",
                "${gigabytes(memory.usedKb)} of ${gigabytes(memory.totalKb)} used · ${gigabytes(memory.availableKb)} available"
            )

            val thermal = snapshot.thermal
            StatRow(
                "Thermal",
                thermal.hottestC?.let { "${oneDecimal(it)} °C" } ?: "—",
                thermalStatus(thermal.status)
            )

            val battery = snapshot.battery
            StatRow(
                "Battery",
                if (battery.level >= 0) "${battery.level}%" else "—",
                listOfNotNull(
                    battery.temperatureC?.let { "${oneDecimal(it)} °C" },
                    if (battery.charging) "charging" else "on battery",
                    battery.currentMa?.let { "$it mA" }
                ).joinToString(" · ")
            )

            StatRow("Uptime", formatUptime(snapshot.uptimeMillis), "since the last boot")
        }
    }
}

@Composable
private fun StatRow(label: String, value: String, note: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(label, fontWeight = FontWeight.Medium, modifier = Modifier.width(72.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(value, fontWeight = FontWeight.Bold)
            Text(
                note,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MemoryCard(memory: MemoryState?) {
    Card(shape = MaterialTheme.shapes.extraLarge) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (memory == null) {
                Text("Reading /proc/meminfo…", style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            Text("RAM", fontWeight = FontWeight.Bold)
            Text(
                "${gigabytes(memory.usedKb)} used · ${gigabytes(memory.availableKb)} available · ${gigabytes(memory.totalKb)} total",
                style = MaterialTheme.typography.bodySmall
            )
            LinearProgressIndicator(
                progress = memory.usedPercent / 100f,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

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

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            Text("Memory pressure", fontWeight = FontWeight.Bold)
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
private fun ThermalBatteryCard(snapshot: SystemSnapshot?) {
    Card(shape = MaterialTheme.shapes.extraLarge) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (snapshot == null) {
                Text("Reading sensors…", style = MaterialTheme.typography.bodySmall)
                return@Column
            }

            Text("Thermal", fontWeight = FontWeight.Bold)
            Text(
                "Status: ${thermalStatus(snapshot.thermal.status)}",
                style = MaterialTheme.typography.bodySmall
            )
            snapshot.thermal.zones.forEach { (zone, celsius) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        zone,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("${oneDecimal(celsius)} °C", style = MaterialTheme.typography.labelSmall)
                }
            }
            if (snapshot.thermal.zones.isEmpty()) {
                Text(
                    "No readable thermal zone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            val battery = snapshot.battery
            Text("Battery", fontWeight = FontWeight.Bold)
            Text(
                listOfNotNull(
                    if (battery.level >= 0) "${battery.level}%" else null,
                    battery.temperatureC?.let { "${oneDecimal(it)} °C" },
                    if (battery.charging) "charging" else "discharging",
                    batteryHealth(battery.health)
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "Heating and charge speed are the system's to manage; nothing here overrides a thermal limit.",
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
