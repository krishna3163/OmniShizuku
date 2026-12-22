/*
 * Adapted from Quick-Tile-Settings (https://github.com/RBN-Apps/Quick-Tile-Settings)
 * Licensed under GNU General Public License v3.0 (GPL-3.0).
 * Modified with OmniShizuku Material 3 Expressive Compose UI.
 */

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package moe.shizuku.manager.quicktiles

import android.graphics.drawable.Icon as AndroidIcon
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.labs.quicksettings.QuickSettingsCatalog
import moe.shizuku.manager.labs.quicksettings.QuickTileGroup
import moe.shizuku.manager.labs.quicksettings.QuickTilesCatalogSpec
import moe.shizuku.manager.labs.quicksettings.TileCategory
import moe.shizuku.manager.tile.CustomAppTileConfig
import moe.shizuku.manager.tile.CustomAppTileManager
import moe.shizuku.manager.tile.LaunchableAppInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickTileSettingsScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    // USB Debugging state
    var usbDebuggingEnabled by remember { mutableStateOf(QuickTileSettingsManager.isUsbDebuggingEnabled(context)) }
    var devOptionsEnabled by remember { mutableStateOf(QuickTileSettingsManager.isDevOptionsEnabled(context)) }
    var usbAutoRevert by remember { mutableStateOf(QuickTileSettingsManager.isUsbAutoRevert(context)) }
    var usbDelayText by remember { mutableStateOf(QuickTileSettingsManager.getUsbRevertDelay(context).toString()) }

    // DNS state
    var dnsMode by remember { mutableStateOf(QuickTileSettingsManager.getPrivateDnsMode(context)) }
    var dnsHost by remember { mutableStateOf(QuickTileSettingsManager.getPrivateDnsSpecifier(context)) }
    var dnsAutoRevert by remember { mutableStateOf(QuickTileSettingsManager.isDnsAutoRevert(context)) }
    var dnsDelayText by remember { mutableStateOf(QuickTileSettingsManager.getDnsRevertDelay(context).toString()) }

    // DNS Cycle toggles
    var cycleOff by remember { mutableStateOf(QuickTileSettingsManager.isCycleDnsOff(context)) }
    var cycleAuto by remember { mutableStateOf(QuickTileSettingsManager.isCycleDnsAuto(context)) }
    var cycleCloudflare by remember { mutableStateOf(QuickTileSettingsManager.isCycleDnsCloudflare(context)) }
    var cycleAdguard by remember { mutableStateOf(QuickTileSettingsManager.isCycleDnsAdguard(context)) }
    var cycleQuad9 by remember { mutableStateOf(QuickTileSettingsManager.isCycleDnsQuad9(context)) }

    // System Settings search
    var settingsQuery by rememberSaveable { mutableStateOf("") }
    var catalogQuery by rememberSaveable { mutableStateOf("") }

    // Custom App Tiles state
    var customSlots by remember {
        mutableStateOf((1..CustomAppTileManager.SLOT_COUNT).map { CustomAppTileManager.getConfig(context, it) })
    }
    var pickerSlot by remember { mutableStateOf<Int?>(null) }
    var launchableApps by remember { mutableStateOf<List<LaunchableAppInfo>>(emptyList()) }
    var appSearchQuery by remember { mutableStateOf("") }

    fun refreshCustomSlots() {
        customSlots = (1..CustomAppTileManager.SLOT_COUNT).map { CustomAppTileManager.getConfig(context, it) }
    }

    fun refreshState() {
        usbDebuggingEnabled = QuickTileSettingsManager.isUsbDebuggingEnabled(context)
        devOptionsEnabled = QuickTileSettingsManager.isDevOptionsEnabled(context)
        dnsMode = QuickTileSettingsManager.getPrivateDnsMode(context)
        dnsHost = QuickTileSettingsManager.getPrivateDnsSpecifier(context)
        refreshCustomSlots()
    }

    LaunchedEffect(Unit) {
        refreshState()
    }

    LaunchedEffect(pickerSlot) {
        if (pickerSlot != null && launchableApps.isEmpty()) {
            launchableApps = withContext(Dispatchers.IO) {
                CustomAppTileManager.loadLaunchableApps(context)
            }
        }
    }

    pickerSlot?.let { slot ->
        val filteredApps = remember(launchableApps, appSearchQuery) {
            val q = appSearchQuery.trim().lowercase()
            if (q.isEmpty()) launchableApps
            else launchableApps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
        AlertDialog(
            onDismissRequest = {
                pickerSlot = null
                appSearchQuery = ""
            },
            title = { Text("Choose App for Custom App $slot") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        placeholder = { Text("Search apps...") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    ) {
                        itemsIndexed(filteredApps, key = { index, app -> "${app.packageName}#$index" }) { _, app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        CustomAppTileManager.setConfig(context, slot, app.packageName, app.label)
                                        refreshCustomSlots()
                                        pickerSlot = null
                                        appSearchQuery = ""
                                        Toast.makeText(
                                            context,
                                            "Assigned ${app.label} to Custom App $slot",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(app.label, fontWeight = FontWeight.Medium)
                                    Text(
                                        app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pickerSlot = null
                    appSearchQuery = ""
                }) {
                    Text("Close")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Quick Settings Tiles", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "Customize Quick Settings Tile behavior and Auto-Revert",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { refreshState() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                },
                windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)
            )
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
        ) {
            SecondaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 12.dp
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("USB Debugging") },
                    icon = { Icon(Icons.Outlined.Usb, contentDescription = null) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Private DNS") },
                    icon = { Icon(Icons.Outlined.Dns, contentDescription = null) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Labs Tiles") },
                    icon = { Icon(Icons.Outlined.Widgets, contentDescription = null) }
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text("System Settings") },
                    icon = { Icon(Icons.Outlined.Settings, contentDescription = null) }
                )
                Tab(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    text = { Text("Custom Apps") },
                    icon = { Icon(Icons.Outlined.Apps, contentDescription = null) }
                )
                Tab(
                    selected = selectedTab == 5,
                    onClick = { selectedTab = 5 },
                    text = { Text("Full Catalog") },
                    icon = { Icon(Icons.Outlined.Widgets, contentDescription = null) }
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 16.dp + bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (usbDebuggingEnabled) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Outlined.Usb,
                                        contentDescription = null,
                                        tint = if (usbDebuggingEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(Modifier.width(16.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            if (usbDebuggingEnabled) "USB Debugging is Active"
                                            else "USB Debugging is Disabled",
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (usbDebuggingEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            if (devOptionsEnabled) "Developer options are enabled"
                                            else "Developer options are disabled",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (usbDebuggingEnabled) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                        )
                                    }
                                    Switch(
                                        checked = usbDebuggingEnabled,
                                        onCheckedChange = { target ->
                                            scope.launch {
                                                val ok = withContext(Dispatchers.IO) {
                                                    QuickTileSettingsManager.setUsbDebuggingEnabled(target)
                                                }
                                                if (ok) {
                                                    usbDebuggingEnabled = target
                                                } else {
                                                    Toast.makeText(context, "Failed to toggle USB debugging", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("Auto-revert after delay", fontWeight = FontWeight.SemiBold)
                                            Text("Automatically turn off USB debugging after a delay", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(
                                            checked = usbAutoRevert,
                                            onCheckedChange = {
                                                usbAutoRevert = it
                                                QuickTileSettingsManager.setUsbAutoRevert(context, it)
                                            }
                                        )
                                    }

                                    AnimatedVisibility(visible = usbAutoRevert) {
                                        OutlinedTextField(
                                            value = usbDelayText,
                                            onValueChange = {
                                                usbDelayText = it
                                                it.toIntOrNull()?.let { sec ->
                                                    QuickTileSettingsManager.setUsbRevertDelay(context, sec)
                                                }
                                            },
                                            label = { Text("Revert delay (seconds)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Text(
                                "Tip: Add the 'USB Debugging' tile to your quick settings panel to toggle it with single tap anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    1 -> {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (dnsMode != "off") MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Outlined.Dns,
                                            contentDescription = null,
                                            tint = if (dnsMode != "off") MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Spacer(Modifier.width(16.dp))
                                        Column {
                                            Text(
                                                when (dnsMode) {
                                                    "off" -> "Private DNS is Off"
                                                    "opportunistic" -> "Private DNS: Automatic"
                                                    else -> "Private DNS: $dnsHost"
                                                },
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (dnsMode != "off") MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "Quick Settings tile cycles through chosen DNS presets.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (dnsMode != "off") MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Tile Cycle States", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                    Text("Choose which DNS options to include when cycling the tile:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                                        cycleOff = !cycleOff
                                        QuickTileSettingsManager.setCycleDnsOff(context, cycleOff)
                                    }) {
                                        Checkbox(checked = cycleOff, onCheckedChange = {
                                            cycleOff = it
                                            QuickTileSettingsManager.setCycleDnsOff(context, it)
                                        })
                                        Text("DNS Off")
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                                        cycleAuto = !cycleAuto
                                        QuickTileSettingsManager.setCycleDnsAuto(context, cycleAuto)
                                    }) {
                                        Checkbox(checked = cycleAuto, onCheckedChange = {
                                            cycleAuto = it
                                            QuickTileSettingsManager.setCycleDnsAuto(context, it)
                                        })
                                        Text("DNS Automatic (System Default)")
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                                        cycleCloudflare = !cycleCloudflare
                                        QuickTileSettingsManager.setCycleDnsCloudflare(context, cycleCloudflare)
                                    }) {
                                        Checkbox(checked = cycleCloudflare, onCheckedChange = {
                                            cycleCloudflare = it
                                            QuickTileSettingsManager.setCycleDnsCloudflare(context, it)
                                        })
                                        Column {
                                            Text("Cloudflare (1.1.1.1)")
                                            Text("one.one.one.one · Performance & Privacy", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                                        cycleAdguard = !cycleAdguard
                                        QuickTileSettingsManager.setCycleDnsAdguard(context, cycleAdguard)
                                    }) {
                                        Checkbox(checked = cycleAdguard, onCheckedChange = {
                                            cycleAdguard = it
                                            QuickTileSettingsManager.setCycleDnsAdguard(context, it)
                                        })
                                        Column {
                                            Text("AdGuard DNS")
                                            Text("dns.adguard-dns.com · Ad & Tracker Blocking", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                                        cycleQuad9 = !cycleQuad9
                                        QuickTileSettingsManager.setCycleDnsQuad9(context, cycleQuad9)
                                    }) {
                                        Checkbox(checked = cycleQuad9, onCheckedChange = {
                                            cycleQuad9 = it
                                            QuickTileSettingsManager.setCycleDnsQuad9(context, it)
                                        })
                                        Column {
                                            Text("Quad9")
                                            Text("dns.quad9.net · Malware & Phishing Protection", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("Auto-revert Private DNS", fontWeight = FontWeight.SemiBold)
                                            Text("Revert back to the previous DNS mode after delay", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(
                                            checked = dnsAutoRevert,
                                            onCheckedChange = {
                                                dnsAutoRevert = it
                                                QuickTileSettingsManager.setDnsAutoRevert(context, it)
                                            }
                                        )
                                    }

                                    AnimatedVisibility(visible = dnsAutoRevert) {
                                        OutlinedTextField(
                                            value = dnsDelayText,
                                            onValueChange = {
                                                dnsDelayText = it
                                                it.toIntOrNull()?.let { sec ->
                                                    QuickTileSettingsManager.setDnsRevertDelay(context, sec)
                                                }
                                            },
                                            label = { Text("Revert delay (seconds)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Native OmniShizuku Labs Tiles", fontWeight = FontWeight.Bold)
                                    Text(
                                        if (QuickSettingsCatalog.canRequestAddTile())
                                            "Tap 'Add Tile' to pin any tile directly to your Android Quick Settings panel."
                                        else
                                            "Pull down Quick Settings, tap Edit (pencil), and drag any OmniShizuku Labs tile into your active grid.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        listOf(
                            TileCategory.FREEZER,
                            TileCategory.BATTERY,
                            TileCategory.AUDIO,
                            TileCategory.SYSTEM
                        ).forEach { category ->
                            val tiles = QuickSettingsCatalog.ALL_LABS_TILES.filter { it.category == category }
                            item {
                                Text(
                                    category.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(tiles, key = { it.id }) { spec ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Icon(
                                            painter = painterResource(id = spec.iconRes),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(spec.title, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                spec.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "Requires: ${spec.privilegeNote}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        OutlinedButton(onClick = {
                                            QuickSettingsCatalog.requestAddTile(context, spec) { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                            }
                                        }) {
                                            Text(if (QuickSettingsCatalog.canRequestAddTile()) "Add Tile" else "Guide")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("System Settings Quick Tiles (${QuickSettingsCatalog.ALL_SYSTEM_SETTINGS_TILES.size})", fontWeight = FontWeight.Bold)
                                    Text(
                                        "Jump straight to any Android Settings screen from your Quick Settings shade.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = settingsQuery,
                                        onValueChange = { settingsQuery = it },
                                        placeholder = { Text("Filter settings tiles...") },
                                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        val filteredSettings = QuickSettingsCatalog.ALL_SYSTEM_SETTINGS_TILES.filter {
                            val q = settingsQuery.trim().lowercase()
                            q.isEmpty() || it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
                        }

                        items(filteredSettings, key = { it.id }) { spec ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Icon(
                                        painter = painterResource(id = spec.iconRes),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(spec.title, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            spec.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    OutlinedButton(onClick = {
                                        QuickSettingsCatalog.requestAddTile(context, spec) { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        }
                                    }) {
                                        Text(if (QuickSettingsCatalog.canRequestAddTile()) "Add Tile" else "Guide")
                                    }
                                }
                            }
                        }
                    }

                    4 -> {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Custom App Shortcut Tiles", fontWeight = FontWeight.Bold)
                                    Text(
                                        "Assign any installed app to a Quick Settings slot. Each tile displays the app's name and icon and launches it directly.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        items(customSlots, key = { it.slot }) { cfg: CustomAppTileConfig ->
                            val assignedPkg = cfg.packageName
                            val assignedLabel = cfg.appLabel ?: "Not configured"
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_tile_custom_app),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("Custom App ${cfg.slot}", fontWeight = FontWeight.SemiBold)
                                            Text(
                                                if (assignedPkg != null) "$assignedLabel ($assignedPkg)" else "No app assigned",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (assignedPkg != null) {
                                            IconButton(onClick = {
                                                CustomAppTileManager.clearConfig(context, cfg.slot)
                                                refreshCustomSlots()
                                            }) {
                                                Icon(Icons.Outlined.Clear, contentDescription = "Clear")
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { pickerSlot = cfg.slot },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (assignedPkg != null) "Change App" else "Choose App")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val serviceClass = CustomAppTileManager.serviceClassNameForSlot(cfg.slot)
                                                val tileTitle = cfg.appLabel ?: "Custom App ${cfg.slot}"
                                                val tileIcon = if (assignedPkg != null) {
                                                    runCatching {
                                                        CustomAppTileManager.drawableToIcon(
                                                            context.packageManager.getApplicationIcon(assignedPkg)
                                                        )
                                                    }.getOrElse {
                                                        AndroidIcon.createWithResource(context, R.drawable.ic_tile_custom_app)
                                                    }
                                                } else {
                                                    AndroidIcon.createWithResource(context, R.drawable.ic_tile_custom_app)
                                                }
                                                QuickSettingsCatalog.requestAddTileWithIcon(
                                                    context = context,
                                                    serviceClassName = serviceClass,
                                                    title = tileTitle,
                                                    icon = tileIcon
                                                ) { msg ->
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (QuickSettingsCatalog.canRequestAddTile()) "Add Tile" else "Guide")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    5 -> {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "Expanded QuickTiles Catalog (${QuickTilesCatalogSpec.ALL_TILES.size})",
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        if (QuickSettingsCatalog.canRequestAddTile())
                                            "Tap 'Add Tile' to pin any tile directly to Quick Settings."
                                        else
                                            "Pull down Quick Settings, tap Edit (pencil), and drag any tile into your active grid.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = catalogQuery,
                                        onValueChange = { catalogQuery = it },
                                        placeholder = { Text("Search QuickTiles catalog...") },
                                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        val q = catalogQuery.trim().lowercase()
                        QuickTileGroup.entries.forEach { group ->
                            val tiles = QuickTilesCatalogSpec.ALL_TILES.filter {
                                it.group == group && (
                                    q.isEmpty() ||
                                        it.title.lowercase().contains(q) ||
                                        it.subtitle.lowercase().contains(q) ||
                                        it.privilege.label.lowercase().contains(q)
                                )
                            }
                            if (tiles.isNotEmpty()) {
                                item(key = "header_${group.name}") {
                                    Text(
                                        group.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                items(tiles, key = { it.id }) { tile ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_tile_devices),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(tile.title, fontWeight = FontWeight.SemiBold)
                                                Text(
                                                    tile.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    tile.privilege.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            OutlinedButton(onClick = {
                                                QuickSettingsCatalog.requestAddTileWithIcon(
                                                    context = context,
                                                    serviceClassName = tile.serviceClassName,
                                                    title = tile.title,
                                                    icon = AndroidIcon.createWithResource(context, R.drawable.ic_tile_devices)
                                                ) { msg ->
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                }
                                            }) {
                                                Text(if (QuickSettingsCatalog.canRequestAddTile()) "Add Tile" else "Guide")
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
    }
}
