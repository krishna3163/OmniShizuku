package moe.shizuku.manager.tether

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.component.LabToolStatus
import moe.shizuku.manager.ui.theme.OmniTokens

@Composable
fun TetherScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shizukuRunning = TetherManager.isShizukuAvailable()
    val rootAvailable = remember(shizukuRunning) { TetherManager.isRootAvailable() }

    var settings by remember { mutableStateOf<TetherSettingsState?>(null) }
    var network by remember { mutableStateOf<TetherNetworkDiagnostics?>(null) }
    var loading by remember { mutableStateOf(true) }
    var actionInProgress by remember { mutableStateOf(false) }
    var showRestoreConfirmation by remember { mutableStateOf(false) }

    fun refresh() {
        loading = true
        scope.launch {
            settings = TetherManager.getTetherState()
            network = TetherManager.getNetworkDiagnostics(context)
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        refresh()
    }

    if (showRestoreConfirmation) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirmation = false },
            icon = {
                Icon(
                    Icons.Outlined.Restore,
                    contentDescription = null,
                    tint = OmniTokens.brandPrimary()
                )
            },
            title = { Text("Remove tethering setting overrides?") },
            text = {
                Text(
                    "This deletes only the three Android global-setting overrides shown below. It does not change carrier configuration or force tethering on; the device and carrier defaults take effect."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !actionInProgress,
                    onClick = {
                        showRestoreConfirmation = false
                        actionInProgress = true
                        scope.launch {
                            val result = TetherManager.removeGlobalOverrides()
                            Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                            refresh()
                            actionInProgress = false
                        }
                    }
                ) {
                    Text("Remove overrides")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirmation = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val scaffoldStatus = if (!shizukuRunning) {
        LabToolStatus.Warning(
            title = "Shizuku Not Active",
            message = "Android global tethering settings are unavailable. Network diagnostics may still show the active default network.",
            icon = Icons.Outlined.WarningAmber
        )
    } else {
        null
    }

    LabToolScaffold(
        title = "Carrier Tethering Controller",
        description = "Read-only carrier, tethering, and network diagnostics with safe override recovery.",
        status = scaffoldStatus,
        onBack = onBack,
        bottomPadding = bottomPadding,
        actions = {
            IconButton(
                onClick = { refresh() },
                enabled = !loading && !actionInProgress
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
            }
        }
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionTitle("OVERVIEW")
            OverviewCard(network, loading)

            SectionTitle("ANDROID CONFIGURATION")
            SettingsCard(settings, loading, shizukuRunning)

            SectionTitle("NETWORK DIAGNOSTICS")
            NetworkDiagnosticsCard(network, loading)

            SectionTitle("TTL & KERNEL CAPABILITIES")
            TtlCapabilityCard(rootAvailable)

            SectionTitle("RECOVERY")
            RecoveryCard(
                enabled = shizukuRunning && !actionInProgress,
                actionInProgress = actionInProgress,
                onRestore = { showRestoreConfirmation = true }
            )
        }
    }
}

