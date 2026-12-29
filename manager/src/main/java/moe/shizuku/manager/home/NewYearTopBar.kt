package moe.shizuku.manager.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.R

data class NewYearCountdown(
    val days: Int,
    val hours: Int,
    val minutes: Int,
    val seconds: Int,
    val isNewYearReached: Boolean,
    val targetYear: Int
)

private val GoldLight = Color(0xFFFFEEAA)
private val GoldMid = Color(0xFFE6BE5C)
private val GoldDeep = Color(0xFFB8841E)
private val FestiveNightTop = Color(0xFF0A0B08)
private val FestiveNightMid = Color(0xFF1A1405)
private val FestiveNightBottom = Color(0xFF090B08)
private val CountdownBoxBg = Color(0xDD141004)

/**
 * Returns true during the New Year festive window: Dec 25 through Jan 7 (inclusive).
 */
internal fun isNewYearSeasonActive(
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault()
): Boolean {
    val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
    val month = cal.get(Calendar.MONTH)
    val day = cal.get(Calendar.DAY_OF_MONTH)
    return (month == Calendar.DECEMBER && day >= 25) ||
        (month == Calendar.JANUARY && day <= 7)
}

/**
 * Auto-shows during Dec 25 – Jan 7, and can also be previewed anytime via the existing
 * Appearance festive fireworks toggle.
 */
fun shouldShowNewYearTopBar(
    festiveEnabled: Boolean,
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault()
): Boolean = festiveEnabled || isNewYearSeasonActive(nowMillis, timeZone)

/**
 * Computes the live countdown to Jan 1 midnight local time.
 * From Jan 1 through Jan 7, returns [NewYearCountdown.isNewYearReached] = true
 * so the UI switches to the celebratory "Happy New Year {year}!" badge.
 */
