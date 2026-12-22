package moe.shizuku.manager.labs.soundmaster

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.outlined.MoreVert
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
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
    var showImportDialog by remember { mutableStateOf(false) }
    var showGitHubDialog by remember { mutableStateOf(false) }
    var showFftSpectrum by rememberSaveable { mutableStateOf(true) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var overlapMode by rememberSaveable { mutableStateOf(BandOverlapMode.ENVELOPE) }
    var valueUnit by rememberSaveable { mutableStateOf(SoundMasterValueUnit.DB) }
    var eqLocked by rememberSaveable { mutableStateOf(false) }
    var autoSaveEnabled by rememberSaveable { mutableStateOf(true) }
    var bassToneDb by rememberSaveable { mutableStateOf(0f) }
    var trebleToneDb by rememberSaveable { mutableStateOf(0f) }
    var compState by remember {
        mutableStateOf(
            SoundMasterCompressorState(
                enabled = config.compressor.enabled,
                attackMs = config.compressor.attackMs,
                releaseMs = config.compressor.releaseMs,
                ratio = config.compressor.ratio,
                thresholdDb = config.compressor.thresholdDb,
                makeupGainDb = config.compressor.makeupGainDb,
                balance = config.channelBalance
            )
        )
    }
    var presetSearchQuery by rememberSaveable { mutableStateOf("") }
    var presetSourceFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var presetTypeFilter by rememberSaveable { mutableStateOf<SoundMasterEqType?>(null) }
    var presetOnlyFavorites by rememberSaveable { mutableStateOf(false) }
    var presetOnlyAssigned by rememberSaveable { mutableStateOf(false) }
    var userSchemaPresets by remember {
        mutableStateOf(listOf(SoundMasterPreset.defaultFlat10Band()))
    }
    var schemaImportJson by remember { mutableStateOf<String?>(null) }
    var compatReport by remember { mutableStateOf(AudioCompatibilityManager.inspect(context)) }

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
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("SoundMaster DSP", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "${config.eqBandMode.label} • ${config.mode.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            tint = if (isPlaying) OmniTokens.semanticError() else MaterialTheme.colorScheme.primary
                        )
                    }
                    Switch(
                        checked = config.masterEnabled,
                        onCheckedChange = { enabled ->
                            SoundMasterEngine.updateConfig(context) { it.copy(masterEnabled = enabled) }
                        },
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "EQ Options")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Auto Save: ${if (autoSaveEnabled) "On" else "Off"}") },
                                onClick = {
                                    autoSaveEnabled = !autoSaveEnabled
                                    showOverflowMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (eqLocked) "Unlock EQ Sliders" else "Lock EQ Sliders") },
                                onClick = {
                                    eqLocked = !eqLocked
                                    showOverflowMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save / Assign Preset") },
                                onClick = {
                                    val newPreset = SoundMasterPreset(
                                        id = "user_${System.currentTimeMillis()}",
                                        name = "User Preset ${userSchemaPresets.size + 1}",
                                        type = if (config.eqBandMode == EqBandMode.PARAMETRIC) SoundMasterEqType.PARAMETRIC else SoundMasterEqType.GRAPHIC,
                                        preampDb = config.preampDb,
                                        overlapMode = overlapMode,
                                        bands = config.bands.map {
                                            SoundMasterBand(it.frequencyHz, it.gainDb, it.q)
                                        }
                                    )
                                    userSchemaPresets = SoundMasterPresetCodec.deduplicate(userSchemaPresets + newPreset)
                                    showOverflowMenu = false
                                    Toast.makeText(context, "Saved ${newPreset.name}", Toast.LENGTH_SHORT).show()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Export Preset JSON") },
                                onClick = {
                                    val current = SoundMasterPreset(
                                        id = "export_${System.currentTimeMillis()}",
                                        name = config.activeAutoEqName ?: "SoundMaster Export",
                                        preampDb = config.preampDb,
                                        overlapMode = overlapMode,
                                        bands = config.bands.map { SoundMasterBand(it.frequencyHz, it.gainDb, it.q) }
                                    )
                                    schemaImportJson = SoundMasterPresetCodec.toJson(current)
                                    showOverflowMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Import Preset / AutoEQ") },
                                onClick = {
                                    showOverflowMenu = false
                                    showImportDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Restore Defaults") },
                                onClick = {
                                    SoundMasterEngine.applyPreset(context, SoundMasterPresets.ALL_PRESETS.first())
                                    bassToneDb = 0f
                                    trebleToneDb = 0f
                                    showOverflowMenu = false
                                }
                            )
                        }
                    }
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
                        selected = config.mode == mode,
                        onClick = {
                            SoundMasterEngine.updateConfig(context) { it.copy(mode = mode) }
                            if (mode == SoundMasterMode.SYSTEM_AUDIO) {
                                SoundMasterEngine.attachSystemAudio(context)
                            }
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
            if (showFftSpectrum) {
                EqCurveAndSpectrumCard(
                    config = config,
                    spectrum = spectrum,
                    selectedBandIndex = selectedBandIndex,
                    onSelectBand = { selectedBandIndex = it },
                    onBandGainChange = { idx, gain ->
                        if (!eqLocked) SoundMasterEngine.updateBand(context, idx, gain)
                    }
                )
            }

            val tabs = listOf(
                "Equalizer" to Icons.Outlined.Equalizer,
                "Compressor / Vol" to Icons.Outlined.GraphicEq,
                "Presets" to Icons.Outlined.Headphones,
                "Settings & Compat" to Icons.Outlined.Settings
            )
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 12.dp
            ) {
                tabs.forEachIndexed { idx, (label, icon) ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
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
                        // Overlap Mode, Unit, Topology & FFT toggle
                        item {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BandOverlapMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = overlapMode == mode,
                                        onClick = { overlapMode = mode },
                                        label = { Text(mode.label) }
                                    )
                                }
                                SoundMasterValueUnit.entries.forEach { unit ->
                                    FilterChip(
                                        selected = valueUnit == unit,
                                        onClick = { valueUnit = unit },
                                        label = { Text("Unit: ${unit.label}") }
                                    )
                                }
                                FilterChip(
                                    selected = showFftSpectrum,
                                    onClick = { showFftSpectrum = !showFftSpectrum },
                                    label = { Text("FFT Curve") }
                                )
                            }
                        }

                        // Topology selector
                        item {
                            Text("EQ Topology", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EqBandMode.entries.forEach { mode ->
                                    FilterChip(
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
                                "Quick Presets (${SoundMasterPresets.ALL_PRESETS.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SoundMasterPresets.ALL_PRESETS.forEach { preset ->
                                    FilterChip(
                                        selected = config.activePresetId == preset.id && config.activeAutoEqName == null,
                                        onClick = { SoundMasterEngine.applyPreset(context, preset) },
                                        label = { Text(preset.name) }
                                    )
                                }
                            }
                        }

                        // Preamp, Bass/Treble Tone & Balance
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LabeledSliderRow(
                                        label = "Preamp Gain",
                                        valueText = "${"%.1f".format(config.preampDb)} dB",
                                        value = config.preampDb,
                                        range = -12f..6f,
                                        onValueChange = { v ->
                                            if (!eqLocked) SoundMasterEngine.updateConfig(context) { it.copy(preampDb = v) }
                                        }
                                    )
                                    LabeledSliderRow(
                                        label = "Bass Tone",
                                        valueText = "${"%.1f".format(bassToneDb)} dB",
                                        value = bassToneDb,
                                        range = -12f..12f,
                                        onValueChange = { v ->
                                            if (!eqLocked) {
                                                bassToneDb = v
                                                SoundMasterEngine.updateConfig(context) {
                                                    it.copy(bassBoost = it.bassBoost.copy(enabled = v > 0.2f, driveDb = v.coerceIn(1f, 12f)))
                                                }
                                            }
                                        }
                                    )
                                    LabeledSliderRow(
                                        label = "Treble Tone",
                                        valueText = "${"%.1f".format(trebleToneDb)} dB",
                                        value = trebleToneDb,
                                        range = -12f..12f,
                                        onValueChange = { v ->
                                            if (!eqLocked) {
                                                trebleToneDb = v
                                                val lastIdx = config.bands.lastIndex
                                                if (lastIdx >= 0) SoundMasterEngine.updateBand(context, lastIdx, v)
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // Horizontal-scrollable Bands summary strip (10-band 31-16K Hz)
                        item {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val displayBands = if (config.bands.isNotEmpty()) config.bands.map { it.frequencyHz to it.gainDb }
                                else SoundMasterPreset.DEFAULT_10_BAND_FREQUENCIES.map { it to 0f }
                                displayBands.forEachIndexed { idx, (hz, gain) ->
                                    val unitStr = when (valueUnit) {
                                        SoundMasterValueUnit.HIDDEN -> ""
                                        SoundMasterValueUnit.DB -> " (${"%.1f".format(gain)} dB)"
                                        SoundMasterValueUnit.PERCENT -> " (${((gain + 15f) / 30f * 100f).toInt()}%)"
                                    }
                                    FilterChip(
                                        selected = idx == selectedBandIndex,
                                        onClick = { selectedBandIndex = idx },
                                        label = { Text("${SoundMasterPresets.formatFreq(hz)} Hz$unitStr") }
                                    )
                                }
                            }
                        }

                        // Band Sliders
                        items(config.bands, key = { it.index }) { band ->
                            val isSelected = band.index == selectedBandIndex
                            val formattedVal = when (valueUnit) {
                                SoundMasterValueUnit.HIDDEN -> ""
                                SoundMasterValueUnit.DB -> "${if (band.gainDb >= 0f) "+" else ""}${"%.1f".format(band.gainDb)} dB"
                                SoundMasterValueUnit.PERCENT -> "${((band.gainDb + 15f) / 30f * 100f).toInt()}%"
                            }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedBandIndex = band.index },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    else MaterialTheme.colorScheme.surfaceContainerLow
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
                                        if (formattedVal.isNotEmpty()) {
                                            Text(
                                                formattedVal,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Slider(
                                        value = band.gainDb,
                                        onValueChange = { g ->
                                            if (!eqLocked) SoundMasterEngine.updateBand(context, band.index, g)
                                        },
                                        valueRange = -15f..15f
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
                                                FilterChip(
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

                        // Compressor (Poweramp 6-knob schema + true DSP bypass dimming)
                        item {
                            val activeComp = compState.shouldProcessCompression()
                            DspSectionCard(
                                title = "Dynamic Range Compressor",
                                enabled = compState.enabled,
                                onToggle = { en ->
                                    compState = compState.copy(enabled = en)
                                    SoundMasterEngine.updateConfig(context) { it.copy(compressor = it.compressor.copy(enabled = en)) }
                                }
                            ) {
                                Column(
                                    modifier = Modifier.alpha(if (activeComp) 1f else 0.45f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    LabeledSliderRow(
                                        label = "Attack",
                                        valueText = "${"%.1f".format(compState.attackMs)} ms",
                                        value = compState.attackMs,
                                        range = 0.1f..200f,
                                        onValueChange = { v ->
                                            if (activeComp) {
                                                compState = compState.copy(attackMs = v).clamped()
                                                SoundMasterEngine.updateConfig(context) { it.copy(compressor = it.compressor.copy(attackMs = compState.attackMs)) }
                                            }
                                        }
                                    )
                                    LabeledSliderRow(
                                        label = "Release",
                                        valueText = "${"%.1f".format(compState.releaseMs)} ms",
                                        value = compState.releaseMs,
                                        range = 1f..1000f,
                                        onValueChange = { v ->
                                            if (activeComp) {
                                                compState = compState.copy(releaseMs = v).clamped()
                                                SoundMasterEngine.updateConfig(context) { it.copy(compressor = it.compressor.copy(releaseMs = compState.releaseMs)) }
                                            }
                                        }
                                    )
                                    LabeledSliderRow(
                                        label = "Ratio",
                                        valueText = "${"%.1f".format(compState.ratio)}:1",
                                        value = compState.ratio,
                                        range = 1f..20f,
                                        onValueChange = { v ->
                                            if (activeComp) {
                                                compState = compState.copy(ratio = v).clamped()
                                                SoundMasterEngine.updateConfig(context) { it.copy(compressor = it.compressor.copy(ratio = compState.ratio)) }
                                            }
                                        }
                                    )
                                    LabeledSliderRow(
                                        label = "Frequency",
                                        valueText = "${compState.frequencyHz.toInt()} Hz",
                                        value = compState.frequencyHz,
                                        range = 20f..20_000f,
                                        onValueChange = { v ->
                                            if (activeComp) {
                                                compState = compState.copy(frequencyHz = v).clamped()
                                            }
                                        }
                                    )
                                    LabeledSliderRow(
                                        label = "Threshold",
                                        valueText = "${"%.1f".format(compState.thresholdDb)} dB",
                                        value = compState.thresholdDb,
                                        range = -60f..0f,
                                        onValueChange = { v ->
                                            if (activeComp) {
                                                compState = compState.copy(thresholdDb = v).clamped()
                                                SoundMasterEngine.updateConfig(context) { it.copy(compressor = it.compressor.copy(thresholdDb = compState.thresholdDb)) }
                                            }
                                        }
                                    )
                                    LabeledSliderRow(
                                        label = "Makeup Gain",
                                        valueText = "+${"%.1f".format(compState.makeupGainDb)} dB",
                                        value = compState.makeupGainDb,
                                        range = 0f..40f,
                                        onValueChange = { v ->
                                            if (activeComp) {
                                                compState = compState.copy(makeupGainDb = v).clamped()
                                                SoundMasterEngine.updateConfig(context) { it.copy(compressor = it.compressor.copy(makeupGainDb = compState.makeupGainDb)) }
                                            }
                                        }
                                    )
                                }
                                LabeledSliderRow(
                                    label = "Balance",
                                    valueText = when {
                                        abs(config.channelBalance) < 0.05f -> "Center"
                                        config.channelBalance < 0f -> "L ${(-config.channelBalance * 100).toInt()}%"
                                        else -> "R ${(config.channelBalance * 100).toInt()}%"
                                    },
                                    value = config.channelBalance,
                                    range = -1f..1f,
                                    onValueChange = { v ->
                                        compState = compState.copy(balance = v).clamped()
                                        SoundMasterEngine.updateConfig(context) { it.copy(channelBalance = compState.balance) }
                                    }
                                )
                                LabeledSliderRow(
                                    label = "Master Volume",
                                    valueText = "${compState.masterVolumePercent}%",
                                    value = compState.masterVolumePercent.toFloat(),
                                    range = 0f..100f,
                                    onValueChange = { v ->
                                        compState = compState.copy(masterVolumePercent = v.toInt()).clamped()
                                    }
                                )
                                OutlinedButton(
                                    onClick = {
                                        compState = SoundMasterCompressorState(enabled = compState.enabled)
                                        SoundMasterEngine.updateConfig(context) {
                                            it.copy(
                                                channelBalance = 0f,
                                                compressor = it.compressor.copy(
                                                    attackMs = compState.attackMs,
                                                    releaseMs = compState.releaseMs,
                                                    ratio = compState.ratio,
                                                    thresholdDb = compState.thresholdDb,
                                                    makeupGainDb = compState.makeupGainDb
                                                )
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Reset Compressor & Balance") }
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
                                        }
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
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Outlined.AudioFile, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Select .WAV Impulse Response (max 2 MB)")
                                }
                            }
                        }
                    }

                    2 -> {
                        // Unified Preset Search, Filter & Importers (Schema + AutoEQ + PA-CEQ)
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Presets & Importers", fontWeight = FontWeight.SemiBold)
                                    OutlinedTextField(
                                        value = presetSearchQuery,
                                        onValueChange = { presetSearchQuery = it },
                                        placeholder = { Text("Search presets (AutoEQ, PA-CEQ, User)...") },
                                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(null to "All", "User" to "User", "Built-in" to "Built-in", "AutoEQ" to "AutoEQ", "PA-CEQ" to "PA-CEQ").forEach { (src, label) ->
                                            FilterChip(
                                                selected = presetSourceFilter == src,
                                                onClick = { presetSourceFilter = src },
                                                label = { Text(label) }
                                            )
                                        }
                                        SoundMasterEqType.entries.forEach { t ->
                                            FilterChip(
                                                selected = presetTypeFilter == t,
                                                onClick = { presetTypeFilter = if (presetTypeFilter == t) null else t },
                                                label = { Text(t.label) }
                                            )
                                        }
                                        FilterChip(
                                            selected = presetOnlyFavorites,
                                            onClick = { presetOnlyFavorites = !presetOnlyFavorites },
                                            label = { Text("Favorites") }
                                        )
                                        FilterChip(
                                            selected = presetOnlyAssigned,
                                            onClick = { presetOnlyAssigned = !presetOnlyAssigned },
                                            label = { Text("Assigned") }
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { showImportDialog = true }, modifier = Modifier.weight(1f)) {
                                            Text("Import AutoEQ / PA-CEQ")
                                        }
                                        OutlinedButton(onClick = { showGitHubDialog = true }, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Fetch GitHub")
                                        }
                                    }
                                }
                            }
                        }

                        val filteredSchemaPresets = SoundMasterPresetCodec.searchAndFilter(
                            presets = userSchemaPresets,
                            query = presetSearchQuery,
                            sourceFilter = presetSourceFilter,
                            typeFilter = presetTypeFilter,
                            onlyFavorites = presetOnlyFavorites,
                            onlyAssigned = presetOnlyAssigned
                        )
                        items(filteredSchemaPresets, key = { it.id }) { sp ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(sp.name, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${sp.source} • ${sp.type.label} • ${sp.bands.size} bands • Preamp ${sp.preampDb} dB",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = {
                                        SoundMasterEngine.updateConfig(context) { cfg ->
                                            val updatedBands = cfg.bands.mapIndexed { idx, b ->
                                                val targetGain = sp.bands.getOrNull(idx)?.gainDb ?: b.gainDb
                                                b.copy(gainDb = targetGain)
                                            }
                                            cfg.copy(preampDb = sp.preampDb, bands = updatedBands, activeAutoEqName = sp.name)
                                        }
                                        Toast.makeText(context, "Applied ${sp.name}", Toast.LENGTH_SHORT).show()
                                    }) { Text("Apply") }
                                }
                            }
                        }

                        // AutoEQ Offline Catalog
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        AutoEqRepository.ATTRIBUTION_TEXT,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (config.activeAutoEqName != null) {
                                        Text(
                                            "Active Target: ${config.activeAutoEqName}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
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
                                            onClick = { showGitHubDialog = true },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Fetch GitHub", fontSize = 12.sp)
                                        }
                                    }
                                    OutlinedTextField(
                                        value = autoEqQuery,
                                        onValueChange = { autoEqQuery = it },
                                        placeholder = { Text("Search headphones or IEMs...") },
                                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        val filteredTargets = AutoEqRepository.OFFLINE_PROFILES.filter {
                            autoEqQuery.isBlank() ||
                                it.model.contains(autoEqQuery, ignoreCase = true) ||
                                it.brand.contains(autoEqQuery, ignoreCase = true)
                        }
                        items(filteredTargets, key = { it.id }) { target ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        SoundMasterEngine.applyAutoEqTarget(context, target)
                                        Toast.makeText(context, "Applied ${target.brand} ${target.model}", Toast.LENGTH_SHORT).show()
                                    },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${target.brand} ${target.model}", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${target.source} • ${target.filters.size} filters • Preamp ${target.preampDb} dB",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { SoundMasterEngine.applyAutoEqTarget(context, target) }) {
                                        Text("Apply")
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        // Audio Compatibility & Volume-Key Permission (Honest Status)
                        item {
                            val clipboard = LocalClipboardManager.current
                            val adbCmd = AudioCompatibilityManager.buildVolumeKeyAdbCommand(context.packageName)
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Audio Compatibility & Permissions", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${compatReport.manufacturer} ${compatReport.model} · Android ${compatReport.androidVersion} (API ${compatReport.apiLevel})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilterChip(selected = compatReport.perSessionEqSupport == AudioFeatureSupport.SUPPORTED, onClick = {}, label = { Text("Session EQ: ${compatReport.perSessionEqSupport.label}") })
                                        FilterChip(selected = compatReport.dynamicsProcessingSupport == AudioFeatureSupport.SUPPORTED, onClick = {}, label = { Text("Dynamics: ${compatReport.dynamicsProcessingSupport.label}") })
                                        FilterChip(selected = compatReport.globalEqSupport == AudioFeatureSupport.SUPPORTED_WITH_ROOT, onClick = {}, label = { Text("Global EQ: ${compatReport.globalEqSupport.label}") })
                                        FilterChip(selected = compatReport.hasVolumeKeyLongPressPermission, onClick = {}, label = { Text("Vol Key: ${if (compatReport.hasVolumeKeyLongPressPermission) "Granted" else "Not Granted"}") })
                                    }
                                    Text(adbCmd, style = OmniTokens.terminalTypography(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(adbCmd))
                                                Toast.makeText(context, "Copied ADB command", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Copy ADB Cmd") }
                                        Button(
                                            onClick = {
                                                val granted = AudioCompatibilityManager.grantVolumeKeyLongPressViaShizuku(context)
                                                compatReport = AudioCompatibilityManager.inspect(context)
                                                Toast.makeText(
                                                    context,
                                                    if (granted) "Volume-key permission granted & verified" else "Grant failed — run ADB command or start Shizuku",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Grant via Shizuku") }
                                    }
                                }
                            }
                        }

                        // Per-Output Profiles
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Per-Output Device Profiles", fontWeight = FontWeight.SemiBold)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutputProfileType.entries.forEach { profile ->
                                            FilterChip(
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
                                            }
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
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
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
    }

    if (showImportDialog) {
        var nameInput by remember { mutableStateOf("Custom ParametricEQ") }
        var textInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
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
                        val trimmed = textInput.trim()
                        when {
                            trimmed.startsWith("{") || trimmed.startsWith("[") -> {
                                val res = if (trimmed.startsWith("{") && trimmed.contains("\"bands\"")) {
                                    runCatching {
                                        val p = SoundMasterPresetCodec.fromJson(trimmed)
                                        PresetImportResult(listOf(p), emptyList(), emptyList())
                                    }.getOrElse { PresetImportResult(emptyList(), emptyList(), listOf(it.message ?: "Invalid JSON")) }
                                } else {
                                    SoundMasterPresetImporters.importPowerampJson(trimmed)
                                }
                                if (res.imported.isNotEmpty()) {
                                    userSchemaPresets = SoundMasterPresetCodec.deduplicate(userSchemaPresets + res.imported)
                                    showImportDialog = false
                                    Toast.makeText(context, "Imported ${res.imported.size} preset(s)", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, res.errors.firstOrNull() ?: "Import failed", Toast.LENGTH_LONG).show()
                                }
                            }
                            trimmed.contains("GraphicEQ:", ignoreCase = true) -> {
                                val res = SoundMasterPresetImporters.parseAutoEqGraphicText(trimmed, nameInput)
                                if (res.imported.isNotEmpty()) {
                                    userSchemaPresets = SoundMasterPresetCodec.deduplicate(userSchemaPresets + res.imported)
                                    showImportDialog = false
                                    Toast.makeText(context, "Imported Graphic AutoEQ (${res.imported.first().bands.size} bands)", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, res.errors.firstOrNull() ?: "Parse failed", Toast.LENGTH_LONG).show()
                                }
                            }
                            else -> {
                                val schemaRes = SoundMasterPresetImporters.parseAutoEqParametricText(trimmed, nameInput)
                                if (schemaRes.imported.isNotEmpty()) {
                                    userSchemaPresets = SoundMasterPresetCodec.deduplicate(userSchemaPresets + schemaRes.imported)
                                }
                                AutoEqRepository.parseParametricEqText(textInput, nameInput).onSuccess { target ->
                                    SoundMasterEngine.applyAutoEqTarget(context, target)
                                    showImportDialog = false
                                    Toast.makeText(context, "Imported ${target.filters.size} bands", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Parse failed", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }) { Text("Import & Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    schemaImportJson?.let { exported ->
        AlertDialog(
            onDismissRequest = { schemaImportJson = null },
            title = { Text("Exported SoundMaster Preset JSON") },
            text = {
                OutlinedTextField(value = exported, onValueChange = {}, readOnly = true, maxLines = 10)
            },
            confirmButton = {
                TextButton(onClick = { schemaImportJson = null }) { Text("Close") }
            }
        )
    }

    if (showGitHubDialog) {
        var relPath by remember { mutableStateOf("oratory1990/harman_over-ear_2018/Sennheiser HD 650/Sennheiser HD 650 ParametricEQ.txt") }
        var modelName by remember { mutableStateOf("Sennheiser HD 650") }
        AlertDialog(
            onDismissRequest = { showGitHubDialog = false },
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
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    val barColor = primaryColor.copy(alpha = 0.28f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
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

                    // Combined Frequency Response Curve
                    val minLog = ln(20.0).toFloat()
                    val maxLog = ln(20000.0).toFloat()
                    val path = Path()
                    curvePoints.forEachIndexed { idx, (freq, db) ->
                        val x = ((ln(freq.toDouble()).toFloat() - minLog) / (maxLog - minLog)) * w
                        val y = ((15f - db.coerceIn(-15f, 15f)) / 30f) * h
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                Switch(checked = enabled, onCheckedChange = onToggle)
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
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}
