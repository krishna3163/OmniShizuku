package moe.shizuku.manager.wallpaper.ui

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.SolidColor
import moe.shizuku.manager.ui.compose.BouncyActionPill
import moe.shizuku.manager.ui.compose.BouncyAssistChip
import moe.shizuku.manager.ui.compose.BouncyFilledTonalIconButton
import moe.shizuku.manager.ui.compose.BouncyFilterChip
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.wallpaper.data.WallpaperApiRegistry
import moe.shizuku.manager.wallpaper.engine.WallpaperImageProcessor
import moe.shizuku.manager.wallpaper.model.ExperimentSupportStatus
import moe.shizuku.manager.wallpaper.model.WallpaperCompatibilityInfo
import moe.shizuku.manager.wallpaper.model.WallpaperItem
import moe.shizuku.manager.wallpaper.model.WallpaperLabConfig
import moe.shizuku.manager.wallpaper.model.WallpaperLabExperiment
import moe.shizuku.manager.wallpaper.model.WallpaperPalette
import moe.shizuku.manager.wallpaper.model.WallpaperSourceDescriptor
import moe.shizuku.manager.wallpaper.viewmodel.WallpaperViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WallpaperLabsScreen(
    viewModel: WallpaperViewModel,
    sampleWallpaper: WallpaperItem? = null,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val labConfig by viewModel.labConfig.collectAsStateWithLifecycle()
    val experiments by viewModel.labExperiments.collectAsStateWithLifecycle()
    val feedState by viewModel.feedState.collectAsStateWithLifecycle()
    val compat: WallpaperCompatibilityInfo = viewModel.compatibility
    val sources: List<WallpaperSourceDescriptor> = viewModel.sources

    val activeSample = sampleWallpaper ?: feedState.dailyWallpaper ?: feedState.items.firstOrNull()

    var selectedProbeSource by remember { mutableStateOf(sources.firstOrNull()?.key ?: "wallhaven") }
    var probeInProgress by remember { mutableStateOf(false) }
    var probeSummary by remember { mutableStateOf<String?>(null) }

    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var videoMuted by remember { mutableStateOf(true) }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedVideoUri = uri
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (onBack != null) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BouncyFilledTonalIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Wallpaper Labs",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Experimental wallpaper APIs, shaders, motion, and device compatibility",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 1. Maven Central wallpaper-apis inspection card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.Science, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "you-apps / wallpaper-apis",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${compat.wallpaperApisArtifact}:${compat.wallpaperApisVersion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            text = if (compat.wallpaperApisAvailable) "Available" else "Unavailable",
                            status = if (compat.wallpaperApisAvailable) ExperimentSupportStatus.SUPPORTED else ExperimentSupportStatus.UNSUPPORTED
                        )
                    }

                    Text(
                        "Maven Central: ${WallpaperApiRegistry.MAVEN_CENTRAL_URL}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text("Live Provider Capability Probe (${sources.size} APIs)", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        sources.forEach { src ->
                            BouncyFilterChip(
                                selected = selectedProbeSource == src.key,
                                onClick = { selectedProbeSource = src.key },
                                label = { Text(src.name) }
                            )
                        }
                    }

                    val activeDescriptor = sources.firstOrNull { it.key == selectedProbeSource }
                    activeDescriptor?.let { desc ->
                        Text(
                            "Base: ${desc.baseUrl} · Tags: ${if (desc.supportsTags) "Yes" else "No"} · " +
                                "Filters: ${desc.availableFilters.keys.joinToString().ifBlank { "None" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BouncyActionPill(
                            onClick = {
                                if (probeInProgress) return@BouncyActionPill
                                probeInProgress = true
                                probeSummary = null
                                scope.launch {
                                    val t0 = System.currentTimeMillis()
                                    val res = WallpaperApiRegistry.fetchWallpapers(
                                        sourceKey = selectedProbeSource,
                                        page = 1,
                                        communityName = activeDescriptor?.defaultCommunity
                                    )
                                    val dt = System.currentTimeMillis() - t0
                                    probeSummary = res.fold(
                                        onSuccess = { list ->
                                            "Fetched ${list.size} items from ${activeDescriptor?.name} in ${dt}ms"
                                        },
                                        onFailure = { err ->
                                            "Probe failed (${dt}ms): ${err.message ?: "Network error"}"
                                        }
                                    )
                                    probeInProgress = false
                                }
                            },
                            enabled = !probeInProgress
                        ) {
                            if (probeInProgress) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Test Live Fetch")
                        }
                    }

                    probeSummary?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 2. Device Compatibility Matrix
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Smartphone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Device Compatibility", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompatBadge("Android ${compat.androidVersion} (API ${compat.sdkInt})", true)
                        CompatBadge("WallpaperManager", compat.wallpaperSupported && compat.setWallpaperAllowed)
                        CompatBadge("Lock Screen", compat.lockScreenSupported)
                        CompatBadge("Dynamic Color", compat.dynamicColorSupported)
                        CompatBadge("RenderEffect", compat.renderEffectSupported)
                        CompatBadge("Live Wallpaper", compat.liveWallpaperSupported)
                        CompatBadge("Motion Sensor", compat.rotationSensorAvailable)
                    }
                }
            }
        }

        // 3. Interactive Experiment Workspaces
        item {
            Text(
                "Interactive Experiments",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        items(experiments, key = { it.id }) { exp ->
            ExperimentControlCard(
                experiment = exp,
                onToggle = { enabled -> viewModel.setExperimentEnabled(exp.id, enabled) }
            )
        }

        // Dynamic Palette Live Lab
        if (labConfig.dynamicPaletteEnabled) {
            item {
                DynamicPaletteExperimentCard(context = context, sample = activeSample)
            }
        }

        // Parallax Motion Live Lab
        if (labConfig.parallaxMotionEnabled && compat.rotationSensorAvailable) {
            item {
                ParallaxExperimentCard(
                    context = context,
                    sample = activeSample,
                    intensity = labConfig.parallaxIntensity,
                    onIntensityChange = { v -> viewModel.updateLabConfig { it.copy(parallaxIntensity = v) } }
                )
            }
        }

        // RenderEffect & Blur Live Lab
        if (labConfig.renderEffectBlurEnabled) {
            item {
                BlurExperimentCard(
                    sample = activeSample,
                    blurRadius = labConfig.blurPreviewRadius,
                    renderEffectSupported = compat.renderEffectSupported,
                    onRadiusChange = { r -> viewModel.updateLabConfig { it.copy(blurPreviewRadius = r) } }
                )
            }
        }

        // Live Video / GIF Wallpaper Lab
        if (labConfig.liveMediaPreviewEnabled) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.PlayCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Video & Live Wallpaper Lab", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            "Preview local MP4/GIF clips with battery-friendly muted looping, or open the system Live Wallpaper picker.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BouncyAssistChip(
                                onClick = {
                                    videoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                label = { Text("Pick Video") }
                            )
                            BouncyFilterChip(
                                selected = videoMuted,
                                onClick = { videoMuted = !videoMuted },
                                label = { Text(if (videoMuted) "Muted" else "Audio On") }
                            )
                            if (compat.liveWallpaperSupported) {
                                BouncyAssistChip(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
                                            )
                                        }
                                    },
                                    label = { Text("System Live Picker") }
                                )
                            }
                        }
                        selectedVideoUri?.let { uri ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.Black)
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        VideoView(ctx).apply {
                                            tag = uri
                                            setVideoURI(uri)
                                            setOnPreparedListener { mp ->
                                                mp.isLooping = true
                                                if (videoMuted) mp.setVolume(0f, 0f)
                                                start()
                                            }
                                        }
                                    },
                                    update = { vv ->
                                        if (vv.tag != uri) {
                                            vv.tag = uri
                                            vv.setVideoURI(uri)
                                        }
                                    },
                                    onRelease = { it.stopPlayback() },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Reset Experiments button
        item {
            BouncyActionPill(
                onClick = { viewModel.resetLabConfig() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.RestartAlt, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Reset Experiment Settings")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ExperimentControlCard(
    experiment: WallpaperLabExperiment,
    onToggle: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(experiment.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    StatusPill(text = experiment.status.label, status = experiment.status)
                }
                Switch(
                    checked = experiment.enabled,
                    onCheckedChange = onToggle,
                    enabled = experiment.status != ExperimentSupportStatus.UNSUPPORTED
                )
            }
            Text(
                text = experiment.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = experiment.availabilityReason,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DynamicPaletteExperimentCard(
    context: Context,
    sample: WallpaperItem?
) {
    var palette by remember { mutableStateOf<WallpaperPalette?>(null) }

    LaunchedEffect(sample?.id) {
        val wm = WallpaperManager.getInstance(context)
        val drawable = runCatching { wm.peekFastDrawable() ?: wm.peekDrawable() }.getOrNull()
        val bmp = if (drawable is BitmapDrawable && drawable.bitmap != null) {
            drawable.bitmap
        } else if (drawable != null) {
            Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also { b ->
                val c = Canvas(b)
                drawable.setBounds(0, 0, 64, 64)
                drawable.draw(c)
            }
        } else null
        if (bmp != null) {
            palette = WallpaperImageProcessor.extractPalette(bmp)
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.ColorLens, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Live System Wallpaper Palette", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            val pal = palette
            if (pal == null) {
                Text(
                    "Unable to read active system wallpaper drawable on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOfNotNull(
                        "Dominant" to pal.dominant,
                        pal.vibrant?.let { "Vibrant" to it },
                        pal.muted?.let { "Muted" to it },
                        pal.darkVibrant?.let { "Dark" to it }
                    ).forEach { (name, color) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(name, style = MaterialTheme.typography.labelSmall)
                            Text(
                                String.format("#%06X", 0xFFFFFF and color.toArgb()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParallaxExperimentCard(
    context: Context,
    sample: WallpaperItem?,
    intensity: Float,
    onIntensityChange: (Float) -> Unit
) {
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }

    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                tiltX = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
                tiltY = (event.values[1] / 9.81f).coerceIn(-1f, 1f)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            sm?.unregisterListener(listener)
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Sensor Parallax Depth Preview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = sample?.previewUrl,
                    contentDescription = "Parallax sample",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.15f
                            scaleY = 1.15f
                            translationX = tiltX * 42f * intensity
                            translationY = tiltY * 42f * intensity
                        }
                )
            }
            Text("Parallax Intensity: ${String.format("%.2f", intensity)}", style = MaterialTheme.typography.labelMedium)
            Slider(value = intensity, onValueChange = onIntensityChange, valueRange = 0f..1f)
        }
    }
}

@Composable
private fun BlurExperimentCard(
    sample: WallpaperItem?,
    blurRadius: Float,
    renderEffectSupported: Boolean,
    onRadiusChange: (Float) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.BlurOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    if (renderEffectSupported) "GPU RenderEffect Blur Lab" else "Stack Blur Fallback Lab",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurRadius > 0.5f) {
                    Modifier.graphicsLayer {
                        renderEffect = RenderEffect.createBlurEffect(
                            blurRadius,
                            blurRadius,
                            Shader.TileMode.CLAMP
                        ).asComposeRenderEffect()
                    }
                } else {
                    Modifier
                }
                AsyncImage(
                    model = sample?.previewUrl,
                    contentDescription = "Blur preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(blurMod)
                )
            }
            Text("Blur Radius: ${blurRadius.toInt()} px", style = MaterialTheme.typography.labelMedium)
            Slider(value = blurRadius, onValueChange = onRadiusChange, valueRange = 0f..25f)
        }
    }
}

