package moe.shizuku.manager.ui.screen

import moe.shizuku.manager.ui.components.navigation.OmniTopAppBar

import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.components.actions.OmniTonalButton
import moe.shizuku.manager.ui.components.communication.OmniLinearProgress

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Launch
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.R
import androidx.lifecycle.Observer
import moe.shizuku.manager.adb.AdbMdns
import moe.shizuku.manager.utils.MultiDeviceShizukuManager
import moe.shizuku.manager.utils.MultiDeviceShizukuManager.PairingMode
import moe.shizuku.manager.utils.MultiDeviceShizukuManager.ShizukuDevice
import moe.shizuku.manager.utils.MultiDeviceShizukuManager.TransportType
import moe.shizuku.manager.utils.ShizukuHealthMonitor
import moe.shizuku.manager.utils.ShizukuHealthMonitor.HealthSnapshot
import moe.shizuku.manager.utils.ShizukuHealthMonitor.HealthStats
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.shareAppLog
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Timer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.rememberScrollState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MultiDeviceShizukuScreen(
    onBackPress: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var devices by remember { mutableStateOf(MultiDeviceShizukuManager.loadDevices(context)) }
    var activeDeviceId by remember { mutableStateOf(MultiDeviceShizukuManager.getActiveDeviceId(context)) }
    var healthStats by remember { mutableStateOf(ShizukuHealthMonitor.getHealthStats(context)) }
    var healthHistory by remember { mutableStateOf(ShizukuHealthMonitor.getHealthHistory(context)) }
    var discovering by remember { mutableStateOf(false) }
    var connectingDeviceId by remember { mutableStateOf<String?>(null) }
    var showAddDeviceDialog by remember { mutableStateOf(false) }
    var editingDevice by remember { mutableStateOf<ShizukuDevice?>(null) }
    var showHealthDialog by remember { mutableStateOf(false) }
    var pairingTargetDevice by remember { mutableStateOf<ShizukuDevice?>(null) }
    var showPairDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    
    // Auto-refresh health stats
    LaunchedEffect(Unit) {
        while (true) {
            val snapshot = ShizukuHealthMonitor.collectSnapshot(context)
            ShizukuHealthMonitor.recordHealthSnapshot(context, snapshot)
            healthStats = ShizukuHealthMonitor.getHealthStats(context)
            healthHistory = ShizukuHealthMonitor.getHealthHistory(context)
            delay(30000) // Refresh every 30 seconds
        }
    }

    Scaffold(
        topBar = {
            OmniTopAppBar(
                title = "Multi-Device Shizuku",
                navigationIcon = {
                    IconButton(onClick = onBackPress) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showHealthDialog = true }) {
                        Icon(Icons.Outlined.Info, contentDescription = "Health Monitor")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            OmniTonalButton(
                onClick = { 
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    showAddDeviceDialog = true 
                }
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add Device")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .then(if (devices.isEmpty()) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Current Shizuku Status
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = if (ShizukuStateMachine.isRunning()) {
                    Color(0xFF1F2A38)
                } else {
                    androidx.compose.material3.MaterialTheme.colorScheme.errorContainer
                },
                border = BorderStroke(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        color = if (ShizukuStateMachine.isRunning()) Color(0xFF22C55E).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.14f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (ShizukuStateMachine.isRunning()) Icons.Outlined.Shield else Icons.Outlined.Close,
                                contentDescription = null,
                                tint = if (ShizukuStateMachine.isRunning()) Color(0xFF4ADE80) else androidx.compose.material3.MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val statusTextColor = if (ShizukuStateMachine.isRunning()) {
                            Color.White
                        } else {
                            androidx.compose.material3.MaterialTheme.colorScheme.onErrorContainer
                        }
                        Text(
                            text = if (ShizukuStateMachine.isRunning()) "Shizuku Running" else "Shizuku Stopped",
                            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = statusTextColor
                        )
                        Text(
                            text = "Local server status",
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            color = statusTextColor.copy(alpha = 0.7f)
                        )
                    }
                    OmniOutlinedButton(onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        showHealthDialog = true
                    }) {
                        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Manage")
                    }
                }
            }

            // Health Summary
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.MonitorHeart, contentDescription = null, tint = androidx.compose.material3.MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text("Health Monitor", style = androidx.compose.material3.MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        HealthStatItem(
                            label = "Total Runtime",
                            value = "%.1fh".format(healthStats.totalRuntimeHours),
                            icon = Icons.Outlined.AccessTime
                        )
                        HealthStatItem(
                            label = "Avg Uptime",
                            value = "%.0fmin".format(healthStats.averageUptimeMinutes),
                            icon = Icons.Outlined.Timer
                        )
                        HealthStatItem(
                            label = "Crashes",
                            value = healthStats.crashCount.toString(),
                            icon = Icons.Outlined.BugReport,
                            isError = healthStats.crashCount > 0
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    OmniLinearProgress(
                        progress = (healthStats.averageUptimeMinutes / 60f).coerceIn(0f, 1f),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = healthStats.currentSessionStart?.let {
                                val duration = (System.currentTimeMillis() - it) / 1000
                                "Current session: ${duration / 3600}h ${(duration % 3600) / 60}m"
                            } ?: "No active session",
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Connected Devices
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Devices, contentDescription = null, tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Text("Connected Devices", style = androidx.compose.material3.MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }

            if (devices.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Outlined.Link, contentDescription = null, tint = androidx.compose.material3.MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "No devices configured",
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Add a Shizuku device via USB, wireless ADB, or TCP/IP",
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        OmniTonalButton(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                showAddDeviceDialog = true
                            }
                        ) {
                            Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add First Device")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(devices, key = { it.id }) { device ->
                        DeviceCard(
                            device = device,
                            isActive = device.id == activeDeviceId,
                            onActivate = {
                                MultiDeviceShizukuManager.setActiveDevice(context, device.id)
                                activeDeviceId = device.id
                            },
                            onConnect = {
                                connectingDeviceId = device.id
                                scope.launch {
                                    val success = MultiDeviceShizukuManager.connectToDevice(context, device)
                                    if (success) {
                                        devices = MultiDeviceShizukuManager.loadDevices(context)
                                        snackbarHostState.showSnackbar("Connected to ${device.displayName}")
                                    } else {
                                        snackbarHostState.showSnackbar("Failed to connect to ${device.address} (check ADB & port)")
                                    }
                                    connectingDeviceId = null
                                }
                            },
                            onDisconnect = {
                                connectingDeviceId = device.id
                                scope.launch {
                                    val success = MultiDeviceShizukuManager.disconnectDevice(context, device)
                                    if (success) {
                                        devices = MultiDeviceShizukuManager.loadDevices(context)
                                        snackbarHostState.showSnackbar("Disconnected from ${device.displayName}")
                                    } else {
                                        snackbarHostState.showSnackbar("Failed to disconnect from ${device.address}")
                                    }
                                    connectingDeviceId = null
                                }
                            },
                            onRemove = {
                                devices = MultiDeviceShizukuManager.removeDevice(context, device.id)
                                activeDeviceId = MultiDeviceShizukuManager.getActiveDeviceId(context)
                            },
                            onEdit = {
                                editingDevice = device
                            },
                            onPair = {
                                pairingTargetDevice = device
                                showPairDialog = true
                            },
                            connecting = connectingDeviceId == device.id,
                        )
                    }
                }
            }

            // Discover Devices Section
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(
                                modifier = Modifier.size(36.dp),
                                shape = CircleShape,
                                color = androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Radar, contentDescription = null, tint = androidx.compose.material3.MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                            Text("Discover Devices", style = androidx.compose.material3.MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        if (discovering) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OmniTonalButton(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        pairingTargetDevice = null
                                        showPairDialog = true
                                    }
                                ) {
                                    Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pair")
                                }
                                OmniOutlinedButton(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        discovering = true
                                        scope.launch {
                                            val discovered = MultiDeviceShizukuManager.discoverDevices(context)
                                            for (d in discovered) {
                                                if (devices.none { it.address == d.address }) {
                                                    devices = MultiDeviceShizukuManager.addDevice(context, d)
                                                }
                                            }
                                            discovering = false
                                        }
                                    }
                                ) {
                                    Icon(Icons.Outlined.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Scan")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Scans local network for Shizuku servers on common ADB ports (5555-5565)",
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Add Device Dialog
    if (showAddDeviceDialog) {
        AddDeviceDialog(
            onDismiss = { showAddDeviceDialog = false },
            onAdd = { device ->
                devices = MultiDeviceShizukuManager.addDevice(context, device)
                showAddDeviceDialog = false
            }
        )
    }

    // Edit Device Dialog
    editingDevice?.let { current ->
        AddDeviceDialog(
            initialDevice = current,
            onDismiss = { editingDevice = null },
            onAdd = { updated ->
                devices = MultiDeviceShizukuManager.updateDevice(context, current.id) { existing ->
                    existing.copy(
                        name = updated.name,
                        host = updated.host,
                        port = updated.port,
                        transport = updated.transport,
                        authToken = updated.authToken,
                    )
                }
                editingDevice = null
            }
        )
    }

    // Pair Device Dialog (Auto mDNS + Manual toggle)
    if (showPairDialog) {
        PairDeviceDialog(
            initialDevice = pairingTargetDevice,
            onDismiss = {
                showPairDialog = false
                pairingTargetDevice = null
            },
            onPaired = { host, port, existing ->
                showPairDialog = false
                pairingTargetDevice = null
                if (existing != null) {
                    devices = MultiDeviceShizukuManager.updateDevice(context, existing.id) {
                        it.copy(paired = true, lastConnected = System.currentTimeMillis())
                    }
                } else {
                    val created = ShizukuDevice(
                        name = "Paired ($host)",
                        host = host,
                        port = port,
                        transport = TransportType.WIRELESS,
                        paired = true,
                        lastConnected = System.currentTimeMillis(),
                    )
                    devices = MultiDeviceShizukuManager.addDevice(context, created)
                }
                scope.launch {
                    snackbarHostState.showSnackbar("Paired successfully with $host:$port")
                }
            },
            onError = { message ->
                scope.launch {
                    snackbarHostState.showSnackbar(message)
                }
            }
        )
    }

    // Health Dialog
    if (showHealthDialog) {
        HealthDetailDialog(
            onDismiss = { showHealthDialog = false },
            stats = healthStats,
            history = healthHistory,
        )
    }
}

@Composable
private fun RowScope.HealthStatItem(
    label: String,
    value: String,
    icon: ImageVector,
    isError: Boolean = false,
) {
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = if (isError) androidx.compose.material3.MaterialTheme.colorScheme.error else androidx.compose.material3.MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        Text(value, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (isError) androidx.compose.material3.MaterialTheme.colorScheme.error else androidx.compose.material3.MaterialTheme.colorScheme.onSurface)
        Text(label, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DeviceCard(
    device: ShizukuDevice,
    isActive: Boolean,
    onActivate: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRemove: () -> Unit,
    onEdit: () -> Unit,
    onPair: () -> Unit,
    connecting: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Transport icon
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (device.transport) {
                            TransportType.LOCAL -> Icons.Filled.Settings
                            TransportType.USB -> Icons.Outlined.Usb
                            TransportType.WIRELESS -> Icons.Filled.Wifi
                            TransportType.TCP -> Icons.Outlined.Launch
                            TransportType.UNKNOWN -> Icons.Outlined.Info
                        },
                        contentDescription = null,
                        tint = if (isActive) androidx.compose.material3.MaterialTheme.colorScheme.primary else androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = device.displayName,
                            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isActive) {
                            androidx.compose.material3.Text(
                                text = "ACTIVE",
                                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = androidx.compose.material3.MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = device.address,
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = device.transport.label,
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.primary
                        )
                        if (device.paired) {
                            Text(
                                text = "Paired",
                                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                color = androidx.compose.material3.MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Divider()
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isActive) {
                    OmniOutlinedButton(
                        onClick = onActivate,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Activate")
                    }
                }
                if (device.transport != TransportType.LOCAL) {
                    if (device.paired && !connecting) {
                        OmniOutlinedButton(
                            onClick = onDisconnect,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Disconnect")
                        }
                    } else if (!device.paired || connecting) {
                        if (!connecting) {
                            OmniOutlinedButton(onClick = onPair) {
                                Text("Pair")
                            }
                        }
                        OmniTonalButton(
                            onClick = onConnect,
                            enabled = !connecting,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (connecting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Connect")
                            }
                        }
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit device")
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove device", tint = androidx.compose.material3.MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddDeviceDialog(
    initialDevice: ShizukuDevice? = null,
    onDismiss: () -> Unit,
    onAdd: (ShizukuDevice) -> Unit,
) {
    val isEditing = initialDevice != null
    var name by remember(initialDevice?.id) { mutableStateOf(initialDevice?.name.orEmpty()) }
    var host by remember(initialDevice?.id) { mutableStateOf(initialDevice?.host.orEmpty()) }
    var port by remember(initialDevice?.id) { mutableStateOf((initialDevice?.port ?: 5555).toString()) }
    var transportType by remember(initialDevice?.id) { mutableStateOf(initialDevice?.transport ?: MultiDeviceShizukuManager.TransportType.WIRELESS) }
    var authToken by remember(initialDevice?.id) { mutableStateOf(initialDevice?.authToken.orEmpty()) }
    val trimmedHost = host.trim()
    val parsedPort = port.trim().toIntOrNull()
    val isPortValid = parsedPort != null && parsedPort in 1..65535
    val isHostValid = trimmedHost.isNotEmpty() &&
        MultiDeviceShizukuManager.isValidAdbAddress("$trimmedHost:${parsedPort ?: 5555}")
    val canSubmit = isHostValid && isPortValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "Edit Shizuku Device" else "Add Shizuku Device") },
        text = {
            Column(
                modifier = Modifier.padding(bottom = 8.dp).width(300.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Device Name (optional)") },
                    placeholder = { Text("My Device") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Host / IP Address") },
                    placeholder = { Text("192.168.1.100") },
                    isError = host.isNotEmpty() && !isHostValid,
                    supportingText = if (host.isNotEmpty() && !isHostValid) {
                        { Text("Enter a valid hostname or IP") }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it },
                    label = { Text("Port") },
                    placeholder = { Text("5555") },
                    isError = port.isNotEmpty() && !isPortValid,
                    supportingText = if (port.isNotEmpty() && !isPortValid) {
                        { Text("Port must be between 1 and 65535") }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                androidx.compose.material3.Text(text = "Transport Type", style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MultiDeviceShizukuManager.TransportType.entries.forEach { type ->
                        if (type != MultiDeviceShizukuManager.TransportType.LOCAL && type != MultiDeviceShizukuManager.TransportType.UNKNOWN) {
                            androidx.compose.material3.FilterChip(
                                selected = transportType == type,
                                onClick = { transportType = type },
                                label = { Text(type.label) }
                            )
                        }
                    }
                }
                if (transportType == MultiDeviceShizukuManager.TransportType.WIRELESS || transportType == MultiDeviceShizukuManager.TransportType.TCP) {
                    OutlinedTextField(
                        value = authToken,
                        onValueChange = { authToken = it },
                        label = { Text("Auth Token (optional)") },
                        placeholder = { Text("Enter if required") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            OmniTonalButton(
                enabled = canSubmit,
                onClick = {
                    val device = MultiDeviceShizukuManager.ShizukuDevice(
                        name = name.trim(),
                        host = trimmedHost,
                        port = parsedPort ?: 5555,
                        transport = transportType,
                        authToken = authToken.trim().takeIf { it.isNotBlank() },
                        paired = initialDevice?.paired ?: false,
                    )
                    onAdd(device)
                }
            ) {
                Text(if (isEditing) "Save" else "Add Device")
            }
        },
        dismissButton = {
            OmniTextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HealthDetailDialog(
    onDismiss: () -> Unit,
    stats: HealthStats,
    history: List<HealthSnapshot>,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Shizuku Health Monitor") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Summary stats
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Summary", style = androidx.compose.material3.MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            HealthStatItem(
                                label = "Total Runtime",
                                value = "%.1fh".format(stats.totalRuntimeHours),
                                icon = Icons.Outlined.AccessTime
                            )
                            HealthStatItem(
                                label = "Avg Uptime",
                                value = "%.0fmin".format(stats.averageUptimeMinutes),
                                icon = Icons.Outlined.Timer
                            )
                            HealthStatItem(
                                label = "Crashes",
                                value = stats.crashCount.toString(),
                                icon = Icons.Outlined.BugReport,
                                isError = stats.crashCount > 0
                            )
                        }
                    }
                }
                
                // Recent history
                if (history.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Recent History", style = androidx.compose.material3.MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                history.takeLast(20).reversed().forEach { snapshot ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp, horizontal = 4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = android.text.format.DateFormat.format("MM/dd HH:mm", snapshot.timestamp).toString(),
                                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                                            )
                                            androidx.compose.material3.Text(
                                                text = if (snapshot.isRunning) "🟢 Running" else "🔴 Stopped",
                                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                                color = if (snapshot.isRunning) androidx.compose.material3.MaterialTheme.colorScheme.primary else androidx.compose.material3.MaterialTheme.colorScheme.error
                                            )
                                        }
                                        if (snapshot.lastError != null) {
                                            Text(
                                                text = "⚠ ${snapshot.lastError}",
                                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                                color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                                                modifier = Modifier.padding(top = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            OmniTextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PairDeviceDialog(
    initialDevice: ShizukuDevice? = null,
    onDismiss: () -> Unit,
    onPaired: (host: String, port: Int, existing: ShizukuDevice?) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val supportsAuto = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    var mode by remember {
        mutableStateOf(if (supportsAuto) PairingMode.AUTO else PairingMode.MANUAL)
    }
    var host by remember(initialDevice?.id) {
        mutableStateOf(initialDevice?.host?.takeIf { it.isNotBlank() } ?: "127.0.0.1")
    }
    var port by remember(initialDevice?.id) {
        mutableStateOf("")
    }
    var pairCode by remember { mutableStateOf("") }
    var pairing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var detectedPort by remember { mutableStateOf<Int?>(null) }

    // Auto-discover Wireless Debugging pairing port via mDNS when AUTO mode is active (Android 11+)
    if (supportsAuto && mode == PairingMode.AUTO) {
        DisposableEffect(context) {
            statusText = "Searching for Wireless Debugging pairing service..."
            val observer = Observer<Int> { foundPort ->
                if (foundPort > 0) {
                    detectedPort = foundPort
                    port = foundPort.toString()
                    statusText = "Detected pairing port: $foundPort"
                } else {
                    detectedPort = null
                    statusText = "Searching for Wireless Debugging pairing service..."
                }
            }
            val mdns = AdbMdns(context, AdbMdns.TLS_PAIRING, observer)
            mdns.start()
            onDispose {
                mdns.stop()
            }
        }
    }

    val trimmedHost = host.trim()
    val parsedPort = port.trim().toIntOrNull()
    val isPortValid = parsedPort != null && parsedPort in 1..65535
    val isHostValid = trimmedHost.isNotEmpty() &&
        MultiDeviceShizukuManager.isValidAdbAddress("$trimmedHost:${parsedPort ?: 5555}")
    val cleanCode = pairCode.trim()
    val isCodeValid = cleanCode.length == 6 && cleanCode.all { it.isDigit() }
    val canPair = !pairing && supportsAuto && isHostValid && isPortValid && isCodeValid

    AlertDialog(
        onDismissRequest = { if (!pairing) onDismiss() },
        title = { Text("Pair Wireless ADB") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!supportsAuto) {
                    Text(
                        text = "Wireless ADB pairing requires Android 11+.",
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.error
                    )
                }

                // Mode selector: user can switch freely between Auto (mDNS) and Manual
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PairingMode.entries.forEach { option ->
                        androidx.compose.material3.FilterChip(
                            selected = mode == option,
                            enabled = !pairing && (option == PairingMode.MANUAL || supportsAuto),
                            onClick = {
                                mode = option
                                if (option == PairingMode.MANUAL) {
                                    statusText = null
                                }
                            },
                            label = { Text(option.label, maxLines = 1) }
                        )
                    }
                }

                if (mode == PairingMode.AUTO && statusText != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (detectedPort == null) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = statusText.orEmpty(),
                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                color = androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    enabled = !pairing,
                    label = { Text("Host / IP Address") },
                    placeholder = { Text("127.0.0.1") },
                    isError = host.isNotEmpty() && !isHostValid,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it.filter { ch -> ch.isDigit() } },
                    enabled = !pairing,
                    label = { Text(if (mode == PairingMode.AUTO) "Pairing Port (auto-filled)" else "Pairing Port") },
                    placeholder = { Text("e.g. 37123") },
                    isError = port.isNotEmpty() && !isPortValid,
                    supportingText = if (port.isNotEmpty() && !isPortValid) {
                        { Text("Enter a valid port (1–65535)") }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = pairCode,
                    onValueChange = { if (it.length <= 6) pairCode = it.filter { ch -> ch.isDigit() } },
                    enabled = !pairing,
                    label = { Text("6-digit Pairing Code") },
                    placeholder = { Text("123456") },
                    isError = pairCode.isNotEmpty() && !isCodeValid,
                    supportingText = {
                        Text(
                            if (mode == PairingMode.AUTO) {
                                "Open Developer options > Wireless debugging > Pair device with pairing code"
                            } else {
                                "Enter the IP, pairing port, and 6-digit code shown on the device"
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            OmniTonalButton(
                enabled = canPair,
                onClick = {
                    val targetPort = parsedPort ?: return@OmniTonalButton
                    pairing = true
                    scope.launch {
                        val (ok, msg) = MultiDeviceShizukuManager.pairDevice(
                            context = context,
                            host = trimmedHost,
                            port = targetPort,
                            pairCode = cleanCode
                        )
                        pairing = false
                        if (ok) {
                            onPaired(trimmedHost, targetPort, initialDevice)
                        } else {
                            statusText = msg
                            onError(msg)
                        }
                    }
                }
            ) {
                if (pairing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("Pair")
                }
            }
        },
        dismissButton = {
            OmniTextButton(enabled = !pairing, onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
