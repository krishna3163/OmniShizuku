@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package moe.shizuku.manager.labs.systemuituner

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityBanner
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationHistoryDialog
import moe.shizuku.manager.labs.common.LabOperationHistoryStore
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.ui.component.LabToolScaffold
import java.util.UUID

@Composable
fun SystemUiTunerScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var capability by remember { mutableStateOf<LabCapability?>(null) }
    var snapshot by remember { mutableStateOf(SystemUiSnapshot()) }
    var store by remember { mutableStateOf(SystemUiTunerManager.loadStore(context)) }
    var qsTilesRaw by remember { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var demoMode by rememberSaveable { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var exportPreviewText by remember { mutableStateOf<String?>(null) }

    val historyEntries by LabOperationHistoryStore.entries.collectAsStateWithLifecycle()
    val tunerHistory = remember(historyEntries) { historyEntries.filter { it.toolId == LabToolId.SYSTEM_UI_TUNER } }

    fun refresh() {
        scope.launch {
            LabOperationHistoryStore.ensureLoaded(context)
            capability = SystemUiTunerManager.checkCapability(context)
            snapshot = SystemUiTunerManager.readCurrentSnapshot(context)
            store = SystemUiTunerManager.loadStore(context)
            qsTilesRaw = SystemUiTunerManager.readQuickSettingsTiles(context)
        }
    }

    LaunchedEffect(Unit) { refresh() }

    if (showHistory) {
        LabOperationHistoryDialog(
            title = "System UI Tuner History",
            entries = tunerHistory,
            onClear = { LabOperationHistoryStore.clear(context, LabToolId.SYSTEM_UI_TUNER) },
            onDismiss = { showHistory = false }
        )
    }

    if (showImportDialog) {
        var jsonText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import System UI Profile JSON") },
            text = {
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = { jsonText = it },
                    label = { Text("Paste profile JSON") },
                    minLines = 4,
                    maxLines = 8
                )
            },
            confirmButton = {
                Button(onClick = {
                    val imported = SystemUiTunerManager.importProfileJson(jsonText)
                    if (imported != null) {
                        store = SystemUiTunerManager.updateStore(context) {
                            it.copy(customProfiles = it.customProfiles + imported.copy(id = UUID.randomUUID().toString(), isBuiltIn = false))
                        }
                        showImportDialog = false
                        Toast.makeText(context, "Imported \"${imported.name}\"", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Invalid profile JSON", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    exportPreviewText?.let { exported ->
        AlertDialog(
            onDismissRequest = { exportPreviewText = null },
            title = { Text("Exported Profile JSON") },
            text = {
                OutlinedTextField(value = exported, onValueChange = {}, readOnly = true, maxLines = 10)
            },
            confirmButton = {
                TextButton(onClick = { exportPreviewText = null }) { Text("Close") }
            }
        )
    }

    LabToolScaffold(
        title = "System UI Tuner",
        description = "Customize status bar icons, animations, immersive display, and System UI profiles.",
        onBack = onBack,
        bottomPadding = bottomPadding,
        actions = {
            IconButton(onClick = { showHistory = true }) {
                Icon(Icons.Outlined.History, contentDescription = "History")
            }
            IconButton(onClick = { refresh() }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            capability?.let { cap ->
                LabCapabilityBanner(
                    capability = cap,
                    actionLabel = "Grant Shizuku",
                    onAction = { LabOperationEngine.requestShizukuPermissionIfNeeded() }
                )
                Spacer(Modifier.height(8.dp))
            }

            PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                listOf("Status Bar", "Display & Nav", "Quick Settings", "Profiles").forEachIndexed { idx, label ->
                    Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(label) })
                }
            }
            Spacer(Modifier.height(8.dp))

            when (selectedTab) {
                0 -> StatusBarTab(
                    snapshot = snapshot,
                    demoMode = demoMode,
                    onToggleIcon = { slot, visible ->
                        val currentHidden = snapshot.iconBlacklist.split(',').filter { it.isNotBlank() }.toMutableSet()
                        if (visible) currentHidden.removeAll(slot.allKeys.toSet()) else currentHidden.addAll(slot.allKeys)
                        scope.launch {
                            val res = SystemUiTunerManager.setIconBlacklist(context, currentHidden)
                            Toast.makeText(context, tunerMsg(res), Toast.LENGTH_SHORT).show()
                            refresh()
                        }
                    },
                    onToggleClockSeconds = { enabled ->
                        scope.launch {
                            SystemUiTunerManager.setClockSeconds(context, enabled)
                            refresh()
                        }
                    },
                    onToggleBatteryPercent = { enabled ->
                        scope.launch {
                            SystemUiTunerManager.setBatteryPercent(context, enabled)
                            refresh()
                        }
                    },
                    onToggleDemoMode = { enabled ->
                        demoMode = enabled
                        scope.launch {
                            val res = SystemUiTunerManager.setDemoModeEnabled(context, enabled)
                            Toast.makeText(context, tunerMsg(res), Toast.LENGTH_SHORT).show()
                        }
                    }
                )
                1 -> DisplayAndNavTab(
                    snapshot = snapshot,
                    navInfo = SystemUiTunerManager.getNavigationModeInfo(context),
                    onApplyImmersive = { opt ->
                        scope.launch {
                            val res = SystemUiTunerManager.setImmersiveMode(context, opt)
                            Toast.makeText(context, tunerMsg(res), Toast.LENGTH_SHORT).show()
                            refresh()
                        }
                    },
                    onApplyAnimations = { w, t, a ->
                        scope.launch {
                            val res = SystemUiTunerManager.setAnimationScales(context, w, t, a)
                            Toast.makeText(context, tunerMsg(res), Toast.LENGTH_SHORT).show()
                            refresh()
                        }
                    },
                    onOpenDisplaySettings = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                )
                2 -> QuickSettingsGuidanceTab(
                    qsTilesRaw = qsTilesRaw,
                    onResetTiles = {
                        scope.launch {
                            val res = SystemUiTunerManager.resetQuickSettingsTiles(context)
                            Toast.makeText(context, tunerMsg(res), Toast.LENGTH_SHORT).show()
                            refresh()
                        }
                    }
                )
                3 -> ProfilesTab(
                    builtIn = SystemUiTunerManager.BUILT_IN_PROFILES,
                    custom = store.customProfiles,
                    activeProfileId = store.activeProfileId,
                    hasPrevious = store.originalSnapshot != null,
                    onApply = { profile ->
                        scope.launch {
                            val res = SystemUiTunerManager.applyProfile(context, profile)
                            Toast.makeText(context, tunerMsg(res), Toast.LENGTH_SHORT).show()
                            refresh()
                        }
                    },
                    onSaveCurrentAsCustom = { name ->
                        val hidden = snapshot.iconBlacklist.split(',').filter { it.isNotBlank() }.toSet()
                        val customProfile = SystemUiProfile(
                            id = UUID.randomUUID().toString(),
                            name = name,
                            description = "Saved from current System UI configuration",
                            hiddenIcons = hidden,
                            showClockSeconds = snapshot.clockSeconds == 1,
                            showBatteryPercent = snapshot.batteryPercent == 1,
                            immersiveMode = ImmersiveModeOption.entries.firstOrNull {
                                it.policyValue == snapshot.policyControl
                            } ?: ImmersiveModeOption.NONE,
                            windowAnimationScale = snapshot.windowAnimationScale,
                            transitionAnimationScale = snapshot.transitionAnimationScale,
                            animatorDurationScale = snapshot.animatorDurationScale
                        )
                        store = SystemUiTunerManager.updateStore(context) {
                            it.copy(customProfiles = it.customProfiles + customProfile)
                        }
                    },
                    onResetPrevious = {
                        scope.launch {
                            val res = SystemUiTunerManager.resetToPreviousSnapshot(context)
                            Toast.makeText(context, tunerMsg(res), Toast.LENGTH_SHORT).show()
                            refresh()
                        }
                    },
                    onRestoreStock = {
                        scope.launch {
                            val res = SystemUiTunerManager.applyProfile(context, SystemUiTunerManager.BUILT_IN_PROFILES.first())
                            Toast.makeText(context, tunerMsg(res), Toast.LENGTH_SHORT).show()
                            refresh()
                        }
                    },
                    onExport = { profile ->
                        exportPreviewText = SystemUiTunerManager.exportProfileJson(profile)
                    },
                    onOpenImport = { showImportDialog = true }
                )
            }
        }
    }
}

@Composable
private fun StatusBarTab(
    snapshot: SystemUiSnapshot,
    demoMode: Boolean,
    onToggleIcon: (StatusBarIconSlot, Boolean) -> Unit,
    onToggleClockSeconds: (Boolean) -> Unit,
    onToggleBatteryPercent: (Boolean) -> Unit,
    onToggleDemoMode: (Boolean) -> Unit
) {
    val hidden = snapshot.iconBlacklist.split(',').filter { it.isNotBlank() }.toSet()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TunerSwitchRow("Show seconds in clock", snapshot.clockSeconds == 1, onToggleClockSeconds)
        TunerSwitchRow("Show battery percentage", snapshot.batteryPercent == 1, onToggleBatteryPercent)
        TunerSwitchRow("System UI Demo Mode (clean 12:00 / 100%)", demoMode, onToggleDemoMode)

        Text(
            "Status Bar Icons (OEMs like MIUI/OneUI may ignore icon_blacklist)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        StatusBarIconSlot.entries.forEach { slot ->
            val visible = slot.allKeys.none { it in hidden }
            TunerSwitchRow(slot.label, visible) { isVisible ->
                onToggleIcon(slot, isVisible)
            }
        }
    }
}

@Composable
private fun DisplayAndNavTab(
    snapshot: SystemUiSnapshot,
    navInfo: NavigationModeInfo,
    onApplyImmersive: (ImmersiveModeOption) -> Unit,
    onApplyAnimations: (Float, Float, Float) -> Unit,
    onOpenDisplaySettings: () -> Unit
) {
    var winScale by remember(snapshot.windowAnimationScale) { mutableFloatStateOf(snapshot.windowAnimationScale) }
    var transScale by remember(snapshot.transitionAnimationScale) { mutableFloatStateOf(snapshot.transitionAnimationScale) }
    var animScale by remember(snapshot.animatorDurationScale) { mutableFloatStateOf(snapshot.animatorDurationScale) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Navigation Mode: ${navInfo.label}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(navInfo.guidance, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = onOpenDisplaySettings) { Text("Open Display & Navigation Settings") }
            }
        }

        Text("Global Immersive Policy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        ImmersiveModeOption.entries.forEach { opt ->
            val selected = (opt == ImmersiveModeOption.NONE && snapshot.policyControl.isBlank()) ||
                snapshot.policyControl == opt.policyValue
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onApplyImmersive(opt) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = selected, onClick = { onApplyImmersive(opt) })
                Text(opt.label)
            }
        }

        Text("Animation Scales", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text("Window animation scale: ${"%.2f".format(winScale)}x")
        Slider(value = winScale, onValueChange = { winScale = it }, valueRange = 0f..2f, steps = 7)
        Text("Transition animation scale: ${"%.2f".format(transScale)}x")
        Slider(value = transScale, onValueChange = { transScale = it }, valueRange = 0f..2f, steps = 7)
        Text("Animator duration scale: ${"%.2f".format(animScale)}x")
        Slider(value = animScale, onValueChange = { animScale = it }, valueRange = 0f..2f, steps = 7)
        Button(onClick = { onApplyAnimations(winScale, transScale, animScale) }) {
            Text("Apply Animation Scales")
        }
    }
}

