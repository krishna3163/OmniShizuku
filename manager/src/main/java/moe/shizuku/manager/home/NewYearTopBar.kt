package moe.shizuku.manager.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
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
private val CountdownBoxBg = Color(0x88141004)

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
 * Transparent festive New Year 2027 Top Bar designed to overlay the app's background
 * fireworks layer so bursts rising from below glow right through the header.
 *
 * Animations included:
 * 1. Transparent backdrop so lower fireworks glow through the top bar.
 * 2. Christmas tree spiraling golden lights traveling up to a glowing top star.
 * 3. Rotating golden crown tilted above "Happy".
 * 4. Top-left hanging golden ornament balls reflecting firework blast flashes.
 * 5. Bottom golden horizon line with left-to-right flowing particles and rising embers.
 * 6. Dim-to-bright pulsing "2027" with emitted sparkle particles and glowing underline.
 * 7. Dim-to-bright breathing golden borders around all 4 countdown tiles.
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

    // Continuous 0..1 loop for particle streams, tree spiral light & horizon flow
    val flowPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "flow_phase"
    )

    // Smooth dim <-> bright breathing for countdown borders, 2027 & firework glow
    val pulseGlow by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_glow"
    )

    // Faster firework blast cycle driving bauble light reflections
    val blastPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blast_phase"
    )

    // Gentle rotating / rocking crown animation above "Happy"
    val crownRotation by infiniteTransition.animateFloat(
        initialValue = -22f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "crown_rotation"
    )

    // Sharp peak intensity when firework bursts so hanging golden balls reflect the flash
    val blastFlash = remember(blastPhase) {
        val peak = sin(blastPhase * PI).toFloat().coerceIn(0f, 1f)
        peak * peak
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Transparent Box so underlying FestiveFireworksLayer bursts glow right through!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Transparent)
        ) {
            // Animated fireworks, ornaments, spiraling Christmas tree, embers & rising particles
            TransparentNewYearBackdrop(
                flowPhase = flowPhase,
                pulseGlow = pulseGlow,
                blastFlash = blastFlash,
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
                            .background(GoldMid.copy(alpha = 0.28f + 0.32f * pulseGlow))
                    )

                    // Center: Rotating Crown + Happy New Year + Live countdown / Celebration badge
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
                                    .size(17.dp)
                                    .rotate(crownRotation)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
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
                                    pulseGlow = pulseGlow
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
                                    CountdownTile(countdown.days, "Days", pulseGlow)
                                    CountdownColon(pulseGlow)
                                    CountdownTile(countdown.hours, "Hours", pulseGlow)
                                    CountdownColon(pulseGlow)
                                    CountdownTile(countdown.minutes, "Min", pulseGlow)
                                    CountdownColon(pulseGlow)
                                    CountdownTile(countdown.seconds, "Sec", pulseGlow)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Bottom row: pulsing 2027 with particle emitter + glowing line + compact action pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlowingYearBadge(
                        year = countdown.targetYear,
                        pulseGlow = pulseGlow,
                        flowPhase = flowPhase
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FestiveActionPill(
                            icon = Icons.Outlined.AutoAwesome,
                            contentDescription = "What's New",
                            pulseGlow = pulseGlow,
                            onClick = onWhatsNewClick
                        )
                        FestiveActionPill(
                            icon = if (isCheckingUpdate) Icons.Rounded.CheckCircle else Icons.Rounded.SystemUpdate,
                            contentDescription = "Check for updates",
                            pulseGlow = pulseGlow,
                            onClick = onCheckUpdateClick
                        )
                        FestiveActionPill(
                            icon = Icons.Rounded.Palette,
                            contentDescription = "Appearance",
                            pulseGlow = pulseGlow,
                            onClick = onAppearanceClick
                        )
                    }
                }
            }

            // Bottom golden glowing horizon line with left-to-right flowing particles & upward embers
            GoldenHorizonParticleLine(
                flowPhase = flowPhase,
                pulseGlow = pulseGlow,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun GlowingYearBadge(
    year: Int,
    pulseGlow: Float,
    flowPhase: Float
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
    ) {
        // Particles radiating upward & outward from 2027 + glowing base line
        Canvas(
            modifier = Modifier
                .width(68.dp)
                .height(28.dp)
        ) {
            val w = size.width
            val h = size.height

            // Soft radial glow behind 2027 synced to dim <-> bright pulse
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        GoldLight.copy(alpha = 0.28f * pulseGlow),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.45f),
                    radius = w * 0.55f
                ),
                radius = w * 0.55f,
                center = Offset(w * 0.5f, h * 0.45f)
            )

            // Emitted sparkle particles rising from 2027
            val particleCount = 7
            for (i in 0 until particleCount) {
                val t = (flowPhase + i * (1f / particleCount)) % 1f
                val px = w * (0.12f + 0.76f * (i.toFloat() / (particleCount - 1))) +
                    sin((t * 2f * PI + i).toDouble()).toFloat() * 5f
                val py = h * (0.78f - t * 0.85f)
                val alpha = (1f - t) * pulseGlow * 0.9f
                drawCircle(
                    color = GoldLight.copy(alpha = alpha),
                    radius = 1.8f + (1f - t) * 1.4f,
                    center = Offset(px, py)
                )
            }

            // Glowing golden line directly under 2027
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        GoldLight.copy(alpha = 0.4f + 0.6f * pulseGlow),
                        GoldMid.copy(alpha = 0.4f + 0.6f * pulseGlow),
                        Color.Transparent
                    )
                ),
                start = Offset(0f, h - 1.5f),
                end = Offset(w, h - 1.5f),
                strokeWidth = 2.6f,
                cap = StrokeCap.Round
            )
        }

        Text(
            text = year.toString(),
            style = TextStyle(
                brush = Brush.linearGradient(colors = listOf(GoldLight, GoldMid, GoldDeep)),
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp
            ),
            modifier = Modifier.alpha(0.42f + 0.58f * pulseGlow)
        )
    }
}

