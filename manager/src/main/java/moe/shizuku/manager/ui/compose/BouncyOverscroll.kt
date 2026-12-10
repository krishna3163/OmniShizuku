package moe.shizuku.manager.ui.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

private val MaxOverscrollDp = 76.dp

/**
 * Spring-based [OverscrollFactory] that produces a subtle bouncy rubber-band translation when
 * vertical scrollables reach their top or bottom bounds.
 */
internal class BouncyOverscrollFactory(
    private val scope: CoroutineScope,
    private val maxOverscrollPx: Float,
) : OverscrollFactory {

    override fun createOverscrollEffect(): OverscrollEffect =
        BouncyOverscrollEffect(scope, maxOverscrollPx)

    override fun equals(other: Any?): Boolean =
        other is BouncyOverscrollFactory &&
            scope === other.scope &&
            maxOverscrollPx == other.maxOverscrollPx

    override fun hashCode(): Int = 31 * scope.hashCode() + maxOverscrollPx.hashCode()
}

@Composable
internal fun rememberBouncyOverscrollFactory(): OverscrollFactory {
    val scope = rememberCoroutineScope()
    val maxPx = with(LocalDensity.current) { MaxOverscrollDp.toPx() }
    return remember(scope, maxPx) { BouncyOverscrollFactory(scope, maxPx) }
}

private class BouncyOverscrollEffect(
    private val scope: CoroutineScope,
    private val maxOverscrollPx: Float,
) : OverscrollEffect {

    private val overscrollY = Animatable(0f)

    override val isInProgress: Boolean
        get() = abs(overscrollY.value) > 0.5f

    override val node: DelegatableNode = object : Modifier.Node(), LayoutModifierNode {
        override fun MeasureScope.measure(
            measurable: Measurable,
            constraints: Constraints,
        ): MeasureResult {
            val placeable = measurable.measure(constraints)
            return layout(placeable.width, placeable.height) {
                placeable.placeRelativeWithLayer(0, 0) {
                    val shift = overscrollY.value
                    if (shift != 0f) {
                        translationY = shift
                    }
                }
            }
        }
    }

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        val current = overscrollY.value
        var consumedByPullBack = Offset.Zero
        var remaining = delta

        // Pull back existing overscroll before letting the list scroll again.
        if (current != 0f && delta.y != 0f && sign(current) != sign(delta.y)) {
            val next = current + delta.y * 0.65f
            val updated = if (sign(next) != sign(current)) 0f else next
            val deltaConsumedY = (updated - current) / 0.65f
            scope.launch { overscrollY.snapTo(updated) }
            consumedByPullBack = Offset(0f, deltaConsumedY)
            remaining = Offset(delta.x, delta.y - deltaConsumedY)
        }

        val consumedByChild = performScroll(remaining)
        val leftoverY = remaining.y - consumedByChild.y

        if (leftoverY != 0f && source == NestedScrollSource.UserInput) {
            val existing = overscrollY.value
            val fraction = (1f - (abs(existing) / maxOverscrollPx).coerceIn(0f, 1f))
            val added = leftoverY * (0.12f + 0.36f * fraction)
            val clamped = (existing + added).coerceIn(-maxOverscrollPx, maxOverscrollPx)
            scope.launch { overscrollY.snapTo(clamped) }
            return consumedByPullBack + consumedByChild + Offset(0f, leftoverY)
        }

        return consumedByPullBack + consumedByChild
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        val consumedByChild = performFling(velocity)
        val leftoverVelY = velocity.y - consumedByChild.y
        if (abs(leftoverVelY) > 120f) {
            val impulse = (leftoverVelY * 0.014f).coerceIn(-maxOverscrollPx * 0.7f, maxOverscrollPx * 0.7f)
            val targetPeak = (overscrollY.value + impulse).coerceIn(-maxOverscrollPx, maxOverscrollPx)
            overscrollY.animateTo(
                targetValue = targetPeak,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessHigh
                )
            )
        }
        if (overscrollY.value != 0f) {
            overscrollY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }
}
