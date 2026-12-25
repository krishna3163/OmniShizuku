// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.compose

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * Shared ColorOS-inspired sliding pill motion constants and reusable helpers.
 * Respects Android's system-level reduced-motion setting (`ANIMATOR_DURATION_SCALE == 0`).
 */
object SlidingPillMotion {
    const val STANDARD_DURATION_MS = 280
    const val INDICATOR_DOT_DURATION_MS = 240
    const val SPRING_DAMPING = 0.82f
    const val SPRING_STIFFNESS = 420f

    fun floatSpec(reducedMotion: Boolean): AnimationSpec<Float> =
        if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = SPRING_DAMPING,
                stiffness = SPRING_STIFFNESS
            )
        }

    fun dotAlphaSpec(reducedMotion: Boolean): AnimationSpec<Float> =
        if (reducedMotion) snap() else tween(durationMillis = INDICATOR_DOT_DURATION_MS)
}

/**
 * State holder tracking bounds of pill items inside a horizontal container so the active
 * pill highlight smoothly slides in both directions across rapid taps without flicker.
 */
class SlidingPillState internal constructor() {
    internal val itemBounds = mutableStateMapOf<Int, Rect>()

    fun recordBounds(index: Int, rect: Rect) {
        itemBounds[index] = rect
    }

    fun boundsFor(index: Int): Rect? = itemBounds[index]
}

@Composable
fun rememberSlidingPillState(): SlidingPillState = remember { SlidingPillState() }

/**
 * Reusable modifier that tracks an item's bounds inside a [SlidingPillRow].
 */
fun Modifier.slidingPillItem(
    state: SlidingPillState,
    index: Int
): Modifier = this.onGloballyPositioned { coords ->
    state.recordBounds(index, coords.boundsInParent())
}

/**
 * Reusable horizontal container for chips, segmented selectors, sort/filter pills, theme options,
 * and toggle-style pill groups. Draws a single continuously sliding pill highlight behind the
 * active item instead of duplicating indicators or using fade-only transitions.
 */
@Composable
fun SlidingPillRow(
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    state: SlidingPillState = rememberSlidingPillState(),
    pillColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    showIndicatorDot: Boolean = false,
    indicatorDotColor: Color = MaterialTheme.colorScheme.primary,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable RowScope.(SlidingPillState) -> Unit
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val targetRect = state.boundsFor(selectedIndex)
    val hasValidTarget = targetRect != null && targetRect.width > 0f

    val animatedX by animateFloatAsState(
        targetValue = targetRect?.left ?: 0f,
        animationSpec = SlidingPillMotion.floatSpec(reducedMotion),
        label = "slidingPillX"
    )
    val animatedWidth by animateFloatAsState(
        targetValue = targetRect?.width ?: 0f,
        animationSpec = SlidingPillMotion.floatSpec(reducedMotion),
        label = "slidingPillWidth"
    )
    val animatedCenterX by animateFloatAsState(
        targetValue = targetRect?.center?.x ?: 0f,
        animationSpec = SlidingPillMotion.floatSpec(reducedMotion),
        label = "slidingPillCenterX"
    )
    val animatedAlpha by animateFloatAsState(
        targetValue = if (hasValidTarget) 1f else 0f,
        animationSpec = SlidingPillMotion.dotAlphaSpec(reducedMotion),
        label = "slidingPillAlpha"
    )

    Box(modifier = modifier) {
        Row(
            modifier = Modifier.drawWithContent {
                if (animatedWidth > 0f && animatedAlpha > 0f) {
                    val pillTop = targetRect?.top ?: 0f
                    val pillHeight = targetRect?.height ?: size.height
                    drawRoundRect(
                        color = pillColor.copy(alpha = pillColor.alpha * animatedAlpha),
                        topLeft = Offset(animatedX, pillTop),
                        size = Size(animatedWidth, pillHeight),
                        cornerRadius = CornerRadius(pillHeight / 2f)
                    )
                    if (showIndicatorDot) {
                        val dotRadius = 2.5f * density
                        drawCircle(
                            color = indicatorDotColor.copy(alpha = indicatorDotColor.alpha * animatedAlpha),
                            radius = dotRadius,
                            center = Offset(animatedCenterX, size.height - dotRadius - 2f * density)
                        )
                    }
                }
                drawContent()
            },
            verticalAlignment = verticalAlignment
        ) {
            content(state)
        }
    }
}
