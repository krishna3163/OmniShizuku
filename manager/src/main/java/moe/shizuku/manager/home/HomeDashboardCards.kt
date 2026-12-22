package moe.shizuku.manager.home

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.compat.DeviceCompatibilityHelper
import moe.shizuku.manager.manage.DeviceInfo
import moe.shizuku.manager.model.ServiceStatus
import moe.shizuku.manager.ui.component.LiveDeviceMetrics
import moe.shizuku.manager.ui.component.LiveMetricsCollector
import moe.shizuku.manager.ui.component.SparklineCanvas
import moe.shizuku.manager.ui.component.appendHistorySample
import moe.shizuku.manager.ui.component.formatDataSize
import moe.shizuku.manager.ui.component.formatGigabytes
import moe.shizuku.manager.ui.component.formatSpeed
import moe.shizuku.manager.ui.component.formatUptime
import moe.shizuku.manager.ui.components.actions.OmniTonalButton
import moe.shizuku.manager.ui.components.communication.OmniStatusBadge
import moe.shizuku.manager.ui.components.communication.OmniStatusTone
import moe.shizuku.manager.ui.theme.OmniDarkSemanticColors
import moe.shizuku.manager.ui.theme.OmniLightSemanticColors
import moe.shizuku.manager.ui.theme.OmniShapes
import moe.shizuku.manager.ui.theme.OmniSpacing
import java.util.Locale

@Composable
private fun semanticSuccessAccent(): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (isDark) OmniDarkSemanticColors.success else OmniLightSemanticColors.success
}

@Composable
private fun semanticWarningAccent(): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (isDark) OmniDarkSemanticColors.warning else OmniLightSemanticColors.warning
}

