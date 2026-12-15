package moe.shizuku.manager.tether

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

            PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                listOf("Dashboard", "Clients", "Carrier & Policy", "Automation").forEachIndexed { idx, label ->
                    Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(label) })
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
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WifiTethering, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Tethering Interfaces", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text("Wi-Fi Hotspot: ${if (dash.wifiHotspotActive) "Active" else "Off"}")
                Text("USB Tethering: ${if (dash.usbTetheringActive) "Active" else "Off"}")
                Text("Bluetooth Tethering: ${if (dash.bluetoothTetheringActive) "Active" else "Off"}")
                Text("Ethernet Tethering: ${if (dash.ethernetTetheringActive) "Active" else "Off"}")
                dash.hotspotSsid?.let { Text("Hotspot SSID: $it") }
                dash.hotspotBand?.let { Text("Band: $it") }
                dash.hotspotSecurity?.let { Text("Security: $it (password never logged)") }
                Text("Active network interfaces: ${dash.activeInterfaces.joinToString().ifBlank { "None" }}")
            }
        }

        network?.let { net ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Upstream Network Diagnostics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Connected: ${net.connected} · Validated: ${net.validated ?: false}")
                    Text("Transports: ${net.activeTransports.joinToString().ifBlank { "None" }}")
                    net.interfaceName?.let { Text("Interface: $it") }
                    net.gateway?.let { Text("Gateway: $it") }
                    if (net.ipv4Addresses.isNotEmpty()) Text("IPv4: ${net.ipv4Addresses.joinToString()}")
                }
            }
        }

        Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text("Configure Hotspot & Tethering in Android Settings")
        }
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
