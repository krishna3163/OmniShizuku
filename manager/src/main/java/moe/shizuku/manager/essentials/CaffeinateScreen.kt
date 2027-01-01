package moe.shizuku.manager.essentials

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.tile.CaffeinateTileService

/** Settings surface for Essentials' Caffeinate controller and foreground service. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaffeinateScreen(bottomPadding: Dp, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("caffeinate_prefs", 0) }
    val active by CaffeinateController.isActive
    val starting by CaffeinateController.isStarting
    val secondsLeft by CaffeinateController.startingTimeLeft
    val selectedTimeout by CaffeinateController.selectedTimeout
    var abortOnScreenOff by remember { mutableStateOf(prefs.getBoolean("abort_screen_off", true)) }
    var skipCountdown by remember { mutableStateOf(prefs.getBoolean("skip_countdown", false)) }
    var timeoutMinutes by remember { mutableIntStateOf(prefs.getInt("default_timeout", 5)) }
    var customMinutesText by remember { mutableStateOf("") }
    var enabledPresets by remember { mutableStateOf(CaffeinateController.getEnabledPresets(context).toSet()) }
    val powerManager = remember { context.getSystemService(PowerManager::class.java) }
    var ignoringBattery by remember {
        mutableStateOf(powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true)
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        CaffeinateController.check(context)
    }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                ignoringBattery = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = ToolboxPalette.TextPrimary,
        checkedTrackColor = ToolboxPalette.SwitchOrange,
        uncheckedThumbColor = ToolboxPalette.TextSecondary,
        uncheckedTrackColor = ToolboxPalette.SwitchOff
    )

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Caffeinate",
                        color = ToolboxPalette.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
            )
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ToolboxPalette.BgCanvas)
                .padding(insets)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(2.dp))

            // Hero Socket Card matching newui.zip
            Surface(
                color = ToolboxPalette.CardSurface,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    HexSocketBadge(
                        icon = Icons.Outlined.Coffee,
                        size = 64.dp,
                        containerColor = if (active || starting) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                        contentColor = ToolboxPalette.TextPrimary
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (active) "Screen staying awake" else if (starting) "Starting in ${secondsLeft}s" else "Keep the screen awake",
                            color = ToolboxPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (active && selectedTimeout == -1) "No timeout (indefinite)"
                            else if (active) "$selectedTimeout minute timeout active"
                            else "Choose how long to hold the wake lock",
                            color = ToolboxPalette.TextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    val quickValues = listOf(5, 10, 30, 60, -1)
                    val quickLabels = quickValues.map { if (it == -1) "∞" else if (it == 60) "1h" else "${it}m" }
                    ToolboxSegmentedRow(
                        options = quickLabels,
                        selectedIndex = quickValues.indexOf(timeoutMinutes),
                        onSelect = { idx ->
                            val value = quickValues[idx]
                            timeoutMinutes = value
                            prefs.edit().putInt("default_timeout", value).apply()
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = customMinutesText,
                            onValueChange = { input ->
                                customMinutesText = input.filter { it.isDigit() }.take(4)
                            },
                            label = { Text("Custom minutes", color = ToolboxPalette.TextMuted) },
                            placeholder = { Text("e.g. 45", color = ToolboxPalette.TextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ToolboxPalette.CardSurfaceElevated,
                                unfocusedContainerColor = ToolboxPalette.CardSurfaceElevated,
                                focusedBorderColor = ToolboxPalette.ActivePillBg,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = ToolboxPalette.TextPrimary,
                                unfocusedTextColor = ToolboxPalette.TextPrimary,
                                cursorColor = ToolboxPalette.ActivePillBg
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ToolboxPalette.ActivePillBg,
                                contentColor = ToolboxPalette.ActivePillText,
                                disabledContainerColor = ToolboxPalette.CardSurfaceElevated,
                                disabledContentColor = ToolboxPalette.TextMuted
                            ),
                            onClick = {
                                val mins = customMinutesText.toIntOrNull()
                                if (mins != null && mins > 0) {
                                    timeoutMinutes = mins
                                    prefs.edit().putInt("default_timeout", mins).apply()
                                    CaffeinateController.startFor(context, mins)
                                } else {
                                    Toast.makeText(context, "Enter a valid number of minutes", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = (customMinutesText.toIntOrNull() ?: 0) > 0,
                        ) {
                            Text("Set")
                        }
                    }

                    if (active || starting) {
                        Button(
                            onClick = { CaffeinateController.cancelAll(context) },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ToolboxPalette.SwitchOrange,
                                contentColor = ToolboxPalette.TextPrimary,
                            ),
                        ) {
                            Text("Stop Caffeinate", fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Button(
                            onClick = { CaffeinateController.startFor(context, timeoutMinutes) },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ToolboxPalette.ActivePillBg,
                                contentColor = ToolboxPalette.ActivePillText,
                            ),
                        ) {
                            Text("Start Caffeinate", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Quick Tile cycle card
            Surface(
                color = ToolboxPalette.CardSurface,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Quick Tile cycle", color = ToolboxPalette.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(
                        "Choose the durations cycled by the tile. The last duration cycles back to Off.",
                        color = ToolboxPalette.TextSecondary,
                        fontSize = 12.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CaffeinateController.timeoutPresets.forEach { value ->
                            val selected = value in enabledPresets
                            Surface(
                                shape = CircleShape,
                                color = if (selected) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurfaceElevated,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        val updated = if (selected) enabledPresets - value else enabledPresets + value
                                        if (updated.isEmpty()) {
                                            Toast.makeText(context, "Keep at least one tile duration enabled", Toast.LENGTH_SHORT).show()
                                        } else {
                                            enabledPresets = updated
                                            CaffeinateController.setEnabledPresets(context, updated)
                                        }
                                    }
                            ) {
                                Text(
                                    text = if (value == -1) "∞" else if (value == 60) "1h" else "${value}m",
                                    color = if (selected) ToolboxPalette.ActivePillText else ToolboxPalette.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Behavior card
            Surface(
                color = ToolboxPalette.CardSurface,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Stop when screen turns off", color = ToolboxPalette.TextPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text("Automatically release the wake lock on screen off", color = ToolboxPalette.TextSecondary, fontSize = 12.sp)
                        }
                        Switch(
                            checked = abortOnScreenOff,
                            colors = switchColors,
                            onCheckedChange = {
                                abortOnScreenOff = it
                                prefs.edit().putBoolean("abort_screen_off", it).apply()
                                if (active) context.startService(Intent(context, CaffeinateWakeLockService::class.java).setAction("UPDATE_PREFS"))
                            }
                        )
                    }
                    HorizontalDivider(color = ToolboxPalette.Divider)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Skip start countdown", color = ToolboxPalette.TextPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text("Start the selected timeout immediately", color = ToolboxPalette.TextSecondary, fontSize = 12.sp)
                        }
                        Switch(
                            checked = skipCountdown,
                            colors = switchColors,
                            onCheckedChange = {
                                skipCountdown = it
                                prefs.edit().putBoolean("skip_countdown", it).apply()
                            }
                        )
                    }
                    HorizontalDivider(color = ToolboxPalette.Divider)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Ignore battery optimization", color = ToolboxPalette.TextPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text(
                                if (ignoringBattery) "Allowed to keep wake lock reliably in background"
                                else "Recommended so the system does not kill Caffeinate",
                                color = ToolboxPalette.TextSecondary,
                                fontSize = 12.sp,
                            )
                        }
                        Switch(
                            checked = ignoringBattery,
                            colors = switchColors,
                            onCheckedChange = {
                                val intent = if (it) {
                                    Intent(
                                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                        Uri.parse("package:${context.packageName}"),
                                    )
                                } else {
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                }
                                runCatching { context.startActivity(intent) }
                                    .onFailure {
                                        Toast.makeText(context, "Unable to open battery optimization settings", Toast.LENGTH_SHORT).show()
                                    }
                            },
                        )
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Surface(
                    color = ToolboxPalette.CardSurface,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HexSocketBadge(
                            icon = Icons.Outlined.Widgets,
                            size = 42.dp,
                            containerColor = ToolboxPalette.SocketHoleDark,
                            contentColor = ToolboxPalette.TextPrimary
                        )
                        Column(Modifier.weight(1f)) {
                            Text("Quick Settings Tile", color = ToolboxPalette.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Toggle Caffeinate directly from Quick Settings", color = ToolboxPalette.TextSecondary, fontSize = 12.sp)
                        }
                        FilledTonalButton(
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ToolboxPalette.ActivePillBg,
                                contentColor = ToolboxPalette.ActivePillText
                            ),
                            onClick = {
                                val sbm = context.getSystemService(StatusBarManager::class.java)
                                sbm?.requestAddTileService(
                                    ComponentName(context, CaffeinateTileService::class.java),
                                    "Caffeinate",
                                    android.graphics.drawable.Icon.createWithResource(context, android.R.drawable.ic_lock_idle_charging),
                                    context.mainExecutor,
                                ) { result ->
                                    if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) {
                                        Toast.makeText(context, "Caffeinate tile added", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        ) {
                            Text("Add Tile")
                        }
                    }
                }
            }

            HowItWorksCard(
                text = "Caffeinate runs a foreground wake-lock service to prevent your display from timing out while reading, cooking, or following instructions."
            )

            ToolboxTipRow(
                text = "Long-press or tap the Quick Settings tile to cycle straight through your enabled durations without opening the app."
            )

            Spacer(Modifier.height(bottomPadding + 24.dp))
        }
    }
}
