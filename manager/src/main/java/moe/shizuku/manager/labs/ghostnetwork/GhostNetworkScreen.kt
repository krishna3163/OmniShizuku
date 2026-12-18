// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.labs.common.LabCapabilityBanner
import moe.shizuku.manager.labs.common.LabOperationHistoryDialog
import moe.shizuku.manager.labs.common.LabOperationHistoryStore
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.ui.component.LabToolScaffold

@Composable
fun GhostNetworkScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel = remember { GhostNetworkViewModel() }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val historyEntries by LabOperationHistoryStore.entries.collectAsStateWithLifecycle()
    var cutoffNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val hasStoredGhostHistory = remember(historyEntries) {
        historyEntries.any { it.toolId == LabToolId.GHOST_NETWORK_CONTROLLER }
    }
    val ghostHistory = remember(historyEntries, state.logRetentionDays, cutoffNowMs) {
        viewModel.filterHistoryByRetention(historyEntries, state.logRetentionDays, cutoffNowMs)
    }
    var showHistoryDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        cutoffNowMs = System.currentTimeMillis()
        viewModel.refresh(context)
    }

    LabToolScaffold(
        title = "Ghost Network Controller",
        description = "Manage supported network profiles, SIM configurations, scheduling, and diagnostics.",
        onBack = onBack,
        bottomPadding = bottomPadding,
        actions = {
            IconButton(
                onClick = {
                    cutoffNowMs = System.currentTimeMillis()
                    showHistoryDialog = true
                }
            ) {
                Icon(Icons.Outlined.History, contentDescription = "Session History")
            }
            IconButton(
                onClick = {
                    cutoffNowMs = System.currentTimeMillis()
                    scope.launch { viewModel.refresh(context) }
                },
                enabled = !state.isLoading
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh Environment")
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.capability?.let { cap ->
                LabCapabilityBanner(capability = cap)
            }

            // Emergency calling notice (always visible)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = state.emergencyWarning,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Section selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GhostNetworkTab.entries.forEach { tab ->
                    FilterChip(
                        selected = state.selectedTab == tab,
                        onClick = {
                            if (tab == GhostNetworkTab.HISTORY) {
                                cutoffNowMs = System.currentTimeMillis()
                            }
                            viewModel.selectTab(tab)
                        },
                        label = { Text(tab.label) }
                    )
                }
            }

            if (state.isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                state.errorMessage?.let { err ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            modifier = Modifier.padding(12.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                state.lastStatusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                when (state.selectedTab) {
                    GhostNetworkTab.OVERVIEW -> OverviewSection(
                        state = state,
                        onOpenPresets = { viewModel.selectTab(GhostNetworkTab.PRESETS) },
                        onOpenRecovery = { viewModel.selectTab(GhostNetworkTab.RECOVERY) },
                        onOpenDiagnostics = { viewModel.selectTab(GhostNetworkTab.DIAGNOSTICS) }
                    )
                    GhostNetworkTab.PRESETS -> PresetsSection(
                        state = state,
                        onSelectPreset = { viewModel.selectPreset(it) },
                        onRequestApply = { viewModel.requestApplyWithConsent(it) }
                    )
                    GhostNetworkTab.COMPATIBILITY -> CompatibilitySection(state = state)
                    GhostNetworkTab.SCHEDULING -> SchedulingSection(
                        state = state,
                        onToggleSchedule = { viewModel.addOrToggleSchedule(it) },
                        onAddSampleOvernight = {
                            viewModel.addOrToggleSchedule(
                                GhostScheduleWindow(
                                    id = "overnight-focus",
                                    label = "Night Window (23:00–07:30)",
                                    startHour = 23,
                                    startMinute = 0,
                                    endHour = 7,
                                    endMinute = 30,
                                    dayValues = setOf(1, 2, 3, 4, 5, 6, 7),
                                    enabled = true,
                                    presetId = state.selectedPreset.id
                                )
                            )
                        },
                        onAutomationToggle = { viewModel.setAutomationEnabled(it) }
                    )
                    GhostNetworkTab.DIAGNOSTICS -> DiagnosticsSection(state = state)
                    GhostNetworkTab.HISTORY -> HistorySection(
                        entries = ghostHistory,
                        hasAnyStoredEntries = hasStoredGhostHistory,
                        retentionDays = state.logRetentionDays,
                        onClear = { LabOperationHistoryStore.clear(context, LabToolId.GHOST_NETWORK_CONTROLLER) }
                    )
                    GhostNetworkTab.RECOVERY -> RecoverySection(
                        state = state,
                        onCaptureSnapshot = { viewModel.requestApplyWithConsent(state.selectedPreset) },
                        onClearSnapshot = { viewModel.clearRecoverySnapshot(context) }
                    )
                    GhostNetworkTab.SETTINGS -> SettingsSection(
                        state = state,
                        onAutomationToggle = { viewModel.setAutomationEnabled(it) },
                        onRetentionChange = {
                            cutoffNowMs = System.currentTimeMillis()
                            viewModel.setLogRetentionDays(it)
                        }
                    )
                }
            }
        }
    }

    state.pendingConsentPreset?.let { preset ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissConsentDialog() },
            icon = { Icon(Icons.Outlined.Shield, contentDescription = null) },
            title = { Text("Confirm Preflight Snapshot") },
            text = {
                Text(
                    "Preset: ${preset.name}\n" +
                        "Risk: ${preset.risk.name}\n" +
                        "Operations: ${preset.applyOperations.joinToString { it.type.name }}\n\n" +
                        "This records a session-only SHA-256 preflight metadata snapshot. Provider readiness will be re-verified now. Emergency calling paths remain guarded, and no live carrier radio settings are changed."
                )
            },
            confirmButton = {
                Button(onClick = { scope.launch { viewModel.confirmCreateBackupSnapshot(context) } }) {
                    Text("Confirm & Capture")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissConsentDialog() }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showHistoryDialog) {
        LabOperationHistoryDialog(
            title = "Ghost Network History (${state.logRetentionDays}d view)",
            entries = ghostHistory,
            onClear = { LabOperationHistoryStore.clear(context, LabToolId.GHOST_NETWORK_CONTROLLER) },
            onDismiss = { showHistoryDialog = false }
        )
    }
}

