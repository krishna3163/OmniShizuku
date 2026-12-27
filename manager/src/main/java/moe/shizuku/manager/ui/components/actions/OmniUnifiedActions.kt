// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.components.actions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import moe.shizuku.manager.ui.components.core.omniSemantics
import moe.shizuku.manager.ui.theme.OmniDesignTokens

enum class OmniButtonVariant {
    PRIMARY,
    TONAL,
    OUTLINED,
    ELEVATED,
    TEXT,
    DESTRUCTIVE
}

enum class OmniButtonSize {
    SMALL,
    MEDIUM,
    LARGE
}

enum class OmniIconButtonVariant {
    STANDARD,
    FILLED,
    TONAL,
    OUTLINED
}

enum class OmniFabSize {
    SMALL,
    STANDARD,
    LARGE,
    EXTENDED
}

@Immutable
data class OmniMenuAction(
    val id: String,
    val label: String,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

/**
 * Unified button component supporting variants, sizes, loading, disabled,
 * leading/trailing icons, accessibility semantics, and central tokens.
 */
@Composable
fun OmniButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: OmniButtonVariant = OmniButtonVariant.PRIMARY,
    size: OmniButtonSize = OmniButtonSize.MEDIUM,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    contentDescription: String? = null
) {
    val dims = OmniDesignTokens.dimensions
    val height = when (size) {
        OmniButtonSize.SMALL -> dims.ButtonHeightSmall
        OmniButtonSize.MEDIUM -> dims.ButtonHeightMedium
        OmniButtonSize.LARGE -> dims.ButtonHeightLarge
    }
    val hPad = when (size) {
        OmniButtonSize.SMALL -> dims.ButtonHorizontalPaddingSmall
        OmniButtonSize.MEDIUM -> dims.ButtonHorizontalPaddingMedium
        OmniButtonSize.LARGE -> dims.ButtonHorizontalPaddingLarge
    }
    val iconSize = when (size) {
        OmniButtonSize.SMALL -> OmniDesignTokens.iconSizes.Sm
        OmniButtonSize.MEDIUM -> OmniDesignTokens.iconSizes.Md
        OmniButtonSize.LARGE -> OmniDesignTokens.iconSizes.Md
    }
    val shape = OmniDesignTokens.shapes.Button
    val padding = PaddingValues(horizontal = hPad)
    val interactive = enabled && !isLoading
    val semModifier = modifier
        .defaultMinSize(minHeight = OmniDesignTokens.touchTargets.Min.coerceAtMost(height))
        .height(height)
        .omniSemantics(
            contentDescription = contentDescription,
            role = Role.Button,
            enabled = enabled,
            isLoading = isLoading
        )

    val content: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(dims.ProgressCircularSizeSmall),
                    strokeWidth = dims.ProgressCircularStroke
                )
                Spacer(Modifier.width(OmniDesignTokens.spacing.Sm))
            } else if (leadingIcon != null) {
                Icon(imageVector = leadingIcon, contentDescription = null, modifier = Modifier.size(iconSize))
                Spacer(Modifier.width(OmniDesignTokens.spacing.Sm))
            }
            Text(text = text, maxLines = 1)
            if (!isLoading && trailingIcon != null) {
                Spacer(Modifier.width(OmniDesignTokens.spacing.Sm))
                Icon(imageVector = trailingIcon, contentDescription = null, modifier = Modifier.size(iconSize))
            }
        }
    }

    when (variant) {
        OmniButtonVariant.PRIMARY -> Button(
            onClick = onClick,
            modifier = semModifier,
            enabled = interactive,
            shape = shape,
            contentPadding = padding
        ) { content() }

        OmniButtonVariant.DESTRUCTIVE -> Button(
            onClick = onClick,
            modifier = semModifier,
            enabled = interactive,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = OmniDesignTokens.colors.error,
                contentColor = OmniDesignTokens.colors.onError
            ),
            contentPadding = padding
        ) { content() }

        OmniButtonVariant.TONAL -> FilledTonalButton(
            onClick = onClick,
            modifier = semModifier,
            enabled = interactive,
            shape = shape,
            contentPadding = padding
        ) { content() }

        OmniButtonVariant.OUTLINED -> OutlinedButton(
            onClick = onClick,
            modifier = semModifier,
            enabled = interactive,
            shape = shape,
            border = BorderStroke(dims.Hairline, MaterialTheme.colorScheme.outlineVariant),
            contentPadding = padding
        ) { content() }

        OmniButtonVariant.ELEVATED -> ElevatedButton(
            onClick = onClick,
            modifier = semModifier,
            enabled = interactive,
            shape = shape,
            contentPadding = padding
        ) { content() }

        OmniButtonVariant.TEXT -> TextButton(
            onClick = onClick,
            modifier = semModifier,
            enabled = interactive,
            shape = shape,
            contentPadding = padding
        ) { content() }
    }
}

