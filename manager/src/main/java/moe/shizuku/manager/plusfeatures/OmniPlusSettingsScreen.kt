package moe.shizuku.manager.plusfeatures

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.service.WatchdogManager
import moe.shizuku.manager.utils.runShellResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmniPlusSettingsScreen(onBack: () -> Unit, bottomPadding: Dp = 0.dp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var startup by remember { mutableStateOf(OmniPlusPreferences.loadStartup(context)) }
    var rootCompat by remember { mutableStateOf(OmniPlusPreferences.loadRootCompat(context)) }
    var experimental by remember { mutableStateOf(OmniPlusPreferences.loadExperimental(context)) }
    var showWhatsNew by rememberSaveable { mutableStateOf(false) }
    var statusMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var customSuDraft by rememberSaveable { mutableStateOf(rootCompat.customSuPath) }
    var hiddenPackagesDraft by rememberSaveable { mutableStateOf(rootCompat.hiddenPackagesCsv) }
    var proxyPortDraft by rememberSaveable { mutableStateOf(startup.localAdbProxyPort.toString()) }
    var adbTcpBusy by remember { mutableStateOf(false) }

    fun updateStartup(next: StartupBehaviorConfig) {
        val watchdogChanged = next.watchdogEnabled != startup.watchdogEnabled
        startup = next
        OmniPlusPreferences.saveStartup(context, next)
        if (watchdogChanged) {
            WatchdogManager.reconcileService(context.applicationContext)
        }
    }

    fun updateRoot(next: RootCompatConfig) {
        rootCompat = next
        OmniPlusPreferences.saveRootCompat(context, next)
    }

    fun updateExp(next: ExperimentalConfig) {
        experimental = next
        OmniPlusPreferences.saveExperimental(context, next)
    }

    fun toggleAdbTcp(enable: Boolean) {
        if (adbTcpBusy) return
        adbTcpBusy = true
        val targetPort = if (enable) "5555" else "-1"
        val cmd = "setprop service.adb.tcp.port $targetPort && stop adbd && start adbd"
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching { runShellResult(cmd) }.getOrNull()
                }
                if (result != null && result.isSuccess) {
                    updateStartup(startup.copy(adbTcpOnDeviceEnabled = enable))
                    statusMessage = if (enable) {
                        "ADB TCP enabled on port 5555"
                    } else {
                        "ADB TCP disabled"
                    }
                } else {
                    val reason = when {
                        result == null -> "Shizuku shell unavailable or timed out"
                        result.stderr.isNotBlank() -> result.stderr.take(120)
                        else -> "Exit code ${result.exitCode}"
                    }
                    statusMessage = "ADB TCP toggle failed: $reason"
                }
            } finally {
                adbTcpBusy = false
            }
        }
    }

    val tabs = listOf("Startup", "Root", "Experimental")

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Plus Suite & Experimental",
                        color = ToolboxPalette.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    titleContentColor = ToolboxPalette.TextPrimary,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextPrimary
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ToolboxSegmentedRow(
                options = tabs,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            statusMessage?.let { msg ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = ToolboxPalette.BannerBg,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = ToolboxPalette.BannerText,
                            modifier = Modifier.weight(1f).padding(vertical = 4.dp)
                        )
                        IconButton(onClick = { statusMessage = null }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Dismiss", tint = ToolboxPalette.BannerText)
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item { Spacer(Modifier.height(6.dp)) }

                when (selectedTab) {
                    0 -> {
                        item {
                            Text(
                                text = "Synced toggles apply immediately to app settings; remaining Plus toggles are preview preferences.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ToolboxPalette.TextSecondary,
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp)
                            )
                        }
                        item { PlusSection("Startup & recovery") }
                        item { PlusSwitch("Start on boot", "Synced · Requires Android 11+ or root", startup.startOnBoot) { updateStartup(startup.copy(startOnBoot = it)) } }
                        item { PlusSwitch("Watchdog", "Synced · Keep service healthy & reconcile NightDog", startup.watchdogEnabled) { updateStartup(startup.copy(watchdogEnabled = it)) } }
                        item { PlusSwitch("Restart automatically", "Auto-restart when service stops unexpectedly", startup.restartAutomatically) { updateStartup(startup.copy(restartAutomatically = it)) } }
                        item { PlusSwitch("Restart after an update", "Keep connected apps working after app updates", startup.restartAfterUpdate) { updateStartup(startup.copy(restartAfterUpdate = it)) } }
                        item { PlusSwitch("Allow automation apps", "Allow Tasker/Locale-compatible triggers", startup.allowAutomationApps) { updateStartup(startup.copy(allowAutomationApps = it)) } }
                        item { PlusSwitch("Device hardening & keepalive", "Exempt from Doze & lift background limits", startup.deviceHardeningKeepalive) { updateStartup(startup.copy(deviceHardeningKeepalive = it)) } }
                        item { PlusSwitch("Automatic Root-to-Wireless-ADB fallback", "Fall back to Wireless ADB if root fails", startup.rootToWirelessAdbFallback) { updateStartup(startup.copy(rootToWirelessAdbFallback = it)) } }

                        item { PlusSection("Wireless & ADB") }
                        item { PlusSwitch("Wireless ADB", "Keep ADB port open across restarts", startup.wirelessAdbEnabled) { updateStartup(startup.copy(wirelessAdbEnabled = it)) } }
                        item { PlusSwitch("Intelligent auto-reconnect", "Restart automatically when ADB port is active", startup.intelligentAutoReconnect) { updateStartup(startup.copy(intelligentAutoReconnect = it)) } }
                        item { PlusSwitch("Numerical pairing keyboard", "Use number keypad for pairing codes", startup.numericalPairingKeyboard) { updateStartup(startup.copy(numericalPairingKeyboard = it)) } }
                        item { PlusSwitch("Legacy pairing", "Enter pairing code in a dialog", startup.legacyPairingDialog) { updateStartup(startup.copy(legacyPairingDialog = it)) } }
                        item {
                            PlusSwitch(
                                title = "On-device ADB over TCP (5555)",
                                subtitle = if (adbTcpBusy) "Restarting adbd..." else "Enable ADB TCP mode directly (restarts adbd)",
                                checked = startup.adbTcpOnDeviceEnabled,
                                enabled = !adbTcpBusy
                            ) { enable ->
                                toggleAdbTcp(enable)
                            }
                        }
                        item { PlusSwitch("Bypass Wi-Fi check for WADB", "Allow loopback or mobile-data ADB start", startup.bypassWifiCheckForWadb) { updateStartup(startup.copy(bypassWifiCheckForWadb = it)) } }
                        item { PlusSwitch("Local ADB Proxy Server (${startup.localAdbProxyPort})", "Emulate local ADB server on port ${startup.localAdbProxyPort}", startup.localAdbProxyEnabled) { updateStartup(startup.copy(localAdbProxyEnabled = it)) } }
                        item {
                            val parsedPort = proxyPortDraft.trim().toIntOrNull()
                            val portValid = parsedPort != null && OmniPlusValidators.isValidProxyPort(parsedPort)
                            OutlinedTextField(
                                value = proxyPortDraft,
                                onValueChange = { next ->
                                    proxyPortDraft = next.filter { it.isDigit() }.take(5)
                                    val candidate = proxyPortDraft.toIntOrNull()
                                    if (candidate != null && OmniPlusValidators.isValidProxyPort(candidate)) {
                                        updateStartup(startup.copy(localAdbProxyPort = candidate))
                                    }
                                },
                                label = { Text("Local ADB Proxy Port") },
                                placeholder = { Text("15555") },
                                isError = !portValid,
                                supportingText = {
                                    Text(if (portValid) "Valid port range: 1024–65535" else "Enter a port between 1024 and 65535")
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = plusTextFieldColors()
                            )
                        }
                        item { PlusSwitch("Auto-disable USB debugging", "Turn off USB debugging when stopping", startup.autoDisableUsbDebugging) { updateStartup(startup.copy(autoDisableUsbDebugging = it)) } }

                        item { PlusSection("Network security & App safety") }
                        item { PlusSwitch("App Connection Firewall (Binder Shield)", "Inspect & block suspicious background binder requests", startup.binderShieldEnabled) { updateStartup(startup.copy(binderShieldEnabled = it)) } }
                        item { PlusSwitch("App details in access requests", "Show source and signer offline", startup.offlineAppDetailsInRequests) { updateStartup(startup.copy(offlineAppDetailsInRequests = it)) } }
                        item { PlusSwitch("VirusTotal check", "Hash lookup across 70+ scanners", startup.virusTotalEnabled) { updateStartup(startup.copy(virusTotalEnabled = it)) } }
                        item { PlusSwitch("Pithus check", "Hash lookup & malware intelligence", startup.pithusEnabled) { updateStartup(startup.copy(pithusEnabled = it)) } }

                        item { PlusSection("Notifications & Compatibility") }
                        item { PlusSwitch("Show problems on Home", "Highlight issues on the status card", startup.showProblemsOnHome) { updateStartup(startup.copy(showProblemsOnHome = it)) } }
                        item { PlusSwitch("Messages over other apps", "Show short status messages while in other apps", startup.messagesOverOtherApps) { updateStartup(startup.copy(messagesOverOtherApps = it)) } }
                        item { PlusSwitch("Live Activity Notifications", "Real-time service activity in Watchdog notification", startup.liveActivityNotifications) { updateStartup(startup.copy(liveActivityNotifications = it)) } }
                        item { PlusSwitch("Legacy rish compatibility", "Keep manager running for older rish clients", startup.legacyRishCompat) { updateStartup(startup.copy(legacyRishCompat = it)) } }
                    }

                    1 -> {
                        item { PlusSection("Stock compatibility & SU bridge") }
                        item { PlusSwitch("Crash Fallback", "Offer stock fallback after 3 consecutive crashes", rootCompat.crashFallbackEnabled) { updateRoot(rootCompat.copy(crashFallbackEnabled = it)) } }
                        item { PlusSwitch("Root App Translator (SU Bridge)", "Translate standard root calls through privileged shell", rootCompat.suBridgeEnabled) { updateRoot(rootCompat.copy(suBridgeEnabled = it)) } }
                        item {
                            val suValid = OmniPlusValidators.isValidCustomSuPath(customSuDraft)
                            OutlinedTextField(
                                value = customSuDraft,
                                onValueChange = { next ->
                                    customSuDraft = next
                                    if (OmniPlusValidators.isValidCustomSuPath(next)) {
                                        updateRoot(rootCompat.copy(customSuPath = next.trim()))
                                    }
                                },
                                label = { Text("Custom SU Path") },
                                placeholder = { Text("/system/bin/su") },
                                isError = !suValid,
                                supportingText = {
                                    if (!suValid) {
                                        Text("Invalid path (allowed: / a-z A-Z 0-9 . _ - without '..')")
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = plusTextFieldColors()
                            )
                        }

                        item { PlusSection("Rootless bridges") }
                        item { PlusSwitch("build.prop Redirection", "Redirect property writes to a writable proxy file", rootCompat.buildPropRedirection) { updateRoot(rootCompat.copy(buildPropRedirection = it)) } }
                        item { PlusSwitch("Auto-Approval Bridge", "Approve pm grant for pre-allowed apps", rootCompat.autoApprovalBridge) { updateRoot(rootCompat.copy(autoApprovalBridge = it)) } }
                        item { PlusSwitch("Smart file interceptor", "Preserve permissions on sensitive system paths", rootCompat.smartFileInterceptor) { updateRoot(rootCompat.copy(smartFileInterceptor = it)) } }

                        item { PlusSection("Mocking & simulation") }
                        item { PlusSwitch("Package Query Filter", "Hide manager from package queries", rootCompat.packageQueryFilter) { updateRoot(rootCompat.copy(packageQueryFilter = it)) } }
                        item { PlusSwitch("Firewall Success Mocking", "Return success when local netfilter rules fail", rootCompat.firewallSuccessMocking) { updateRoot(rootCompat.copy(firewallSuccessMocking = it)) } }
                        item { PlusSwitch("Magisk Environment Mocking", "Simulate Magisk properties for legacy tools", rootCompat.magiskEnvMocking) { updateRoot(rootCompat.copy(magiskEnvMocking = it)) } }
                        item { PlusSwitch("BusyBox Simulation", "Return a compatible busybox version string", rootCompat.busyBoxSimulation) { updateRoot(rootCompat.copy(busyBoxSimulation = it)) } }

                        item { PlusSection("Security & Device Owner tools") }
                        item { PlusSwitch("Dhizuku mode", "Delegate Device Owner privileges", rootCompat.dhizukuModeEnabled) { updateRoot(rootCompat.copy(dhizukuModeEnabled = it)) } }
                        item { PlusSwitch("App Cloaking & Stealth Shield", "Hide selected packages from scanners", rootCompat.appCloakingShield) { updateRoot(rootCompat.copy(appCloakingShield = it)) } }
                        item {
                            val rawTokens = hiddenPackagesDraft.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            val validPackages = OmniPlusValidators.parseHiddenPackages(hiddenPackagesDraft)
                            val hasInvalid = rawTokens.size > validPackages.size
                            OutlinedTextField(
                                value = hiddenPackagesDraft,
                                onValueChange = { next ->
                                    hiddenPackagesDraft = next
                                    val tokens = next.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                    val valid = OmniPlusValidators.parseHiddenPackages(next)
                                    if (tokens.size == valid.size) {
                                        updateRoot(rootCompat.copy(hiddenPackagesCsv = valid.joinToString(", ")))
                                    }
                                },
                                label = { Text("Hidden Packages (comma-separated)") },
                                placeholder = { Text("moe.shizuku.privileged.api") },
                                isError = hasInvalid,
                                supportingText = {
                                    val msg = if (hasInvalid) {
                                        "${validPackages.size} valid; ${rawTokens.size - validPackages.size} invalid entry not saved"
                                    } else {
                                        "${validPackages.size} package(s) active"
                                    }
                                    Text(msg)
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = plusTextFieldColors()
                            )
                        }
                        item { PlusSwitch("Auto-Hide While Foregrounded", "Hide active sensitive apps automatically", rootCompat.autoHideWhileForegrounded) { updateRoot(rootCompat.copy(autoHideWhileForegrounded = it)) } }
                        item { PlusSwitch("Freeze with Device Owner", "Suspend apps via DevicePolicyManager", rootCompat.freezeWithDeviceOwner) { updateRoot(rootCompat.copy(freezeWithDeviceOwner = it)) } }
                        item { PlusSwitch("Screen capture lockdown", "Disable screenshots globally", rootCompat.screenCaptureLockdown) { updateRoot(rootCompat.copy(screenCaptureLockdown = it)) } }
                        item { PlusSwitch("USB Data Lockdown", "Disallow USB MTP file transfers", rootCompat.usbDataLockdown) { updateRoot(rootCompat.copy(usbDataLockdown = it)) } }
                    }

                    2 -> {
                        item { PlusSection("Home & app identity") }
                        item { PlusSwitch("App icon & name customization", "Unlock launcher icon & label options", experimental.appIconCustomization) { updateExp(experimental.copy(appIconCustomization = it)) } }
                        item { PlusSwitch("Device control home card", "Quick Wi-Fi, BT, audio & power card on Home", experimental.deviceControlHomeCard) { updateExp(experimental.copy(deviceControlHomeCard = it)) } }

                        item { PlusSection("Look & motion") }
                        item { PlusSwitch("Full colour schemes", "Apply custom accents across the entire app", experimental.fullColourSchemes) { updateExp(experimental.copy(fullColourSchemes = it)) } }
                        item { PlusSwitch("Material screen transitions", "Slide forward & back smoothly", experimental.materialScreenTransitions) { updateExp(experimental.copy(materialScreenTransitions = it)) } }
                        item { PlusSwitch("Expressive controls preview", "Wavy bars, split buttons & flexible nav bar", experimental.expressiveControlsPreview) { updateExp(experimental.copy(expressiveControlsPreview = it)) } }
                        item { PlusSwitch("Edit settings layout", "Reorder and customize settings rows", experimental.editSettingsLayout) { updateExp(experimental.copy(editSettingsLayout = it)) } }
                        item { PlusSwitch("Switches match icon colour", "Sync toggle thumb color with row icon", experimental.switchesMatchIconColour) { updateExp(experimental.copy(switchesMatchIconColour = it)) } }
                        item { PlusSwitch("Greyscale off icons", "Desaturate icons when toggles are off", experimental.greyscaleOffIcons) { updateExp(experimental.copy(greyscaleOffIcons = it)) } }
                        item { PlusSwitch("Quick card moves", "Long-press drag cards directly on Home", experimental.quickCardMoves) { updateExp(experimental.copy(quickCardMoves = it)) } }
                        item { PlusSwitch("Dhizuku limited mode", "Fallback to Profile Owner when blocked", experimental.dhizukuLimitedMode) { updateExp(experimental.copy(dhizukuLimitedMode = it)) } }
                        item { PlusSwitch("Compact Home cards", "Tighter padding and denser Home layout", experimental.compactHomeCards) { updateExp(experimental.copy(compactHomeCards = it)) } }
                        item { PlusSwitch("Search and filters at the bottom", "Move Apps search/filter bar above nav bar", experimental.searchAndFiltersBottom) { updateExp(experimental.copy(searchAndFiltersBottom = it)) } }

                        item { PlusSection("Dock style") }
                        item {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DockStyle.entries.forEach { d ->
                                    FilterChip(
                                        selected = experimental.dockStyle == d,
                                        onClick = { updateExp(experimental.copy(dockStyle = d)) },
                                        label = { Text(d.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        colors = plusChipColors(),
                                        border = plusChipBorder(experimental.dockStyle == d)
                                    )
                                }
                            }
                        }

                        item { PlusSection("Navigation bar corners") }
                        item {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                NavBarCorners.entries.forEach { n ->
                                    FilterChip(
                                        selected = experimental.navBarCorners == n,
                                        onClick = { updateExp(experimental.copy(navBarCorners = n)) },
                                        label = { Text(n.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        colors = plusChipColors(),
                                        border = plusChipBorder(experimental.navBarCorners == n)
                                    )
                                }
                            }
                        }

                        item { PlusSection("Switch row design") }
                        item {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SwitchRowDesign.entries.forEach { s ->
                                    FilterChip(
                                        selected = experimental.switchRowDesign == s,
                                        onClick = { updateExp(experimental.copy(switchRowDesign = s)) },
                                        label = { Text(s.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        colors = plusChipColors(),
                                        border = plusChipBorder(experimental.switchRowDesign == s)
                                    )
                                }
                            }
                        }

                        item { PlusSection("Features in development") }
                        item { PlusSwitch("Display tuner (wm size/density)", "Override resolution and DPI via Shizuku", experimental.displayTunerEnabled) { updateExp(experimental.copy(displayTunerEnabled = it)) } }
                        item { PlusSwitch("Window tuner", "Control free-form windows and Bubble Bars", experimental.windowTunerEnabled) { updateExp(experimental.copy(windowTunerEnabled = it)) } }
                        item { PlusSwitch("System theming bridge (RRO)", "Manage system RRO overlays rootlessly", experimental.systemThemingBridgeEnabled) { updateExp(experimental.copy(systemThemingBridgeEnabled = it)) } }
                        item {
                            Button(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                onClick = { showWhatsNew = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ToolboxPalette.ActivePillBg,
                                    contentColor = ToolboxPalette.ActivePillText
                                )
                            ) {
                                Text("Preview What's New Styles")
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showWhatsNew) {
        WhatsNewSheet(onDismiss = { showWhatsNew = false })
    }
}

@Composable
private fun PlusSection(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = ToolboxPalette.PlugActiveLight,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
    )
}

@Composable
private fun PlusSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val cardShape = RoundedCornerShape(14.dp)
    Surface(
        shape = cardShape,
        color = ToolboxPalette.CardSurface,
        border = BorderStroke(1.dp, if (checked) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider),
        modifier = Modifier
            .clip(cardShape)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = ToolboxPalette.TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ToolboxPalette.TextSecondary)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ToolboxPalette.ActivePillBg,
                    checkedTrackColor = ToolboxPalette.SwitchOrange,
                    checkedBorderColor = ToolboxPalette.SwitchOrange,
                    uncheckedThumbColor = ToolboxPalette.TextMuted,
                    uncheckedTrackColor = ToolboxPalette.SwitchOff,
                    uncheckedBorderColor = ToolboxPalette.Divider,
                    disabledCheckedTrackColor = ToolboxPalette.SwitchOrange.copy(alpha = 0.4f),
                    disabledUncheckedTrackColor = ToolboxPalette.SwitchOff.copy(alpha = 0.4f)
                )
            )
        }
    }
}

@Composable
private fun plusChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = ToolboxPalette.SocketHoleDark,
    labelColor = ToolboxPalette.TextSecondary,
    selectedContainerColor = ToolboxPalette.ActivePillBg,
    selectedLabelColor = ToolboxPalette.ActivePillText
)

@Composable
private fun plusChipBorder(selected: Boolean) = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = ToolboxPalette.Divider,
    selectedBorderColor = ToolboxPalette.ActivePillBg
)

@Composable
private fun plusTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
    unfocusedBorderColor = ToolboxPalette.Divider,
    errorBorderColor = ToolboxPalette.SwitchOrange,
    focusedTextColor = ToolboxPalette.TextPrimary,
    unfocusedTextColor = ToolboxPalette.TextPrimary,
    focusedLabelColor = ToolboxPalette.TextSecondary,
    unfocusedLabelColor = ToolboxPalette.TextMuted,
    cursorColor = ToolboxPalette.SwitchOrange,
    focusedContainerColor = ToolboxPalette.SocketHoleDark,
    unfocusedContainerColor = ToolboxPalette.SocketHoleDark
)
