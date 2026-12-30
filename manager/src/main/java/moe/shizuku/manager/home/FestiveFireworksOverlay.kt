package moe.shizuku.manager.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val FestivePalette = listOf(
    Color(0xFFFFD54F), // Gold
    Color(0xFFFF5252), // Warm Red
    Color(0xFF448AFF), // Electric Blue
    Color(0xFF18FFFF), // Cyan
    Color(0xFFE040FB), // Violet
    Color(0xFFFFAB40), // Amber
    Color(0xFFFF4081), // Festive Pink
)

private class FireworkRocket(
    var startXFrac: Float,
    var targetXFrac: Float,
    var targetYFrac: Float,
    var currentXFrac: Float,
    var currentYFrac: Float,
    var velocityY: Float, // fraction of height per second (negative = moving up)
    var color: Color,
    var secondaryColor: Color,
    var exploded: Boolean = false,
)

private class FireworkSpark(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var color: Color,
    var life: Float,
    var maxLife: Float,
    var size: Float,
    var twinklePhase: Float,
)

private class FireworkFlash(
    var x: Float,
    var y: Float,
    var color: Color,
    var life: Float,
    var maxLife: Float,
    var maxRadius: Float,
)

/**
 * Full-screen background fireworks layer for the Home screen.
 * Rockets launch from behind the bottom navigation bar, rise behind the scrollable cards,
 * and burst right behind the Home TopAppBar (app logo, name, version, and action icons).
 */
