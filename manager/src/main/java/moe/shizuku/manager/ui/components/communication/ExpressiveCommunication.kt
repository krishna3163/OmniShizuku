package moe.shizuku.manager.ui.components.communication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.components.actions.OmniTonalButton
import moe.shizuku.manager.ui.theme.OmniDesignTokens
import moe.shizuku.manager.ui.theme.OmniShapes
import moe.shizuku.manager.ui.theme.OmniSpacing

enum class OmniStatusTone {
    SUCCESS,
    WARNING,
    ERROR,
    INFO,
    NEUTRAL
}

@Composable
fun OmniStatusBadge(
    label: String,
    tone: OmniStatusTone,
    modifier: Modifier = Modifier
) {
    val semantic = OmniDesignTokens.colors
    val (bg: Color, fg: Color) = when (tone) {
        OmniStatusTone.SUCCESS -> semantic.successContainer to semantic.onSuccessContainer
        OmniStatusTone.WARNING -> semantic.warningContainer to semantic.onWarningContainer
        OmniStatusTone.ERROR -> semantic.errorContainer to semantic.onErrorContainer
        OmniStatusTone.INFO -> semantic.infoContainer to semantic.onInfoContainer
        OmniStatusTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = bg,
        contentColor = fg,
        shape = OmniShapes.Badge,
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun OmniLinearProgress(
    progress: Float?,
    modifier: Modifier = Modifier
) {
    if (progress != null) {
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            strokeCap = StrokeCap.Round,
            modifier = modifier.fillMaxWidth()
        )
    } else {
        LinearProgressIndicator(
            strokeCap = StrokeCap.Round,
            modifier = modifier.fillMaxWidth()
        )
    }
}

@Composable
fun OmniCircularProgress(
    modifier: Modifier = Modifier,
    progress: Float? = null
) {
    if (progress != null) {
        CircularProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            strokeCap = StrokeCap.Round,
            modifier = modifier.size(32.dp)
        )
    } else {
        CircularProgressIndicator(
            strokeCap = StrokeCap.Round,
            modifier = modifier.size(32.dp)
        )
    }
}

@Composable
fun OmniSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        Snackbar(
            snackbarData = data,
            shape = OmniShapes.Medium,
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            actionColor = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun OmniLoadingState(
    message: String,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OmniSpacing.Md),
        modifier = modifier
            .fillMaxWidth()
            .padding(OmniSpacing.Xxl)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        OmniCircularProgress()
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun OmniEmptyState(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(OmniSpacing.Sm),
        modifier = modifier
            .fillMaxWidth()
            .padding(OmniSpacing.Xxl)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionLabel != null && onAction != null) {
            OmniTonalButton(
                onClick = onAction,
                modifier = Modifier
                    .padding(top = OmniSpacing.Sm)
                    .defaultMinSize(minHeight = OmniSpacing.TouchTargetMin)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun OmniErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null
) {
    val semantic = OmniDesignTokens.colors
    Surface(
        color = semantic.errorContainer,
        contentColor = semantic.onErrorContainer,
        shape = OmniShapes.Card,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(OmniSpacing.Sm),
            modifier = Modifier
                .padding(OmniSpacing.Lg)
                .semantics { liveRegion = LiveRegionMode.Assertive }
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            Text(text = message, style = MaterialTheme.typography.bodyMedium)
            if (retryLabel != null && onRetry != null) {
                FilledTonalButton(
                    onClick = onRetry,
                    shape = OmniShapes.Button,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = semantic.error.copy(alpha = 0.14f),
                        contentColor = semantic.onErrorContainer
                    ),
                    modifier = Modifier
                        .padding(top = OmniSpacing.Xs)
                        .defaultMinSize(minHeight = OmniSpacing.TouchTargetMin)
                ) {
                    Text(retryLabel)
                }
            }
        }
    }
}
