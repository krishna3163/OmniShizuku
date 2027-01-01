package moe.shizuku.manager.essentials

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import moe.shizuku.manager.essentials.service.EssentialsAccessibilityService
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.ToolboxPalette

/**
 * "Shut Up!" - the stored rules behind the media muter.
 *
 * Three kinds of rule, all of them per app:
 *
 *  - **Targets**: the apps whose media is silenced while they are open, with the level each one
 *    is set to (0% is mute, 40% is quiet enough to hear a video without filling a room).
 *  - **Automation**: games muted without being listed, a separate level while Bluetooth audio is
 *    connected, and whether calls pause the rules.
 *  - **Restore**: how long to wait after leaving a target before the previous media volume is put
 *    back.
 *
 * Nothing here applies anything; [ShutUpController] does, driven by the foreground app the
 * accessibility service reports.
 */
object ShutUpEngine {
    private const val PREFS_NAME = "essentials_shutup"
    private const val KEY_ENABLED = "shutup_enabled"
    private const val KEY_RESTORE_DELAY = "shutup_restore_delay"
    private const val KEY_MUTED_PACKAGES = "shutup_muted_packages"
    private const val KEY_LEVELS = "shutup_app_levels"
    private const val KEY_NOTIFICATION = "shutup_notification"
    private const val KEY_CALL_GUARD = "shutup_call_guard"
    private const val KEY_GAME_MODE = "shutup_game_mode"
    private const val KEY_BLUETOOTH = "shutup_bluetooth_rule"
    private const val KEY_BLUETOOTH_LEVEL = "shutup_bluetooth_level"

    private fun getPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_ENABLED, false)

    fun getRestoreDelay(context: Context): Int =
        getPrefs(context).getInt(KEY_RESTORE_DELAY, 3)

    fun getMutedPackages(context: Context): Set<String> =
        getPrefs(context).getStringSet(KEY_MUTED_PACKAGES, emptySet())?.toSet() ?: emptySet()

    fun setEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun setRestoreDelay(context: Context, seconds: Int) {
        getPrefs(context).edit().putInt(KEY_RESTORE_DELAY, seconds).apply()
    }

    fun toggleApp(context: Context, packageName: String) {
        val current = getMutedPackages(context).toMutableSet()
        if (current.contains(packageName)) {
            current.remove(packageName)
        } else {
            current.add(packageName)
        }
        getPrefs(context).edit().putStringSet(KEY_MUTED_PACKAGES, current).apply()
    }

    /** The media level for an app, as a percentage of the stream's maximum. */
    fun getAppLevel(context: Context, packageName: String): Int =
        getLevels(context)[packageName] ?: 0

    fun setAppLevel(context: Context, packageName: String, percent: Int) {
        val levels = getLevels(context).toMutableMap()
        levels[packageName] = percent.coerceIn(0, 100)
        getPrefs(context).edit().putString(KEY_LEVELS, JSONObject(levels).toString()).apply()
    }

    fun getLevels(context: Context): Map<String, Int> {
        val raw = getPrefs(context).getString(KEY_LEVELS, null) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            json.keys().asSequence().associateWith { json.optInt(it, 0) }
        }.getOrDefault(emptyMap())
    }

    fun isNotificationEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_NOTIFICATION, true)

    fun setNotificationEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_NOTIFICATION, enabled).apply()
    }

    fun isCallGuardEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_CALL_GUARD, true)

    fun setCallGuardEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_CALL_GUARD, enabled).apply()
    }

    fun isGameModeEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_GAME_MODE, false)

    fun setGameModeEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_GAME_MODE, enabled).apply()
    }

    fun isBluetoothRuleEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_BLUETOOTH, false)

    fun setBluetoothRuleEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_BLUETOOTH, enabled).apply()
    }

    fun getBluetoothLevel(context: Context): Int =
        getPrefs(context).getInt(KEY_BLUETOOTH_LEVEL, 30)

    fun setBluetoothLevel(context: Context, percent: Int) {
        getPrefs(context).edit().putInt(KEY_BLUETOOTH_LEVEL, percent.coerceIn(0, 100)).apply()
    }
}

