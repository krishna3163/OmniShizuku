// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.appmonitor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillFilterChipRow
import moe.shizuku.manager.ui.compose.bounceScale

private fun formatKb(kb: Int?): String {
    if (kb == null || kb <= 0) return "Not accessible"
    return if (kb >= 1024) "${"%.1f".format(kb / 1024f)} MB" else "$kb KB"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveAppMonitorScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var entries by remember { mutableStateOf<List<MonitoredAppEntry>>(emptyList()) }
    var shizukuReady by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var autoRefresh by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filterIdx by remember { mutableIntStateOf(1) } // default: Running
    var sortIdx by remember { mutableIntStateOf(0) } // default: Memory
    var selectedApp by remember { mutableStateOf<MonitoredAppEntry?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            val (list, ready) = ActiveAppMonitorEngine.loadApps(context)
            entries = list
            shizukuReady = ready
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }
    LaunchedEffect(autoRefresh) {
        while (autoRefresh) {
            delay(5000L)
            val (list, ready) = ActiveAppMonitorEngine.loadApps(context)
            entries = list
            shizukuReady = ready
        }
    }

    val filtered = remember(entries, query, filterIdx, sortIdx) {
        val q = query.trim().lowercase()
        val matching = entries.filter { item ->
            val qOk = q.isEmpty() || item.appName.lowercase().contains(q) || item.packageName.lowercase().contains(q)
            val fOk = when (filterIdx) {
                1 -> item.isRunning
                2 -> item.isForeground
                3 -> item.isRunning && !item.isForeground
                4 -> item.isSystem
                5 -> !item.isSystem
                else -> true
            }
            qOk && fOk
        }
        when (sortIdx) {
            1 -> matching.sortedByDescending { it.rssKb ?: -1 }
            2 -> matching.sortedByDescending { it.pssKb ?: -1 }
            3 -> matching.sortedBy { it.appName.lowercase() }
            4 -> matching.sortedByDescending { it.pids.firstOrNull() ?: -1 }
            else -> matching.sortedByDescending { (it.rssKb ?: 0) + (it.pssKb ?: 0) }
        }
    }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copied $label", Toast.LENGTH_SHORT).show()
    }

    selectedApp?.let { app ->
        ModalBottomSheet(onDismissRequest = { selectedApp = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Android, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(app.appName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                GlassPillSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    containerColor = GlassPillDefaults.containerColor(alpha = 0.65f)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Process & Application", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text("Version: ${app.versionName} (${app.versionCode})", style = MaterialTheme.typography.bodySmall)
                        Text("State: ${app.importanceLabel}", style = MaterialTheme.typography.bodySmall)
                        Text("PID(s): ${if (app.pids.isEmpty()) "Not accessible" else app.pids.joinToString()}", style = MaterialTheme.typography.bodySmall)
                        Text("UID: ${app.uid}", style = MaterialTheme.typography.bodySmall)
                        Text("Install source: ${app.installSource ?: "Not accessible"}", style = MaterialTheme.typography.bodySmall)
                        Text("Source: ${app.dataSource}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                GlassPillSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    containerColor = GlassPillDefaults.containerColor(alpha = 0.65f)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Memory Information", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text("RSS: ${formatKb(app.rssKb)}", style = MaterialTheme.typography.bodySmall)
                        Text("PSS: ${formatKb(app.pssKb)}", style = MaterialTheme.typography.bodySmall)
                        Text("Private Dirty: ${formatKb(app.privateDirtyKb)}", style = MaterialTheme.typography.bodySmall)
                        Text("Shared Dirty: ${formatKb(app.sharedDirtyKb)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = { ActiveAppMonitorEngine.openApp(context, app.packageName) },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open")
                    }
                    OutlinedButton(
                        onClick = { ActiveAppMonitorEngine.openAppInfo(context, app.packageName) },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("App Info")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { copyText("package", app.packageName) },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy Pkg")
                    }
                    Button(
                        enabled = shizukuReady,
                        onClick = {
                            scope.launch {
                                val ok = ActiveAppMonitorEngine.forceStop(app.packageName)
                                Toast.makeText(
                                    context,
                                    if (ok) "Force-stopped ${app.appName}" else "Force-stop failed",
                                    Toast.LENGTH_SHORT
                                ).show()
                                selectedApp = null
                                refresh()
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Force Stop")
                    }
                }
            }
        }
    }

    LabToolScaffold(
        title = "Active App Monitor",
        subtitle = "Real-time process, PID, RSS/PSS memory & state inspector.",
        bottomPadding = bottomPadding,
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassPillSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                containerColor = GlassPillDefaults.containerColor(alpha = 0.72f),
                borderBrush = GlassPillDefaults.containerBorderBrush()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (shizukuReady) "Shizuku Live Process Read Active" else "Standard API Mode (Limited Visibility)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (shizukuReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "${entries.count { it.isRunning }} running · ${filtered.size} shown",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("Auto", style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.width(4.dp))
                    Switch(checked = autoRefresh, onCheckedChange = { autoRefresh = it })
                    IconButton(onClick = { refresh() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                }
            }

            GlassPillSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                containerColor = GlassPillDefaults.containerColor(alpha = 0.68f),
                borderBrush = GlassPillDefaults.containerBorderBrush()
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search apps or package names") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            SlidingPillFilterChipRow(
                chips = listOf("All", "Running", "Foreground", "Background", "System", "User"),
                selectedIndex = filterIdx,
                onChipSelected = { filterIdx = it },
                scrollable = true,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.fillMaxWidth()
            )

            SlidingPillFilterChipRow(
                chips = listOf("Sort: Mem", "Sort: RSS", "Sort: PSS", "Sort: Name", "Sort: PID"),
                selectedIndex = sortIdx,
                onChipSelected = { sortIdx = it },
                scrollable = true,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(CircleShape))
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = bottomPadding + 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    val interaction = remember { MutableInteractionSource() }
                    GlassPillSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .bounceScale(interaction, pressedScale = 0.985f)
                            .clickable(interactionSource = interaction, indication = null) { selectedApp = app },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = if (app.isForeground) {
                            GlassPillDefaults.activePillColor(useSecondary = false, alpha = 0.20f)
                        } else {
                            GlassPillDefaults.containerColor(alpha = 0.66f)
                        },
                        borderBrush = GlassPillDefaults.containerBorderBrush()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (app.isRunning) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.Android,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = if (app.isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(app.appName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "RSS: ${formatKb(app.rssKb)} · PSS: ${formatKb(app.pssKb)}" +
                                        if (app.pids.isNotEmpty()) " · PID ${app.pids.first()}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (app.isRunning) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    if (app.isForeground) "FG" else if (app.isRunning) "ON" else "OFF",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (app.isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
