package moe.shizuku.manager.tether

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.SettingsInputComponent
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityBanner
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.tethering.CarrierTetheringController
import moe.shizuku.manager.labs.tethering.TetheringAutomationConfig
import moe.shizuku.manager.labs.tethering.TetheringDashboardState
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.theme.OmniTokens

@Composable
fun TetherScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var capability by remember { mutableStateOf<LabCapability?>(null) }
    var dashboard by remember { mutableStateOf<TetheringDashboardState?>(null) }
    var network by remember { mutableStateOf<TetherNetworkDiagnostics?>(null) }
    var autoConfig by remember { mutableStateOf(CarrierTetheringController.loadAutomationConfig(context)) }
    var loading by remember { mutableStateOf(true) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showRestoreConfirmation by remember { mutableStateOf(false) }

    fun refresh() {
        loading = true
        scope.launch {
            capability = CarrierTetheringController.checkCapability(context)
            dashboard = CarrierTetheringController.loadDashboard(context)
            network = TetherManager.getNetworkDiagnostics(context)
            autoConfig = CarrierTetheringController.loadAutomationConfig(context)
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    if (showRestoreConfirmation) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirmation = false },
            icon = { Icon(Icons.Outlined.Restore, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Remove tethering setting overrides?") },
            text = {
                Text(
                    "Deletes only local Android global overrides (tether_dun_required, tether_entitlement_check_state, tether_supported) so carrier and system defaults apply."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showRestoreConfirmation = false
                    scope.launch {
                        val res = TetherManager.removeGlobalOverrides()
                        Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                        refresh()
                    }
                }) { Text("Remove overrides") }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirmation = false }) { Text("Cancel") }
            }
        )
    }

    LabToolScaffold(
        title = "Carrier Tethering Controller",
        description = "Hotspot, USB/Bluetooth/Ethernet tethering status, connected clients, and read-only carrier info.",
        onBack = onBack,
        bottomPadding = bottomPadding,
        actions = {
            IconButton(onClick = { CarrierTetheringController.openOfficialTetherSettings(context) }) {
                Icon(Icons.Outlined.Settings, contentDescription = "System Tethering Settings")
            }
            IconButton(onClick = { refresh() }, enabled = !loading) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            capability?.let { cap ->
                LabCapabilityBanner(
                    capability = cap,
                    actionLabel = "Grant Shizuku",
                    onAction = { LabOperationEngine.requestShizukuPermissionIfNeeded() }
                )
                Spacer(Modifier.height(8.dp))
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "Dashboard" to Icons.Outlined.Dashboard,
                        "Clients" to Icons.Outlined.Devices,
                        "Carrier & Policy" to Icons.Outlined.CellTower,
                        "Automation" to Icons.Outlined.Tune
                    ).forEachIndexed { idx, (label, icon) ->
                        val selected = selectedTab == idx
                        Surface(
                            onClick = { selectedTab = idx },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    icon,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            if (loading || dashboard == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val dash = dashboard!!
                when (selectedTab) {
                    0 -> TetherDashboardTab(
                        dash = dash,
                        network = network,
                        onOpenSettings = { CarrierTetheringController.openOfficialTetherSettings(context) }
                    )
                    1 -> TetherClientsTab(dash = dash)
                    2 -> TetherCarrierTab(
                        dash = dash,
                        onRestoreOverrides = { showRestoreConfirmation = true },
                        onOpenSettings = { CarrierTetheringController.openOfficialTetherSettings(context) }
                    )
                    3 -> TetherAutomationTab(
                        config = autoConfig,
                        onUpdate = { next ->
                            autoConfig = next
                            CarrierTetheringController.saveAutomationConfig(context, next)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TetherDashboardTab(
    dash: TetheringDashboardState,
    network: TetherNetworkDiagnostics?,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.WifiTethering, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("Tethering Interfaces", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                TetherStateRow(Icons.Outlined.Wifi, "Wi-Fi Hotspot", dash.wifiHotspotActive)
                TetherStateRow(Icons.Outlined.Usb, "USB Tethering", dash.usbTetheringActive)
                TetherStateRow(Icons.Outlined.Bluetooth, "Bluetooth Tethering", dash.bluetoothTetheringActive)
                TetherStateRow(Icons.Outlined.SettingsEthernet, "Ethernet Tethering", dash.ethernetTetheringActive)
                dash.hotspotSsid?.let { Text("Hotspot SSID: $it", style = MaterialTheme.typography.bodySmall) }
                dash.hotspotBand?.let { Text("Band: $it", style = MaterialTheme.typography.bodySmall) }
                dash.hotspotSecurity?.let { Text("Security: $it (password never logged)", style = MaterialTheme.typography.bodySmall) }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Lan, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                            Text("Active Network Interfaces", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                        if (dash.activeInterfaces.isEmpty()) {
                            Text("None", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                dash.activeInterfaces.forEach { iface ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    ) {
                                        Text(
                                            iface,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        network?.let { net ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.CellTower, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text("Upstream Network Diagnostics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Public, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                            Text("Connected", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        BoolStatusPill(net.connected)
                        Text("Validated", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        BoolStatusPill(net.validated == true)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Transports: ${net.activeTransports.joinToString().ifBlank { "None" }}", style = MaterialTheme.typography.bodySmall)
                        net.interfaceName?.let { iface ->
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                Text(iface, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        net.gateway?.let { gw ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.Router, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                Text("Gateway", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                    Text(gw, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                            }
                        }
                        if (net.ipv4Addresses.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.CloudQueue, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                    Text(net.ipv4Addresses.first(), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Configure Hotspot & Tethering in Android Settings")
        }
    }
}

@Composable
private fun TetherStateRow(icon: ImageVector, label: String, active: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (active) Color(0xFF166534) else MaterialTheme.colorScheme.surfaceContainerHighest
        ) {
            Text(
                text = if (active) "Active" else "Off",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (active) Color(0xFFDCFCE7) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun BoolStatusPill(ok: Boolean) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (ok) Color(0xFF166534) else MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Text(
            text = if (ok) "✓ True" else "False",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (ok) Color(0xFFDCFCE7) else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun TetherClientsTab(dash: TetheringDashboardState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "Connected / Neighbor Clients (${dash.connectedClients.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Client IP/MAC visibility depends on Android version and Shizuku/Root access to neighbor tables. Client blocking is not supported on stock non-root Android.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (dash.connectedClients.isEmpty()) {
            Text("No active tethered clients detected.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            dash.connectedClients.forEach { client ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(client.ipAddress, fontWeight = FontWeight.SemiBold)
                        Text("MAC: ${client.macAddress ?: "Unavailable"} · ${client.interfaceName} · ${client.state}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun TetherCarrierTab(
    dash: TetheringDashboardState,
    onRestoreOverrides: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val c = dash.carrierInfo
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Read-Only Carrier & Provisioning Info", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("Carrier: ${c.carrierName ?: "Unavailable"}")
                Text("SIM State: ${c.simStateLabel}")
                Text("Network Operator: ${c.networkOperator ?: "Unavailable"}")
                Text("Mobile Network Type: ${c.mobileNetworkType ?: "Unavailable"}")
                c.subscriptionCount?.let { Text("Active Subscriptions: $it") }
                Text("tether_dun_required: ${c.tetherDunRequired ?: "Default"}")
                Text("tether_entitlement_check_state: ${c.entitlementCheckState ?: "Default"}")
                Text("tether_supported: ${c.tetherSupported ?: "Default"}")
                Text(
                    "OmniShizuku respects carrier provisioning and entitlement rules and does not bypass carrier restrictions.",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmniTokens.semanticWarning()
                )
            }
        }
        OutlinedButton(onClick = onRestoreOverrides, modifier = Modifier.fillMaxWidth()) {
            Text("Restore Carrier & System Tethering Defaults")
        }
        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text("Open Official Android Tethering Settings")
        }
    }
}

@Composable
private fun TetherAutomationTab(
    config: TetheringAutomationConfig,
    onUpdate: (TetheringAutomationConfig) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Auto-off after inactivity preference", modifier = Modifier.weight(1f))
            Switch(
                checked = config.autoOffOnInactivity,
                onCheckedChange = { onUpdate(config.copy(autoOffOnInactivity = it)) }
            )
        }
        Text("Inactivity timeout: ${config.inactivityMinutes} min")
        Slider(
            value = config.inactivityMinutes.toFloat(),
            onValueChange = { onUpdate(config.copy(inactivityMinutes = it.toInt())) },
            valueRange = 5f..60f
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Show hotspot shortcut reminder when charging", modifier = Modifier.weight(1f))
            Switch(
                checked = config.notifyOnChargingStart,
                onCheckedChange = { onUpdate(config.copy(notifyOnChargingStart = it)) }
            )
        }
    }
}
