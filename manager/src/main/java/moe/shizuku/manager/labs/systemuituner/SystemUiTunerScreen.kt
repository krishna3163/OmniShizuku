@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package moe.shizuku.manager.labs.systemuituner

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AirplanemodeActive
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Hd
import androidx.compose.material.icons.outlined.Headset
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ScreenLockRotation
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.BrightnessLow
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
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
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = { Text("Import System UI Profile JSON") },
            text = {
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = { jsonText = it },
                    label = { Text("Paste profile JSON") },
                    minLines = 4,
                    maxLines = 8,
                    colors = tunerTextFieldColors()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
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
                    },
                    colors = tunerPrimaryButtonColors()
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Cancel", color = ToolboxPalette.TextSecondary)
                }
            }
        )
    }

    exportPreviewText?.let { exported ->
        AlertDialog(
            onDismissRequest = { exportPreviewText = null },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = { Text("Exported Profile JSON") },
            text = {
                OutlinedTextField(
                    value = exported,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 10,
                    colors = tunerTextFieldColors()
                )
            },
            confirmButton = {
                TextButton(onClick = { exportPreviewText = null }) {
                    Text("Close", color = ToolboxPalette.ActivePillBg)
                }
            }
        )
    }

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "System UI Tuner",
                            color = ToolboxPalette.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Status bar, animations & profiles",
                            style = MaterialTheme.typography.labelSmall,
                            color = ToolboxPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showHistory = true }) {
                        Icon(Icons.Outlined.History, contentDescription = "History")
                    }
                    IconButton(onClick = { refresh() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    titleContentColor = ToolboxPalette.TextPrimary,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextPrimary
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(bottom = bottomPadding)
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

            ToolboxSegmentedRow(
                options = listOf("Status", "Display", "QS Tiles", "Profiles"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))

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
        TunerSwitchRow(
            label = "Show seconds in clock",
            checked = snapshot.clockSeconds == 1,
            icon = Icons.Outlined.Timer,
            onCheckedChange = onToggleClockSeconds
        )
        TunerSwitchRow(
            label = "Show battery percentage",
            checked = snapshot.batteryPercent == 1,
            icon = Icons.Outlined.Percent,
            onCheckedChange = onToggleBatteryPercent
        )
        TunerSwitchRow(
            label = "System UI Demo Mode (clean 12:00 / 100%)",
            checked = demoMode,
            icon = Icons.Outlined.AutoAwesome,
            onCheckedChange = onToggleDemoMode
        )

        Spacer(Modifier.height(4.dp))
        Text(
            "Status Bar Icons (OEMs like MIUI/OneUI may ignore icon_blacklist)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = ToolboxPalette.TextSecondary
        )
        StatusBarIconSlot.entries.forEach { slot ->
            val visible = slot.allKeys.none { it in hidden }
            TunerSwitchRow(
                label = slot.label,
                checked = visible,
                icon = statusBarSlotIcon(slot)
            ) { isVisible ->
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
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
            border = BorderStroke(1.dp, ToolboxPalette.Divider)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Navigation Mode: ${navInfo.label}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ToolboxPalette.TextPrimary
                )
                Text(navInfo.guidance, style = MaterialTheme.typography.bodySmall, color = ToolboxPalette.TextSecondary)
                OutlinedButton(
                    onClick = onOpenDisplaySettings,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                    colors = tunerOutlinedButtonColors()
                ) { Text("Open Display & Navigation Settings") }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
            border = BorderStroke(1.dp, ToolboxPalette.Divider)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Global Immersive Policy",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ToolboxPalette.TextPrimary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
                ImmersiveModeOption.entries.forEach { opt ->
                    val selected = (opt == ImmersiveModeOption.NONE && snapshot.policyControl.isBlank()) ||
                        snapshot.policyControl == opt.policyValue
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) ToolboxPalette.CardSurfaceElevated else ToolboxPalette.CardSurface)
                            .clickable { onApplyImmersive(opt) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onApplyImmersive(opt) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = ToolboxPalette.SwitchOrange,
                                unselectedColor = ToolboxPalette.TextMuted
                            )
                        )
                        Text(opt.label, color = if (selected) ToolboxPalette.TextPrimary else ToolboxPalette.TextSecondary)
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
            border = BorderStroke(1.dp, ToolboxPalette.Divider)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Animation Scales",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ToolboxPalette.TextPrimary
                )
                Text("Window animation scale: ${"%.2f".format(winScale)}x", color = ToolboxPalette.TextSecondary, style = MaterialTheme.typography.bodySmall)
                Slider(value = winScale, onValueChange = { winScale = it }, valueRange = 0f..2f, steps = 7, colors = tunerSliderColors())
                Text("Transition animation scale: ${"%.2f".format(transScale)}x", color = ToolboxPalette.TextSecondary, style = MaterialTheme.typography.bodySmall)
                Slider(value = transScale, onValueChange = { transScale = it }, valueRange = 0f..2f, steps = 7, colors = tunerSliderColors())
                Text("Animator duration scale: ${"%.2f".format(animScale)}x", color = ToolboxPalette.TextSecondary, style = MaterialTheme.typography.bodySmall)
                Slider(value = animScale, onValueChange = { animScale = it }, valueRange = 0f..2f, steps = 7, colors = tunerSliderColors())
                Button(
                    onClick = { onApplyAnimations(winScale, transScale, animScale) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = tunerPrimaryButtonColors()
                ) {
                    Text("Apply Animation Scales")
                }
            }
        }
    }
}

