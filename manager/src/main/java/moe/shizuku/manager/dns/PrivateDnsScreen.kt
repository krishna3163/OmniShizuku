package moe.shizuku.manager.dns

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import moe.shizuku.manager.ui.theme.OmniTokens
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateDnsScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedMode by remember { mutableStateOf(PrivateDnsManager.DnsMode.AUTOMATIC) }
    var currentHostname by remember { mutableStateOf("") }
    var customInput by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var applying by remember { mutableStateOf(false) }
    var healthReport by remember { mutableStateOf<PrivateDnsManager.HealthReport?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            val report = withContext(Dispatchers.IO) {
                PrivateDnsManager.diagnose(context)
            }
            healthReport = report
            report.configuration?.let { configuration ->
                selectedMode = configuration.mode
                currentHostname = configuration.hostname.orEmpty()
                if (configuration.mode == PrivateDnsManager.DnsMode.CUSTOM && customInput.isEmpty()) {
                    customInput = currentHostname
                }
            }

            @Composable
            private fun DnsHealthCard(report: PrivateDnsManager.HealthReport?) {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("DNS Health", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (report == null) {
                            Text(
                                "Diagnostics are unavailable until system DNS settings can be read.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            return@Column
                        }

                        val configuration = report.configuration
                        Text(
                            "Configuration: ${
                                if (configuration == null) "Unavailable"
                                else if (report.configurationValid) "Valid · ${configuration.mode.title}"
                                else "Invalid hostname"
                            }",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        configuration?.hostname?.let { hostname ->
                            Text("Configured hostname: $hostname", style = MaterialTheme.typography.bodySmall)
                        }

                        Text(
                            "Connectivity: ${
                                when (report.privateDnsActive) {
                                    true -> "Private DNS active on the current network"
                                    false -> "Private DNS is not active on the current network"
                                    null -> "Status unavailable (Android 9+ and an active network required)"
                                }
                            }",
                            style = MaterialTheme.typography.bodySmall
                        )
                        report.activeProviderHostname?.let {
                            Text("Active provider hostname: $it", style = MaterialTheme.typography.bodySmall)
                        }

                        val lookupStatus = if (report.successfulLookups > 0) {
                            "${report.successfulLookups}/${report.lookupCount} system DNS lookups succeeded"
                        } else {
                            "System DNS lookups failed"
                        }
                        val latency = report.medianLookupLatencyMs?.let { " · median ${it} ms" }.orEmpty()
                        Text("$lookupStatus$latency", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Address records: IPv4 ${if (report.ipv4Resolved) "available" else "not resolved"} · IPv6 ${if (report.ipv6Resolved) "available" else "not resolved"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Filtering protection: provider-advertised only; this screen cannot verify blocked content.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "DNS leak test: upstream resolver identity is not exposed by Android. Automatic-mode fallback is system-managed.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            private fun filterLabel(value: Boolean?): String = when (value) {
                true -> "Yes"
                false -> "No"
                null -> "Not listed"
            }
            loading = false
        }
    }

    fun quickApply(hostname: String) {
        scope.launch {
            applying = true
            val success = withContext(Dispatchers.IO) {
                PrivateDnsManager.applyDns(PrivateDnsManager.DnsMode.CUSTOM, hostname)
            }
            applying = false
            if (success) {
                Toast.makeText(context, "Private DNS provider applied", Toast.LENGTH_SHORT).show()
                refresh()
            } else {
                Toast.makeText(context, "Could not apply or verify this DNS provider", Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        refresh()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Private DNS Controller")
                        Text("Configure Private DNS mode and hostname.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { refresh() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .padding(bottom = bottomPadding)
        ) {
            if (loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text(
                        text = "Configure system DNS-over-TLS directly through privileged Shizuku settings without requiring a VPN or root.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                item {
                    DnsHealthCard(report = healthReport)
                }

                // Modes
                item {
                    Card(
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            PrivateDnsManager.DnsMode.entries.forEach { mode ->
                                val isSelected = selectedMode == mode
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedMode = mode }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { selectedMode = mode }
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = mode.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedMode == PrivateDnsManager.DnsMode.CUSTOM) {
                    item {
                        OutlinedTextField(
                            value = customInput,
                            onValueChange = { customInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("DNS Provider Hostname") },
                            placeholder = { Text("e.g. one.one.one.one or profile-id.dns.nextdns.io") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    item {
                        Text(
                            text = "NextDNS requires the profile-specific hostname from your NextDNS setup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    Text(
                        text = "DNS-over-TLS provider profiles",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(DnsPresetCatalog.presets, key = { it.hostname }) { preset ->
                    val isCurrent = currentHostname == preset.hostname &&
                        selectedMode == PrivateDnsManager.DnsMode.CUSTOM
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedMode = PrivateDnsManager.DnsMode.CUSTOM
                                customInput = preset.hostname
                            },
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isCurrent)
                                MaterialTheme.colorScheme.primaryContainer
                            else
                                MaterialTheme.colorScheme.surfaceContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(preset.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(preset.hostname, style = MaterialTheme.typography.bodySmall, color = OmniTokens.brandPrimary())
                                Text(preset.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "Advertised filters: ads ${filterLabel(preset.blocksAds)}, malware ${filterLabel(preset.blocksMalware)}, family ${filterLabel(preset.familyFiltering)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isCurrent) {
                                Icon(Icons.Outlined.Check, contentDescription = "Currently configured", tint = OmniTokens.brandPrimary())
                            }
                            TextButton(
                                enabled = !applying,
                                onClick = { quickApply(preset.hostname) }
                            ) {
                                Text("Apply")
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Filter labels describe provider profiles; filtering is not independently verified by Android. DNS lookup latency is a system-resolver sample, not a provider speed ranking.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                applying = true
                                val success = withContext(Dispatchers.IO) {
                                    PrivateDnsManager.applyDns(selectedMode, customInput.trim())
                                }
                                applying = false
                                if (success) {
                                    Toast.makeText(context, "Private DNS configuration applied!", Toast.LENGTH_SHORT).show()
                                    refresh()
                                } else {
                                    Toast.makeText(context, "Failed to apply DNS settings", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = !applying && (selectedMode != PrivateDnsManager.DnsMode.CUSTOM || customInput.isNotBlank()),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (applying) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Done, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Apply DNS Configuration")
                        }
                    }
                }
            }
        }
    }
}
