package moe.shizuku.manager.essentials

import android.content.Context
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

import moe.shizuku.manager.essentials.service.EssentialsAccessibilityService
import moe.shizuku.manager.essentials.service.EssentialsHealthBanner

/**
 * Pocket Mode Guard settings controller (backed by [PocketModeController] inside
 * [EssentialsAccessibilityService] and fallback [PocketModeService]).
 */
object PocketModeEngine {
    private const val PREFS_NAME = "essentials_pocket_mode"
    private const val KEY_ENABLED = "pocket_mode_enabled"
    private const val KEY_USE_LIGHT = "pocket_mode_use_light_sensor"
    private const val KEY_TRIGGER_DELAY = "pocket_mode_trigger_delay"
    private const val KEY_LOCK_ONLY = "pocket_mode_lock_only"

    private fun getPrefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_ENABLED, false)

    fun isUseLight(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_USE_LIGHT, true)

    fun getTriggerDelay(context: Context): Float =
        getPrefs(context).getFloat(KEY_TRIGGER_DELAY, 1f)

    fun isLockOnly(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_LOCK_ONLY, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        syncHost(context, enabled)
    }

    fun setUseLight(context: Context, useLight: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_USE_LIGHT, useLight).apply()
        syncHost(context, isEnabled(context))
    }

    fun setTriggerDelay(context: Context, delaySeconds: Float) {
        getPrefs(context).edit().putFloat(KEY_TRIGGER_DELAY, delaySeconds).apply()
        syncHost(context, isEnabled(context))
    }

    fun setLockOnly(context: Context, lockOnly: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_LOCK_ONLY, lockOnly).apply()
        syncHost(context, isEnabled(context))
    }

    private fun syncHost(context: Context, enabled: Boolean) {
        EssentialsAccessibilityService.requestRefresh(context)
        if (!EssentialsAccessibilityService.isConnected()) {
            if (enabled) PocketModeService.start(context) else PocketModeService.stop(context)
        } else {
            PocketModeService.stop(context)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketModeScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var isEnabled by remember { mutableStateOf(PocketModeEngine.isEnabled(context)) }
    var useLight by remember { mutableStateOf(PocketModeEngine.isUseLight(context)) }
    var triggerDelay by remember { mutableFloatStateOf(PocketModeEngine.getTriggerDelay(context)) }
    var lockOnly by remember { mutableStateOf(PocketModeEngine.isLockOnly(context)) }
    val hasProximitySensor = remember(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Pocket Mode Guard", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Accidental Touch & Proximity Defense", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            EssentialsHealthBanner(requireAccessibility = true, requireOverlay = true)

            if (!hasProximitySensor) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Column {
                            Text(
                                "No Proximity Sensor Detected",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                "This device lacks a hardware proximity sensor; Pocket Mode triggers will not fire automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Master Toggle Card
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
                            "Enable Pocket Mode",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = if (isEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Locks touchscreen inputs while the device is in a pocket, bag, or facedown",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isEnabled) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = { checked ->
                            isEnabled = checked
                            PocketModeEngine.setEnabled(context, checked)
                        }
                    )
                }
            }

            // Sensor Fusion Settings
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
                    Text("Sensor Fusion & Delay", fontWeight = FontWeight.Bold, fontSize = 16.sp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Use Ambient Light Sensor", fontWeight = FontWeight.SemiBold)
                            Text("Combines proximity distance with ambient lux to eliminate false triggers in daylight", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = useLight,
                            onCheckedChange = {
                                useLight = it
                                PocketModeEngine.setUseLight(context, it)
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
                            Text("Trigger Only When Locked", fontWeight = FontWeight.SemiBold)
                            Text("Only activates pocket guard when the device is locked, bypassing active gaming or video calls", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = lockOnly,
                            onCheckedChange = {
                                lockOnly = it
                                PocketModeEngine.setLockOnly(context, it)
                            },
                            enabled = isEnabled
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Trigger Delay", fontWeight = FontWeight.SemiBold)
                            Text("${triggerDelay.toInt()}s", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = triggerDelay,
                            onValueChange = {
                                triggerDelay = it
                                PocketModeEngine.setTriggerDelay(context, it)
                            },
                            valueRange = 0f..5f,
                            steps = 4,
                            enabled = isEnabled
                        )
                    }
                }
            }

            // Dismiss instructions
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        "Hardware Bypass: Press any volume key to instantly dismiss the pocket blocking screen if triggered manually.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(bottomPadding + 24.dp))
        }
    }
}