@Composable
private fun CountdownTile(
    value: Int,
    unit: String,
    pulseGlow: Float
) {
    val formatted = remember(value) {
        String.format(Locale.US, "%02d", value.coerceAtLeast(0))
    }
    val borderAlpha = 0.32f + 0.68f * pulseGlow
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(38.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(CountdownBoxBg)
            .border(1.1.dp, GoldMid.copy(alpha = borderAlpha), RoundedCornerShape(7.dp))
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
            color = GoldLight.copy(alpha = 0.65f + 0.35f * pulseGlow),
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 9.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun CountdownColon(pulseGlow: Float) {
    Text(
        text = ":",
        color = GoldLight.copy(alpha = 0.45f + 0.55f * pulseGlow),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun CelebrationBadge(year: Int, pulseGlow: Float) {
    Surface(
        shape = CircleShape,
        color = CountdownBoxBg,
        border = BorderStroke(
            width = 1.2.dp,
            color = GoldLight.copy(alpha = 0.45f + 0.55f * pulseGlow)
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
    icon: ImageVector,
    contentDescription: String,
    pulseGlow: Float,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.4f))
            .border(0.8.dp, GoldMid.copy(alpha = 0.28f + 0.35f * pulseGlow), CircleShape)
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
private fun TransparentNewYearBackdrop(
    flowPhase: Float,
    pulseGlow: Float,
    blastFlash: Float,
    celebrateBurst: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Left & right ambient golden firework starbursts glowing softly over transparent backdrop
        drawStarburst(
            center = Offset(w * 0.25f, h * 0.28f),
            radius = h * 0.34f * (0.9f + 0.12f * blastFlash),
            rays = 28,
            alpha = (if (celebrateBurst) 0.7f else 0.42f) + 0.28f * blastFlash
        )
        drawStarburst(
            center = Offset(w * 0.78f, h * 0.32f),
            radius = h * 0.26f * (0.88f + 0.12f * pulseGlow),
            rays = 22,
            alpha = (if (celebrateBurst) 0.62f else 0.35f) + 0.22f * (1f - blastFlash)
        )
        if (celebrateBurst) {
            drawStarburst(
                center = Offset(w * 0.53f, h * 0.22f),
                radius = h * 0.32f * (0.86f + 0.14f * pulseGlow),
                rays = 24,
                alpha = 0.55f + 0.25f * pulseGlow
            )
        }

        // Top-left hanging golden ornament balls reflecting firework blast light
        drawReflectiveOrnament(
            x = w * 0.045f,
            stringEndY = h * 0.22f,
            radius = 9f,
            blastFlash = blastFlash
        )
        drawReflectiveOrnament(
            x = w * 0.11f,
            stringEndY = h * 0.31f,
            radius = 12f,
            blastFlash = blastFlash
        )
        drawReflectiveOrnament(
            x = w * 0.175f,
            stringEndY = h * 0.19f,
            radius = 7.5f,
            blastFlash = blastFlash
        )

        // Right-side Christmas pine tree with light spiraling upward around the tree to the star
        drawSpiralingChristmasTree(
            centerX = w * 0.92f,
            topY = h * 0.18f,
            bottomY = h * 0.88f,
            halfWidth = 30f,
            flowPhase = flowPhase,
            pulseGlow = pulseGlow
        )

        // Soft floating golden sparkles
        val sparkles = listOf(
            Offset(w * 0.2f, h * 0.6f),
            Offset(w * 0.42f, h * 0.17f),
            Offset(w * 0.64f, h * 0.2f),
            Offset(w * 0.84f, h * 0.22f),
            Offset(w * 0.35f, h * 0.74f)
        )
        sparkles.forEachIndexed { idx, pt ->
            val p = (0.35f + 0.65f * sin((flowPhase * 2f * PI + idx * 1.1).toDouble()).toFloat().coerceAtLeast(0f))
            drawCircle(
                color = GoldLight.copy(alpha = 0.6f * p),
                radius = 1.8f + 1.5f * p,
                center = pt
            )
        }
    }
}

private fun DrawScope.drawReflectiveOrnament(
    x: Float,
    stringEndY: Float,
    radius: Float,
    blastFlash: Float
) {
    // Hanging string from top edge
    drawLine(
        color = GoldMid.copy(alpha = 0.55f),
        start = Offset(x, 0f),
        end = Offset(x, stringEndY - radius),
        strokeWidth = 1.2f
    )

    val center = Offset(x, stringEndY)

    // Blast light reflection halo around the ball
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                GoldLight.copy(alpha = 0.45f * blastFlash),
                Color.Transparent
            ),
            center = center,
            radius = radius * 2.2f
        ),
        radius = radius * 2.2f,
        center = center
    )

    // Metallic golden sphere
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                GoldLight.copy(alpha = 0.7f + 0.3f * blastFlash),
                GoldMid.copy(alpha = 0.85f),
                GoldDeep.copy(alpha = 0.9f)
            ),
            center = Offset(x + radius * 0.3f, stringEndY - radius * 0.25f),
            radius = radius * 1.4f
        ),
        radius = radius,
        center = center
    )

    // Specular glint on the side facing the firework blast
    drawCircle(
        color = Color.White.copy(alpha = 0.25f + 0.7f * blastFlash),
        radius = radius * 0.28f,
        center = Offset(x + radius * 0.34f, stringEndY - radius * 0.28f)
    )
}

