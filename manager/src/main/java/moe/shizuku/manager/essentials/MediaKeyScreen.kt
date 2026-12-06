package moe.shizuku.manager.essentials

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.runShellCommand

import moe.shizuku.manager.essentials.service.ButtonRemapController
import moe.shizuku.manager.essentials.service.EssentialsHealthBanner

/**
 * Volume Key Track Skipper & Button Remap settings facade backed by
 * [ButtonRemapController] inside [EssentialsAccessibilityService].
 */
object VolumeSkipperEngine {
    private fun getPrefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(ButtonRemapController.PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(ButtonRemapController.KEY_ENABLED, false)

    fun getDuration(context: Context): Int =
        getPrefs(context).getInt(ButtonRemapController.KEY_DURATION, 500)

    fun isHapticEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(ButtonRemapController.KEY_HAPTIC, true)

    fun isScreenOffOnly(context: Context): Boolean =
        getPrefs(context).getBoolean(ButtonRemapController.KEY_SCREEN_OFF_ONLY, false)

    fun isPauseOnVolumeDialog(context: Context): Boolean =
        getPrefs(context).getBoolean(ButtonRemapController.KEY_PAUSE_DIALOG, true)

    fun getUpAction(context: Context): String =
        getPrefs(context).getString(ButtonRemapController.KEY_ACTION_UP, ButtonRemapController.ButtonAction.NEXT_TRACK.name)
            ?: ButtonRemapController.ButtonAction.NEXT_TRACK.name

    fun getDownAction(context: Context): String =
        getPrefs(context).getString(ButtonRemapController.KEY_ACTION_DOWN, ButtonRemapController.ButtonAction.PREV_TRACK.name)
            ?: ButtonRemapController.ButtonAction.PREV_TRACK.name

    fun setEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(ButtonRemapController.KEY_ENABLED, enabled).commit()
    }

    fun setDuration(context: Context, durationMs: Int) {
        getPrefs(context).edit().putInt(ButtonRemapController.KEY_DURATION, durationMs).commit()
    }

