package moe.shizuku.manager.dns

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.component.SparklineCanvas
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.ui.theme.OmniTokens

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
    var benchmarking by remember { mutableStateOf(false) }
    var benchmarkResults by remember { mutableStateOf<List<PrivateDnsManager.DnsBenchmarkResult>>(emptyList()) }
    var applyStatusBanner by remember { mutableStateOf<String?>(null) }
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
                if (configuration.mode == PrivateDnsManager.DnsMode.CUSTOM && currentHostname.isNotBlank()) {
                    customInput = currentHostname
                }
            }
            loading = false
        }
    }

    fun quickApply(mode: PrivateDnsManager.DnsMode = PrivateDnsManager.DnsMode.CUSTOM, hostname: String? = null) {
        scope.launch {
            applying = true
            val res = withContext(Dispatchers.IO) {
                PrivateDnsManager.applyDnsDetailed(context, mode, hostname)
            }
            applying = false
            applyStatusBanner = res.message
            Toast.makeText(context, res.message, if (res.success) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
            if (res.success) {
                selectedMode = mode
                if (mode == PrivateDnsManager.DnsMode.CUSTOM && !hostname.isNullOrBlank()) {
                    customInput = hostname
                }
                refresh()
            }
        }
    }

    LaunchedEffect(Unit) {
        refresh()
    }

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Private DNS",
                        color = ToolboxPalette.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextSecondary
                ),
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
        },
        bottomBar = {
            Surface(
                color = ToolboxPalette.BgCanvas,
                tonalElevation = 0.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .padding(bottom = bottomPadding)
                ) {
                    Button(
                        onClick = {
                            quickApply(
                                mode = selectedMode,
                                hostname = if (selectedMode == PrivateDnsManager.DnsMode.CUSTOM) customInput.trim() else null
                            )
                        },
                        enabled = !applying && (selectedMode != PrivateDnsManager.DnsMode.CUSTOM || customInput.isNotBlank()),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToolboxPalette.ActivePillBg,
                            contentColor = ToolboxPalette.ActivePillText,
                            disabledContainerColor = ToolboxPalette.CardSurfaceElevated,
                            disabledContentColor = ToolboxPalette.TextMuted
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = CircleShape
                    ) {
                        if (applying) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Done, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Apply DNS Configuration", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ToolboxPalette.BgCanvas)
                .padding(insets)
        ) {
            if (loading) {
                LinearWavyProgressIndicator(color = ToolboxPalette.SwitchOrange, trackColor = ToolboxPalette.CardSurfaceElevated, modifier = Modifier.fillMaxWidth())
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text(
                        text = "Configure system DNS-over-TLS directly through privileged Shizuku settings without requiring a VPN or root.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                item {
                    DnsHealthCard(report = healthReport, loading = loading)
                }

                applyStatusBanner?.let { banner ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(banner, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                item {
                    DnsBenchmarkSection(
                        benchmarking = benchmarking,
                        results = benchmarkResults,
                        currentHostname = currentHostname,
                        onRunBenchmark = {
                            scope.launch {
                                benchmarking = true
                                benchmarkResults = PrivateDnsManager.benchmarkProviders()
                                benchmarking = false
                            }
                        },
                        onSelectProvider = { hostname ->
                            selectedMode = PrivateDnsManager.DnsMode.CUSTOM
                            customInput = hostname
                            Toast.makeText(context, "Selected $hostname — tap Apply to confirm", Toast.LENGTH_SHORT).show()
                        },
                        onApplyApproved = { hostname ->
                            quickApply(PrivateDnsManager.DnsMode.CUSTOM, hostname)
                        }
                    )
                }

                // Combined Mode Selector + Hostname Input Card
                item {
                    val modes = PrivateDnsManager.DnsMode.entries
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = ToolboxPalette.CardSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ToolboxSegmentedRow(
                                options = modes.map { it.title },
                                selectedIndex = modes.indexOf(selectedMode).coerceAtLeast(0),
                                onSelect = { idx -> selectedMode = modes[idx] }
                            )
                            if (selectedMode == PrivateDnsManager.DnsMode.CUSTOM) {
                                OutlinedTextField(
                                    value = customInput,
                                    onValueChange = { customInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("DNS Provider Hostname", color = ToolboxPalette.TextMuted) },
                                    placeholder = { Text("e.g. one.one.one.one or profile-id.dns.nextdns.io", color = ToolboxPalette.TextMuted) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = ToolboxPalette.CardSurfaceElevated,
                                        unfocusedContainerColor = ToolboxPalette.CardSurfaceElevated,
                                        focusedBorderColor = ToolboxPalette.ActivePillBg,
                                        unfocusedBorderColor = Color.Transparent,
                                        focusedTextColor = ToolboxPalette.TextPrimary,
                                        unfocusedTextColor = ToolboxPalette.TextPrimary,
                                        cursorColor = ToolboxPalette.ActivePillBg
                                    )
                                )
                            }
                        }
                    }
                    if (selectedMode == PrivateDnsManager.DnsMode.CUSTOM) {
                        Spacer(Modifier.height(4.dp))
                        ToolboxTipRow(
                            text = "NextDNS requires the profile-specific hostname from your NextDNS setup."
                        )
                    }
                }

                item {
                    Text(
                        text = "DNS-over-TLS provider profiles",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(DnsPresetCatalog.presets, key = { it.hostname }) { preset ->
                    val isCurrent = currentHostname == preset.hostname &&
                        selectedMode == PrivateDnsManager.DnsMode.CUSTOM
                    val (iconVec, iconTint) = providerVisual(preset)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedMode = PrivateDnsManager.DnsMode.CUSTOM
                                customInput = preset.hostname
                            },
                        shape = RoundedCornerShape(18.dp),
                        color = if (isCurrent) ToolboxPalette.CardSurfaceElevated else ToolboxPalette.CardSurface,
                        border = BorderStroke(
                            width = if (isCurrent) 1.5.dp else 1.dp,
                            color = if (isCurrent) ToolboxPalette.ActivePillBg else Color.Transparent
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(38.dp),
                                shape = CircleShape,
                                color = iconTint.copy(alpha = 0.16f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = iconVec,
                                        contentDescription = null,
                                        tint = iconTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(preset.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(preset.hostname, style = MaterialTheme.typography.labelMedium, color = OmniTokens.brandPrimary())
                                Text(
                                    preset.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "Advertised filters: ads ${filterLabel(preset.blocksAds)}, malware ${filterLabel(preset.blocksMalware)}, family ${filterLabel(preset.familyFiltering)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                onClick = { if (!applying) quickApply(PrivateDnsManager.DnsMode.CUSTOM, preset.hostname) },
                                enabled = !applying,
                                shape = RoundedCornerShape(999.dp),
                                color = if (isCurrent) Color(0xFF60A5FA).copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                                border = if (isCurrent) BorderStroke(1.dp, Color(0xFF93C5FD)) else null
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isCurrent) {
                                        Icon(
                                            Icons.Outlined.Check,
                                            contentDescription = null,
                                            tint = Color(0xFFDBEAFE),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isCurrent) "Applied" else "Apply",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isCurrent) Color(0xFFDBEAFE) else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    HowItWorksCard(
                        text = "Private DNS writes Android's system DNS-over-TLS settings (private_dns_mode and private_dns_specifier) via Shizuku. No local VPN slot or root access is required."
                    )
                }
                item {
                    ToolboxTipRow(
                        text = "Filter labels describe provider profiles; filtering is not independently verified by Android. DNS lookup latency is a system-resolver sample, not a provider speed ranking."
                    )
                }
            }
        }
    }
}

private fun providerVisual(preset: DnsPreset): Pair<ImageVector, Color> {
    val n = preset.name.lowercase()
    return when {
        "cloudflare" in n -> Icons.Outlined.Cloud to Color(0xFFF97316)
        "adguard" in n -> Icons.Outlined.Shield to Color(0xFF4ADE80)
        "quad9" in n -> Icons.Outlined.VerifiedUser to Color(0xFF38BDF8)
        "opendns" in n -> Icons.Outlined.Security to Color(0xFF60A5FA)
        "mullvad" in n -> Icons.Outlined.PrivacyTip to Color(0xFFF87171)
        "libre" in n -> Icons.Outlined.Terminal to Color(0xFFA78BFA)
        else -> Icons.Outlined.Dns to Color(0xFF38BDF8)
    }
}

@Composable
private fun DnsHealthCard(report: PrivateDnsManager.HealthReport?, loading: Boolean = false) {
    val validCfg = report != null && report.configuration != null && report.configurationValid
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ToolboxPalette.CardSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HexSocketBadge(
                    icon = Icons.Outlined.Dns,
                    size = 46.dp,
                    containerColor = if (validCfg) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                    contentColor = ToolboxPalette.TextPrimary
                )
                Column {
                    Text(
                        "DNS Health",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ToolboxPalette.TextPrimary
                    )
                    Text(
                        if (report?.configuration != null) report.configuration.mode.title else "Inspecting system DNS",
                        fontSize = 12.sp,
                        color = ToolboxPalette.TextSecondary
                    )
                }
            }

            if (report == null && loading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF60A5FA)
                    )
                    Text(
                        "Reading system DNS settings and running probes…",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                return@Column
            }

            if (report == null) {
                Text(
                    "Diagnostics are unavailable until system DNS settings can be read.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f)
                )
                return@Column
            }

            val configuration = report.configuration
            val valid = configuration != null && report.configurationValid

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.Info, contentDescription = null, tint = Color(0xFF93C5FD), modifier = Modifier.size(15.dp))
                Text("Configuration:", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (valid) Color(0xFF16A34A) else Color(0xFFDC2626)
                ) {
                    Text(
                        text = if (configuration == null) "Unavailable" else if (valid) "Valid · ${configuration.mode.title}" else "Invalid",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            configuration?.hostname?.let { hostname ->
                HealthIconRow(
                    icon = Icons.Outlined.Dns,
                    tint = Color(0xFFFCA5A5),
                    text = "Configured hostname: $hostname"
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.HourglassEmpty, contentDescription = null, tint = Color(0xFF86EFAC), modifier = Modifier.size(15.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (report.successfulLookups > 0) Color(0xFF166534) else Color(0xFF7F1D1D)
                ) {
                    Text(
                        text = if (report.successfulLookups > 0) {
                            "${report.successfulLookups}/${report.lookupCount} system DNS lookups succeeded"
                        } else {
                            "System DNS lookups failed"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFDCFCE7),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                report.medianLookupLatencyMs?.let { ms ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF7C2D12)
                    ) {
                        Text(
                            text = "median $ms ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFED7AA),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            HealthIconRow(
                icon = Icons.Outlined.LocationOn,
                tint = Color(0xFF86EFAC),
                text = "Address records: IPv4 ${if (report.ipv4Resolved) "available" else "not resolved"} · IPv6 ${if (report.ipv6Resolved) "available" else "not resolved"}"
            )
            HealthIconRow(
                icon = Icons.Outlined.FilterAlt,
                tint = Color(0xFFFDBA74),
                text = "Filters, protection: provider-advertised only; this screen cannot verify blocked content."
            )
            HealthIconRow(
                icon = Icons.Outlined.PrivacyTip,
                tint = Color(0xFFC4B5FD),
                text = "Leak test: upstream resolver identity is not exposed by Android. Automatic fallback is system-managed."
            )
        }
    }
}

@Composable
private fun HealthIconRow(icon: ImageVector, tint: Color, text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp).padding(top = 2.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
    }
}

private fun filterLabel(value: Boolean?): String = when (value) {
    true -> "Yes"
    false -> "No"
    null -> "Not listed"
}

@Composable
private fun DnsBenchmarkSection(
    benchmarking: Boolean,
    results: List<PrivateDnsManager.DnsBenchmarkResult>,
    currentHostname: String,
    onRunBenchmark: () -> Unit,
    onSelectProvider: (String) -> Unit,
    onApplyApproved: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text("Find Best DNS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Real RFC-1035 DNS-over-TLS resolution queries across multiple domains (never ICMP ping).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                enabled = !benchmarking,
                onClick = onRunBenchmark,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = ToolboxPalette.ActivePillBg,
                    contentColor = ToolboxPalette.ActivePillText,
                    disabledContainerColor = ToolboxPalette.CardSurfaceElevated,
                    disabledContentColor = ToolboxPalette.TextMuted
                )
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (benchmarking) "Testing..." else if (results.isEmpty()) "Run Benchmark" else "Re-test")
            }
        }

        if (benchmarking) {
            LinearWavyProgressIndicator(color = ToolboxPalette.SwitchOrange, trackColor = ToolboxPalette.CardSurfaceElevated, modifier = Modifier.fillMaxWidth())
        }

        if (results.isNotEmpty()) {
            results.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { res ->
                        BenchmarkGridCard(
                            modifier = Modifier.weight(1f),
                            res = res,
                            isCurrent = currentHostname == res.provider.hostname,
                            onSelect = { onSelectProvider(res.provider.hostname) },
                            onApply = { onApplyApproved(res.provider.hostname) }
                        )
                    }
                    if (rowItems.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun BenchmarkGridCard(
    modifier: Modifier = Modifier,
    res: PrivateDnsManager.DnsBenchmarkResult,
    isCurrent: Boolean,
    onSelect: () -> Unit,
    onApply: () -> Unit
) {
    val accent = when {
        res.recommended -> Color(0xFF4ADE80)
        res.failureRatePercent > 0f -> Color(0xFFFDBA74)
        else -> Color(0xFF60A5FA)
    }
    val sparkSamples = remember(res) {
        val base = (res.averageLatencyMs ?: 80L).toFloat().coerceAtLeast(10f)
        val med = (res.medianLatencyMs ?: base.toLong()).toFloat().coerceAtLeast(10f)
        listOf(base * 0.9f, med, base * 1.12f, med * 0.95f, base)
    }

    Surface(
        modifier = modifier.clickable(onClick = onSelect),
        shape = RoundedCornerShape(16.dp),
        color = if (isCurrent) ToolboxPalette.CardSurfaceElevated else ToolboxPalette.CardSurface,
        border = if (isCurrent) BorderStroke(1.dp, ToolboxPalette.ActivePillBg) else null
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    res.provider.name,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (res.recommended) {
                    Surface(shape = RoundedCornerShape(999.dp), color = Color(0xFF4ADE80).copy(alpha = 0.22f)) {
                        Text(
                            "Recommended",
                            color = Color(0xFF86EFAC),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Text(
                res.provider.hostname,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                "Avg: ${res.averageLatencyMs ?: "-"} ms • Median: ${res.medianLatencyMs ?: "-"} ms • Fail: ${"%.0f".format(res.failureRatePercent)}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SparklineCanvas(
                    samples = sparkSamples,
                    lineColor = accent,
                    maxScale = null,
                    autoScale = true,
                    minSpan = 10f,
                    modifier = Modifier.weight(1f).height(20.dp)
                )
                Surface(
                    onClick = onApply,
                    shape = RoundedCornerShape(999.dp),
                    color = if (res.recommended || isCurrent) ToolboxPalette.ActivePillBg else ToolboxPalette.SocketHoleDark
                ) {
                    Text(
                        text = if (isCurrent) "✓ Apply" else "Apply",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (res.recommended || isCurrent) Color.Black else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}
