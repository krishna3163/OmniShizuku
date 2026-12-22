package moe.shizuku.manager.ui.components.containment

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.components.actions.OmniDestructiveButton
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.OmniMotion
import moe.shizuku.manager.ui.theme.OmniShapes
import moe.shizuku.manager.ui.theme.OmniSpacing
import moe.shizuku.manager.ui.theme.rememberReducedMotionEnabled

@Composable
private fun amoledCardBorder(): BorderStroke? =
    if (LocalAmoledTheme.current) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    } else {
        null
    }

@Composable
fun OmniExpressiveCard(
    modifier: Modifier = Modifier,
    shape: Shape = OmniShapes.Card,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val amoledBorder = amoledCardBorder()
    if (amoledBorder != null) {
        if (onClick != null) {
            OutlinedCard(
                onClick = onClick,
                shape = shape,
                border = amoledBorder,
                colors = CardDefaults.outlinedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = modifier.fillMaxWidth(),
                content = content
            )
        } else {
            OutlinedCard(
                shape = shape,
                border = amoledBorder,
                colors = CardDefaults.outlinedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = modifier.fillMaxWidth(),
                content = content
            )
        }
        return
    }
    val colors = CardDefaults.elevatedCardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    )
    if (onClick != null) {
        ElevatedCard(
            onClick = onClick,
            shape = shape,
            colors = colors,
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
            modifier = modifier.fillMaxWidth(),
            content = content
        )
    } else {
        ElevatedCard(
            shape = shape,
            colors = colors,
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
            modifier = modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
fun OmniFilledCard(
    modifier: Modifier = Modifier,
    shape: Shape = OmniShapes.Card,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    )
    val border = amoledCardBorder()
    if (onClick != null) {
        Card(
            onClick = onClick,
            shape = shape,
            colors = colors,
            border = border,
            modifier = modifier.fillMaxWidth(),
            content = content
        )
    } else {
        Card(
            shape = shape,
            colors = colors,
            border = border,
            modifier = modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
fun OmniOutlinedCard(
    modifier: Modifier = Modifier,
    shape: Shape = OmniShapes.Card,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick != null) {
        OutlinedCard(onClick = onClick, shape = shape, border = border, modifier = modifier.fillMaxWidth(), content = content)
    } else {
        OutlinedCard(shape = shape, border = border, modifier = modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun OmniSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = OmniSpacing.Sm)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun OmniExpandableCard(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    body: @Composable ColumnScope.() -> Unit
) {
    val reducedMotion = rememberReducedMotionEnabled()
    OmniFilledCard(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = OmniSpacing.TouchTargetMin)
                    .clickable(role = Role.Button, onClick = onToggle)
                    .semantics {
                        stateDescription = if (expanded) "Expanded" else "Collapsed"
                    }
                    .padding(OmniSpacing.CardPadding)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.titleMedium)
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = if (expanded) "Hide" else "Show",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(OmniMotion.containerExpandTween(reducedMotion)) + fadeIn(OmniMotion.fastEffectsTween(reducedMotion)),
                exit = shrinkVertically(OmniMotion.containerExpandTween(reducedMotion)) + fadeOut(OmniMotion.fastEffectsTween(reducedMotion))
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(OmniSpacing.Sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = OmniSpacing.CardPadding,
                            end = OmniSpacing.CardPadding,
                            bottom = OmniSpacing.CardPadding
                        ),
                    content = body
                )
            }
        }
    }
}

@Composable
fun OmniConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel",
    isDestructive: Boolean = false,
    confirmEnabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = OmniShapes.Dialog,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = icon,
        title = { Text(text = title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(text = message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            if (isDestructive) {
                OmniDestructiveButton(onClick = onConfirm, enabled = confirmEnabled) {
                    Text(confirmLabel)
                }
            } else {
                OmniPrimaryButton(onClick = onConfirm, enabled = confirmEnabled) {
                    Text(confirmLabel)
                }
            }
        },
        dismissButton = {
            OmniTextButton(onClick = onDismiss) {
                Text(dismissLabel)
            }
        }
    )
}
