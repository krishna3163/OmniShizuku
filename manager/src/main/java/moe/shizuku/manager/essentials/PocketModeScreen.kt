package moe.shizuku.manager.essentials

import android.content.Context
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DoNotTouch
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.essentials.service.EssentialsAccessibilityService
import moe.shizuku.manager.essentials.service.EssentialsHealthBanner
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow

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
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Pocket mode",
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
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ToolboxPalette.BgCanvas)
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(2.dp))

            // Hero Socket Card matching newui.zip
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = ToolboxPalette.CardSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HexSocketBadge(
                        icon = Icons.Outlined.DoNotTouch,
                        size = 64.dp,
                        containerColor = if (isEnabled) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                        contentColor = ToolboxPalette.TextPrimary
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Accidental touch guard",
                            color = ToolboxPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Blocks taps while the phone is in a pocket, bag, or facedown",
                            color = ToolboxPalette.TextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ToolboxPalette.CardSurfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isEnabled) "On" else "Off",
                                color = ToolboxPalette.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Switch(
                                checked = isEnabled,
                                onCheckedChange = { checked ->
                                    isEnabled = checked
                                    PocketModeEngine.setEnabled(context, checked)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ToolboxPalette.TextPrimary,
                                    checkedTrackColor = ToolboxPalette.SwitchOrange,
                                    uncheckedThumbColor = ToolboxPalette.TextSecondary,
                                    uncheckedTrackColor = ToolboxPalette.SwitchOff
                                )
                            )
                        }
                    }
                }
            }

            EssentialsHealthBanner(requireAccessibility = true, requireOverlay = true)

            if (!hasProximitySensor) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ToolboxPalette.SwitchOrange.copy(alpha = 0.16f),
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
                            tint = ToolboxPalette.SwitchOrange
                        )
                        Column {
                            Text(
                                "No Proximity Sensor Detected",
                                color = ToolboxPalette.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                "This device lacks a hardware proximity sensor; Pocket Mode triggers will not fire automatically.",
                                color = ToolboxPalette.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Sensor Fusion Settings Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = ToolboxPalette.CardSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        "Sensor fusion & delay",
                        color = ToolboxPalette.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                "Ambient light sensor",
                                color = ToolboxPalette.TextPrimary,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            Text(
                                "Combines proximity with lux to cut false triggers in daylight",
                                color = ToolboxPalette.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Switch(
                            checked = useLight,
                            onCheckedChange = {
                                useLight = it
                                PocketModeEngine.setUseLight(context, it)
                            },
                            enabled = isEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ToolboxPalette.TextPrimary,
                                checkedTrackColor = ToolboxPalette.SwitchOrange,
                                uncheckedThumbColor = ToolboxPalette.TextSecondary,
                                uncheckedTrackColor = ToolboxPalette.SwitchOff
                            )
                        )
                    }

                    HorizontalDivider(color = ToolboxPalette.Divider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                "Only when locked",
                                color = ToolboxPalette.TextPrimary,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            Text(
                                "Skips pocket guard during active games or video calls",
                                color = ToolboxPalette.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Switch(
                            checked = lockOnly,
                            onCheckedChange = {
                                lockOnly = it
                                PocketModeEngine.setLockOnly(context, it)
                            },
                            enabled = isEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ToolboxPalette.TextPrimary,
                                checkedTrackColor = ToolboxPalette.SwitchOrange,
                                uncheckedThumbColor = ToolboxPalette.TextSecondary,
                                uncheckedTrackColor = ToolboxPalette.SwitchOff
                            )
                        )
                    }

                    HorizontalDivider(color = ToolboxPalette.Divider)

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Trigger delay",
                                color = ToolboxPalette.TextPrimary,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            Text(
                                "${triggerDelay.toInt()}s",
                                color = ToolboxPalette.ActivePillBg,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                        Slider(
                            value = triggerDelay,
                            onValueChange = {
                                triggerDelay = it
                                PocketModeEngine.setTriggerDelay(context, it)
                            },
                            valueRange = 0f..5f,
                            steps = 4,
                            enabled = isEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = ToolboxPalette.ActivePillBg,
                                activeTrackColor = ToolboxPalette.SwitchOrange,
                                inactiveTrackColor = ToolboxPalette.CardSurfaceElevated
                            )
                        )
                    }
                }
            }

            HowItWorksCard(
                text = "Pocket mode runs inside EssentialsAccessibilityService (with a fallback foreground service when accessibility isn't connected). When proximity indicates the screen is covered, a touch-blocking overlay prevents accidental taps."
            )

            ToolboxTipRow(
                text = "Hardware bypass: press any volume key to immediately dismiss the pocket blocking screen if it triggers manually."
            )

            Spacer(modifier = Modifier.height(bottomPadding + 24.dp))
        }
    }
}
