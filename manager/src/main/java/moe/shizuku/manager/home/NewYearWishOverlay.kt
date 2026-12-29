package moe.shizuku.manager.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings

private const val KEY_NEW_YEAR_WISH_SHOWN_YEAR = "new_year_wish_shown_year"

private val WishGoldLight = Color(0xFFFFF1B5)
private val WishGoldMid = Color(0xFFE7BC54)
private val WishGoldDeep = Color(0xFFB5821A)
private val WishDarkInk = Color(0xFF1A1200)

/**
 * Pure helper: returns true only once per calendar year during Jan 1 – Jan 7 (inclusive),
 * right after midnight 12:00 AM New Year's Day.
 */
internal fun shouldShowNewYearWishOverlay(
    nowMillis: Long,
    lastShownYear: Int,
    timeZone: TimeZone = TimeZone.getDefault()
): Boolean {
    val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
    val month = cal.get(Calendar.MONTH)
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val year = cal.get(Calendar.YEAR)
    return month == Calendar.JANUARY && day in 1..7 && lastShownYear < year
}

/**
 * Reads the persisted year for which the New Year wish animation was already displayed.
 */
fun getLastShownNewYearWishYear(): Int =
    runCatching { ShizukuSettings.getPreferences().getInt(KEY_NEW_YEAR_WISH_SHOWN_YEAR, 0) }
        .getOrDefault(0)

/**
 * Marks the New Year wish animation as shown for [year] so it only plays once per year.
 */
fun markNewYearWishShown(year: Int) {
    runCatching {
        ShizukuSettings.getPreferences()
            .edit()
            .putInt(KEY_NEW_YEAR_WISH_SHOWN_YEAR, year)
            .apply()
    }
}

/**
 * Full-screen, one-time-per-year celebratory wish overlay shown when the countdown hits
 * 00:00:00 (12:00 AM on January 1) or on the first app open between Jan 1 and Jan 7.
 *
 * Designed to be hosted inside [NewYearTopBar] or directly inside `HomeActivity`.
 */