private data class ParsedQsTile(
    val raw: String,
    val label: String,
    val icon: ImageVector,
    val isCustom: Boolean
)

private fun parseQsTile(rawTile: String): ParsedQsTile {
    val isCustom = rawTile.startsWith("custom(") || rawTile.contains('/')
    val cleaned = rawTile
        .removePrefix("custom(")
        .removeSuffix(")")
        .trim()
    val rawKey = if (isCustom) {
        val afterSlash = cleaned.substringAfterLast('/').trim()
        val beforeSlash = cleaned.substringBefore('/').trim()
        val candidate = if (afterSlash.isNotBlank()) {
            afterSlash.substringAfterLast('.')
        } else {
            beforeSlash.substringAfterLast('.')
        }
        candidate
            .removeSuffix("TileService")
            .removeSuffix("QSTile")
            .removeSuffix("QsTile")
            .removeSuffix("Service")
            .removeSuffix("Qs")
            .ifBlank { beforeSlash.ifBlank { cleaned } }
    } else {
        cleaned
    }

    val lower = rawKey.lowercase()
    val knownLabel = when (lower) {
        "wifi" -> "Wi-Fi"
        "cell" -> "Mobile Data"
        "bt" -> "Bluetooth"
        "dnd" -> "Do Not Disturb"
        "qr_code_scanner" -> "QR Scanner"
        "mictoggle" -> "Mic Access"
        "cameratoggle" -> "Camera Access"
        "saver" -> "Battery Saver"
        "dark" -> "Dark Theme"
        "night" -> "Night Light"
        "reduce_brightness" -> "Extra Dim"
        "font_scaling" -> "Font Size"
        "color_correction" -> "Color Correction"
        "inversion" -> "Color Inversion"
        "hearing_devices" -> "Hearing Devices"
        "onehanded" -> "One-Handed"
        "screenrecord" -> "Screen Record"
        "screenshot" -> "Screenshot"
        "rotation" -> "Auto-Rotate"
        "airplane" -> "Airplane Mode"
        "hotspot" -> "Hotspot"
        "alarm" -> "Alarm"
        "battery" -> "Battery"
        "volume" -> "Volume"
        "cast" -> "Cast"
        "location" -> "Location"
        "flashlight" -> "Flashlight"
        "nfc" -> "NFC"
        "vpn" -> "VPN"
        "talkback" -> "TalkBack"
        "sharing" -> "Nearby Share"
        "safetycenter" -> "Safety Center"
        "systemupdate" -> "System Update"
        "gifmaker" -> "GIF Maker"
        "audioeffect" -> "Audio Effect"
        "focusmode" -> "Focus Mode"
        "selfiecamera" -> "Selfie Camera"
        "soundsearch" -> "Sound Search"
        "storageassistant" -> "Storage"
        else -> null
    }

    val label = knownLabel ?: rawKey
        .replace(Regex("([a-z])([A-Z])"), "$1 $2")
        .replace(Regex("([A-Z]+)([A-Z][a-z])"), "$1 $2")
        .replace('_', ' ')
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .joinToString(" ") { word ->
            if (word.length <= 2 && word.all { it.isUpperCase() }) word
            else word.replaceFirstChar { it.uppercase() }
        }
        .ifBlank { rawTile }

    val icon = when {
        lower.contains("wifi") -> Icons.Outlined.Wifi
        lower.contains("hotspot") -> Icons.Outlined.WifiTethering
        lower.contains("cell") || lower.contains("signal") || lower.contains("data") -> Icons.Outlined.SignalCellularAlt
        lower == "bt" || lower.contains("bluetooth") -> Icons.Outlined.Bluetooth
        lower == "dnd" || lower.contains("zen") -> Icons.Outlined.DoNotDisturbOn
        lower.contains("battery") || lower == "saver" -> Icons.Outlined.BatterySaver
        lower.contains("flash") -> Icons.Outlined.FlashlightOn
        lower.contains("airplane") -> Icons.Outlined.AirplanemodeActive
        lower.contains("alarm") -> Icons.Outlined.Alarm
        lower.contains("volume") -> Icons.Outlined.VolumeUp
        lower.contains("cast") -> Icons.Outlined.Cast
        lower.contains("location") -> Icons.Outlined.LocationOn
        lower.contains("rotation") -> Icons.Outlined.ScreenLockRotation
        lower.contains("screenrecord") -> Icons.Outlined.Videocam
        lower.contains("screenshot") -> Icons.Outlined.Screenshot
        lower.contains("qr") -> Icons.Outlined.QrCodeScanner
        lower.contains("mic") -> Icons.Outlined.Mic
        lower.contains("camera") || lower.contains("selfie") -> Icons.Outlined.CameraAlt
        lower.contains("dark") -> Icons.Outlined.DarkMode
        lower.contains("night") -> Icons.Outlined.Nightlight
        lower.contains("brightness") -> Icons.Outlined.BrightnessLow
        lower.contains("font") -> Icons.Outlined.FormatSize
        lower.contains("color") -> Icons.Outlined.Palette
        lower.contains("inversion") -> Icons.Outlined.InvertColors
        lower.contains("hearing") -> Icons.Outlined.Hearing
        lower.contains("talkback") -> Icons.Outlined.AccessibilityNew
        lower.contains("onehand") -> Icons.Outlined.Smartphone
        lower.contains("shar") -> Icons.Outlined.Share
        lower.contains("safety") -> Icons.Outlined.Shield
        lower.contains("update") -> Icons.Outlined.SystemUpdate
        lower.contains("calc") -> Icons.Outlined.Calculate
        lower.contains("focus") -> Icons.Outlined.Workspaces
        lower.contains("nfc") -> Icons.Outlined.Nfc
        lower.contains("vpn") -> Icons.Outlined.VpnKey
        isCustom -> Icons.Outlined.Extension
        else -> Icons.Outlined.Workspaces
    }

    return ParsedQsTile(raw = rawTile, label = label, icon = icon, isCustom = isCustom)
}

