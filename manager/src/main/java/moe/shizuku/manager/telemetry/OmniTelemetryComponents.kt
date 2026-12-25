package moe.shizuku.manager.telemetry

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MintGreen = Color(0xFF7FE0CC)
private val WarmAmber = Color(0xFFFFB74D)
private val AlertCoral = Color(0xFFFFB4AB)

@Composable
fun rememberLiveTelemetry(activeContext: String, intervalMs: Long = 2000L): TelemetrySnapshot {
    val context = LocalContext.current
    val snapshot by OmniTelemetryEngine.snapshot.collectAsState()

    LaunchedEffect(activeContext) {
        OmniTelemetryEngine.init(context)
        OmniTelemetryEngine.setActiveContext(activeContext)
        while (true) {
            withContext(Dispatchers.IO) {
                OmniTelemetryEngine.sample(context, activeContext)
            }
            delay(intervalMs)
        }
    }
    return snapshot
}

@Composable
fun TelemetryHealthBadge(health: TelemetryHealth, modifier: Modifier = Modifier) {
    val (bg, fg) = when (health) {
        TelemetryHealth.OPTIMAL -> MintGreen.copy(alpha = 0.16f) to MintGreen
        TelemetryHealth.WARM -> WarmAmber.copy(alpha = 0.18f) to WarmAmber
        TelemetryHealth.HIGH -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Text(
            text = health.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun TelemetryChip(
    label: String,
    dotColor: Color? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

/**
 * Compact horizontal pill bar showing live Shizuku binder ping, RAM %, thermal temp,
 * refresh rate (Hz), and thermal health badge. Tapping any pill opens the full Telemetry Sheet.
 */
@Composable
fun TelemetryPillStrip(
    activeContext: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val enabled by OmniTelemetryEngine.enabled.collectAsState()
    LaunchedEffect(Unit) { OmniTelemetryEngine.init(context) }

    if (!enabled) return

    val snap = rememberLiveTelemetry(activeContext)
    var showSheet by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TelemetryChip(
            label = if (snap.shizukuRunning) "Shizuku ${snap.binderLatencyMs}ms" else "Stopped",
            dotColor = if (snap.shizukuRunning) MintGreen else AlertCoral,
            onClick = { showSheet = true }
        )
        TelemetryChip(
            label = "RAM ${(snap.ramPercent * 100).toInt()}%",
            onClick = { showSheet = true }
        )
        TelemetryChip(
            label = "${"%.1f".format(snap.batteryTempC)}°C",
            dotColor = when (snap.health) {
                TelemetryHealth.OPTIMAL -> MintGreen
                TelemetryHealth.WARM -> WarmAmber
                TelemetryHealth.HIGH -> AlertCoral
            },
            onClick = { showSheet = true }
        )
        TelemetryChip(
            label = "${snap.refreshRateHz} Hz",
            onClick = { showSheet = true }
        )
        TelemetryChip(
            label = "${snap.batteryPercent}%",
            onClick = { showSheet = true }
        )
        TelemetryHealthBadge(
            health = snap.health,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable { showSheet = true }
        )
    }

    if (showSheet) {
        OmniTelemetrySheet(
            snapshot = snap,
            onDismiss = { showSheet = false }
        )
    }
}

@Composable
fun TelemetrySparkline(
    points: List<Float>,
    color: Color,
    modifier: Modifier = Modifier
) {
    val safe = if (points.size >= 2) points else listOf(0.25f, 0.25f)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stepX = w / (safe.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()

        safe.forEachIndexed { idx, value ->
            val x = idx * stepX
            val y = h - (value.coerceIn(0f, 1f) * (h - 6f)) - 3f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(color.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = color,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun TelemetryArcGauge(
    progress: Float,
    color: Color,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val strokePx = 5.dp.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
        drawArc(
            color = trackColor,
            startAngle = 135f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
        drawArc(
            color = color,
            startAngle = 135f,
            sweepAngle = 270f * progress.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun TelemetryBarHistogram(
    values: List<Int>,
    color: Color,
    modifier: Modifier = Modifier
) {
    val safe = if (values.isNotEmpty()) values else List(7) { 0 }
    val maxVal = safe.maxOrNull()?.coerceAtLeast(1) ?: 1
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Canvas(modifier = modifier) {
        val count = safe.size
        val gap = 8.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4f)
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        safe.forEachIndexed { idx, v ->
            val left = idx * (barWidth + gap)
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(left, 0f),
                size = Size(barWidth, size.height),
                cornerRadius = radius
            )
            if (v > 0) {
                val frac = (v.toFloat() / maxVal.toFloat()).coerceIn(0.12f, 1f)
                val barH = size.height * frac
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, size.height - barH),
                    size = Size(barWidth, barH),
                    cornerRadius = radius
                )
            }
        }
    }
}

@Composable
fun TelemetryBentoGrid(
    snapshot: TelemetrySnapshot,
    modifier: Modifier = Modifier
) {
    val ramPctInt = (snapshot.ramPercent * 100).toInt()
    val storagePctInt = (snapshot.storagePercent * 100).toInt()
    val tempColor = when (snapshot.health) {
        TelemetryHealth.OPTIMAL -> MintGreen
        TelemetryHealth.WARM -> WarmAmber
        TelemetryHealth.HIGH -> AlertCoral
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BentoGaugeCard(
                title = "RAM Used",
                value = "$ramPctInt%",
                subtitle = "${snapshot.ramUsedMb} / ${snapshot.ramTotalMb} MB",
                progress = snapshot.ramPercent,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            BentoGaugeCard(
                title = "Storage",
                value = "$storagePctInt%",
                subtitle = "${"%.0f".format(snapshot.storageUsedGb)} / ${"%.0f".format(snapshot.storageTotalGb)} GB",
                progress = snapshot.storagePercent,
                color = MintGreen,
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BentoSparkCard(
                title = "Thermal",
                value = "${"%.1f".format(snapshot.batteryTempC)}°C",
                subtitle = "Battery ${snapshot.batteryPercent}%",
                points = snapshot.tempHistory,
                color = tempColor,
                modifier = Modifier.weight(1f)
            )
            BentoSparkCard(
                title = "Binder Ping",
                value = if (snapshot.shizukuRunning) "${snapshot.binderLatencyMs} ms" else "Offline",
                subtitle = "${snapshot.refreshRateHz} Hz display",
                points = snapshot.latencyHistory,
                color = if (snapshot.shizukuRunning) MintGreen else AlertCoral,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BentoGaugeCard(
    title: String,
    value: String,
    subtitle: String,
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TelemetryArcGauge(progress = progress, color = color, size = 44.dp)
        }
    }
}

@Composable
private fun BentoSparkCard(
    title: String,
    value: String,
    subtitle: String,
    points: List<Float>,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            TelemetrySparkline(
                points = points,
                color = color,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TelemetryTerminalFeed(
    events: List<TelemetryEvent>,
    maxItems: Int = 12,
    modifier: Modifier = Modifier
) {
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (events.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No local telemetry events recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            events.take(maxItems).forEach { ev ->
                val ok = ev.exitCode == 0
                val dotColor = if (ok) MintGreen else AlertCoral
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "[${ev.source}] ${ev.message}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = fmt.format(Date(ev.timestampMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "exit ${ev.exitCode}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = dotColor
                                )
                                ev.durationMs?.let { dur ->
                                    Text(
                                        text = "${dur} ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmniTelemetrySheet(
    snapshot: TelemetrySnapshot,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val events by OmniTelemetryEngine.events.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Live Telemetry",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "On-device only · Active: ${snapshot.activeContext}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TelemetryHealthBadge(health = snapshot.health)
            }

            // Expressive wavy bar representing live memory pressure
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "System Memory Load (${(snapshot.ramPercent * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                LinearWavyProgressIndicator(
                    progress = { snapshot.ramPercent.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 2x2 Bento KPI Grid (Arc gauges + sparklines)
            TelemetryBentoGrid(snapshot = snapshot)

            // RAM Trend sparkline card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "RAM TREND (LAST ${snapshot.ramHistory.size.coerceAtLeast(2)} SAMPLES)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    TelemetrySparkline(
                        points = snapshot.ramHistory,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    )
                }
            }

            // Activity histogram
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "SESSION ACTIVITY",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    TelemetryBarHistogram(
                        values = snapshot.activityBuckets,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                    )
                }
            }

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        OmniTelemetryEngine.copyReportToClipboard(context)
                        Toast.makeText(context, "Redacted telemetry report copied", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy report")
                }
                OutlinedButton(
                    onClick = { OmniTelemetryEngine.clearEvents() },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear log")
                }
            }

            // Live redacted terminal event log
            Text(
                text = "REDACTED EVENT LOG",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
            TelemetryTerminalFeed(events = events, maxItems = 15)
        }
    }
}

/**
 * Full-width Telemetry control card for SettingsScreen.
 */
@Composable
fun OmniTelemetrySettingsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val enabled by OmniTelemetryEngine.enabled.collectAsState()
    val snap = rememberLiveTelemetry("Settings")
    var showSheet by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Analytics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Local Telemetry Strip",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "On-device metrics, sparklines & redacted logs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { OmniTelemetryEngine.setEnabled(context, it) }
                )
            }

            AnimatedVisibility(visible = enabled) {
                TelemetryBentoGrid(snapshot = snap)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = { showSheet = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Dashboard")
                }
                OutlinedButton(
                    onClick = {
                        OmniTelemetryEngine.copyReportToClipboard(context)
                        Toast.makeText(context, "Redacted telemetry report copied", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Report")
                }
            }
        }
    }

    if (showSheet) {
        OmniTelemetrySheet(
            snapshot = snap,
            onDismiss = { showSheet = false }
        )
    }
}
