// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.nfc

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import moe.shizuku.manager.security.SensitiveClipboard
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillTabBar

/**
 * Clean-room Material 3 Expressive screen for read-only NFC tag inspection.
 * Matches OmniShizuku Labs conventions (`GlassPillSurface`, `SlidingPillTabBar`,
 * scrollable `ModalBottomSheet`, and `SensitiveClipboard`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NfcToolkitScreen(
    onBack: () -> Unit,
    initialTab: Int = 0,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val engine = remember(context) { NfcReaderEngine(context) }

    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var inspectedTag by remember { mutableStateOf<NfcTagSnapshot?>(null) }
    var uiState by remember {
        mutableStateOf(NfcReaderUiState(adapterState = engine.currentAdapterState()))
    }

    val recordScan: (NfcTagSnapshot) -> Unit = { snapshot ->
        val updatedHistory = (listOf(snapshot) + uiState.history)
            .take(NfcReaderEngine.MAX_HISTORY_ENTRIES)
        uiState = uiState.copy(
            activeTag = snapshot,
            history = updatedHistory,
            statusMessage = "Tag read: ${snapshot.uidHex}",
        )
    }

    val startScanning: () -> Unit = {
        val hostActivity = activity
        if (hostActivity == null) {
            uiState = uiState.copy(statusMessage = "Host activity unavailable for NFC reader mode.")
        } else {
            val nextState = engine.start(
                activity = hostActivity,
                playPlatformSound = uiState.playPlatformSound,
                onTagRead = recordScan,
                onError = { message -> uiState = uiState.copy(statusMessage = message) },
            )
            uiState = uiState.copy(
                adapterState = nextState,
                statusMessage = when (nextState) {
                    NfcAdapterState.SCANNING -> "Ready — hold a tag near the back of your device."
                    NfcAdapterState.DISABLED -> "Turn on NFC in system settings to scan tags."
                    NfcAdapterState.UNSUPPORTED -> "This device does not include an NFC radio."
                    NfcAdapterState.READY -> uiState.statusMessage
                },
            )
        }
    }

    val stopScanning: () -> Unit = {
        engine.stop()
        uiState = uiState.copy(
            adapterState = engine.currentAdapterState(),
            statusMessage = "Reader mode stopped.",
        )
    }

    DisposableEffect(lifecycleOwner, context, engine) {
        val nfcReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == NfcAdapter.ACTION_ADAPTER_STATE_CHANGED) {
                    val hardwareState = engine.currentAdapterState()
                    if (hardwareState != NfcAdapterState.READY) {
                        engine.stop()
                    }
                    if (uiState.adapterState != NfcAdapterState.SCANNING || hardwareState != NfcAdapterState.READY) {
                        uiState = uiState.copy(adapterState = hardwareState)
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            nfcReceiver,
            IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val hardwareState = engine.currentAdapterState()
                    if (uiState.adapterState != NfcAdapterState.SCANNING) {
                        uiState = uiState.copy(adapterState = hardwareState)
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (uiState.adapterState == NfcAdapterState.SCANNING) {
                        engine.stop()
                        uiState = uiState.copy(
                            adapterState = engine.currentAdapterState(),
                            statusMessage = "Reader mode paused in background.",
                        )
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            runCatching { context.unregisterReceiver(nfcReceiver) }
            lifecycleOwner.lifecycle.removeObserver(observer)
            engine.stop()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("NFC Tag Reader") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    if (selectedTab == 1 && uiState.history.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                uiState = uiState.copy(history = emptyList())
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Clear history",
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                NfcStatusHeader(
                    state = uiState.adapterState,
                    statusMessage = uiState.statusMessage,
                    playPlatformSound = uiState.playPlatformSound,
                    onToggleSound = { enabled ->
                        uiState = uiState.copy(playPlatformSound = enabled)
                        if (uiState.adapterState == NfcAdapterState.SCANNING) {
                            startScanning()
                        }
                    },
                    onStart = startScanning,
                    onStop = stopScanning,
                    onOpenNfcSettings = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_NFC_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }.onFailure {
                            Toast.makeText(context, "Could not open NFC settings", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }

            item {
                SlidingPillTabBar(
                    tabs = listOf("Reader", "History (${uiState.history.size})"),
                    selectedIndex = selectedTab,
                    onTabSelected = { selectedTab = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            when (selectedTab) {
                0 -> readerTabItems(
                    activeTag = uiState.activeTag,
                    onInspect = { inspectedTag = it },
                    onCopyText = { label, text -> copySensitive(context, label, text) },
                )
                else -> historyTabItems(
                    history = uiState.history,
                    onInspect = { inspectedTag = it },
                )
            }
        }
    }

    val tagForSheet = inspectedTag
    if (tagForSheet != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { inspectedTag = null },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Tag Details",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                TagSummaryCard(
                    tag = tagForSheet,
                    onCopyText = { label, text -> copySensitive(context, label, text) },
                )
                if (tagForSheet.records.isNotEmpty()) {
                    Text(
                        text = "NDEF Records (${tagForSheet.records.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    tagForSheet.records.forEach { record ->
                        NdefRecordCard(
                            record = record,
                            onCopyText = { label, text -> copySensitive(context, label, text) },
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        copySensitive(
                            context,
                            "NFC tag summary",
                            NfcTagCodec.buildSummaryLine(tagForSheet),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Copy Summary")
                }
            }
        }
    }
}

@Composable
private fun NfcStatusHeader(
    state: NfcAdapterState,
    statusMessage: String?,
    playPlatformSound: Boolean,
    onToggleSound: (Boolean) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenNfcSettings: () -> Unit,
) {
    val badgeTitle = when (state) {
        NfcAdapterState.UNSUPPORTED -> "NFC Hardware Unavailable"
        NfcAdapterState.DISABLED -> "NFC Is Turned Off"
        NfcAdapterState.READY -> "Ready for Read-Only Scan"
        NfcAdapterState.SCANNING -> "Scanning for NFC Tags"
    }
    val subtitle = statusMessage ?: when (state) {
        NfcAdapterState.UNSUPPORTED -> "This device does not expose an NFC adapter."
        NfcAdapterState.DISABLED -> "Enable NFC in system settings to inspect tags."
        NfcAdapterState.READY -> "Start reader mode to inspect UID, tech list, and NDEF records."
        NfcAdapterState.SCANNING -> "Hold a tag flat against the device's NFC antenna."
    }

    GlassPillSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        containerColor = if (state == NfcAdapterState.SCANNING) {
            GlassPillDefaults.activePillColor(alpha = 0.30f)
        } else {
            GlassPillDefaults.containerColor()
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Nfc,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = badgeTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                AssistChip(
                    onClick = {},
                    enabled = false,
                    label = { Text("Read-only") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Scan sound",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = playPlatformSound,
                        onCheckedChange = onToggleSound,
                    )
                }
            }

            when (state) {
                NfcAdapterState.READY -> Button(
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Start Reader Mode")
                }
                NfcAdapterState.SCANNING -> FilledTonalButton(
                    onClick = onStop,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Stop Reader Mode")
                }
                NfcAdapterState.DISABLED -> OutlinedButton(
                    onClick = onOpenNfcSettings,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open NFC Settings")
                }
                NfcAdapterState.UNSUPPORTED -> Unit
            }
        }
    }
}

private fun LazyListScope.readerTabItems(
    activeTag: NfcTagSnapshot?,
    onInspect: (NfcTagSnapshot) -> Unit,
    onCopyText: (String, String) -> Unit,
) {
    if (activeTag == null) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Nfc,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = "No tag inspected yet",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Start reader mode and tap a passive NFC tag to view its UID, supported technologies, and NDEF records.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }

    item {
        TagSummaryCard(
            tag = activeTag,
            onCopyText = onCopyText,
            onClick = { onInspect(activeTag) },
        )
    }
    if (activeTag.records.isNotEmpty()) {
        item {
            Text(
                text = "NDEF Records (${activeTag.records.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        items(activeTag.records) { record ->
            NdefRecordCard(record = record, onCopyText = onCopyText)
        }
    } else if (activeTag.diagnosticNote != null) {
        item {
            Text(
                text = activeTag.diagnosticNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun LazyListScope.historyTabItems(
    history: List<NfcTagSnapshot>,
    onInspect: (NfcTagSnapshot) -> Unit,
) {
    if (history.isEmpty()) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Text(
                    text = "Scanned tags from this session appear here (up to ${NfcReaderEngine.MAX_HISTORY_ENTRIES}). History stays in memory only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        }
        return
    }

    items(history, key = { "${it.uidHex}-${it.detectedAtMs}" }) { tag ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onInspect(tag) },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = tag.uidHex,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = formatTimestamp(tag.detectedAtMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = tag.technologies.joinToString(" • ").ifEmpty { "Unknown tech" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
}

@Composable
private fun TagSummaryCard(
    tag: NfcTagSnapshot,
    onCopyText: (String, String) -> Unit,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "UID",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = tag.uidHex,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                IconButton(onClick = { onCopyText("NFC UID", tag.uidHex) }) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy UID",
                    )
                }
            }

            if (tag.technologies.isNotEmpty()) {
                Text(
                    text = "Technologies: ${tag.technologies.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (tag.ndefType != null || tag.ndefMaxSizeBytes != null) {
                val parts = buildList {
                    tag.ndefType?.let { add("Type: $it") }
                    tag.ndefMaxSizeBytes?.let { add("Max size: $it B") }
                    tag.isNdefWritable?.let { add(if (it) "Writable" else "Read-only") }
                }
                Text(
                    text = parts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Scanned at ${formatTimestamp(tag.detectedAtMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NdefRecordCard(
    record: NfcNdefRecordInfo,
    onCopyText: (String, String) -> Unit,
) {
    val copyValue = when (record) {
        is NfcNdefRecordInfo.WellKnownText -> record.text
        is NfcNdefRecordInfo.WellKnownUri -> record.uri
        is NfcNdefRecordInfo.Mime -> record.preview
        is NfcNdefRecordInfo.External -> record.previewHex
        is NfcNdefRecordInfo.Raw -> record.payloadHex
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${record.tnfLabel} • ${record.byteSize} B",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
                val isPreview = copyValue.endsWith("…")
                IconButton(
                    onClick = {
                        onCopyText(
                            if (isPreview) "NFC NDEF payload preview" else "NFC NDEF payload",
                            copyValue,
                        )
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = if (isPreview) "Copy record preview" else "Copy record payload",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            when (record) {
                is NfcNdefRecordInfo.WellKnownText -> {
                    if (record.languageCode.isNotEmpty()) {
                        Text(
                            text = "Language: ${record.languageCode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(text = record.text, style = MaterialTheme.typography.bodyMedium)
                }
                is NfcNdefRecordInfo.WellKnownUri -> Text(
                    text = record.uri,
                    style = MaterialTheme.typography.bodyMedium,
                )
                is NfcNdefRecordInfo.Mime -> {
                    Text(
                        text = record.mimeType,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(text = record.preview, style = MaterialTheme.typography.bodyMedium)
                }
                is NfcNdefRecordInfo.External -> {
                    Text(
                        text = record.typeName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = record.previewHex,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                is NfcNdefRecordInfo.Raw -> {
                    Text(
                        text = "Type: ${record.typeHex}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = record.payloadHex,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
    }
}

private fun copySensitive(context: Context, label: String, text: String) {
    val ok = SensitiveClipboard.put(context, label, text)
    val message = if (ok) "Copied to sensitive clipboard" else "Copy failed"
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

private fun formatTimestamp(epochMs: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMs))

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