@Composable
private fun QuickSettingsGuidanceTab(
    qsTilesRaw: String,
    onResetTiles: () -> Unit
) {
    val parsedTiles = remember(qsTilesRaw) {
        qsTilesRaw.split(',').map { it.trim() }.filter { it.isNotBlank() }.map { parseQsTile(it) }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
            border = BorderStroke(1.dp, ToolboxPalette.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Current Quick Settings Tiles",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ToolboxPalette.TextPrimary
                        )
                        Text(
                            "Order matches your active Quick Settings panel",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ToolboxPalette.ActivePillBg
                    ) {
                        Text(
                            text = parsedTiles.size.toString(),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ToolboxPalette.ActivePillText
                        )
                    }
                }

                if (parsedTiles.isEmpty()) {
                    Text(
                        "No custom sysui_qs_tiles value set (using system default).",
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxPalette.TextSecondary
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        parsedTiles.forEach { tile ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (tile.isCustom) ToolboxPalette.PlugActiveBlueGrey.copy(alpha = 0.25f) else ToolboxPalette.SocketHoleDark,
                                border = BorderStroke(
                                    1.dp,
                                    if (tile.isCustom) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = tile.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = if (tile.isCustom) ToolboxPalette.PlugActiveLight else ToolboxPalette.TextSecondary
                                    )
                                    Text(
                                        text = tile.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ToolboxPalette.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ToolboxPalette.SocketHoleDark,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp).padding(top = 1.dp),
                            tint = ToolboxPalette.TextSecondary
                        )
                        Text(
                            "Android 13+ and many OEMs require arranging or adding tiles manually via Quick Settings Edit mode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                }

                OutlinedButton(
                    onClick = onResetTiles,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                    colors = tunerOutlinedButtonColors()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Reset QS Tiles to System Default")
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
                OutlinedButton(
                    onClick = onResetPrevious,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                    colors = tunerOutlinedButtonColors()
                ) {
                    Text("Reset to Previous", maxLines = 1, softWrap = false)
                }
            }
            OutlinedButton(
                onClick = onRestoreStock,
                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                colors = tunerOutlinedButtonColors()
            ) {
                Text("Restore Stock", maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = onOpenImport,
                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                colors = tunerOutlinedButtonColors()
            ) {
                Text("Import JSON", maxLines = 1, softWrap = false)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Save current as custom profile") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = tunerTextFieldColors()
            )
            Button(
                onClick = { onSaveCurrentAsCustom(newName.trim()); newName = "" },
                enabled = newName.trim().isNotEmpty(),
                colors = tunerPrimaryButtonColors()
            ) { Text("Save") }
        }

        (builtIn + custom).forEach { profile ->
            val isActive = profile.id == activeProfileId
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isActive) ToolboxPalette.CardSurfaceElevated else ToolboxPalette.CardSurface
                ),
                border = BorderStroke(
                    1.dp,
                    if (isActive) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        profile.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ToolboxPalette.TextPrimary
                    )
                    Text(profile.description, style = MaterialTheme.typography.bodySmall, color = ToolboxPalette.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApply(profile) },
                            colors = tunerPrimaryButtonColors()
                        ) { Text("Apply") }
                        OutlinedButton(
                            onClick = { onExport(profile) },
                            border = BorderStroke(1.dp, ToolboxPalette.Divider),
                            colors = tunerOutlinedButtonColors()
                        ) { Text("Export") }
                    }
                }
            }
        }
    }
}

