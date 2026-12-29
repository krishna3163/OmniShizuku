// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.hid

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillTabBar

/**
 * Clean-room Material 3 Expressive HID / hardware key event inspector and benign allowlist bench.
 * Zero BadUSB/DuckyScript payloads, zero automated shell injection.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HidToolkitScreen(
    onBack: () -> Unit,
    initialTab: Int = 0,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }

    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var selectedCategoryName by rememberSaveable { mutableStateOf(HidKeyCategory.NAVIGATION.name) }
    var nextEventId by remember { mutableLongStateOf(1L) }
    var eventLog by remember { mutableStateOf<List<HidKeyEventLog>>(emptyList()) }
    var inspectedEvent by remember { mutableStateOf<HidKeyEventLog?>(null) }

    val activeCategory = remember(selectedCategoryName) {
        HidKeyCategory.entries.firstOrNull { it.name == selectedCategoryName } ?: HidKeyCategory.NAVIGATION
    }
    val categoryPresets = remember(activeCategory) {
        HidKeyPresets.all.filter { it.category == activeCategory }
    }

    fun appendEvent(
        action: String,
        keyName: String,
        keyCode: Int,
        scanCode: Int,
        sourceLabel: String,
    ) {
        val entry = HidKeyEventLog(
            id = nextEventId++,
            timestampMs = System.currentTimeMillis(),
            action = action,
            keyName = HidKeyValidator.sanitizeLabel(keyName).ifEmpty { "KEYCODE_$keyCode" },
            keyCode = keyCode,
            scanCode = scanCode,
            sourceLabel = sourceLabel,
            allowlisted = HidKeyValidator.isAllowlistedKeyCode(keyCode),
        )
        eventLog = (listOf(entry) + eventLog).take(HidKeyValidator.MAX_LOG_ENTRIES)
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { composeKeyEvent ->
                val native = composeKeyEvent.nativeKeyEvent
                val action = when (native.action) {
                    KeyEvent.ACTION_DOWN -> "DOWN"
                    KeyEvent.ACTION_UP -> "UP"
                    else -> "OTHER"
                }
                val name = KeyEvent.keyCodeToString(native.keyCode)
                appendEvent(
                    action = action,
                    keyName = name,
                    keyCode = native.keyCode,
                    scanCode = native.scanCode,
                    sourceLabel = "Hardware",
                )
                false
            },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "HID Input Studio",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${eventLog.size} event(s) captured this session",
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
                actions = {
                    if (eventLog.isNotEmpty()) {
                        IconButton(onClick = { eventLog = emptyList() }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Clear event log",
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                GlassPillSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    containerColor = GlassPillDefaults.containerColor(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Keyboard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Local Key Event Bench",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Press any hardware/BT keyboard key or tap an allowlisted test key below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        AssistChip(
                            onClick = {},
                            enabled = false,
                            label = { Text("Benign allowlist · No scripts bundled") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                }
            }

            item(key = "tabs") {
                SlidingPillTabBar(
                    tabs = listOf("Key Tester", "Event Log (${eventLog.size})"),
                    selectedIndex = selectedTab,
                    onTabSelected = { selectedTab = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (selectedTab == 0) {
                item(key = "category_chips") {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HidKeyCategory.entries.forEach { category ->
                            FilterChip(
                                selected = activeCategory == category,
                                onClick = { selectedCategoryName = category.name },
                                label = { Text(category.label) },
                            )
                        }
                    }
                }

                item(key = "preset_grid") {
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
                                text = "Allowlisted ${activeCategory.label} Keys",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                categoryPresets.forEach { preset ->
                                    AssistChip(
                                        onClick = {
                                            appendEvent(
                                                action = "TEST",
                                                keyName = preset.keyName,
                                                keyCode = preset.keyCode,
                                                scanCode = 0,
                                                sourceLabel = "Local Bench",
                                            )
                                            Toast.makeText(
                                                context,
                                                "Verified ${preset.keyName} (${preset.keyCode})",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        },
                                        label = { Text("${preset.label} (${preset.keyCode})") },
                                    )
                                }
                            }
                        }
                    }
                }

                eventLog.firstOrNull()?.let { latest ->
                    item(key = "latest_event") {
                        HidEventRow(
                            event = latest,
                            onClick = { inspectedEvent = latest },
                        )
                    }
                }
            } else {
                if (eventLog.isEmpty()) {
                    item(key = "empty_log") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Text(
                                text = "No key events recorded yet. Events stay in memory only (max ${HidKeyValidator.MAX_LOG_ENTRIES}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp),
                            )
                        }
                    }
                } else {
                    items(items = eventLog, key = { it.id }) { event ->
                        HidEventRow(
                            event = event,
                            onClick = { inspectedEvent = event },
                        )
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    val eventForSheet = inspectedEvent
    if (eventForSheet != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { inspectedEvent = null },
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
                    text = "Key Event Details",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = eventForSheet.keyName,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                )
                Text("Action: ${eventForSheet.action}", style = MaterialTheme.typography.bodySmall)
                Text("Key code: ${eventForSheet.keyCode}", style = MaterialTheme.typography.bodySmall)
                Text("Scan code: ${eventForSheet.scanCode}", style = MaterialTheme.typography.bodySmall)
                Text("Source: ${eventForSheet.sourceLabel}", style = MaterialTheme.typography.bodySmall)
                Text(
                    text = "Allowlisted: ${if (eventForSheet.allowlisted) "Yes" else "No"}",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText(
                                "HID Key Event",
                                HidKeyValidator.formatEventSummary(eventForSheet),
                            )
                        )
                        Toast.makeText(context, "Copied key event", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Copy Event")
                }
            }
        }
    }
}

@Composable
private fun HidEventRow(
    event: HidKeyEventLog,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${event.action} · ${event.keyName}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = formatTimestamp(event.timestampMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Code ${event.keyCode} · Scan ${event.scanCode} · ${event.sourceLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatTimestamp(epochMs: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMs))
