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
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var installed by remember { mutableStateOf(DolphyPluginsRepository.listInstalledPacks(context)) }

    LaunchedEffect(Unit) {
        loading = true
        DolphyPluginsRepository.fetchRemotePluginCatalog()
            .onSuccess { catalog = it; errorMsg = null }
            .onFailure { errorMsg = it.message ?: "Unable to fetch Dolphy-app-Plugins catalog" }
        loading = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Dolphy-app-Plugins Store", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${installed.size} local pack(s) stored in app", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(
                    enabled = !loading,
                    onClick = {
                        scope.launch {
                            loading = true
                            DolphyPluginsRepository.fetchRemotePluginCatalog()
                                .onSuccess { catalog = it; errorMsg = null }
                                .onFailure { errorMsg = it.message }
                            loading = false
                        }
                    }
                ) {
                    Text("Refresh")
                }
            }
        }

        if (loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }

        errorMsg?.let { msg ->
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(
                        "Catalog fetch error: $msg",
                        modifier = Modifier.padding(14.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        itemsIndexed(catalog, key = { idx, item -> "${item.id}#$idx" }) { _, plugin ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(plugin.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            "v${plugin.version} • ${plugin.author}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            plugin.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (plugin.updatedAt.isNotBlank()) {
                            Text(
                                "Updated: ${plugin.updatedAt}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (plugin.downloadUrl.startsWith("https://")) {
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    val res = DolphyPluginsRepository.downloadFileToDir(
                                        plugin.downloadUrl,
                                        DolphyPluginsRepository.packsRoot(context),
                                        plugin.packagePath.substringAfterLast('/')
                                    )
                                    installed = DolphyPluginsRepository.listInstalledPacks(context)
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "Saved ${plugin.name}" else "Failed: ${res.exceptionOrNull()?.message}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        ) {
                            Text("Download")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DolphySettingsTab(
    context: Context,
    onOpenLabsStore: () -> Unit
) {
    var localPacks by remember { mutableStateOf(DolphyPluginsRepository.listInstalledPacks(context)) }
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