@Composable
fun NewYearWishDialog(
    year: Int,
    onDismiss: () -> Unit
) {
    var contentVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(60L)
        contentVisible = true
    }

    val scale by animateFloatAsState(
        targetValue = if (contentVisible) 1f else 0.84f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "wish_scale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "wish_fx")
    val burstPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wish_burst"
    )
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wish_glow"
    )
    val crownRock by infiniteTransition.animateFloat(
        initialValue = -14f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wish_crown"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xEE070806),
                            Color(0xF2151004),
                            Color(0xEE070806)
                        )
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            // Animated golden fireworks & falling confetti sparkles behind the card
            WishFireworksBackdrop(
                burstPhase = burstPhase,
                glowPulse = glowPulse,
                modifier = Modifier.fillMaxSize()
            )

            AnimatedVisibility(
                visible = contentVisible,
                enter = fadeIn(animationSpec = tween(420)),
                exit = fadeOut(animationSpec = tween(220))
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color(0xCC120E04),
                    border = androidx.compose.foundation.BorderStroke(
                        width = 1.4.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                WishGoldLight.copy(alpha = 0.5f + 0.5f * glowPulse),
                                WishGoldMid.copy(alpha = 0.35f + 0.45f * glowPulse),
                                WishGoldLight.copy(alpha = 0.5f + 0.5f * glowPulse)
                            )
                        )
                    ),
                    modifier = Modifier
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp)
                        .fillMaxWidth()
                        .scale(scale)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp)
                    ) {
                        // Rotating golden crown above OmniShizuku logo
                        WishCrown(
                            modifier = Modifier
                                .size(34.dp)
                                .rotate(crownRock)
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // Glowing OmniShizuku icon halo
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(82.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .border(
                                    width = 1.6.dp,
                                    color = WishGoldLight.copy(alpha = 0.45f + 0.55f * glowPulse),
                                    shape = RoundedCornerShape(22.dp)
                                )
                                .background(Color(0xFF1D1708))
                                .padding(8.dp)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_hd),
                                contentDescription = stringResource(R.string.app_name),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Text(
                            text = "Happy",
                            color = Color(0xFFFDF8EA),
                            fontSize = 20.sp,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Medium
                        )

                        Text(
                            text = "New Year",
                            style = TextStyle(
                                brush = Brush.linearGradient(
                                    colors = listOf(WishGoldLight, WishGoldMid, WishGoldDeep, WishGoldLight)
                                ),
                                fontSize = 40.sp,
                                fontFamily = FontFamily.Cursive,
                                fontWeight = FontWeight.Bold
                            ),
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = year.toString(),
                            style = TextStyle(
                                brush = Brush.linearGradient(
                                    colors = listOf(WishGoldLight, WishGoldMid, WishGoldLight)
                                ),
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 4.sp
                            )
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Wishing you a fast, powerful, and joyful year ahead — from OmniShizuku!",
                            color = Color(0xFFEBE4CE),
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(22.dp))

                        Button(
                            onClick = onDismiss,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WishGoldMid,
                                contentColor = WishDarkInk
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text(
                                text = "Celebrate & Continue",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Drop-in stateful host that automatically shows [NewYearWishDialog] once per year
 * as soon as [nowMillis] crosses midnight Jan 1 (or on the first app open between Jan 1 and Jan 7).
 */
@Composable
fun AutoNewYearWishHost(nowMillis: Long) {
    val context = LocalContext.current
    var showWishYear by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(nowMillis / 1000L, context) {
        val lastShown = getLastShownNewYearWishYear()
        if (showWishYear == null && shouldShowNewYearWishOverlay(nowMillis, lastShown)) {
            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            showWishYear = cal.get(Calendar.YEAR)
        }
    }

    showWishYear?.let { year ->
        NewYearWishDialog(
            year = year,
            onDismiss = {
                markNewYearWishShown(year)
                showWishYear = null
            }
        )
    }
}

@Composable
private fun WishCrown(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.1f, h * 0.82f)
            lineTo(w * 0.05f, h * 0.28f)
            lineTo(w * 0.33f, h * 0.55f)
            lineTo(w * 0.5f, h * 0.14f)
            lineTo(w * 0.67f, h * 0.55f)
            lineTo(w * 0.95f, h * 0.28f)
            lineTo(w * 0.9f, h * 0.82f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.verticalGradient(colors = listOf(WishGoldLight, WishGoldMid, WishGoldDeep))
        )
    }
}

@Composable
private fun WishFireworksBackdrop(
    burstPhase: Float,
    glowPulse: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val bursts = listOf(
            Triple(Offset(w * 0.18f, h * 0.18f), 140f, 0f),
            Triple(Offset(w * 0.82f, h * 0.22f), 125f, 0.32f),
            Triple(Offset(w * 0.22f, h * 0.80f), 115f, 0.58f),
            Triple(Offset(w * 0.78f, h * 0.78f), 135f, 0.78f)
        )
        bursts.forEach { (center, maxR, offset) ->
            val t = (burstPhase + offset) % 1f
            val r = maxR * (0.25f + 0.75f * t)
            val alpha = (1f - t) * 0.85f
            drawWishBurst(center = center, radius = r, alpha = alpha)
        }

        // Falling golden confetti sparkles
        val count = 26
        for (i in 0 until count) {
            val seed = (i * 0.173f) % 1f
            val t = (burstPhase * 1.15f + seed) % 1f
            val x = ((i + 0.5f) / count) * w + sin((t * 2f * PI + i).toDouble()).toFloat() * 14f
            val y = t * h
            val alpha = sin(t * PI).toFloat().coerceIn(0f, 1f) * (0.45f + 0.45f * glowPulse)
            drawCircle(
                color = if (i % 3 == 0) Color.White.copy(alpha = alpha) else WishGoldLight.copy(alpha = alpha),
                radius = 2f + (i % 3) * 1.2f,
                center = Offset(x, y)
            )
        }
    }
}

private fun DrawScope.drawWishBurst(
    center: Offset,
    radius: Float,
    alpha: Float
) {
    val rays = 24
    val step = (2.0 * PI) / rays
    for (i in 0 until rays) {
        val angle = i * step
        val len = if (i % 2 == 0) radius else radius * 0.62f
        val end = Offset(
            x = center.x + (cos(angle) * len).toFloat(),
            y = center.y + (sin(angle) * len).toFloat()
        )
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    WishGoldLight.copy(alpha = alpha),
                    WishGoldMid.copy(alpha = alpha * 0.5f),
                    Color.Transparent
                ),
                start = center,
                end = end
            ),
            start = center,
            end = end,
            strokeWidth = if (i % 2 == 0) 2.6f else 1.4f,
            cap = StrokeCap.Round
        )
    }
}