@Composable
private fun StatusPill(text: String, status: ExperimentSupportStatus) {
    val bg = when (status) {
        ExperimentSupportStatus.SUPPORTED -> MaterialTheme.colorScheme.primaryContainer
        ExperimentSupportStatus.EXPERIMENTAL -> MaterialTheme.colorScheme.tertiaryContainer
        ExperimentSupportStatus.UNSUPPORTED -> MaterialTheme.colorScheme.errorContainer
    }
    val fg = when (status) {
        ExperimentSupportStatus.SUPPORTED -> MaterialTheme.colorScheme.onPrimaryContainer
        ExperimentSupportStatus.EXPERIMENTAL -> MaterialTheme.colorScheme.onTertiaryContainer
        ExperimentSupportStatus.UNSUPPORTED -> MaterialTheme.colorScheme.onErrorContainer
    }
    GlassPillSurface(
        shape = CircleShape,
        containerColor = bg.copy(alpha = 0.85f),
        borderBrush = SolidColor(fg.copy(alpha = 0.30f)),
        tonalElevation = 1.dp
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun CompatBadge(label: String, supported: Boolean) {
    val bg = if (supported) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer
    val fg = if (supported) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
    GlassPillSurface(
        shape = CircleShape,
        containerColor = bg.copy(alpha = 0.85f),
        borderBrush = SolidColor(fg.copy(alpha = 0.30f)),
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (supported) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = fg
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg
            )
        }
    }
}
