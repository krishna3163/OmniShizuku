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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlinx.coroutines.launch
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.R
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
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
    val shimmer by infinite.animateFloat(
        initialValue = 0.88f,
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
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF0B0904),
                        Color(0xFF1D1506),
                        Color(0xFF241A07),
                        Color(0xFF0E0B05)
                    )
                )
            )
    ) {
        // Native gold sparkles, ornaments, crown & festive tree backdrop
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height

            // Subtle golden starbursts
            fun drawBurst(cx: Float, cy: Float, radius: Float, rays: Int, alpha: Float) {
                for (i in 0 until rays) {
                    val angle = (2.0 * PI * i / rays).toFloat()
                    val endX = cx + cos(angle) * radius
                    val endY = cy + sin(angle) * radius
                    drawLine(
                        color = Color(0xFFFFD54F).copy(alpha = alpha),
                        start = Offset(cx, cy),
                        end = Offset(endX, endY),
                        strokeWidth = 1.4f,
                        cap = StrokeCap.Round
                    )
                }
                drawCircle(
                    color = Color(0xFFFFF8E1).copy(alpha = alpha * 1.2f),
                    radius = radius * 0.14f,
                    center = Offset(cx, cy)
                )
            }

            drawBurst(w * 0.24f, h * 0.28f, h * 0.24f, 16, 0.32f)
            drawBurst(w * 0.77f, h * 0.30f, h * 0.22f, 16, 0.28f)

            // Hanging baubles on top-left
            drawLine(Color(0xFFFFD54F).copy(alpha = 0.35f), Offset(w * 0.05f, 0f), Offset(w * 0.05f, h * 0.24f), 1.5f)
            drawCircle(Color(0xFFFFB300).copy(alpha = 0.45f), radius = h * 0.06f, center = Offset(w * 0.05f, h * 0.26f))
            drawLine(Color(0xFFFFD54F).copy(alpha = 0.35f), Offset(w * 0.10f, 0f), Offset(w * 0.10f, h * 0.34f), 1.5f)
            drawCircle(Color(0xFFFFD54F).copy(alpha = 0.40f), radius = h * 0.05f, center = Offset(w * 0.10f, h * 0.36f))

            // Golden festive tree silhouette on right edge
            val treeX = w * 0.90f
            val treePath = Path().apply {
                moveTo(treeX, h * 0.22f)
                lineTo(treeX - h * 0.22f, h * 0.88f)
                lineTo(treeX + h * 0.22f, h * 0.88f)
                close()
            }
            drawPath(
                path = treePath,
                brush = Brush.verticalGradient(
                    listOf(Color(0xFFFFE082).copy(alpha = 0.22f), Color(0xFFFFB300).copy(alpha = 0.08f))
                )
            )
            drawPath(
                path = treePath,
                color = Color(0xFFFFD54F).copy(alpha = 0.35f),
                style = Stroke(width = 1.6f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: OmniShizuku branding
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(0.9f, fill = false)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_hd),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                )
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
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

            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(44.dp)
                    .background(Color(0xFFFFD54F).copy(alpha = 0.35f))
            )
            Spacer(Modifier.width(8.dp))

            // Center-right: Happy New Year + Countdown + Year
            Column(
                modifier = Modifier.weight(1.35f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GoldCrownIcon(modifier = Modifier.size(16.dp))
                    Text(
                        text = "Happy",
                        style = TextStyle(
                            color = Color(0xFFFFF8E1),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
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
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        CountdownBox(state.days, "Days")
                        CountdownColon()
                        CountdownBox(state.hours, "Hours")
                        CountdownColon()
                        CountdownBox(state.minutes, "Min")
                        CountdownColon()
                        CountdownBox(state.seconds, "Sec")
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${state.targetYear}",
                            style = TextStyle(
                                brush = GoldBrush,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Black
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            // Compact overflow menu for What's New, Check Updates & Appearance
            Box {
                FilledTonalIconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(34.dp),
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
private fun CountdownBox(value: Long, label: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFF141008).copy(alpha = 0.85f),
        border = BorderStroke(0.8.dp, Color(0xFFFFD54F).copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = String.format(Locale.US, "%02d", value),
                style = TextStyle(
                    color = Color.White,
                    fontSize = 12.sp,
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
