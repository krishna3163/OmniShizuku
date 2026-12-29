package moe.shizuku.manager.labs.toolkit.ir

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillTabBar

/**
 * Clean-room Material 3 Expressive screen for IR Remote Lab & USB IR Bridge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IrToolkitScreen(
    onBack: () -> Unit,
    initialTab: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val engine = remember(context) { IrTransmitterEngine(context) }
    val state by engine.state.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var addressHex by rememberSaveable { mutableStateOf("00") }
    var commandHex by rememberSaveable { mutableStateOf("01") }
    var rc5Toggle by rememberSaveable { mutableStateOf(false) }
    var rawPatternInput by rememberSaveable { mutableStateOf("9000, 4500, 562, 562, 562") }
    var inspectedSignal by remember { mutableStateOf<IrSignal?>(null) }

    DisposableEffect(engine) {
        onDispose { engine.release() }
    }

    LaunchedEffect(selectedTab) {
        val transport = if (selectedTab == 0) {
            IrTransportType.BUILTIN_IR
        } else {
            IrTransportType.USB_OTG_ADAPTER
        }
        engine.selectTransport(transport)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "IR Remote Lab",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = state.statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = engine::refreshCapabilities) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh IR capabilities"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "tabs") {
                SlidingPillTabBar(
                    tabs = listOf("IR Remote Lab", "USB IR Bridge"),
                    selectedIndex = selectedTab,
                    onTabSelected = { selectedTab = it },
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
            }

            state.errorMessage?.let { error ->
                item(key = "error_banner") {
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                item(key = "hardware_status") {
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        containerColor = GlassPillDefaults.containerColor()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (state.hasBuiltinIr) {
                                    "Built-in IR emitter detected"
                                } else {
                                    "No built-in IR emitter"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (state.supportedFrequencyRanges.isNotEmpty()) {
                                    "Carrier ranges: ${state.supportedFrequencyRanges.joinToString()}"
                                } else {
                                    "Attach a supported USB-IR adapter or test on hardware with ConsumerIrManager."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item(key = "protocol_encoder") {
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        containerColor = GlassPillDefaults.containerColor()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "NEC / RC5 Encoder",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = addressHex,
                                    onValueChange = { addressHex = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    label = { Text("Addr (hex)") }
                                )
                                OutlinedTextField(
                                    value = commandHex,
                                    onValueChange = { commandHex = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    label = { Text("Cmd (hex)") }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { engine.transmitNecHex(addressHex, commandHex) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text("Send NEC")
                                }
                                Button(
                                    onClick = {
                                        engine.transmitRc5Hex(addressHex, commandHex, rc5Toggle)
                                        rc5Toggle = !rc5Toggle
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text("Send RC5")
                                }
                            }
                        }
                    }
                }

                item(key = "raw_pattern") {
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        containerColor = GlassPillDefaults.containerColor()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Raw Pulse Pattern (38 kHz)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedTextField(
                                value = rawPatternInput,
                                onValueChange = { rawPatternInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                maxLines = 3,
                                label = { Text("Microsecond durations (comma-separated)") }
                            )
                            Button(
                                onClick = { engine.transmitRaw(rawPatternInput) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Transmit Raw")
                            }
                        }
                    }
                }

                items(items = IrSampleSignals.all, key = { it.id }) { signal ->
                    GlassPillSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { inspectedSignal = signal },
                        shape = RoundedCornerShape(22.dp),
                        containerColor = GlassPillDefaults.containerColor()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SettingsRemote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = signal.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${signal.protocol.label} · ${signal.carrierHz / 1000} kHz · ${signal.patternUs.size} pulses",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { engine.transmit(signal) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Send,
                                    contentDescription = "Transmit ${signal.name}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "usb_bridge_notice") {
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        containerColor = GlassPillDefaults.containerColor()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "USB OTG Adapter Discovery",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Read-only enumeration of attached USB devices. No binary firmware packs or auto-claimed interfaces are bundled.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = engine::refreshCapabilities,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text("Refresh USB Devices")
                            }
                        }
                    }
                }

                if (state.usbDevices.isEmpty()) {
                    item(key = "usb_empty") {
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = GlassPillDefaults.containerColor()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "No USB devices detected",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Connect an OTG IR adapter and tap Refresh.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(items = state.usbDevices, key = { it.deviceName }) { device ->
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = GlassPillDefaults.containerColor()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Usb,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = device.productLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "VID:PID ${device.formattedId} · ${device.deviceName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = if (device.hasPermission) "Permitted" else "No perm",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    inspectedSignal?.let { signal ->
        IrSignalDetailSheet(
            signal = signal,
            onTransmit = {
                engine.transmit(signal)
                inspectedSignal = null
            },
            onDismiss = { inspectedSignal = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IrSignalDetailSheet(
    signal: IrSignal,
    onTransmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = signal.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (signal.description.isNotBlank()) {
                Text(
                    text = signal.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestionChip(onClick = {}, label = { Text(signal.protocol.label) })
                SuggestionChip(onClick = {}, label = { Text("${signal.carrierHz / 1000} kHz") })
                SuggestionChip(onClick = {}, label = { Text("${signal.patternUs.size} pulses") })
            }
            GlassPillSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                containerColor = GlassPillDefaults.containerColor()
            ) {
                Text(
                    text = IrPatternCodec.formatPattern(signal.patternUs),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Button(
                onClick = onTransmit,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text("Transmit Frame")
            }
        }
    }
}