@Composable
private fun OverviewSection(
    state: GhostNetworkUiState,
    onOpenPresets: () -> Unit,
    onOpenRecovery: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    InfoCard("Status", "Mode: ${state.modeState.name}\nProvider: ${state.activeMode?.displayName ?: "Unavailable"}")
    InfoCard("Device & OEM", "${state.manufacturer} ${state.model}\nOEM Family: ${state.oemFamily.name}\nAndroid API: ${state.androidApiLevel}")
    InfoCard("Selected Profile", "${state.selectedPreset.name} (${state.selectedPreset.risk.name} risk)\n${state.selectedPreset.description}")
    InfoCard("Schedules (Validation Only)", if (state.schedules.isEmpty()) "No validation windows configured." else "${state.schedules.count { it.enabled }} enabled • ${state.scheduleConflictCount} conflict(s)")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onOpenPresets) { Text("Presets") }
        OutlinedButton(onClick = onOpenDiagnostics) { Text("Diagnostics") }
        OutlinedButton(onClick = onOpenRecovery) { Text("Recovery") }
    }
}

@Composable
private fun PresetsSection(
    state: GhostNetworkUiState,
    onSelectPreset: (GhostPreset) -> Unit,
    onRequestApply: (GhostPreset) -> Unit
) {
    GhostNetworkPresetCatalog.builtInPresets.forEach { preset ->
        val compatible = state.oemFamily in preset.supportedOems && state.androidApiLevel in preset.minApiLevel..preset.maxApiLevel
        val selected = state.selectedPreset.id == preset.id
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(preset.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(preset.description, style = MaterialTheme.typography.bodySmall)
                Text(
                    "Risk: ${preset.risk.name} • API ${preset.minApiLevel}-${preset.maxApiLevel} • ${if (compatible) "Compatible" else "Unsupported on this device"}",
                    style = MaterialTheme.typography.labelSmall
                )
                Text(
                    "Operations: ${preset.applyOperations.joinToString { "${it.type.name} (${it.targetValue})" }}",
                    style = MaterialTheme.typography.labelSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onSelectPreset(preset) }) {
                        Text(if (selected) "Selected" else "Select")
                    }
                    Button(
                        onClick = { onRequestApply(preset) },
                        enabled = compatible && state.activeMode != null
                    ) {
                        Text("Preview & Confirm")
                    }
                }
            }
        }
    }
}

@Composable
private fun CompatibilitySection(state: GhostNetworkUiState) {
    InfoCard(
        "Detected Platform",
        "Manufacturer: ${state.manufacturer}\nModel: ${state.model}\nOEM Family: ${state.oemFamily.name}\nAPI Level: ${state.androidApiLevel}"
    )
    InfoCard(
        "Provider Readiness",
        "Active Mode: ${state.activeMode?.displayName ?: "None"}\nShizuku Running: ${state.environment?.shizukuRunning ?: false}\nShizuku Permission: ${state.environment?.shizukuPermissionGranted ?: false}\nRoot Available: ${state.environment?.rootAvailable ?: false}"
    )
    InfoCard(
        "Limitations",
        "Carrier IMS and VoLTE behavior varies across OEMs and CSC firmware. Rollback cannot be guaranteed if firmware or SIM changes occur outside OmniShizuku."
    )
}

