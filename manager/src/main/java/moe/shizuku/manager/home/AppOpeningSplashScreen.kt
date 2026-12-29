package moe.shizuku.manager.home

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class StartupAnimationPreset(
    val id: Int,
    val title: String,
    val badge: String,
    val subtitle: String
) {
    OFF(0, "Off", "Instant", "Skip startup splash animation"),
    MORPH_GLOW_1(1, "Morph Glow 1", "Best Pick", "Dual cyan ribbons morph into hexagon + play flare and HD mascot"),
    COLOR(2, "Color", "Vibrant Brand", "Royal-blue ribbon sweep with snappy overshoot spring entrance"),
    MONOCHROME(3, "Monochrome", "Editorial", "Minimal high-contrast aperture reveal with grayscale HD icon"),
    GLOW(4, "Glow", "Neon Aura", "Deep cyber-blue orbital halo with breathing cyan ring"),
    MORPH_COLOR(5, "Morph Color", "Shape Morph", "Triangle + vertical bar morph smoothly into colored squircle"),
    MORPH_MONOCHROME(6, "Morph Monochrome", "Vector Morph", "Rotating geometric diamond & circle snap into monochrome HD icon"),
    MORPH_GLOW_2(7, "Morph Glow 2", "Particle + Shockwave", "Orbiting cyan energy orbs spiral into radial shockwave"),
    CUSTOM(8, "Custom (Lottie)", "JSON", "Plays external startup_animation.json if configured");

    companion object {
        fun fromId(id: Int): StartupAnimationPreset =
            entries.firstOrNull { it.id == id } ?: MORPH_GLOW_1
    }
}

/**
 * Startup animation splash rendering all Startup Animation Studio presets with the HD mascot icon.
 */
@Composable
fun AppOpeningSplashScreen(
    onAnimationEnd: () -> Unit,
    animationType: Int = 1,
    playChime: Boolean = false
) {
    if (!ValueAnimator.areAnimatorsEnabled() || animationType == StartupAnimationPreset.OFF.id) {
        LaunchedEffect(animationType) { onAnimationEnd() }
        return
    }

    LaunchedEffect(playChime, animationType) {
        if (playChime) {
            StartupChimePlayer.play()
        }
    }

    val nyState = remember { currentNewYearState() }
    if (nyState.isNewYearDay && ShizukuSettings.isFestiveFireworksEnabled()) {
        NewYearSplashAnimation(
            year = nyState.targetYear,
            onAnimationEnd = onAnimationEnd
        )
        return
    }

    when (val preset = StartupAnimationPreset.fromId(animationType)) {
        StartupAnimationPreset.OFF -> LaunchedEffect(Unit) { onAnimationEnd() }
        StartupAnimationPreset.CUSTOM -> CustomSplashAnimation(onAnimationEnd = onAnimationEnd)
        else -> StudioPresetSplashAnimation(preset = preset, onAnimationEnd = onAnimationEnd)
    }
}