@Composable
fun OmniIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: OmniIconButtonVariant = OmniIconButtonVariant.STANDARD,
    size: OmniButtonSize = OmniButtonSize.MEDIUM,
    enabled: Boolean = true,
    isLoading: Boolean = false
) {
    val dims = OmniDesignTokens.dimensions
    val boxSize = when (size) {
        OmniButtonSize.SMALL -> dims.IconButtonSizeSmall
        OmniButtonSize.MEDIUM -> dims.IconButtonSizeMedium
        OmniButtonSize.LARGE -> dims.IconButtonSizeLarge
    }
    val iconSize = when (size) {
        OmniButtonSize.SMALL -> OmniDesignTokens.iconSizes.Sm
        OmniButtonSize.MEDIUM -> OmniDesignTokens.iconSizes.Md
        OmniButtonSize.LARGE -> OmniDesignTokens.iconSizes.Lg
    }
    val btnModifier = modifier
        .size(boxSize.coerceAtLeast(OmniDesignTokens.touchTargets.Min))
        .omniSemantics(contentDescription = contentDescription, role = Role.Button, enabled = enabled, isLoading = isLoading)
    val interactive = enabled && !isLoading
    val inner: @Composable () -> Unit = {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(dims.ProgressCircularSizeSmall),
                strokeWidth = dims.ProgressCircularStroke
            )
        } else {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(iconSize))
        }
    }

    when (variant) {
        OmniIconButtonVariant.STANDARD -> IconButton(onClick = onClick, modifier = btnModifier, enabled = interactive) { inner() }
        OmniIconButtonVariant.FILLED -> FilledIconButton(onClick = onClick, modifier = btnModifier, enabled = interactive) { inner() }
        OmniIconButtonVariant.TONAL -> FilledTonalIconButton(onClick = onClick, modifier = btnModifier, enabled = interactive) { inner() }
        OmniIconButtonVariant.OUTLINED -> OutlinedIconButton(onClick = onClick, modifier = btnModifier, enabled = interactive) { inner() }
    }
}

@Composable
fun OmniFAB(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: OmniFabSize = OmniFabSize.STANDARD,
    text: String? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false
) {
    val interactive = enabled && !isLoading
    val fabModifier = modifier
        .alpha(if (interactive) 1f else 0.55f)
        .omniSemantics(contentDescription = contentDescription, role = Role.Button, enabled = enabled, isLoading = isLoading)
    val safeClick: () -> Unit = { if (interactive) onClick() }
    val iconSlot: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { iconSize ->
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(OmniDesignTokens.dimensions.ProgressCircularSizeSmall),
                strokeWidth = OmniDesignTokens.dimensions.ProgressCircularStroke
            )
        } else {
            Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
        }
    }

    when (size) {
        OmniFabSize.SMALL -> SmallFloatingActionButton(
            onClick = safeClick,
            modifier = fabModifier,
            shape = OmniDesignTokens.shapes.SmallFab
        ) { iconSlot(OmniDesignTokens.iconSizes.Md) }

        OmniFabSize.STANDARD -> FloatingActionButton(
            onClick = safeClick,
            modifier = fabModifier,
            shape = OmniDesignTokens.shapes.Fab
        ) { iconSlot(OmniDesignTokens.iconSizes.Lg) }

        OmniFabSize.LARGE -> LargeFloatingActionButton(
            onClick = safeClick,
            modifier = fabModifier,
            shape = OmniDesignTokens.shapes.LargeFab
        ) { iconSlot(OmniDesignTokens.iconSizes.Xl) }

        OmniFabSize.EXTENDED -> ExtendedFloatingActionButton(
            onClick = safeClick,
            modifier = fabModifier,
            shape = OmniDesignTokens.shapes.Fab,
            icon = { iconSlot(OmniDesignTokens.iconSizes.Lg) },
            text = { Text(text ?: contentDescription, maxLines = 1) }
        )
    }
}

@Composable
fun OmniSplitButton(
    text: String,
    onClick: () -> Unit,
    menuActions: List<OmniMenuAction>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    contentDescription: String? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val dims = OmniDesignTokens.dimensions
    val interactive = enabled && !isLoading

    Box(
        modifier = modifier.omniSemantics(
            contentDescription = contentDescription,
            enabled = enabled,
            isLoading = isLoading
        )
    ) {
        Surface(
            shape = OmniDesignTokens.shapes.Button,
            color = if (interactive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (interactive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(dims.ButtonHeightMedium)
            ) {
                TextButton(
                    onClick = onClick,
                    enabled = interactive,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = if (interactive) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    ),
                    contentPadding = PaddingValues(
                        start = dims.ButtonHorizontalPaddingMedium,
                        end = OmniDesignTokens.spacing.Sm
                    )
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(dims.ProgressCircularSizeSmall),
                            strokeWidth = dims.ProgressCircularStroke
                        )
                        Spacer(Modifier.width(OmniDesignTokens.spacing.Sm))
                    } else if (leadingIcon != null) {
                        Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(OmniDesignTokens.iconSizes.Md))
                        Spacer(Modifier.width(OmniDesignTokens.spacing.Sm))
                    }
                    Text(text = text, maxLines = 1)
                }
                IconButton(
                    onClick = { expanded = true },
                    enabled = interactive && menuActions.isNotEmpty(),
                    modifier = Modifier.size(OmniDesignTokens.touchTargets.Min.coerceAtLeast(dims.ButtonHeightMedium))
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "More actions",
                        modifier = Modifier.size(OmniDesignTokens.iconSizes.Md)
                    )
                }
            }
        }
        OmniActionMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            actions = menuActions
        )
    }
}

@Composable
fun OmniActionMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    actions: List<OmniMenuAction>,
    modifier: Modifier = Modifier
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier
    ) {
        actions.forEach { action ->
            val tint = if (action.destructive) OmniDesignTokens.colors.error else MaterialTheme.colorScheme.onSurface
            DropdownMenuItem(
                text = { Text(action.label, color = tint) },
                enabled = action.enabled,
                leadingIcon = action.icon?.let { icon ->
                    { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(OmniDesignTokens.iconSizes.Md)) }
                },
                onClick = {
                    onDismissRequest()
                    action.onClick()
                }
            )
        }
    }
}
