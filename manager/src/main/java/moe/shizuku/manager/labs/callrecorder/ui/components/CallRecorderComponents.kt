package moe.shizuku.manager.labs.callrecorder.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.labs.callrecorder.domain.model.CallRecordEntry
import moe.shizuku.manager.labs.callrecorder.domain.model.DiagnosticLevel
import moe.shizuku.manager.labs.callrecorder.domain.model.PlaybackState
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sin

@Composable
fun AnimatedRecordingWaveform(
    amplitude: Float,
    isActive: Boolean,
    isPaused: Boolean,
    modifier: Modifier = Modifier
) {
    val barCount = 24
    val baseColor = when {
        isActive && !isPaused -> ToolboxPalette.SwitchOrange
        isPaused -> ToolboxPalette.TextSecondary.copy(alpha = 0.6f)
        else -> ToolboxPalette.Divider
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until barCount) {
            val waveFactor = 0.35f + 0.65f * kotlin.math.abs(sin((i + 1) * 0.55).toFloat())
            val targetFraction = when {
                isActive && !isPaused -> (0.18f + amplitude.coerceIn(0f, 1f) * 0.82f * waveFactor).coerceIn(0.14f, 1f)
                isPaused -> 0.16f + 0.12f * waveFactor
                else -> 0.12f
            }
            val animated by animateFloatAsState(
                targetValue = targetFraction,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "waveBar$i"
            )
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height((48f * animated).dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(baseColor)
            )
        }
    }
}

@Composable
fun DiagnosticBadge(level: DiagnosticLevel, modifier: Modifier = Modifier) {
    val (bg, fg) = when (level) {
        DiagnosticLevel.SUPPORTED -> Color(0xFF16A34A).copy(alpha = 0.14f) to Color(0xFF15803D)
        DiagnosticLevel.BEST_EFFORT -> ToolboxPalette.PlugActiveBlueGrey.copy(alpha = 0.45f) to ToolboxPalette.BannerText
        DiagnosticLevel.EXPERIMENTAL -> Color(0xFFD97706).copy(alpha = 0.16f) to Color(0xFFB45309)
        DiagnosticLevel.ACTION_NEEDED -> Color(0xFFEAB308).copy(alpha = 0.20f) to Color(0xFF854D0E)
        DiagnosticLevel.UNAVAILABLE -> ToolboxPalette.SwitchOrange.copy(alpha = 0.22f) to ToolboxPalette.SwitchOrange
    }
    Surface(
        color = bg,
        contentColor = fg,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Text(
            text = level.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun AudioPlayerBar(
    entry: CallRecordEntry,
    playback: PlaybackState,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurfaceElevated, contentColor = ToolboxPalette.TextPrimary),
        border = BorderStroke(1.dp, ToolboxPalette.PlugActiveBlueGrey),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = CircleShape,
                    color = ToolboxPalette.ActivePillBg,
                    contentColor = ToolboxPalette.ActivePillText,
                    modifier = Modifier.size(40.dp)
                ) {
                    IconButton(onClick = onTogglePlay) {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (playback.isPlaying) "Pause" else "Play"
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = playback.errorMessage ?: "${formatDuration(playback.positionMs)} / ${formatDuration(playback.durationMs.coerceAtLeast(entry.durationMs))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (playback.errorMessage != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            ToolboxPalette.TextSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close player")
                }
            }
            val duration = playback.durationMs.coerceAtLeast(entry.durationMs).coerceAtLeast(1L)
            Slider(
                value = (playback.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f),
                onValueChange = { fraction -> onSeekTo((fraction * duration).toLong()) },
                colors = SliderDefaults.colors(
                    thumbColor = ToolboxPalette.SwitchOrange,
                    activeTrackColor = ToolboxPalette.SwitchOrange,
                    inactiveTrackColor = ToolboxPalette.Divider
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun LegalConsentDialog(
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ToolboxPalette.CardSurfaceElevated,
        titleContentColor = ToolboxPalette.TextPrimary,
        textContentColor = ToolboxPalette.TextSecondary,
        icon = {
            Icon(
                Icons.Outlined.Gavel,
                contentDescription = null,
                tint = ToolboxPalette.SwitchOrange
            )
        },
        title = { Text("Call Recording Consent Notice") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Call-recording laws differ by country and region. In many jurisdictions, you must obtain consent from all parties before recording a conversation.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "OmniShizuku does not play automatic consent announcements, upload audio to the cloud, or record silently. You are solely responsible for complying with applicable laws.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ToolboxPalette.TextSecondary
                )
                Text(
                    "Note: Android restricts third-party apps from capturing two-sided cellular audio directly. Shizuku does not bypass CAPTURE_AUDIO_OUTPUT restrictions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ToolboxPalette.TextSecondary
                )
            }
        },
        confirmButton = {
            Button(onClick = onAccept) {
                Text("I Understand")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun RenameRecordingDialog(
    entry: CallRecordEntry,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(entry.id) { mutableStateOf(entry.title) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ToolboxPalette.CardSurfaceElevated,
        titleContentColor = ToolboxPalette.TextPrimary,
        textContentColor = ToolboxPalette.TextSecondary,
        title = { Text("Rename Recording") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("Title") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun DeleteRecordingDialog(
    entry: CallRecordEntry,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ToolboxPalette.CardSurfaceElevated,
        titleContentColor = ToolboxPalette.TextPrimary,
        textContentColor = ToolboxPalette.TextSecondary,
        icon = {
            Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = null,
                tint = ToolboxPalette.SwitchOrange
            )
        },
        title = { Text("Delete Recording?") },
        text = {
            Text(
                "\"${entry.title}\" (${formatFileSize(entry.sizeBytes)}) will be permanently removed from this device.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ToolboxPalette.SwitchOrange,
                    contentColor = ToolboxPalette.TextPrimary
                )
            ) {
                Text("Delete")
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
fun RecordingDetailsDialog(
    entry: CallRecordEntry,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy · HH:mm:ss", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ToolboxPalette.CardSurfaceElevated,
        titleContentColor = ToolboxPalette.TextPrimary,
        textContentColor = ToolboxPalette.TextSecondary,
        icon = { Icon(Icons.Outlined.Info, contentDescription = null, tint = ToolboxPalette.SwitchOrange) },
        title = { Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailRow("Direction", entry.direction.displayName)
                if (!entry.phoneLabel.isNullOrBlank()) {
                    DetailRow("Number / Label", entry.phoneLabel)
                }
                DetailRow("Recorded", dateFormat.format(Date(entry.createdAtMs)))
                DetailRow("Duration", formatDuration(entry.durationMs))
                DetailRow("File size", formatFileSize(entry.sizeBytes))
                DetailRow("Format", entry.format.displayName)
                DetailRow("Audio source", entry.audioSource.displayName)
                DetailRow("Sample rate", "${entry.sampleRateHz / 1000} kHz")
                DetailRow("Bitrate", "${entry.bitRateBps / 1000} kbps")
                DetailRow("File name", entry.fileName)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = ToolboxPalette.TextSecondary)
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
