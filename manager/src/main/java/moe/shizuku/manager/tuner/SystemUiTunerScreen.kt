package moe.shizuku.manager.tuner

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.theme.OmniTokens

private enum class TunerTab(val label: String) {
    STATUS_BAR("Status bar"),
    IMMERSIVE("Immersive"),
    NAVIGATION("Navigation"),
    SHADE("Shade"),
    ADVANCED("Advanced"),
    EXPLORER("Explorer")
}

private data class TunerApp(val packageName: String, val label: String, val isSystem: Boolean)

/** What happened to a setting, in the words the row can show. */
private sealed interface Applied {
    data object Done : Applied
    data object Refused : Applied
    data object NoShell : Applied
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemUiTunerScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(TunerTab.STATUS_BAR) }
    var shellUp by remember { mutableStateOf(SystemSettingsManager.isShellAvailable()) }

    var blacklistedIcons by remember { mutableStateOf<Set<String>>(emptySet()) }
    var clockSeconds by remember { mutableStateOf<Boolean?>(null) }
    var batteryPercent by remember { mutableStateOf<Boolean?>(null) }
    var clockPosition by remember { mutableStateOf<SystemSettingsManager.ClockPosition?>(null) }

    var immersiveMode by remember { mutableStateOf(SystemSettingsManager.ImmersiveMode.NORMAL) }
    var perAppEnabled by remember { mutableStateOf(ImmersivePerApp.isEnabled(context)) }
    var perAppMode by remember { mutableStateOf(ImmersivePerApp.getMode(context)) }
    var perAppPackages by remember { mutableStateOf(ImmersivePerApp.getPackages(context)) }
    var games by remember { mutableStateOf<List<TunerApp>>(emptyList()) }
    var appSearch by remember { mutableStateOf("") }
    var appsLoaded by remember { mutableStateOf(false) }

    var gestureNav by remember { mutableStateOf<Boolean?>(null) }
    var animationScale by remember { mutableFloatStateOf(1f) }
    var qsTiles by remember { mutableStateOf("") }

    var selectedTable by remember { mutableStateOf(SystemSettingsManager.Table.GLOBAL) }
    var settingsList by remember { mutableStateOf<List<SystemSettingsManager.SettingItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var editingItem by remember { mutableStateOf<SystemSettingsManager.SettingItem?>(null) }
    var editValue by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    suspend fun loadApps() {
        if (appsLoaded) return
        games = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            pm.getInstalledApplications(PackageManager.GET_META_DATA)
                .map {
                    TunerApp(
                        packageName = it.packageName,
                        label = it.loadLabel(pm).toString(),
                        isSystem = (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    )
                }
                .sortedWith(compareBy({ it.isSystem }, { it.label.lowercase() }))
        }
        appsLoaded = true
    }

    suspend fun refresh() {
        shellUp = SystemSettingsManager.isShellAvailable()
        blacklistedIcons = SystemSettingsManager.getBlacklistedIcons()
        clockSeconds = SystemSettingsManager.getClockSeconds()
        batteryPercent = SystemSettingsManager.getBatteryPercent()
        clockPosition = SystemSettingsManager.getClockPosition()
        immersiveMode = SystemSettingsManager.getImmersiveMode()
        gestureNav = SystemSettingsManager.getGestureNavigation()
        animationScale = SystemSettingsManager.getAnimationScale() ?: 1f
        qsTiles = SystemSettingsManager.getSetting(
            SystemSettingsManager.Table.SECURE,
            "sysui_qs_tiles"
        ).orEmpty()
        if (selectedTab == TunerTab.EXPLORER) {
            settingsList = SystemSettingsManager.listSettings(selectedTable)
        }
    }

    LaunchedEffect(selectedTab, selectedTable) {
        loading = true
        if (selectedTab == TunerTab.IMMERSIVE) loadApps()
        refresh()
        loading = false
    }

    fun apply(label: String, block: suspend () -> Boolean) {
        scope.launch {
            val applied = when {
                !SystemSettingsManager.isShellAvailable() -> Applied.NoShell
                block() -> Applied.Done
                else -> Applied.Refused
            }
            note = when (applied) {
                Applied.Done -> "$label applied."
                Applied.Refused -> "$label was refused: this build does not support that setting."
                Applied.NoShell -> "Start Shizuku first; settings can only be written through the shell."
            }
            Toast.makeText(
                context,
                when (applied) {
                    Applied.Done -> "$label applied"
                    Applied.Refused -> "Not supported"
                    Applied.NoShell -> "Start Shizuku first"
                },
                Toast.LENGTH_SHORT
            ).show()
            refresh()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("SystemUI Tuner")
                        Text(
                            "Only settings this build accepts are kept; every write is read back.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch { loading = true; refresh(); loading = false }
                    }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .padding(bottom = bottomPadding)
        ) {
            if (!shellUp) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(
                        "Shizuku is not running. Nothing can be written; the values below are the current ones.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            ScrollableTabRow(selectedTabIndex = selectedTab.ordinal, edgePadding = 8.dp) {
                TunerTab.entries.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = { Text(tab.label) }
                    )
                }
            }

            if (loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            when (selectedTab) {
                TunerTab.STATUS_BAR -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Text(
                            "Android's native icon blacklist hides status bar slots; the clock and battery options are separate settings that not every build reads.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    apply("Minimal icons") {
                                        SystemSettingsManager.applyStatusBarPreset(
                                            setOf(
                                                "alarm_clock", "headset", "nfc", "hotspot",
                                                "cast", "vpn", "location"
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Minimal") }
                            OutlinedButton(
                                onClick = {
                                    apply("All icons") {
                                        SystemSettingsManager.applyStatusBarPreset(emptySet())
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Show all") }
                        }
                    }

                    item {
                        TunerSwitch(
                            title = "Clock seconds",
                            summary = "Show seconds in the status bar clock (Android 12+ SystemUI).",
                            checked = clockSeconds == true,
                            state = stateOf(clockSeconds, shellUp)
                        ) { enabled ->
                            apply("Clock seconds") {
                                SystemSettingsManager.setClockSeconds(enabled)
                            }
                        }
                    }

                    item {
                        TunerSwitch(
                            title = "Battery percentage",
                            summary = "Show the number beside the battery icon.",
                            checked = batteryPercent == true,
                            state = stateOf(batteryPercent, shellUp)
                        ) { enabled ->
                            apply("Battery percentage") {
                                SystemSettingsManager.setBatteryPercent(enabled)
                            }
                        }
                    }

                    item {
                        Text("Clock position", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Stored by custom ROMs only; AOSP has no supported key. A rejected value means this build keeps its own layout.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SystemSettingsManager.ClockPosition.entries.forEach { position ->
                                FilterChip(
                                    selected = clockPosition == position,
                                    onClick = {
                                        apply("Clock ${position.label.lowercase()}") {
                                            SystemSettingsManager.setClockPosition(position)
                                        }
                                    },
                                    label = { Text(position.label) }
                                )
                            }
                        }
                    }

                    items(SystemSettingsManager.STATUS_BAR_ICONS, key = { it.slot }) { icon ->
                        val isVisible = !blacklistedIcons.contains(icon.slot)
                        Card(
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        icon.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Slot: ${icon.slot}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = isVisible,
                                    onCheckedChange = { visible ->
                                        apply("${icon.label} icon") {
                                            SystemSettingsManager.setIconVisibility(icon.slot, visible)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                TunerTab.IMMERSIVE -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Text(
                            "A policy rule hides the bars for everything, or for one app at a time. Leaving a listed app puts the previous policy back.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    items(SystemSettingsManager.ImmersiveMode.entries) { mode ->
                        val isSelected = immersiveMode == mode
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    apply(mode.label) {
                                        SystemSettingsManager.setImmersiveMode(mode)
                                    }
                                },
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected)
                                    MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = isSelected, onClick = null)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        mode.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold
                                        else FontWeight.Normal
                                    )
                                    mode.value?.let {
                                        Text(
                                            "Rule: $it",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Per-app immersive", fontWeight = FontWeight.Bold)
                                        Text(
                                            "Applies a rule only while a selected app is in front, then restores the policy from before.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = perAppEnabled,
                                        onCheckedChange = { enabled ->
                                            scope.launch {
                                                ImmersivePerApp.setEnabled(context, enabled)
                                                perAppEnabled = ImmersivePerApp.isEnabled(context)
                                                Toast.makeText(
                                                    context,
                                                    if (enabled) "Per-app rules on" else "Per-app rules off",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    )
                                }

                                if (perAppEnabled) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ImmersivePerApp.Mode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = perAppMode == mode,
                                                onClick = {
                                                    perAppMode = mode
                                                    ImmersivePerApp.setMode(context, mode)
                                                },
                                                label = { Text(mode.label) }
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = appSearch,
                                        onValueChange = { appSearch = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("Search apps…") },
                                        singleLine = true,
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Search, contentDescription = null)
                                        }
                                    )

                                    Text(
                                        "${perAppPackages.size} apps with their own rule",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    games.filter {
                                        it.label.contains(appSearch, ignoreCase = true) ||
                                            it.packageName.contains(appSearch, ignoreCase = true)
                                    }.take(40).forEach { app ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    ImmersivePerApp.toggleApp(
                                                        context,
                                                        app.packageName
                                                    )
                                                    perAppPackages =
                                                        ImmersivePerApp.getPackages(context)
                                                }
                                                .padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    app.label,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    app.packageName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                            Checkbox(
                                                checked = perAppPackages.contains(app.packageName),
                                                onCheckedChange = {
                                                    ImmersivePerApp.toggleApp(
                                                        context,
                                                        app.packageName
                                                    )
                                                    perAppPackages =
                                                        ImmersivePerApp.getPackages(context)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                TunerTab.NAVIGATION -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        TunerSwitch(
                            title = "Gesture navigation",
                            summary = "Off is the three-button bar. Written to navigation_mode and read back.",
                            checked = gestureNav == true,
                            state = stateOf(gestureNav, shellUp)
                        ) { gestures ->
                            apply("Gesture navigation") {
                                SystemSettingsManager.setGestureNavigation(gestures)
                            }
                        }
                    }
                    item {
                        UnsupportedRow(
                            "Gesture indicator visibility",
                            "Android 12+ draws the handle from an overlay, not from a settings key an app can write."
                        )
                    }
                    item {
                        UnsupportedRow(
                            "Navigation bar timeout",
                            "The bar hides through immersive policy; there is no timeout setting in AOSP."
                        )
                    }
                    item {
                        UnsupportedRow(
                            "Predictive back animation",
                            "Controlled by the developer options flag predictive_back_enabled, which the shell cannot turn on per app."
                        )
                    }
                    item {
                        UnsupportedRow(
                            "Navigation bar contrast",
                            "Transient, controlled by SystemUI itself; no persistent setting exists."
                        )
                    }
                }

                TunerTab.SHADE -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text(
                            "Quick settings tile list",
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            qsTiles.ifBlank { "Not readable on this build." },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Tiles are edited from the shade's own edit screen; rewriting this list from an app is how a build ends up with no tiles at all.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    item {
                        UnsupportedRow(
                            "Quick settings columns and rows",
                            "Android computes the grid from the display size; OEM builds that change it do not read a stable key."
                        )
                    }
                    item {
                        UnsupportedRow(
                            "Brightness slider visibility",
                            "SystemUI decides from its own flags; there is no writable setting on AOSP."
                        )
                    }
                    item {
                        UnsupportedRow(
                            "Heads-up notification control",
                            "Heads-up is per-channel policy. Settings Explorer can reach vendor keys, but none here are documented."
                        )
                    }
                    item {
                        UnsupportedRow(
                            "Lock screen notification visibility",
                            "Owned by each app's notification channel and the lock screen policy, not by one global switch."
                        )
                    }
                    item {
                        UnsupportedRow(
                            "Screenshot sound",
                            "There is no setting in AOSP; OEM builds that expose it use their own key, reachable from Explorer."
                        )
                    }
                }

                TunerTab.ADVANCED -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text("Animation scale", fontWeight = FontWeight.SemiBold)
                        Text(
                            "${"%.1f".format(animationScale)}x — all three system animation scales.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = animationScale,
                            onValueChange = { animationScale = (it * 10).toInt() / 10f },
                            valueRange = 0f..1.5f,
                            steps = 14
                        )
                        OutlinedButton(
                            onClick = {
                                apply("Animation scale") {
                                    SystemSettingsManager.setAnimationScale(animationScale)
                                }
                            }
                        ) { Text("Apply scale") }
                    }

                    item {
                        Card(
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Restart System UI", fontWeight = FontWeight.Bold)
                                Text(
                                    "Kills SystemUI so Android draws it again. Needs root: the shell cannot kill another app's process, and the screen says so rather than blinking for no reason.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(onClick = {
                                    apply("SystemUI restart") {
                                        SystemSettingsManager.restartSystemUi()
                                    }
                                }) { Text("Restart SystemUI") }
                            }
                        }
                    }

                    item {
                        Card(
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Restore defaults", fontWeight = FontWeight.Bold)
                                Text(
                                    "Clears the icon blacklist, turns off clock seconds and battery percent, puts the animation scales back to 1.0 and removes the immersive policy. Per-app rules are switched off separately.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(onClick = {
                                    apply("Restore defaults") {
                                        SystemSettingsManager.restoreDefaults()
                                    }
                                }) { Text("Restore defaults") }
                            }
                        }
                    }

                    item {
                        UnsupportedRow(
                            "Display cutout handling",
                            "Cutout emulation is an overlay that needs a reboot and a package install, not a setting."
                        )
                    }
                    item {
                        UnsupportedRow(
                            "Status bar insets monitor",
                            "Insets belong to the app that draws them; a system-wide monitor would need the privileged insets API."
                        )
                    }
                }

                TunerTab.EXPLORER -> Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SystemSettingsManager.Table.entries.forEach { table ->
                            FilterChip(
                                selected = selectedTable == table,
                                onClick = { selectedTable = table },
                                label = { Text(table.arg.uppercase()) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        placeholder = { Text("Search ${selectedTable.arg} keys & values...") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    val filtered = remember(settingsList, searchQuery) {
                        if (searchQuery.isBlank()) settingsList
                        else settingsList.filter {
                            it.key.contains(searchQuery, ignoreCase = true) ||
                                it.value.contains(searchQuery, ignoreCase = true)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { "${it.table}_${it.key}" }) { item ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        editingItem = item
                                        editValue = item.value
                                    },
                                shape = MaterialTheme.shapes.extraLarge,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                                )
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        item.key,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        item.value,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OmniTokens.brandPrimary(),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            note?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }
    }

    editingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text("Edit ${item.key}") },
            text = {
                Column {
                    Text("Table: ${item.table.arg}", style = MaterialTheme.typography.labelSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editValue,
                        onValueChange = { editValue = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Value") }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        val success = SystemSettingsManager.putSetting(
                            item.table,
                            item.key,
                            editValue
                        )
                        Toast.makeText(
                            context,
                            if (success) "Saved" else "Failed to save",
                            Toast.LENGTH_SHORT
                        ).show()
                        if (success) {
                            editingItem = null
                            refresh()
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) { Text("Cancel") }
            }
        )
    }
}

/** One line of support state, which is what every row here is honest about. */
private fun stateOf(value: Any?, shellUp: Boolean): String = when {
    !shellUp -> "Needs Shizuku"
    value == null -> "Not supported on this build"
    else -> "Supported"
}

@Composable
private fun TunerSwitch(
    title: String,
    summary: String,
    checked: Boolean,
    state: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    state,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state == "Supported") OmniTokens.brandPrimary()
                    else MaterialTheme.colorScheme.error
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun UnsupportedRow(title: String, reason: String) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(
                reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Not supported",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
