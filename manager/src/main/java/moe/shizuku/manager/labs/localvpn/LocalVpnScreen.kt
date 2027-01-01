package moe.shizuku.manager.labs.localvpn

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.VpnService
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxPermissionBanner
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.ui.component.LabToolStatus
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalTelevision
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.utils.DnsHostnameValidator

private enum class LocalVpnTab(val label: String) {
    OVERVIEW("Overview"), DNS("DNS"), PROTECTION("Protection"), APPS("Apps"), PROFILES("Profiles"), DIAGNOSTICS("Diagnostics"), ADVANCED("Advanced")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalVpnScreen(bottomPadding: Dp = 0.dp, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val amoled = LocalAmoledTheme.current
    val isTv = LocalTelevision.current
    val repository = remember(context) { LocalVpnRepository(context.applicationContext) }
    val blocklistRepo = remember(context) { LocalVpnBlocklistRepository(context.applicationContext) }
    val config by repository.configFlow.collectAsState(initial = LocalVpnConfig())
    val runtime by LocalVpnStateHolder.state.collectAsState()

    var selectedTab by remember { mutableStateOf(LocalVpnTab.OVERVIEW) }
    var healthResult by remember { mutableStateOf<DnsHealthResult?>(null) }
    var checkingHealth by remember { mutableStateOf(false) }
    var blocklistSources by remember { mutableStateOf(blocklistRepo.loadSources()) }
    var pendingProfile by remember { mutableStateOf<NetworkProfile?>(null) }
    var showVpnConflictDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var ruleInput by remember { mutableStateOf("") }
    var ruleError by remember { mutableStateOf<String?>(null) }

    val otherVpnActive = remember(runtime.tunnelState) { LocalVpnDiagnostics.isOtherVpnActive(context, runtime.tunnelState.isActive) }
    val vpnPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) LocalVpnService.start(context)
        else LocalVpnStateHolder.update { it.copy(tunnelState = TunnelState.PERMISSION_REQUIRED, lastError = "VPN permission was denied. Local VPN cannot start without Android consent.") }
    }

    fun requestConnect() {
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) vpnPermissionLauncher.launch(prepareIntent) else LocalVpnService.start(context)
    }

    fun saveAndReload(transform: (LocalVpnConfig) -> LocalVpnConfig) {
        scope.launch { repository.updateConfig(transform); LocalVpnService.reloadConfig(context) }
    }

    LaunchedEffect(Unit) { blocklistSources = withContext(Dispatchers.IO) { blocklistRepo.loadSources() } }

    val topBanner: LabToolStatus? = when {
        runtime.tunnelState == TunnelState.ERROR && !runtime.lastError.isNullOrBlank() -> LabToolStatus.Error("Local VPN Error", runtime.lastError.orEmpty())
        runtime.tunnelState == TunnelState.PERMISSION_REQUIRED -> LabToolStatus.Permission("Android VPN Permission Required", "Approve the system consent prompt to establish the on-device Local VPN tunnel.", "Grant") { requestConnect() }
        otherVpnActive && !runtime.tunnelState.isActive -> LabToolStatus.Warning("Another VPN Is Active", "Android allows only one active VPN per profile. Starting Local VPN may disconnect the current VPN.")
        else -> null
    }

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Local VPN Lab",
                        color = ToolboxPalette.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextSecondary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (runtime.tunnelState.isActive) {
                        IconButton(onClick = { LocalVpnService.stop(context) }) {
                            Icon(Icons.Outlined.Stop, contentDescription = "Emergency Stop Local VPN", tint = ToolboxPalette.SwitchOrange)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ToolboxPalette.BgCanvas)
                .padding(padding)
                .padding(horizontal = 16.dp)
                .padding(bottom = bottomPadding + 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (runtime.tunnelState == TunnelState.PERMISSION_REQUIRED) {
                ToolboxPermissionBanner(
                    text = "Approve Android VPN consent to start the on-device Local VPN tunnel.",
                    onClick = { requestConnect() }
                )
            } else if (runtime.tunnelState == TunnelState.ERROR && !runtime.lastError.isNullOrBlank()) {
                Surface(
                    color = ToolboxPalette.SwitchOrange.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        runtime.lastError.orEmpty(),
                        color = ToolboxPalette.TextPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else if (otherVpnActive && !runtime.tunnelState.isActive) {
                ToolboxTipRow(
                    text = "Another VPN is active. Starting Local VPN may disconnect it because Android allows one active VPN per profile."
                )
            }
            ConnectionHeroCard(
                runtime, config, amoled, isTv,
                onConnect = { if (otherVpnActive && !runtime.tunnelState.isActive) showVpnConflictDialog = true else requestConnect() },
                onStop = { LocalVpnService.stop(context) },
                onPauseToggle = { if (runtime.tunnelState == TunnelState.PAUSED) LocalVpnService.resume(context) else LocalVpnService.pause(context) }
            )
            ToolboxTipRow(
                text = "On-device VPN only (${runtime.engineCapability.label}): no remote servers, IP hiding, or geo-spoofing."
            )
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LocalVpnTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    Surface(
                        shape = CircleShape,
                        color = if (selected) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurface,
                        modifier = Modifier.clip(CircleShape).clickable { selectedTab = tab }
                    ) {
                        Text(
                            tab.label,
                            color = if (selected) ToolboxPalette.ActivePillText else ToolboxPalette.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                        )
                    }
                }
            }
            when (selectedTab) {
                LocalVpnTab.OVERVIEW -> OverviewSection(config, runtime, amoled)
                LocalVpnTab.DNS -> DnsSection(config, healthResult, checkingHealth, ::saveAndReload) {
                    checkingHealth = true
                    scope.launch {
                        healthResult = withContext(Dispatchers.IO) { LocalVpnDnsResolver().checkHealth(config, LocalVpnDiagnostics.getSystemDnsServers(context)) }
                        checkingHealth = false
                    }
                }
                LocalVpnTab.PROTECTION -> ProtectionSection(
                    config, blocklistSources, ruleInput, ruleError,
                    onRuleInputChange = { ruleInput = it; ruleError = null },
                    onToggleCategory = { cat, enabled -> saveAndReload { cur -> val next = cur.enabledCategories.toMutableSet(); if (enabled) next.add(cat) else next.remove(cat); cur.copy(enabledCategories = next, activeProfileId = NetworkProfileId.CUSTOM) } },
                    onAddRule = { type ->
                        val normalized = LocalVpnPolicyEngine.normalizePattern(ruleInput)
                        if (normalized == null) ruleError = "Enter a valid domain (e.g., ads.example.com or *.example.com)."
                        else {
                            saveAndReload { cur ->
                                val newRule = DomainRule("user_${System.currentTimeMillis()}_${normalized.hashCode()}", normalized, type, expiresAtMs = if (type == DomainRuleType.TEMP_ALLOW || type == DomainRuleType.TEMP_BLOCK) System.currentTimeMillis() + 3600_000L else null)
                                cur.copy(userRules = listOf(newRule) + cur.userRules.filterNot { it.pattern == normalized && it.type == type })
                            }
                            ruleInput = ""
                        }
                    },
                    onDeleteRule = { id -> saveAndReload { cur -> cur.copy(userRules = cur.userRules.filterNot { it.id == id }) } },
                    onUpdateSource = { id ->
                        scope.launch {
                            val res = blocklistRepo.updateSource(id)
                            blocklistSources = withContext(Dispatchers.IO) { blocklistRepo.loadSources() }
                            Toast.makeText(context, res.fold({ "Updated ${it.name} (${it.domainCount} domains)" }, { "Update failed: ${it.message}" }), Toast.LENGTH_SHORT).show()
                            LocalVpnService.reloadConfig(context)
                        }
                    },
                    onRollbackSource = { id ->
                        scope.launch {
                            val res = withContext(Dispatchers.IO) { blocklistRepo.rollbackSource(id) }
                            blocklistSources = withContext(Dispatchers.IO) { blocklistRepo.loadSources() }
                            Toast.makeText(context, res.fold({ "Rolled back ${it.name}" }, { "Rollback failed: ${it.message}" }), Toast.LENGTH_SHORT).show()
                            LocalVpnService.reloadConfig(context)
                        }
                    }
                )
                LocalVpnTab.APPS -> LocalVpnAppPicker(
                    routing = config.appRouting,
                    onRoutingChange = { next -> saveAndReload { it.copy(appRouting = next) } },
                    onResetRouting = {
                        scope.launch { repository.resetRouting(); LocalVpnService.reloadConfig(context) }
                    }
                )
                LocalVpnTab.PROFILES -> ProfilesSection(config, { pendingProfile = it }) {
                    scope.launch {
                        val restored = repository.restorePreviousProfile()
                        Toast.makeText(context, if (restored != null) "Restored previous profile" else "No previous profile snapshot saved yet", Toast.LENGTH_SHORT).show()
                        if (restored != null) LocalVpnService.reloadConfig(context)
                    }
                }
                LocalVpnTab.DIAGNOSTICS -> DiagnosticsSection(context, config, runtime)
                LocalVpnTab.ADVANCED -> AdvancedSection(config, ::saveAndReload, { LocalVpnStateHolder.clearQueryLog() }) { showResetDialog = true }
            }
        }
    }

    pendingProfile?.let { target ->
        val diffs = remember(config, target) { LocalVpnRepository.computeProfileDiff(config, target) }
        AlertDialog(
            onDismissRequest = { pendingProfile = null },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = { Text("Apply ${target.id.label} Mode?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(target.id.description, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                    if (diffs.isEmpty()) Text("No settings will change.") else diffs.forEach { Text("• ${it.setting}: ${it.beforeValue} → ${it.afterValue}", style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val chosen = target; pendingProfile = null
                    scope.launch { repository.savePreviousProfileSnapshot(config); repository.saveConfig(LocalVpnRepository.applyProfile(config, chosen)); LocalVpnService.reloadConfig(context) }
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { pendingProfile = null }) { Text("Cancel") } }
        )
    }

    if (showVpnConflictDialog) {
        AlertDialog(
            onDismissRequest = { showVpnConflictDialog = false },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            icon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null) },
            title = { Text("Replace Active VPN?") },
            text = { Text("Another VPN is currently active on this device. Android allows only one VPN per user profile, so starting Local VPN Lab may disconnect your existing VPN.") },
            confirmButton = { Button(onClick = { showVpnConflictDialog = false; requestConnect() }) { Text("Continue") } },
            dismissButton = { TextButton(onClick = { showVpnConflictDialog = false }) { Text("Cancel") } }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = { Text("Reset Local VPN Lab?") },
            text = { Text("This clears all saved profiles, custom domain rules, app routing selections, and downloaded blocklists.") },
            confirmButton = {
                Button(colors = ButtonDefaults.buttonColors(containerColor = OmniTokens.semanticError()), onClick = {
                    showResetDialog = false; LocalVpnService.stop(context)
                    scope.launch { repository.resetAll(); withContext(Dispatchers.IO) { blocklistRepo.clearAllLists() }; blocklistSources = withContext(Dispatchers.IO) { blocklistRepo.loadSources() }; LocalVpnStateHolder.clearQueryLog() }
                }) { Text("Reset All") }
            },
            dismissButton = { TextButton(onClick = { showResetDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ConnectionHeroCard(runtime: LocalVpnRuntimeState, config: LocalVpnConfig, amoled: Boolean, isTv: Boolean, onConnect: () -> Unit, onStop: () -> Unit, onPauseToggle: () -> Unit) {
    val statusColor = when (runtime.tunnelState) {
        TunnelState.CONNECTED -> OmniTokens.statusConnectedColor()
        TunnelState.PAUSED, TunnelState.RECONNECTING, TunnelState.PERMISSION_REQUIRED -> OmniTokens.statusWarningColor()
        TunnelState.ERROR -> OmniTokens.statusErrorColor()
        else -> OmniTokens.statusDisconnectedColor()
    }
    val uptimeMs = runtime.connectedSinceMs?.let { (System.currentTimeMillis() - it).coerceAtLeast(0L) } ?: 0L
    Surface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(24.dp),
        color = ToolboxPalette.CardSurface
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(if (isTv) 22.dp else 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HexSocketBadge(
                    icon = if (runtime.tunnelState.isActive) Icons.Outlined.Shield else Icons.Outlined.Security,
                    size = 54.dp,
                    containerColor = if (runtime.tunnelState.isActive) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                    contentColor = ToolboxPalette.TextPrimary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(runtime.tunnelState.label, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold), color = ToolboxPalette.TextPrimary)
                    Text("${config.activeProfileId.label} · ${runtime.activeDnsLabel}" + if (runtime.encryptedDnsVerified) " · TLS verified" else "", style = MaterialTheme.typography.bodySmall, color = ToolboxPalette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (runtime.tunnelState.isActive) {
                    OutlinedButton(
                        onClick = onPauseToggle,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, ToolboxPalette.Divider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(if (runtime.tunnelState == TunnelState.PAUSED) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (runtime.tunnelState == TunnelState.PAUSED) "Resume" else "Pause")
                    }
                    Button(
                        onClick = onStop,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.SwitchOrange, contentColor = ToolboxPalette.TextPrimary)
                    ) {
                        Icon(Icons.Outlined.Stop, null); Spacer(Modifier.width(6.dp)); Text("Stop")
                    }
                } else {
                    Button(
                        onClick = onConnect,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text("Connect Local VPN", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ToolboxPalette.CardSurfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricPill("Uptime", LocalVpnDiagnostics.formatDuration(uptimeMs))
                MetricPill("Blocked", runtime.counters.dnsQueriesBlocked.toString())
                MetricPill("Allowed", runtime.counters.dnsQueriesAllowed.toString())
                MetricPill("Cache", runtime.counters.dnsCacheHits.toString())
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = ToolboxPalette.TextPrimary, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun OverviewSection(config: LocalVpnConfig, runtime: LocalVpnRuntimeState, amoled: Boolean) {
    val conflicts = remember(config.userRules, config.appRouting) { LocalVpnPolicyEngine.detectConflicts(config.userRules, config.appRouting) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InfoRowCard("Active Mode", "${config.activeProfileId.label} · ${runtime.engineCapability.label}", amoled)
        InfoRowCard("DNS Transport", "${config.dnsMode.label} (${if (runtime.encryptedDnsVerified) "TLS verified" else "Unverified / plain / idle"})", amoled)
        InfoRowCard("Filtering Categories", config.enabledCategories.joinToString(", ") { it.label }.ifBlank { "None enabled" }, amoled)
        InfoRowCard("Network Activity (actual)", "Packets: ${runtime.counters.packetsIn} in / ${runtime.counters.packetsOut} out · Data: ${LocalVpnDiagnostics.formatBytes(runtime.counters.bytesIn)} in / ${LocalVpnDiagnostics.formatBytes(runtime.counters.bytesOut)} out", amoled)
        if (conflicts.isNotEmpty()) {
            Surface(color = ToolboxPalette.SwitchOrange.copy(alpha = 0.16f), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${conflicts.size} rule conflict(s) detected", color = ToolboxPalette.TextPrimary, fontWeight = FontWeight.SemiBold)
                    conflicts.take(5).forEach { Text("• ${it.pattern}: ${it.description}", color = ToolboxPalette.TextSecondary, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        HowItWorksCard(
            text = "Local VPN Lab creates a local on-device Android VpnService loop to intercept DNS queries, apply domain block/allow lists, route selected apps, and resolve via encrypted DoT when enabled."
        )
    }
}

@Composable
private fun DnsSection(config: LocalVpnConfig, healthResult: DnsHealthResult?, checking: Boolean, onUpdateConfig: ((LocalVpnConfig) -> LocalVpnConfig) -> Unit, onTestDns: () -> Unit) {
    var dotInput by remember(config.customDotHostname) { mutableStateOf(config.customDotHostname) }
    var dotError by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("DNS Mode", style = MaterialTheme.typography.titleSmall)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DnsMode.entries.forEach { mode -> FilterChip(selected = config.dnsMode == mode, onClick = { onUpdateConfig { it.copy(dnsMode = mode, activeProfileId = NetworkProfileId.CUSTOM) } }, label = { Text(mode.label, softWrap = false) }) }
        }
        Text("Selectable Public DNS Resolvers", style = MaterialTheme.typography.titleSmall)
        LocalVpnDnsResolver.BUILT_IN_ENDPOINTS.forEach { ep ->
            Surface(color = if (config.selectedEndpointId == ep.id) ToolboxPalette.CardSurfaceElevated else ToolboxPalette.CardSurface, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Dns, null); Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ep.name, fontWeight = FontWeight.Medium)
                        Text("${ep.hostname} · ${ep.ipv4}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { onUpdateConfig { it.copy(selectedEndpointId = ep.id, activeProfileId = NetworkProfileId.CUSTOM) } }) { Text(if (config.selectedEndpointId == ep.id) "Selected" else "Use") }
                }
            }
        }
        if (config.dnsMode == DnsMode.DOT) {
            OutlinedTextField(value = dotInput, onValueChange = { dotInput = it; dotError = null }, label = { Text("Custom DoT Hostname (optional)") }, isError = dotError != null, supportingText = dotError?.let { { Text(it) } }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedButton(onClick = {
                if (dotInput.isBlank()) onUpdateConfig { it.copy(customDotHostname = "") }
                else DnsHostnameValidator.normalize(dotInput)?.let { norm -> onUpdateConfig { it.copy(customDotHostname = norm) } } ?: run { dotError = "Invalid hostname." }
            }) { Text("Save DoT Hostname") }
        }
        OutlinedButton(onClick = onTestDns, enabled = !checking, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Refresh, null); Spacer(Modifier.width(8.dp)); Text(if (checking) "Testing DNS..." else "Test Resolver & Verify TLS")
        }
        healthResult?.let { res ->
            Surface(color = if (res.reachable) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(if (res.reachable) "Reachable · ${res.endpointLabel}" else "Unreachable · ${res.endpointLabel}", fontWeight = FontWeight.SemiBold)
                    Text("TLS verified: ${res.encryptedVerified} · Latency: ${res.latencyMs?.let { "$it ms" } ?: "N/A"}", style = MaterialTheme.typography.bodySmall)
                    res.error?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable
private fun ProtectionSection(config: LocalVpnConfig, sources: List<BlocklistSource>, ruleInput: String, ruleError: String?, onRuleInputChange: (String) -> Unit, onToggleCategory: (BlockCategory, Boolean) -> Unit, onAddRule: (DomainRuleType) -> Unit, onDeleteRule: (String) -> Unit, onUpdateSource: (String) -> Unit, onRollbackSource: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Categories", style = MaterialTheme.typography.titleSmall)
        BlockCategory.entries.forEach { cat ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(cat.label, fontWeight = FontWeight.Medium)
                    Text(cat.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = cat in config.enabledCategories, onCheckedChange = { onToggleCategory(cat, it) }, colors = SwitchDefaults.colors(checkedThumbColor = ToolboxPalette.TextPrimary, checkedTrackColor = ToolboxPalette.SwitchOrange, uncheckedThumbColor = ToolboxPalette.TextSecondary, uncheckedTrackColor = ToolboxPalette.SwitchOff))
            }
        }
        Text("Custom Domain Rules", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(value = ruleInput, onValueChange = onRuleInputChange, label = { Text("Domain or wildcard (*.example.com)") }, isError = ruleError != null, supportingText = ruleError?.let { { Text(it) } }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { onAddRule(DomainRuleType.BLOCK) }, modifier = Modifier.weight(1f)) { Icon(Icons.Outlined.Block, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Block") }
            OutlinedButton(onClick = { onAddRule(DomainRuleType.ALLOW) }, modifier = Modifier.weight(1f)) { Icon(Icons.Outlined.CheckCircle, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Allow") }
            OutlinedButton(onClick = { onAddRule(DomainRuleType.TEMP_ALLOW) }, modifier = Modifier.weight(1f)) { Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("1h Allow") }
        }
        config.userRules.take(25).forEach { rule ->
            Surface(color = ToolboxPalette.CardSurface, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(rule.pattern, fontWeight = FontWeight.Medium)
                        Text("${rule.type.label} · source: ${rule.source}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDeleteRule(rule.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete rule") }
                }
            }
        }
        Text("Attributed Blocklists", style = MaterialTheme.typography.titleSmall)
        sources.forEach { src ->
            Surface(color = ToolboxPalette.CardSurface, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${src.name} (${src.licence})", fontWeight = FontWeight.Medium)
                    Text("${src.category.label} · ${src.domainCount} domains · ${src.attribution}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    src.lastError?.let { Text("Last error: $it", style = MaterialTheme.typography.bodySmall, color = OmniTokens.semanticError()) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onUpdateSource(src.id) }) { Text("Update") }
                        if (src.hasRollback) TextButton(onClick = { onRollbackSource(src.id) }) { Text("Rollback") }
                    }
                }
            }
        }
        Text("Note: DNS/domain filtering cannot block same-domain ads or inspect encrypted page payloads.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProfilesSection(config: LocalVpnConfig, onSelectProfile: (NetworkProfile) -> Unit, onRestorePrevious: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LocalVpnRepository.BUILT_IN_PROFILES.forEach { profile ->
            val selected = config.activeProfileId == profile.id
            Surface(color = if (selected) ToolboxPalette.CardSurfaceElevated else ToolboxPalette.CardSurface, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Tune, null); Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.id.label, fontWeight = FontWeight.SemiBold)
                        Text(profile.id.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { onSelectProfile(profile) }) { Text(if (selected) "Active" else "Preview") }
                }
            }
        }
        OutlinedButton(onClick = onRestorePrevious, modifier = Modifier.fillMaxWidth()) { Text("Restore Previous Profile") }
    }
}

@Composable
private fun DiagnosticsSection(context: Context, config: LocalVpnConfig, runtime: LocalVpnRuntimeState) {
    val snap = remember(config, runtime) { LocalVpnDiagnostics.snapshot(context, config, runtime) }
    val report = remember(snap) { LocalVpnDiagnostics.buildRedactedReport(snap) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InfoRowCard("Transport", "${snap.networkTransport} (validated=${snap.networkValidated}, captive=${snap.captivePortal})", false)
        InfoRowCard("IP Stack", "IPv4=${snap.ipv4Available} · IPv6=${snap.ipv6Available} · MTU=${snap.mtu}", false)
        InfoRowCard("DNS Resolver", "${snap.dnsResolverLabel} · TLS verified=${snap.encryptedDnsVerified} · Fallback=${snap.fallbackActive}", false)
        InfoRowCard("Last DNS Latency", snap.lastDnsLatencyMs?.let { "$it ms" } ?: "Not measured yet", false)
        InfoRowCard("Handover Events", "${snap.recentHandovers.size} recorded", false)
        Button(onClick = {
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Local VPN Diagnostics", report))
            Toast.makeText(context, "Copied redacted diagnostic report", Toast.LENGTH_SHORT).show()
        }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Copy Redacted Diagnostics") }
    }
}

@Composable
private fun AdvancedSection(config: LocalVpnConfig, onUpdateConfig: ((LocalVpnConfig) -> LocalVpnConfig) -> Unit, onClearQueryLog: () -> Unit, onRequestResetAll: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ToggleRow("Fail-Open Default", "Allow connectivity if Local VPN encounters an error.", config.failOpen) { v -> onUpdateConfig { it.copy(failOpen = v) } }
        ToggleRow("Auto-Reconnect on Network Change", "Bounded exponential backoff retries.", config.autoReconnect) { v -> onUpdateConfig { it.copy(autoReconnect = v) } }
        ToggleRow("IPv6 DNS Routing", "Intercept IPv6 DNS via fd00:4f6d:6e69::2.", config.ipv6Enabled) { v -> onUpdateConfig { it.copy(ipv6Enabled = v) } }
        ToggleRow("DNS Cache", "Bounded LRU cache respecting TTL (30s–3600s).", config.dnsCacheEnabled) { v -> onUpdateConfig { it.copy(dnsCacheEnabled = v) } }
        ToggleRow("Local Query Log (OFF by default)", "Stores recent domains only in memory; never exported.", config.queryLogEnabled) { v -> onUpdateConfig { it.copy(queryLogEnabled = v) } }
        Column {
            Text("TUN MTU: ${config.mtu}", style = MaterialTheme.typography.bodyMedium)
            Slider(value = config.mtu.toFloat(), onValueChange = { value -> onUpdateConfig { it.copy(mtu = ((value / 20f).toInt() * 20).coerceIn(LocalVpnRepository.MIN_MTU, LocalVpnRepository.MAX_MTU)) } }, valueRange = LocalVpnRepository.MIN_MTU.toFloat()..LocalVpnRepository.MAX_MTU.toFloat(), colors = SliderDefaults.colors(thumbColor = ToolboxPalette.ActivePillBg, activeTrackColor = ToolboxPalette.SwitchOrange, inactiveTrackColor = ToolboxPalette.CardSurfaceElevated))
        }
        OutlinedButton(onClick = onClearQueryLog, modifier = Modifier.fillMaxWidth()) { Text("Clear Local Query Log") }
        OutlinedButton(onClick = onRequestResetAll, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = OmniTokens.semanticError())) { Text("Clear All Rules, Profiles & Lists") }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchDefaults.colors(checkedThumbColor = ToolboxPalette.TextPrimary, checkedTrackColor = ToolboxPalette.SwitchOrange, uncheckedThumbColor = ToolboxPalette.TextSecondary, uncheckedTrackColor = ToolboxPalette.SwitchOff))
    }
}

@Composable
private fun InfoRowCard(title: String, value: String, amoled: Boolean) {
    Surface(color = ToolboxPalette.CardSurface, shape = RoundedCornerShape(20.dp), border = if (amoled) BorderStroke(1.dp, OmniTokens.hairlineColor()) else null, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