@Composable
private fun SchedulingSection(
    state: GhostNetworkUiState,
    onToggleSchedule: (GhostScheduleWindow) -> Unit,
    onAddSampleOvernight: () -> Unit,
    onAutomationToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = state.automationEnabled,
                role = Role.Switch,
                onValueChange = onAutomationToggle
            )
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Automation Validation (in-memory only)", style = MaterialTheme.typography.titleSmall)
        Switch(checked = state.automationEnabled, onCheckedChange = null)
    }
    Text(
        "Conflicts detected: ${state.scheduleConflictCount} • Background scheduling is pending.",
        style = MaterialTheme.typography.bodySmall
    )
    Button(onClick = onAddSampleOvernight) {
        Text("Add Sample Overnight Window (23:00–07:30)")
    }
    if (state.schedules.isEmpty()) {
        Text("No schedules added yet.", style = MaterialTheme.typography.bodySmall)
    } else {
        state.schedules.forEach { w ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = w.enabled,
                            role = Role.Switch,
                            onValueChange = { onToggleSchedule(w.copy(enabled = it)) }
                        )
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(w.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Preset: ${w.presetId} • Overnight: ${w.isOvernight}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = w.enabled,
                        onCheckedChange = null
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsSection(state: GhostNetworkUiState) {
    InfoCard(
        "Sanitized Diagnostics",
        GhostNetworkManager.redactTelephonyLog(
            "OEM=${state.oemFamily.name}, API=${state.androidApiLevel}, " +
                "Provider=${state.activeMode?.name ?: "UNAVAILABLE"}, " +
                "State=${state.modeState.name}, " +
                "SnapshotValid=${state.snapshot?.let { GhostNetworkManager.verifySnapshotIntegrity(it) } ?: false}"
        )
    )
    InfoCard(
        "SIM Identifiers Policy",
        "IMEI, IMSI, ICCID, and phone numbers are never shown or exported in diagnostics or session logs."
    )
}

@Composable
private fun HistorySection(
    entries: List<moe.shizuku.manager.labs.common.LabOperationLogEntry>,
    hasAnyStoredEntries: Boolean,
    retentionDays: Int,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Local History (${entries.size}, last ${retentionDays}d)", style = MaterialTheme.typography.titleSmall)
        TextButton(onClick = onClear, enabled = hasAnyStoredEntries) { Text("Clear") }
    }
    if (entries.isEmpty()) {
        Text(
            if (hasAnyStoredEntries) {
                "No Ghost Network entries within the last ${retentionDays}d. Tap Clear to remove older stored Ghost Network entries."
            } else {
                "No recorded Ghost Network operations yet."
            },
            style = MaterialTheme.typography.bodySmall
        )
    } else {
        entries.take(25).forEach { entry ->
            InfoCard(
                "${entry.action} • ${if (entry.success) "OK" else "Blocked/Failed"}",
                "Target: ${entry.target} • Mode: ${entry.mode.displayName}\n${entry.summary}"
            )
        }
    }
}

@Composable
private fun RecoverySection(
    state: GhostNetworkUiState,
    onCaptureSnapshot: () -> Unit,
    onClearSnapshot: () -> Unit
) {
    val snap = state.snapshot
    if (snap == null) {
        InfoCard(
            "Session Snapshot Status",
            "No session-only preflight metadata snapshot is currently held. Live carrier backup/restore is pending host telephony adapter validation."
        )
    } else {
        val valid = GhostNetworkManager.verifySnapshotIntegrity(snap)
        InfoCard(
            "Session-Only Preflight Snapshot",
            "Preset: ${snap.presetId}\nIntegrity SHA-256: ${if (valid) "Verified" else "INVALID"}\nCommitted Active: ${snap.isCommittedActive}\nNote: Metadata only; no live carrier settings were modified."
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onCaptureSnapshot, enabled = state.activeMode != null) {
            Text("Capture Snapshot")
        }
        OutlinedButton(onClick = onClearSnapshot, enabled = snap != null) {
            Text("Clear Snapshot")
        }
    }
}

@Composable
private fun SettingsSection(
    state: GhostNetworkUiState,
    onAutomationToggle: (Boolean) -> Unit,
    onRetentionChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = state.automationEnabled,
                role = Role.Switch,
                onValueChange = onAutomationToggle
            )
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Enable Automation Validation", style = MaterialTheme.typography.titleSmall)
        Switch(checked = state.automationEnabled, onCheckedChange = null)
    }
    InfoCard(
        "Displayed History Window",
        "Showing Ghost Network entries from the last ${state.logRetentionDays} days (shared Labs store is capped at 200 entries; local-only, zero telemetry)."
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { onRetentionChange(7) }) { Text("7d") }
        OutlinedButton(onClick = { onRetentionChange(14) }) { Text("14d") }
        OutlinedButton(onClick = { onRetentionChange(30) }) { Text("30d") }
    }
    InfoCard("Privacy", "No analytics, no ads, no background telemetry, and no arbitrary shell execution.")
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(body, style = MaterialTheme.typography.bodySmall)
        }
    }
}
