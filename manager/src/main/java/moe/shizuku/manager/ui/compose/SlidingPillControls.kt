@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package moe.shizuku.manager.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Option descriptor for icon-capable or conditionally enabled sliding pill bars.
 */
data class SlidingPillOption(
    val label: String,
    val icon: ImageVector? = null,
    val enabled: Boolean = true
)

/**
 * Translucent glassmorphism capsule modeled after [ExpressiveFloatingNavigationBar]
 * for standalone badges, selectors, and status pills.
 */
@Composable
fun GlassPillSurface(
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    containerColor: Color = GlassPillDefaults.containerColor(),
    borderBrush: Brush = GlassPillDefaults.containerBorderBrush(),
    tonalElevation: Dp = 4.dp,
    shadowElevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    pressedScale: Float = BounceDefaults.PillPressedScale,
    content: @Composable () -> Unit
) {
    val sheenBrush = GlassPillDefaults.glassSheenBrush()
    if (onClick != null) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, borderBrush),
            tonalElevation = tonalElevation,
            shadowElevation = shadowElevation,
            modifier = modifier.bounceScale(
                interactionSource = interactionSource,
                enabled = enabled,
                pressedScale = pressedScale
            )
        ) {
            Box(
                modifier = Modifier.background(sheenBrush),
                contentAlignment = Alignment.Center
            ) {
                content()
            }
        }
    } else {
        Surface(
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, borderBrush),
            tonalElevation = tonalElevation,
            shadowElevation = shadowElevation,
            modifier = modifier
        ) {
            Box(
                modifier = Modifier.background(sheenBrush),
                contentAlignment = Alignment.Center
            ) {
                content()
            }
        }
    }
}

/**
 * Reusable ColorOS-inspired sliding pill segmented control, filter chip row, and tab indicator
 * built directly on [SlidingPillRow] + [bounceScale] with translucent glassmorphism styling
 * matching [ExpressiveFloatingNavigationBar].
 */
@Composable
fun SlidingPillSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onOptionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = GlassPillDefaults.containerColor(),
    activePillColor: Color = GlassPillDefaults.activePillColor(),
    activePillBorderColor: Color = GlassPillDefaults.activePillBorderColor(),
    activeContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    inactiveContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    showIndicatorDot: Boolean = false,
    scrollable: Boolean = options.size > 3,
    itemHeight: Dp = 40.dp,
    itemPadding: PaddingValues = PaddingValues(horizontal = 14.dp)
) {
    SlidingPillSegmentedControl(
        items = options.map { SlidingPillOption(it) },
        selectedIndex = selectedIndex,
        onOptionSelected = onOptionSelected,
        modifier = modifier,
        containerColor = containerColor,
        activePillColor = activePillColor,
        activePillBorderColor = activePillBorderColor,
        activeContentColor = activeContentColor,
        inactiveContentColor = inactiveContentColor,
        showIndicatorDot = showIndicatorDot,
        scrollable = scrollable,
        stackedIconAndLabel = false,
        itemHeight = itemHeight,
        itemPadding = itemPadding
    )
}

