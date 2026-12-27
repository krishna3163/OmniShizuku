// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.haptics

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.compose.BounceDefaults
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillTabBar
import moe.shizuku.manager.ui.compose.bounceScale
import java.util.UUID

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

    LabToolScaffold(
        title = "Custom Haptic",
        bottomPadding = bottomPadding,
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Enable & intensity header glass card
            GlassPillSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                containerColor = GlassPillDefaults.containerColor(alpha = 0.72f),
                borderBrush = GlassPillDefaults.containerBorderBrush(),
                tonalElevation = 4.dp
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (hardware.hasVibrator) "Vibrator Hardware Ready" else "No Vibrator Detected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (hardware.hasVibrator) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                            Text(
                                if (hardware.hasAmplitudeControl) "Amplitude control supported · ${hardware.vibratorCount} motor(s)"
                                else "On/off waveform fallback mode (no amplitude control)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.enabled,
                            onCheckedChange = {
                                if (!it) CustomHapticEngine.stop(context)
                                updateSettings(settings.copy(enabled = it))
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Global Intensity", style = MaterialTheme.typography.labelMedium)
                        Text("${(settings.globalIntensity * 100 / 255)}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = settings.globalIntensity.toFloat(),
                        onValueChange = { updateSettings(settings.copy(globalIntensity = it.toInt())) },
                        valueRange = 20f..255f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Duration Scale", style = MaterialTheme.typography.labelMedium)
                        Text("${"%.2f".format(settings.durationScale)}x", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = settings.durationScale,
                        onValueChange = { updateSettings(settings.copy(durationScale = it)) },
                        valueRange = 0.5f..2.0f
                    )
                }
            }

            SlidingPillTabBar(
                tabs = listOf("Presets", "Editor", "Hardware"),
                selectedIndex = selectedTab,
                onTabSelected = { selectedTab = it },
                modifier = Modifier.fillMaxWidth()
            )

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
                            GlassPillSurface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bounceScale(interaction, pressedScale = 0.985f),
                                shape = RoundedCornerShape(18.dp),
                                containerColor = GlassPillDefaults.containerColor(alpha = 0.66f),
                                borderBrush = GlassPillDefaults.containerBorderBrush(),
                                tonalElevation = 2.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Outlined.Vibration,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(pattern.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${pattern.pulses.size} pulse(s)${if (pattern.repeat) " · Repeating" else ""}" +
                                                if (pattern.description.isNotBlank()) " · ${pattern.description}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { play(pattern, settings.globalIntensity) }) {
                                        Icon(Icons.Outlined.PlayArrow, contentDescription = "Preview", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = {
                                        val copy = pattern.copy(
                                            id = UUID.randomUUID().toString(),
                                            name = "${pattern.name} Copy",
                                            isBuiltIn = false
                                        )
                                        updateSettings(settings.copy(customPatterns = settings.customPatterns + copy))
                                    }) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate")
                                    }
                                    if (!pattern.isBuiltIn) {
                                        IconButton(onClick = {
                                            updateSettings(settings.copy(customPatterns = settings.customPatterns.filterNot { it.id == pattern.id }))
                                        }) {
                                            Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.68f),
                            borderBrush = GlassPillDefaults.containerBorderBrush()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = editorName,
                                    onValueChange = { editorName = it },
                                    label = { Text("Pattern Name") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Repeat pattern", style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = editorRepeat, onCheckedChange = { editorRepeat = it })
                                }
                                editorPulses.forEachIndexed { index, pulse ->
                                    GlassPillSurface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        containerColor = GlassPillDefaults.containerColor(alpha = 0.55f)
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Pulse #${index + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                                if (editorPulses.size > 1) {
                                                    IconButton(onClick = {
                                                        editorPulses = editorPulses.filterIndexed { i, _ -> i != index }
                                                    }) {
                                                        Icon(Icons.Outlined.Delete, contentDescription = "Remove pulse", modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                            Text("Duration: ${pulse.durationMs} ms · Pause: ${pulse.pauseAfterMs} ms · Strength: ${pulse.amplitude}", style = MaterialTheme.typography.bodySmall)
                                            Slider(
                                                value = pulse.durationMs.toFloat(),
                                                onValueChange = { v ->
                                                    editorPulses = editorPulses.toMutableList().apply { this[index] = pulse.copy(durationMs = v.toLong()) }
                                                },
                                                valueRange = 10f..600f
                                            )
                                            Slider(
                                                value = pulse.pauseAfterMs.toFloat(),
                                                onValueChange = { v ->
                                                    editorPulses = editorPulses.toMutableList().apply { this[index] = pulse.copy(pauseAfterMs = v.toLong()) }
                                                },
                                                valueRange = 0f..800f
                                            )
                                            Slider(
                                                value = pulse.amplitude.toFloat(),
                                                onValueChange = { v ->
                                                    editorPulses = editorPulses.toMutableList().apply { this[index] = pulse.copy(amplitude = v.toInt()) }
                                                },
                                                valueRange = 20f..255f
                                            )
                                        }
                                    }
                                }
                                OutlinedButton(
                                    onClick = { editorPulses = editorPulses + HapticPulse(50, 80, 180) },
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, GlassPillDefaults.containerBorderColor()),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Pulse")
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    FilledTonalButton(
                                        onClick = { play(HapticPattern(name = editorName, pulses = editorPulses, repeat = editorRepeat)) },
                                        shape = CircleShape,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Preview")
                                    }
                                    OutlinedButton(
                                        onClick = { CustomHapticEngine.stop(context) },
                                        shape = CircleShape,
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
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Save Custom Pattern")
                                }
                            }
                        }
                    }

                    2 -> {
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.68f),
                            borderBrush = GlassPillDefaults.containerBorderBrush()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Device Haptic Capabilities", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Vibrator available: ${if (hardware.hasVibrator) "Yes" else "No"}")
                                Text("Amplitude control: ${if (hardware.hasAmplitudeControl) "Supported" else "Not supported (duration-only fallback)"}")
                                Text("Motor count: ${hardware.vibratorCount}")
                                Text("Android API level: ${hardware.sdkInt}")
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Safe battery & accessibility limits are always respected. Patterns are capped to prevent excessive motor heating.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(bottomPadding + 16.dp))
            }
        }
    }
}
