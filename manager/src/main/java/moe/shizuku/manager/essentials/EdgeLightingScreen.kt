package moe.shizuku.manager.essentials

import android.Manifest
import android.animation.ValueAnimator
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import moe.shizuku.manager.essentials.service.EssentialsAccessibilityService
import moe.shizuku.manager.essentials.service.EssentialsHealthBanner

private data class LightingApp(val packageName: String, val label: String)

/**
 * Notification Edge Lighting settings facade backed by
 * [EdgeLightingOverlayController] + [EssentialsNotificationListener].
 */
object EdgeLightingEngine {
    private const val PREFS_NAME = "essentials_edge_lighting"
    private const val KEY_ENABLED = "lighting_enabled"
    private const val KEY_STYLE = "lighting_style"
    private const val KEY_THICKNESS = "lighting_thickness"
    private const val KEY_COLOR = "lighting_color"
    private const val KEY_ONLY_SCREEN_OFF = "lighting_only_screen_off"
    private const val KEY_SKIP_SILENT = "lighting_skip_silent"
    private const val KEY_SKIP_ONGOING = "lighting_skip_ongoing"
    private const val KEY_APP_FILTER_ENABLED = "lighting_app_filter_enabled"
    private const val KEY_SELECTED_APPS = "lighting_selected_apps"
    private const val KEY_FLASHLIGHT_PULSE_ENABLED = "flashlight_pulse_enabled"

