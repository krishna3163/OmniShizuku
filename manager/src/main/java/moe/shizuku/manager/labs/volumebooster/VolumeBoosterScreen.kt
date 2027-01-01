// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.volumebooster

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxSliderCard
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow

@OptIn(ExperimentalMaterial3Api::class)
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
                        "Volume Booster",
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
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = ToolboxPalette.CardSurface,
                border = BorderStroke(
                    1.dp,
                    if (store.boostEnabled) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider
                )
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HexSocketBadge(
                                icon = Icons.Outlined.VolumeUp,
                                size = 44.dp,
                                containerColor = if (store.boostEnabled) {
                                    ToolboxPalette.PlugActiveBlueGrey
                                } else {
                                    ToolboxPalette.SocketHoleDark
                                },
                                contentColor = ToolboxPalette.TextPrimary,
                                showSocketPins = true
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Safe DSP Loudness Boost",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ToolboxPalette.TextPrimary
                                )
                                Text(
                                    "Perceived loudness enhancement (max +8 dB). Respects hardware limits.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.TextSecondary
                                )
                            }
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
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ToolboxPalette.TextPrimary,
                                checkedTrackColor = ToolboxPalette.SwitchOrange,
                                uncheckedThumbColor = ToolboxPalette.TextSecondary,
                                uncheckedTrackColor = ToolboxPalette.SwitchOff
                            )
                        )
                    }

                    HorizontalDivider(color = ToolboxPalette.Divider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Boost Intensity",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToolboxPalette.TextSecondary
                        )
                        Text(
                            "${store.boostPercent}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ToolboxPalette.SwitchOrange
                        )
                    }
                    Slider(
                        value = store.boostPercent.toFloat(),
                        onValueChange = { v ->
                            val pct = v.toInt()
                            store = store.copy(boostPercent = pct)
                            if (store.boostEnabled) VolumeBoosterEngine.applyBoost(context, true, pct)
                        },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = ToolboxPalette.SwitchOrange,
                            activeTrackColor = ToolboxPalette.SwitchOrange,
                            inactiveTrackColor = ToolboxPalette.Divider
                        )
                    )
                    if (outputs.isNotEmpty()) {
                        Text(
                            "Outputs: ${outputs.joinToString()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ToolboxPalette.BannerText
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = ToolboxPalette.CardSurface,
                border = BorderStroke(1.dp, ToolboxPalette.Divider)
            ) {
                ToolboxSegmentedRow(
                    options = listOf("Streams", "Presets", "History"),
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
                        streams.forEach { st ->
                            ToolboxSliderCard(
                                label = st.label,
                                valueText = "${st.percent}% (${st.current}/${st.max})",
                                value = st.current.toFloat(),
                                valueRange = st.min.toFloat()..st.max.toFloat(),
                                onValueChange = { v ->
                                    val nextVal = v.toInt()
                                    VolumeBoosterEngine.setStreamVolume(context, st.streamType, nextVal, st.label)
                                    streams = VolumeBoosterEngine.readStreams(context)
                                    store = VolumeBoosterEngine.loadStore(context)
                                }
                            )
                        }

                        HowItWorksCard(
                            text = "Uses Android's LoudnessEnhancer DSP capped at +8 dB to boost perceived volume safely without exceeding speaker or DAC hardware limits."
                        )
                    }

                    1 -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = presetName,
                                onValueChange = { presetName = it },
                                label = { Text("Save current levels as preset") },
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
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = presetName.trim().isNotEmpty(),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ToolboxPalette.ActivePillBg,
                                    contentColor = ToolboxPalette.ActivePillText,
                                    disabledContainerColor = ToolboxPalette.SocketHoleDark,
                                    disabledContentColor = ToolboxPalette.TextMuted
                                ),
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
                            ) {
                                Text("Save", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        store.presets.forEach { preset ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = ToolboxPalette.CardSurface,
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            preset.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ToolboxPalette.TextPrimary
                                        )
                                        Text(
                                            "Boost: ${preset.boostMb}%",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ToolboxPalette.TextSecondary
                                        )
                                    }
                                    Button(
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ToolboxPalette.ActivePillBg,
                                            contentColor = ToolboxPalette.ActivePillText
                                        ),
                                        onClick = {
                                            preset.levelsByStream.forEach { (type, lvl) ->
                                                VolumeBoosterEngine.setStreamVolume(context, type, lvl, preset.name)
                                            }
                                            streams = VolumeBoosterEngine.readStreams(context)
                                            Toast.makeText(context, "Applied ${preset.name}", Toast.LENGTH_SHORT).show()
                                        }
                                    ) {
                                        Text("Apply", fontWeight = FontWeight.SemiBold)
                                    }
                                    IconButton(onClick = {
                                        val next = store.copy(presets = store.presets.filterNot { it.id == preset.id })
                                        store = next
                                        VolumeBoosterEngine.saveStore(context, next)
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

                        ToolboxTipRow(
                            text = "Save separate presets for speakers, earbuds, and calls so you can switch stream levels in one tap."
                        )
                    }

                    2 -> {
                        if (store.history.isEmpty()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = ToolboxPalette.CardSurface,
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
                            ) {
                                Text(
                                    "No adjustments recorded yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.TextMuted,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            store.history.forEach { item ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = ToolboxPalette.CardSurface,
                                    border = BorderStroke(1.dp, ToolboxPalette.Divider)
                                ) {
                                    Text(
                                        item,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ToolboxPalette.TextSecondary,
                                        modifier = Modifier.padding(14.dp)
                                    )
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
