package moe.shizuku.manager.plusfeatures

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import moe.shizuku.manager.utils.runShellCommand

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmniPlusSettingsScreen(onBack: () -> Unit, bottomPadding: Dp = 0.dp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var startup by remember { mutableStateOf(OmniPlusPreferences.loadStartup(context)) }
    var rootCompat by remember { mutableStateOf(OmniPlusPreferences.loadRootCompat(context)) }
    var experimental by remember { mutableStateOf(OmniPlusPreferences.loadExperimental(context)) }
    var showWhatsNew by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var customSuDraft by remember(rootCompat.customSuPath) { mutableStateOf(rootCompat.customSuPath) }

    fun updateStartup(next: StartupBehaviorConfig) {
        startup = next
        OmniPlusPreferences.saveStartup(context, next)
    }

    fun updateRoot(next: RootCompatConfig) {
        rootCompat = next
        OmniPlusPreferences.saveRootCompat(context, next)
    }

    fun updateExp(next: ExperimentalConfig) {
        experimental = next
        OmniPlusPreferences.saveExperimental(context, next)
    }

    fun runQuickCmd(label: String, cmd: String) {
        scope.launch {
            val out = withContext(Dispatchers.IO) {
                runCatching { runShellCommand(cmd)?.trim() ?: "Failed (Shizuku shell unavailable)" }.getOrElse { it.message ?: "Failed" }
            }
            statusMessage = if (out.isBlank()) "$label applied" else "$label: ${out.take(100)}"
        }
    }

    val tabs = listOf("Startup", "Root", "Experimental")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Plus Suite & Experimental", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showWhatsNew = true }) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = "What's New")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = {
                            if (selectedTab != idx) statusMessage = null
                            selectedTab = idx
                        },
                        text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }

            statusMessage?.let { msg ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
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
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f).padding(vertical = 4.dp)
                        )
                        IconButton(onClick = { statusMessage = null }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Dismiss")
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
                        item { PlusSection("Startup & recovery") }
                        item { PlusSwitch("Start on boot", "Requires Android 11+ or root", startup.startOnBoot) { updateStartup(startup.copy(startOnBoot = it)) } }
                        item { PlusSwitch("Watchdog", "Keep service healthy and restart on crash", startup.watchdogEnabled) { updateStartup(startup.copy(watchdogEnabled = it)) } }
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
                            PlusSwitch("On-device ADB over TCP (5555)", "Enable ADB TCP mode directly", startup.adbTcpOnDeviceEnabled) {
                                updateStartup(startup.copy(adbTcpOnDeviceEnabled = it))
                                if (it) {
                                    runQuickCmd("ADB TCP enabled", "setprop service.adb.tcp.port 5555")
                                } else {
                                    runQuickCmd("ADB TCP disabled", "setprop service.adb.tcp.port -1")
                                }
                            }
                        }
                        item { PlusSwitch("Bypass Wi-Fi check for WADB", "Allow loopback or mobile-data ADB start", startup.bypassWifiCheckForWadb) { updateStartup(startup.copy(bypassWifiCheckForWadb = it)) } }
                        item { PlusSwitch("Local ADB Proxy Server (15555)", "Emulate local ADB server on port ${startup.localAdbProxyPort}", startup.localAdbProxyEnabled) { updateStartup(startup.copy(localAdbProxyEnabled = it)) } }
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
                                modifier = Modifier.fillMaxWidth()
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
                            val rawTokens = rootCompat.hiddenPackagesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            val validPackages = OmniPlusValidators.parseHiddenPackages(rootCompat.hiddenPackagesCsv)
                            val hasInvalid = rawTokens.size > validPackages.size
                            OutlinedTextField(
                                value = rootCompat.hiddenPackagesCsv,
                                onValueChange = { updateRoot(rootCompat.copy(hiddenPackagesCsv = it)) },
                                label = { Text("Hidden Packages (comma-separated)") },
                                placeholder = { Text("moe.shizuku.privileged.api") },
                                isError = hasInvalid,
                                supportingText = {
                                    val msg = if (hasInvalid) {
                                        "${validPackages.size} valid; ${rawTokens.size - validPackages.size} invalid entry ignored"
                                    } else {
                                        "${validPackages.size} package(s) active"
                                    }
                                    Text(msg)
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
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
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DockStyle.entries.forEach { d ->
                                    FilterChip(
                                        selected = experimental.dockStyle == d,
                                        onClick = { updateExp(experimental.copy(dockStyle = d)) },
                                        label = { Text(d.label) }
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
                                        label = { Text(n.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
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
                                        label = { Text(s.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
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
                                onClick = { showWhatsNew = true }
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
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
    )
}

@Composable
private fun PlusSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.clickable { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
