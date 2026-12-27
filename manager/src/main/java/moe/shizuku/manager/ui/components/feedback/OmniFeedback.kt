// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.components.feedback

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import moe.shizuku.manager.ui.components.containment.OmniConfirmDialog
import moe.shizuku.manager.ui.theme.OmniDesignTokens

/**
 * Generic themed dialog shell using [OmniDesignTokens.shapes.Dialog].
 */
@Composable
fun OmniDialog(
    title: String,
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier.widthIn(max = OmniDesignTokens.dimensions.DialogMaxWidth),
        shape = OmniDesignTokens.shapes.Dialog,
        title = { Text(text = title, style = MaterialTheme.typography.headlineSmall) },
        text = { Column(content = content) },
        confirmButton = confirmButton,
        dismissButton = dismissButton
    )
}

/**
 * Standardized modal bottom sheet using [OmniDesignTokens.shapes.BottomSheet].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmniBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = OmniDesignTokens.shapes.BottomSheet,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = OmniDesignTokens.spacing.Lg,
                    vertical = OmniDesignTokens.spacing.Sm
                )
        ) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = OmniDesignTokens.spacing.Md)
                )
            }
            content()
        }
    }
}

/**
 * Backward-compatible alias delegating to existing [OmniConfirmDialog].
 */
@Composable
fun OmniConfirmation(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String = "Cancel",
    destructive: Boolean = false
) {
    OmniConfirmDialog(
        title = title,
        message = message,
        confirmLabel = confirmText,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        dismissLabel = dismissText,
        isDestructive = destructive
    )
}

/**
 * Accessible tooltip wrapper constrained to [OmniDesignTokens.dimensions.TooltipMaxWidth].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmniTooltip(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip(
                modifier = Modifier.widthIn(max = OmniDesignTokens.dimensions.TooltipMaxWidth)
            ) {
                Text(text = text)
            }
        },
        state = rememberTooltipState(),
        modifier = modifier,
        content = content
    )
}
