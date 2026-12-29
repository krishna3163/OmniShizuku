// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.R
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

data class NewYearCountdownState(
    val isFestiveWindow: Boolean,
    val isNewYearDay: Boolean,
    val targetYear: Int,
    val days: Long,
    val hours: Long,
    val minutes: Long,
    val seconds: Long
)

fun currentNewYearState(nowMillis: Long = System.currentTimeMillis()): NewYearCountdownState {
    val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val month = now.get(Calendar.MONTH)
    val day = now.get(Calendar.DAY_OF_MONTH)
    val year = now.get(Calendar.YEAR)

    return when {
        month == Calendar.JANUARY && day == 1 -> NewYearCountdownState(
            isFestiveWindow = true,
            isNewYearDay = true,
            targetYear = year,
            days = 0L,
            hours = 0L,
            minutes = 0L,
            seconds = 0L
        )
        month == Calendar.DECEMBER && day >= 25 -> {
            val targetYear = year + 1
            val target = Calendar.getInstance().apply {
                set(Calendar.YEAR, targetYear)
                set(Calendar.MONTH, Calendar.JANUARY)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val diffSec = ((target.timeInMillis - nowMillis) / 1000L).coerceAtLeast(0L)
            if (diffSec == 0L) {
                NewYearCountdownState(true, true, targetYear, 0L, 0L, 0L, 0L)
            } else {
                val days = diffSec / 86_400L
                val hours = (diffSec % 86_400L) / 3_600L
                val minutes = (diffSec % 3_600L) / 60L
                val seconds = diffSec % 60L
                NewYearCountdownState(true, false, targetYear, days, hours, minutes, seconds)
            }
        }
        else -> NewYearCountdownState(false, false, year + 1, 0L, 0L, 0L, 0L)
    }
}

@Composable
fun rememberNewYearCountdownState(enabled: Boolean): NewYearCountdownState {
    var state by remember(enabled) { mutableStateOf(currentNewYearState()) }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        while (true) {
            state = currentNewYearState()
            if (!state.isFestiveWindow) break
            delay(1_000L)
        }
    }
    return state
}

private val GoldBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFFFFF3B0),
        Color(0xFFFFD54F),
        Color(0xFFFFB300),
        Color(0xFFFFE082)
    )
)

