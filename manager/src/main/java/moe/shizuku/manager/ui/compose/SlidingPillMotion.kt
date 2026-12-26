// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.compose

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp

/**
 * Shared glassmorphism / translucent pill palette modeled after [ExpressiveFloatingNavigationBar]
 * so pill containers, active sliding pills, chips, and badges share one cohesive frosted aesthetic
 * across Light, Dark, Dynamic Color, and AMOLED themes.
 */
object GlassPillDefaults {
    @Composable
    fun isDarkSurface(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    @Composable
    fun containerColor(alpha: Float = 0.80f): Color =
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)

    @Composable
    fun containerBorderColor(alpha: Float = 0.55f): Color =
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = alpha)

    @Composable
    fun containerBorderBrush(): Brush {
        val isDark = isDarkSurface()
        val topSpecular = if (isDark) {
            Color.White.copy(alpha = 0.18f)
        } else {
            Color.White.copy(alpha = 0.72f)
        }
        val bottomOutline = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.42f else 0.50f)
        return Brush.verticalGradient(listOf(topSpecular, bottomOutline))
    }

    @Composable
    fun glassSheenBrush(): Brush {
        val isDark = isDarkSurface()
        val topGlow = if (isDark) {
            Color.White.copy(alpha = 0.06f)
        } else {
            Color.White.copy(alpha = 0.34f)
        }
        return Brush.verticalGradient(listOf(topGlow, Color.Transparent))
    }

    @Composable
    fun activePillColor(useSecondary: Boolean = false, alpha: Float = 0.85f): Color {
        val base = if (useSecondary) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        }
        return base.copy(alpha = alpha)
    }

    @Composable
    fun activePillBorderColor(useSecondary: Boolean = false, alpha: Float = 0.35f): Color {
        val base = if (useSecondary) {
            MaterialTheme.colorScheme.secondary
        } else {
            MaterialTheme.colorScheme.primary
        }
        return base.copy(alpha = alpha)
    }
}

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

    fun trimTo(count: Int) {
        val staleKeys = itemBounds.keys.filter { it >= count }
        staleKeys.forEach { itemBounds.remove(it) }
    }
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
 * and toggle-style pill groups. Draws a single continuously sliding translucent glass pill highlight
 * behind the active item instead of duplicating indicators or using fade-only transitions.
 */
@Composable
fun SlidingPillRow(
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    state: SlidingPillState = rememberSlidingPillState(),
    pillColor: Color = GlassPillDefaults.activePillColor(useSecondary = true),
    pillBorderColor: Color = GlassPillDefaults.activePillBorderColor(useSecondary = true),
    showIndicatorDot: Boolean = false,
    indicatorDotColor: Color = MaterialTheme.colorScheme.primary,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable RowScope.(SlidingPillState) -> Unit
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val targetRect = state.boundsFor(selectedIndex)
    val hasValidTarget = targetRect != null && targetRect.width > 0f

    var hasAnchored by remember { mutableStateOf(false) }
    val positionSpec = if (!hasAnchored || reducedMotion) {
        snap<Float>()
    } else {
        SlidingPillMotion.floatSpec(reducedMotion)
    }
    SideEffect {
        if (hasValidTarget) {
            hasAnchored = true
        }
    }

    val animatedX by animateFloatAsState(
        targetValue = targetRect?.left ?: 0f,
        animationSpec = positionSpec,
        label = "slidingPillX"
    )
    val animatedWidth by animateFloatAsState(
        targetValue = targetRect?.width ?: 0f,
        animationSpec = positionSpec,
        label = "slidingPillWidth"
    )
    val animatedTop by animateFloatAsState(
        targetValue = targetRect?.top ?: 0f,
        animationSpec = positionSpec,
        label = "slidingPillTop"
    )
    val animatedHeight by animateFloatAsState(
        targetValue = targetRect?.height ?: 0f,
        animationSpec = positionSpec,
        label = "slidingPillHeight"
    )
    val animatedCenterX by animateFloatAsState(
        targetValue = targetRect?.center?.x ?: 0f,
        animationSpec = positionSpec,
        label = "slidingPillCenterX"
    )
    val animatedAlpha by animateFloatAsState(
        targetValue = if (hasValidTarget) 1f else 0f,
        animationSpec = SlidingPillMotion.dotAlphaSpec(reducedMotion),
        label = "slidingPillAlpha"
    )

    Box(modifier = modifier, propagateMinConstraints = true) {
        Row(
            modifier = Modifier.drawWithContent {
                if (animatedWidth > 0f && animatedAlpha > 0f) {
                    val pillTop = animatedTop
                    val pillHeight = if (animatedHeight > 0f) animatedHeight else size.height
                    val corner = CornerRadius(pillHeight / 2f)
                    drawRoundRect(
                        color = pillColor.copy(alpha = pillColor.alpha * animatedAlpha),
                        topLeft = Offset(animatedX, pillTop),
                        size = Size(animatedWidth, pillHeight),
                        cornerRadius = corner
                    )
                    if (pillBorderColor.alpha > 0f) {
                        drawRoundRect(
                            color = pillBorderColor.copy(alpha = pillBorderColor.alpha * animatedAlpha),
                            topLeft = Offset(animatedX, pillTop),
                            size = Size(animatedWidth, pillHeight),
                            cornerRadius = corner,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                    if (showIndicatorDot) {
                        val dotRadius = 2.25f * density
                        drawCircle(
                            color = indicatorDotColor.copy(alpha = indicatorDotColor.alpha * animatedAlpha),
                            radius = dotRadius,
                            center = Offset(animatedCenterX, pillTop + pillHeight - dotRadius - 2.dp.toPx())
                        )
                    }
                }
                drawContent()
            },
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = verticalAlignment
        ) {
            content(state)
        }
    }
}