@Composable
internal fun HomeLiveDeviceInfoSection(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var isStarted by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isStarted = true
                Lifecycle.Event.ON_STOP -> isStarted = false
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val collector = remember(context) { LiveMetricsCollector(context) }
    var metrics by remember { mutableStateOf(LiveDeviceMetrics()) }
    val cpuHistory = remember { mutableStateListOf<Float>() }
    val ramHistory = remember { mutableStateListOf<Float>() }
    val tempHistory = remember { mutableStateListOf<Float>() }
    val rxHistory = remember { mutableStateListOf<Float>() }
    val txHistory = remember { mutableStateListOf<Float>() }
    var historyLevels by remember { mutableStateOf<List<Float>>(emptyList()) }
    var historyTemps by remember { mutableStateOf<List<Float>>(emptyList()) }

    LaunchedEffect(isStarted) {
        if (!isStarted) return@LaunchedEffect
        val history = withContext(Dispatchers.IO) {
            runCatching { DeviceInfo.snapshot()?.history.orEmpty() }.getOrDefault(emptyList())
        }
        historyLevels = history.mapNotNull { it.level?.toFloat() }
        historyTemps = history.mapNotNull { it.temperatureC?.toFloat() }
    }

    LaunchedEffect(isStarted, collector) {
        if (!isStarted) {
            collector.reset()
            return@LaunchedEffect
        }
        collector.reset()
        while (isActive) {
            val sampled = withContext(Dispatchers.IO) { collector.sample() }
            metrics = sampled
            sampled.cpuPercent?.toFloat()?.coerceIn(0f, 100f)?.let { appendHistorySample(cpuHistory, it) }
            if (sampled.ramTotalBytes > 0) {
                val ramPct = (sampled.ramUsedBytes.toFloat() / sampled.ramTotalBytes.toFloat() * 100f).coerceIn(0f, 100f)
                appendHistorySample(ramHistory, ramPct)
            }
            sampled.batteryTemperatureC?.toFloat()?.coerceIn(0f, 80f)?.let { appendHistorySample(tempHistory, it) }
            sampled.rxSpeedBps?.let { appendHistorySample(rxHistory, (it / 1024.0).toFloat().coerceAtLeast(0f)) }
            sampled.txSpeedBps?.let { appendHistorySample(txHistory, (it / 1024.0).toFloat().coerceAtLeast(0f)) }
            delay(2000L)
        }
    }

    val successColor = semanticSuccessAccent()
    val warningColor = semanticWarningAccent()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OmniShapes.Card,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Device Performance & Status",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Real-time hardware telemetry and diagnostics",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OmniStatusBadge(
                    label = "Live",
                    tone = OmniStatusTone.SUCCESS
                )
            }

            // Hardware Resources Grid
            Text(
                text = "Hardware Resources",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val ramPct = if (metrics.ramTotalBytes > 0) {
                ((metrics.ramUsedBytes.toDouble() / metrics.ramTotalBytes.toDouble()) * 100).toInt().coerceIn(0, 100)
            } else 0
            val storageFraction = if (metrics.storageTotalBytes > 0) {
                (metrics.storageUsedBytes.toDouble() / metrics.storageTotalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
            } else 0f
            val storagePct = (storageFraction * 100).toInt()
            val tempC = metrics.batteryTemperatureC ?: 0.0

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Row 1: CPU & RAM
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryGridTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.DonutLarge,
                        label = "CPU",
                        value = "${metrics.cpuCores} cores",
                        accentColor = MaterialTheme.colorScheme.primary,
                        samples = cpuHistory.toList(),
                        maxScale = 100f,
                        autoScale = true,
                        minSpan = 10f,
                        footer = metrics.cpuPercent?.let { String.format(Locale.US, "%.1f%% active", it) } ?: "Sampling…"
                    )
                    TelemetryGridTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Memory,
                        label = "RAM",
                        value = "$ramPct%",
                        accentColor = successColor,
                        samples = ramHistory.toList(),
                        maxScale = 100f,
                        autoScale = true,
                        minSpan = 4f,
                        footer = "${formatGigabytes(metrics.ramUsedBytes)} / ${formatGigabytes(metrics.ramTotalBytes)} GB"
                    )
                }

                // Row 2: Thermal & Storage
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryGridTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Thermostat,
                        label = "Thermal",
                        value = metrics.batteryTemperatureC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "—",
                        accentColor = warningColor,
                        samples = tempHistory.toList(),
                        maxScale = 70f,
                        autoScale = true,
                        minSpan = 2f,
                        footer = if (tempC >= 42.0) "Warm state" else "Normal range"
                    )
                    StorageGridTile(
                        modifier = Modifier.weight(1f),
                        storagePct = storagePct,
                        storageFraction = storageFraction,
                        footer = "${formatGigabytes(metrics.storageUsedBytes)} / ${formatGigabytes(metrics.storageTotalBytes)} GB"
                    )
                }

                // Row 3: Download & Upload
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryGridTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.ArrowDownward,
                        label = "Download",
                        value = formatSpeed(metrics.rxSpeedBps),
                        accentColor = MaterialTheme.colorScheme.primary,
                        samples = rxHistory.toList(),
                        maxScale = null,
                        footer = "Total ${formatDataSize(metrics.totalRxBytes)}"
                    )
                    TelemetryGridTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.ArrowUpward,
                        label = "Upload",
                        value = formatSpeed(metrics.txSpeedBps),
                        accentColor = successColor,
                        samples = txHistory.toList(),
                        maxScale = null,
                        footer = "Total ${formatDataSize(metrics.totalTxBytes)}"
                    )
                }

                // Row 4: Battery History & Temperature History (from DeviceInfo / dumpsys batterystats)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryGridTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.BatteryChargingFull,
                        label = "Battery History",
                        value = historyLevels.lastOrNull()?.let { "${it.toInt()}%" } ?: "—",
                        accentColor = MaterialTheme.colorScheme.primary,
                        samples = historyLevels,
                        maxScale = 100f,
                        autoScale = true,
                        minSpan = 5f,
                        footer = if (historyLevels.size >= 2) {
                            "${historyLevels.first().toInt()}% → ${historyLevels.last().toInt()}%"
                        } else {
                            "Waiting for stats…"
                        }
                    )
                    TelemetryGridTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Thermostat,
                        label = "Temp History",
                        value = historyTemps.lastOrNull()?.let { String.format(Locale.US, "%.1f °C", it) } ?: "—",
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        samples = historyTemps,
                        maxScale = 70f,
                        autoScale = true,
                        minSpan = 2f,
                        footer = if (historyTemps.size >= 2) {
                            String.format(Locale.US, "%.0f–%.0f °C", historyTemps.min(), historyTemps.max())
                        } else {
                            "Waiting for stats…"
                        }
                    )
                }
            }

            // Battery & Power Telemetry
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Battery & Power Telemetry",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BatteryTile(
                        modifier = Modifier.weight(1f),
                        label = "Status",
                        value = "${metrics.batteryStatus} (${metrics.batteryLevel}%)"
                    )
                    BatteryTile(
                        modifier = Modifier.weight(1f),
                        label = "Power Source",
                        value = metrics.batteryPlugged
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BatteryTile(
                        modifier = Modifier.weight(1f),
                        label = "Temperature",
                        value = metrics.batteryTemperatureC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "—",
                        monospace = true
                    )
                    BatteryTile(
                        modifier = Modifier.weight(1f),
                        label = "Health · Tech",
                        value = "${metrics.batteryHealth} · ${metrics.batteryTechnology}",
                        valueColor = successColor
                    )
                }

                metrics.batteryVoltageMv?.let { mv ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = OmniShapes.CardCompact,
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Voltage",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = String.format(Locale.US, "%.2f V", mv / 1000.0),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // System & Kernel Architecture
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "System & Kernel Architecture",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = OmniShapes.CardCompact,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ArchSpecRow("Device Model", metrics.deviceModel)
                        ArchSpecRow("Android Release", metrics.androidVersion)
                        ArchSpecRow(
                            label = "Kernel Version",
                            value = metrics.kernelRelease,
                            monospace = true,
                            valueColor = MaterialTheme.colorScheme.primary
                        )
                        ArchSpecRow(
                            label = "Architecture & ABI",
                            value = "${metrics.architecture} (${metrics.cpuCores} Cores)",
                            monospace = true
                        )
                        ArchSpecRow(
                            label = "System Uptime",
                            value = formatUptime(metrics.uptimeMillis),
                            monospace = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryGridTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    value: String,
    accentColor: Color,
    samples: List<Float>,
    maxScale: Float?,
    autoScale: Boolean = false,
    minSpan: Float = 1f,
    footer: String
) {
    Surface(
        modifier = modifier,
        shape = OmniShapes.CardCompact,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = accentColor,
                    maxLines = 1
                )
            }

            if (samples.size >= 2) {
                SparklineCanvas(
                    samples = samples,
                    lineColor = accentColor,
                    maxScale = maxScale,
                    autoScale = autoScale,
                    minSpan = minSpan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.3f))
                    )
                }
            }

            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StorageGridTile(
    modifier: Modifier = Modifier,
    storagePct: Int,
    storageFraction: Float,
    footer: String
) {
    val animatedStorageFraction by animateFloatAsState(
        targetValue = storageFraction.coerceIn(0.02f, 1f),
        animationSpec = tween(durationMillis = 500),
        label = "homeStorageProgress"
    )
    val accent = MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier,
        shape = OmniShapes.CardCompact,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storage,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Storage",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "$storagePct%",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = accent,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedStorageFraction)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
            }

            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BatteryTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    monospace: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Surface(
        modifier = modifier,
        shape = OmniShapes.CardCompact,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ArchSpecRow(
    label: String,
    value: String,
    monospace: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
internal fun HomeDiagnosticsCard(
    status: ServiceStatus,
    grantedCount: Int,
    isRooted: Boolean,
    watchdogEnabled: Boolean,
    dhizukuEnabled: Boolean,
    tcpMode: Boolean,
    launchMode: Int,
    diagnosticsText: String,
    onCopyDiagnostics: (String) -> Unit
) {
    val context = LocalContext.current
    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: BuildConfig.VERSION_NAME
        }.getOrDefault(BuildConfig.VERSION_NAME)
    }
    val compat = remember { DeviceCompatibilityHelper.inspectCurrentDevice() }
    val launchText = when (launchMode) {
        ShizukuSettings.LaunchMethod.ROOT -> "root"
        ShizukuSettings.LaunchMethod.ADB -> "adb"
        ShizukuSettings.LaunchMethod.DHIZUKU -> "dhizuku"
        else -> "unknown"
    }
    fun onOff(enabled: Boolean) = if (enabled) "on" else "off"

    val successColor = semanticSuccessAccent()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = OmniShapes.Card,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.home_diagnostics_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                OmniStatusBadge(
                    label = if (status.isRunning) "Running" else "Stopped",
                    tone = if (status.isRunning) OmniStatusTone.SUCCESS else OmniStatusTone.WARNING
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = OmniShapes.CardCompact,
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ArchSpecRow(
                        label = "App",
                        value = "$versionName (${BuildConfig.VERSION_CODE})",
                        monospace = true
                    )
                    ArchSpecRow(
                        label = "Android / SDK",
                        value = "${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT} / ${Build.VERSION.CODENAME}",
                        monospace = true
                    )
                    ArchSpecRow(
                        label = "Service · UID · API",
                        value = "${if (status.isRunning) "running" else "stopped"} · ${status.uid} · ${status.apiVersion}.${status.patchVersion}",
                        monospace = true,
                        valueColor = if (status.isRunning) successColor else MaterialTheme.colorScheme.onSurface
                    )
                    ArchSpecRow(
                        label = "SELinux",
                        value = status.seContext ?: "unknown",
                        monospace = true,
                        valueColor = MaterialTheme.colorScheme.primary
                    )
                    ArchSpecRow(
                        label = "ADB · Authorized",
                        value = "${if (status.permission) "full" else "limited"} · $grantedCount apps",
                        monospace = true
                    )
                    ArchSpecRow(
                        label = "ErrorProtect · Dhizuku · TCP",
                        value = "${onOff(watchdogEnabled)} · ${onOff(dhizukuEnabled)} · ${onOff(tcpMode)}",
                        monospace = true
                    )
                    ArchSpecRow(
                        label = "Launch · Root",
                        value = "$launchText · ${if (isRooted) "available" else "unavailable"}",
                        monospace = true
                    )
                    ArchSpecRow(
                        label = "OEM Profile",
                        value = "${compat.oemFamily.displayName} (${compat.backgroundRestrictionRisk})",
                        monospace = true
                    )
                    ArchSpecRow(
                        label = "Wireless ADB",
                        value = if (compat.wirelessAdbSupported) "Supported (API 30+)" else "USB / Root (< API 30)",
                        monospace = true,
                        valueColor = if (compat.wirelessAdbSupported) successColor else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            OmniTonalButton(
                onClick = { onCopyDiagnostics(diagnosticsText) }
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(OmniSpacing.Sm))
                Text(
                    text = stringResource(R.string.home_diagnostics_copy),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}
