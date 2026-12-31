// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.gestures

import android.app.NotificationManager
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
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillTabBar

@Composable
fun AdvancedGesturesScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(GestureEngine.loadSettings(context)) }
    var caps by remember { mutableStateOf(GestureEngine.getCapabilities(context)) }
    var serviceRunning by remember { mutableStateOf(GestureMonitorService.isRunning) }
    var lastDetected by remember { mutableStateOf(GestureMonitorService.lastDetectedSummary) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                caps = GestureEngine.getCapabilities(context)
                GestureMonitorService.sync(context)
                serviceRunning = GestureMonitorService.isRunning
                lastDetected = GestureMonitorService.lastDetectedSummary
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun update(next: GestureSettings) {
        settings = next
        GestureEngine.saveSettings(context, next)
        serviceRunning = GestureEngine.hasAnyGestureEnabled(next)
    }

    fun testAction(action: GestureAction) {
        GestureEngine.executeAction(context, action)
            .onSuccess { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(context, it.message ?: "Action failed", Toast.LENGTH_LONG).show() }
    }

    LabToolScaffold(
        title = "Advanced Gestures",
        bottomPadding = bottomPadding,
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SlidingPillTabBar(
                tabs = listOf("Overview", "Back Tap", "Twist", "Flip DND", "Shake"),
                selectedIndex = selectedTab,
                onTabSelected = { selectedTab = it },
                modifier = Modifier.fillMaxWidth()
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.72f),
                            borderBrush = GlassPillDefaults.containerBorderBrush()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Hardware & Permission Status", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Gesture Monitor: ${if (serviceRunning) "Active (listening)" else "Idle (enable any gesture)"}")
                                lastDetected?.let {
                                    Text("Last detected: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Text("Accelerometer: ${if (caps.hasAccelerometer) "Available" else "Not found"}")
                                Text("Gyroscope: ${if (caps.hasGyroscope) "Available" else "Not found"}")
                                Text("Proximity sensor: ${if (caps.hasProximity) "Available" else "Not found"}")
                                Text("Flashlight / Torch: ${if (caps.hasTorch) "Available" else "Not found"}")
                                Text("DND Policy Access: ${if (caps.hasDndPolicyAccess) "Granted" else "Not granted"}")
                                if (!caps.hasDndPolicyAccess) {
                                    OutlinedButton(
                                        onClick = { GestureEngine.openDndPolicySettings(context) },
                                        shape = CircleShape
                                    ) { Text("Grant DND Access") }
                                }
                            }
                        }

                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.68f),
                            borderBrush = GlassPillDefaults.containerBorderBrush()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Contextual Gates", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                GestureToggleRow("Block in pocket (proximity)", settings.blockInPocket) { update(settings.copy(blockInPocket = it)) }
                                GestureToggleRow("Block during phone calls", settings.blockDuringCall) { update(settings.copy(blockDuringCall = it)) }
                                GestureToggleRow("Block when screen is off", settings.blockScreenOff) { update(settings.copy(blockScreenOff = it)) }
                                GestureToggleRow("Block while charging", settings.blockWhileCharging) { update(settings.copy(blockWhileCharging = it)) }
                            }
                        }
                    }

                    1 -> {
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.70f),
                            borderBrush = GlassPillDefaults.containerBorderBrush()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                GestureToggleRow("Enable Back Tap (sensor-based)", settings.backTapEnabled) { update(settings.copy(backTapEnabled = it)) }
                                Text("Note: Back Tap uses accelerometer/gyroscope heuristics and is not a universal hardware event.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                ActionPickerRow("Single Tap", settings.backTapSingleAction) { update(settings.copy(backTapSingleAction = it)) }
                                ActionPickerRow("Double Tap", settings.backTapDoubleAction) { update(settings.copy(backTapDoubleAction = it)) }
                                ActionPickerRow("Triple Tap", settings.backTapTripleAction) { update(settings.copy(backTapTripleAction = it)) }
                                Text("Sensitivity: ${(settings.backTapSensitivity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                                Slider(value = settings.backTapSensitivity, onValueChange = { update(settings.copy(backTapSensitivity = it)) }, valueRange = 0.1f..1.0f)
                                Text("Debounce: ${settings.backTapDebounceMs} ms", style = MaterialTheme.typography.labelMedium)
                                Slider(value = settings.backTapDebounceMs.toFloat(), onValueChange = { update(settings.copy(backTapDebounceMs = it.toLong())) }, valueRange = 150f..800f)
                                FilledTonalButton(onClick = { testAction(settings.backTapDoubleAction) }, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                                    Text("Test Double Tap Action")
                                }
                            }
                        }
                    }

                    2 -> {
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.70f),
                            borderBrush = GlassPillDefaults.containerBorderBrush()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                GestureToggleRow("Enable Twist for Camera", settings.twistEnabled) { update(settings.copy(twistEnabled = it)) }
                                GestureToggleRow("Proximity pocket guard", settings.twistProximityGuard) { update(settings.copy(twistProximityGuard = it)) }
                                Text("Sensitivity: ${(settings.twistSensitivity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                                Slider(value = settings.twistSensitivity, onValueChange = { update(settings.copy(twistSensitivity = it)) }, valueRange = 0.1f..1.0f)
                                Text("Cooldown: ${settings.twistCooldownMs} ms", style = MaterialTheme.typography.labelMedium)
                                Slider(value = settings.twistCooldownMs.toFloat(), onValueChange = { update(settings.copy(twistCooldownMs = it.toLong())) }, valueRange = 500f..3000f)
                                Button(onClick = { testAction(GestureAction.OPEN_CAMERA) }, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                                    Text("Test Camera Launch")
                                }
                            }
                        }
                    }

                    3 -> {
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.70f),
                            borderBrush = GlassPillDefaults.containerBorderBrush()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                GestureToggleRow("Enable Flip to DND", settings.flipToDndEnabled) { update(settings.copy(flipToDndEnabled = it)) }
                                GestureToggleRow("Restore previous DND state on flip up", settings.flipRestorePrevious) { update(settings.copy(flipRestorePrevious = it)) }
                                if (!caps.hasDndPolicyAccess) {
                                    OutlinedButton(onClick = { GestureEngine.openDndPolicySettings(context) }, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                                        Text("Open DND Policy Access Settings")
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { update(settings.copy(flipDndMode = NotificationManager.INTERRUPTION_FILTER_PRIORITY)) },
                                        shape = CircleShape,
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Priority") }
                                    OutlinedButton(
                                        onClick = { update(settings.copy(flipDndMode = NotificationManager.INTERRUPTION_FILTER_ALARMS)) },
                                        shape = CircleShape,
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Alarms") }
                                }
                                FilledTonalButton(onClick = { testAction(GestureAction.TOGGLE_DND) }, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                                    Text("Test Flip DND Toggle")
                                }
                            }
                        }
                    }

                    4 -> {
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.70f),
                            borderBrush = GlassPillDefaults.containerBorderBrush()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                GestureToggleRow("Enable Shake for Torch", settings.shakeEnabled) { update(settings.copy(shakeEnabled = it)) }
                                GestureToggleRow("Require double-shake", settings.shakeDoubleRequired) { update(settings.copy(shakeDoubleRequired = it)) }
                                GestureToggleRow("Proximity pocket guard", settings.shakeProximityGuard) { update(settings.copy(shakeProximityGuard = it)) }
                                Text("Sensitivity: ${(settings.shakeSensitivity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                                Slider(value = settings.shakeSensitivity, onValueChange = { update(settings.copy(shakeSensitivity = it)) }, valueRange = 0.1f..1.0f)
                                Text("Cooldown: ${settings.shakeCooldownMs} ms", style = MaterialTheme.typography.labelMedium)
                                Slider(value = settings.shakeCooldownMs.toFloat(), onValueChange = { update(settings.copy(shakeCooldownMs = it.toLong())) }, valueRange = 400f..3000f)
                                Button(onClick = { testAction(GestureAction.TOGGLE_TORCH) }, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                                    Text("Test Torch Toggle")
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

@Composable
private fun GestureToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ActionPickerRow(label: String, selected: GestureAction, onSelect: (GestureAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        androidx.compose.foundation.layout.Box {
            OutlinedButton(onClick = { expanded = true }, shape = CircleShape) {
                Text(selected.label)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                GestureAction.entries.forEach { action ->
                    DropdownMenuItem(
                        text = { Text(action.label) },
                        onClick = {
                            onSelect(action)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}
