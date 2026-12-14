@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package moe.shizuku.manager.dolphy

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.ConsumerIrManager
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.dolphy.viewmodel.DolphySection
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

private enum class DolphyHostTab(val title: String, val icon: ImageVector) {
    TOOLS("Tools", Icons.Rounded.Build),
    IR_REMOTE("IR Blaster", Icons.Rounded.SettingsRemote),
    CATALOG("Plugins", Icons.Rounded.Storefront),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

private data class ScannedBleDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val serviceCount: Int
)

/**
 * Lightweight built-in Dolphy Hardware Lab hosted directly inside OmniShizuku.
 * Avoids requiring a separate APK install while keeping base APK tiny via on-demand
 * Flipper-IRDB / Dolphy-app-Plugins downloads and eliminating dual overlapping navbars.
 */
@Composable
fun DolphyScreen(
    onBackPress: () -> Unit,
    initialSection: DolphySection? = null,
    onOpenLabsStore: () -> Unit = {}
) {
    val context = LocalContext.current
    var activeTab by remember(initialSection) {
        mutableStateOf(
            when (initialSection) {
                DolphySection.IR -> DolphyHostTab.IR_REMOTE
                DolphySection.PLUGINS -> DolphyHostTab.CATALOG
                DolphySection.SETTINGS -> DolphyHostTab.SETTINGS
                else -> DolphyHostTab.TOOLS
            }
        )
    }
    var selectedToolSection by remember(initialSection) {
        mutableStateOf(
            when (initialSection) {
                DolphySection.BLUETOOTH, DolphySection.NFC, DolphySection.NETWORK, DolphySection.QR -> initialSection
                else -> DolphySection.BLUETOOTH
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Dolphy Hardware Lab", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Built-in Modular Hardware Suite",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackPress) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                DolphyHostTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { activeTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.title) },
                        label = { Text(tab.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeTab) {
                DolphyHostTab.TOOLS -> DolphyToolsTab(
                    context = context,
                    selectedSection = selectedToolSection,
                    onSelectSection = { selectedToolSection = it }
                )
                DolphyHostTab.IR_REMOTE -> DolphyIrTab(context = context)
                DolphyHostTab.CATALOG -> DolphyCatalogTab(context = context)
                DolphyHostTab.SETTINGS -> DolphySettingsTab(
                    context = context,
                    onOpenLabsStore = onOpenLabsStore
                )
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun DolphyToolsTab(
    context: Context,
    selectedSection: DolphySection,
    onSelectSection: (DolphySection) -> Unit
) {
    val sections = listOf(
        DolphySection.BLUETOOTH to "BLE",
        DolphySection.NFC to "NFC",
        DolphySection.NETWORK to "Network",
        DolphySection.QR to "QR Code"
    )

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            sections.forEachIndexed { idx, (sec, label) ->
                SegmentedButton(
                    selected = selectedSection == sec,
                    onClick = { onSelectSection(sec) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = sections.size)
                ) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        when (selectedSection) {
            DolphySection.BLUETOOTH -> DolphyBlePanel(context)
            DolphySection.NFC -> DolphyNfcPanel(context)
            DolphySection.NETWORK -> DolphyNetworkPanel(context)
            DolphySection.QR -> DolphyQrPanel()
            else -> DolphyBlePanel(context)
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun DolphyBlePanel(context: Context) {
    val btManager = remember { context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager }
    val adapter = btManager?.adapter
    var scanning by remember { mutableStateOf(false) }
    val devices = remember { mutableStateMapOf<String, ScannedBleDevice>() }

    val requiredPerms = remember {
        if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
    var hasPerms by remember {
        mutableStateOf(
            requiredPerms.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasPerms = result.values.all { it }
    }

    val callback = remember {
        object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val dev = result.device ?: return
                val addr = dev.address ?: return
                val name = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "BLE Device"
                val svcCount = result.scanRecord?.serviceUuids?.size ?: 0
                devices[addr] = ScannedBleDevice(addr, name, result.rssi, svcCount)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (scanning && hasPerms) {
                runCatching { adapter?.bluetoothLeScanner?.stopScan(callback) }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("BLE Scanner & Service Inspector", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = when {
                        adapter == null -> "Bluetooth adapter unavailable on this device."
                        !adapter.isEnabled -> "Bluetooth is turned off. Enable Bluetooth to scan BLE beacons."
                        !hasPerms -> "Grant nearby Bluetooth permission to scan BLE devices."
                        scanning -> "Scanning... ${devices.size} device(s) detected."
                        else -> "Ready to scan nearby BLE advertisements and GATT services."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!hasPerms) {
                        Button(onClick = { permLauncher.launch(requiredPerms) }) {
                            Text("Grant Permission")
                        }
                    } else if (adapter?.isEnabled == true) {
                        Button(
                            onClick = {
                                if (scanning) {
                                    runCatching { adapter.bluetoothLeScanner?.stopScan(callback) }
                                    scanning = false
                                } else {
                                    devices.clear()
                                    runCatching { adapter.bluetoothLeScanner?.startScan(callback) }
                                        .onSuccess { scanning = true }
                                        .onFailure {
                                            Toast.makeText(context, it.message ?: "Scan failed", Toast.LENGTH_SHORT).show()
                                        }
                                }
                            }
                        ) {
                            Text(if (scanning) "Stop Scan" else "Start BLE Scan")
                        }
                    }
                    if (devices.isNotEmpty()) {
                        OutlinedButton(onClick = { devices.clear() }) {
                            Text("Clear")
                        }
                    }
                }
            }
        }

        val sorted = devices.values.sortedByDescending { it.rssi }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            itemsIndexed(sorted, key = { idx, d -> "${d.address}#$idx" }) { _, dev ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dev.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${dev.address} • ${dev.serviceCount} UUID(s)",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "${dev.rssi} dBm",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DolphyNfcPanel(context: Context) {
    val nfcAdapter = remember { NfcAdapter.getDefaultAdapter(context) }
    val hasHce = remember {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("NFC / RFID & HCE Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = when {
                    nfcAdapter == null -> "No NFC hardware found on this device."
                    !nfcAdapter.isEnabled -> "NFC hardware detected, currently disabled in system settings."
                    else -> "NFC is active and ready. HCE card emulation supported: ${if (hasHce) "Yes" else "No"}."
                },
                style = MaterialTheme.typography.bodyMedium
            )
            if (nfcAdapter != null) {
                Button(
                    onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
                    }
                ) {
                    Text("Open System NFC Settings")
                }
            }
        }
    }
}

@Composable
private fun DolphyNetworkPanel(context: Context) {
    val scope = rememberCoroutineScope()
    var targetHost by remember { mutableStateOf("192.168.1.1") }
    var probeLog by remember { mutableStateOf("Enter a local host IP to probe common ports (22, 80, 443, 5555, 8080).") }
    var running by remember { mutableStateOf(false) }

    val wifiIp = remember {
        runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val ip = wm?.connectionInfo?.ipAddress ?: 0
            if (ip == 0) null
            else "${ip and 0xff}.${ip shr 8 and 0xff}.${ip shr 16 and 0xff}.${ip shr 24 and 0xff}"
        }.getOrNull()
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("LAN & Port Diagnostics", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Local Wi-Fi IP: ${wifiIp ?: "Unavailable"}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
                OutlinedTextField(
                    value = targetHost,
                    onValueChange = { targetHost = it },
                    label = { Text("Target Host / Gateway") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = !running && targetHost.isNotBlank(),
                    onClick = {
                        running = true
                        probeLog = "Scanning $targetHost..."
                        scope.launch {
                            val ports = listOf(22, 53, 80, 443, 5555, 8080, 9100)
                            val results = withContext(Dispatchers.IO) {
                                ports.map { port ->
                                    val open = runCatching {
                                        Socket().use { s ->
                                            s.connect(InetSocketAddress(targetHost.trim(), port), 450)
                                            true
                                        }
                                    }.getOrDefault(false)
                                    "Port $port: ${if (open) "OPEN" else "closed"}"
                                }
                            }
                            probeLog = results.joinToString("\n")
                            running = false
                        }
                    }
                ) {
                    Text(if (running) "Probing..." else "Probe Common Ports")
                }
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = probeLog,
                modifier = Modifier.padding(14.dp),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun DolphyQrPanel() {
    var payload by remember { mutableStateOf("WIFI:T:WPA;S:OmniShizukuLab;P:shizuku123;;") }
    val qrBitmap by remember(payload) {
        derivedStateOf {
            runCatching {
                val matrix = QRCodeWriter().encode(payload.ifBlank { "OmniShizuku" }, BarcodeFormat.QR_CODE, 420, 420)
                val bmp = Bitmap.createBitmap(420, 420, Bitmap.Config.RGB_565)
                for (x in 0 until 420) {
                    for (y in 0 until 420) {
                        bmp.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                    }
                }
                bmp.asImageBitmap()
            }.getOrNull()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = payload,
            onValueChange = { payload = it },
            label = { Text("QR Payload (Wi-Fi / URL / Text)") },
            modifier = Modifier.fillMaxWidth()
        )
        qrBitmap?.let { bmp ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .padding(12.dp)
            ) {
                Image(bitmap = bmp, contentDescription = "Generated QR Code", modifier = Modifier.size(220.dp))
            }
        }
    }
}

@Composable
private fun DolphyIrTab(context: Context) {
    val irManager = remember { context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager }
    val hasIr = remember { irManager?.hasIrEmitter() == true }
    val scope = rememberCoroutineScope()
    var installedFiles by remember { mutableStateOf(DolphyPluginsRepository.listInstalledPacks(context)) }
    val localPacks = remember(installedFiles) {
        listOf(DolphyPluginsRepository.builtInQuickIrPack()) +
            installedFiles.filter { it.extension.equals("ir", true) }
                .mapNotNull { DolphyPluginsRepository.parseFlipperIrFile(it) }
    }
    var downloading by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Infrared Transmitter & On-Demand IRDB", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (hasIr) "Built-in IR blaster detected and ready."
                        else "This phone lacks a hardware IR emitter (you can still download .ir packs for inspection).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        enabled = !downloading,
                        onClick = {
                            downloading = true
                            scope.launch {
                                val sampleUrl = DolphyPluginsRepository.defaultIrPackUrl("TVs/Samsung/Samsung_BN59.ir")
                                val res = DolphyPluginsRepository.downloadFileToDir(
                                    sampleUrl,
                                    DolphyPluginsRepository.irdbRoot(context),
                                    "Samsung_TV.ir"
                                )
                                downloading = false
                                installedFiles = DolphyPluginsRepository.listInstalledPacks(context)
                                Toast.makeText(
                                    context,
                                    if (res.isSuccess) "Downloaded Samsung_TV.ir" else "Download failed: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    ) {
                        Text(if (downloading) "Downloading..." else "Download Samsung Flipper-IRDB Sample")
                    }
                }
            }
        }

        itemsIndexed(localPacks, key = { idx, p -> "${p.name}#$idx" }) { _, pack ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${pack.name} (${pack.category})", fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pack.buttons.take(4).forEach { btn ->
                            FilledTonalButton(
                                modifier = Modifier.weight(1f),
                                enabled = hasIr,
                                onClick = {
                                    runCatching { irManager?.transmit(btn.frequencyHz, btn.pattern) }
                                        .onSuccess {
                                            Toast.makeText(context, "Sent ${btn.name}", Toast.LENGTH_SHORT).show()
                                        }
                                        .onFailure {
                                            Toast.makeText(context, it.message ?: "IR failed", Toast.LENGTH_SHORT).show()
                                        }
                                }
                            ) {
                                Text(btn.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DolphyCatalogTab(context: Context) {
    val scope = rememberCoroutineScope()
    var catalog by remember { mutableStateOf<List<DolphyCatalogPlugin>>(emptyList()) }
    var channels by remember { mutableStateOf<List<DolphyChannelBuild>>(emptyList()) }
    var companionStatus by remember { mutableStateOf(DolphyPluginsRepository.companionStatus(context)) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var warningMsg by remember { mutableStateOf<String?>(null) }
    var installed by remember { mutableStateOf(DolphyPluginsRepository.listInstalledPacks(context)) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedChannel by remember { mutableStateOf(moe.shizuku.manager.module.StoreChannel.ALL) }
    var sortOption by remember { mutableStateOf(moe.shizuku.manager.module.StoreSortOption.POPULAR) }
    var showHistory by remember { mutableStateOf(false) }
    var detailPlugin by remember { mutableStateOf<DolphyCatalogPlugin?>(null) }

    var companionBusy by remember { mutableStateOf(false) }
    var companionProgress by remember { mutableStateOf<Float?>(null) }
    var companionMessage by remember { mutableStateOf<String?>(null) }
    var showCompanionDetails by remember { mutableStateOf(false) }
    var confirmUninstallCompanion by remember { mutableStateOf(false) }

    var packProgress by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var packErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    fun loadAll(force: Boolean = false) {
        scope.launch {
            loading = true
            errorMsg = null
            companionStatus = DolphyPluginsRepository.companionStatus(context)
            DolphyPluginsRepository.fetchCatalogWithCache(context, forceRefresh = force)
                .onSuccess { res ->
                    catalog = res.plugins
                    channels = res.channelReleases
                    warningMsg = if (res.fromCache) res.warningMessage else null
                }
                .onFailure { err ->
                    errorMsg = err.message ?: "Unable to fetch Dolphy-app-Plugins catalog"
                }
            loading = false
        }
    }

    LaunchedEffect(Unit) { loadAll(force = false) }

    fun installOrUpdateCompanion(build: DolphyChannelBuild? = null) {
        val targetBuild = build ?: channels.firstOrNull { !it.prerelease } ?: channels.firstOrNull()
        val url = targetBuild?.apkUrl ?: DOLPHY_COMPANION_APK_URL
        val sha = targetBuild?.apkSha256 ?: DOLPHY_COMPANION_SHA256
        val versionLabel = targetBuild?.tag ?: "companion-v1.0.0"

        scope.launch {
            try {
                companionBusy = true
                companionProgress = 0f
                companionMessage = "Downloading Dolphy companion ($versionLabel)..."
                val apkDir = File(context.cacheDir, "companion_apks").apply { mkdirs() }
                val dl = DolphyPluginsRepository.downloadFileToDir(
                    url = url,
                    targetDir = apkDir,
                    fileName = "$DOLPHY_COMPANION_PACKAGE.apk",
                    expectedSha256 = sha,
                    onProgress = { p ->
                        kotlinx.coroutines.MainScope().launch {
                            if (companionBusy) companionProgress = p
                        }
                    }
                )
                dl.onSuccess { apkFile ->
                    companionProgress = null
                    companionMessage = "Scanning & installing..."
                    val def = moe.shizuku.manager.feature.plugin.LabPluginDefinition(
                        id = "plugin.dolphy",
                        name = "Dolphy Hardware Lab",
                        description = "Dolphy companion APK",
                        kind = moe.shizuku.manager.feature.plugin.PluginKind.COMPANION_APK,
                        packageName = DOLPHY_COMPANION_PACKAGE,
                        apkUrl = url
                    )
                    val scanReport = moe.shizuku.manager.security.safety.PluginAntivirusScanner.scanFile(context, apkFile)
                    val scanned = moe.shizuku.manager.feature.plugin.PreparedPluginScan.Scanned(apkFile, def, scanReport)
                    val opRes = moe.shizuku.manager.feature.plugin.LabPluginManager.installScannedFile(
                        context = context,
                        scanned = scanned,
                        allowUnsafeOverride = false,
                        onStatus = { statusText ->
                            kotlinx.coroutines.MainScope().launch { companionMessage = statusText }
                        }
                    )
                    companionStatus = DolphyPluginsRepository.companionStatus(context)
                    val backendLabel = if (moe.shizuku.manager.utils.ShizukuStateMachine.isRunning()) "Shizuku" else "Android Installer"
                    val succeeded = opRes is moe.shizuku.manager.feature.plugin.PluginOperationResult.Message && opRes.success
                    moe.shizuku.manager.module.StoreHistoryStore.record(
                        context = context,
                        title = "Dolphy Hardware Lab Companion",
                        targetId = DOLPHY_COMPANION_PACKAGE,
                        storeName = "Dolphy Store",
                        version = versionLabel,
                        status = if (succeeded) "Installed" else "Pending / Dispatched",
                        backend = backendLabel
                    )
                    moe.shizuku.manager.feature.plugin.LabPluginManager.handleResultInUi(context, opRes) {}
                }.onFailure { err ->
                    companionMessage = null
                    Toast.makeText(context, "Download failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
            } catch (t: Throwable) {
                Toast.makeText(context, "Install error: ${t.message ?: t.javaClass.simpleName}", Toast.LENGTH_LONG).show()
            } finally {
                companionBusy = false
                companionProgress = null
                companionMessage = null
            }
        }
    }

    val latestTag = channels.firstOrNull { !it.prerelease }?.tag ?: "v1.0.0"
    val companionHasUpdate = companionStatus.installed &&
        !companionStatus.versionName.isNullOrBlank() &&
        !latestTag.removePrefix("companion-v").removePrefix("v").equals(
            companionStatus.versionName?.removePrefix("v"),
            ignoreCase = true
        ) &&
        latestTag != "v1.0.0"

    val categories = remember(catalog) {
        listOf("All") + catalog.map { it.category }.distinct().sorted()
    }
    val installedNames = remember(installed) { installed.map { it.name.lowercase() }.toSet() }
    val filteredPlugins = remember(catalog, searchQuery, selectedCategory, selectedChannel, sortOption, installedNames) {
        catalog.filter { plugin ->
            val qOk = searchQuery.isBlank() ||
                plugin.name.contains(searchQuery, true) ||
                plugin.description.contains(searchQuery, true) ||
                plugin.author.contains(searchQuery, true)
            val catOk = selectedCategory == "All" || plugin.category.equals(selectedCategory, true)
            val chOk = selectedChannel == moe.shizuku.manager.module.StoreChannel.ALL ||
                selectedChannel.name == plugin.channel.name
            qOk && catOk && chOk
        }.let { list ->
            when (sortOption) {
                moe.shizuku.manager.module.StoreSortOption.NAME -> list.sortedBy { it.name.lowercase() }
                moe.shizuku.manager.module.StoreSortOption.RECENT -> list.sortedByDescending { it.updatedAt }
                moe.shizuku.manager.module.StoreSortOption.INSTALLED -> list.sortedByDescending {
                    val fileName = it.downloadUrl.substringAfterLast('/').ifBlank { "${it.id}.dolphyplugin" }
                    fileName.lowercase() in installedNames
                }
                moe.shizuku.manager.module.StoreSortOption.POPULAR -> list
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Dolphy Companion APK", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (companionStatus.installed) {
                                    "Installed v${companionStatus.versionName ?: "1.0.0"} • ${companionStatus.packageName}"
                                } else {
                                    "Not installed • ${companionStatus.packageName}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (companionStatus.installed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (companionStatus.installed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                if (companionStatus.installed) "Installed" else "Available",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        "Manage Dolphy cleanly through OmniShizuku without cluttering your main Android app list.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (companionBusy) {
                        val activeProgress = companionProgress
                        companionMessage?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                        if (activeProgress != null) {
                            LinearProgressIndicator(progress = { activeProgress }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { showCompanionDetails = true }) {
                            Text("Details")
                        }
                        if (!companionStatus.installed) {
                            Button(enabled = !companionBusy, onClick = { installOrUpdateCompanion() }, modifier = Modifier.weight(1f)) {
                                Text("Install (~91 MB)")
                            }
                        } else {
                            if (companionStatus.canLaunch) {
                                Button(onClick = { DolphyPluginsRepository.openCompanionApp(context) }, modifier = Modifier.weight(1f)) {
                                    Text("Open")
                                }
                            }
                            if (companionHasUpdate) {
                                FilledTonalButton(enabled = !companionBusy, onClick = { installOrUpdateCompanion() }) {
                                    Text("Update")
                                }
                            } else {
                                OutlinedButton(enabled = !companionBusy, onClick = { installOrUpdateCompanion() }) {
                                    Text("Reinstall")
                                }
                            }
                            OutlinedButton(
                                enabled = !companionBusy,
                                onClick = { confirmUninstallCompanion = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Uninstall")
                            }
                        }
                    }
                }
            }
        }

        item {
            moe.shizuku.manager.module.UnifiedStoreControlsHeader(
                storeTitle = "Dolphy Plugin Store",
                subtitle = "${catalog.size} catalog plugins • ${installed.size} local pack(s)",
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                categories = categories,
                selectedCategory = selectedCategory,
                onSelectCategory = { selectedCategory = it },
                selectedChannel = selectedChannel,
                onSelectChannel = { selectedChannel = it },
                sortOption = sortOption,
                onSelectSort = { sortOption = it },
                updatableCount = if (companionHasUpdate) 1 else 0,
                checkingUpdates = loading,
                onCheckUpdates = { loadAll(force = true) },
                onShowHistory = { showHistory = true }
            )
        }

        if (loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }

        warningMsg?.let { msg ->
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Text(msg, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        errorMsg?.let { msg ->
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Catalog fetch error: $msg",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { loadAll(force = true) }) { Text("Retry") }
                    }
                }
            }
        }

        itemsIndexed(filteredPlugins, key = { idx, item -> "${item.id}#$idx" }) { _, plugin ->
            val targetName = plugin.downloadUrl.substringAfterLast('/').ifBlank { "${plugin.id}.dolphyplugin" }
            val localFile = File(DolphyPluginsRepository.packsRoot(context), targetName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
            val isDownloaded = localFile.isFile
            val mapped = moe.shizuku.manager.module.UnifiedStoreItem(
                id = plugin.id,
                title = plugin.name,
                developer = plugin.author,
                summary = plugin.description,
                category = plugin.category,
                version = plugin.version,
                updatedAt = plugin.updatedAt,
                compatibility = "Dolphy Runtime / Companion APK",
                projectUrl = plugin.postUrl.ifBlank { plugin.downloadUrl },
                downloadUrl = plugin.downloadUrl,
                channel = moe.shizuku.manager.module.StoreChannel.valueOf(
                    when (plugin.channel) {
                        ReleaseChannel.BETA -> moe.shizuku.manager.module.StoreChannel.BETA.name
                        ReleaseChannel.DEV -> moe.shizuku.manager.module.StoreChannel.DEV.name
                        ReleaseChannel.PRE_RELEASE -> moe.shizuku.manager.module.StoreChannel.PRE_RELEASE.name
                        else -> moe.shizuku.manager.module.StoreChannel.STABLE.name
                    }
                ),
                installed = isDownloaded
            )

            val launchPackDownload: () -> Unit = {
                scope.launch {
                    packErrors = packErrors - plugin.id
                    packProgress = packProgress + (plugin.id to 0f)
                    val res = DolphyPluginsRepository.downloadFileToDir(
                        url = plugin.downloadUrl,
                        targetDir = DolphyPluginsRepository.packsRoot(context),
                        fileName = targetName,
                        onProgress = { p -> packProgress = packProgress + (plugin.id to p) }
                    )
                    packProgress = packProgress - plugin.id
                    installed = DolphyPluginsRepository.listInstalledPacks(context)
                    if (res.isSuccess) {
                        moe.shizuku.manager.module.StoreHistoryStore.record(
                            context = context,
                            title = plugin.name,
                            targetId = plugin.id,
                            storeName = "Dolphy Plugins",
                            version = plugin.version,
                            status = "Downloaded",
                            backend = "App Storage"
                        )
                        Toast.makeText(context, "Saved ${plugin.name}", Toast.LENGTH_SHORT).show()
                    } else {
                        packErrors = packErrors + (plugin.id to (res.exceptionOrNull()?.message ?: "Download failed"))
                    }
                }
            }

            moe.shizuku.manager.module.UnifiedStoreItemCard(
                item = mapped,
                progress = packProgress[plugin.id],
                errorMessage = packErrors[plugin.id],
                onOpenDetails = { detailPlugin = plugin },
                onInstallOrUpdate = launchPackDownload,
                onUninstall = {
                    if (localFile.delete()) {
                        installed = DolphyPluginsRepository.listInstalledPacks(context)
                        Toast.makeText(context, "Removed ${plugin.name}", Toast.LENGTH_SHORT).show()
                    }
                },
                onRetry = launchPackDownload,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }

    detailPlugin?.let { plugin ->
        val targetName = plugin.downloadUrl.substringAfterLast('/').ifBlank { "${plugin.id}.dolphyplugin" }
        val localFile = File(DolphyPluginsRepository.packsRoot(context), targetName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
        val mapped = moe.shizuku.manager.module.UnifiedStoreItem(
            id = plugin.id,
            title = plugin.name,
            developer = plugin.author,
            summary = plugin.description,
            category = plugin.category,
            version = plugin.version,
            updatedAt = plugin.updatedAt,
            compatibility = "Dolphy Companion Plugin Runtime",
            releaseNotes = if (localFile.isFile) "Cached locally at ${localFile.name} (${localFile.length() / 1024} KB)." else null,
            projectUrl = plugin.postUrl.ifBlank { plugin.downloadUrl },
            downloadUrl = plugin.downloadUrl,
            installed = localFile.isFile
        )
        moe.shizuku.manager.module.UnifiedStoreDetailSheet(
            item = mapped,
            onDismiss = { detailPlugin = null },
            onInstallOrUpdate = {
                detailPlugin = null
                scope.launch {
                    DolphyPluginsRepository.downloadFileToDir(plugin.downloadUrl, DolphyPluginsRepository.packsRoot(context), targetName)
                    installed = DolphyPluginsRepository.listInstalledPacks(context)
                }
            },
            onReinstall = {
                detailPlugin = null
                scope.launch {
                    DolphyPluginsRepository.downloadFileToDir(plugin.downloadUrl, DolphyPluginsRepository.packsRoot(context), targetName)
                    installed = DolphyPluginsRepository.listInstalledPacks(context)
                }
            },
            onUninstallConfirmed = {
                localFile.delete()
                installed = DolphyPluginsRepository.listInstalledPacks(context)
                detailPlugin = null
            },
            onOpenExternal = {
                moe.shizuku.manager.utils.CustomTabsHelper.launchUrlOrCopy(context, mapped.projectUrl ?: DOLPHY_COMPANION_APK_URL)
            }
        )
    }

    if (showCompanionDetails) {
        AlertDialog(
            onDismissRequest = { showCompanionDetails = false },
            title = { Text("Dolphy Companion Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Package: ${companionStatus.packageName}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Status: " + if (companionStatus.installed) {
                            "Installed (v${companionStatus.versionName}, code ${companionStatus.versionCode})"
                        } else {
                            "Not installed"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("Compatibility: Android ${companionStatus.minSdk}+", style = MaterialTheme.typography.bodySmall)
                    Text("APK Source: krishna3163/OmniShizuku-Labs (companion-v1.0.0)", style = MaterialTheme.typography.bodySmall)
                    if (companionStatus.permissions.isNotEmpty()) {
                        Text(
                            "Permissions (${companionStatus.permissions.size}): ${companionStatus.permissions.take(6).joinToString { it.substringAfterLast('.') }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (channels.isNotEmpty()) {
                        Text("Available Channels:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        channels.take(4).forEach { build ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${build.channel.label}: ${build.tag}", style = MaterialTheme.typography.labelSmall)
                                TextButton(onClick = {
                                    showCompanionDetails = false
                                    installOrUpdateCompanion(build)
                                }) { Text("Install") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { loadAll(force = true) }) { Text("Check Updates") }
            },
            dismissButton = {
                TextButton(onClick = { showCompanionDetails = false }) { Text("Close") }
            }
        )
    }

    if (confirmUninstallCompanion) {
        AlertDialog(
            onDismissRequest = { confirmUninstallCompanion = false },
            title = { Text("Uninstall Dolphy Companion?") },
            text = { Text("Removes ${companionStatus.packageName} via the available authorized backend (Shizuku/Root/System prompt).") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        confirmUninstallCompanion = false
                        scope.launch {
                            val def = moe.shizuku.manager.feature.plugin.LabPluginDefinition(
                                id = "plugin.dolphy",
                                name = "Dolphy Hardware Lab",
                                description = "Dolphy companion",
                                kind = moe.shizuku.manager.feature.plugin.PluginKind.COMPANION_APK,
                                packageName = DOLPHY_COMPANION_PACKAGE
                            )
                            val lp = moe.shizuku.manager.feature.plugin.LabPlugin(def, installed = true)
                            val res = moe.shizuku.manager.feature.plugin.LabPluginManager.uninstallPlugin(context, lp)
                            companionStatus = DolphyPluginsRepository.companionStatus(context)
                            moe.shizuku.manager.feature.plugin.LabPluginManager.handleResultInUi(context, res) {}
                        }
                    }
                ) { Text("Uninstall") }
            },
            dismissButton = {
                TextButton(onClick = { confirmUninstallCompanion = false }) { Text("Cancel") }
            }
        )
    }

    if (showHistory) {
        moe.shizuku.manager.module.StoreInstallHistorySheet(onDismiss = { showHistory = false })
    }
}

@Composable
private fun DolphySettingsTab(
    context: Context,
    onOpenLabsStore: () -> Unit
) {
    var localPacks by remember { mutableStateOf(DolphyPluginsRepository.listInstalledPacks(context)) }
    val companionStatus = remember { DolphyPluginsRepository.companionStatus(context) }
    val totalKb = remember(localPacks) { localPacks.sumOf { it.length() } / 1024L }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Storage & Companion Options", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Companion App (${companionStatus.packageName}): ${if (companionStatus.installed) "Installed v${companionStatus.versionName}" else "Not installed"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Downloaded IR/plugin assets: ${localPacks.size} file(s) (~$totalKb KB)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = localPacks.isNotEmpty(),
                        onClick = {
                            val removed = DolphyPluginsRepository.clearAllDownloads(context)
                            localPacks = DolphyPluginsRepository.listInstalledPacks(context)
                            Toast.makeText(context, "Cleared $removed pack(s)", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("Clear Cached Packs")
                    }
                    FilledTonalButton(onClick = onOpenLabsStore) {
                        Text("Open Labs Store")
                    }
                }
            }
        }
    }
}
