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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import moe.shizuku.manager.ui.compose.SlidingPillFilterChipRow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.SlidingPillRow
import moe.shizuku.manager.ui.compose.bounceScale
import moe.shizuku.manager.ui.compose.slidingPillItem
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
    DASHBOARD("Home", Icons.Rounded.Home),
    TOOLS("Bluetooth", Icons.Rounded.Bluetooth),
    DATA("Features", Icons.Rounded.Extension),
    CATALOG("Plugins", Icons.Rounded.Storefront),
    AI_DEV("Settings", Icons.Rounded.Settings)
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column {
                            Text("Dolphy", fontWeight = FontWeight.Bold)
                            Text(
                                text = "Hardware, NFC & Plugin Suite",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "Lab",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackPress) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 84.dp)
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

            // Dolphy-enhanced style floating pill toolbar
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                shape = CircleShape,
                color = GlassPillDefaults.containerColor(0.86f),
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(
                    1.dp,
                    GlassPillDefaults.containerBorderBrush()
                )
            ) {
                CompositionLocalProvider(LocalRippleConfiguration provides null) {
                    SlidingPillRow(
                        selectedIndex = DolphyHostTab.entries.indexOf(activeTab).coerceAtLeast(0),
                        modifier = Modifier
                            .background(GlassPillDefaults.glassSheenBrush())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        pillColor = GlassPillDefaults.activePillColor(useSecondary = false, alpha = 0.85f),
                        pillBorderColor = GlassPillDefaults.activePillBorderColor(useSecondary = false, alpha = 0.40f),
                        showIndicatorDot = false,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) { pillState ->
                        DolphyHostTab.entries.forEachIndexed { index, tab ->
                            val selected = activeTab == tab
                            val interactionSource = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .slidingPillItem(pillState, index)
                                    .clip(CircleShape)
                                    .bounceScale(interactionSource)
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = null
                                    ) { activeTab = tab }
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = if (selected) 14.dp else 11.dp,
                                        vertical = 10.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.title,
                                        modifier = Modifier.size(20.dp),
                                        tint = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    AnimatedVisibility(
                                        visible = selected,
                                        enter = fadeIn() + expandHorizontally(),
                                        exit = fadeOut() + shrinkHorizontally()
                                    ) {
                                        Text(
                                            text = tab.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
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
        SlidingPillFilterChipRow(
            chips = sections.map { it.second },
            selectedIndex = sections.indexOfFirst { it.first == selectedSection }.coerceAtLeast(0),
            onChipSelected = { idx -> onSelectSection(sections[idx].first) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            scrollable = true
        )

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
        SlidingPillFilterChipRow(
            chips = listOf("Plugin Store", "Installed Plugins"),
            selectedIndex = if (showInstalled) 1 else 0,
            onChipSelected = { idx -> showInstalled = idx == 1 },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        DolphyPluginStoreAndInstalledSection(showInstalledOnly = showInstalled)
    }
}
