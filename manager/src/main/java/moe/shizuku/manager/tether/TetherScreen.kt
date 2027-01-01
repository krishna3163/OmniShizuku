package moe.shizuku.manager.tether

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxSliderCard
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.ui.theme.OmniTokens

@OptIn(ExperimentalMaterial3Api::class)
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
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            icon = {
                Icon(
                    Icons.Outlined.Restore,
                    contentDescription = null,
                    tint = ToolboxPalette.SwitchOrange
                )
            },
            title = { Text("Remove tethering setting overrides?") },
            text = {
                Text(
                    "Deletes only local Android global overrides (tether_dun_required, tether_entitlement_check_state, tether_supported) so carrier and system defaults apply."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreConfirmation = false
                        scope.launch {
                            val res = TetherManager.removeGlobalOverrides()
                            Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                            refresh()
                        }
                    }
                ) {
                    Text(
                        "Remove overrides",
                        color = ToolboxPalette.SwitchOrange,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirmation = false }) {
                    Text("Cancel", color = ToolboxPalette.TextSecondary)
                }
            }
        )
    }

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    titleContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Text(
                        text = "Carrier Tethering",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    IconButton(onClick = { CarrierTetheringController.openOfficialTetherSettings(context) }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "System Tethering Settings")
                    }
                    IconButton(onClick = { refresh() }, enabled = !loading) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            capability?.let { cap ->
                LabCapabilityBanner(
                    capability = cap,
                    actionLabel = "Grant Shizuku",
                    onAction = { LabOperationEngine.requestShizukuPermissionIfNeeded() }
                )
                Spacer(Modifier.height(10.dp))
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = ToolboxPalette.CardSurface,
                border = BorderStroke(1.dp, ToolboxPalette.Divider)
            ) {
                ToolboxSegmentedRow(
                    options = listOf("Dashboard", "Clients", "Carrier", "Auto"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    modifier = Modifier.padding(6.dp)
                )
            }
            Spacer(Modifier.height(12.dp))

            val dash = dashboard
            if (loading || dash == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ToolboxPalette.SwitchOrange)
                }
            } else {
                when (selectedTab) {
                    0 -> TetherDashboardTab(
                        dash = dash,
                        network = network,
                        bottomPadding = bottomPadding,
                        onOpenSettings = { CarrierTetheringController.openOfficialTetherSettings(context) }
                    )
                    1 -> TetherClientsTab(dash = dash, bottomPadding = bottomPadding)
                    2 -> TetherCarrierTab(
                        dash = dash,
                        bottomPadding = bottomPadding,
                        onRestoreOverrides = { showRestoreConfirmation = true },
                        onOpenSettings = { CarrierTetheringController.openOfficialTetherSettings(context) }
                    )
                    3 -> TetherAutomationTab(
                        config = autoConfig,
                        bottomPadding = bottomPadding,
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
    bottomPadding: Dp,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ToolboxPalette.CardSurface,
            border = BorderStroke(1.dp, ToolboxPalette.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HexSocketBadge(
                        icon = Icons.Outlined.WifiTethering,
                        size = 44.dp,
                        containerColor = if (
                            dash.wifiHotspotActive ||
                            dash.usbTetheringActive ||
                            dash.bluetoothTetheringActive ||
                            dash.ethernetTetheringActive
                        ) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                        contentColor = ToolboxPalette.TextPrimary,
                        showSocketPins = true
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Tethering Interfaces",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ToolboxPalette.TextPrimary
                        )
                        Text(
                            "Hotspot, USB, Bluetooth & Ethernet state",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                }

                HorizontalDivider(color = ToolboxPalette.Divider)

                TetherStateRow(Icons.Outlined.Wifi, "Wi-Fi Hotspot", dash.wifiHotspotActive)
                TetherStateRow(Icons.Outlined.Usb, "USB Tethering", dash.usbTetheringActive)
                TetherStateRow(Icons.Outlined.Bluetooth, "Bluetooth Tethering", dash.bluetoothTetheringActive)
                TetherStateRow(Icons.Outlined.SettingsEthernet, "Ethernet Tethering", dash.ethernetTetheringActive)

                if (dash.hotspotSsid != null || dash.hotspotBand != null || dash.hotspotSecurity != null) {
                    HorizontalDivider(color = ToolboxPalette.Divider)
                    dash.hotspotSsid?.let {
                        Text(
                            "Hotspot SSID: $it",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                    dash.hotspotBand?.let {
                        Text(
                            "Band: $it",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                    dash.hotspotSecurity?.let {
                        Text(
                            "Security: $it (password never logged)",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextMuted
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ToolboxPalette.CardSurfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Lan,
                                contentDescription = null,
                                tint = ToolboxPalette.TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                "Active Network Interfaces",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ToolboxPalette.TextPrimary
                            )
                        }
                        if (dash.activeInterfaces.isEmpty()) {
                            Text(
                                "None",
                                style = MaterialTheme.typography.labelSmall,
                                color = ToolboxPalette.TextMuted
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                dash.activeInterfaces.forEach { iface ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = ToolboxPalette.PlugActiveBlueGrey.copy(alpha = 0.45f)
                                    ) {
                                        Text(
                                            iface,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ToolboxPalette.TextPrimary,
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
                color = ToolboxPalette.CardSurface,
                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.CellTower,
                            contentDescription = null,
                            tint = ToolboxPalette.BannerText,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            "Upstream Network Diagnostics",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = ToolboxPalette.TextPrimary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Public,
                                contentDescription = null,
                                tint = ToolboxPalette.TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                "Connected",
                                style = MaterialTheme.typography.bodySmall,
                                color = ToolboxPalette.TextSecondary
                            )
                        }
                        BoolStatusPill(net.connected)
                        Text(
                            "Validated",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                        BoolStatusPill(net.validated == true)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Transports: ${net.activeTransports.joinToString().ifBlank { "None" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextPrimary
                        )
                        net.interfaceName?.let { iface ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ToolboxPalette.CardSurfaceElevated
                            ) {
                                Text(
                                    iface,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ToolboxPalette.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        net.gateway?.let { gw ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Router,
                                    contentDescription = null,
                                    tint = ToolboxPalette.TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    "Gateway",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.TextSecondary
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ToolboxPalette.CardSurfaceElevated
                                ) {
                                    Text(
                                        gw,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ToolboxPalette.TextPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        if (net.ipv4Addresses.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.CloudQueue,
                                    contentDescription = null,
                                    tint = ToolboxPalette.TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ToolboxPalette.CardSurfaceElevated
                                ) {
                                    Text(
                                        net.ipv4Addresses.first(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ToolboxPalette.TextPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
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
            colors = ButtonDefaults.buttonColors(
                containerColor = ToolboxPalette.ActivePillBg,
                contentColor = ToolboxPalette.ActivePillText
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "Configure Hotspot & Tethering",
                fontWeight = FontWeight.SemiBold
            )
        }

        HowItWorksCard(
            text = "Monitors active Wi-Fi hotspot, USB, Bluetooth, and Ethernet tethering interfaces alongside upstream gateway diagnostics using read-only Android and Shizuku inspection. Carrier provisioning flags remain untouched unless you explicitly restore defaults."
        )

        ToolboxTipRow(
            text = "Use the Carrier tab to inspect DUN and entitlement overrides or safely remove local global tethering overrides."
        )

        Spacer(Modifier.height(bottomPadding + 16.dp))
    }
}

@Composable
private fun TetherStateRow(icon: ImageVector, label: String, active: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (active) ToolboxPalette.TextPrimary else ToolboxPalette.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = ToolboxPalette.TextPrimary
            )
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (active) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark
        ) {
            Text(
                text = if (active) "Active" else "Off",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (active) ToolboxPalette.TextPrimary else ToolboxPalette.TextMuted,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun BoolStatusPill(ok: Boolean) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (ok) Color(0xFF166534) else ToolboxPalette.SocketHoleDark
    ) {
        Text(
            text = if (ok) "True" else "False",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (ok) Color(0xFFDCFCE7) else ToolboxPalette.TextMuted,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun TetherClientsTab(dash: TetheringDashboardState, bottomPadding: Dp) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ToolboxPalette.CardSurface,
            border = BorderStroke(1.dp, ToolboxPalette.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Connected / Neighbor Clients (${dash.connectedClients.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ToolboxPalette.TextPrimary
                )
                Text(
                    "Client IP/MAC visibility depends on Android version and Shizuku/Root access to neighbor tables. Client blocking is not supported on stock non-root Android.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ToolboxPalette.TextSecondary
                )
            }
        }

        if (dash.connectedClients.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ToolboxPalette.CardSurface,
                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "No active tethered clients detected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ToolboxPalette.TextMuted,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            dash.connectedClients.forEach { client ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ToolboxPalette.CardSurface,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            client.ipAddress,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = ToolboxPalette.TextPrimary
                        )
                        Text(
                            "MAC: ${client.macAddress ?: "Unavailable"} · ${client.interfaceName} · ${client.state}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(bottomPadding + 16.dp))
    }
}

@Composable
private fun TetherCarrierTab(
    dash: TetheringDashboardState,
    bottomPadding: Dp,
    onRestoreOverrides: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val c = dash.carrierInfo
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ToolboxPalette.CardSurface,
            border = BorderStroke(1.dp, ToolboxPalette.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Read-Only Carrier & Provisioning Info",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ToolboxPalette.TextPrimary
                )
                HorizontalDivider(color = ToolboxPalette.Divider)
                CarrierInfoRow("Carrier", c.carrierName ?: "Unavailable")
                CarrierInfoRow("SIM State", c.simStateLabel)
                CarrierInfoRow("Network Operator", c.networkOperator ?: "Unavailable")
                CarrierInfoRow("Mobile Network Type", c.mobileNetworkType ?: "Unavailable")
                c.subscriptionCount?.let { CarrierInfoRow("Active Subscriptions", it.toString()) }
                HorizontalDivider(color = ToolboxPalette.Divider)
                CarrierInfoRow("tether_dun_required", c.tetherDunRequired?.toString() ?: "Default")
                CarrierInfoRow("tether_entitlement_check_state", c.entitlementCheckState?.toString() ?: "Default")
                CarrierInfoRow("tether_supported", c.tetherSupported?.toString() ?: "Default")
                Spacer(Modifier.height(2.dp))
                Text(
                    "OmniShizuku respects carrier provisioning and entitlement rules and does not bypass carrier restrictions.",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmniTokens.semanticWarning()
                )
            }
        }

        OutlinedButton(
            onClick = onRestoreOverrides,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, ToolboxPalette.Divider),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.SwitchOrange),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                "Restore Carrier & System Tethering Defaults",
                fontWeight = FontWeight.SemiBold
            )
        }

        OutlinedButton(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, ToolboxPalette.Divider),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                "Open Official Android Tethering Settings",
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(Modifier.height(bottomPadding + 16.dp))
    }
}

@Composable
private fun CarrierInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = ToolboxPalette.TextSecondary,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = ToolboxPalette.TextPrimary
        )
    }
}

@Composable
private fun TetherAutomationTab(
    config: TetheringAutomationConfig,
    bottomPadding: Dp,
    onUpdate: (TetheringAutomationConfig) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ToolboxPalette.CardSurface,
            border = BorderStroke(1.dp, ToolboxPalette.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Auto-off after inactivity",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = ToolboxPalette.TextPrimary
                    )
                    Text(
                        "Turn off hotspot preference when idle",
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxPalette.TextSecondary
                    )
                }
                Switch(
                    checked = config.autoOffOnInactivity,
                    onCheckedChange = { onUpdate(config.copy(autoOffOnInactivity = it)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ToolboxPalette.TextPrimary,
                        checkedTrackColor = ToolboxPalette.SwitchOrange,
                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                        uncheckedTrackColor = ToolboxPalette.SwitchOff
                    )
                )
            }
        }

        ToolboxSliderCard(
            label = "Inactivity timeout",
            valueText = "${config.inactivityMinutes} min",
            value = config.inactivityMinutes.toFloat(),
            valueRange = 5f..60f,
            onValueChange = { onUpdate(config.copy(inactivityMinutes = it.toInt())) }
        )

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ToolboxPalette.CardSurface,
            border = BorderStroke(1.dp, ToolboxPalette.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Charging shortcut reminder",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = ToolboxPalette.TextPrimary
                    )
                    Text(
                        "Show hotspot reminder when charging starts",
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxPalette.TextSecondary
                    )
                }
                Switch(
                    checked = config.notifyOnChargingStart,
                    onCheckedChange = { onUpdate(config.copy(notifyOnChargingStart = it)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ToolboxPalette.TextPrimary,
                        checkedTrackColor = ToolboxPalette.SwitchOrange,
                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                        uncheckedTrackColor = ToolboxPalette.SwitchOff
                    )
                )
            }
        }

        Spacer(Modifier.height(bottomPadding + 16.dp))
    }
}
