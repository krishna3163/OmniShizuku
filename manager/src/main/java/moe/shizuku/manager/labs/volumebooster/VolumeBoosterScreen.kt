// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.volumebooster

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillTabBar

@Composable
fun VolumeBoosterScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var store by remember { mutableStateOf(VolumeBoosterEngine.loadStore(context)) }
    var streams by remember { mutableStateOf(VolumeBoosterEngine.readStreams(context)) }
    val outputs = remember { VolumeBoosterEngine.getOutputDevices(context) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var presetName by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            if (!store.boostEnabled) VolumeBoosterEngine.releaseEnhancer()
        }
    }

    LabToolScaffold(
        title = "Volume Booster",
        subtitle = "Per-stream volume controls, safe DSP loudness boost & presets.",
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
                            Text("Safe DSP Loudness Boost", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Perceived loudness enhancement (max +8 dB). Never bypasses hardware limits.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = store.boostEnabled,
                            onCheckedChange = { enabled ->
                                VolumeBoosterEngine.applyBoost(context, enabled, store.boostPercent)
                                    .onSuccess {
                                        store = VolumeBoosterEngine.loadStore(context)
                                        Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure {
                                        Toast.makeText(context, "DSP boost unavailable: ${it.message}", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Boost Intensity", style = MaterialTheme.typography.labelMedium)
                        Text("${store.boostPercent}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = store.boostPercent.toFloat(),
                        onValueChange = { v ->
                            val pct = v.toInt()
                            store = store.copy(boostPercent = pct)
                            if (store.boostEnabled) VolumeBoosterEngine.applyBoost(context, true, pct)
                        },
                        valueRange = 0f..100f
                    )
                    if (outputs.isNotEmpty()) {
                        Text("Outputs: ${outputs.joinToString()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            SlidingPillTabBar(
                tabs = listOf("Streams", "Presets", "History"),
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
                        streams.forEach { st ->
                            GlassPillSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                containerColor = GlassPillDefaults.containerColor(alpha = 0.66f),
                                borderBrush = GlassPillDefaults.containerBorderBrush()
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(st.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text("${st.percent}% (${st.current}/${st.max})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Slider(
                                        value = st.current.toFloat(),
                                        onValueChange = { v ->
                                            val nextVal = v.toInt()
                                            VolumeBoosterEngine.setStreamVolume(context, st.streamType, nextVal, st.label)
                                            streams = VolumeBoosterEngine.readStreams(context)
                                            store = VolumeBoosterEngine.loadStore(context)
                                        },
                                        valueRange = st.min.toFloat()..st.max.toFloat()
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = presetName,
                                onValueChange = { presetName = it },
                                label = { Text("Save current levels as preset") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = presetName.trim().isNotEmpty(),
                                shape = CircleShape,
                                onClick = {
                                    val p = VolumePreset(
                                        name = presetName.trim(),
                                        levelsByStream = streams.associate { it.streamType to it.current },
                                        boostMb = store.boostPercent
                                    )
                                    val next = store.copy(presets = store.presets + p)
                                    store = next
                                    VolumeBoosterEngine.saveStore(context, next)
                                    presetName = ""
                                }
                            ) { Text("Save") }
                        }
                        store.presets.forEach { preset ->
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
                                        Text("Boost: ${preset.boostMb}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    FilledTonalButton(
                                        shape = CircleShape,
                                        onClick = {
                                            preset.levelsByStream.forEach { (type, lvl) ->
                                                VolumeBoosterEngine.setStreamVolume(context, type, lvl, preset.name)
                                            }
                                            streams = VolumeBoosterEngine.readStreams(context)
                                            Toast.makeText(context, "Applied ${preset.name}", Toast.LENGTH_SHORT).show()
                                        }
                                    ) { Text("Apply") }
                                    IconButton(onClick = {
                                        val next = store.copy(presets = store.presets.filterNot { it.id == preset.id })
                                        store = next
                                        VolumeBoosterEngine.saveStore(context, next)
                                    }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        if (store.history.isEmpty()) {
                            Text("No adjustments recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            store.history.forEach { item ->
                                GlassPillSurface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    containerColor = GlassPillDefaults.containerColor(alpha = 0.60f)
                                ) {
                                    Text(item, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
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
