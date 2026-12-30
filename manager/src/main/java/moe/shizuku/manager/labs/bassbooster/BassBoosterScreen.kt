// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.bassbooster

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillTabBar
import kotlin.math.roundToInt

@Composable
fun BassBoosterScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(BassBoosterEngine.loadSettings(context)) }
    var bandLabels by remember { mutableStateOf(BassBoosterEngine.getActiveBandLabels()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var presetName by remember { mutableStateOf("") }

    val currentEnabled by rememberUpdatedState(settings.enabled)
    DisposableEffect(Unit) {
        onDispose {
            if (!currentEnabled) BassBoosterEngine.release()
        }
    }

    fun applyNext(next: BassBoosterSettings, showToast: Boolean = false, persist: Boolean = true) {
        val previous = settings
        settings = next
        BassBoosterEngine.apply(context, next, persist = persist)
            .onSuccess { msg ->
                statusMessage = msg
                bandLabels = BassBoosterEngine.getActiveBandLabels()
                if (showToast) Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            .onFailure { err ->
                val reverted = if (next.enabled) previous.copy(enabled = false) else previous
                settings = reverted
                val errText = "BassBoost unavailable: ${err.message ?: "effect init failed"}"
                statusMessage = errText
                Toast.makeText(context, errText, Toast.LENGTH_SHORT).show()
            }
    }

    LaunchedEffect(Unit) {
        if (settings.enabled) {
            applyNext(settings, showToast = false, persist = false)
        }
    }

    LabToolScaffold(
        title = "Bass Booster",
        bottomPadding = bottomPadding,
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassPillSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                containerColor = GlassPillDefaults.containerColor(alpha = 0.72f),
                borderBrush = GlassPillDefaults.containerBorderBrush()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Bass Boost (${settings.activePresetName})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            val status = statusMessage
                            Text(
                                when {
                                    status != null && status.startsWith("BassBoost unavailable") -> status
                                    settings.strengthPercent > 80 -> "Warning: High gain may cause speaker clipping."
                                    status != null && settings.enabled -> status
                                    else -> "Coordinate with SoundMaster DSP to avoid double processing."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (settings.strengthPercent > 80 || statusMessage?.startsWith("BassBoost unavailable") == true) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Switch(
                            checked = settings.enabled,
                            onCheckedChange = { applyNext(settings.copy(enabled = it), showToast = true) }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Bass Intensity", style = MaterialTheme.typography.labelMedium)
                        Text("${settings.strengthPercent}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = settings.strengthPercent.toFloat(),
                        onValueChange = {
                            applyNext(
                                settings.copy(strengthPercent = it.roundToInt().coerceIn(0, 100), activePresetName = "Custom"),
                                persist = false
                            )
                        },
                        onValueChangeFinished = { BassBoosterEngine.saveSettings(context, settings) },
                        valueRange = 0f..100f
                    )
                }
            }

            SlidingPillTabBar(
                tabs = listOf("Bands", "Presets"),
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
                if (selectedTab == 0) {
                    bandLabels.forEachIndexed { idx, label ->
                        val offset = settings.bandOffsets.getOrElse(idx) { 0 }
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.66f)
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${if (offset >= 0) "+" else ""}${offset * 1.5} dB", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                                Slider(
                                    value = offset.toFloat(),
                                    onValueChange = { v ->
                                        val nextBands = settings.bandOffsets.toMutableList().apply {
                                            while (size <= idx) add(0)
                                            this[idx] = v.roundToInt().coerceIn(-6, 6)
                                        }
                                        applyNext(settings.copy(bandOffsets = nextBands, activePresetName = "Custom"), persist = false)
                                    },
                                    onValueChangeFinished = { BassBoosterEngine.saveSettings(context, settings) },
                                    valueRange = -6f..6f
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { applyNext(settings.copy(strengthPercent = 0, bandOffsets = listOf(0, 0, 0, 0, 0), activePresetName = "Flat"), showToast = true) },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Reset Bass Bands") }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = presetName,
                            onValueChange = { presetName = it },
                            label = { Text("Save custom bass profile") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = presetName.trim().isNotEmpty(),
                            shape = CircleShape,
                            onClick = {
                                val p = BassPreset(
                                    name = presetName.trim(),
                                    strengthPercent = settings.strengthPercent,
                                    bandOffsets = BassBoosterEngine.normalizeBandOffsets(settings.bandOffsets).toList(),
                                    isBuiltIn = false
                                )
                                applyNext(settings.copy(customPresets = settings.customPresets + p, activePresetName = p.name), showToast = true)
                                presetName = ""
                            }
                        ) { Text("Save") }
                    }
                    (BassBoosterEngine.builtInPresets + settings.customPresets).forEach { preset ->
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.66f)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(preset.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("Strength: ${preset.strengthPercent}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                FilledTonalButton(
                                    shape = CircleShape,
                                    onClick = {
                                        applyNext(
                                            settings.copy(
                                                enabled = true,
                                                strengthPercent = preset.strengthPercent,
                                                bandOffsets = BassBoosterEngine.normalizeBandOffsets(preset.bandOffsets),
                                                activePresetName = preset.name
                                            ),
                                            showToast = true
                                        )
                                    }
                                ) { Text("Apply") }
                                if (!preset.isBuiltIn) {
                                    IconButton(onClick = {
                                        val nextPresetName = if (settings.activePresetName == preset.name) "Custom" else settings.activePresetName
                                        applyNext(
                                            settings.copy(
                                                customPresets = settings.customPresets.filterNot { it.id == preset.id },
                                                activePresetName = nextPresetName
                                            )
                                        )
                                    }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(bottomPadding + 16.dp))
            }
        }
    }
}