    fun setHapticEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(ButtonRemapController.KEY_HAPTIC, enabled).commit()
    }

    fun setScreenOffOnly(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(ButtonRemapController.KEY_SCREEN_OFF_ONLY, enabled).commit()
    }

    fun setPauseOnVolumeDialog(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(ButtonRemapController.KEY_PAUSE_DIALOG, enabled).commit()
    }

    fun setUpAction(context: Context, action: String) {
        getPrefs(context).edit().putString(ButtonRemapController.KEY_ACTION_UP, action).commit()
    }

    fun setDownAction(context: Context, action: String) {
        getPrefs(context).edit().putString(ButtonRemapController.KEY_ACTION_DOWN, action).commit()
    }

    fun performHaptic(context: Context) {
        if (!isHapticEnabled(context)) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                @Suppress("DEPRECATION")
                v?.vibrate(50)
            }
        } catch (e: Exception) {
            android.util.Log.d("MediaKeyScreen", "Haptic feedback unavailable", e)
        }
    }

    suspend fun skipNext(context: Context) {
        performHaptic(context)
        withContext(Dispatchers.IO) {
            runShellCommand("input keyevent 87") // KEYCODE_MEDIA_NEXT
        }
    }

    suspend fun skipPrevious(context: Context) {
        performHaptic(context)
        withContext(Dispatchers.IO) {
            runShellCommand("input keyevent 88") // KEYCODE_MEDIA_PREVIOUS
        }
    }

    suspend fun togglePlayPause(context: Context) {
        performHaptic(context)
        withContext(Dispatchers.IO) {
            runShellCommand("input keyevent 85") // KEYCODE_MEDIA_PLAY_PAUSE
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaKeyScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isEnabled by remember { mutableStateOf(VolumeSkipperEngine.isEnabled(context)) }
    var duration by remember { mutableIntStateOf(VolumeSkipperEngine.getDuration(context)) }
    var haptic by remember { mutableStateOf(VolumeSkipperEngine.isHapticEnabled(context)) }
    var screenOffOnly by remember { mutableStateOf(VolumeSkipperEngine.isScreenOffOnly(context)) }
    var pauseVolumeDialog by remember { mutableStateOf(VolumeSkipperEngine.isPauseOnVolumeDialog(context)) }
    var upAction by remember { mutableStateOf(VolumeSkipperEngine.getUpAction(context)) }
    var downAction by remember { mutableStateOf(VolumeSkipperEngine.getDownAction(context)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Volume Key Track Skipper", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Hardware Key Actions & Remap", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                }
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
            EssentialsHealthBanner(requireAccessibility = true)

            // Master Switch
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Enable Volume Track Skipper",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = if (isEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Long-press Volume Up to skip forward, and Volume Down to skip backward when screen is off",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isEnabled) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = { checked ->
                            isEnabled = checked
                            VolumeSkipperEngine.setEnabled(context, checked)
                        }
                    )
                }
            }

            // Duration and Haptics
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Hold Threshold & Feedback", fontWeight = FontWeight.Bold, fontSize = 16.sp)

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Long-Press Hold Duration", fontWeight = FontWeight.SemiBold)
                            Text("${duration}ms", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = duration.toFloat(),
                            onValueChange = {
                                duration = it.toInt()
                                VolumeSkipperEngine.setDuration(context, it.toInt())
                            },
                            valueRange = 300f..1000f,
                            steps = 6,
                            enabled = isEnabled
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Haptic Click Feedback", fontWeight = FontWeight.SemiBold)
                            Text("Vibrate subtly when track change is successfully triggered", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = haptic,
                            onCheckedChange = {
                                haptic = it
                                VolumeSkipperEngine.setHapticEnabled(context, it)
                            },
                            enabled = isEnabled
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pause while volume slider open", fontWeight = FontWeight.SemiBold)
                            Text("Avoids intercepting holds while adjusting volume UI", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = pauseVolumeDialog,
                            onCheckedChange = {
                                pauseVolumeDialog = it
                                VolumeSkipperEngine.setPauseOnVolumeDialog(context, it)
                            },
                            enabled = isEnabled
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Only when screen is off", fontWeight = FontWeight.SemiBold)
                            Text("Keeps volume buttons standard while screen is awake (#107)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = screenOffOnly,
                            onCheckedChange = {
                                screenOffOnly = it
                                VolumeSkipperEngine.setScreenOffOnly(context, it)
                            },
                            enabled = isEnabled
                        )
                    }
                }
            }

            // Button Action Mapping
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Volume Long-Press Actions", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    val choices = listOf(
                        ButtonRemapController.ButtonAction.NEXT_TRACK to "Next Track",
                        ButtonRemapController.ButtonAction.PREV_TRACK to "Prev Track",
                        ButtonRemapController.ButtonAction.PLAY_PAUSE to "Play/Pause",
                        ButtonRemapController.ButtonAction.TOGGLE_FLASHLIGHT to "Flashlight",
                        ButtonRemapController.ButtonAction.MUTE_MEDIA to "Mute Media",
                        ButtonRemapController.ButtonAction.TOGGLE_RINGER to "Ring Mode",
                    )
                    Text("Volume Up Hold", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        choices.take(4).forEach { (act, label) ->
                            FilterChip(
                                selected = upAction == act.name,
                                onClick = {
                                    upAction = act.name
                                    VolumeSkipperEngine.setUpAction(context, act.name)
                                },
                                label = { Text(label, fontSize = 11.sp) },
                                enabled = isEnabled,
                            )
                        }
                    }
                    Text("Volume Down Hold", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        choices.take(4).forEach { (act, label) ->
                            FilterChip(
                                selected = downAction == act.name,
                                onClick = {
                                    downAction = act.name
                                    VolumeSkipperEngine.setDownAction(context, act.name)
                                },
                                label = { Text(label, fontSize = 11.sp) },
                                enabled = isEnabled,
                            )
                        }
                    }
                }
            }

            // Manual Test Controls
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Test Shell Media Controls", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "Test Shizuku media key injection on your active music player (Spotify, YouTube Music, Apple Music):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { coroutineScope.launch { VolumeSkipperEngine.skipPrevious(context) } },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.SkipPrevious, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Prev")
                        }
                        Button(
                            onClick = { coroutineScope.launch { VolumeSkipperEngine.togglePlayPause(context) } },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play/Pause")
                        }
                        OutlinedButton(
                            onClick = { coroutineScope.launch { VolumeSkipperEngine.skipNext(context) } },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.SkipNext, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Next")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(bottomPadding + 24.dp))
        }
    }
}