@Composable
private fun QuickSettingsGuidanceTab(
    qsTilesRaw: String,
    onResetTiles: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val tiles = remember(qsTilesRaw) {
                    qsTilesRaw.split(',').map { it.trim() }.filter { it.isNotBlank() }
                }
                Text(
                    "Current Quick Settings Tiles (${tiles.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (tiles.isEmpty()) {
                    Text(
                        "No custom sysui_qs_tiles value set (using system default).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tiles.forEach { rawTile ->
                            val displayLabel = remember(rawTile) {
                                if (rawTile.startsWith("custom(") && rawTile.endsWith(")")) {
                                    val inner = rawTile.removePrefix("custom(").removeSuffix(")")
                                    val cls = inner.substringAfterLast('/').substringAfterLast('.')
                                    cls.removeSuffix("TileService").removeSuffix("Service").ifBlank { inner }
                                } else {
                                    rawTile
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = displayLabel,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                Text(
                    "Note: Android 13+ and many OEMs require arranging or adding tiles manually via Quick Settings Edit mode.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onResetTiles) { Text("Reset QS Tiles to System Default") }
            }
        }
    }
}

@Composable
private fun ProfilesTab(
    builtIn: List<SystemUiProfile>,
    custom: List<SystemUiProfile>,
    activeProfileId: String?,
    hasPrevious: Boolean,
    onApply: (SystemUiProfile) -> Unit,
    onSaveCurrentAsCustom: (String) -> Unit,
    onResetPrevious: () -> Unit,
    onRestoreStock: () -> Unit,
    onExport: (SystemUiProfile) -> Unit,
    onOpenImport: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (hasPrevious) {
                OutlinedButton(onClick = onResetPrevious) {
                    Text("Reset to Previous", maxLines = 1, softWrap = false)
                }
            }
            OutlinedButton(onClick = onRestoreStock) {
                Text("Restore Stock", maxLines = 1, softWrap = false)
            }
            OutlinedButton(onClick = onOpenImport) {
                Text("Import JSON", maxLines = 1, softWrap = false)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Save current as custom profile") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { onSaveCurrentAsCustom(newName.trim()); newName = "" },
                enabled = newName.trim().isNotEmpty()
            ) { Text("Save") }
        }

        (builtIn + custom).forEach { profile ->
            val isActive = profile.id == activeProfileId
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(profile.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(profile.description, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onApply(profile) }) { Text("Apply") }
                        OutlinedButton(onClick = { onExport(profile) }) { Text("Export") }
                    }
                }
            }
        }
    }
}

@Composable
private fun TunerSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun tunerMsg(res: LabOperationResult<*>): String = when (res) {
    is LabOperationResult.Success -> res.message
    is LabOperationResult.Failure -> res.message
}
