package moe.shizuku.manager.labs.localvpn

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.theme.OmniTokens

private val CRITICAL_SYSTEM_PACKAGES = setOf(
    "android",
    "com.android.systemui",
    "com.android.phone",
    "com.android.settings",
    "com.android.providers.settings"
)

@Composable
fun LocalVpnAppPicker(
    routing: AppRoutingConfig,
    onRoutingChange: (AppRoutingConfig) -> Unit,
    onResetRouting: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val installed = runCatching { pm.getInstalledApplications(PackageManager.GET_META_DATA) }.getOrDefault(emptyList())
            installed.map { info ->
                InstalledAppInfo(
                    packageName = info.packageName,
                    label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName),
                    isSystemApp = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    isCriticalSystem = info.packageName in CRITICAL_SYSTEM_PACKAGES
                )
            }.sortedBy { it.label.lowercase() }
        }
        loading = false
    }

    val filtered = remember(apps, query, showSystem) {
        val q = query.trim().lowercase()
        apps.filter { app ->
            (showSystem || !app.isSystemApp) &&
                (q.isEmpty() || app.label.lowercase().contains(q) || app.packageName.lowercase().contains(q))
        }
    }

    val activeSet = when (routing.mode) {
        AppRoutingMode.INCLUDE_SELECTED -> routing.includedPackages
        AppRoutingMode.EXCLUDE_SELECTED -> routing.excludedPackages
        AppRoutingMode.ALL_APPS -> emptySet()
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(OmniTokens.spaceS)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            AppRoutingMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = routing.mode == mode,
                    onClick = { onRoutingChange(routing.copy(mode = mode)) },
                    shape = SegmentedButtonDefaults.itemShape(index, AppRoutingMode.entries.size),
                    label = { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }

        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = OmniTokens.shapeLarge, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = routing.mode.explanation + " Local per-app routing applies only to DNS interception, not a remote VPN server.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(12.dp)
            )
        }

        if (routing.mode != AppRoutingMode.ALL_APPS) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search installed apps") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "Search") }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !showSystem, onClick = { showSystem = false }, label = { Text("User Apps") })
                    FilterChip(selected = showSystem, onClick = { showSystem = true }, label = { Text("Include System") })
                }
                Text("${activeSet.size} selected", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (loading) {
                Text("Loading installed apps...", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    filtered.take(80).forEach { app ->
                        val checked = app.packageName in activeSet
                        val isSelf = app.packageName == context.packageName
                        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = OmniTokens.shapeLarge, modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = checked,
                                    enabled = !isSelf,
                                    onCheckedChange = { isChecked ->
                                        val updated = activeSet.toMutableSet()
                                        if (isChecked) updated.add(app.packageName) else updated.remove(app.packageName)
                                        onRoutingChange(
                                            when (routing.mode) {
                                                AppRoutingMode.INCLUDE_SELECTED -> routing.copy(includedPackages = updated)
                                                AppRoutingMode.EXCLUDE_SELECTED -> routing.copy(excludedPackages = updated)
                                                AppRoutingMode.ALL_APPS -> routing
                                            }
                                        )
                                    }
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = buildString {
                                            append(app.packageName)
                                            if (isSelf) append(" · OmniShizuku (excluded to prevent loops)")
                                            else if (app.isCriticalSystem) append(" · Critical system")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    if (filtered.size > 80) {
                        Text("Showing first 80 of ${filtered.size} matching apps. Refine search to narrow results.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        OutlinedButton(onClick = onResetRouting, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.RestartAlt, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Reset Routing to All Apps")
        }
    }
}
