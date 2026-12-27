// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.components.selection

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import moe.shizuku.manager.ui.components.actions.OmniSegmentedButtonRow
import moe.shizuku.manager.ui.components.core.omniSemantics
import moe.shizuku.manager.ui.theme.OmniDesignTokens

@Composable
fun OmniRadioButton(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    subtitle: String? = null,
    enabled: Boolean = true,
    contentDescription: String? = null
) {
    if (label == null) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            modifier = modifier
                .defaultMinSize(
                    minWidth = OmniDesignTokens.touchTargets.Min,
                    minHeight = OmniDesignTokens.touchTargets.Min
                )
                .omniSemantics(contentDescription = contentDescription, role = Role.RadioButton, enabled = enabled),
            enabled = enabled
        )
        return
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = OmniDesignTokens.touchTargets.Min)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .omniSemantics(contentDescription = contentDescription, role = Role.RadioButton, enabled = enabled)
            .padding(
                horizontal = OmniDesignTokens.spacing.Lg,
                vertical = OmniDesignTokens.spacing.Sm
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Spacer(Modifier.width(OmniDesignTokens.spacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun OmniSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    valueText: String? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    contentDescription: String? = null,
    onValueChangeFinished: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .omniSemantics(contentDescription = contentDescription, enabled = enabled),
        verticalArrangement = Arrangement.spacedBy(OmniDesignTokens.spacing.Xs)
    ) {
        if (label != null || valueText != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (label != null) Text(text = label, style = MaterialTheme.typography.bodyMedium)
                if (valueText != null) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            onValueChangeFinished = onValueChangeFinished
        )
    }
}

@Composable
fun OmniSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null
) {
    OmniSegmentedButtonRow(
        options = options,
        selectedIndex = selectedIndex,
        onSelect = { idx -> if (enabled) onSelected(idx) },
        modifier = modifier
            .alpha(if (enabled) 1f else 0.55f)
            .omniSemantics(contentDescription = contentDescription, enabled = enabled)
    )
}
