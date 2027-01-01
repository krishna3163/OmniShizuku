package moe.shizuku.manager.labs.toolbox

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive full-screen utilities from newui.zip:
 * - Screen Lab (6-in-1: Dead pixels, Burn-in, Color steps, Touch grid, Wake stuck pixel, 30s Wipe)
 * - Calibrated cm/inch Ruler
 * - Drifting OLED Night Clock
 * - Full-screen Soft Screen Lamp
 */
@Composable
fun ScreenLabFullScreenTest(
    testId: String,
    onClose: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        when (testId) {
            "dead_pixels" -> {
                val colors = listOf(Color.Red, Color.Green, Color.Blue, Color.White, Color.Black, Color.Yellow, Color.Cyan, Color.Magenta)
                var idx by remember { mutableIntStateOf(0) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors[idx % colors.size])
                        .clickable { idx++ },
                )
            }
            "burn_in" -> {
                val grays = listOf(Color(0xFF1A1A1A), Color(0xFF333333), Color(0xFF555555), Color(0xFF808080), Color(0xFFAAAAAA))
                var idx by remember { mutableIntStateOf(1) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(grays[idx % grays.size])
                        .clickable { idx++ },
                )
            }
            "color_steps" -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    listOf(Color.Red, Color.Green, Color.Blue, Color.White).forEach { c ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(Brush.horizontalGradient(listOf(Color.Black, c)))
                        )
                    }
                }
            }
            "touch_grid" -> {
                val cols = 9
                val rows = 20
                val painted = remember { mutableStateListOf<Int>() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                val c = ((change.position.x / size.width) * cols).toInt().coerceIn(0, cols - 1)
                                val r = ((change.position.y / size.height) * rows).toInt().coerceIn(0, rows - 1)
                                val id = r * cols + c
                                if (id !in painted) painted.add(id)
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { pos ->
                                val c = ((pos.x / size.width) * cols).toInt().coerceIn(0, cols - 1)
                                val r = ((pos.y / size.height) * rows).toInt().coerceIn(0, rows - 1)
                                val id = r * cols + c
                                if (id !in painted) painted.add(id)
                            }
                        },
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cw = size.width / cols
                        val ch = size.height / rows
                        for (r in 0 until rows) {
                            for (c in 0 until cols) {
                                val id = r * cols + c
                                drawRect(
                                    color = if (id in painted) Color(0xFFDADFE6) else Color(0xFF1C1C20),
                                    topLeft = Offset(c * cw + 1f, r * ch + 1f),
                                    size = Size(cw - 2f, ch - 2f),
                                )
                            }
                        }
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.7f),
                        shape = CircleShape,
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Text(
                            text = "${cols * rows - painted.size} squares left",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            "stuck_pixel" -> {
                var offsetX by remember { mutableFloatStateOf(200f) }
                var offsetY by remember { mutableFloatStateOf(300f) }
                var flashIdx by remember { mutableIntStateOf(0) }
                val flashColors = listOf(Color.Red, Color.Green, Color.Blue, Color.Yellow, Color.Magenta, Color.Cyan)
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(45L)
                        flashIdx = (flashIdx + 1) % flashColors.size
                    }
                }
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                            .size(84.dp)
                            .background(flashColors[flashIdx])
                            .pointerInput(Unit) {
                                detectDragGestures { change, drag ->
                                    change.consume()
                                    offsetX += drag.x
                                    offsetY += drag.y
                                }
                            },
                    )
                    Text(
                        "Drag over stuck pixel",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp),
                    )
                }
            }
            "wipe" -> {
                var seconds by remember { mutableIntStateOf(30) }
                LaunchedEffect(Unit) {
                    while (seconds > 0) {
                        delay(1000L)
                        seconds--
                    }
                    onClose()
                }
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$seconds", color = Color(0xFF9CA3AF), fontSize = 54.sp, fontWeight = FontWeight.Bold)
                        Text("Wipe away. Touches are ignored.", color = Color(0xFF6B7280), fontSize = 13.sp)
                    }
                }
            }
        }

        // Close button (hidden during Wipe countdown so accidental wipe doesn't exit)
        if (testId != "wipe") {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape),
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Color.White)
            }
        }
    }
}

@Composable
fun CalibratedRulerOverlay(
    scalePercent: Float = 100f,
    inches: Boolean = false,
    onClose: () -> Unit,
) {
    val density = LocalDensity.current
    val pxPerMm = remember(density, scalePercent) {
        (density.density * 160f / 25.4f) * (scalePercent / 100f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        Canvas(modifier = Modifier.fillMaxHeight().width(140.dp)) {
            val stepPx = if (inches) pxPerMm * 25.4f / 16f else pxPerMm
            val majorEvery = if (inches) 16 else 10
            var idx = 0
            var y = 24f
            while (y < size.height - 24f) {
                val isMajor = idx % majorEvery == 0
                val isHalf = idx % (majorEvery / 2) == 0
                val lineW = when {
                    isMajor -> 78f
                    isHalf -> 50f
                    else -> 28f
                }
                drawLine(
                    color = Color.White.copy(alpha = if (isMajor) 0.95f else 0.55f),
                    start = Offset(0f, y),
                    end = Offset(lineW, y),
                    strokeWidth = if (isMajor) 3f else 1.5f,
                )
                y += stepPx
                idx++
            }
        }
        Text(
            text = if (inches) "Inches (${scalePercent.toInt()}%)" else "Centimeters (${scalePercent.toInt()}%)",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center).padding(start = 60.dp),
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).background(ToolboxPalette.CardSurface, CircleShape),
        ) {
            Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Color.White)
        }
    }
}

@Composable
fun NightClockFullScreen(
    onClose: () -> Unit,
) {
    var timeText by remember { mutableStateOf("") }
    var shiftY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        var dir = 1f
        while (true) {
            timeText = fmt.format(Date())
            shiftY += dir * 6f
            if (shiftY > 60f || shiftY < -60f) dir = -dir
            delay(15_000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = timeText,
            color = Color(0xFFD97706).copy(alpha = 0.72f),
            fontSize = 86.sp,
            fontWeight = FontWeight.Light,
            modifier = Modifier.offset { IntOffset(0, shiftY.roundToInt()) },
        )
    }
}

@Composable
fun ScreenLampFullScreen(
    lampColor: Color = Color(0xFFFFD8A8),
    onClose: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lampColor)
            .clickable(onClick = onClose),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            color = Color.Black.copy(alpha = 0.25f),
            shape = CircleShape,
            modifier = Modifier.padding(bottom = 32.dp),
        ) {
            Text("Tap anywhere to close", color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        }
    }
}
