package moe.shizuku.manager.plusfeatures

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val defaultReleases = listOf(
    ChangelogRelease(
        version = "3.0.0-omni",
        title = "You're up to date",
        installed = true,
        preRelease = true,
        timestampOrder = 3,
        items = listOf(
            ChangelogItem(ChangelogCategory.FEATURES, "SignalLock Lab (band lock, cell lock, PLMN & AT console)"),
            ChangelogItem(ChangelogCategory.FEATURES, "Axeron RyTuneX suite (Wakelock spotter, battery health & deep tweaks)"),
            ChangelogItem(ChangelogCategory.FEATURES, "Startup, Root compatibility, and Experimental controls"),
            ChangelogItem(ChangelogCategory.UI, "Timeline & Classic What's New changelog styles"),
            ChangelogItem(ChangelogCategory.FIXES, "Labs TopAppBar title squeeze & stale cache banner layout")
        )
    ),
    ChangelogRelease(
        version = "2.9.0-omni",
        title = "Telemetry & Wavy Progress",
        installed = false,
        preRelease = false,
        timestampOrder = 2,
        items = listOf(
            ChangelogItem(ChangelogCategory.FEATURES, "Local-only OmniTelemetryEngine across Labs, Home & Settings"),
            ChangelogItem(ChangelogCategory.UI, "Material 3 LinearWavyProgressIndicator across stores & updates")
        )
    ),
    ChangelogRelease(
        version = "2.8.0-omni",
        title = "Debloater & Ghost Mode",
        installed = false,
        preRelease = false,
        timestampOrder = 1,
        items = listOf(
            ChangelogItem(ChangelogCategory.FIXES, "UAD uninstall/restore session engine fixed"),
            ChangelogItem(ChangelogCategory.UI, "Ghost Mode Material 3 redesign")
        )
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(
    releases: List<ChangelogRelease> = defaultReleases,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var style by remember { mutableStateOf(OmniPlusPreferences.getChangelogStyle(context)) }
    var sort by remember { mutableStateOf(ChangelogSort.NEWEST_FIRST) }
    var category by remember { mutableStateOf(ChangelogCategory.ALL) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showTour by remember { mutableStateOf(false) }

    val filtered = remember(releases, category, sort) {
        OmniPlusValidators.filterAndSortReleases(releases, category, sort)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.padding(8.dp).size(20.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Text("What's New", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                Box {
                    OutlinedButton(onClick = { sortMenuExpanded = true }) {
                        Text(sort.label, maxLines = 1)
                    }
                    DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                        ChangelogSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    sort = option
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Text("Choose your changelog style", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ChangelogStyle.entries.forEach { option ->
                    val selected = style == option
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                style = option
                                OmniPlusPreferences.setChangelogStyle(context, option)
                            },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(option.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = option.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChangelogCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label, maxLines = 1) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filtered.isEmpty()) {
                    item(key = "empty_state") {
                        Text(
                            text = "No ${category.label.lowercase()} entries in the current changelog.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                }
                items(filtered, key = { it.version }) { rel ->
                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        if (style == ChangelogStyle.TIMELINE) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(20.dp).fillMaxHeight().padding(top = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .weight(1f)
                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(18.dp),
                            color = if (rel.installed) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                                        Text(
                                            text = rel.version,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (rel.installed) {
                                        Text("Installed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    if (rel.preRelease) {
                                        Text("Pre-release", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                                Text(rel.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                rel.items.forEach { item ->
                                    Text(
                                        text = "• [${item.category.label}] ${item.text}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(modifier = Modifier.weight(1f), onClick = { showTour = true }) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Feature Tour", maxLines = 1)
                }
                Button(modifier = Modifier.weight(1f), onClick = onDismiss) {
                    Text("Close", maxLines = 1)
                }
            }
        }
    }

    if (showTour) {
        AlertDialog(
            onDismissRequest = { showTour = false },
            title = { Text("Feature Tour") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. Startup & behavior: Watchdog, wireless ADB fallback, Binder Shield & local ADB proxy.", style = MaterialTheme.typography.bodySmall)
                    Text("2. Root & compatibility: Crash Fallback (3 crashes), SU Bridge, mocking, cloaking & Device Owner lockdown.", style = MaterialTheme.typography.bodySmall)
                    Text("3. Experimental: Dock styles, Expressive controls, Display/Window tuner & RRO theming bridge.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showTour = false }) { Text("Got it") }
            }
        )
    }
}