@Composable
fun FestiveFireworksLayer(
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return

    val density = LocalDensity.current
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val topBarHeightPx = with(density) { 64.dp.toPx() }
    val trailLengthPx = with(density) { 46.dp.toPx() }
    val gravityPx = with(density) { 115.dp.toPx() }

    val frameTick = remember { mutableLongStateOf(0L) }
    val rockets = remember { ArrayList<FireworkRocket>(4) }
    val sparks = remember { ArrayList<FireworkSpark>(160) }
    val flashes = remember { ArrayList<FireworkFlash>(6) }
    val random = remember { Random(System.currentTimeMillis()) }

    val lastWidth = remember { floatArrayOf(0f) }
    val lastHeight = remember { floatArrayOf(0f) }

    LaunchedEffect(enabled) {
        rockets.clear()
        sparks.clear()
        flashes.clear()
        var lastNanos = 0L
        var nextSpawnIn = 0.2f

        fun spawnRocket() {
            if (rockets.size >= 3) return
            // Bias slightly toward left (logo/title/version) and right (What's New / Update / Theme)
            val targetXFrac = when (random.nextInt(3)) {
                0 -> random.nextFloat() * 0.26f + 0.08f
                1 -> random.nextFloat() * 0.28f + 0.64f
                else -> random.nextFloat() * 0.26f + 0.36f
            }
            val startXFrac = (targetXFrac + (random.nextFloat() - 0.5f) * 0.14f).coerceIn(0.08f, 0.92f)
            val c1 = FestivePalette[random.nextInt(FestivePalette.size)]
            val c2 = FestivePalette[random.nextInt(FestivePalette.size)]
            val targetYFrac = if (lastHeight[0] > 0f) {
                val minY = (statusBarTopPx + topBarHeightPx * 0.22f) / lastHeight[0]
                val maxY = (statusBarTopPx + topBarHeightPx * 0.92f) / lastHeight[0]
                (minY + random.nextFloat() * (maxY - minY)).coerceIn(0.03f, 0.16f)
            } else {
                0.045f + random.nextFloat() * 0.06f
            }
            rockets.add(
                FireworkRocket(
                    startXFrac = startXFrac,
                    targetXFrac = targetXFrac,
                    targetYFrac = targetYFrac,
                    currentXFrac = startXFrac,
                    currentYFrac = 0.96f,
                    velocityY = -(0.68f + random.nextFloat() * 0.24f),
                    color = c1,
                    secondaryColor = c2,
                )
            )
        }

        fun explodeRocket(rocket: FireworkRocket, w: Float, h: Float) {
            val bx = rocket.currentXFrac * w
            val by = rocket.currentYFrac * h
            val count = 28 + random.nextInt(14)
            val maxSpeed = with(density) { (78f + random.nextFloat() * 44f).dp.toPx() }
            for (i in 0 until count) {
                val angle = (2.0 * PI * i / count) + (random.nextFloat() - 0.5f) * 0.22
                val ringFactor = if (i % 3 == 0) 0.52f else 1f
                val speed = maxSpeed * ringFactor * (0.72f + random.nextFloat() * 0.48f)
                val sparkColor = if (random.nextFloat() < 0.72f) rocket.color else rocket.secondaryColor
                val life = 0.95f + random.nextFloat() * 0.65f
                sparks.add(
                    FireworkSpark(
                        x = bx,
                        y = by,
                        vx = (cos(angle) * speed).toFloat(),
                        vy = (sin(angle) * speed).toFloat(),
                        color = sparkColor,
                        life = life,
                        maxLife = life,
                        size = with(density) { (1.8f + random.nextFloat() * 1.9f).dp.toPx() },
                        twinklePhase = random.nextFloat() * (2f * PI.toFloat()),
                    )
                )
            }
            flashes.add(
                FireworkFlash(
                    x = bx,
                    y = by,
                    color = rocket.color,
                    life = 0.42f,
                    maxLife = 0.42f,
                    maxRadius = with(density) { (58f + random.nextFloat() * 24f).dp.toPx() },
                )
            )
        }

        while (true) {
            val now = withFrameNanos { it }
            if (lastNanos == 0L) {
                lastNanos = now
                continue
            }
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = now

            val w = lastWidth[0]
            val h = lastHeight[0]
            if (w > 0f && h > 0f) {
                nextSpawnIn -= dt
                if (nextSpawnIn <= 0f) {
                    spawnRocket()
                    // Occasional double-burst volley
                    if (random.nextFloat() < 0.35f) {
                        spawnRocket()
                    }
                    nextSpawnIn = 1.05f + random.nextFloat() * 1.35f
                }

                // Update rockets
                var ri = rockets.size - 1
                while (ri >= 0) {
                    val r = rockets[ri]
                    val totalDist = (0.96f - r.targetYFrac).coerceAtLeast(0.1f)
                    val progress = ((0.96f - r.currentYFrac) / totalDist).coerceIn(0f, 1f)
                    r.currentYFrac += r.velocityY * dt
                    r.currentXFrac = r.startXFrac + (r.targetXFrac - r.startXFrac) * progress
                    if (r.currentYFrac <= r.targetYFrac) {
                        r.currentYFrac = r.targetYFrac
                        explodeRocket(r, w, h)
                        rockets.removeAt(ri)
                    }
                    ri--
                }

                // Update sparks
                var si = sparks.size - 1
                val drag = (1f - 1.65f * dt).coerceIn(0.85f, 1f)
                while (si >= 0) {
                    val s = sparks[si]
                    s.life -= dt
                    if (s.life <= 0f) {
                        sparks.removeAt(si)
                    } else {
                        s.vx *= drag
                        s.vy = s.vy * drag + gravityPx * dt
                        s.x += s.vx * dt
                        s.y += s.vy * dt
                    }
                    si--
                }

                // Update burst bloom flashes
                var fi = flashes.size - 1
                while (fi >= 0) {
                    val f = flashes[fi]
                    f.life -= dt
                    if (f.life <= 0f) {
                        flashes.removeAt(fi)
                    }
                    fi--
                }
            }

            frameTick.longValue = now
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Read tick so Compose redraws every frame
        val tick = frameTick.longValue
        val w = size.width
        val h = size.height
        lastWidth[0] = w
        lastHeight[0] = h
        if (w <= 0f || h <= 0f) return@Canvas

        val timeSec = (tick / 1_000_000_000.0).toFloat()

        // 1. Soft radial bloom behind bursts
        for (i in flashes.indices) {
            val f = flashes[i]
            val t = (1f - (f.life / f.maxLife)).coerceIn(0f, 1f)
            val radius = f.maxRadius * (0.35f + 0.65f * t)
            val alpha = (1f - t) * (1f - t) * 0.42f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(f.color.copy(alpha = alpha), Color.Transparent),
                    center = Offset(f.x, f.y),
                    radius = radius,
                ),
                radius = radius,
                center = Offset(f.x, f.y),
            )
        }

        // 2. Rising rocket heads + glowing vertical trails
        for (i in rockets.indices) {
            val r = rockets[i]
            val hx = r.currentXFrac * w
            val hy = r.currentYFrac * h
            val tailEnd = Offset(hx, (hy + trailLengthPx).coerceAtMost(h))
            val head = Offset(hx, hy)

            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(r.color.copy(alpha = 0.92f), Color.Transparent),
                    start = head,
                    end = tailEnd,
                ),
                start = head,
                end = tailEnd,
                strokeWidth = 5f,
                cap = StrokeCap.Round,
            )
            // Bright rocket core
            drawCircle(
                color = Color.White.copy(alpha = 0.95f),
                radius = 4.2f,
                center = head,
            )
            drawCircle(
                color = r.color.copy(alpha = 0.45f),
                radius = 10f,
                center = head,
            )
        }

        // 3. Burst sparks with soft tail and twinkle
        for (i in sparks.indices) {
            val s = sparks[i]
            val normLife = (s.life / s.maxLife).coerceIn(0f, 1f)
            val twinkle = if (normLife < 0.45f) {
                0.55f + 0.45f * sin(timeSec * 22f + s.twinklePhase)
            } else {
                1f
            }
            val alpha = (normLife * twinkle).coerceIn(0f, 1f)
            val tailFactor = 0.065f
            val tx = s.x - s.vx * tailFactor
            val ty = s.y - s.vy * tailFactor

            drawLine(
                color = s.color.copy(alpha = alpha * 0.65f),
                start = Offset(s.x, s.y),
                end = Offset(tx, ty),
                strokeWidth = s.size * 0.85f,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = s.color.copy(alpha = alpha),
                radius = s.size * (0.45f + 0.55f * normLife),
                center = Offset(s.x, s.y),
            )
            if (normLife > 0.65f) {
                drawCircle(
                    color = Color.White.copy(alpha = (normLife - 0.65f) * 1.8f),
                    radius = s.size * 0.45f,
                    center = Offset(s.x, s.y),
                )
            }
        }
    }
}
