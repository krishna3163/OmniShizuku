package moe.shizuku.manager.labs.gameboost

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.ui.components.communication.OmniLinearProgress
import moe.shizuku.manager.ui.compose.GroupDivider
import moe.shizuku.manager.ui.compose.SettingsGroup
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme
import moe.shizuku.manager.ui.compose.ShizukuLazyScaffold
import moe.shizuku.manager.ui.theme.OmniTokens

/**
 * Material 3 Expressive Game Boost & Optimize screen inside OmniShizuku Labs.
 * Implements presets, quick actions, power/performance/battery/input/network/system tweaks,
 * GPU renderer selector, small windows, screen recording preferences, auto game mode, and heat alert.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameBoostScreen(
    onNavigateUp: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var activePreset by remember { mutableStateOf(BoostPreset.BALANCED) }
    var pendingPreset by remember { mutableStateOf<BoostPreset?>(null) }
    var settings by remember { mutableStateOf(GameBoostSettings()) }
    val tweakStates = remember { mutableStateMapOf<TweakId, TweakState>() }
    var runningAction by remember { mutableStateOf<QuickActionType?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showGpuDialog by remember { mutableStateOf(false) }

    fun applyTweak(id: TweakId, enable: Boolean) {
        scope.launch {
            GameBoostEngine.applyTweak(id, enable, settings)
                .onSuccess { st ->
                    tweakStates[id] = st
                    statusBanner = "${id.title}: ${st.verifiedText}"
                }
                .onFailure { err ->
                    tweakStates[id] = TweakState(enabled = !enable, lastError = err.message)
                    statusBanner = "${id.title} failed: ${err.message}"
                }
        }
    }

    ShizukuExpressiveTheme {
        ShizukuLazyScaffold(
            title = "Game Boost & Optimize",
            onNavigateUp = onNavigateUp,
        ) {
            if (runningAction != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Running ${runningAction?.label}...", style = MaterialTheme.typography.labelLarge)
                            OmniLinearProgress(progress = null, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            statusBanner?.let { banner ->
                item {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }

            // Presets
            item {
                SettingsGroup(title = "Presets") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BoostPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = activePreset == preset,
                                onClick = { pendingPreset = preset },
                                label = { Text(preset.label) },
                            )
                        }
                    }
                    Text(
                        text = activePreset.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }

            // Quick Actions
            item {
                SettingsGroup(title = "Quick Actions") {
                    QuickActionType.entries.forEachIndexed { idx, action ->
                        if (idx > 0) GroupDivider()
                        val icon = when (action) {
                            QuickActionType.RAM_BOOST -> Icons.Rounded.Memory
                            QuickActionType.CLEAR_CACHES -> Icons.Rounded.CleaningServices
                            QuickActionType.COMPILE_ALL_APPS -> Icons.Rounded.RocketLaunch
                            QuickActionType.SYSTEM_DEXOPT -> Icons.Rounded.Speed
                            QuickActionType.STORAGE_TRIM -> Icons.Rounded.Bolt
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Column {
                                    Text(action.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(action.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            OutlinedButton(
                                enabled = runningAction == null,
                                onClick = {
                                    runningAction = action
                                    scope.launch {
                                        GameBoostEngine.runQuickAction(action)
                                            .onSuccess { statusBanner = it }
                                            .onFailure { statusBanner = it.message }
                                        runningAction = null
                                    }
                                },
                            ) {
                                Text("Run")
                            }
                        }
                    }
                }
            }

            // Categorized tweaks
            TweakCategory.entries.forEach { category ->
                val list = TweakId.entries.filter { it.category == category }
                item(key = "cat_${category.name}") {
                    SettingsGroup(title = category.label) {
                        list.forEachIndexed { idx, tweak ->
                            if (idx > 0) GroupDivider()
                            val state = tweakStates[tweak] ?: TweakState()
                            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text(tweak.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        Text(tweak.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (state.verifiedText.isNotBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(top = 2.dp),
                                            ) {
                                                Icon(Icons.Rounded.CheckCircle, null, tint = OmniTokens.semanticSuccess(), modifier = Modifier.size(14.dp))
                                                Text(state.verifiedText, style = MaterialTheme.typography.labelSmall, color = OmniTokens.semanticSuccess())
                                            }
                                        }
                                        state.lastError?.let { err ->
                                            Text(err, style = MaterialTheme.typography.labelSmall, color = OmniTokens.semanticError())
                                        }
                                    }
                                    Switch(
                                        checked = state.enabled,
                                        onCheckedChange = { checked -> applyTweak(tweak, checked) },
                                    )
                                }

                                // Contextual inline selectors
                                when (tweak) {
                                    TweakId.BACKGROUND_APP_LIMIT -> {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(4, 8, 16, 32).forEach { limit ->
                                                FilterChip(
                                                    selected = settings.backgroundAppLimit == limit,
                                                    onClick = {
                                                        settings = settings.copy(backgroundAppLimit = limit)
                                                        if (state.enabled) applyTweak(tweak, true)
                                                    },
                                                    label = { Text("$limit") },
                                                )
                                            }
                                        }
                                    }
                                    TweakId.FASTER_TOUCH_HOLD -> {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "${settings.touchHoldTimeoutMs} ms" + if (settings.touchHoldTimeoutMs == 250) " • Recommended" else "",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Slider(
                                            value = settings.touchHoldTimeoutMs.toFloat(),
                                            onValueChange = { settings = settings.copy(touchHoldTimeoutMs = it.toInt()) },
                                            onValueChangeFinished = { if (state.enabled) applyTweak(tweak, true) },
                                            valueRange = 50f..1000f,
                                        )
                                    }
                                    TweakId.SMALLEST_WIDTH -> {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(330, 350, 380).forEach { sw ->
                                                FilterChip(
                                                    selected = settings.smallestWidthDp == sw,
                                                    onClick = {
                                                        settings = settings.copy(smallestWidthDp = sw)
                                                        if (state.enabled) applyTweak(tweak, true)
                                                    },
                                                    label = { Text("$sw dp") },
                                                )
                                            }
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }

            // Graphics, Small Windows, Recording & Heat Alert
            item {
                SettingsGroup(title = "Gaming Panel & Recording") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("GPU Renderer", style = MaterialTheme.typography.bodyLarge)
                            Text("Current: ${settings.gpuRenderer.label} (resets on reboot)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { showGpuDialog = true }) { Text("Change") }
                    }
                    GroupDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Small Windows (Freeform)", style = MaterialTheme.typography.bodyLarge)
                            Text("Enables Android small-window switches (requires reboot)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.smallWindowsEnabled,
                            onCheckedChange = { enabled ->
                                settings = settings.copy(smallWindowsEnabled = enabled)
                                scope.launch {
                                    GameBoostEngine.setSmallWindows(enabled)
                                        .onSuccess { statusBanner = it }
                                        .onFailure { statusBanner = it.message }
                                }
                            },
                        )
                    }
                    GroupDivider()
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("Screen Recording Quality", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RecordingQuality.entries.forEach { q ->
                                FilterChip(
                                    selected = settings.recordingQuality == q,
                                    onClick = { settings = settings.copy(recordingQuality = q) },
                                    label = { Text(q.label) },
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Frame Rate", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(30, 60, 90).forEach { fps ->
                                FilterChip(
                                    selected = settings.recordingFps == fps,
                                    onClick = { settings = settings.copy(recordingFps = fps) },
                                    label = { Text("$fps fps") },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Record game sound", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = settings.recordGameSound, onCheckedChange = { settings = settings.copy(recordGameSound = it) })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Super smooth recording (720p, meters paused)", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = settings.superSmoothRecording, onCheckedChange = { settings = settings.copy(superSmoothRecording = it) })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Recording timer on screen", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = settings.recordingTimerOnScreen, onCheckedChange = { settings = settings.copy(recordingTimerOnScreen = it) })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Auto Game Mode", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = settings.autoGameModeEnabled, onCheckedChange = { settings = settings.copy(autoGameModeEnabled = it) })
                        }
                    }
                    GroupDivider()
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Heat Alert While Playing", style = MaterialTheme.typography.bodyLarge)
                            Switch(checked = settings.heatAlertEnabled, onCheckedChange = { settings = settings.copy(heatAlertEnabled = it) })
                        }
                        Text("Warn at ${settings.heatAlertThresholdC} °C", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Slider(
                            value = settings.heatAlertThresholdC.toFloat(),
                            onValueChange = { settings = settings.copy(heatAlertThresholdC = it.toInt()) },
                            valueRange = 35f..55f,
                        )
                    }
                }
            }
        }
    }

    pendingPreset?.let { preset ->
        val list = GameBoostPresets.tweaksFor(preset)
        AlertDialog(
            onDismissRequest = { pendingPreset = null },
            title = { Text("Apply ${preset.label}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (list.isEmpty()) "Restores modified tweaks back to system defaults."
                        else "Turns on (${list.size}):",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    list.forEach { t ->
                        Text("• ${t.title}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    activePreset = preset
                    pendingPreset = null
                    scope.launch {
                        if (list.isEmpty()) {
                            TweakId.entries.filter { tweakStates[it]?.enabled == true }.forEach { t ->
                                GameBoostEngine.applyTweak(t, false, settings).onSuccess { tweakStates[t] = it }
                            }
                            statusBanner = "Battery preset restored defaults."
                        } else {
                            list.forEach { t ->
                                GameBoostEngine.applyTweak(t, true, settings).onSuccess { tweakStates[t] = it }
                            }
                            statusBanner = "${preset.label} preset applied (${list.size} tweaks)."
                        }
                    }
                }) {
                    Text("Apply ${preset.label}")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPreset = null }) { Text("Cancel") }
            },
        )
    }

    if (showGpuDialog) {
        AlertDialog(
            onDismissRequest = { showGpuDialog = false },
            title = { Text("Select GPU Renderer") },
            text = {
                Column {
                    GpuRenderer.entries.forEach { renderer ->
                        TextButton(
                            onClick = {
                                showGpuDialog = false
                                settings = settings.copy(gpuRenderer = renderer)
                                scope.launch {
                                    GameBoostEngine.applyGpuRenderer(renderer)
                                        .onSuccess { statusBanner = it }
                                        .onFailure { statusBanner = it.message }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(renderer.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGpuDialog = false }) { Text("Close") }
            },
        )
    }
}