    private fun getPrefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_ENABLED, false)

    fun getStyle(context: Context): String =
        getPrefs(context).getString(KEY_STYLE, "Pulse") ?: "Pulse"

    fun getThickness(context: Context): Float =
        getPrefs(context).getFloat(KEY_THICKNESS, 6f)

    fun getColor(context: Context): Long =
        getPrefs(context).getLong(KEY_COLOR, 0xFF00E5FF)

    fun isOnlyScreenOff(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_ONLY_SCREEN_OFF, false)

    fun isSkipSilent(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_SKIP_SILENT, true)

    fun isSkipOngoing(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_SKIP_ONGOING, true)

    fun isAppFilterEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_APP_FILTER_ENABLED, false)

    fun getSelectedApps(context: Context): Set<String> =
        getPrefs(context).getStringSet(KEY_SELECTED_APPS, emptySet())?.toSet().orEmpty()

    fun isAppAllowed(context: Context, packageName: String): Boolean =
        !isAppFilterEnabled(context) || packageName in getSelectedApps(context)

    fun isFlashlightPulseEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_FLASHLIGHT_PULSE_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_ENABLED, enabled).commit()
    }

    fun setStyle(context: Context, style: String) {
        getPrefs(context).edit().putString(KEY_STYLE, style).commit()
    }

    fun setThickness(context: Context, thickness: Float) {
        getPrefs(context).edit().putFloat(KEY_THICKNESS, thickness).commit()
    }

    fun setColor(context: Context, color: Long) {
        getPrefs(context).edit().putLong(KEY_COLOR, color).commit()
    }

    fun setOnlyScreenOff(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_ONLY_SCREEN_OFF, enabled).commit()
    }

    fun setSkipSilent(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_SKIP_SILENT, enabled).commit()
    }

    fun setSkipOngoing(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_SKIP_ONGOING, enabled).commit()
    }

    fun setAppFilterEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_APP_FILTER_ENABLED, enabled).commit()
    }

    fun setSelectedApps(context: Context, packages: Set<String>) {
        getPrefs(context).edit().putStringSet(KEY_SELECTED_APPS, packages.toSet()).commit()
    }

    fun setFlashlightPulseEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_FLASHLIGHT_PULSE_ENABLED, enabled).commit()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EdgeLightingScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isEnabled by remember { mutableStateOf(EdgeLightingEngine.isEnabled(context)) }
    var selectedStyle by remember { mutableStateOf(EdgeLightingEngine.getStyle(context)) }
    var thickness by remember { mutableFloatStateOf(EdgeLightingEngine.getThickness(context)) }
    var selectedColor by remember { mutableLongStateOf(EdgeLightingEngine.getColor(context)) }
    var onlyScreenOff by remember { mutableStateOf(EdgeLightingEngine.isOnlyScreenOff(context)) }
    var skipSilent by remember { mutableStateOf(EdgeLightingEngine.isSkipSilent(context)) }
    var skipOngoing by remember { mutableStateOf(EdgeLightingEngine.isSkipOngoing(context)) }
    var isPreviewing by remember { mutableStateOf(false) }
    var appFilterEnabled by remember { mutableStateOf(EdgeLightingEngine.isAppFilterEnabled(context)) }
    var selectedApps by remember { mutableStateOf(EdgeLightingEngine.getSelectedApps(context)) }
    var installedApps by remember { mutableStateOf<List<LightingApp>>(emptyList()) }
    var showAppPicker by remember { mutableStateOf(false) }
    var flashlightPulseEnabled by remember { mutableStateOf(EdgeLightingEngine.isFlashlightPulseEnabled(context)) }
    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val flashlightAvailable = remember {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted && flashlightAvailable) {
            flashlightPulseEnabled = true
            EdgeLightingEngine.setFlashlightPulseEnabled(context, true)
        }
    }

    val styles = listOf("Pulse", "Neon Glow", "Sweep", "Indicator", "Ripple")
    val presetColors = listOf(
        0xFF00E5FF, // Cyan
        0xFFFF3D00, // Sunset Orange
        0xFF76FF03, // Neon Lime
        0xFFE040FB, // Electric Magenta
        0xFFFFD600, // Cyber Yellow
        0xFF2979FF  // Deep Sky Blue
    )

    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) {
            context.packageManager.getInstalledApplications(0)
                .asSequence()
                .filter { it.packageName != context.packageName }
                .map { info ->
                    LightingApp(
                        packageName = info.packageName,
                        label = runCatching { context.packageManager.getApplicationLabel(info).toString() }
                            .getOrDefault(info.packageName)
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
                .toList()
        }
    }


    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Notification Edge Lighting", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text("Neon Display Glow Alerts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                EssentialsHealthBanner(
                    requireAccessibility = true,
                    requireNotificationListener = true,
                )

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
                                "Enable Edge Lighting",
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = if (isEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Illuminates screen borders with high-vibrancy neon animation on incoming notifications",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isEnabled) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                            )
                        }
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { checked ->
                                isEnabled = checked
                                EdgeLightingEngine.setEnabled(context, checked)
                            }
                        )
                    }
                }

                // Animation Style Picker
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
                        Text("Lighting Animation Style", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            styles.forEach { style ->
                                val selected = selectedStyle == style
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        selectedStyle = style
                                        EdgeLightingEngine.setStyle(context, style)
                                    },
                                    label = { Text(style) },
                                    enabled = isEnabled
                                )
                            }
                        }
                    }
                }

                // Color Selection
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
                        Text("Neon Color Theme", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            presetColors.forEach { col ->
                                val isChosen = selectedColor == col
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Color(col))
                                        .border(
                                            width = if (isChosen) 3.dp else 1.dp,
                                            color = if (isChosen) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            selectedColor = col
                                            EdgeLightingEngine.setColor(context, col)
                                        }
                                )
                            }
                        }
                    }
                }

                // Stroke Thickness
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
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Border Glow Thickness", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("${thickness.toInt()} dp", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = thickness,
                            onValueChange = {
                                thickness = it
                                EdgeLightingEngine.setThickness(context, it)
                            },
                            valueRange = 2f..14f,
                            steps = 5,
                            enabled = isEnabled
                        )
                    }
                }

                // Smart Notification Filters (#1899 / #28 / #55)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Triggers & Filters", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Only when screen is off", fontWeight = FontWeight.SemiBold)
                                Text("Uses wake-on-notification grace window so border glow still fires cleanly", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = onlyScreenOff,
                                onCheckedChange = {
                                    onlyScreenOff = it
                                    EdgeLightingEngine.setOnlyScreenOff(context, it)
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
                            Text("Skip silent notifications", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Switch(
                                checked = skipSilent,
                                onCheckedChange = {
                                    skipSilent = it
                                    EdgeLightingEngine.setSkipSilent(context, it)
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
                            Text("Skip persistent & media alerts", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Switch(
                                checked = skipOngoing,
                                onCheckedChange = {
                                    skipOngoing = it
                                    EdgeLightingEngine.setSkipOngoing(context, it)
                                },
                                enabled = isEnabled
                            )
                        }
                    }
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("App filters", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Only selected apps", fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (appFilterEnabled) "${selectedApps.size} apps selected" else "Allow notifications from any app",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = appFilterEnabled,
                                onCheckedChange = {
                                    appFilterEnabled = it
                                    EdgeLightingEngine.setAppFilterEnabled(context, it)
                                },
                                enabled = isEnabled || flashlightPulseEnabled
                            )
                        }
                        OutlinedButton(
                            onClick = { showAppPicker = true },
                            enabled = isEnabled || flashlightPulseEnabled,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Apps, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Choose apps (${selectedApps.size} selected)")
                        }
                    }
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Flashlight pulse", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(
                                    "Briefly pulse the camera flash for notifications from the same app selection.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = flashlightPulseEnabled,
                                onCheckedChange = { enabled ->
                                    if (!enabled) {
                                        flashlightPulseEnabled = false
                                        EdgeLightingEngine.setFlashlightPulseEnabled(context, false)
                                    } else if (hasCameraPermission) {
                                        flashlightPulseEnabled = true
                                        EdgeLightingEngine.setFlashlightPulseEnabled(context, true)
                                    } else if (flashlightAvailable) {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                enabled = flashlightAvailable
                            )
                        }
                        if (!flashlightAvailable) {
                            Text(
                                "This device does not report a camera flash.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else if (!hasCameraPermission) {
                            Text(
                                "Camera permission is used only to control the flash. Existing flashlight use is left untouched.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                Text("Grant camera permission")
                            }
                        }
                    }
                }

                // Test Live Preview Button
                Button(
                    onClick = {
                        EssentialsAccessibilityService.triggerEdgePreview()
                        coroutineScope.launch {
                            isPreviewing = true
                            delay(3500)
                            isPreviewing = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    enabled = isEnabled
                ) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isPreviewing) "Lighting Active..." else "Test Live Edge Glow")
                }

                Spacer(modifier = Modifier.height(bottomPadding + 24.dp))
            }
        }

        // Live edge glowing border overlay only composed and animated when previewing
        if (isPreviewing) {
            EdgeGlowPreviewOverlay(
                selectedColor = selectedColor,
                thickness = thickness
            )
        }
    }

    if (showAppPicker) {
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text("Choose notification apps") },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp)
                ) {
                    itemsIndexed(installedApps, key = { index, app -> "${app.packageName}#$index" }) { _, app ->
                        val selected = app.packageName in selectedApps
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedApps = if (selected) selectedApps - app.packageName
                                    else selectedApps + app.packageName
                                    EdgeLightingEngine.setSelectedApps(context, selectedApps)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = selected,
                                onCheckedChange = {
                                    selectedApps = if (it) selectedApps + app.packageName
                                    else selectedApps - app.packageName
                                    EdgeLightingEngine.setSelectedApps(context, selectedApps)
                                }
                            )
                            Column {
                                Text(app.label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppPicker = false }) { Text("Done") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        selectedApps = emptySet()
                        EdgeLightingEngine.setSelectedApps(context, emptySet())
                    }
                ) { Text("Clear") }
            }
        )
    }
}

@Composable
private fun EdgeGlowPreviewOverlay(
    selectedColor: Long,
    thickness: Float
) {
    val animatorsEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
    val pulseAlpha = if (animatorsEnabled) {
        val infiniteTransition = rememberInfiniteTransition(label = "edge_glow")
        infiniteTransition.animateFloat(
            initialValue = 0.2f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(800, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "alpha"
        )
    } else {
        null
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val strokePx = thickness.dp.toPx()
        val halfStroke = strokePx / 2f
        val alpha = pulseAlpha?.value ?: 0.85f
        val glowColor = Color(selectedColor).copy(alpha = alpha)

        drawRoundRect(
            color = glowColor,
            topLeft = Offset(halfStroke, halfStroke),
            size = Size(size.width - strokePx, size.height - strokePx),
            cornerRadius = CornerRadius(28.dp.toPx(), 28.dp.toPx()),
            style = Stroke(width = strokePx)
        )
    }
}
