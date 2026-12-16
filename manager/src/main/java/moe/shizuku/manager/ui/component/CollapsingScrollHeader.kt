package moe.shizuku.manager.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

/**
 * Tracks actual scroll direction on a [LazyListState] with a movement threshold to prevent
 * flicker from tiny finger movements.
 *
 * - Always expanded at the very top of the list.
 * - Collapses when scrolling down past [threshold].
 * - Expands immediately when scrolling up past [threshold].
 * - Preserves its current state when scrolling stops.
 */
@Composable
fun rememberScrollHeaderExpanded(
    listState: LazyListState,
    forceExpanded: Boolean = false,
    threshold: Dp = 18.dp
): Boolean {
    val thresholdPx = with(LocalDensity.current) { threshold.roundToPx() }
    var expanded by remember(listState) { mutableStateOf(true) }

    LaunchedEffect(listState, forceExpanded, thresholdPx) {
        if (forceExpanded) {
            expanded = true
            return@LaunchedEffect
        }
        var prevIndex = listState.firstVisibleItemIndex
        var prevOffset = listState.firstVisibleItemScrollOffset
        var accumulatedDelta = 0

        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged()
            .collect { (index, offset) ->
                if (index == 0 && offset <= 16) {
                    expanded = true
                    accumulatedDelta = 0
                    prevIndex = index
                    prevOffset = offset
                    return@collect
                }

                val rawDelta = when {
                    index > prevIndex -> thresholdPx + 1
                    index < prevIndex -> -(thresholdPx + 1)
                    else -> offset - prevOffset
                }

                prevIndex = index
                prevOffset = offset

                if (rawDelta == 0) return@collect

                // Reset accumulator on direction reversal so upward/downward intent responds cleanly
                if ((rawDelta > 0 && accumulatedDelta < 0) || (rawDelta < 0 && accumulatedDelta > 0)) {
                    accumulatedDelta = 0
                }
                accumulatedDelta += rawDelta

                if (accumulatedDelta > thresholdPx && expanded) {
                    expanded = false
                    accumulatedDelta = 0
                } else if (accumulatedDelta < -thresholdPx && !expanded) {
                    expanded = true
                    accumulatedDelta = 0
                } else if (abs(accumulatedDelta) > thresholdPx * 2) {
                    accumulatedDelta = if (accumulatedDelta > 0) thresholdPx else -thresholdPx
                }
            }
    }

    return expanded || forceExpanded
}

/**
 * Smoothly collapses and expands search/filter header controls (~240ms) based on scroll intent.
 */
@Composable
fun CollapsingScrollHeader(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing)
        ) + fadeIn(
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        ) + slideInVertically(
            animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
            initialOffsetY = { -it / 3 }
        ),
        exit = shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
        ) + fadeOut(
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
        ) + slideOutVertically(
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            targetOffsetY = { -it / 3 }
        )
    ) {
        content()
    }
}
