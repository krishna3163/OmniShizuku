// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Reusable ColorOS-inspired sliding pill segmented control, filter chip row, and tab indicator
 * built directly on [SlidingPillRow] + [bounceScale] so every selectable pill across OmniShizuku
 * shares the same 280ms spring slide physics and reduced-motion behavior.
 */
@Composable
fun SlidingPillSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onOptionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    activePillColor: Color = MaterialTheme.colorScheme.primaryContainer,
    activeContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    inactiveContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    showIndicatorDot: Boolean = false
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = modifier
    ) {
        SlidingPillRow(
            selectedIndex = selectedIndex,
            pillColor = activePillColor,
            showIndicatorDot = showIndicatorDot,
            indicatorDotColor = activeContentColor,
            modifier = Modifier.padding(4.dp)
        ) { pillState ->
            options.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                val interactionSource = remember { MutableInteractionSource() }
                Surface(
                    onClick = { if (!isSelected) onOptionSelected(index) },
                    interactionSource = interactionSource,
                    shape = CircleShape,
                    color = Color.Transparent,
                    modifier = Modifier
                        .height(36.dp)
                        .bounceScale(interactionSource, pressedScale = BounceDefaults.PillPressedScale)
                        .semantics { this.selected = isSelected; role = Role.Tab }
                        .slidingPillItem(pillState, index)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = label,
                            maxLines = 1,
                            color = if (isSelected) activeContentColor else inactiveContentColor,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        )
                    }
                }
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
    contentPadding: PaddingValues = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
) {
    SlidingPillSegmentedControl(
        options = chips,
        selectedIndex = selectedIndex,
        onOptionSelected = onChipSelected,
        modifier = modifier.padding(contentPadding),
        activePillColor = MaterialTheme.colorScheme.secondaryContainer,
        activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        showIndicatorDot = false
    )
}

@Composable
fun SlidingPillTabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    SlidingPillSegmentedControl(
        options = tabs,
        selectedIndex = selectedIndex,
        onOptionSelected = onTabSelected,
        modifier = modifier,
        activePillColor = MaterialTheme.colorScheme.primaryContainer,
        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        showIndicatorDot = false
    )
}
