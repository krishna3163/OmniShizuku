// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.module.updater

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Material 3 UI for OmniShizuku's unified Open-Source App Updater.
 * Combines OmniShizuku Shizuku/Root Store feeds, ShizuStore (awesome-shizuku),
 * F-Droid API, and GitHub Releases tracking.
 */
@Composable
fun OpenSourceUpdaterScreen(
    onInstallUpdate: (AppUpdateCandidate) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember(context) { OpenSourceUpdaterRepository(context) }
    val engine = remember(context, repo) { OpenSourceUpdaterEngine(context, repo) }

    var candidates by remember { mutableStateOf<List<AppUpdateCandidate>>(emptyList()) }
    var checking by remember { mutableStateOf(false) }
    var progressFraction by remember { mutableFloatStateOf(0f) }
    var statusLabel by remember { mutableStateOf("Tap Check Updates to scan installed open-source apps.") }
    var selectedSource by remember { mutableStateOf<UpdateSourceKind?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(candidates, selectedSource) {
        if (selectedSource == null) candidates else candidates.filter { it.source == selectedSource }
    }
    val updatesCount = remember(candidates) { candidates.count { it.isUpdateAvailable } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Open-Source Updater",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Shizuku Store • Root Store • ShizuStore • F-Droid • GitHub",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(onClick = { showAddDialog = true }) {
                Text("Track Repo")
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (updatesCount > 0) "$updatesCount update(s) available" else statusLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                if (checking) {
                    LinearProgressIndicator(
                        progress = { progressFraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = !checking,
                        onClick = {
                            checking = true
                            progressFraction = 0f
                            statusLabel = "Scanning curated feeds and F-Droid..."
                            scope.launch {
                                val res = engine.checkAllUpdates { checked, total, name ->
                                    progressFraction = if (total > 0) checked.toFloat() / total else 0f
                                    statusLabel = "Checking $name ($checked/$total)..."
                                }
                                candidates = res
                                checking = false
                                val found = res.count { it.isUpdateAvailable }
                                statusLabel = if (res.isEmpty()) {
                                    "No matching open-source apps found."
                                } else {
                                    "Checked ${res.size} apps • $found update(s) available"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (checking) "Checking..." else "Check Updates")
                    }
                    if (updatesCount > 1) {
                        FilledTonalButton(
                            onClick = {
                                candidates.filter { it.isUpdateAvailable && it.downloadUrl != null }
                                    .forEach(onInstallUpdate)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Update All")
                        }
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
            FilterChip(
                selected = selectedSource == null,
                onClick = { selectedSource = null },
                label = { Text("All") }
            )
            UpdateSourceKind.entries.forEach { src ->
                FilterChip(
                    selected = selectedSource == src,
                    onClick = { selectedSource = src },
                    label = { Text(src.label) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.packageName }) { item ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.appName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium)
                            )
                            Text(
                                text = "${item.source.label} • ${item.currentVersionName} → ${item.latestVersionName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (item.isUpdateAvailable) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Text(
                                text = item.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.isUpdateAvailable) {
                            FilledTonalButton(
                                enabled = item.downloadUrl != null,
                                onClick = { onInstallUpdate(item) }
                            ) {
                                Text("Update")
                            }
                        } else {
                            Text(
                                text = "Latest",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showAddDialog) {
        var pkgText by remember { mutableStateOf("") }
        var repoText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Track GitHub App") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pkgText,
                        onValueChange = { pkgText = it },
                        label = { Text("Package name (e.g. me.timschneeberger.shizustore)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = repoText,
                        onValueChange = { repoText = it },
                        label = { Text("GitHub repo (e.g. timschneeb/ShizuStore)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        repo.addTrackedGitHubApp(
                            TrackedGitHubApp(packageName = pkgText.trim(), repoFullName = repoText.trim())
                        )
                        showAddDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
