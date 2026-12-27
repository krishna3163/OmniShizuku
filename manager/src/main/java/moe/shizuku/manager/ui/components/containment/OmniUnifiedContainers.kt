// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.components.containment

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import moe.shizuku.manager.ui.components.core.OmniSurfaceState
import moe.shizuku.manager.ui.components.core.omniSemantics
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.OmniDesignTokens

enum class OmniCardVariant {
    EXPRESSIVE,
    FILLED,
    OUTLINED
}

/**
 * Unified card wrapper with backward-compatible delegation to existing card components,
 * plus disabled/accessibility semantics.
 */
@Composable
fun OmniCard(
    modifier: Modifier = Modifier,
    variant: OmniCardVariant = OmniCardVariant.EXPRESSIVE,
    shape: Shape = OmniDesignTokens.shapes.Card,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    contentDescription: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val effectiveClick = if (enabled) onClick else null
    val cardModifier = modifier
        .alpha(if (enabled) 1f else 0.55f)
        .omniSemantics(
            contentDescription = contentDescription,
            role = if (onClick != null) Role.Button else null,
            enabled = enabled
        )

    when (variant) {
        OmniCardVariant.EXPRESSIVE -> OmniExpressiveCard(
            modifier = cardModifier,
            shape = shape,
            onClick = effectiveClick,
            content = content
        )
        OmniCardVariant.FILLED -> OmniFilledCard(
            modifier = cardModifier,
            shape = shape,
            onClick = effectiveClick,
            content = content
        )
        OmniCardVariant.OUTLINED -> OmniOutlinedCard(
            modifier = cardModifier,
            shape = shape,
            onClick = effectiveClick,
            content = content
        )
    }
}

/**
 * Shared themed surface supporting AMOLED borders and [OmniSurfaceState].
 */
@Composable
fun OmniSurface(
    modifier: Modifier = Modifier,
    shape: Shape = OmniDesignTokens.shapes.Card,
    state: OmniSurfaceState = OmniSurfaceState.DEFAULT,
    color: Color = when (state) {
        OmniSurfaceState.SELECTED -> MaterialTheme.colorScheme.primaryContainer
        OmniSurfaceState.DISABLED -> MaterialTheme.colorScheme.surfaceContainerLowest
        OmniSurfaceState.DEFAULT -> MaterialTheme.colorScheme.surfaceContainerLow
    },
    contentColor: Color = when (state) {
        OmniSurfaceState.SELECTED -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    },
    tonalElevation: Dp = OmniDesignTokens.elevation.None,
    border: BorderStroke? = when {
        state == OmniSurfaceState.SELECTED -> BorderStroke(OmniDesignTokens.dimensions.BorderStrong, MaterialTheme.colorScheme.primary)
        LocalAmoledTheme.current -> BorderStroke(OmniDesignTokens.dimensions.Hairline, MaterialTheme.colorScheme.outlineVariant)
        else -> null
    },
    contentPadding: Dp = OmniDesignTokens.dimensions.CardPaddingDefault,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.alpha(if (state == OmniSurfaceState.DISABLED) 0.55f else 1f),
        shape = shape,
        color = color,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        border = border
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun OmniGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = OmniDesignTokens.shapes.Card,
    alpha: Float = 0.86f,
    contentPadding: Dp = OmniDesignTokens.dimensions.CardPaddingDefault,
    content: @Composable ColumnScope.() -> Unit
) {
    val isAmoled = LocalAmoledTheme.current
    val base = if (isAmoled) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerHigh
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isAmoled) 0.7f else 0.45f)

    Surface(
        modifier = modifier,
        shape = shape,
        color = base.copy(alpha = alpha.coerceIn(0.4f, 1f)),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(OmniDesignTokens.dimensions.Hairline, borderColor)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}
