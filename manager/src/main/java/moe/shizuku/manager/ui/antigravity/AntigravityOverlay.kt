package moe.shizuku.manager.ui.antigravity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.isActive
import moe.shizuku.manager.R

/**
 * One thing that floats when gravity is off: the name and icon of an app section, in the colours
 * it has on the tab bar, so the field is made of the app's own furniture rather than of anonymous
 * dots.
 */
data class AntigravityMote(
    val label: String,
    val icon: ImageVector,
    val container: Color,
    val content: Color
)

/**
 * Whether the app is weightless.
 *
 * Kept beside the field rather than in the tab bar because the tab bar leaves the composition
 * whenever a detail screen opens, and the mode should not be cancelled by something as ordinary
 * as opening the log. A detail screen simply has nothing to float, so the field is not drawn
 * there - and nothing underneath it was ever moved, so closing the detail lands on the layout as
 * it always was.
 */
object AntigravityMode {
    var enabled by mutableStateOf(false)
        private set

    fun toggle() {
        enabled = !enabled
    }

    fun disable() {
        enabled = false
    }
}

/**
 * The antigravity overlay.
 *
 * Drawn over the current tab, and only over the current tab: it takes the touches that land on
 * it, so a throw cannot also scroll the page behind it, and it holds nothing but one [Canvas], so
 * a frame costs a single draw pass and no layout work at all. Toggling it off removes it from the
 * composition entirely - the loop stops, the state goes, and every screen is exactly where it was,
 * because nothing was moved in the first place.
 */
@Composable
fun AntigravityLayer(
    motes: List<AntigravityMote>,
    modifier: Modifier = Modifier
) {
    val enabled = AntigravityMode.enabled
    AnimatedVisibility(
        visible = enabled,
        modifier = modifier.fillMaxSize(),
        enter = fadeIn(tween(FadeInMs)),
        exit = fadeOut(tween(FadeOutMs))
    ) {
        AntigravityField(motes)
    }
}

private const val FadeInMs = 260
private const val FadeOutMs = 160

@Composable
private fun AntigravityField(motes: List<AntigravityMote>) {
    val density = LocalDensity.current
    val engine = remember { AntigravityEngine() }
    // Read inside the draw lambda rather than in the body: bumping a state the body reads would
    // recompose this tree sixty times a second, and the bodies already hold the positions.
    var frame by remember { mutableIntStateOf(0) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var heldIndex by remember { mutableIntStateOf(-1) }
    val bodyRadius = with(density) { OrbSize.toPx() / 2f }
    val iconSize = with(density) { IconSize.toPx() }
    val ringWidth = with(density) { 2.dp.toPx() }
    val ringGap = with(density) { 4.dp.toPx() }
    val labelGap = with(density) { 6.dp.toPx() }

    val painters = motes.map { rememberVectorPainter(it.icon) }
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = MaterialTheme.typography.labelMedium.fontSize,
        fontWeight = MaterialTheme.typography.labelMedium.fontWeight
    )
    val labels = remember(motes, labelStyle) { motes.map { measurer.measure(it.label, labelStyle) } }
    val fieldDescription = stringResource(R.string.antigravity_field_description)

    LaunchedEffect(canvasSize, motes.size) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@LaunchedEffect
        engine.setBounds(canvasSize.width.toFloat(), canvasSize.height.toFloat())
        if (engine.bodies.size != motes.size) {
            engine.populate(motes.size, bodyRadius)
        }
    }

    // One loop for the whole field, driven by the frame clock rather than by a fixed timer: it
    // stops by itself when the window is not drawing (backgrounded, screen off), and the delta
    // between frames is what the physics integrates, so the drift is the same at 60 and 120Hz.
    LaunchedEffect(engine) {
        var previous = 0L
        while (isActive) {
            withFrameNanos { now ->
                val dt = if (previous == 0L) 0f else (now - previous) / 1_000_000_000f
                previous = now
                engine.step(dt)
                frame++
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = fieldDescription }
                .onSizeChanged { canvasSize = it }
                .pointerInput(engine, motes.size) {
                    val tracker = VelocityTracker()
                    // Handled gesture by gesture rather than with detectDragGestures, because
                    // every touch on the field has to be the field's: a drag detector alone
                    // leaves a plain tap unconsumed, and a tap over an orb then reached the
                    // page underneath and could switch something on.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        heldIndex = engine.startDrag(down.position.x, down.position.y)
                        if (heldIndex >= 0) {
                            tracker.resetTracking()
                            tracker.addPosition(down.uptimeMillis, down.position)
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            if (heldIndex >= 0) {
                                engine.dragTo(change.position.x, change.position.y)
                                tracker.addPosition(change.uptimeMillis, change.position)
                            }
                        }
                        if (heldIndex >= 0) {
                            val velocity = tracker.calculateVelocity()
                            engine.endDrag(velocity.x, velocity.y)
                        } else {
                            engine.endDrag()
                        }
                        heldIndex = -1
                    }
                }
        ) {
            drawField(
                engine = engine,
                motes = motes,
                painters = painters,
                labels = labels,
                heldIndex = heldIndex,
                iconSize = iconSize,
                ringWidth = ringWidth,
                ringGap = ringGap,
                labelGap = labelGap,
                // Passing the counter in is the snapshot read that schedules the next draw.
                frame = frame
            )
        }

        // A way out that is not a gesture: the same switch the bar carries, in words, where a
        // thumb busy throwing something cannot sit on top of it.
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.antigravity_hint),
                    style = MaterialTheme.typography.labelLarge
                )
                TextButton(onClick = { AntigravityMode.disable() }) {
                    Text(stringResource(R.string.antigravity_land))
                }
            }
        }
    }
}

/**
 * Draws the field. [frame] is only read for the ring the held orb carries, which advances with
 * it - and reading it here, inside the draw pass, is what invalidates the canvas next frame.
 */
private fun DrawScope.drawField(
    engine: AntigravityEngine,
    motes: List<AntigravityMote>,
    painters: List<Painter>,
    labels: List<TextLayoutResult>,
    heldIndex: Int,
    iconSize: Float,
    ringWidth: Float,
    ringGap: Float,
    labelGap: Float,
    frame: Int
) {
    engine.bodies.forEachIndexed { index, body ->
        val mote = motes.getOrNull(index) ?: return@forEachIndexed
        val center = Offset(body.x, body.y)
        drawCircle(color = mote.container, radius = body.radius, center = center)
        if (index == heldIndex) {
            // An arc rather than a full ring, so a held orb visibly turns while it is held.
            val radius = body.radius + ringGap
            drawArc(
                color = mote.content,
                startAngle = frame * 1.5f,
                sweepAngle = 250f,
                useCenter = false,
                topLeft = Offset(body.x - radius, body.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = ringWidth)
            )
        }
        translate(left = body.x - iconSize / 2f, top = body.y - iconSize / 2f) {
            with(painters[index]) {
                draw(
                    size = Size(iconSize, iconSize),
                    colorFilter = ColorFilter.tint(mote.content)
                )
            }
        }
        val label = labels.getOrNull(index) ?: return@forEachIndexed
        drawText(
            textLayoutResult = label,
            topLeft = Offset(
                x = body.x - label.size.width / 2f,
                y = body.y + body.radius + labelGap
            )
        )
    }
}

private val OrbSize = 84.dp
private val IconSize = 30.dp