data class AppItem(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val isGame: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShutUpScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var isEnabled by remember { mutableStateOf(ShutUpEngine.isEnabled(context)) }
    var restoreDelay by remember { mutableIntStateOf(ShutUpEngine.getRestoreDelay(context)) }
    var mutedApps by remember { mutableStateOf(ShutUpEngine.getMutedPackages(context)) }
    var levels by remember { mutableStateOf(ShutUpEngine.getLevels(context)) }
    var installedApps by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var showAppPicker by remember { mutableStateOf(false) }
    var notification by remember { mutableStateOf(ShutUpEngine.isNotificationEnabled(context)) }
    var callGuard by remember { mutableStateOf(ShutUpEngine.isCallGuardEnabled(context)) }
    var gameMode by remember { mutableStateOf(ShutUpEngine.isGameModeEnabled(context)) }
    var bluetoothRule by remember { mutableStateOf(ShutUpEngine.isBluetoothRuleEnabled(context)) }
    var bluetoothLevel by remember { mutableIntStateOf(ShutUpEngine.getBluetoothLevel(context)) }
    val accessibilityConnected = EssentialsAccessibilityService.isConnected()

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                .map { appInfo ->
                    AppItem(
                        packageName = appInfo.packageName,
                        label = appInfo.loadLabel(pm).toString(),
                        isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                        isGame = appInfo.category == ApplicationInfo.CATEGORY_GAME
                    )
                }
                .sortedWith(compareBy({ it.isSystem }, { it.label.lowercase() }))
            installedApps = apps
        }
    }

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Shut Up! Media Muter", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = ToolboxPalette.TextPrimary)
                        Text(
                            "Per-app media volume, applied while the app is open",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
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
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Master switch
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ToolboxPalette.CardSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, if (isEnabled) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HexSocketBadge(
                        icon = Icons.Outlined.VolumeOff,
                        size = 42.dp,
                        containerColor = if (isEnabled) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                        contentColor = if (isEnabled) ToolboxPalette.PlugActiveLight else ToolboxPalette.TextSecondary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Enable Shut Up!",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp, color = ToolboxPalette.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            when {
                                !isEnabled ->
                                    "Off. Nothing is muted and no volume is changed."
                                !accessibilityConnected ->
                                    "On, but the accessibility service is not running - no app can be detected."
                                else ->
                                    "Watching the foreground app: targets are set to their own level, then restored."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                    Switch(
                        colors = shutUpSwitchColors(),
                        checked = isEnabled,
                        onCheckedChange = { checked ->
                            isEnabled = checked
                            ShutUpEngine.setEnabled(context, checked)
                            ShutUpController.refresh(context)
                        }
                    )
                }
            }

            // Target apps, each with the level it is set to
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ToolboxPalette.CardSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, ToolboxPalette.Divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HexSocketBadge(
                            icon = Icons.Outlined.Layers,
                            size = 42.dp,
                            containerColor = ToolboxPalette.SocketHoleDark,
                            contentColor = ToolboxPalette.PlugActiveLight
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Target Applications", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ToolboxPalette.TextPrimary)
                            Text(
                                "${mutedApps.size} apps with their own level",
                                style = MaterialTheme.typography.bodySmall,
                                color = ToolboxPalette.TextSecondary
                            )
                        }
                        FilledTonalButton(
                            onClick = { showAppPicker = !showAppPicker },
                            enabled = isEnabled,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ToolboxPalette.ActivePillBg,
                                contentColor = ToolboxPalette.ActivePillText,
                                disabledContainerColor = ToolboxPalette.SocketStripBg,
                                disabledContentColor = ToolboxPalette.TextMuted
                            )
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (showAppPicker) "Done" else "Configure")
                        }
                    }

                    if (showAppPicker) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search installed apps...", color = ToolboxPalette.TextMuted) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = ToolboxPalette.TextSecondary) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
                                unfocusedBorderColor = ToolboxPalette.Divider,
                                focusedTextColor = ToolboxPalette.TextPrimary,
                                unfocusedTextColor = ToolboxPalette.TextPrimary,
                                cursorColor = ToolboxPalette.SwitchOrange,
                                focusedContainerColor = ToolboxPalette.SocketHoleDark,
                                unfocusedContainerColor = ToolboxPalette.SocketHoleDark
                            )
                        )

                        val filtered = installedApps.filter {
                            it.label.contains(searchQuery, ignoreCase = true) ||
                                    it.packageName.contains(searchQuery, ignoreCase = true)
                        }.take(40)

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            filtered.forEach { app ->
                                val selected = mutedApps.contains(app.packageName)
                                val level = levels[app.packageName] ?: 0
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                ShutUpEngine.toggleApp(context, app.packageName)
                                                mutedApps = ShutUpEngine.getMutedPackages(context)
                                            }
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                app.label,
                                                fontWeight = FontWeight.Medium,
                                                color = ToolboxPalette.TextPrimary,
                                                maxLines = 1
                                            )
                                            Text(
                                                app.packageName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ToolboxPalette.TextSecondary,
                                                maxLines = 1
                                            )
                                        }
                                        if (selected) {
                                            Text(
                                                "$level%",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = ToolboxPalette.SwitchOrange
                                            )
                                        }
                                        Checkbox(
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = ToolboxPalette.SwitchOrange,
                                                uncheckedColor = ToolboxPalette.TextMuted,
                                                checkmarkColor = ToolboxPalette.ActivePillBg
                                            ),
                                            checked = selected,
                                            onCheckedChange = {
                                                ShutUpEngine.toggleApp(context, app.packageName)
                                                mutedApps = ShutUpEngine.getMutedPackages(context)
                                            }
                                        )
                                    }

                                    // The per-app level, only for an app that is a target: 0% is
                                    // mute, 100% leaves it alone while the app is open.
                                    if (selected) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                if (level == 0) Icons.Outlined.VolumeOff
                                                else Icons.Outlined.VolumeUp,
                                                contentDescription = null,
                                                tint = ToolboxPalette.TextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Slider(
                                                value = level.toFloat(),
                                                onValueChange = { value ->
                                                    val percent = value.toInt()
                                                    ShutUpEngine.setAppLevel(
                                                        context,
                                                        app.packageName,
                                                        percent
                                                    )
                                                    levels = ShutUpEngine.getLevels(context)
                                                },
                                                valueRange = 0f..100f,
                                                steps = 9,
                                                colors = shutUpSliderColors(),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(horizontal = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            "Android cannot route one app's audio through another process, so this sets the media stream while the app is in front and puts it back when you leave.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                }
            }

            // General
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
                border = androidx.compose.foundation.BorderStroke(1.dp, ToolboxPalette.Divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("General", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ToolboxPalette.TextPrimary)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Volume Restore Delay", fontWeight = FontWeight.Medium, color = ToolboxPalette.TextPrimary)
                        Text(
                            "${restoreDelay}s",
                            color = ToolboxPalette.SwitchOrange,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        "Seconds to wait after leaving a muted app before the previous media volume is restored.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxPalette.TextSecondary
                    )
                    Slider(
                        value = restoreDelay.toFloat(),
                        onValueChange = {
                            restoreDelay = it.toInt()
                            ShutUpEngine.setRestoreDelay(context, it.toInt())
                        },
                        valueRange = 1f..15f,
                        steps = 13,
                        colors = shutUpSliderColors(),
                        enabled = isEnabled
                    )

                    SettingRow(
                        title = "Notification alert",
                        summary = "Show a notification while the media volume is being held down.",
                        checked = notification,
                        enabled = isEnabled
                    ) { checked ->
                        notification = checked
                        ShutUpEngine.setNotificationEnabled(context, checked)
                    }

                    SettingRow(
                        title = "Pause during calls",
                        summary = "Leave the volume alone while a phone or VoIP call is active.",
                        checked = callGuard,
                        enabled = isEnabled
                    ) { checked ->
                        callGuard = checked
                        ShutUpEngine.setCallGuardEnabled(context, checked)
                    }
                }
            }

            // Automation
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
                border = androidx.compose.foundation.BorderStroke(1.dp, ToolboxPalette.Divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Automation", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ToolboxPalette.TextPrimary)

                    SettingRow(
                        title = "Game mode",
                        summary = "Mute every app the system marks as a game, without listing it above.",
                        checked = gameMode,
                        enabled = isEnabled
                    ) { checked ->
                        gameMode = checked
                        ShutUpEngine.setGameModeEnabled(context, checked)
                    }

                    SettingRow(
                        title = "Bluetooth audio rules",
                        summary = "Use a separate level while headphones or a speaker are connected.",
                        checked = bluetoothRule,
                        enabled = isEnabled
                    ) { checked ->
                        bluetoothRule = checked
                        ShutUpEngine.setBluetoothRuleEnabled(context, checked)
                    }

                    if (bluetoothRule) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Bluetooth level", fontWeight = FontWeight.Medium, color = ToolboxPalette.TextPrimary)
                            Text(
                                "$bluetoothLevel%",
                                color = ToolboxPalette.SwitchOrange,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = bluetoothLevel.toFloat(),
                            onValueChange = {
                                bluetoothLevel = it.toInt()
                                ShutUpEngine.setBluetoothLevel(context, it.toInt())
                            },
                            valueRange = 0f..100f,
                            steps = 9,
                            colors = shutUpSliderColors(),
                            enabled = isEnabled
                        )
                        Text(
                            "Applied to every target while a Bluetooth audio device is the output.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                }
            }

            // Quick controls
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
                border = androidx.compose.foundation.BorderStroke(1.dp, ToolboxPalette.Divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Quick Controls", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ToolboxPalette.TextPrimary)
                    Text(
                        "Add the \"Shut Up!\" tile from the notification panel's edit screen to switch the rules on and off without opening the app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxPalette.TextSecondary
                    )
                    Text(
                        "Foreground detection needs the OmniShizuku accessibility service, which the Essentials features already use.",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (accessibilityConnected) {
                            ToolboxPalette.TextSecondary
                        } else {
                            ToolboxPalette.SwitchOrange
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(bottomPadding + 24.dp))
        }
    }
}

/** A switch that says what it does underneath it. */
@Composable
private fun SettingRow(
    title: String,
    summary: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium, color = ToolboxPalette.TextPrimary)
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = ToolboxPalette.TextSecondary
            )
        }
        Switch(
            colors = shutUpSwitchColors(),
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}

@Composable
private fun shutUpSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = ToolboxPalette.ActivePillBg,
    checkedTrackColor = ToolboxPalette.SwitchOrange,
    checkedBorderColor = ToolboxPalette.SwitchOrange,
    uncheckedThumbColor = ToolboxPalette.TextMuted,
    uncheckedTrackColor = ToolboxPalette.SwitchOff,
    uncheckedBorderColor = ToolboxPalette.Divider,
    disabledCheckedTrackColor = ToolboxPalette.SwitchOrange.copy(alpha = 0.4f),
    disabledUncheckedTrackColor = ToolboxPalette.SwitchOff.copy(alpha = 0.4f)
)

@Composable
private fun shutUpSliderColors() = SliderDefaults.colors(
    thumbColor = ToolboxPalette.ActivePillBg,
    activeTrackColor = ToolboxPalette.SwitchOrange,
    inactiveTrackColor = ToolboxPalette.SocketStripBg
)
