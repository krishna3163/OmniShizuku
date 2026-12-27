// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.components.communication

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import moe.shizuku.manager.ui.theme.OmniDesignTokens

/**
 * Inline semantic alert banner using [OmniStatusTone] and [OmniDesignTokens.colors].
 */
@Composable
fun OmniAlert(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    tone: OmniStatusTone = OmniStatusTone.INFO,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    val semantic = OmniDesignTokens.colors
    val (bg, fg) = when (tone) {
        OmniStatusTone.SUCCESS -> semantic.successContainer to semantic.onSuccessContainer
        OmniStatusTone.WARNING -> semantic.warningContainer to semantic.onWarningContainer
        OmniStatusTone.ERROR -> semantic.errorContainer to semantic.onErrorContainer
        OmniStatusTone.INFO -> semantic.infoContainer to semantic.onInfoContainer
        OmniStatusTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                if (tone == OmniStatusTone.ERROR || tone == OmniStatusTone.WARNING) {
                    liveRegion = LiveRegionMode.Polite
                }
            },
        shape = OmniDesignTokens.shapes.CardCompact,
        color = bg,
        contentColor = fg,
        border = BorderStroke(OmniDesignTokens.dimensions.Hairline, fg.copy(alpha = 0.18f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OmniDesignTokens.dimensions.CardPaddingCompact),
            verticalAlignment = Alignment.Top
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(OmniDesignTokens.iconSizes.Md)
                )
                Spacer(Modifier.width(OmniDesignTokens.spacing.Sm))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(OmniDesignTokens.spacing.Xs)
            ) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = fg)
                Text(text = message, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.9f))
                if (actionLabel != null && onAction != null) {
                    TextButton(onClick = onAction) {
                        Text(text = actionLabel, color = fg)
                    }
                }
            }
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(OmniDesignTokens.touchTargets.Min)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Dismiss alert",
                        tint = fg,
                        modifier = Modifier.size(OmniDesignTokens.iconSizes.Sm)
                    )
                }
            }
        }
    }
}