private fun statusBarSlotIcon(slot: StatusBarIconSlot): ImageVector = when (slot) {
    StatusBarIconSlot.CLOCK -> Icons.Outlined.Schedule
    StatusBarIconSlot.BATTERY -> Icons.Outlined.BatteryFull
    StatusBarIconSlot.WIFI -> Icons.Outlined.Wifi
    StatusBarIconSlot.MOBILE -> Icons.Outlined.SignalCellularAlt
    StatusBarIconSlot.BLUETOOTH -> Icons.Outlined.Bluetooth
    StatusBarIconSlot.ALARM -> Icons.Outlined.Alarm
    StatusBarIconSlot.VOLUME -> Icons.Outlined.VolumeUp
    StatusBarIconSlot.DND -> Icons.Outlined.DoNotDisturbOn
    StatusBarIconSlot.CAST -> Icons.Outlined.Cast
    StatusBarIconSlot.HOTSPOT -> Icons.Outlined.WifiTethering
    StatusBarIconSlot.NFC -> Icons.Outlined.Nfc
    StatusBarIconSlot.VPN -> Icons.Outlined.VpnKey
    StatusBarIconSlot.HEADSET -> Icons.Outlined.Headset
    StatusBarIconSlot.AIRPLANE -> Icons.Outlined.AirplanemodeActive
    StatusBarIconSlot.LOCATION -> Icons.Outlined.LocationOn
    StatusBarIconSlot.ROTATE -> Icons.Outlined.ScreenLockRotation
    StatusBarIconSlot.VOLTE -> Icons.Outlined.Hd
    StatusBarIconSlot.VONR -> Icons.Outlined.SignalCellularAlt
}

@Composable
private fun TunerSwitchRow(
    label: String,
    checked: Boolean,
    icon: ImageVector? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = ToolboxPalette.CardSurface,
        border = BorderStroke(1.dp, if (checked) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (icon != null) {
                HexSocketBadge(
                    icon = icon,
                    size = 36.dp,
                    containerColor = if (checked) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                    contentColor = if (checked) ToolboxPalette.PlugActiveLight else ToolboxPalette.TextSecondary
                )
                Spacer(Modifier.width(12.dp))
            }
            Text(
                label,
                modifier = Modifier.weight(1f),
                color = ToolboxPalette.TextPrimary,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ToolboxPalette.ActivePillBg,
                    checkedTrackColor = ToolboxPalette.SwitchOrange,
                    checkedBorderColor = ToolboxPalette.SwitchOrange,
                    uncheckedThumbColor = ToolboxPalette.TextMuted,
                    uncheckedTrackColor = ToolboxPalette.SwitchOff,
                    uncheckedBorderColor = ToolboxPalette.Divider
                )
            )
        }
    }
}

private fun tunerMsg(res: LabOperationResult<*>): String = when (res) {
    is LabOperationResult.Success -> res.message
    is LabOperationResult.Failure -> res.message
}

@Composable
private fun tunerSliderColors() = SliderDefaults.colors(
    thumbColor = ToolboxPalette.ActivePillBg,
    activeTrackColor = ToolboxPalette.SwitchOrange,
    inactiveTrackColor = ToolboxPalette.SocketStripBg
)

@Composable
private fun tunerPrimaryButtonColors() = ButtonDefaults.buttonColors(
    containerColor = ToolboxPalette.ActivePillBg,
    contentColor = ToolboxPalette.ActivePillText,
    disabledContainerColor = ToolboxPalette.SocketStripBg,
    disabledContentColor = ToolboxPalette.TextMuted
)

@Composable
private fun tunerOutlinedButtonColors() = ButtonDefaults.outlinedButtonColors(
    contentColor = ToolboxPalette.TextPrimary
)

@Composable
private fun tunerTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
    unfocusedBorderColor = ToolboxPalette.Divider,
    focusedTextColor = ToolboxPalette.TextPrimary,
    unfocusedTextColor = ToolboxPalette.TextPrimary,
    focusedLabelColor = ToolboxPalette.TextSecondary,
    unfocusedLabelColor = ToolboxPalette.TextMuted,
    cursorColor = ToolboxPalette.SwitchOrange,
    focusedContainerColor = ToolboxPalette.SocketHoleDark,
    unfocusedContainerColor = ToolboxPalette.SocketHoleDark
)