private fun DrawScope.drawSpiralingChristmasTree(
    centerX: Float,
    topY: Float,
    bottomY: Float,
    halfWidth: Float,
    flowPhase: Float,
    pulseGlow: Float
) {
    val treeHeight = bottomY - topY

    // Tree outline silhouette (3 tiers)
    val treePath = Path().apply {
        moveTo(centerX, topY)
        lineTo(centerX - halfWidth * 0.55f, topY + treeHeight * 0.32f)
        lineTo(centerX - halfWidth * 0.28f, topY + treeHeight * 0.32f)
        lineTo(centerX - halfWidth * 0.8f, topY + treeHeight * 0.65f)
        lineTo(centerX - halfWidth * 0.4f, topY + treeHeight * 0.65f)
        lineTo(centerX - halfWidth, bottomY)
        lineTo(centerX + halfWidth, bottomY)
        lineTo(centerX + halfWidth * 0.4f, topY + treeHeight * 0.65f)
        lineTo(centerX + halfWidth * 0.8f, topY + treeHeight * 0.65f)
        lineTo(centerX + halfWidth * 0.28f, topY + treeHeight * 0.32f)
        lineTo(centerX + halfWidth * 0.55f, topY + treeHeight * 0.32f)
        close()
    }
    drawPath(
        path = treePath,
        color = GoldMid.copy(alpha = 0.35f + 0.15f * pulseGlow),
        style = Stroke(width = 1.5f)
    )

    // Helical spiral path wrapping around the tree from bottom up to the star
    val turns = 3.5
    val spiralPoints = 36
    val spiralPath = Path()
    for (i in 0..spiralPoints) {
        val progress = i.toFloat() / spiralPoints // 0 = bottom, 1 = top star
        val y = bottomY - progress * treeHeight
        val radiusAtY = halfWidth * (1f - progress) * 0.9f
        val x = centerX + sin(progress * turns * 2.0 * PI).toFloat() * radiusAtY
        if (i == 0) spiralPath.moveTo(x, y) else spiralPath.lineTo(x, y)
    }
    drawPath(
        path = spiralPath,
        color = GoldMid.copy(alpha = 0.22f),
        style = Stroke(width = 1.2f)
    )

    // Moving bright light trail climbing around the tree toward the star
    val trailDots = 6
    for (d in 0 until trailDots) {
        val p = (flowPhase - d * 0.032f + 1f) % 1f
        val y = bottomY - p * treeHeight
        val radiusAtY = halfWidth * (1f - p) * 0.9f
        val x = centerX + sin(p * turns * 2.0 * PI).toFloat() * radiusAtY
        val intensity = 1f - d.toFloat() / trailDots
        drawCircle(
            color = GoldLight.copy(alpha = 0.95f * intensity),
            radius = 2.2f + 2.4f * intensity,
            center = Offset(x, y)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.7f * intensity),
            radius = 1.1f + 0.8f * intensity,
            center = Offset(x, y)
        )
    }

    // Star at the top glows brighter right as the spiraling light reaches the apex
    val arrivalBoost = ((flowPhase - 0.82f) / 0.18f).coerceIn(0f, 1f)
    val starCenter = Offset(centerX, topY - 4f)
    val starGlowRadius = 10f + 10f * arrivalBoost + 4f * pulseGlow
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                GoldLight.copy(alpha = 0.55f + 0.45f * arrivalBoost),
                Color.Transparent
            ),
            center = starCenter,
            radius = starGlowRadius
        ),
        radius = starGlowRadius,
        center = starCenter
    )
    drawFivePointStar(
        center = starCenter,
        outerRadius = 5.5f + 2.2f * arrivalBoost,
        innerRadius = 2.5f + 0.9f * arrivalBoost,
        color = Color.White.copy(alpha = 0.85f + 0.15f * arrivalBoost)
    )
}

