package moe.shizuku.manager.labs.soundmaster

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.SurroundSound
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.labs.common.LabCapabilityBanner
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.labs.common.PermissionStatus
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.ui.theme.OmniTokens
import java.io.File
import kotlin.math.abs
import kotlin.math.ln

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundMasterScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        SoundMasterEngine.init(context)
    }

    val config by SoundMasterEngine.config.collectAsStateWithLifecycle()
    val spectrum by SoundMasterEngine.spectrum.collectAsStateWithLifecycle()
    val systemStatus by SoundMasterEngine.systemStatus.collectAsStateWithLifecycle()
    val engineLogs by SoundMasterEngine.engineLogs.collectAsStateWithLifecycle()
    val isPlaying by SoundMasterEngine.isAuditionPlaying.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedBandIndex by rememberSaveable { mutableIntStateOf(0) }
    var autoEqQuery by rememberSaveable { mutableStateOf("") }
    var autoEqSourceFilter by rememberSaveable { mutableStateOf("All") }
    var previousAutoEqConfig by remember { mutableStateOf<DspConfig?>(null) }
    var autoEqIndex by remember { mutableStateOf<List<AutoEqIndexEntry>>(emptyList()) }
    var loadingAutoEqIndex by remember { mutableStateOf(false) }
    var autoEqError by remember { mutableStateOf<String?>(null) }
    var autoEqDisplayLimit by rememberSaveable { mutableIntStateOf(120) }
    var applyingAutoEqId by remember { mutableStateOf<String?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showGitHubDialog by remember { mutableStateOf(false) }
    var useGraphicFaders by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 3 && autoEqIndex.isEmpty() && !loadingAutoEqIndex) {
            loadingAutoEqIndex = true
            autoEqError = null
            AutoEqRepository.loadOrFetchIndex(context, forceRefresh = false)
                .onSuccess { autoEqIndex = it }
                .onFailure { autoEqError = it.message ?: "Failed to load AutoEQ catalog" }
            loadingAutoEqIndex = false
        }
    }

    val wavPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val dest = File(context.cacheDir, "soundmaster_ir_${System.currentTimeMillis()}.wav")
                val copied = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                    dest
                }
                val result = copied.fold(
                    onSuccess = { SoundMasterEngine.loadConvolverWav(context, it) },
                    onFailure = { Result.failure(it) }
                )
                withContext(Dispatchers.Main) {
                    result.onSuccess { ir ->
                        Toast.makeText(context, "Loaded IR: ${ir.name}", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "IR error: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    titleContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextPrimary
                ),
                title = {
                    Column {
                        Text("SoundMaster DSP", fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = ToolboxPalette.TextPrimary)
                        Text(
                            "${config.eqBandMode.label} • ${config.mode.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { SoundMasterEngine.toggleAuditionPlayer() }) {
                        Icon(
                            if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                            contentDescription = if (isPlaying) "Stop Audition" else "Play DSP Audition",
                            tint = if (isPlaying) ToolboxPalette.SwitchOrange else ToolboxPalette.ActivePillBg
                        )
                    }
                    Switch(
                        checked = config.masterEnabled,
                        onCheckedChange = { enabled ->
                            SoundMasterEngine.updateConfig(context) { it.copy(masterEnabled = enabled) }
                        },
                        colors = toolboxSwitchColors(),
                        modifier = Modifier.padding(end = 8.dp)
                    )
                },
                windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)
            )
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .padding(bottom = bottomPadding)
        ) {
            // Mode & Capability Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SoundMasterMode.entries.forEach { mode ->
                    FilterChip(
                        colors = toolboxChipColors(),
                        selected = config.mode == mode,
                        onClick = {
                            SoundMasterEngine.updateConfig(context) { it.copy(mode = mode) }
                        },
                        label = { Text(mode.label, fontSize = 12.sp) }
                    )
                }
            }

            if (config.mode == SoundMasterMode.SYSTEM_AUDIO && !systemStatus.attached) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    LabCapabilityBanner(
                        capability = LabCapability(
                            toolId = LabToolId.SOUND_MASTER,
                            status = PermissionStatus.OEM_RESTRICTED,
                            activeMode = ExecutionMode.STANDARD_API,
                            supportedModes = setOf(ExecutionMode.STANDARD_API),
                            statusReason = systemStatus.driverName,
                            oemNote = systemStatus.detail
                        )
                    )
                }
            }

            // Interactive EQ Curve + Real-time Spectrum Card
            EqCurveAndSpectrumCard(
                config = config,
                spectrum = spectrum,
                selectedBandIndex = selectedBandIndex,
                onSelectBand = { selectedBandIndex = it },
                onBandGainChange = { idx, gain ->
                    SoundMasterEngine.updateBand(context, idx, gain)
                }
            )

            val tabs = listOf(
                "Equalizer" to Icons.Outlined.Equalizer,
                "Dynamics" to Icons.Outlined.GraphicEq,
                "Spatial & IR" to Icons.Outlined.SurroundSound,
                "AutoEQ" to Icons.Outlined.Headphones,
                "Profiles" to Icons.Outlined.Settings
            )
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = ToolboxPalette.CardSurface,
                contentColor = ToolboxPalette.TextPrimary,
                indicator = { tabPositions ->
                    if (selectedTab < tabPositions.size) {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = ToolboxPalette.SwitchOrange
                        )
                    }
                },
                divider = { HorizontalDivider(color = ToolboxPalette.Divider) },
                edgePadding = 12.dp
            ) {
                tabs.forEachIndexed { idx, (label, icon) ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        selectedContentColor = ToolboxPalette.TextPrimary,
                        unselectedContentColor = ToolboxPalette.TextMuted,
                        text = { Text(label) },
                        icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        // Topology selector
                        item {
                            Text("EQ Topology", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EqBandMode.entries.forEach { mode ->
                                    FilterChip(colors = toolboxChipColors(), 
                                        selected = config.eqBandMode == mode,
                                        onClick = { SoundMasterEngine.setBandMode(context, mode) },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }
                        }

                        // 20 Presets
                        item {
                            Text(
                                "Presets (${SoundMasterPresets.ALL_PRESETS.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SoundMasterPresets.ALL_PRESETS.forEach { preset ->
                                    FilterChip(colors = toolboxChipColors(), 
                                        selected = config.activePresetId == preset.id && config.activeAutoEqName == null,
                                        onClick = { SoundMasterEngine.applyPreset(context, preset) },
                                        label = { Text(preset.name) }
                                    )
                                }
                            }
                        }

                        // Preamp & Balance
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface, contentColor = ToolboxPalette.TextPrimary),
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LabeledSliderRow(
                                        label = "Preamp Gain",
                                        valueText = "${"%.1f".format(config.preampDb)} dB",
                                        value = config.preampDb,
                                        range = -12f..6f,
                                        onValueChange = { v -> SoundMasterEngine.updateConfig(context) { it.copy(preampDb = v) } }
                                    )
                                    LabeledSliderRow(
                                        label = "Channel Balance",
                                        valueText = when {
                                            abs(config.channelBalance) < 0.05f -> "Center"
                                            config.channelBalance < 0f -> "L ${(-config.channelBalance * 100).toInt()}%"
                                            else -> "R ${(config.channelBalance * 100).toInt()}%"
                                        },
                                        value = config.channelBalance,
                                        range = -1f..1f,
                                        onValueChange = { v -> SoundMasterEngine.updateConfig(context) { it.copy(channelBalance = v) } }
                                    )
                                }
                            }
                        }

                        // Graphic EQ Faders vs List Toggle + Band Controls
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Graphic Equalizer (${config.bands.size} Bands)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(colors = toolboxChipColors(), 
                                        selected = useGraphicFaders,
                                        onClick = { useGraphicFaders = true },
                                        label = { Text("Console", fontSize = 11.sp) }
                                    )
                                    FilterChip(colors = toolboxChipColors(), 
                                        selected = !useGraphicFaders,
                                        onClick = { useGraphicFaders = false },
                                        label = { Text("Sliders", fontSize = 11.sp) }
                                    )
                                }
                            }
                        }

                        if (useGraphicFaders) {
                            item {
                                GraphicEqConsoleCard(
                                    bands = config.bands,
                                    selectedBandIndex = selectedBandIndex,
                                    masterEnabled = config.masterEnabled,
                                    onSelectBand = { selectedBandIndex = it },
                                    onBandGainChange = { idx, g -> SoundMasterEngine.updateBand(context, idx, g) }
                                )
                            }
                            val selectedBand = config.bands.firstOrNull { it.index == selectedBandIndex } ?: config.bands.firstOrNull()
                            if (selectedBand != null) {
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface, contentColor = ToolboxPalette.TextPrimary),
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
                                    ) {
                                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "Band ${selectedBand.index + 1}: ${SoundMasterPresets.formatFreq(selectedBand.frequencyHz)} Hz (${selectedBand.filterType.label})",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    "${if (selectedBand.gainDb >= 0f) "+" else ""}${"%.1f".format(selectedBand.gainDb)} dB",
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ToolboxPalette.SwitchOrange
                                                )
                                            }
                                            Slider(
                                                value = selectedBand.gainDb,
                                                onValueChange = { g -> SoundMasterEngine.updateBand(context, selectedBand.index, g) },
                                                valueRange = -15f..15f,
                                                colors = toolboxSliderColors()
                                            )
                                            if (config.eqBandMode == EqBandMode.PARAMETRIC) {
                                                Row(
                                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    listOf(
                                                        BiquadFilterType.PEAK,
                                                        BiquadFilterType.LOW_SHELF,
                                                        BiquadFilterType.HIGH_SHELF,
                                                        BiquadFilterType.LOW_PASS,
                                                        BiquadFilterType.HIGH_PASS,
                                                        BiquadFilterType.NOTCH
                                                    ).forEach { ft ->
                                                        FilterChip(colors = toolboxChipColors(), 
                                                            selected = selectedBand.filterType == ft,
                                                            onClick = { SoundMasterEngine.updateBand(context, selectedBand.index, selectedBand.gainDb, filterType = ft) },
                                                            label = { Text(ft.label, fontSize = 11.sp) }
                                                        )
                                                    }
                                                }
                                                LabeledSliderRow(
                                                    label = "Q Factor",
                                                    valueText = "${"%.2f".format(selectedBand.q)}",
                                                    value = selectedBand.q,
                                                    range = 0.3f..10f,
                                                    onValueChange = { q -> SoundMasterEngine.updateBand(context, selectedBand.index, selectedBand.gainDb, q = q) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Band Sliders
                            items(config.bands, key = { it.index }) { band ->
                            val isSelected = band.index == selectedBandIndex
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedBandIndex = band.index },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) ToolboxPalette.CardSurfaceElevated
                                    else ToolboxPalette.CardSurface
                                )
                            ) {
                                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${SoundMasterPresets.formatFreq(band.frequencyHz)} Hz • ${band.filterType.label} (Q=${"%.2f".format(band.q)})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            "${if (band.gainDb >= 0f) "+" else ""}${"%.1f".format(band.gainDb)} dB",
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = ToolboxPalette.SwitchOrange
                                        )
                                    }
                                    Slider(
                                        value = band.gainDb,
                                        onValueChange = { g -> SoundMasterEngine.updateBand(context, band.index, g) },
                                        valueRange = -15f..15f,
                                        colors = toolboxSliderColors()
                                    )
                                    if (config.eqBandMode == EqBandMode.PARAMETRIC && isSelected) {
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            listOf(
                                                BiquadFilterType.PEAK,
                                                BiquadFilterType.LOW_SHELF,
                                                BiquadFilterType.HIGH_SHELF,
                                                BiquadFilterType.LOW_PASS,
                                                BiquadFilterType.HIGH_PASS,
                                                BiquadFilterType.NOTCH
                                            ).forEach { ft ->
                                                FilterChip(colors = toolboxChipColors(), 
                                                    selected = band.filterType == ft,
                                                    onClick = { SoundMasterEngine.updateBand(context, band.index, band.gainDb, filterType = ft) },
                                                    label = { Text(ft.label, fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                        LabeledSliderRow(
                                            label = "Q Factor",
                                            valueText = "${"%.2f".format(band.q)}",
                                            value = band.q,
                                            range = 0.3f..10f,
                                            onValueChange = { q -> SoundMasterEngine.updateBand(context, band.index, band.gainDb, q = q) }
                                        )
                                    }
                                }
                            }
                        }
                        }
                    }

                    1 -> {
                        // Bass Boost
                        item {
                            DspSectionCard(
                                title = "Dynamic Bass Boost",
                                enabled = config.bassBoost.enabled,
                                onToggle = { en ->
                                    SoundMasterEngine.updateConfig(context) { it.copy(bassBoost = it.bassBoost.copy(enabled = en)) }
                                }
                            ) {
                                LabeledSliderRow(
                                    label = "Strength",
                                    valueText = "${config.bassBoost.strengthPercent}%",
                                    value = config.bassBoost.strengthPercent.toFloat(),
                                    range = 0f..100f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(bassBoost = it.bassBoost.copy(strengthPercent = v.toInt())) }
                                    }
                                )
                                LabeledSliderRow(
                                    label = "Corner Frequency",
                                    valueText = "${config.bassBoost.frequencyHz.toInt()} Hz",
                                    value = config.bassBoost.frequencyHz,
                                    range = 40f..160f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(bassBoost = it.bassBoost.copy(frequencyHz = v)) }
                                    }
                                )
                                LabeledSliderRow(
                                    label = "Drive",
                                    valueText = "+${"%.1f".format(config.bassBoost.driveDb)} dB",
                                    value = config.bassBoost.driveDb,
                                    range = 1f..12f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(bassBoost = it.bassBoost.copy(driveDb = v)) }
                                    }
                                )
                            }
                        }

                        // Compressor
                        item {
                            DspSectionCard(
                                title = "Dynamic Range Compressor",
                                enabled = config.compressor.enabled,
                                onToggle = { en ->
                                    SoundMasterEngine.updateConfig(context) { it.copy(compressor = it.compressor.copy(enabled = en)) }
                                }
                            ) {
                                LabeledSliderRow(
                                    label = "Threshold",
                                    valueText = "${"%.1f".format(config.compressor.thresholdDb)} dB",
                                    value = config.compressor.thresholdDb,
                                    range = -40f..0f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(compressor = it.compressor.copy(thresholdDb = v)) }
                                    }
                                )
                                LabeledSliderRow(
                                    label = "Ratio",
                                    valueText = "${"%.1f".format(config.compressor.ratio)}:1",
                                    value = config.compressor.ratio,
                                    range = 1f..12f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(compressor = it.compressor.copy(ratio = v)) }
                                    }
                                )
                                LabeledSliderRow(
                                    label = "Attack",
                                    valueText = "${config.compressor.attackMs.toInt()} ms",
                                    value = config.compressor.attackMs,
                                    range = 1f..80f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(compressor = it.compressor.copy(attackMs = v)) }
                                    }
                                )
                                LabeledSliderRow(
                                    label = "Release",
                                    valueText = "${config.compressor.releaseMs.toInt()} ms",
                                    value = config.compressor.releaseMs,
                                    range = 20f..500f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(compressor = it.compressor.copy(releaseMs = v)) }
                                    }
                                )
                                LabeledSliderRow(
                                    label = "Makeup Gain",
                                    valueText = "+${"%.1f".format(config.compressor.makeupGainDb)} dB",
                                    value = config.compressor.makeupGainDb,
                                    range = 0f..12f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(compressor = it.compressor.copy(makeupGainDb = v)) }
                                    }
                                )
                            }
                        }

                        // Limiter
                        item {
                            DspSectionCard(
                                title = "Brickwall Output Limiter",
                                enabled = config.limiter.enabled,
                                onToggle = { en ->
                                    SoundMasterEngine.updateConfig(context) { it.copy(limiter = it.limiter.copy(enabled = en)) }
                                }
                            ) {
                                LabeledSliderRow(
                                    label = "Ceiling",
                                    valueText = "${"%.1f".format(config.limiter.ceilingDb)} dBFS",
                                    value = config.limiter.ceilingDb,
                                    range = -6f..0f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(limiter = it.limiter.copy(ceilingDb = v)) }
                                    }
                                )
                                LabeledSliderRow(
                                    label = "Release",
                                    valueText = "${config.limiter.releaseMs.toInt()} ms",
                                    value = config.limiter.releaseMs,
                                    range = 10f..250f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(limiter = it.limiter.copy(releaseMs = v)) }
                                    }
                                )
                            }
                        }
                    }

                    2 -> {
                        // Spatial & Analog Warmth
                        item {
                            DspSectionCard(
                                title = "Spatial, Crossfeed & Analog Modeling",
                                enabled = config.spatial.enabled,
                                onToggle = { en ->
                                    SoundMasterEngine.updateConfig(context) { it.copy(spatial = it.spatial.copy(enabled = en)) }
                                }
                            ) {
                                LabeledSliderRow(
                                    label = "Stereo Width",
                                    valueText = "${config.spatial.stereoWidthPercent}%",
                                    value = config.spatial.stereoWidthPercent.toFloat(),
                                    range = 0f..200f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(spatial = it.spatial.copy(stereoWidthPercent = v.toInt())) }
                                    }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Headphone Crossfeed (BS2B)", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = config.spatial.crossfeedEnabled,
                                        onCheckedChange = { en ->
                                            SoundMasterEngine.updateConfig(context) { it.copy(spatial = it.spatial.copy(crossfeedEnabled = en)) }
                                        },
                                        colors = toolboxSwitchColors()
                                    )
                                }
                                LabeledSliderRow(
                                    label = "Reverb Wet Mix",
                                    valueText = "${config.spatial.reverbWetPercent}%",
                                    value = config.spatial.reverbWetPercent.toFloat(),
                                    range = 0f..60f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(spatial = it.spatial.copy(reverbWetPercent = v.toInt())) }
                                    }
                                )
                                LabeledSliderRow(
                                    label = "Analog Tube Warmth",
                                    valueText = "${config.spatial.analogWarmthPercent}%",
                                    value = config.spatial.analogWarmthPercent.toFloat(),
                                    range = 0f..100f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(spatial = it.spatial.copy(analogWarmthPercent = v.toInt())) }
                                    }
                                )
                            }
                        }

                        // Convolver
                        item {
                            DspSectionCard(
                                title = "WAV Convolver (Impulse Response)",
                                enabled = config.convolver.enabled,
                                onToggle = { en ->
                                    SoundMasterEngine.updateConfig(context) { it.copy(convolver = it.convolver.copy(enabled = en)) }
                                }
                            ) {
                                Text(
                                    "Active IR: ${config.convolver.irName}" +
                                        if (config.convolver.tapCount > 0) " (${config.convolver.sampleRateHz} Hz • ${config.convolver.tapCount} taps)" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.TextSecondary
                                )
                                LabeledSliderRow(
                                    label = "Wet / Dry Mix",
                                    valueText = "${config.convolver.wetMixPercent}%",
                                    value = config.convolver.wetMixPercent.toFloat(),
                                    range = 0f..100f,
                                    onValueChange = { v ->
                                        SoundMasterEngine.updateConfig(context) { it.copy(convolver = it.convolver.copy(wetMixPercent = v.toInt())) }
                                    }
                                )
                                Button(
                                    onClick = { wavPicker.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*")) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ToolboxPalette.ActivePillBg,
                                        contentColor = ToolboxPalette.ActivePillText
                                    ),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Outlined.AudioFile, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Select .WAV Impulse Response (max 2 MB)")
                                }
                            }
                        }
                    }

                    3 -> {
                        // AutoEQ Preset Store Header & Search
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface, contentColor = ToolboxPalette.TextPrimary),
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "AutoEQ Preset Store",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = ToolboxPalette.SwitchOrange
                                        ) {
                                            Text(
                                                if (loadingAutoEqIndex) "Syncing..."
                                                else "${AutoEqRepository.OFFLINE_PROFILES.size + autoEqIndex.size} Presets",
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ToolboxPalette.TextPrimary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Text(
                                        "${AutoEqRepository.ATTRIBUTION_TEXT} Tap any preset for one-click automatic setup.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ToolboxPalette.TextSecondary
                                    )
                                    if (config.activeAutoEqName != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "Active Target: ${config.activeAutoEqName}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = ToolboxPalette.SwitchOrange,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (previousAutoEqConfig != null) {
                                                TextButton(
                                                    onClick = {
                                                        val prev = previousAutoEqConfig ?: return@TextButton
                                                        SoundMasterEngine.updateConfig(context) { prev }
                                                        previousAutoEqConfig = null
                                                        Toast.makeText(context, "Reverted previous EQ", Toast.LENGTH_SHORT).show()
                                                    }
                                                ) {
                                                    Text("Undo")
                                                }
                                            }
                                        }
                                        if (config.bands.isNotEmpty()) {
                                            AutoEqPreviewCurve(
                                                bands = config.bands,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(34.dp)
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { showImportDialog = true },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Paste EQ Text", fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                if (!loadingAutoEqIndex) {
                                                    scope.launch {
                                                        loadingAutoEqIndex = true
                                                        autoEqError = null
                                                        val res = AutoEqRepository.loadOrFetchIndex(context, forceRefresh = true)
                                                        loadingAutoEqIndex = false
                                                        res.onSuccess { list ->
                                                            autoEqIndex = list
                                                            autoEqError = null
                                                            Toast.makeText(context, "Loaded ${list.size} AutoEQ presets", Toast.LENGTH_SHORT).show()
                                                        }.onFailure { err ->
                                                            autoEqError = err.message ?: "Sync failed"
                                                            Toast.makeText(context, "Sync failed: ${err.message}", Toast.LENGTH_LONG).show()
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            if (loadingAutoEqIndex) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                            } else {
                                                Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                if (autoEqIndex.isEmpty()) "Load All Presets" else "Sync (${autoEqIndex.size})",
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                    if (autoEqError != null && autoEqIndex.isEmpty()) {
                                        Text(
                                            text = "Catalog sync error: $autoEqError",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    OutlinedTextField(
                                        value = autoEqQuery,
                                        onValueChange = { autoEqQuery = it },
                                        placeholder = { Text("Search headphones or IEMs...") },
                                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    val sources = listOf("All", "oratory1990", "crinacle", "Rtings", "Innerfidelity", "Headphone.com")
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        sources.forEach { src ->
                                            FilterChip(colors = toolboxChipColors(), 
                                                selected = autoEqSourceFilter == src,
                                                onClick = { autoEqSourceFilter = src },
                                                label = { Text(src, fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val queryTokens = autoEqQuery.trim().split(SOUND_MASTER_WHITESPACE_REGEX).filter { it.isNotEmpty() }
                        val filteredTargets = AutoEqRepository.OFFLINE_PROFILES.filter { target ->
                            val matchesSource = autoEqSourceFilter == "All" ||
                                target.source.contains(autoEqSourceFilter, ignoreCase = true)
                            val searchable = "${target.brand} ${target.model} ${target.source}"
                            val matchesQuery = queryTokens.all { tok -> searchable.contains(tok, ignoreCase = true) }
                            matchesSource && matchesQuery
                        }
                        items(filteredTargets, key = { it.id }) { target ->
                            fun applyOffline() {
                                previousAutoEqConfig = config
                                SoundMasterEngine.applyAutoEqTarget(context, target)
                                Toast.makeText(context, "Applied ${target.brand} ${target.model}", Toast.LENGTH_SHORT).show()
                            }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { applyOffline() },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface, contentColor = ToolboxPalette.TextPrimary),
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${target.brand} ${target.model}", fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${target.source} • ${target.filters.size} filters • Preamp ${target.preampDb} dB",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ToolboxPalette.TextSecondary
                                            )
                                        }
                                        TextButton(onClick = { applyOffline() }) {
                                            Text("Apply")
                                        }
                                    }
                                    AutoEqPreviewCurve(
                                        bands = target.filters,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(24.dp)
                                    )
                                }
                            }
                        }

                        val allMatchingIndex = autoEqIndex.filter { entry ->
                            val matchesSource = autoEqSourceFilter == "All" ||
                                entry.source.contains(autoEqSourceFilter, ignoreCase = true)
                            val searchable = "${entry.name} ${entry.source}"
                            val matchesQuery = queryTokens.all { tok -> searchable.contains(tok, ignoreCase = true) }
                            matchesSource && matchesQuery
                        }
                        val filteredIndex = allMatchingIndex.take(autoEqDisplayLimit)
                        items(filteredIndex, key = { "${it.id}_${it.relativeDir}" }) { entry ->
                            val isApplying = applyingAutoEqId == entry.id
                            fun applyEntry() {
                                if (applyingAutoEqId != null) return
                                scope.launch {
                                    applyingAutoEqId = entry.id
                                    val res = AutoEqRepository.fetchIndexEntry(context, entry)
                                    applyingAutoEqId = null
                                    res.onSuccess { target ->
                                        previousAutoEqConfig = config
                                        SoundMasterEngine.applyAutoEqTarget(context, target)
                                        Toast.makeText(context, "Applied ${entry.name}", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, "Failed: ${err.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { applyEntry() },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface, contentColor = ToolboxPalette.TextPrimary),
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(entry.name, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "AutoEQ • ${entry.source}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ToolboxPalette.TextSecondary
                                        )
                                    }
                                    TextButton(onClick = { applyEntry() }, enabled = !isApplying) {
                                        if (isApplying) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        } else {
                                            Text("Apply")
                                        }
                                    }
                                }
                            }
                        }
                        if (allMatchingIndex.size > filteredIndex.size) {
                            item {
                                val remaining = allMatchingIndex.size - filteredIndex.size
                                OutlinedButton(
                                    onClick = { autoEqDisplayLimit += 120 },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Load More Presets ($remaining remaining)")
                                }
                            }
                        }
                    }

                    4 -> {
                        // Per-Output Profiles
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface, contentColor = ToolboxPalette.TextPrimary),
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Per-Output Device Profiles", fontWeight = FontWeight.SemiBold)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutputProfileType.entries.forEach { profile ->
                                            FilterChip(colors = toolboxChipColors(), 
                                                selected = config.activeOutputProfile == profile,
                                                onClick = { SoundMasterEngine.switchOutputProfile(context, profile) },
                                                label = { Text(profile.label) }
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Auto-switch profile on output change", style = MaterialTheme.typography.bodyMedium)
                                        Switch(
                                            checked = config.autoSwitchByOutput,
                                            onCheckedChange = { en ->
                                                SoundMasterEngine.updateConfig(context) { it.copy(autoSwitchByOutput = en) }
                                            },
                                            colors = toolboxSwitchColors()
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { SoundMasterEngine.applyPreset(context, SoundMasterPresets.FLAT) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Outlined.RestartAlt, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Reset Current Profile to Flat")
                                    }
                                }
                            }
                        }

                        // Engine Logs
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface, contentColor = ToolboxPalette.TextPrimary),
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("DSP Engine Diagnostics", fontWeight = FontWeight.SemiBold)
                                    if (engineLogs.isEmpty()) {
                                        Text("No engine events recorded yet.", style = MaterialTheme.typography.bodySmall)
                                    } else {
                                        engineLogs.take(15).forEach { log ->
                                            Text(
                                                log,
                                                style = OmniTokens.terminalTypography(),
                                                color = ToolboxPalette.TextSecondary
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
    }

    if (showImportDialog) {
        var nameInput by remember { mutableStateOf("Custom ParametricEQ") }
        var textInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = { Text("Import ParametricEQ Text") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Profile Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        label = { Text("Paste AutoEQ / EqualizerAPO text") },
                        minLines = 4,
                        maxLines = 8
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    AutoEqRepository.parseParametricEqText(textInput, nameInput).onSuccess { target ->
                        SoundMasterEngine.applyAutoEqTarget(context, target)
                        showImportDialog = false
                        Toast.makeText(context, "Imported ${target.filters.size} bands", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Parse failed", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Import & Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showGitHubDialog) {
        var relPath by remember { mutableStateOf("oratory1990/harman_over-ear_2018/Sennheiser HD 650/Sennheiser HD 650 ParametricEQ.txt") }
        var modelName by remember { mutableStateOf("Sennheiser HD 650") }
        AlertDialog(
            onDismissRequest = { showGitHubDialog = false },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = { Text("Fetch from AutoEQ GitHub") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Fetches a single ParametricEQ.txt file on demand from jaakkopasanen/AutoEq.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = modelName,
                        onValueChange = { modelName = it },
                        label = { Text("Model Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = relPath,
                        onValueChange = { relPath = it },
                        label = { Text("Relative path under results/") },
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val res = AutoEqRepository.fetchFromGitHubAutoEq(context, relPath, modelName)
                        res.onSuccess { target ->
                            SoundMasterEngine.applyAutoEqTarget(context, target)
                            showGitHubDialog = false
                            Toast.makeText(context, "Fetched ${target.model}", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            Toast.makeText(context, "Fetch failed: ${err.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("Fetch & Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showGitHubDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EqCurveAndSpectrumCard(
    config: DspConfig,
    spectrum: SpectrumFrame,
    selectedBandIndex: Int,
    onSelectBand: (Int) -> Unit,
    onBandGainChange: (Int, Float) -> Unit
) {
    val curvePoints = remember(config.bands, config.bassBoost, config.preampDb) {
        SoundMasterEngine.computeCombinedCurve(config.bands, config.bassBoost, config.preampDb)
    }
    val primaryColor = ToolboxPalette.SwitchOrange
    val gridColor = ToolboxPalette.Divider
    val barColor = primaryColor.copy(alpha = 0.30f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface, contentColor = ToolboxPalette.TextPrimary),
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Response Curve (20 Hz – 20 kHz)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (spectrum.isActive) "Peak ${"%.1f".format(spectrum.peakDb)} dB • RMS ${"%.1f".format(spectrum.rmsDb)} dB"
                    else "Tap ▶ to audition DSP",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = ToolboxPalette.TextSecondary
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .background(ToolboxPalette.SocketHoleDark, RoundedCornerShape(12.dp))
                    .pointerInput(config.bands) {
                        detectDragGestures { change, _ ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val xNorm = (change.position.x / w).coerceIn(0f, 1f)
                            val yNorm = (change.position.y / h).coerceIn(0f, 1f)
                            val minLog = ln(20.0)
                            val maxLog = ln(20000.0)
                            val touchFreq = kotlin.math.exp(minLog + xNorm * (maxLog - minLog)).toFloat()
                            val nearest = config.bands.minByOrNull { abs(ln(it.frequencyHz.toDouble()) - ln(touchFreq.toDouble())) }
                            if (nearest != null) {
                                onSelectBand(nearest.index)
                                val newGain = (15f - yNorm * 30f).coerceIn(-15f, 15f)
                                onBandGainChange(nearest.index, newGain)
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val midY = h / 2f

                    // Grid lines (+12, 0, -12 dB)
                    drawLine(gridColor, Offset(0f, midY), Offset(w, midY), strokeWidth = 1.5f)
                    drawLine(gridColor, Offset(0f, h * 0.25f), Offset(w, h * 0.25f), strokeWidth = 1f)
                    drawLine(gridColor, Offset(0f, h * 0.75f), Offset(w, h * 0.75f), strokeWidth = 1f)

                    // Real-time FFT spectrum bars
                    if (spectrum.isActive && spectrum.magnitudes.isNotEmpty()) {
                        val barW = w / spectrum.magnitudes.size
                        spectrum.magnitudes.forEachIndexed { idx, mag ->
                            val barH = mag.coerceIn(0f, 1f) * h * 0.85f
                            drawRect(
                                color = barColor,
                                topLeft = Offset(idx * barW + 1f, h - barH),
                                size = androidx.compose.ui.geometry.Size(barW - 2f, barH)
                            )
                        }
                    }

                    // Combined Frequency Response Curve + Gradient Fill
                    val minLog = ln(20.0).toFloat()
                    val maxLog = ln(20000.0).toFloat()
                    val path = Path()
                    val fillPath = Path()
                    var lastX = 0f
                    curvePoints.forEachIndexed { idx, (freq, db) ->
                        val x = ((ln(freq.toDouble()).toFloat() - minLog) / (maxLog - minLog)) * w
                        val y = ((15f - db.coerceIn(-15f, 15f)) / 30f) * h
                        if (idx == 0) {
                            path.moveTo(x, y)
                            fillPath.moveTo(x, midY)
                            fillPath.lineTo(x, y)
                        } else {
                            path.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                        lastX = x
                    }
                    fillPath.lineTo(lastX, midY)
                    fillPath.close()
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                (if (config.masterEnabled) primaryColor else Color.Gray).copy(alpha = 0.24f),
                                Color.Transparent
                            )
                        )
                    )
                    drawPath(
                        path = path,
                        color = if (config.masterEnabled) primaryColor else Color.Gray,
                        style = Stroke(width = 4f, cap = StrokeCap.Round)
                    )

                    // Band Nodes
                    config.bands.forEach { band ->
                        val x = ((ln(band.frequencyHz.toDouble()).toFloat() - minLog) / (maxLog - minLog)) * w
                        val y = ((15f - band.gainDb.coerceIn(-15f, 15f)) / 30f) * h
                        val selected = band.index == selectedBandIndex
                        drawCircle(
                            color = if (selected) primaryColor else primaryColor.copy(alpha = 0.75f),
                            radius = if (selected) 9f else 6f,
                            center = Offset(x, y)
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("20 Hz", "100 Hz", "1 kHz", "10 kHz", "20 kHz").forEach { lbl ->
                    Text(
                        lbl,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = ToolboxPalette.TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun GraphicEqConsoleCard(
    bands: List<EqBand>,
    selectedBandIndex: Int,
    masterEnabled: Boolean,
    onSelectBand: (Int) -> Unit,
    onBandGainChange: (Int, Float) -> Unit
) {
    val primaryColor = if (masterEnabled) ToolboxPalette.SwitchOrange else ToolboxPalette.TextMuted
    val trackColor = ToolboxPalette.SocketHoleDark
    val centerLineColor = ToolboxPalette.Divider
    val faderWidth = if (bands.size <= 10) 44.dp else 38.dp

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface, contentColor = ToolboxPalette.TextPrimary),
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                bands.forEach { band ->
                    val isSelected = band.index == selectedBandIndex
                    val gainText = "${if (band.gainDb >= 0f) "+" else ""}${"%.1f".format(band.gainDb)}"
                    Column(
                        modifier = Modifier
                            .width(faderWidth)
                            .background(
                                if (isSelected) ToolboxPalette.PlugActiveBlueGrey.copy(alpha = 0.40f)
                                else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectBand(band.index) }
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            gainText,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (abs(band.gainDb) > 0.1f) primaryColor else ToolboxPalette.TextSecondary,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .height(148.dp)
                                .pointerInput(band.index) {
                                    detectTapGestures { offset ->
                                        onSelectBand(band.index)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        val yNorm = (offset.y / h).coerceIn(0f, 1f)
                                        onBandGainChange(band.index, (15f - yNorm * 30f).coerceIn(-15f, 15f))
                                    }
                                }
                                .pointerInput(band.index) {
                                    detectVerticalDragGestures { change, _ ->
                                        change.consume()
                                        onSelectBand(band.index)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        val yNorm = (change.position.y / h).coerceIn(0f, 1f)
                                        onBandGainChange(band.index, (15f - yNorm * 30f).coerceIn(-15f, 15f))
                                    }
                                }
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cx = size.width / 2f
                                val pad = 8.dp.toPx()
                                val trackH = size.height - pad * 2f
                                val midY = pad + trackH / 2f
                                val trackW = 6.dp.toPx()

                                // Track background
                                drawRoundRect(
                                    color = trackColor,
                                    topLeft = Offset(cx - trackW / 2f, pad),
                                    size = Size(trackW, trackH),
                                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                                )
                                // 0 dB center tick
                                drawLine(
                                    color = centerLineColor,
                                    start = Offset(cx - 10.dp.toPx(), midY),
                                    end = Offset(cx + 10.dp.toPx(), midY),
                                    strokeWidth = 1.5f
                                )
                                // Active gain bar from 0 dB to thumb
                                val norm = ((15f - band.gainDb.coerceIn(-15f, 15f)) / 30f)
                                val thumbY = pad + norm * trackH
                                val barTop = minOf(midY, thumbY)
                                val barHeight = abs(thumbY - midY)
                                if (barHeight > 1f) {
                                    drawRoundRect(
                                        color = primaryColor.copy(alpha = 0.85f),
                                        topLeft = Offset(cx - trackW / 2f, barTop),
                                        size = Size(trackW, barHeight),
                                        cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                                    )
                                }
                                // Thumb knob
                                drawCircle(
                                    color = primaryColor,
                                    radius = if (isSelected) 7.dp.toPx() else 5.5.dp.toPx(),
                                    center = Offset(cx, thumbY)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            SoundMasterPresets.formatFreq(band.frequencyHz),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isSelected) ToolboxPalette.SwitchOrange else ToolboxPalette.TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DspSectionCard(
    title: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface, contentColor = ToolboxPalette.TextPrimary),
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                Switch(checked = enabled, onCheckedChange = onToggle, colors = toolboxSwitchColors())
            }
            content()
        }
    }
}

@Composable
private fun LabeledSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                valueText,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = ToolboxPalette.SwitchOrange
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = toolboxSliderColors()
        )
    }
}

@Composable
private fun AutoEqPreviewCurve(
    bands: List<EqBand>,
    modifier: Modifier = Modifier
) {
    val lineColor = ToolboxPalette.SwitchOrange
    val zeroColor = ToolboxPalette.Divider
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val midY = size.height / 2f
        drawLine(
            color = zeroColor,
            start = androidx.compose.ui.geometry.Offset(0f, midY),
            end = androidx.compose.ui.geometry.Offset(size.width, midY),
            strokeWidth = 1.dp.toPx()
        )
        if (bands.isEmpty()) return@Canvas
        val steps = 40
        val minLog = kotlin.math.ln(20.0)
        val maxLog = kotlin.math.ln(20000.0)
        val path = androidx.compose.ui.graphics.Path()
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val freq = kotlin.math.exp(minLog + t * (maxLog - minLog))
            var gainDb = 0.0
            for (b in bands) {
                if (!b.enabled) continue
                val ratio = kotlin.math.ln((freq / b.frequencyHz.coerceAtLeast(1f)).coerceIn(0.01, 100.0))
                val width = (1.0 / b.q.coerceIn(0.2f, 12f).toDouble())
                gainDb += when (b.filterType) {
                    BiquadFilterType.LOW_SHELF -> {
                        val s = 1.0 / (1.0 + kotlin.math.exp(ratio * 2.5))
                        b.gainDb * s
                    }
                    BiquadFilterType.HIGH_SHELF -> {
                        val s = 1.0 / (1.0 + kotlin.math.exp(-ratio * 2.5))
                        b.gainDb * s
                    }
                    else -> {
                        val bell = kotlin.math.exp(-(ratio * ratio) / (2.0 * width * width))
                        b.gainDb * bell
                    }
                }
            }
            val norm = (gainDb.toFloat() / 12f).coerceIn(-1f, 1f)
            val x = t * size.width
            val y = midY - norm * (midY - 2.dp.toPx())
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 1.8.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        )
    }
}

private val SOUND_MASTER_WHITESPACE_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("\\s+") }

@Composable
private fun toolboxSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = ToolboxPalette.TextPrimary,
    checkedTrackColor = ToolboxPalette.SwitchOrange,
    uncheckedThumbColor = ToolboxPalette.TextSecondary,
    uncheckedTrackColor = ToolboxPalette.SwitchOff
)

@Composable
private fun toolboxSliderColors() = SliderDefaults.colors(
    thumbColor = ToolboxPalette.SwitchOrange,
    activeTrackColor = ToolboxPalette.SwitchOrange,
    inactiveTrackColor = ToolboxPalette.Divider
)

@Composable
private fun toolboxChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = ToolboxPalette.CardSurface,
    labelColor = ToolboxPalette.TextSecondary,
    selectedContainerColor = ToolboxPalette.ActivePillBg,
    selectedLabelColor = ToolboxPalette.ActivePillText
)
