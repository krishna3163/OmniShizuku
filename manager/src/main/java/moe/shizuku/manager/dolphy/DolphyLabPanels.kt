@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package moe.shizuku.manager.dolphy

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.dolphy.ble.*
import moe.shizuku.manager.dolphy.ir.IrBackend
import moe.shizuku.manager.dolphy.ir.UsbIrManager
import moe.shizuku.manager.feature.dolphy.DolphyOuiLookup
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

private data class BleScanEntry(
    val address: String,
    val name: String,
    val rssi: Int,
    val serviceCount: Int,
    val vendor: String?
)

private enum class BleSubTab(val label: String) {
    SCANNER("Scanner"),
    SPAM("BLE Spam"),
    LIGHTS("Smart Lights")
}

@SuppressLint("MissingPermission")
@Composable
internal fun DolphyBlePanel(context: Context) {
    val scope = rememberCoroutineScope()
    var subTab by remember { mutableStateOf(BleSubTab.SCANNER) }
    val bluetoothManager = remember { context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager }
    val adapter = bluetoothManager?.adapter

    val requiredPerms = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
    var hasBlePerms by remember {
        mutableStateOf(
            requiredPerms.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        hasBlePerms = res.values.all { it }
    }

    // Scanner state
    var scanning by remember { mutableStateOf(false) }
    val devices = remember { mutableStateMapOf<String, BleScanEntry>() }
    var jammerTarget by remember { mutableStateOf("") }

    // Spam state
    val packetsSent by dolphyBlePacketsSent.collectAsStateWithLifecycle()
    var activeSpamKey by remember { mutableStateOf<String?>(null) }
    val activeSpammers = remember { mutableStateListOf<Spammer>() }
    var selectedDelay by remember { mutableIntStateOf(Helper.delay) }
    var concurrentMode by remember { mutableStateOf(Helper.concurrentMode) }

    // Jammer state
    val jammerEngine = remember { BluetoothJammerEngine(context) }
    var jamming by remember { mutableStateOf(false) }
    var jammerLog by remember { mutableStateOf("Idle. Select a device from Scanner or enter MAC.") }

    // Smart Lights state
    val lightController = remember { ElkBledomController(context) }
    val lightConnected by lightController.connected.collectAsStateWithLifecycle()
    val lightStatus by lightController.status.collectAsStateWithLifecycle()
    var lightBrightness by remember { mutableFloatStateOf(80f) }

    val scanCallback = remember {
        object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val dev = result.device ?: return
                val addr = dev.address ?: return
                val name = runCatching { dev.name }.getOrNull().orEmpty().ifBlank { "Unnamed BLE Device" }
                val svcCount = result.scanRecord?.serviceUuids?.size ?: 0
                val vendor = DolphyOuiLookup.lookup(context, addr)
                devices[addr] = BleScanEntry(addr, name, result.rssi, svcCount, vendor)
            }
        }
    }

    fun stopAllSpammers() {
        activeSpammers.forEach { runCatching { it.stop() } }
        activeSpammers.clear()
        activeSpamKey = null
    }

    DisposableEffect(Unit) {
        onDispose {
            if (scanning) {
                runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
            }
            stopAllSpammers()
            if (jamming) {
                jammerEngine.stopJamming()
            }
            lightController.disconnect()
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            BleSubTab.entries.forEachIndexed { idx, tab ->
                SegmentedButton(
                    selected = subTab == tab,
                    onClick = { subTab = tab },
                    shape = SegmentedButtonDefaults.itemShape(idx, BleSubTab.entries.size)
                ) {
                    Text(tab.label, maxLines = 1, softWrap = false)
                }
            }
        }

        if (!hasBlePerms) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Bluetooth permissions required for Scan/Advertise.", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { permLauncher.launch(requiredPerms) }) {
                        Text("Grant")
                    }
                }
            }
        }

        when (subTab) {
            BleSubTab.SCANNER -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (adapter?.isEnabled == true) "${devices.size} device(s) discovered" else "Bluetooth is turned off",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Button(
                        enabled = adapter?.isEnabled == true,
                        onClick = {
                            if (!hasBlePerms) {
                                permLauncher.launch(requiredPerms)
                                return@Button
                            }
                            val scanner = adapter?.bluetoothLeScanner
                            if (scanner == null) {
                                Toast.makeText(context, "BLE Scanner unavailable", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (scanning) {
                                runCatching { scanner.stopScan(scanCallback) }
                                scanning = false
                            } else {
                                devices.clear()
                                runCatching { scanner.startScan(scanCallback) }
                                    .onSuccess { scanning = true }
                                    .onFailure { Toast.makeText(context, it.message ?: "Scan failed", Toast.LENGTH_SHORT).show() }
                            }
                        }
                    ) {
                        Text(if (scanning) "Stop Scan" else "Start BLE Scan")
                    }
                }

                val sorted = devices.values.sortedByDescending { it.rssi }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sorted, key = { it.address }) { entry ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        buildString {
                                            append(entry.address)
                                            if (!entry.vendor.isNullOrBlank()) append(" • ${entry.vendor}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${entry.rssi} dBm", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                                    TextButton(
                                        onClick = {
                                            jammerTarget = entry.address
                                            subTab = BleSubTab.SPAM
                                        }
                                    ) {
                                        Text("Target")
                                    }
                                    if (entry.name.contains("ELK", true) || entry.name.contains("BLEDOM", true) || entry.name.contains("MELK", true)) {
                                        FilledTonalButton(
                                            onClick = {
                                                val dev = adapter?.getRemoteDevice(entry.address)
                                                if (dev != null) {
                                                    lightController.connect(dev)
                                                    subTab = BleSubTab.LIGHTS
                                                }
                                            }
                                        ) {
                                            Text("RGB")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            BleSubTab.SPAM -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("BLE Advertisement Engine", fontWeight = FontWeight.Bold)
                                        Text(
                                            "Packets sent: $packetsSent • Interval: ${selectedDelay}ms",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(onClick = { resetBlePacketCounter() }) { Text("Reset") }
                                        if (activeSpamKey != null) {
                                            Button(
                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                                onClick = { stopAllSpammers() }
                                            ) {
                                                Text("Stop")
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(10, 20, 50, 100, 200, 500, 1000).forEach { ms ->
                                        FilterChip(
                                            selected = selectedDelay == ms,
                                            onClick = {
                                                selectedDelay = ms
                                                Helper.delay = ms
                                            },
                                            label = { Text("${ms}ms") }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Concurrent / Extended Mode", style = MaterialTheme.typography.bodySmall)
                                    Switch(
                                        checked = concurrentMode,
                                        onCheckedChange = {
                                            concurrentMode = it
                                            Helper.concurrentMode = it
                                        }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        val spammers = remember {
                            listOf<Pair<String, () -> Spammer>>(
                                "Apple Continuity (AirPods/Beats)" to { ContinuitySpam(ContinuityType.DEVICE) },
                                "Apple Action Modals (Setup)" to { ContinuitySpam(ContinuityType.ACTION) },
                                "Apple iOS Crash Burst" to { ContinuitySpam(ContinuityType.DEVICE, crashMode = true) },
                                "Google Fast Pair" to { FastPairSpam() },
                                "Samsung EasySetup (Buds)" to { EasySetupSpam(EasySetupDevice.Type.BUDS) },
                                "Samsung EasySetup (Watch)" to { EasySetupSpam(EasySetupDevice.Type.WATCH) },
                                "Windows Swift Pair" to { SwiftPairSpam() },
                                "Vivo TWS Popups" to { VivoSpam(VivoDevice.Type.TWS) },
                                "Xiaomi Quick Connect" to { XiaomiQuickConnect() }
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            spammers.forEach { (label, factory) ->
                                val running = activeSpamKey == label || activeSpamKey == "ALL"
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(label, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                        FilledTonalButton(
                                            onClick = {
                                                if (!hasBlePerms) {
                                                    permLauncher.launch(requiredPerms)
                                                    return@FilledTonalButton
                                                }
                                                if (activeSpamKey == label) {
                                                    stopAllSpammers()
                                                } else {
                                                    stopAllSpammers()
                                                    val s = factory()
                                                    activeSpammers += s
                                                    activeSpamKey = label
                                                    s.start()
                                                }
                                            }
                                        ) {
                                            Text(if (running) "Stop" else "Start")
                                        }
                                    }
                                }
                            }

                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    if (!hasBlePerms) {
                                        permLauncher.launch(requiredPerms)
                                        return@Button
                                    }
                                    if (activeSpamKey == "ALL") {
                                        stopAllSpammers()
                                    } else {
                                        stopAllSpammers()
                                        val all = listOf(
                                            ContinuitySpam(ContinuityType.DEVICE),
                                            FastPairSpam(),
                                            EasySetupSpam(EasySetupDevice.Type.BUDS),
                                            SwiftPairSpam(),
                                            XiaomiQuickConnect()
                                        )
                                        activeSpammers.addAll(all)
                                        activeSpamKey = "ALL"
                                        all.forEach { it.start() }
                                    }
                                }
                            ) {
                                Text(if (activeSpamKey == "ALL") "Stop Spam All" else "Start Multi-Protocol Spam All")
                            }
                        }
                    }

                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Bluetooth L2CAP / RFCOMM Flood", fontWeight = FontWeight.Bold)
                                OutlinedTextField(
                                    value = jammerTarget,
                                    onValueChange = { jammerTarget = it },
                                    label = { Text("Target Bluetooth MAC (AA:BB:CC:DD:EE:FF)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    enabled = jammerTarget.isNotBlank(),
                                    onClick = {
                                        if (jamming) {
                                            jammerEngine.stopJamming()
                                            jamming = false
                                        } else {
                                            jamming = true
                                            jammerLog = "Starting flood against $jammerTarget..."
                                            jammerEngine.startJamming(jammerTarget.trim()) { msg ->
                                                scope.launch { jammerLog = msg }
                                            }
                                        }
                                    }
                                ) {
                                    Text(if (jamming) "Stop Flood" else "Start Flood")
                                }
                                Text(jammerLog, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }

            BleSubTab.LIGHTS -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("ELK-BLEDOM Smart RGB Controller", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            if (lightConnected) lightStatus.ifBlank { "Connected to LED Strip" }
                            else "Scan in Scanner tab and tap 'RGB' on an ELK-BLEDOM / MELK LED controller to connect.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = lightConnected, onClick = { lightController.setPower(true) }) { Text("Power ON") }
                            OutlinedButton(enabled = lightConnected, onClick = { lightController.setPower(false) }) { Text("Power OFF") }
                            if (lightConnected) {
                                TextButton(onClick = { lightController.disconnect() }) { Text("Disconnect") }
                            }
                        }
                        Text("Brightness: ${lightBrightness.toInt()}%", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = lightBrightness,
                            onValueChange = {
                                lightBrightness = it
                                if (lightConnected) lightController.setBrightness(it.toInt())
                            },
                            valueRange = 1f..100f
                        )
                        val swatches = listOf(
                            "Red" to Triple(255, 0, 0),
                            "Green" to Triple(0, 255, 0),
                            "Blue" to Triple(0, 0, 255),
                            "Cyan" to Triple(0, 255, 255),
                            "Purple" to Triple(180, 0, 255),
                            "Warm" to Triple(255, 190, 110)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            swatches.forEach { (name, rgb) ->
                                val c = Color(rgb.first, rgb.second, rgb.third)
                                FilledTonalButton(
                                    enabled = lightConnected,
                                    onClick = { lightController.setRgb(rgb.first, rgb.second, rgb.third) }
                                ) {
                                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(c))
                                    Spacer(Modifier.width(6.dp))
                                    Text(name)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DolphyNfcPanel(context: Context) {
    val nfcAdapter = remember { NfcAdapter.getDefaultAdapter(context) }
    val hasHce = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION) }

    var payloadType by remember { mutableIntStateOf(0) } // 0=Text, 1=URI, 2=WiFi
    var primaryInput by remember { mutableStateOf("https://omnishizuku.dev") }
    var wifiPass by remember { mutableStateOf("") }
    var rawHexInput by remember { mutableStateOf("D1 01 0F 55 04 6F 6D 6E 69 73 68 69 7A 75 6B 75") }

    val ndefBytes = remember(payloadType, primaryInput, wifiPass) {
        when (payloadType) {
            0 -> {
                val lang = "en".toByteArray(Charsets.US_ASCII)
                val txt = primaryInput.toByteArray(Charsets.UTF_8)
                val payload = byteArrayOf(lang.size.toByte()) + lang + txt
                byteArrayOf(0xD1.toByte(), 0x01, payload.size.toByte(), 0x54) + payload
            }
            1 -> {
                val uri = primaryInput.toByteArray(Charsets.UTF_8)
                val payload = byteArrayOf(0x00) + uri
                byteArrayOf(0xD1.toByte(), 0x01, payload.size.toByte(), 0x55) + payload
            }
            else -> {
                val wifiStr = "WIFI:T:WPA;S:${primaryInput};P:${wifiPass};;".toByteArray(Charsets.UTF_8)
                val payload = byteArrayOf(0x02, 'e'.code.toByte(), 'n'.code.toByte()) + wifiStr
                byteArrayOf(0xD1.toByte(), 0x01, payload.size.toByte(), 0x54) + payload
            }
        }
    }
    val ndefHex = remember(ndefBytes) { ndefBytes.joinToString(" ") { "%02X".format(it) } }
    val decodedHexAscii = remember(rawHexInput) {
        val bytes = rawHexInput.trim().split(DOLPHY_HEX_SPLIT_REGEX).mapNotNull { it.removePrefix("0x").toIntOrNull(16)?.toByte() }.toByteArray()
        if (bytes.isEmpty()) "Invalid hex"
        else bytes.map { b -> val c = b.toInt() and 0xFF; if (c in 32..126) c.toChar() else '.' }.joinToString("")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("NFC / RFID & HCE Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            nfcAdapter == null -> "No NFC hardware found on this device."
                            !nfcAdapter.isEnabled -> "NFC hardware detected, currently disabled in system settings."
                            else -> "NFC active & ready • HCE Card Emulation: ${if (hasHce) "Supported" else "Unsupported"}"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (nfcAdapter != null) {
                        OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) } }) {
                            Text("Open System NFC Settings")
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("NDEF Payload Builder", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Text", "URL", "Wi-Fi").forEachIndexed { idx, lbl ->
                            FilterChip(selected = payloadType == idx, onClick = { payloadType = idx }, label = { Text(lbl) })
                        }
                    }
                    OutlinedTextField(
                        value = primaryInput,
                        onValueChange = { primaryInput = it },
                        label = { Text(if (payloadType == 2) "Wi-Fi SSID" else "Payload Content") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (payloadType == 2) {
                        OutlinedTextField(
                            value = wifiPass,
                            onValueChange = { wifiPass = it },
                            label = { Text("Wi-Fi Password") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text("NDEF Frame (${ndefBytes.size} bytes):", style = MaterialTheme.typography.labelSmall)
                    Text(ndefHex, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    FilledTonalButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("NDEF Hex", ndefHex))
                        Toast.makeText(context, "Copied NDEF Hex", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("Copy NDEF Hex")
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Raw Hex / NDEF Inspector", fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = rawHexInput,
                        onValueChange = { rawHexInput = it },
                        label = { Text("Hex Bytes (space separated)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("ASCII Decode: $decodedHexAscii", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
internal fun DolphyNetworkPanel(context: Context) {
    val scope = rememberCoroutineScope()
    val wifiIp = remember {
        runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val ip = wm?.connectionInfo?.ipAddress ?: 0
            if (ip == 0) null
            else "${ip and 0xff}.${ip shr 8 and 0xff}.${ip shr 16 and 0xff}.${ip shr 24 and 0xff}"
        }.getOrNull()
    }
    val subnetPrefix = remember(wifiIp) {
        wifiIp?.substringBeforeLast('.') ?: "192.168.1"
    }

    var targetHost by remember { mutableStateOf("$subnetPrefix.1") }
    var probeLog by remember { mutableStateOf("Tap 'Scan /24 LAN' to discover live hosts or probe common ports.") }
    var running by remember { mutableStateOf(false) }
    var scanningLan by remember { mutableStateOf(false) }
    var discoveredHosts by remember { mutableStateOf<List<String>>(emptyList()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("LAN Discovery & Port Scanner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Local IP: ${wifiIp ?: "Unavailable"} • Subnet: $subnetPrefix.0/24",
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !scanningLan,
                            onClick = {
                                scanningLan = true
                                discoveredHosts = emptyList()
                                scope.launch {
                                    val found = withContext(Dispatchers.IO) {
                                        coroutineScope {
                                            (1..254).map { host ->
                                                async {
                                                    val ip = "$subnetPrefix.$host"
                                                    val alive = runCatching {
                                                        InetAddress.getByName(ip).isReachable(180)
                                                    }.getOrDefault(false) || runCatching {
                                                        Socket().use { s -> s.connect(InetSocketAddress(ip, 80), 120); true }
                                                    }.getOrDefault(false)
                                                    if (alive) ip else null
                                                }
                                            }.awaitAll().filterNotNull()
                                        }
                                    }
                                    discoveredHosts = found
                                    scanningLan = false
                                }
                            }
                        ) {
                            Text(if (scanningLan) "Scanning /24..." else "Scan /24 LAN")
                        }
                        FilledTonalButton(
                            enabled = !running && targetHost.isNotBlank(),
                            onClick = {
                                running = true
                                probeLog = "Scanning $targetHost..."
                                scope.launch {
                                    val ports = listOf(21, 22, 23, 53, 80, 443, 554, 1883, 5555, 8000, 8080, 8443, 9100)
                                    val results = withContext(Dispatchers.IO) {
                                        ports.map { port ->
                                            val open = runCatching {
                                                Socket().use { s ->
                                                    s.connect(InetSocketAddress(targetHost.trim(), port), 350)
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
                            Text(if (running) "Probing..." else "Probe Ports")
                        }
                    }
                }
            }
        }

        if (discoveredHosts.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Live Hosts (${discoveredHosts.size}) — tap to target:", fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            discoveredHosts.forEach { ip ->
                                AssistChip(
                                    onClick = { targetHost = ip },
                                    label = { Text(ip, fontFamily = FontFamily.Monospace) }
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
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
}

@Composable
internal fun DolphyIrTab(context: Context) {
    LaunchedEffect(Unit) {
        UsbIrManager.init(context)
        UsbIrManager.scanDevices()
    }

    val hasBuiltInIr = remember { IrBackend.hasBuiltInIr(context) }
    val usbReady by UsbIrManager.isConnected.collectAsStateWithLifecycle()
    val usbName by UsbIrManager.connectedDeviceName.collectAsStateWithLifecycle()
    val usbStatus = if (usbReady) "Connected" else "None detected"
    val anyIrReady = hasBuiltInIr || usbReady

    val scope = rememberCoroutineScope()
    var installedFiles by remember { mutableStateOf(DolphyPluginsRepository.listInstalledPacks(context)) }
    val localPacks = remember(installedFiles) {
        listOf(DolphyPluginsRepository.builtInQuickIrPack()) +
            installedFiles.filter { it.extension.equals("ir", true) }
                .mapNotNull { DolphyPluginsRepository.parseFlipperIrFile(it) }
    }
    var downloading by remember { mutableStateOf(false) }

    val quickIrdbPacks = remember {
        listOf(
            "Samsung TV" to ("TVs/Samsung/Samsung_BN59.ir" to "Samsung_TV.ir"),
            "LG TV" to ("TVs/LG/LG_AKB72915207.ir" to "LG_TV.ir"),
            "Sony TV" to ("TVs/Sony/Sony_RM-ED054.ir" to "Sony_TV.ir"),
            "Xiaomi TV" to ("TVs/Xiaomi/Xiaomi_L32M5.ir" to "Xiaomi_TV.ir"),
            "Daikin AC" to ("ACs/Daikin/Daikin_ARC433A1.ir" to "Daikin_AC.ir")
        )
    }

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
                    Text("Infrared Transmitter (Built-in + USB-C OTG)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Built-in IR: ${if (hasBuiltInIr) "Ready" else "None"} • USB Dongle: ${usbName ?: usbStatus}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { UsbIrManager.scanDevices() }) {
                            Text("Scan USB-C IR")
                        }
                    }
                    Text("Download Flipper-IRDB Packs:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickIrdbPacks.forEach { (label, pair) ->
                            FilledTonalButton(
                                enabled = !downloading,
                                onClick = {
                                    downloading = true
                                    scope.launch {
                                        val res = DolphyPluginsRepository.downloadFileToDir(
                                            DolphyPluginsRepository.defaultIrPackUrl(pair.first),
                                            DolphyPluginsRepository.irdbRoot(context),
                                            pair.second
                                        )
                                        downloading = false
                                        installedFiles = DolphyPluginsRepository.listInstalledPacks(context)
                                        Toast.makeText(
                                            context,
                                            if (res.isSuccess) "Downloaded ${pair.second}" else "Failed: ${res.exceptionOrNull()?.message}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            ) {
                                Text(label, maxLines = 1, softWrap = false)
                            }
                        }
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
                    Text("${pack.name} (${pack.category}) • ${pack.buttons.size} buttons", fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pack.buttons.forEach { btn ->
                            FilledTonalButton(
                                enabled = anyIrReady,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                onClick = {
                                    val ok = IrBackend.transmit(context, btn)
                                    Toast.makeText(
                                        context,
                                        if (ok) "Sent ${btn.name}" else "IR transmit failed",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            ) {
                                Text(btn.name, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

private val DOLPHY_HEX_SPLIT_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("\\s+")
}
