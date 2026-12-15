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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import moe.shizuku.manager.dolphy.viewmodel.DolphySection
import moe.shizuku.manager.feature.dolphy.DolphyDashboardSection
import moe.shizuku.manager.feature.dolphy.DolphyDeveloperAndAiSection
import moe.shizuku.manager.feature.dolphy.DolphyNfcAndWordlistsSection
import moe.shizuku.manager.feature.dolphy.DolphyPluginStoreAndInstalledSection
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

private enum class DolphyHostTab(val title: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", Icons.Rounded.Dashboard),
    TOOLS("Tools", Icons.Rounded.Build),
    CATALOG("Plugins", Icons.Rounded.Storefront),
    DATA("NFC & Data", Icons.Rounded.Nfc),
    AI_DEV("AI & Dev", Icons.Rounded.AutoAwesome)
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
                DolphySection.IR, DolphySection.BLUETOOTH, DolphySection.NFC, DolphySection.NETWORK, DolphySection.QR -> DolphyHostTab.TOOLS
                DolphySection.PLUGINS -> DolphyHostTab.CATALOG
                DolphySection.SETTINGS -> DolphyHostTab.AI_DEV
                else -> DolphyHostTab.DASHBOARD
            }
        )
    }
    var selectedToolSection by remember(initialSection) {
        mutableStateOf(
            when (initialSection) {
                DolphySection.BLUETOOTH, DolphySection.NFC, DolphySection.NETWORK, DolphySection.QR, DolphySection.IR -> initialSection
                else -> DolphySection.BLUETOOTH
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Dolphy Lab", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Unified Hardware, NFC & Plugin Suite",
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
                DolphyHostTab.DASHBOARD -> DolphyDashboardSection(
                    onNavigateTab = { idx ->
                        activeTab = when (idx) {
                            1 -> DolphyHostTab.TOOLS
                            2, 3 -> DolphyHostTab.CATALOG
                            4 -> DolphyHostTab.DATA
                            5 -> DolphyHostTab.AI_DEV
                            else -> DolphyHostTab.DASHBOARD
                        }
                    }
                )
                DolphyHostTab.TOOLS -> DolphyToolsTab(
                    context = context,
                    selectedSection = selectedToolSection,
                    onSelectSection = { selectedToolSection = it }
                )
                DolphyHostTab.CATALOG -> DolphyUnifiedPluginsHost()
                DolphyHostTab.DATA -> DolphyNfcAndWordlistsSection()
                DolphyHostTab.AI_DEV -> DolphyDeveloperAndAiSection()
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
        DolphySection.IR to "IR Blaster",
        DolphySection.QR to "QR Code"
    )

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            sections.forEach { (sec, label) ->
                FilterChip(
                    selected = selectedSection == sec,
                    onClick = { onSelectSection(sec) },
                    label = { Text(label) }
                )
            }
        }

        when (selectedSection) {
            DolphySection.BLUETOOTH -> DolphyBlePanel(context)
            DolphySection.NFC -> DolphyNfcPanel(context)
            DolphySection.NETWORK -> DolphyNetworkPanel(context)
            DolphySection.IR -> DolphyIrTab(context)
            DolphySection.QR -> DolphyQrPanel()
            else -> DolphyBlePanel(context)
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
private fun DolphyUnifiedPluginsHost() {
    var showInstalled by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !showInstalled,
                onClick = { showInstalled = false },
                label = { Text("Plugin Store") }
            )
            FilterChip(
                selected = showInstalled,
                onClick = { showInstalled = true },
                label = { Text("Installed Plugins") }
            )
        }
        DolphyPluginStoreAndInstalledSection(showInstalledOnly = showInstalled)
    }
}
