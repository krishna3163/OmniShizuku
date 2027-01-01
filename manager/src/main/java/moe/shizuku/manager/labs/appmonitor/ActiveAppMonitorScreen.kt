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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxPermissionBanner
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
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
    // 0 = All, 1 = Running, 2 = Foreground, 3 = Background, 4 = System, 5 = User
    var filterIdx by remember { mutableIntStateOf(1) }
    var sortIdx by remember { mutableIntStateOf(0) }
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
        ModalBottomSheet(
            onDismissRequest = { selectedApp = null },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            contentColor = ToolboxPalette.TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HexSocketBadge(
                        icon = Icons.Outlined.Android,
                        size = 48.dp,
                        containerColor = if (app.isRunning) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                        contentColor = ToolboxPalette.TextPrimary
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            app.appName,
                            color = ToolboxPalette.TextPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            app.packageName,
                            color = ToolboxPalette.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = ToolboxPalette.CardSurface
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Process & Application",
                            color = ToolboxPalette.TextPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        InfoLine("Version", "${app.versionName} (${app.versionCode})")
                        InfoLine("State", app.importanceLabel)
                        InfoLine("PID(s)", if (app.pids.isEmpty()) "Not accessible" else app.pids.joinToString())
                        InfoLine("UID", "${app.uid}")
                        InfoLine("Install source", app.installSource ?: "Not accessible")
                        InfoLine("Source", app.dataSource, valueColor = ToolboxPalette.BannerText)
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = ToolboxPalette.CardSurface
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Memory Information",
                            color = ToolboxPalette.TextPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        InfoLine("RSS", formatKb(app.rssKb))
                        InfoLine("PSS", formatKb(app.pssKb))
                        InfoLine("Private Dirty", formatKb(app.privateDirtyKb))
                        InfoLine("Shared Dirty", formatKb(app.sharedDirtyKb))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = { ActiveAppMonitorEngine.openApp(context, app.packageName) },
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = ToolboxPalette.ActivePillBg,
                            contentColor = ToolboxPalette.ActivePillText
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open")
                    }
                    OutlinedButton(
                        onClick = { ActiveAppMonitorEngine.openAppInfo(context, app.packageName) },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, ToolboxPalette.Divider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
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
                        border = BorderStroke(1.dp, ToolboxPalette.Divider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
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
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToolboxPalette.SwitchOrange,
                            contentColor = ToolboxPalette.TextPrimary,
                            disabledContainerColor = ToolboxPalette.SocketHoleDark,
                            disabledContentColor = ToolboxPalette.TextMuted
                        ),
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

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Running apps",
                        color = ToolboxPalette.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextSecondary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { refresh() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(ToolboxPalette.BgCanvas)
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomPadding + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "running-hero") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = ToolboxPalette.CardSurface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HexSocketBadge(
                            icon = Icons.Outlined.Memory,
                            size = 64.dp,
                            containerColor = if (shizukuReady) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                            contentColor = ToolboxPalette.TextPrimary
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Live process monitor",
                                color = ToolboxPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "${entries.count { it.isRunning }} running · ${filtered.size} shown",
                                color = ToolboxPalette.TextSecondary,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ToolboxPalette.CardSurfaceElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        "Auto-refresh",
                                        color = ToolboxPalette.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        "Updates every 5 seconds",
                                        color = ToolboxPalette.TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = autoRefresh,
                                    onCheckedChange = { autoRefresh = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ToolboxPalette.TextPrimary,
                                        checkedTrackColor = ToolboxPalette.SwitchOrange,
                                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                                        uncheckedTrackColor = ToolboxPalette.SwitchOff
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (!shizukuReady) {
                item(key = "running-shizuku-banner") {
                    ToolboxPermissionBanner(
                        text = "Start Shizuku for full process visibility, RSS/PSS memory, and Force Stop.",
                        onClick = { refresh() }
                    )
                }
            }

            item(key = "running-controls") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Primary segmented toggle matching newui.zip
                    val segMap = listOf(1, 2, 3, 0) // Running, FG, BG, All
                    val segLabels = listOf("Running", "FG", "BG", "All")
                    val segSelected = segMap.indexOf(filterIdx)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = ToolboxPalette.CardSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ToolboxSegmentedRow(
                            options = segLabels,
                            selectedIndex = if (segSelected >= 0) segSelected else -1,
                            onSelect = { idx -> filterIdx = segMap[idx] },
                            modifier = Modifier.padding(4.dp)
                        )
                    }

                    // Search field
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                        color = ToolboxPalette.CardSurface
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Search apps or package names", color = ToolboxPalette.TextMuted) },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = ToolboxPalette.TextSecondary) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = ToolboxPalette.TextSecondary)
                                    }
                                }
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = ToolboxPalette.TextPrimary,
                                unfocusedTextColor = ToolboxPalette.TextPrimary,
                                cursorColor = ToolboxPalette.ActivePillBg
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Type & Sort pill row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterPill(label = "System", selected = filterIdx == 4, onClick = { filterIdx = 4 })
                        FilterPill(label = "User", selected = filterIdx == 5, onClick = { filterIdx = 5 })
                        Spacer(Modifier.width(4.dp))
                        val sorts = listOf("Mem", "RSS", "PSS", "Name", "PID")
                        sorts.forEachIndexed { idx, label ->
                            FilterPill(
                                label = "Sort: $label",
                                selected = sortIdx == idx,
                                onClick = { sortIdx = idx }
                            )
                        }
                    }
                }
            }

            if (loading) {
                item(key = "running-loading") {
                    LinearProgressIndicator(
                        color = ToolboxPalette.SwitchOrange,
                        trackColor = ToolboxPalette.CardSurfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                    )
                }
            }

            itemsIndexed(filtered, key = { index, app -> "${app.packageName}#$index" }) { _, app ->
                val interaction = remember { MutableInteractionSource() }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .bounceScale(interaction, pressedScale = 0.985f)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(interactionSource = interaction, indication = null) { selectedApp = app },
                    shape = RoundedCornerShape(20.dp),
                    color = if (app.isForeground) ToolboxPalette.CardSurfaceElevated else ToolboxPalette.CardSurface,
                    border = if (app.isForeground) BorderStroke(1.dp, ToolboxPalette.ActivePillBg.copy(alpha = 0.45f)) else null
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HexSocketBadge(
                            icon = Icons.Outlined.Android,
                            size = 40.dp,
                            containerColor = if (app.isRunning) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                            contentColor = ToolboxPalette.TextPrimary
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                app.appName,
                                color = ToolboxPalette.TextPrimary,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                app.packageName,
                                color = ToolboxPalette.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "RSS: ${formatKb(app.rssKb)} · PSS: ${formatKb(app.pssKb)}" +
                                    if (app.pids.isNotEmpty()) " · PID ${app.pids.first()}" else "",
                                color = ToolboxPalette.TextMuted,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = when {
                                app.isForeground -> ToolboxPalette.ActivePillBg
                                app.isRunning -> ToolboxPalette.BannerBg
                                else -> ToolboxPalette.SocketHoleDark
                            }
                        ) {
                            Text(
                                if (app.isForeground) "FG" else if (app.isRunning) "ON" else "OFF",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    app.isForeground -> ToolboxPalette.ActivePillText
                                    app.isRunning -> ToolboxPalette.BannerText
                                    else -> ToolboxPalette.TextMuted
                                },
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            item(key = "running-how") {
                Spacer(Modifier.height(4.dp))
                HowItWorksCard(
                    text = "With Shizuku active, OmniShizuku reads live running processes, PIDs, and RSS/PSS memory metrics using elevated shell/system APIs. Without Shizuku, Android restricts visibility to standard APIs and disables Force Stop."
                )
            }

            item(key = "running-tip") {
                ToolboxTipRow(
                    text = "Tap any app to inspect its full memory breakdown (Private/Shared Dirty), open App Info, copy its package name, or Force Stop it."
                )
            }
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (selected) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurface,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) ToolboxPalette.ActivePillText else ToolboxPalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun InfoLine(
    label: String,
    value: String,
    valueColor: Color = ToolboxPalette.TextPrimary
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(label, color = ToolboxPalette.TextSecondary, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            color = valueColor,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End
        )
    }
}
