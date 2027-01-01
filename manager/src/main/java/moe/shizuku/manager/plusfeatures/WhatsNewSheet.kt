package moe.shizuku.manager.plusfeatures

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface

private fun buildDefaultReleases(): List<ChangelogRelease> {
    val currentVersion = BuildConfig.VERSION_NAME.takeIf { it.isNotBlank() } ?: "3.0.0-omni"
    val isPreRelease = currentVersion.contains("-") ||
        currentVersion.contains("alpha", ignoreCase = true) ||
        currentVersion.contains("beta", ignoreCase = true) ||
        currentVersion.contains("rc", ignoreCase = true)
    return listOf(
        ChangelogRelease(
            version = currentVersion,
            title = "Local VPN Lab, Rhino JS & Diagnostics",
            installed = true,
            preRelease = isPreRelease,
            timestampOrder = 5,
            items = listOf(
                ChangelogItem(ChangelogCategory.FEATURES, "Local VPN Lab with DoH/DoT/UDP DNS resolver, TUN engine & per-app routing"),
                ChangelogItem(ChangelogCategory.FEATURES, "Dolphy Rhino 1.7.15.1 JS plugin runtime, UI builder & Russian string extraction"),
                ChangelogItem(ChangelogCategory.FEATURES, "One-tap redacted diagnostic ZIP bundle exporter & GlitchTip release tagging"),
                ChangelogItem(ChangelogCategory.FIXES, "Offloaded main-thread I/O in Modules & Catalog screens to prevent ANRs"),
                ChangelogItem(ChangelogCategory.FIXES, "SoundMaster DSP disabled by default on fresh install & BatteryUsageStats fix"),
                ChangelogItem(ChangelogCategory.UI, "Complete Brazilian Portuguese (pt-BR) translation & LanguageCatalog support")
            )
        ),
        ChangelogRelease(
            version = "3.0.0-rc",
            title = "Audio DSP, Auto-Pair & Polish",
            installed = false,
            preRelease = false,
            timestampOrder = 4,
            items = listOf(
                ChangelogItem(ChangelogCategory.FIXES, "SoundMaster, Bass Booster & Volume Booster now attach to per-app media sessions (deep_buffer)"),
                ChangelogItem(ChangelogCategory.FEATURES, "Automatic & Manual ADB wireless pairing mode selector"),
                ChangelogItem(ChangelogCategory.FIXES, "Default APK installer guidance & What's New continuous timeline")
            )
        ),
        ChangelogRelease(
            version = "3.0.0-omni",
            title = "SignalLock & RyTuneX Suite",
            installed = false,
            preRelease = false,
            timestampOrder = 3,
            items = listOf(
                ChangelogItem(ChangelogCategory.FEATURES, "SignalLock Lab (band lock, cell lock, PLMN & AT console)"),
                ChangelogItem(ChangelogCategory.FEATURES, "Axeron RyTuneX suite (Wakelock spotter, battery health & deep tweaks)"),
                ChangelogItem(ChangelogCategory.FEATURES, "Startup, Root compatibility, and Experimental controls"),
                ChangelogItem(ChangelogCategory.UI, "Timeline & Classic What's New changelog styles")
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(
    releases: List<ChangelogRelease>? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val resolvedReleases = remember(releases) { releases ?: buildDefaultReleases() }

    var style by remember { mutableStateOf(OmniPlusPreferences.getChangelogStyle(context)) }
    var sort by rememberSaveable { mutableStateOf(ChangelogSort.NEWEST_FIRST) }
    var category by rememberSaveable { mutableStateOf(ChangelogCategory.ALL) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showTour by rememberSaveable { mutableStateOf(false) }

    val filtered = remember(resolvedReleases, category, sort) {
        OmniPlusValidators.filterAndSortReleases(resolvedReleases, category, sort)
    }
    val timelineColor = MaterialTheme.colorScheme.outlineVariant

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
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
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
                    Text(
                        text = "What's New",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    OutlinedButton(
                        onClick = { sortMenuExpanded = true },
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(sort.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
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
                        shape = RoundedCornerShape(999.dp),
                        label = { Text(cat.label, maxLines = 1) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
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
                itemsIndexed(
                    items = filtered,
                    key = { _, it -> "${it.version}_${it.timestampOrder}" }
                ) { index, rel ->
                    val isFirst = index == 0
                    val isLast = index == filtered.lastIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (style == ChangelogStyle.TIMELINE && filtered.size > 1) {
                                    Modifier.drawBehind {
                                        val lineX = 10.dp.toPx()
                                        val dotCenterY = 17.dp.toPx()
                                        val startY = if (isFirst) dotCenterY else 0f
                                        val endY = if (isLast) dotCenterY else size.height
                                        if (endY > startY) {
                                            drawLine(
                                                color = timelineColor,
                                                start = Offset(lineX, startY),
                                                end = Offset(lineX, endY),
                                                strokeWidth = 2.dp.toPx()
                                            )
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(bottom = if (isLast) 0.dp else 10.dp)
                    ) {
                        if (style == ChangelogStyle.TIMELINE) {
                            Box(
                                modifier = Modifier
                                    .width(20.dp)
                                    .padding(top = 12.dp),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        GlassPillSurface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(18.dp),
                            containerColor = if (rel.installed) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                            } else {
                                GlassPillDefaults.containerColor(alpha = 0.56f)
                            },
                            borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.40f),
                            borderWidth = 0.75.dp
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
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
                FilledTonalButton(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(999.dp),
                    onClick = { showTour = true }
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Feature Tour", maxLines = 1)
                }
                Button(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(999.dp),
                    onClick = onDismiss
                ) {
                    Text("Close", maxLines = 1)
                }
            }
        }
    }

    if (showTour) {
        AlertDialog(
            onDismissRequest = { showTour = false },
            shape = RoundedCornerShape(24.dp),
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
