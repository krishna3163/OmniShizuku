package moe.shizuku.manager.essentials

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import moe.shizuku.manager.essentials.service.EssentialsAccessibilityService
import moe.shizuku.manager.essentials.service.EssentialsHealthBanner

/**
 * Smart Pixels settings helper delegating overlay rendering to
 * [EssentialsAccessibilityService] / [SmartPixelsController].
 */
object SmartPixelsEngine {
    private const val PREFS_NAME = "essentials_smart_pixels"
    private const val KEY_ENABLED = "smart_pixels_enabled"
    private const val KEY_INTENSITY = "smart_pixels_intensity"
    private const val KEY_DISABLE_ON_CAST = "disable_on_cast"

    private fun getPrefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_ENABLED, false)

    fun getIntensity(context: Context): Float =
        getPrefs(context).getFloat(KEY_INTENSITY, 50f)

    fun isDisableOnCast(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_DISABLE_ON_CAST, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_ENABLED, enabled).commit()
        EssentialsAccessibilityService.requestRefresh(context)
    }

    fun setIntensity(context: Context, intensity: Float) {
        getPrefs(context).edit().putFloat(KEY_INTENSITY, intensity).commit()
        EssentialsAccessibilityService.requestRefresh(context)
    }

    fun setDisableOnCast(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_DISABLE_ON_CAST, enabled).commit()
        EssentialsAccessibilityService.requestRefresh(context)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartPixelsScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var isEnabled by remember { mutableStateOf(SmartPixelsEngine.isEnabled(context)) }
    var intensity by remember { mutableFloatStateOf(SmartPixelsEngine.getIntensity(context)) }
    var disableOnCast by remember { mutableStateOf(SmartPixelsEngine.isDisableOnCast(context)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Smart Pixels (AMOLED Saver)", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Display Subpixel Mesh Saver", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

            // Master Switch Card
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
                            "Enable Smart Pixels",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = if (isEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Disables subpixel grid to save 15-44% display power on OLED panels",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isEnabled) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = { checked ->
                            isEnabled = checked
                            SmartPixelsEngine.setEnabled(context, checked)
                        }
                    )
                }
            }

            // Power Saving Mesh Intensity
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Subpixel Mesh Intensity", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "${intensity.toInt()}% (${when {
                                intensity >= 75f -> "Extreme (75%)"
                                intensity >= 50f -> "Balanced (50%)"
                                else -> "Light (25%)"
                            }})",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Slider(
                        value = intensity,
                        onValueChange = {
                            intensity = it
                            if (isEnabled) {
                                SmartPixelsEngine.setIntensity(context, it)
                            }
                        },
                        valueRange = 25f..75f,
                        steps = 1
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("25% (Light)", style = MaterialTheme.typography.labelSmall)
                        Text("50% (Recommended)", style = MaterialTheme.typography.labelSmall)
                        Text("75% (Maximum)", style = MaterialTheme.typography.labelSmall)
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pause during screen capture & casting", fontWeight = FontWeight.SemiBold)
                            Text("Auto-hides OLED pixel grid while recording, casting, or using an external display", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = disableOnCast,
                            onCheckedChange = {
                                disableOnCast = it
                                SmartPixelsEngine.setDisableOnCast(context, it)
                            }
                        )
                    }
                }
            }

            // Burn-in protection Info
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Anti Burn-In Pixel Shifter", fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "The subpixel mesh automatically shifts offset position every 30 minutes. This prevents uneven subpixel wear and eliminates any chance of AMOLED burn-in over long usage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(bottomPadding + 24.dp))
        }
    }
}
