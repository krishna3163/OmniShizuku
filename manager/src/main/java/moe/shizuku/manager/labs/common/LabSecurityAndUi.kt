package moe.shizuku.manager.labs.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.theme.OmniTokens
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.SolidColor
import moe.shizuku.manager.ui.compose.GlassPillSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LabPermissionStatusChip(
    status: PermissionStatus,
    mode: ExecutionMode? = null,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = when (status) {
        PermissionStatus.AVAILABLE -> Triple(
            OmniTokens.semanticSuccess().copy(alpha = 0.14f),
            OmniTokens.semanticSuccess(),
            Icons.Outlined.CheckCircle
        )
        PermissionStatus.SHIZUKU_DISCONNECTED,
        PermissionStatus.ADB_AUTH_REQUIRED,
        PermissionStatus.PERMISSION_REQUIRED -> Triple(
            OmniTokens.semanticWarning().copy(alpha = 0.16f),
            OmniTokens.semanticWarning(),
            Icons.Outlined.Lock
        )
        PermissionStatus.ROOT_UNAVAILABLE,
        PermissionStatus.UNSUPPORTED_ANDROID_VERSION,
        PermissionStatus.OEM_RESTRICTED -> Triple(
            OmniTokens.semanticError().copy(alpha = 0.14f),
            OmniTokens.semanticError(),
            Icons.Outlined.ErrorOutline
        )
    }
    val text = if (status.isReady && mode != null) {
        "${status.label} · ${mode.displayName}"
    } else {
        status.label
    }
    GlassPillSurface(
        containerColor = bg,
        borderBrush = SolidColor(fg.copy(alpha = 0.35f)),
        shape = CircleShape,
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            Text(
                text = text,
                color = fg,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun LabCapabilityBanner(
    capability: LabCapability,
    onAction: (() -> Unit)? = null,
    actionLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val accent = when (capability.status) {
        PermissionStatus.AVAILABLE -> MaterialTheme.colorScheme.primary
        PermissionStatus.SHIZUKU_DISCONNECTED,
        PermissionStatus.PERMISSION_REQUIRED,
        PermissionStatus.ADB_AUTH_REQUIRED -> OmniTokens.semanticWarning()
        else -> OmniTokens.semanticError()
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                LabPermissionStatusChip(
                    status = capability.status,
                    mode = capability.activeMode
                )
                if (actionLabel != null && onAction != null && !capability.isAvailable) {
                    TextButton(onClick = onAction) {
                        Text(actionLabel, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Text(
                text = capability.statusReason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            capability.oemNote?.let { note ->
                Text(
                    text = "Device note: $note",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun LabConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String = "Confirm",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (isDestructive) Icons.Outlined.WarningAmber else Icons.Outlined.Shield,
                contentDescription = null,
                tint = if (isDestructive) OmniTokens.semanticError() else MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(title) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (isDestructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = OmniTokens.semanticError(),
                        contentColor = Color.White
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun LabOperationHistoryDialog(
    title: String,
    entries: List<LabOperationLogEntry>,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.History, contentDescription = null) },
        title = { Text(title) },
        text = {
            if (entries.isEmpty()) {
                Text(
                    "No operations recorded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier.height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(entries, key = { it.id }) { entry ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "${entry.action} · ${entry.target}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (entry.success) "OK" else "FAIL",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (entry.success) OmniTokens.semanticSuccess() else OmniTokens.semanticError(),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "${formatter.format(Date(entry.timestampMs))} · ${entry.mode.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (entry.summary.isNotBlank()) {
                                    Text(
                                        text = entry.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        dismissButton = {
            if (entries.isNotEmpty()) {
                TextButton(onClick = onClear) { Text("Clear") }
            }
        }
    )
}