@Composable
private fun OverviewCard(network: TetherNetworkDiagnostics?, loading: Boolean) {
    InfoCard {
        Text("Carrier and hotspot", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        InfoRow("Network operator", network?.carrierName ?: "Unavailable")
        InfoRow("Mobile network type", network?.mobileNetworkType ?: "Unavailable")
        InfoRow("Active transports", network?.activeTransports?.joinToString().orEmpty().ifBlank { "Unknown" })
        InfoRow("Mobile data is upstream", network?.cellularUpstream.toYesNoUnknown())
        InfoRow("Hotspot status", "Not exposed by the public API on this device")
        InfoRow("Connected hotspot clients", "Unavailable without privileged tethering access")
        Text(
            "Carrier entitlement is not confirmed by these values. Android global flags, carrier policy, device firmware, and Android implementation are separate layers.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
        if (loading) LoadingIndicator("Reading network state…")
    }
}

@Composable
private fun SettingsCard(
    settings: TetherSettingsState?,
    loading: Boolean,
    shizukuRunning: Boolean
) {
    InfoCard {
        Text("Global setting overrides", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        val readable = settings?.readable == true
        SettingValueRow("DUN requirement", settingState(settings?.tetherDunRequired, readable))
        SettingValueRow("Entitlement check state", settingState(settings?.entitlementCheckState, readable))
        SettingValueRow("Tethering supported flag", settingState(settings?.tetherSupported, readable))
        Text(
            "These are raw Android global-setting overrides, not the carrier entitlement-check result. Actual tethering availability remains dependent on carrier policy, device firmware, and Android implementation.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
        if (loading) {
            LoadingIndicator("Reading Android global settings…")
        } else if (!shizukuRunning && settings == null) {
            Text(
                "Start Shizuku to inspect these settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
        } else if (!readable) {
            Text(
                "Some or all settings could not be read. Values are not assumed to be defaults.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun NetworkDiagnosticsCard(network: TetherNetworkDiagnostics?, loading: Boolean) {
    InfoCard {
        Text("Default network details", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        InfoRow("Connected", network?.connected.toYesNoUnknown())
        InfoRow("Android validated internet", network?.validated.toYesNoUnknown())
        InfoRow("Default interface", network?.interfaceName ?: "Unavailable")
        InfoRow("Gateway", network?.gateway ?: "Unavailable")
        InfoRow("IPv4 addresses", network?.ipv4Addresses?.joinToString().orEmpty().ifBlank { "None detected" })
        InfoRow("IPv6 addresses", network?.ipv6Addresses?.joinToString().orEmpty().ifBlank { "None detected" })
        InfoRow("DNS servers", network?.dnsServers?.joinToString().orEmpty().ifBlank { "Unavailable" })
        Text(
            "The default interface is not necessarily the downstream tethering interface. Tethering interfaces, client identities, hotspot data counters, and connection history require system-level access not available here.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
        if (loading) LoadingIndicator("Inspecting active network…")
    }
}

@Composable
private fun TtlCapabilityCard(rootAvailable: Boolean) {
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.Speed,
                contentDescription = null,
                tint = OmniTokens.brandPrimary(),
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Packet TTL / hop limit", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        Spacer(Modifier.height(8.dp))
        InfoRow("Root shell detected", if (rootAvailable) "Yes" else "No")
        InfoRow("TTL rule changes", "Not performed by this controller")
        Text(
            "Kernel packet-mangling rules require appropriate root and kernel support; Shizuku or ADB shell alone cannot generally configure them. This app does not rewrite packet TTL to disguise tethered traffic. TTL 64 does not guarantee that tethered traffic is indistinguishable from device traffic, especially with IPv6 and carrier-side analysis.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun RecoveryCard(
    enabled: Boolean,
    actionInProgress: Boolean,
    onRestore: () -> Unit
) {
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = null,
                tint = OmniTokens.brandPrimary(),
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Remove local overrides", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        Text(
            "Removes the three app-visible global setting overrides so Android and carrier defaults apply. It does not reset carrier provisioning or guarantee hotspot availability.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onRestore,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (actionInProgress) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            } else {
                Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text("Remove Android setting overrides")
        }
    }
}

@Composable
private fun InfoCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            content = content
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = OmniTokens.brandPrimary(),
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SettingValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Text(
                value,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun LoadingIndicator(message: String) {
    Row(
        modifier = Modifier.padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun settingState(value: String?, readable: Boolean): String = when {
    !readable -> "Unavailable"
    value == null -> "Default / Not set"
    value == "0" -> "Disabled (0)"
    value == "1" -> "Enabled (1)"
    else -> "Custom ($value)"
}

private fun Boolean?.toYesNoUnknown(): String = when (this) {
    true -> "Yes"
    false -> "No"
    null -> "Unknown"
}