private fun DrawScope.drawFivePointStar(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color
) {
    val path = Path()
    for (i in 0 until 10) {
        val angle = (-PI / 2.0) + i * (PI / 5.0)
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color)
}

@Composable
private fun GoldenHorizonParticleLine(
    flowPhase: Float,
    pulseGlow: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val yLine = size.height - 2f

        // Base glowing golden horizon line
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    GoldDeep.copy(alpha = 0.2f),
                    GoldLight.copy(alpha = 0.45f + 0.45f * pulseGlow),
                    GoldMid.copy(alpha = 0.4f + 0.4f * pulseGlow),
                    GoldDeep.copy(alpha = 0.2f)
                )
            ),
            start = Offset(0f, yLine),
            end = Offset(w, yLine),
            strokeWidth = 2.5f
        )

        // Bright particles gliding continuously left -> right along the golden line
        val flowCount = 12
        for (i in 0 until flowCount) {
            val t = (flowPhase + i.toFloat() / flowCount) % 1f
            val x = t * w
            val edgeFade = sin(t * PI).toFloat().coerceIn(0f, 1f)
            drawCircle(
                color = GoldLight.copy(alpha = 0.85f * edgeFade),
                radius = 2f + 1.8f * edgeFade,
                center = Offset(x, yLine)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.65f * edgeFade),
                radius = 1.1f,
                center = Offset(x, yLine)
            )
        }

        // Small golden ember particles rising gently upward from the horizon line
        val risingCount = 14
        for (i in 0 until risingCount) {
            val seed = (i * 0.137f) % 1f
            val t = (flowPhase * 1.4f + seed) % 1f
            val baseX = ((i.toFloat() + 0.5f) / risingCount) * w
            val sway = sin((t * 2f * PI + i).toDouble()).toFloat() * 6f
            val py = yLine - t * (size.height - 2f)
            val alpha = (1f - t) * (0.4f + 0.5f * pulseGlow)
            drawCircle(
                color = GoldLight.copy(alpha = alpha),
                radius = 1.1f + (1f - t) * 1.2f,
                center = Offset(baseX + sway, py)
            )
        }
    }
}

private fun DrawScope.drawStarburst(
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
                    GoldMid.copy(alpha = alpha * 0.5f),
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