internal fun computeNewYearCountdown(
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault()
): NewYearCountdown {
    val now = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
    val month = now.get(Calendar.MONTH)
    val day = now.get(Calendar.DAY_OF_MONTH)
    val currentYear = now.get(Calendar.YEAR)

    if (month == Calendar.JANUARY && day <= 7) {
        return NewYearCountdown(
            days = 0,
            hours = 0,
            minutes = 0,
            seconds = 0,
            isNewYearReached = true,
            targetYear = currentYear
        )
    }

    val targetYear = currentYear + 1
    val target = Calendar.getInstance(timeZone).apply {
        clear()
        set(targetYear, Calendar.JANUARY, 1, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val diffMs = (target.timeInMillis - nowMillis).coerceAtLeast(0L)
    if (diffMs == 0L) {
        return NewYearCountdown(
            days = 0,
            hours = 0,
            minutes = 0,
            seconds = 0,
            isNewYearReached = true,
            targetYear = targetYear
        )
    }

    val totalSeconds = diffMs / 1000L
    val days = (totalSeconds / 86_400L).toInt()
    val hours = ((totalSeconds % 86_400L) / 3_600L).toInt()
    val minutes = ((totalSeconds % 3_600L) / 60L).toInt()
    val seconds = (totalSeconds % 60L).toInt()

    return NewYearCountdown(
        days = days,
        hours = hours,
        minutes = minutes,
        seconds = seconds,
        isNewYearReached = false,
        targetYear = targetYear
    )
}

/**
 * Festive New Year 2027 Top Bar designed to replace the standard Home TopAppBar during
 * Dec 25 – Jan 7 (or when previewed via the Appearance festive toggle).
 *
 * Includes golden fireworks canvas art, live 1-second countdown (Days : Hours : Min : Sec),
 * automatic transition to a celebratory "Happy New Year {year}!" badge at midnight Jan 1,
 * and compact 1-tap chips for What's New, Check for updates, and Appearance.
 */
@Composable
fun NewYearTopBar(
    isCheckingUpdate: Boolean,
    onWhatsNewClick: () -> Unit,
    onCheckUpdateClick: () -> Unit,
    onAppearanceClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val countdown = remember(nowMillis / 1000L) {
        computeNewYearCountdown(nowMillis)
    }
    val versionLabel = remember {
        "v${BuildConfig.VERSION_NAME.removePrefix("v")}"
    }

    val infiniteTransition = rememberInfiniteTransition(label = "new_year_fx")
    val shimmerPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer"
    )
    val twinkle by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "twinkle"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(FestiveNightTop, FestiveNightMid, FestiveNightBottom)
                    )
                )
        ) {
            // Animated golden fireworks, sparkles, ornaments & right-side pine tree accent
            GoldenFireworksHeaderBackdrop(
                phase = shimmerPhase,
                twinkle = twinkle,
                celebrateBurst = countdown.isNewYearReached,
                modifier = Modifier.matchParentSize()
            )

            // Foreground content pushed below status bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: OmniShizuku icon + name + version
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(0.36f)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_hd),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = versionLabel,
                                color = Color(0xFFE7DFC4),
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Hairline vertical divider
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 6.dp)
                            .width(1.dp)
                            .height(50.dp)
                            .background(GoldMid.copy(alpha = 0.45f))
                    )

                    // Center: Crown + Happy New Year + Live countdown / Celebration badge
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(0.64f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CrownIcon(
                                modifier = Modifier
                                    .size(16.dp)
                                    .rotate(-14f)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Happy",
                                color = Color(0xFFFDF8EA),
                                fontSize = 14.sp,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Text(
                            text = "New Year",
                            style = TextStyle(
                                brush = Brush.linearGradient(
                                    colors = listOf(GoldLight, GoldMid, GoldDeep, GoldLight)
                                ),
                                fontSize = 23.sp,
                                fontFamily = FontFamily.Cursive,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        AnimatedContent(
                            targetState = countdown.isNewYearReached,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "countdown_or_celebration"
                        ) { reached ->
                            if (reached) {
                                CelebrationBadge(
                                    year = countdown.targetYear,
                                    twinkle = twinkle
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.semantics(mergeDescendants = true) {
                                        contentDescription =
                                            "${countdown.days} days, ${countdown.hours} hours, ${countdown.minutes} minutes, ${countdown.seconds} seconds until ${countdown.targetYear}"
                                    }
                                ) {
                                    CountdownTile(countdown.days, "Days")
                                    CountdownColon()
                                    CountdownTile(countdown.hours, "Hours")
                                    CountdownColon()
                                    CountdownTile(countdown.minutes, "Min")
                                    CountdownColon()
                                    CountdownTile(countdown.seconds, "Sec")
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Subtle bottom utility row keeping original TopAppBar actions 1-tap reachable
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = countdown.targetYear.toString(),
                        style = TextStyle(
                            brush = Brush.linearGradient(colors = listOf(GoldLight, GoldMid, GoldDeep)),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        ),
                        modifier = Modifier.padding(start = 2.dp)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FestiveActionPill(
                            icon = Icons.Outlined.AutoAwesome,
                            contentDescription = "What's New",
                            onClick = onWhatsNewClick
                        )
                        FestiveActionPill(
                            icon = if (isCheckingUpdate) Icons.Rounded.CheckCircle else Icons.Rounded.SystemUpdate,
                            contentDescription = "Check for updates",
                            onClick = onCheckUpdateClick
                        )
                        FestiveActionPill(
                            icon = Icons.Rounded.Palette,
                            contentDescription = "Appearance",
                            onClick = onAppearanceClick
                        )
                    }
                }
            }
        }

        // Golden horizon accent line along the bottom of the top bar
        HorizontalDivider(
            thickness = 1.5.dp,
            color = GoldMid.copy(alpha = 0.55f)
        )
    }
}

@Composable
private fun CountdownTile(value: Int, unit: String) {
    val formatted = remember(value) {
        String.format(Locale.US, "%02d", value.coerceAtLeast(0))
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(38.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(CountdownBoxBg)
            .border(1.dp, GoldMid.copy(alpha = 0.85f), RoundedCornerShape(7.dp))
            .padding(vertical = 3.dp)
    ) {
        Text(
            text = formatted,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            lineHeight = 14.sp
        )
        Text(
            text = unit,
            color = GoldLight.copy(alpha = 0.9f),
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 9.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun CountdownColon() {
    Text(
        text = ":",
        color = GoldLight.copy(alpha = 0.85f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun CelebrationBadge(year: Int, twinkle: Float) {
    Surface(
        shape = CircleShape,
        color = CountdownBoxBg,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.2.dp,
            color = GoldLight.copy(alpha = 0.7f + 0.3f * twinkle)
        )
    ) {
        Text(
            text = "✨ Happy New Year $year! ✨",
            style = TextStyle(
                brush = Brush.linearGradient(colors = listOf(GoldLight, GoldMid, GoldLight)),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun FestiveActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .border(0.8.dp, GoldMid.copy(alpha = 0.4f), CircleShape)
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = GoldLight,
            modifier = Modifier.size(15.dp)
        )
    }
}

@Composable
private fun CrownIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.1f, h * 0.82f)
            lineTo(w * 0.05f, h * 0.3f)
            lineTo(w * 0.33f, h * 0.55f)
            lineTo(w * 0.5f, h * 0.15f)
            lineTo(w * 0.67f, h * 0.55f)
            lineTo(w * 0.95f, h * 0.3f)
            lineTo(w * 0.9f, h * 0.82f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.verticalGradient(colors = listOf(GoldLight, GoldMid, GoldDeep))
        )
    }
}

@Composable
private fun GoldenFireworksHeaderBackdrop(
    phase: Float,
    twinkle: Float,
    celebrateBurst: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Left starburst firework
        drawStarburst(
            center = Offset(w * 0.24f, h * 0.28f),
            radius = h * 0.34f * (0.92f + 0.08f * twinkle),
            rays = 28,
            alpha = if (celebrateBurst) 0.72f else 0.55f
        )

        // Right starburst firework
        drawStarburst(
            center = Offset(w * 0.79f, h * 0.34f),
            radius = h * 0.26f * (0.9f + 0.1f * (1f - twinkle + 0.55f)),
            rays = 22,
            alpha = if (celebrateBurst) 0.68f else 0.45f
        )

        // Extra center celebration burst after midnight
        if (celebrateBurst) {
            drawStarburst(
                center = Offset(w * 0.54f, h * 0.22f),
                radius = h * 0.32f * (0.85f + 0.15f * twinkle),
                rays = 24,
                alpha = 0.6f
            )
        }

        // Bottom golden glow sweep
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    GoldLight.copy(alpha = 0.35f * twinkle),
                    GoldMid.copy(alpha = 0.2f),
                    Color.Transparent
                )
            ),
            start = Offset(0f, h - 1.5f),
            end = Offset(w, h - 1.5f),
            strokeWidth = 6f
        )

        // Subtle golden pine tree silhouette on far right
        val treeCx = w * 0.94f
        val treePath = Path().apply {
            moveTo(treeCx, h * 0.18f)
            lineTo(treeCx - 22f, h * 0.42f)
            lineTo(treeCx - 10f, h * 0.42f)
            lineTo(treeCx - 30f, h * 0.68f)
            lineTo(treeCx - 12f, h * 0.68f)
            lineTo(treeCx - 36f, h * 0.92f)
            lineTo(treeCx + 36f, h * 0.92f)
            lineTo(treeCx + 12f, h * 0.68f)
            lineTo(treeCx + 30f, h * 0.68f)
            lineTo(treeCx + 10f, h * 0.42f)
            lineTo(treeCx + 22f, h * 0.42f)
            close()
        }
        drawPath(
            path = treePath,
            color = GoldMid.copy(alpha = 0.32f),
            style = Stroke(width = 1.6f)
        )

        // Twinkling golden sparkle dots
        val sparkles = listOf(
            Offset(w * 0.08f, h * 0.24f),
            Offset(w * 0.15f, h * 0.62f),
            Offset(w * 0.42f, h * 0.18f),
            Offset(w * 0.66f, h * 0.22f),
            Offset(w * 0.87f, h * 0.2f),
            Offset(w * 0.91f, h * 0.56f),
            Offset(w * 0.35f, h * 0.78f),
            Offset(w * 0.56f, h * 0.82f)
        )
        sparkles.forEachIndexed { idx, pt ->
            val pulse = 0.4f + 0.6f * sin((phase * 2f * PI + idx * 0.9).toFloat()).coerceAtLeast(0f)
            drawCircle(
                color = GoldLight.copy(alpha = 0.65f * pulse),
                radius = 2.5f + 1.5f * pulse,
                center = pt
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStarburst(
    center: Offset,
    radius: Float,
    rays: Int,
    alpha: Float
) {
    val step = (2.0 * PI) / rays
    for (i in 0 until rays) {
        val angle = i * step
        val rayLen = if (i % 2 == 0) radius else radius * 0.68f
        val end = Offset(
            x = center.x + (cos(angle) * rayLen).toFloat(),
            y = center.y + (sin(angle) * rayLen).toFloat()
        )
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    GoldLight.copy(alpha = alpha),
                    GoldMid.copy(alpha = alpha * 0.55f),
                    Color.Transparent
                ),
                start = center,
                end = end
            ),
            start = center,
            end = end,
            strokeWidth = if (i % 2 == 0) 2.2f else 1.2f,
            cap = StrokeCap.Round
        )
    }
    drawCircle(
        color = GoldLight.copy(alpha = alpha * 0.7f),
        radius = 4f,
        center = center
    )
}
