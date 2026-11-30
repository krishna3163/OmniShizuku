package moe.shizuku.manager.essentials

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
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

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Column {
                    Text("Caffeinate", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Keep the screen awake", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                }
            },
            windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        )
    }) { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets).padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (active || starting) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                ),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(
                            Icons.Outlined.Coffee,
                            contentDescription = null,
                            tint = if (active || starting) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (active) "Caffeinate is active" else if (starting) "Starting in ${secondsLeft}s" else "Caffeinate is off",
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                if (active && selectedTimeout == -1) "No timeout (indefinite)"
                                else if (active) "$selectedTimeout minute timeout"
                                else "Choose how long to keep the display awake",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) MaterialTheme.colorScheme.primary
                            else if (starting) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = if (active) "ACTIVE" else if (starting) "${secondsLeft}s" else "OFF",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (active) MaterialTheme.colorScheme.onPrimary
                                else if (starting) MaterialTheme.colorScheme.onTertiary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 30, 60, -1).forEach { value ->
                            FilterChip(
                                selected = timeoutMinutes == value,
                                onClick = {
                                    timeoutMinutes = value
                                    prefs.edit().putInt("default_timeout", value).apply()
                                },
                                label = { Text(if (value == -1) "∞" else if (value == 60) "1h" else "${value}m") },
                            )
                        }
                    }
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
                            label = { Text("Custom minutes") },
                            placeholder = { Text("e.g. 45") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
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
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                        ) {
                            Text("Stop Caffeinate")
                        }
                    } else {
                        Button(
                            onClick = { CaffeinateController.startFor(context, timeoutMinutes) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Start Caffeinate")
                        }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Quick Tile cycle", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Choose the durations cycled by the tile. The last duration cycles back to Off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CaffeinateController.timeoutPresets.forEach { value ->
                            FilterChip(
                                selected = value in enabledPresets,
                                onClick = {
                                    val updated = if (value in enabledPresets) {
                                        enabledPresets - value
                                    } else {
                                        enabledPresets + value
                                    }
                                    if (updated.isEmpty()) {
                                        Toast.makeText(context, "Keep at least one tile duration enabled", Toast.LENGTH_SHORT).show()
                                    } else {
                                        enabledPresets = updated
                                        CaffeinateController.setEnabledPresets(context, updated)
                                    }
                                },
                                label = { Text(if (value == -1) "∞" else if (value == 60) "1h" else "${value}m") },
                            )
                        }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Stop when the screen turns off", fontWeight = FontWeight.SemiBold)
                            Text("Automatically release the wake lock on screen off", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = abortOnScreenOff, onCheckedChange = {
                            abortOnScreenOff = it
                            prefs.edit().putBoolean("abort_screen_off", it).apply()
                            if (active) context.startService(Intent(context, CaffeinateWakeLockService::class.java).setAction("UPDATE_PREFS"))
                        })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Skip start countdown", fontWeight = FontWeight.SemiBold)
                            Text("Start the selected timeout immediately", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = skipCountdown, onCheckedChange = {
                            skipCountdown = it
                            prefs.edit().putBoolean("skip_countdown", it).apply()
                        })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Ignore battery optimization", fontWeight = FontWeight.SemiBold)
                            Text(
                                if (ignoringBattery) "Allowed to keep wake lock reliably in background"
                                else "Recommended so the system does not kill Caffeinate",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = ignoringBattery,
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
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.Widgets, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text("Quick Settings Tile", fontWeight = FontWeight.SemiBold)
                            Text("Toggle Caffeinate directly from your Quick Settings panel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(onClick = {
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
                        }) {
                            Text("Add Tile")
                        }
                    }
                }
            }
            Spacer(Modifier.height(bottomPadding + 24.dp))
        }
    }
}
