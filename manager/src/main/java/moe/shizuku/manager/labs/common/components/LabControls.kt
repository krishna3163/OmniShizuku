// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * Copyright (C) 2026 OmniShizuku Contributors
 */

package moe.shizuku.manager.labs.common.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Clean section header shared across Labs screens.
 */
@Composable
fun LabSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!supportingText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailingAction != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingAction()
        }
    }
}

/**
 * Reusable slider control backed by a real [LabSliderSpec].
 *
 * Uses local preview state while dragging and invokes [onValueCommitted] only on release,
 * numeric entry confirmation, or reset so privileged operations are never spammed mid-drag.
 */
@Composable
fun LabAdvancedSlider(
    title: String,
    value: Float,
    spec: LabSliderSpec,
    onValueCommitted: (Float) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    allowNumericInput: Boolean = true,
    enableHaptics: Boolean = true,
    confirmationMessage: String? = null
) {
    val haptics = LocalHapticFeedback.current
    val normalizedExternal = spec.normalize(value)

    var previewValue by remember(normalizedExternal) { mutableFloatStateOf(normalizedExternal) }
    var lastHapticValue by remember(normalizedExternal) { mutableFloatStateOf(normalizedExternal) }
    var showNumericDialog by remember { mutableStateOf(false) }
    var pendingCommitValue by remember { mutableStateOf<Float?>(null) }

    fun requestCommit(target: Float) {
        val normalized = spec.normalize(target)
        if (!confirmationMessage.isNullOrBlank() && normalized != normalizedExternal) {
            pendingCommitValue = normalized
        } else {
            previewValue = normalized
            onValueCommitted(normalized)
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (enabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        }
                    )
                    if (!description.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = spec.format(previewValue),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (allowNumericInput) {
                        IconButton(
                            onClick = { showNumericDialog = true },
                            enabled = enabled,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Enter numeric value for $title",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (!spec.isDefault(previewValue)) {
                        IconButton(
                            onClick = { requestCommit(spec.clampedDefault) },
                            enabled = enabled,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Reset $title to default ${spec.format(spec.clampedDefault)}",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Slider(
                value = previewValue,
                onValueChange = { next ->
                    val normalized = spec.normalize(next)
                    previewValue = normalized
                    if (enableHaptics && spec.step > 0f && normalized != lastHapticValue) {
                        lastHapticValue = normalized
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                },
                onValueChangeFinished = { requestCommit(previewValue) },
                valueRange = spec.min..spec.max,
                steps = spec.sliderSteps,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "$title, current value ${spec.format(previewValue)}"
                    }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = spec.format(spec.min),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Default: ${spec.format(spec.clampedDefault)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = spec.format(spec.max),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showNumericDialog) {
        var text by remember { mutableStateOf(spec.format(previewValue).removeSuffix(spec.unit).trim()) }
        var hasError by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showNumericDialog = false },
            title = { Text(text = title) },
            text = {
                Column {
                    OutlinedTextField(
                        value = text,
                        onValueChange = {
                            text = it
                            hasError = false
                        },
                        singleLine = true,
                        isError = hasError,
                        label = {
                            Text(
                                text = "Range ${spec.format(spec.min)} – ${spec.format(spec.max)}"
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (spec.decimals > 0 || spec.min < 0f) {
                                KeyboardType.Decimal
                            } else {
                                KeyboardType.Number
                            }
                        ),
                        supportingText = {
                            if (hasError) {
                                Text("Enter a valid number.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = spec.parseInput(text)
                        if (parsed == null) {
                            hasError = true
                        } else {
                            showNumericDialog = false
                            requestCommit(parsed)
                        }
                    }
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNumericDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingCommitValue?.let { target ->
        AlertDialog(
            onDismissRequest = {
                pendingCommitValue = null
                previewValue = normalizedExternal
            },
            title = { Text("Apply $title?") },
            text = {
                Text(
                    text = "${confirmationMessage.orEmpty()}\n\nNew value: ${spec.format(target)}"
                        .trim()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingCommitValue = null
                        previewValue = target
                        onValueCommitted(target)
                    }
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingCommitValue = null
                        previewValue = normalizedExternal
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Accessible switch card with status subtitle, loading state, disabled explanation,
 * optional permission indicator, revert action, and confirmation dialog.
 */
@Composable
fun LabAdvancedSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    statusText: String? = null,
    disabledReason: String? = null,
    permissionHint: String? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    onRevert: (() -> Unit)? = null,
    confirmationMessage: String? = null
) {
    var pendingChecked by remember { mutableStateOf<Boolean?>(null) }
    val interactive = enabled && !isLoading

    fun handleToggle(next: Boolean) {
        if (!interactive) return
        if (!confirmationMessage.isNullOrBlank()) {
            pendingChecked = next
        } else {
            onCheckedChange(next)
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = interactive) { handleToggle(!checked) },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    }
                )
                if (!description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!statusText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    AnimatedContent(targetState = statusText, label = "lab_switch_status") { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (!permissionHint.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = permissionHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!enabled && !disabledReason.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = disabledReason,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onRevert != null) {
                    IconButton(
                        onClick = onRevert,
                        enabled = interactive,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Revert $title",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(22.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Switch(
                        checked = checked,
                        onCheckedChange = ::handleToggle,
                        enabled = interactive
                    )
                }
            }
        }
    }

    pendingChecked?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingChecked = null },
            title = { Text(title) },
            text = { Text(confirmationMessage.orEmpty()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingChecked = null
                        onCheckedChange(target)
                    }
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingChecked = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Pill-style mutually exclusive segmented selector using stable Material 3 primitives.
 */
@Composable
fun <T> LabSegmentedSelector(
    options: List<LabProfilePreset<T>>,
    selectedId: String,
    onSelect: (LabProfilePreset<T>) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { option ->
                val isSelected = option.id == selectedId
                val containerColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    label = "lab_segment_bg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "lab_segment_fg"
                )

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            role = Role.RadioButton
                            selected = isSelected
                        }
                        .clickable(enabled = enabled && !isSelected) { onSelect(option) },
                    shape = RoundedCornerShape(10.dp),
                    color = containerColor
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (enabled) contentColor else contentColor.copy(alpha = 0.5f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}
