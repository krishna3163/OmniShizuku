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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
                listOf("Status Bar", "Display & Nav", "Demo Mode", "Settings Editor", "Quick Settings", "Diagnostics & L3", "Profiles").forEachIndexed { idx, label ->
                    Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(label) })
                }
            }
            Spacer(Modifier.height(8.dp))

            when (selectedTab) {
                0 -> StatusBarTab(
                    snapshot = snapshot,
                    demoMode = demoMode,
                    onToggleIcon = { slotKey, visible ->
                        val updatedRaw = SystemUiTunerSuiteEngine.toggleBlacklistSlot(snapshot.iconBlacklist, slotKey, !visible)
                        val updatedSet = SystemUiTunerSuiteEngine.parseBlacklist(updatedRaw)
                        scope.launch {
                            val res = SystemUiTunerManager.setIconBlacklist(context, updatedSet)
                            Toast.makeText(context, tunerMsg(res), Toast.LENGTH_SHORT).show()
                            refresh()
                        }
                    },
                    onApplyStatusPreset = { preset ->
                        scope.launch {
                            val res = SystemUiTunerManager.setIconBlacklist(context, preset.hiddenSlots)
                            SystemUiTunerManager.setClockSeconds(context, preset.showSeconds)
                            SystemUiTunerManager.setBatteryPercent(context, preset.showBatteryPercent)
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
                    onApplyPerAppImmersive = { rules ->
                        val policy = SystemUiTunerSuiteEngine.buildImmersivePolicy(rules)
                        val ok = SystemUiTunerSuiteEngine.writeSetting(context, SettingsTable.GLOBAL, "policy_control", policy)
                        Toast.makeText(context, if (ok) "Applied immersive policy" else "Failed to apply policy", Toast.LENGTH_SHORT).show()
                        refresh()
                    },
                    onApplyAnimationPreset = { preset ->
                        val ok = SystemUiTunerSuiteEngine.applyAnimationPreset(context, preset)
                        Toast.makeText(context, if (ok) "Applied ${preset.label} animations" else "Failed to apply preset", Toast.LENGTH_SHORT).show()
                        refresh()
                    },
                    onRestorePreviousAnimations = {
                        val ok = SystemUiTunerSuiteEngine.restorePreviousAnimations(context)
                        Toast.makeText(context, if (ok) "Restored previous animations" else "Failed to restore animations", Toast.LENGTH_SHORT).show()
                        refresh()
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
                2 -> DemoModeTab(
                    onApplyDemo = { cfg ->
                        val ok = SystemUiTunerSuiteEngine.applyDemoMode(context, cfg)
                        Toast.makeText(context, if (ok) "Demo Mode applied" else "Failed (grant Shizuku/WRITE_SECURE_SETTINGS)", Toast.LENGTH_SHORT).show()
                    },
                    onExitDemo = {
                        val ok = SystemUiTunerSuiteEngine.exitDemoMode()
                        Toast.makeText(context, if (ok) "Exited Demo Mode" else "Failed to exit Demo Mode", Toast.LENGTH_SHORT).show()
                    }
                )
                3 -> SettingsEditorTab(
                    snapshot = snapshot,
                    qsTilesRaw = qsTilesRaw,
                    onRefresh = { refresh() },
                    onExportBackup = { json -> exportPreviewText = json }
                )
                4 -> QuickSettingsGuidanceTab(
                    qsTilesRaw = qsTilesRaw,
                    backups = SystemUiTunerSuiteEngine.loadQsLayoutBackups(context),
                    onSaveBackup = { name ->
                        val saved = SystemUiTunerSuiteEngine.saveQsLayoutBackup(context, name)
                        Toast.makeText(context, if (saved != null) "Saved \"${saved.name}\"" else "No QS tiles to back up", Toast.LENGTH_SHORT).show()
                        refresh()
                    },
                    onRestoreBackup = { backup ->
                        val ok = SystemUiTunerSuiteEngine.restoreQsLayoutBackup(context, backup)
                        Toast.makeText(context, if (ok) "Restored \"${backup.name}\"" else "Failed to restore QS layout", Toast.LENGTH_SHORT).show()
                        refresh()
                    },
                    onResetTiles = {
                        scope.launch {
                            val res = SystemUiTunerManager.resetQuickSettingsTiles(context)
                            Toast.makeText(context, tunerMsg(res), Toast.LENGTH_SHORT).show()
                            refresh()
                        }
                    }
                )
                5 -> DiagnosticsAndExperimentalTab(
                    report = SystemUiTunerSuiteEngine.collectDiagnostics(context),
                    onApplyTweak = { tweak, value ->
                        val ok = SystemUiTunerSuiteEngine.writeSetting(context, tweak.table, tweak.settingKey, value)
                        Toast.makeText(context, if (ok) "Updated ${tweak.settingKey}" else "Failed (OEM/permission blocked)", Toast.LENGTH_SHORT).show()
                        refresh()
                    }
                )
                6 -> ProfilesTab(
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
    onToggleIcon: (String, Boolean) -> Unit,
    onApplyStatusPreset: (StatusBarPreset) -> Unit,
    onToggleClockSeconds: (Boolean) -> Unit,
    onToggleBatteryPercent: (Boolean) -> Unit,
    onToggleDemoMode: (Boolean) -> Unit
) {
    val hidden = SystemUiTunerSuiteEngine.parseBlacklist(snapshot.iconBlacklist)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Status Bar Presets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SystemUiTunerPresets.STATUS_BAR_PRESETS.forEach { preset ->
                FilterChip(
                    selected = hidden == preset.hiddenSlots,
                    onClick = { onApplyStatusPreset(preset) },
                    label = { Text(preset.name) }
                )
            }
        }
        TunerSwitchRow("Show seconds in clock", snapshot.clockSeconds == 1, onToggleClockSeconds)
        TunerSwitchRow("Show battery percentage", snapshot.batteryPercent == 1, onToggleBatteryPercent)
        TunerSwitchRow("System UI Demo Mode (clean 12:00 / 100%)", demoMode, onToggleDemoMode)

        Text(
            "Status Bar Icons (OEMs like MIUI/OneUI may ignore icon_blacklist)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        StatusBarIconSlot.entries.forEach { slot ->
            val visible = slot.key !in hidden
            TunerSwitchRow(slot.label, visible) { isVisible ->
                onToggleIcon(slot.key, isVisible)
            }
        }
    }
}

@Composable
private fun DisplayAndNavTab(
    snapshot: SystemUiSnapshot,
    navInfo: NavigationModeInfo,
    onApplyImmersive: (ImmersiveModeOption) -> Unit,
    onApplyPerAppImmersive: (List<AppImmersiveRule>) -> Unit,
    onApplyAnimationPreset: (AnimationPreset) -> Unit,
    onRestorePreviousAnimations: () -> Unit,
    onApplyAnimations: (Float, Float, Float) -> Unit,
    onOpenDisplaySettings: () -> Unit
) {
    var winScale by remember(snapshot.windowAnimationScale) { mutableFloatStateOf(snapshot.windowAnimationScale) }
    var transScale by remember(snapshot.transitionAnimationScale) { mutableFloatStateOf(snapshot.transitionAnimationScale) }
    var animScale by remember(snapshot.animatorDurationScale) { mutableFloatStateOf(snapshot.animatorDurationScale) }
    var appPkg by remember { mutableStateOf("") }
    var hideStatus by remember { mutableStateOf(true) }
    var hideNav by remember { mutableStateOf(false) }
    var appRules by remember { mutableStateOf<List<AppImmersiveRule>>(emptyList()) }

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

        Text("Per-App Immersive Rules", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            "Android 11+ and many OEMs ignore legacy policy_control immersive rules.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = appPkg,
            onValueChange = { appPkg = it },
            label = { Text("Package name (e.g. com.example.app)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = hideStatus, onCheckedChange = { hideStatus = it })
                Text("Hide Status Bar")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = hideNav, onCheckedChange = { hideNav = it })
                Text("Hide Nav Bar")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val pkg = appPkg.trim()
                    if (pkg.isNotEmpty()) {
                        appRules = appRules + AppImmersiveRule(pkg, hideStatus, hideNav)
                        appPkg = ""
                    }
                },
                enabled = appPkg.trim().isNotEmpty() && (hideStatus || hideNav)
            ) { Text("Add Rule") }
            Button(
                onClick = { onApplyPerAppImmersive(appRules) },
                enabled = appRules.isNotEmpty()
            ) { Text("Apply Rules (${appRules.size})") }
        }

        Text("Animation Presets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimationPreset.entries.forEach { preset ->
                FilterChip(
                    selected = winScale == preset.scale && transScale == preset.scale && animScale == preset.scale,
                    onClick = { onApplyAnimationPreset(preset) },
                    label = { Text("${preset.label} (${preset.scale}x)") }
                )
            }
            OutlinedButton(onClick = onRestorePreviousAnimations) {
                Text("Restore Previous")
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
private fun DemoModeTab(
    onApplyDemo: (DemoModeConfig) -> Unit,
    onExitDemo: () -> Unit
) {
    var clockHhmm by remember { mutableStateOf("1200") }
    var batteryLevel by remember { mutableFloatStateOf(100f) }
    var plugged by remember { mutableStateOf(false) }
    var wifiLevel by remember { mutableFloatStateOf(4f) }
    var mobileLevel by remember { mutableFloatStateOf(4f) }
    var hideNotifications by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Demo Mode Controller", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = clockHhmm,
            onValueChange = { clockHhmm = it.filter { c -> c.isDigit() }.take(4) },
            label = { Text("Clock (hhmm)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Battery Level: ${batteryLevel.toInt()}%")
        Slider(value = batteryLevel, onValueChange = { batteryLevel = it }, valueRange = 0f..100f)
        TunerSwitchRow("Charging / Plugged", plugged) { plugged = it }
        Text("Wi-Fi Signal: ${wifiLevel.toInt()}/4")
        Slider(value = wifiLevel, onValueChange = { wifiLevel = it }, valueRange = 0f..4f, steps = 3)
        Text("Mobile Signal: ${mobileLevel.toInt()}/4")
        Slider(value = mobileLevel, onValueChange = { mobileLevel = it }, valueRange = 0f..4f, steps = 3)
        TunerSwitchRow("Hide Notifications", hideNotifications) { hideNotifications = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                onApplyDemo(
                    DemoModeConfig(
                        clockHhmm = clockHhmm,
                        batteryLevel = batteryLevel.toInt(),
                        plugged = plugged,
                        wifiLevel = wifiLevel.toInt(),
                        mobileLevel = mobileLevel.toInt(),
                        hideNotifications = hideNotifications
                    )
                )
            }) { Text("Apply Demo Mode") }
            OutlinedButton(onClick = onExitDemo) { Text("Exit Demo Mode") }
        }
    }
}

@Composable
private fun SettingsEditorTab(
    snapshot: SystemUiSnapshot,
    qsTilesRaw: String,
    onRefresh: () -> Unit,
    onExportBackup: (String) -> Unit
) {
    val context = LocalContext.current
    var table by remember { mutableStateOf(SettingsTable.SECURE) }
    var key by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var currentRead by remember { mutableStateOf<String?>(null) }
    var pendingDangerousWrite by remember { mutableStateOf<Pair<String, String>?>(null) }
    var history by remember { mutableStateOf(SystemUiTunerSuiteEngine.loadHistory(context)) }

    pendingDangerousWrite?.let { (dKey, dVal) ->
        AlertDialog(
            onDismissRequest = { pendingDangerousWrite = null },
            title = { Text("Confirm Sensitive Setting") },
            text = { Text("'$dKey' is a sensitive system setting. Writing '$dVal' to ${table.label} may affect device behavior. Continue?") },
            confirmButton = {
                Button(onClick = {
                    val ok = SystemUiTunerSuiteEngine.writeSetting(context, table, dKey, dVal)
                    pendingDangerousWrite = null
                    history = SystemUiTunerSuiteEngine.loadHistory(context)
                    Toast.makeText(context, if (ok) "Updated $dKey" else "Write failed", Toast.LENGTH_SHORT).show()
                    onRefresh()
                }) { Text("Confirm Write") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDangerousWrite = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Settings Table", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SettingsTable.entries.forEachIndexed { idx, t ->
                SegmentedButton(
                    selected = table == t,
                    onClick = { table = t },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = SettingsTable.entries.size)
                ) { Text(t.label) }
            }
        }
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text("Setting key") },
            isError = key.isNotEmpty() && !SystemUiTunerSuiteEngine.isValidSettingKey(key),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text("Value") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { currentRead = SystemUiTunerSuiteEngine.readSetting(context, table, key.trim()) },
                enabled = SystemUiTunerSuiteEngine.isValidSettingKey(key)
            ) { Text("Read") }
            Button(
                onClick = {
                    val cleanKey = key.trim()
                    if (SystemUiTunerSuiteEngine.isDangerousKey(cleanKey)) {
                        pendingDangerousWrite = cleanKey to value
                    } else {
                        val ok = SystemUiTunerSuiteEngine.writeSetting(context, table, cleanKey, value)
                        history = SystemUiTunerSuiteEngine.loadHistory(context)
                        Toast.makeText(context, if (ok) "Updated $cleanKey" else "Write failed", Toast.LENGTH_SHORT).show()
                        onRefresh()
                    }
                },
                enabled = SystemUiTunerSuiteEngine.isValidSettingKey(key)
            ) { Text("Write") }
            OutlinedButton(onClick = {
                val json = SystemUiTunerSuiteEngine.exportBackupJson(
                    blacklist = SystemUiTunerSuiteEngine.parseBlacklist(snapshot.iconBlacklist),
                    qsTiles = SystemUiTunerSuiteEngine.parseQsTiles(qsTilesRaw),
                    windowScale = snapshot.windowAnimationScale,
                    transitionScale = snapshot.transitionAnimationScale,
                    animatorScale = snapshot.animatorDurationScale,
                    history = history
                )
                onExportBackup(json)
            }) { Text("Export JSON") }
        }
        currentRead?.let {
            Text("Current value: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Text("Recent Changes (${history.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        history.take(10).forEach { entry ->
            Text(
                "${entry.table.label}: ${entry.key} = ${entry.newValue} (was ${entry.previousValue ?: "null"})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QuickSettingsGuidanceTab(
    qsTilesRaw: String,
    backups: List<QsLayoutBackup>,
    onSaveBackup: (String) -> Unit,
    onRestoreBackup: (QsLayoutBackup) -> Unit,
    onResetTiles: () -> Unit
) {
    var backupName by remember { mutableStateOf("") }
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

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("QS Layout Backups (${backups.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = backupName,
                        onValueChange = { backupName = it },
                        label = { Text("Backup name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onSaveBackup(backupName.trim()); backupName = "" }) {
                        Text("Save")
                    }
                }
                backups.forEach { b ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(b.name, fontWeight = FontWeight.Medium)
                            Text("${b.tiles.size} tiles", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = { onRestoreBackup(b) }) { Text("Restore") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsAndExperimentalTab(
    report: SystemUiDiagnosticsReport,
    onApplyTweak: (ExperimentalTweakSpec, String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("SystemUI Diagnostics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            "${report.manufacturer} ${report.model} · Android ${report.androidVersion} (API ${report.apiLevel})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "WRITE_SECURE_SETTINGS" to report.hasWriteSecureSettings,
                "DUMP" to report.hasDumpPermission,
                "WRITE_SETTINGS" to report.hasWriteSettings,
                "Shizuku" to (report.shizukuRunning && report.shizukuPermissionGranted),
                "Root" to report.rootBinaryPresent
            ).forEach { (label, ok) ->
                FilterChip(
                    selected = ok,
                    onClick = {},
                    label = { Text("$label: ${if (ok) "OK" else "No"}") }
                )
            }
        }

        Text("Experimental Tweaks (Level 3)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        SystemUiTunerPresets.EXPERIMENTAL_TWEAKS.forEach { tweak ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tweak.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                tweak.status.label,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    Text(tweak.description, style = MaterialTheme.typography.bodySmall)
                    Text(tweak.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onApplyTweak(tweak, "1") }) { Text("Enable (1)") }
                        OutlinedButton(onClick = { onApplyTweak(tweak, "0") }) { Text("Disable (0)") }
                    }
                }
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