@Composable
private fun StudioPresetSplashAnimation(
    preset: StartupAnimationPreset,
    onAnimationEnd: () -> Unit
) {
    val progress = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }
    var cursorVisible by remember { mutableStateOf(true) }
    var isExiting by remember { mutableStateOf(false) }

    LaunchedEffect(isExiting) {
        if (isExiting) return@LaunchedEffect
        while (true) {
            delay(360)
            cursorVisible = !cursorVisible
        }
    }

    LaunchedEffect(preset) {
        val durationMs = when (preset) {
            StartupAnimationPreset.COLOR -> 1250
            StartupAnimationPreset.MONOCHROME -> 1150
            StartupAnimationPreset.GLOW -> 1400
            StartupAnimationPreset.MORPH_COLOR -> 1350
            StartupAnimationPreset.MORPH_MONOCHROME -> 1300
            StartupAnimationPreset.MORPH_GLOW_2 -> 1500
            else -> 1450
        }
        progress.animateTo(1f, tween(durationMillis = durationMs, easing = FastOutSlowInEasing))
        delay(220)
        isExiting = true
        launch {
            exitScale.animateTo(1.22f, tween(280, easing = LinearOutSlowInEasing))
        }
        exitAlpha.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
        onAnimationEnd()
    }

    val p = progress.value
    val isMono = preset == StartupAnimationPreset.MONOCHROME || preset == StartupAnimationPreset.MORPH_MONOCHROME
    val colorMatrix = remember(isMono) {
        ColorMatrix().apply { setToSaturation(if (isMono) 0f else 1f) }
    }
    val monoColorFilter = remember(isMono, colorMatrix) {
        if (isMono) ColorFilter.colorMatrix(colorMatrix) else null
    }
    val hexPath = remember { Path() }
    val bgColor = when (preset) {
        StartupAnimationPreset.MONOCHROME, StartupAnimationPreset.MORPH_MONOCHROME -> Color.Black
        StartupAnimationPreset.GLOW -> Color(0xFF020617)
        else -> Color(0xFF02040A)
    }

    val iconAlpha = when (preset) {
        StartupAnimationPreset.COLOR -> ((p - 0.18f) / 0.45f).coerceIn(0f, 1f)
        StartupAnimationPreset.MONOCHROME -> ((p - 0.25f) / 0.50f).coerceIn(0f, 1f)
        StartupAnimationPreset.GLOW -> ((p - 0.30f) / 0.50f).coerceIn(0f, 1f)
        StartupAnimationPreset.MORPH_COLOR, StartupAnimationPreset.MORPH_MONOCHROME ->
            ((p - 0.38f) / 0.45f).coerceIn(0f, 1f)
        StartupAnimationPreset.MORPH_GLOW_2 -> ((p - 0.42f) / 0.40f).coerceIn(0f, 1f)
        else -> ((p - 0.35f) / 0.50f).coerceIn(0f, 1f)
    }
    val iconScale = when (preset) {
        StartupAnimationPreset.COLOR -> 0.55f + 0.45f * FastOutSlowInEasing.transform(p.coerceIn(0f, 1f))
        StartupAnimationPreset.MORPH_GLOW_2 -> 0.78f + 0.22f * p
        else -> 0.72f + 0.28f * p
    }
    val iconCorner = if (preset == StartupAnimationPreset.MORPH_COLOR || preset == StartupAnimationPreset.MORPH_MONOCHROME) {
        (68f - 40f * p).coerceAtLeast(28f).dp
    } else {
        32.dp
    }
    val textAlpha = ((p - 0.55f) / 0.35f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exitAlpha.value }
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onAnimationEnd() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.graphicsLayer {
                scaleX = exitScale.value
                scaleY = exitScale.value
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(230.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val radius = size.minDimension * 0.34f
                    val cyan = Color(0xFF38BDF8)
                    val indigo = Color(0xFF6366F1)

                    when (preset) {
                        StartupAnimationPreset.MORPH_GLOW_1 -> {
                            // Converging dual cyan ribbons
                            if (p < 0.6f) {
                                val rp = (p / 0.6f).coerceIn(0f, 1f)
                                val dx = (1f - rp) * size.width * 0.32f
                                drawRoundRect(
                                    color = cyan.copy(alpha = (1f - rp * 0.4f)),
                                    topLeft = Offset(cx - dx - 8.dp.toPx(), cy - radius * 0.85f),
                                    size = Size(10.dp.toPx(), radius * 1.7f),
                                    cornerRadius = CornerRadius(5.dp.toPx())
                                )
                                drawRoundRect(
                                    color = indigo.copy(alpha = (1f - rp * 0.4f)),
                                    topLeft = Offset(cx + dx - 2.dp.toPx(), cy - radius * 0.85f),
                                    size = Size(10.dp.toPx(), radius * 1.7f),
                                    cornerRadius = CornerRadius(5.dp.toPx())
                                )
                            }
                            // Hexagon wireframe morph + neon orbital ring
                            val hexAlpha = (1f - ((p - 0.65f) / 0.35f).coerceIn(0f, 1f)) * (p / 0.35f).coerceIn(0f, 1f)
                            if (hexAlpha > 0.02f) {
                                hexPath.reset()
                                val path = hexPath
                                for (i in 0 until 6) {
                                    val angle = (i * 60.0 - 30.0 + p * 45.0) * PI / 180.0
                                    val px = cx + (radius * (0.9f + 0.15f * p) * cos(angle)).toFloat()
                                    val py = cy + (radius * (0.9f + 0.15f * p) * sin(angle)).toFloat()
                                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                }
                                path.close()
                                drawPath(
                                    path = path,
                                    color = cyan.copy(alpha = hexAlpha),
                                    style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round)
                                )
                            }
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(cyan.copy(alpha = 0.28f * p), Color.Transparent),
                                    center = Offset(cx, cy),
                                    radius = radius * 1.45f
                                ),
                                center = Offset(cx, cy),
                                radius = radius * 1.45f
                            )
                        }

                        StartupAnimationPreset.COLOR -> {
                            val sweep = (p * 1.4f).coerceIn(0f, 1f)
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color(0xFF2563EB), cyan, indigo),
                                    startX = cx - radius * 1.4f,
                                    endX = cx + radius * 1.4f
                                ),
                                topLeft = Offset(cx - radius * sweep, cy - 6.dp.toPx()),
                                size = Size(radius * 2f * sweep, 12.dp.toPx()),
                                cornerRadius = CornerRadius(6.dp.toPx()),
                                alpha = (1f - p).coerceIn(0f, 0.85f)
                            )
                        }

                        StartupAnimationPreset.MONOCHROME -> {
                            val ap = (p / 0.65f).coerceIn(0f, 1f)
                            val halfH = radius * ap
                            drawLine(
                                color = Color.White.copy(alpha = (1f - p * 0.7f).coerceIn(0.15f, 0.9f)),
                                start = Offset(cx - radius * 1.15f, cy - halfH),
                                end = Offset(cx + radius * 1.15f, cy - halfH),
                                strokeWidth = 2.dp.toPx()
                            )
                            drawLine(
                                color = Color.White.copy(alpha = (1f - p * 0.7f).coerceIn(0.15f, 0.9f)),
                                start = Offset(cx - radius * 1.15f, cy + halfH),
                                end = Offset(cx + radius * 1.15f, cy + halfH),
                                strokeWidth = 2.dp.toPx()
                            )
                        }

                        StartupAnimationPreset.GLOW -> {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(cyan.copy(alpha = 0.45f * p), indigo.copy(alpha = 0.18f), Color.Transparent),
                                    center = Offset(cx, cy),
                                    radius = radius * (1.2f + 0.35f * p)
                                ),
                                center = Offset(cx, cy),
                                radius = radius * (1.2f + 0.35f * p)
                            )
                            drawCircle(
                                color = cyan.copy(alpha = 0.55f * (1f - p * 0.35f)),
                                center = Offset(cx, cy),
                                radius = radius * (0.95f + 0.25f * p),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }

                        StartupAnimationPreset.MORPH_COLOR -> {
                            val frameAlpha = (1f - ((p - 0.55f) / 0.35f)).coerceIn(0f, 1f)
                            if (frameAlpha > 0.02f) {
                                rotate(degrees = p * 90f, pivot = Offset(cx, cy)) {
                                    drawRoundRect(
                                        brush = Brush.linearGradient(listOf(Color(0xFF2563EB), cyan)),
                                        topLeft = Offset(cx - radius * 0.8f, cy - radius * 0.8f),
                                        size = Size(radius * 1.6f, radius * 1.6f),
                                        cornerRadius = CornerRadius(radius * (0.8f - 0.45f * p)),
                                        style = Stroke(width = 3.dp.toPx()),
                                        alpha = frameAlpha
                                    )
                                }
                            }
                        }

                        StartupAnimationPreset.MORPH_MONOCHROME -> {
                            val frameAlpha = (1f - ((p - 0.55f) / 0.35f)).coerceIn(0f, 1f)
                            if (frameAlpha > 0.02f) {
                                rotate(degrees = 45f + p * 90f, pivot = Offset(cx, cy)) {
                                    drawRoundRect(
                                        color = Color.White.copy(alpha = frameAlpha),
                                        topLeft = Offset(cx - radius * 0.78f, cy - radius * 0.78f),
                                        size = Size(radius * 1.56f, radius * 1.56f),
                                        cornerRadius = CornerRadius(radius * (0.1f + 0.35f * p)),
                                        style = Stroke(width = 2.5.dp.toPx())
                                    )
                                }
                            }
                        }

                        StartupAnimationPreset.MORPH_GLOW_2 -> {
                            // 18 orbiting cyan orbs spiraling inward + radial shockwave
                            val orbCount = 18
                            val spiralRadius = radius * (1.55f * (1f - p) + 0.1f)
                            val orbAlpha = (1f - ((p - 0.65f) / 0.35f)).coerceIn(0f, 1f)
                            if (orbAlpha > 0.02f) {
                                for (i in 0 until orbCount) {
                                    val theta = (i.toFloat() / orbCount) * (2.0 * PI) + p * 5.0
                                    val px = cx + (spiralRadius * cos(theta)).toFloat()
                                    val py = cy + (spiralRadius * sin(theta)).toFloat()
                                    drawCircle(
                                        color = cyan.copy(alpha = orbAlpha * 0.9f),
                                        radius = (3.5f + 2f * (1f - p)).dp.toPx(),
                                        center = Offset(px, py)
                                    )
                                }
                            }
                            if (p > 0.35f) {
                                val waveP = ((p - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                drawCircle(
                                    color = cyan.copy(alpha = (1f - waveP) * 0.75f),
                                    center = Offset(cx, cy),
                                    radius = radius * (0.7f + 1.0f * waveP),
                                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }

                        else -> Unit
                    }
                }

                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_hd),
                    contentDescription = "OmniShizuku Mascot Logo",
                    colorFilter = monoColorFilter,
                    modifier = Modifier
                        .size(148.dp)
                        .scale(iconScale)
                        .alpha(iconAlpha)
                        .clip(RoundedCornerShape(iconCorner))
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier.alpha(textAlpha),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "OmniShizuku",
                    color = Color.White,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = ">_ privileged binder engine" + if (cursorVisible) "_" else " ",
                    color = if (isMono) Color.White.copy(alpha = 0.78f) else Color(0xFF38BDF8),
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.8.sp
                )
            }
        }
    }
}

