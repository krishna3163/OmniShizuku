// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.haptics

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.ui.compose.bounceScale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomHapticScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val hardware = remember { CustomHapticEngine.getHardwareInfo(context) }
    var settings by remember { mutableStateOf(CustomHapticEngine.loadSettings(context)) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    var editorName by remember { mutableStateOf("My Pattern") }
    var editorPulses by remember {
        mutableStateOf(listOf(HapticPulse(50, 70, 200), HapticPulse(90, 0, 230)))
    }
    var editorRepeat by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                CustomHapticEngine.stop(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            CustomHapticEngine.stop(context)
        }
    }

    fun updateSettings(next: CustomHapticSettings) {
        settings = next
        CustomHapticEngine.saveSettings(context, next)
    }

    fun play(pattern: HapticPattern, intensityOverride: Int? = null) {
        if (!settings.enabled) {
            Toast.makeText(context, "Enable Custom Haptics first.", Toast.LENGTH_SHORT).show()
            return
        }
        val res = CustomHapticEngine.playPattern(
            context = context,
            pattern = pattern,
            intensityOverride = intensityOverride,
            durationScale = settings.durationScale
        )
        res.onFailure {
            Toast.makeText(context, it.message ?: "Vibration failed", Toast.LENGTH_SHORT).show()
        }
    }

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = ToolboxPalette.TextPrimary,
        checkedTrackColor = ToolboxPalette.SwitchOrange,
        uncheckedThumbColor = ToolboxPalette.TextSecondary,
        uncheckedTrackColor = ToolboxPalette.SwitchOff
    )

    val sliderColors = SliderDefaults.colors(
        thumbColor = ToolboxPalette.SwitchOrange,
        activeTrackColor = ToolboxPalette.SwitchOrange,
        inactiveTrackColor = ToolboxPalette.Divider
    )

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    titleContentColor = ToolboxPalette.TextPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        "Custom Haptic",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Enable & intensity header card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = ToolboxPalette.CardSurface,
                border = BorderStroke(1.dp, ToolboxPalette.Divider)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HexSocketBadge(
                                icon = Icons.Outlined.Vibration,
                                size = 44.dp,
                                containerColor = if (settings.enabled && hardware.hasVibrator) {
                                    ToolboxPalette.PlugActiveBlueGrey
                                } else {
                                    ToolboxPalette.SocketHoleDark
                                },
                                contentColor = ToolboxPalette.TextPrimary,
                                showSocketPins = true
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (hardware.hasVibrator) "Vibrator Hardware Ready" else "No Vibrator Detected",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hardware.hasVibrator) Color(0xFF86EFAC) else ToolboxPalette.SwitchOrange
                                )
                                Text(
                                    if (hardware.hasAmplitudeControl) "Amplitude control · ${hardware.vibratorCount} motor(s)"
                                    else "On/off waveform fallback",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.TextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = settings.enabled,
                            onCheckedChange = {
                                if (!it) CustomHapticEngine.stop(context)
                                updateSettings(settings.copy(enabled = it))
                            },
                            colors = switchColors
                        )
                    }

                    HorizontalDivider(color = ToolboxPalette.Divider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Global Intensity",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToolboxPalette.TextSecondary
                        )
                        Text(
                            "${(settings.globalIntensity * 100 / 255)}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ToolboxPalette.SwitchOrange
                        )
                    }
                    Slider(
                        value = settings.globalIntensity.toFloat(),
                        onValueChange = { updateSettings(settings.copy(globalIntensity = it.toInt())) },
                        valueRange = 20f..255f,
                        colors = sliderColors
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Duration Scale",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToolboxPalette.TextSecondary
                        )
                        Text(
                            "${"%.2f".format(settings.durationScale)}x",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ToolboxPalette.SwitchOrange
                        )
                    }
                    Slider(
                        value = settings.durationScale,
                        onValueChange = { updateSettings(settings.copy(durationScale = it)) },
                        valueRange = 0.5f..2.0f,
                        colors = sliderColors
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = ToolboxPalette.CardSurface,
                border = BorderStroke(1.dp, ToolboxPalette.Divider)
            ) {
                ToolboxSegmentedRow(
                    options = listOf("Presets", "Editor", "Hardware"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    modifier = Modifier.padding(6.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        val allPatterns = CustomHapticEngine.builtInPatterns + settings.customPatterns
                        allPatterns.forEach { pattern ->
                            val interaction = remember { MutableInteractionSource() }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bounceScale(interaction, pressedScale = 0.985f),
                                shape = RoundedCornerShape(20.dp),
                                color = ToolboxPalette.CardSurface,
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    HexSocketBadge(
                                        icon = Icons.Outlined.Vibration,
                                        size = 40.dp,
                                        containerColor = ToolboxPalette.SocketHoleDark,
                                        contentColor = ToolboxPalette.BannerText,
                                        showSocketPins = false
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            pattern.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ToolboxPalette.TextPrimary
                                        )
                                        Text(
                                            "${pattern.pulses.size} pulse(s)${if (pattern.repeat) " · Repeating" else ""}" +
                                                if (pattern.description.isNotBlank()) " · ${pattern.description}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ToolboxPalette.TextSecondary
                                        )
                                    }
                                    IconButton(onClick = { play(pattern, settings.globalIntensity) }) {
                                        Icon(
                                            Icons.Outlined.PlayArrow,
                                            contentDescription = "Preview",
                                            tint = ToolboxPalette.ActivePillBg
                                        )
                                    }
                                    IconButton(onClick = {
                                        val copy = pattern.copy(
                                            id = UUID.randomUUID().toString(),
                                            name = "${pattern.name} Copy",
                                            isBuiltIn = false
                                        )
                                        updateSettings(settings.copy(customPatterns = settings.customPatterns + copy))
                                    }) {
                                        Icon(
                                            Icons.Outlined.ContentCopy,
                                            contentDescription = "Duplicate",
                                            tint = ToolboxPalette.TextSecondary
                                        )
                                    }
                                    if (!pattern.isBuiltIn) {
                                        IconButton(onClick = {
                                            updateSettings(settings.copy(customPatterns = settings.customPatterns.filterNot { it.id == pattern.id }))
                                        }) {
                                            Icon(
                                                Icons.Outlined.Delete,
                                                contentDescription = "Delete",
                                                tint = ToolboxPalette.SwitchOrange
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ToolboxTipRow(
                            text = "Duplicate any built-in preset to tweak its pulses or use the Editor tab to build custom waveforms."
                        )
                    }

                    1 -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = ToolboxPalette.CardSurface,
                            border = BorderStroke(1.dp, ToolboxPalette.Divider)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = editorName,
                                    onValueChange = { editorName = it },
                                    label = { Text("Pattern Name") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = ToolboxPalette.TextPrimary,
                                        unfocusedTextColor = ToolboxPalette.TextPrimary,
                                        focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
                                        unfocusedBorderColor = ToolboxPalette.Divider,
                                        focusedLabelColor = ToolboxPalette.BannerText,
                                        unfocusedLabelColor = ToolboxPalette.TextSecondary,
                                        cursorColor = ToolboxPalette.SwitchOrange,
                                        focusedContainerColor = ToolboxPalette.CardSurfaceElevated,
                                        unfocusedContainerColor = ToolboxPalette.SocketHoleDark
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Repeat pattern",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ToolboxPalette.TextPrimary
                                    )
                                    Switch(
                                        checked = editorRepeat,
                                        onCheckedChange = { editorRepeat = it },
                                        colors = switchColors
                                    )
                                }
                                editorPulses.forEachIndexed { index, pulse ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        color = ToolboxPalette.CardSurfaceElevated,
                                        border = BorderStroke(1.dp, ToolboxPalette.Divider)
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "Pulse #${index + 1}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ToolboxPalette.TextPrimary
                                                )
                                                if (editorPulses.size > 1) {
                                                    IconButton(onClick = {
                                                        editorPulses = editorPulses.filterIndexed { i, _ -> i != index }
                                                    }) {
                                                        Icon(
                                                            Icons.Outlined.Delete,
                                                            contentDescription = "Remove pulse",
                                                            tint = ToolboxPalette.SwitchOrange,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                "Duration: ${pulse.durationMs} ms · Pause: ${pulse.pauseAfterMs} ms · Strength: ${pulse.amplitude}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ToolboxPalette.TextSecondary
                                            )
                                            Slider(
                                                value = pulse.durationMs.toFloat(),
                                                onValueChange = { v ->
                                                    editorPulses = editorPulses.toMutableList().apply { this[index] = pulse.copy(durationMs = v.toLong()) }
                                                },
                                                valueRange = 10f..600f,
                                                colors = sliderColors
                                            )
                                            Slider(
                                                value = pulse.pauseAfterMs.toFloat(),
                                                onValueChange = { v ->
                                                    editorPulses = editorPulses.toMutableList().apply { this[index] = pulse.copy(pauseAfterMs = v.toLong()) }
                                                },
                                                valueRange = 0f..800f,
                                                colors = sliderColors
                                            )
                                            Slider(
                                                value = pulse.amplitude.toFloat(),
                                                onValueChange = { v ->
                                                    editorPulses = editorPulses.toMutableList().apply { this[index] = pulse.copy(amplitude = v.toInt()) }
                                                },
                                                valueRange = 20f..255f,
                                                colors = sliderColors
                                            )
                                        }
                                    }
                                }
                                OutlinedButton(
                                    onClick = { editorPulses = editorPulses + HapticPulse(50, 80, 180) },
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Pulse")
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { play(HapticPattern(name = editorName, pulses = editorPulses, repeat = editorRepeat)) },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ToolboxPalette.ActivePillBg,
                                            contentColor = ToolboxPalette.ActivePillText
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Preview", fontWeight = FontWeight.SemiBold)
                                    }
                                    OutlinedButton(
                                        onClick = { CustomHapticEngine.stop(context) },
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.SwitchOrange),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Stop")
                                    }
                                }
                                Button(
                                    onClick = {
                                        val cleanName = editorName.trim().ifBlank { "Custom ${settings.customPatterns.size + 1}" }
                                        val newPat = HapticPattern(
                                            name = cleanName,
                                            pulses = editorPulses,
                                            repeat = editorRepeat,
                                            isBuiltIn = false,
                                            description = "User waveform"
                                        )
                                        updateSettings(settings.copy(customPatterns = settings.customPatterns + newPat))
                                        Toast.makeText(context, "Saved \"$cleanName\"", Toast.LENGTH_SHORT).show()
                                        selectedTab = 0
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ToolboxPalette.ActivePillBg,
                                        contentColor = ToolboxPalette.ActivePillText
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    Text("Save Custom Pattern", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    2 -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = ToolboxPalette.CardSurface,
                            border = BorderStroke(1.dp, ToolboxPalette.Divider)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Device Haptic Capabilities",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ToolboxPalette.TextPrimary
                                )
                                HorizontalDivider(color = ToolboxPalette.Divider)
                                HapticCapabilityRow("Vibrator available", if (hardware.hasVibrator) "Yes" else "No")
                                HapticCapabilityRow(
                                    "Amplitude control",
                                    if (hardware.hasAmplitudeControl) "Supported" else "Duration-only fallback"
                                )
                                HapticCapabilityRow("Motor count", hardware.vibratorCount.toString())
                                HapticCapabilityRow("Android API level", hardware.sdkInt.toString())
                            }
                        }

                        HowItWorksCard(
                            text = "Safe battery & accessibility limits are always respected. Patterns are capped to prevent excessive motor heating and automatically stop when leaving the screen."
                        )
                    }
                }
                Spacer(Modifier.height(bottomPadding + 16.dp))
            }
        }
    }
}

@Composable
private fun HapticCapabilityRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = ToolboxPalette.TextSecondary
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = ToolboxPalette.TextPrimary
        )
    }
}