@Composable
fun NewYearTopAppBar(
    state: NewYearCountdownState,
    isCheckingUpdate: Boolean,
    onOpenWhatsNew: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenAppearance: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val infinite = rememberInfiniteTransition(label = "nyBar")

    val crownRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "crownSpin"
    )

    val treeGlowPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "treeGlow"
    )

    // Handwriting-style reveal for "Happy New Year" (writes left-to-right, pauses, repeats)
    val writeProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 4200
                0f at 0 using FastOutSlowInEasing
                1f at 1800 using LinearEasing
                1f at 3800 using LinearEasing
                0f at 4200
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "handwritingReveal"
    )

    val shimmer by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "nyPulse"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            // Translucent backdrop so rising FestiveFireworksLayer bursts shine right through the banner
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xB80B0904),
                        Color(0xB81D1506),
                        Color(0xB8241A07),
                        Color(0xB80E0B05)
                    )
                )
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: OmniShizuku branding
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(0.82f, fill = false)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_hd),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME.removePrefix("v")}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        ),
                        color = Color(0xFFD7CCC8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(42.dp)
                    .background(Color(0xFFFFD54F).copy(alpha = 0.35f))
            )
            Spacer(Modifier.width(6.dp))

            // Center: Rotating Crown + Handwriting "Happy New Year" + Countdown + Year
            Column(
                modifier = Modifier.weight(1.35f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GoldCrownIcon(
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer {
                                rotationY = crownRotation
                                cameraDistance = 8 * density
                            }
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.drawWithContent {
                            val revealWidth = size.width * writeProgress.coerceIn(0.02f, 1f)
                            clipRect(right = revealWidth) {
                                this@drawWithContent.drawContent()
                            }
                            if (writeProgress in 0.03f..0.97f) {
                                drawCircle(
                                    color = Color(0xFFFFF8E1),
                                    radius = 3.2f,
                                    center = Offset(revealWidth, size.height * 0.55f)
                                )
                            }
                        }
                    ) {
                        Text(
                            text = "Happy",
                            style = TextStyle(
                                color = Color(0xFFFFF8E1),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontStyle = FontStyle.Italic
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = "New Year",
                            style = TextStyle(
                                brush = GoldBrush,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontStyle = FontStyle.Italic
                            ),
                            maxLines = 1
                        )
                    }
                }

                if (state.isNewYearDay) {
                    Text(
                        text = "Happy New Year ${state.targetYear}!",
                        style = TextStyle(
                            brush = GoldBrush,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black
                        ),
                        modifier = Modifier.scale(shimmer),
                        maxLines = 1
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        CountdownBox(state.days, "Days")
                        CountdownColon()
                        CountdownBox(state.hours, "Hours")
                        CountdownColon()
                        CountdownBox(state.minutes, "Min")
                        CountdownColon()
                        CountdownBox(state.seconds, "Sec")
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "${state.targetYear}",
                            style = TextStyle(
                                brush = GoldBrush,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.width(4.dp))

            // Right (before 3-dot): Layered Christmas Tree with glowing/dimming fairy lights
            ChristmasTreeWithLights(
                glowPhase = treeGlowPhase,
                modifier = Modifier.size(width = 34.dp, height = 46.dp)
            )

            Spacer(Modifier.width(4.dp))

            // Far-right (after Christmas Tree): 3-dot overflow menu
            Box {
                FilledTonalIconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(32.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color(0xFF2B210B).copy(alpha = 0.85f),
                        contentColor = Color(0xFFFFE082)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Home actions",
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("What's New") },
                        leadingIcon = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onOpenWhatsNew()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isCheckingUpdate) "Checking updates..." else "Check for updates") },
                        leadingIcon = {
                            Icon(
                                if (isCheckingUpdate) Icons.Rounded.CheckCircle else Icons.Rounded.SystemUpdate,
                                contentDescription = null
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onCheckUpdate()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Appearance") },
                        leadingIcon = { Icon(Icons.Rounded.Palette, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onOpenAppearance()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChristmasTreeWithLights(
    glowPhase: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f

        // Trunk
        drawRoundRect(
            color = Color(0xFF6D4C41),
            topLeft = Offset(cx - w * 0.10f, h * 0.82f),
            size = Size(w * 0.20f, h * 0.16f),
            cornerRadius = CornerRadius(2f, 2f)
        )

        // 3 layered pine tiers (bottom, middle, top)
        val tiers = listOf(
            Triple(0.36f, 0.84f, 0.46f), // topY, bottomY, halfWidth
            Triple(0.20f, 0.62f, 0.37f),
            Triple(0.08f, 0.42f, 0.27f)
        )
        tiers.forEach { (topF, botF, halfW) ->
            val path = Path().apply {
                moveTo(cx, h * topF)
                lineTo(cx - w * halfW, h * botF)
                quadraticTo(cx, h * (botF + 0.04f), cx + w * halfW, h * botF)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF2E7D32), Color(0xFF1B5E20))
                )
            )
            drawPath(
                path = path,
                color = Color(0xFFFFD54F).copy(alpha = 0.55f),
                style = Stroke(width = 1.2f)
            )
        }

        // Top star
        val starPulse = 0.55f + 0.45f * sin(glowPhase)
        drawCircle(
            color = Color(0xFFFFF59D).copy(alpha = starPulse * 0.45f),
            radius = w * 0.18f,
            center = Offset(cx, h * 0.08f)
        )
        drawCircle(
            color = Color(0xFFFFD54F),
            radius = w * 0.09f,
            center = Offset(cx, h * 0.08f)
        )

        // Glowing & dimming fairy lights across the tree tiers
        val bulbs = listOf(
            Triple(0.45f, 0.30f, Color(0xFFFF5252)),
            Triple(0.56f, 0.36f, Color(0xFFFFD54F)),
            Triple(0.37f, 0.50f, Color(0xFF40C4FF)),
            Triple(0.52f, 0.54f, Color(0xFFFF80AB)),
            Triple(0.64f, 0.57f, Color(0xFFFFD54F)),
            Triple(0.29f, 0.72f, Color(0xFFFFD54F)),
            Triple(0.46f, 0.75f, Color(0xFF69F0AE)),
            Triple(0.62f, 0.71f, Color(0xFFFF5252)),
            Triple(0.72f, 0.78f, Color(0xFF40C4FF))
        )
        bulbs.forEachIndexed { idx, (bx, by, col) ->
            val phase = glowPhase + idx * 0.75f
            val brightness = 0.25f + 0.75f * ((sin(phase) + 1f) * 0.5f)
            val center = Offset(w * bx, h * by)
            // Soft outer glow halo that dims and brightens
            drawCircle(
                color = col.copy(alpha = brightness * 0.42f),
                radius = w * 0.11f,
                center = center
            )
            // Bulb core
            drawCircle(
                color = col.copy(alpha = 0.35f + brightness * 0.65f),
                radius = w * 0.055f,
                center = center
            )
        }
    }
}

@Composable
private fun CountdownBox(value: Long, label: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFF141008).copy(alpha = 0.85f),
        border = BorderStroke(0.8.dp, Color(0xFFFFD54F).copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = String.format(Locale.US, "%02d", value),
                style = TextStyle(
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                ),
                maxLines = 1
            )
            Text(
                text = label,
                style = TextStyle(
                    color = Color(0xFFFFE082),
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CountdownColon() {
    Text(
        text = ":",
        style = TextStyle(
            color = Color(0xFFFFD54F),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    )
}

@Composable
private fun GoldCrownIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.1f, h * 0.82f)
            lineTo(w * 0.15f, h * 0.30f)
            lineTo(w * 0.38f, h * 0.58f)
            lineTo(w * 0.50f, h * 0.18f)
            lineTo(w * 0.62f, h * 0.58f)
            lineTo(w * 0.85f, h * 0.30f)
            lineTo(w * 0.90f, h * 0.82f)
            close()
        }
        drawPath(path = path, brush = GoldBrush)
    }
}

/**
 * Full-screen animated Happy New Year starting screen shown only on January 1.
 */
@Composable
fun NewYearSplashAnimation(
    year: Int,
    onAnimationEnd: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }

    val contentScale by animateFloatAsState(
        targetValue = when {
            exiting -> 1.12f
            visible -> 1f
            else -> 0.82f
        },
        animationSpec = tween(durationMillis = 520, easing = LinearOutSlowInEasing),
        label = "nySplashScale"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (exiting) 0f else if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "nySplashAlpha"
    )

    LaunchedEffect(Unit) {
        visible = true
        delay(2100L)
        exiting = true
        delay(420L)
        onAnimationEnd()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF070604),
                        Color(0xFF1A1205),
                        Color(0xFF090805)
                    )
                )
            )
            .alpha(contentAlpha),
        contentAlignment = Alignment.Center
    ) {
        FestiveFireworksLayer(enabled = true, modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .scale(contentScale)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GoldCrownIcon(modifier = Modifier.size(44.dp))
            Image(
                painter = painterResource(R.drawable.ic_launcher_hd),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(22.dp))
            )
            Text(
                text = "Happy New Year",
                style = TextStyle(
                    brush = GoldBrush,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontStyle = FontStyle.Italic
                ),
                textAlign = TextAlign.Center
            )
            Text(
                text = "$year",
                style = TextStyle(
                    brush = GoldBrush,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                ),
                textAlign = TextAlign.Center
            )
            Text(
                text = "OmniShizuku wishes you a brilliant year ahead",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFFFE082).copy(alpha = 0.85f),
                textAlign = TextAlign.Center
            )
        }
    }
}