@Composable
fun SlidingPillSegmentedControl(
    items: List<SlidingPillOption>,
    selectedIndex: Int,
    onOptionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = GlassPillDefaults.containerColor(),
    containerBorderBrush: Brush = GlassPillDefaults.containerBorderBrush(),
    activePillColor: Color = GlassPillDefaults.activePillColor(),
    activePillBorderColor: Color = GlassPillDefaults.activePillBorderColor(),
    activeContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    inactiveContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    showIndicatorDot: Boolean = false,
    scrollable: Boolean = items.size > 3,
    stackedIconAndLabel: Boolean = false,
    itemHeight: Dp = if (stackedIconAndLabel) 52.dp else 40.dp,
    itemPadding: PaddingValues = PaddingValues(horizontal = 14.dp),
    shadowElevation: Dp = 0.dp
) {
    val haptic = LocalHapticFeedback.current
    val pillState = rememberSlidingPillState()
    val scrollState = rememberScrollState()
    val sheenBrush = GlassPillDefaults.glassSheenBrush()

    LaunchedEffect(items.size) {
        pillState.trimTo(items.size)
    }

    LaunchedEffect(selectedIndex, items.size, scrollable) {
        if (scrollable && selectedIndex in items.indices) {
            pillState.boundsFor(selectedIndex)?.let { rect ->
                val targetScroll = (rect.center.x - 160f).toInt().coerceAtLeast(0)
                if (scrollState.maxValue > 0) {
                    scrollState.animateScrollTo(targetScroll.coerceIn(0, scrollState.maxValue))
                }
            }
        }
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, containerBorderBrush),
        tonalElevation = 4.dp,
        shadowElevation = shadowElevation,
        modifier = modifier
    ) {
        CompositionLocalProvider(LocalRippleConfiguration provides null) {
            if (scrollable) {
                BoxWithConstraints(
                    modifier = Modifier
                        .background(sheenBrush)
                        .fillMaxWidth()
                ) {
                    val innerMinWidth = (maxWidth - 8.dp).coerceAtLeast(0.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scrollState)
                            .padding(4.dp)
                    ) {
                        SlidingPillRow(
                            selectedIndex = selectedIndex,
                            state = pillState,
                            pillColor = activePillColor,
                            pillBorderColor = activePillBorderColor,
                            showIndicatorDot = showIndicatorDot,
                            indicatorDotColor = activeContentColor,
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                            modifier = Modifier.widthIn(min = innerMinWidth)
                        ) { state ->
                            items.forEachIndexed { index, option ->
                                val isSelected = index == selectedIndex
                                val interactionSource = remember { MutableInteractionSource() }
                                SlidingPillSegmentItem(
                                    option = option,
                                    isSelected = isSelected,
                                    stackedIconAndLabel = stackedIconAndLabel,
                                    itemHeight = itemHeight,
                                    itemPadding = itemPadding,
                                    activeContentColor = activeContentColor,
                                    inactiveContentColor = inactiveContentColor,
                                    interactionSource = interactionSource,
                                    modifier = Modifier.slidingPillItem(state, index),
                                    onClick = {
                                        if (!isSelected) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onOptionSelected(index)
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.background(sheenBrush)) {
                    SlidingPillRow(
                        selectedIndex = selectedIndex,
                        state = pillState,
                        pillColor = activePillColor,
                        pillBorderColor = activePillBorderColor,
                        showIndicatorDot = showIndicatorDot,
                        indicatorDotColor = activeContentColor,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp)
                    ) { state ->
                        items.forEachIndexed { index, option ->
                            val isSelected = index == selectedIndex
                            val interactionSource = remember { MutableInteractionSource() }
                            SlidingPillSegmentItem(
                                option = option,
                                isSelected = isSelected,
                                stackedIconAndLabel = stackedIconAndLabel,
                                itemHeight = itemHeight,
                                itemPadding = itemPadding,
                                activeContentColor = activeContentColor,
                                inactiveContentColor = inactiveContentColor,
                                interactionSource = interactionSource,
                                modifier = Modifier
                                    .weight(1f)
                                    .slidingPillItem(state, index),
                                onClick = {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onOptionSelected(index)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlidingPillSegmentItem(
    option: SlidingPillOption,
    isSelected: Boolean,
    stackedIconAndLabel: Boolean,
    itemHeight: Dp,
    itemPadding: PaddingValues,
    activeContentColor: Color,
    inactiveContentColor: Color,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val contentColor = if (isSelected) activeContentColor else inactiveContentColor
    Surface(
        onClick = onClick,
        enabled = option.enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = Color.Transparent,
        modifier = modifier
            .height(itemHeight)
            .alpha(if (option.enabled) 1f else 0.45f)
            .bounceScale(
                interactionSource = interactionSource,
                enabled = option.enabled,
                pressedScale = BounceDefaults.PillPressedScale
            )
            .semantics {
                this.selected = isSelected
                this.role = Role.Tab
            }
    ) {
        if (stackedIconAndLabel) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (option.icon != null) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                }
                Text(
                    text = option.label,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    color = contentColor,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    )
                )
            }
        } else {
            Row(
                modifier = Modifier.padding(itemPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (option.icon != null) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = option.label,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    color = contentColor,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    )
                )
            }
        }
    }
}

@Composable
fun SlidingPillFilterChipRow(
    chips: List<String>,
    selectedIndex: Int,
    onChipSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
    scrollable: Boolean = chips.size > 3
) {
    SlidingPillSegmentedControl(
        items = chips.map { SlidingPillOption(it) },
        selectedIndex = selectedIndex,
        onOptionSelected = onChipSelected,
        modifier = modifier.padding(contentPadding),
        containerColor = GlassPillDefaults.containerColor(alpha = 0.78f),
        activePillColor = GlassPillDefaults.activePillColor(useSecondary = true),
        activePillBorderColor = GlassPillDefaults.activePillBorderColor(useSecondary = true),
        activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        showIndicatorDot = true,
        scrollable = scrollable,
        itemHeight = 38.dp,
        itemPadding = PaddingValues(horizontal = 12.dp)
    )
}

@Composable
fun SlidingPillTabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = tabs.size > 3,
    showIndicatorDot: Boolean = true,
    itemHeight: Dp = 42.dp
) {
    SlidingPillSegmentedControl(
        items = tabs.map { SlidingPillOption(it) },
        selectedIndex = selectedIndex,
        onOptionSelected = onTabSelected,
        modifier = modifier,
        containerColor = GlassPillDefaults.containerColor(),
        activePillColor = GlassPillDefaults.activePillColor(useSecondary = false),
        activePillBorderColor = GlassPillDefaults.activePillBorderColor(useSecondary = false),
        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        showIndicatorDot = showIndicatorDot,
        scrollable = scrollable,
        itemHeight = itemHeight,
        itemPadding = PaddingValues(horizontal = 14.dp)
    )
}

@Composable
fun SlidingPillTabBar(
    items: List<SlidingPillOption>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = items.size > 3,
    stackedIconAndLabel: Boolean = false,
    showIndicatorDot: Boolean = true,
    itemHeight: Dp = if (stackedIconAndLabel) 52.dp else 42.dp
) {
    SlidingPillSegmentedControl(
        items = items,
        selectedIndex = selectedIndex,
        onOptionSelected = onTabSelected,
        modifier = modifier,
        containerColor = GlassPillDefaults.containerColor(),
        activePillColor = GlassPillDefaults.activePillColor(useSecondary = false),
        activePillBorderColor = GlassPillDefaults.activePillBorderColor(useSecondary = false),
        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        showIndicatorDot = showIndicatorDot,
        scrollable = scrollable,
        stackedIconAndLabel = stackedIconAndLabel,
        itemHeight = itemHeight,
        itemPadding = PaddingValues(horizontal = 12.dp)
    )
}
