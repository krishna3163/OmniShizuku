// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.ipp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillTabBar

/**
 * Clean-room Material 3 Expressive screen for RFC 8010/8011 IPP printer capability checks
 * and benign plain-text diagnostic test pages.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IppToolkitScreen(
    onBack: () -> Unit,
    initialTab: Int = 0,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val engine = remember { IppDiagnosticsEngine() }
    val state by engine.state.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var hostInput by rememberSaveable { mutableStateOf("192.168.1.100") }
    var portInput by rememberSaveable { mutableStateOf(IppCodec.DEFAULT_PORT.toString()) }
    var pathInput by rememberSaveable { mutableStateOf(IppCodec.DEFAULT_PATH) }
    var useTls by rememberSaveable { mutableStateOf(false) }
    var testPageText by rememberSaveable { mutableStateOf(IppCodec.buildCleanTestPage("192.168.1.100")) }
    var showMimeSheet by remember { mutableStateOf(false) }

    DisposableEffect(engine) {
        onDispose { engine.release() }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "IPP Printer Check",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = state.statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "endpoint_card") {
                GlassPillSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    containerColor = GlassPillDefaults.containerColor(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Printer Endpoint",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = hostInput,
                                onValueChange = { hostInput = it },
                                modifier = Modifier.weight(2f),
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                label = { Text("Host or IP") },
                            )
                            OutlinedTextField(
                                value = portInput,
                                onValueChange = { portInput = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                label = { Text("Port") },
                            )
                        }
                        OutlinedTextField(
                            value = pathInput,
                            onValueChange = { pathInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            label = { Text("IPP Resource Path") },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (useTls) "Use TLS (ipps://)" else "Plain HTTP (ipp://)",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Switch(
                                checked = useTls,
                                onCheckedChange = { useTls = it },
                            )
                        }
                    }
                }
            }

            item(key = "tabs") {
                SlidingPillTabBar(
                    tabs = listOf("Capabilities", "Test Page"),
                    selectedIndex = selectedTab,
                    onTabSelected = { selectedTab = it },
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                )
            }

            state.errorMessage?.let { error ->
                item(key = "error_banner") {
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                item(key = "query_button") {
                    Button(
                        onClick = {
                            engine.queryCapabilities(hostInput, portInput, pathInput, useTls)
                        },
                        enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Print,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(if (state.isBusy) "Querying..." else "Query Attributes")
                    }
                }

                state.capabilities?.let { caps ->
                    item(key = "caps_card") {
                        IppCapabilitiesCard(
                            caps = caps,
                            onShowFormats = { showMimeSheet = true },
                            onCopySummary = {
                                val summary = buildString {
                                    appendLine("URI: ${caps.printerUri}")
                                    appendLine("IPP: ${caps.ippVersion} (${caps.statusLabel})")
                                    caps.printerName?.let { appendLine("Name: $it") }
                                    caps.makeAndModel?.let { appendLine("Model: $it") }
                                    appendLine("State: ${caps.stateLabel}")
                                    caps.isAcceptingJobs?.let { appendLine("Accepting jobs: $it") }
                                    if (caps.supportedMimeTypes.isNotEmpty()) {
                                        appendLine("Formats: ${caps.supportedMimeTypes.joinToString()}")
                                    }
                                }
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("IPP Capabilities", summary))
                                Toast.makeText(context, "Copied printer summary", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            } else {
                item(key = "test_page_card") {
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        containerColor = GlassPillDefaults.containerColor(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Plain-Text Test Page",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            OutlinedTextField(
                                value = testPageText,
                                onValueChange = { testPageText = it },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 4,
                                maxLines = 8,
                                shape = RoundedCornerShape(16.dp),
                                label = { Text("Diagnostic text (max ${IppCodec.MAX_TEST_PAGE_BYTES} bytes)") },
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { testPageText = IppCodec.buildCleanTestPage(hostInput) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text("Reset")
                                }
                                Button(
                                    onClick = {
                                        engine.sendTestPage(hostInput, portInput, pathInput, useTls, testPageText)
                                    },
                                    enabled = !state.isBusy,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text("Send Test")
                                }
                            }
                            state.lastTestPageStatus?.let { result ->
                                Text(
                                    text = "Last submission: $result",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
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

    val capsForSheet = state.capabilities
    if (showMimeSheet && capsForSheet != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMimeSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Supported Formats & Reasons",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (capsForSheet.stateReasons.isNotEmpty()) {
                    Text(
                        text = "State Reasons",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    capsForSheet.stateReasons.forEach { reason ->
                        Text("• $reason", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (capsForSheet.supportedMimeTypes.isNotEmpty()) {
                    Text(
                        text = "Document Formats (${capsForSheet.supportedMimeTypes.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    capsForSheet.supportedMimeTypes.forEach { mime ->
                        Text("• $mime", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun IppCapabilitiesCard(
    caps: IppPrinterCapabilities,
    onShowFormats: () -> Unit,
    onCopySummary: () -> Unit,
) {
    GlassPillSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        containerColor = GlassPillDefaults.containerColor(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = caps.printerName ?: caps.makeAndModel ?: "IPP Printer",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "IPP ${caps.ippVersion} · ${caps.statusLabel} · ${caps.responseTimeMs} ms",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            caps.makeAndModel?.let {
                Text("Model: $it", style = MaterialTheme.typography.bodySmall)
            }
            Text("State: ${caps.stateLabel}", style = MaterialTheme.typography.bodySmall)
            caps.isAcceptingJobs?.let { accepting ->
                Text(
                    text = "Accepting jobs: ${if (accepting) "Yes" else "No"}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onShowFormats,
                    enabled = caps.supportedMimeTypes.isNotEmpty() || caps.stateReasons.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Details")
                }
                OutlinedButton(
                    onClick = onCopySummary,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Copy")
                }
            }
        }
    }
}
