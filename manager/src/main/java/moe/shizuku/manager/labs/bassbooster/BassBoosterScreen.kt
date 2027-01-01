// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.bassbooster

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
import androidx.compose.material.icons.outlined.GraphicEq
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
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxSliderCard
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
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
                        "Bass Booster",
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
                    if (settings.enabled) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider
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
                                icon = Icons.Outlined.GraphicEq,
                                size = 44.dp,
                                containerColor = if (settings.enabled) {
                                    ToolboxPalette.PlugActiveBlueGrey
                                } else {
                                    ToolboxPalette.SocketHoleDark
                                },
                                contentColor = ToolboxPalette.TextPrimary,
                                showSocketPins = true
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Bass Boost (${settings.activePresetName})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ToolboxPalette.TextPrimary
                                )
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
                                        ToolboxPalette.SwitchOrange
                                    } else {
                                        ToolboxPalette.TextSecondary
                                    }
                                )
                            }
                        }
                        Switch(
                            checked = settings.enabled,
                            onCheckedChange = { applyNext(settings.copy(enabled = it), showToast = true) },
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
                            "Bass Intensity",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToolboxPalette.TextSecondary
                        )
                        Text(
                            "${settings.strengthPercent}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ToolboxPalette.SwitchOrange
                        )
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
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = ToolboxPalette.SwitchOrange,
                            activeTrackColor = ToolboxPalette.SwitchOrange,
                            inactiveTrackColor = ToolboxPalette.Divider
                        )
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
                    options = listOf("Bands", "Presets"),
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
                if (selectedTab == 0) {
                    bandLabels.forEachIndexed { idx, label ->
                        val offset = settings.bandOffsets.getOrElse(idx) { 0 }
                        ToolboxSliderCard(
                            label = label,
                            valueText = "${if (offset >= 0) "+" else ""}${offset * 1.5} dB",
                            value = offset.toFloat(),
                            valueRange = -6f..6f,
                            onValueChange = { v ->
                                val nextBands = settings.bandOffsets.toMutableList().apply {
                                    while (size <= idx) add(0)
                                    this[idx] = v.roundToInt().coerceIn(-6, 6)
                                }
                                applyNext(settings.copy(bandOffsets = nextBands, activePresetName = "Custom"), persist = false)
                            },
                            onValueChangeFinished = { BassBoosterEngine.saveSettings(context, settings) }
                        )
                    }
                    OutlinedButton(
                        onClick = { applyNext(settings.copy(strengthPercent = 0, bandOffsets = listOf(0, 0, 0, 0, 0), activePresetName = "Flat"), showToast = true) },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, ToolboxPalette.Divider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Reset Bass Bands", fontWeight = FontWeight.Medium)
                    }

                    HowItWorksCard(
                        text = "Applies Android's native BassBoost effect plus low-end EQ band offsets. Avoid stacking Bass Booster and SoundMaster bass boost simultaneously to prevent distortion."
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = presetName,
                            onValueChange = { presetName = it },
                            label = { Text("Save custom bass profile") },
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
                                val p = BassPreset(
                                    name = presetName.trim(),
                                    strengthPercent = settings.strengthPercent,
                                    bandOffsets = BassBoosterEngine.normalizeBandOffsets(settings.bandOffsets).toList(),
                                    isBuiltIn = false
                                )
                                applyNext(settings.copy(customPresets = settings.customPresets + p, activePresetName = p.name), showToast = true)
                                presetName = ""
                            }
                        ) {
                            Text("Save", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    (BassBoosterEngine.builtInPresets + settings.customPresets).forEach { preset ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = ToolboxPalette.CardSurface,
                            border = BorderStroke(
                                1.dp,
                                if (settings.activePresetName == preset.name) {
                                    ToolboxPalette.PlugActiveBlueGrey
                                } else {
                                    ToolboxPalette.Divider
                                }
                            )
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
                                        "Strength: ${preset.strengthPercent}%",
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
                                ) {
                                    Text("Apply", fontWeight = FontWeight.SemiBold)
                                }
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
                        text = "Keep Bass Intensity at or below 80% on phone speakers to avoid clipping and rattling."
                    )
                }
                Spacer(Modifier.height(bottomPadding + 16.dp))
            }
        }
    }
}