@Composable
private fun CustomSplashAnimation(
    onAnimationEnd: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val customAnimPath by androidx.compose.runtime.produceState<String?>(initialValue = null, context) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            context.getExternalFilesDir(null)?.absolutePath?.let { "$it/startup_animation.json" }
        }
    }
    val hasCustomAnim by androidx.compose.runtime.produceState(initialValue = false, customAnimPath) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            customAnimPath?.let { java.io.File(it).exists() } ?: false
        }
    }

    val resolvedPath = customAnimPath
    if (hasCustomAnim && resolvedPath != null) {
        val composition by com.airbnb.lottie.compose.rememberLottieComposition(
            com.airbnb.lottie.compose.LottieCompositionSpec.File(resolvedPath)
        )
        val progress by com.airbnb.lottie.compose.animateLottieCompositionAsState(
            composition = composition,
            iterations = 1
        )
        LaunchedEffect(composition, progress) {
            if (composition != null && progress >= 1f) {
                onAnimationEnd()
            }
        }
        LaunchedEffect(resolvedPath) {
            delay(3500)
            onAnimationEnd()
        }
        val surfaceColor = MaterialTheme.colorScheme.surface
        com.airbnb.lottie.compose.LottieAnimation(
            composition = composition,
            progress = { progress },
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .background(surfaceColor)
        )
    } else {
        StudioPresetSplashAnimation(
            preset = StartupAnimationPreset.MORPH_GLOW_1,
            onAnimationEnd = onAnimationEnd
        )
    }
}
