package moe.shizuku.manager.audio

import android.content.pm.ApplicationInfo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.theme.OmniTokens
import java.text.DateFormat
import java.util.Date

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MixedAudioScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var isLoading by remember { mutableStateOf(true) }
    var actionInProgress by remember { mutableStateOf(false) }
    var appList by remember { mutableStateOf<List<MixedAudioApp>>(emptyList()) }
    var selectedApp by remember { mutableStateOf<MixedAudioApp?>(null) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var actionMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(refreshTrigger) {
        isLoading = true
        try {
            val result = withContext(Dispatchers.IO) {
                MixedAudioManager.loadApps(context)
            }
            appList = result.apps
            loadError = result.statusError
        } catch (error: Exception) {
            loadError = error.message ?: "Could not load installed apps"
        } finally {
            isLoading = false
        }
    }

    fun performAppAction(successMessage: String, action: suspend () -> Unit) {
        scope.launch {
            actionInProgress = true
            try {
                action()
                actionMessage = successMessage
                selectedApp = null
            } catch (error: Exception) {
                actionMessage = error.message ?: "Could not update AppOps"
            } finally {
                actionInProgress = false
                refreshTrigger++
            }
        }
    }

    val filters = listOf("All", "Media", "Music", "Video", "Games", "System", "Modified")
    val filteredApps = remember(appList, searchQuery, selectedFilter) {
        appList.filter { app ->
            val matchesSearch = searchQuery.isBlank() ||
                app.packageName.contains(searchQuery, ignoreCase = true) ||
                app.label.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                "Media" -> app.category == ApplicationInfo.CATEGORY_AUDIO ||
                    app.category == ApplicationInfo.CATEGORY_VIDEO
                "Music" -> app.category == ApplicationInfo.CATEGORY_AUDIO
                "Video" -> app.category == ApplicationInfo.CATEGORY_VIDEO
                "Games" -> app.category == ApplicationInfo.CATEGORY_GAME
                "System" -> app.isSystemApp
                "Modified" -> app.hasBackup
                else -> true
            }
            matchesSearch && matchesFilter
        }
    }
    val modifiedCount = appList.count { it.hasBackup }

    var showInfoDialog by remember { mutableStateOf(false) }

    if (showInfoDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text("Mixed Audio & Focus Manager") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Manage manual per-app AppOps rules; playback and focus behavior are not guaranteed.")
                    CapabilityCard()
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { showInfoDialog = false }) {
                    Text("OK")
                }
            }
        )
    }

    LabToolScaffold(
        title = "Mixed Audio & Focus Manager",
        onBack = onBack,
        actions = {
            IconButton(onClick = { showInfoDialog = true }) {
                Icon(Icons.Outlined.Info, contentDescription = "Info")
            }
            IconButton(
                onClick = { showRestoreDialog = true },
                enabled = modifiedCount > 0 && !actionInProgress
            ) {
                Icon(Icons.Outlined.Restore, contentDescription = "Restore original AppOps")
            }
            IconButton(onClick = { refreshTrigger++ }, enabled = !isLoading && !actionInProgress) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
            }
        }
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search ${appList.size} installed apps…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = OmniTokens.shapeMedium
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filters.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter) }
                    )
                }
            }

            loadError?.let {
                Text(
                    "AppOps status unavailable: $it",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            actionMessage?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = OmniTokens.brandPrimary())
                }
            } else if (filteredApps.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No apps match this filter",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = bottomPadding + 16.dp)
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        AppRuleCard(app) { selectedApp = app }
                    }
                }
            }
        }
    }

    selectedApp?.let { app ->
        AlertDialog(
            onDismissRequest = { if (!actionInProgress) selectedApp = null },
            title = { Text(app.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Playback: Not verified",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "PLAY_AUDIO: ${app.playMode ?: "unknown"} · TAKE_AUDIO_FOCUS: ${app.focusMode ?: "unknown"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "AppOps changes are configuration only. Android audio focus, app behavior, and OEM policy still determine whether audio actually mixes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            val currentlyMuted = app.playMode == "deny" || app.playMode == "ignore"
                            performAppAction(if (currentlyMuted) "Playback allowed by AppOps" else "Mute AppOps rule applied") {
                                MixedAudioManager.setMuted(context, app.packageName, !currentlyMuted)
                            }
                        },
                        enabled = !actionInProgress,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (app.playMode == "deny" || app.playMode == "ignore") {
                                "Allow playback (AppOps)"
                            } else {
                                "Mute app (AppOps)"
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            performAppAction("Mixed audio AppOps rule applied; playback not verified") {
                                MixedAudioManager.enableMixedAudio(context, app.packageName)
                            }
                        },
                        enabled = !actionInProgress,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Allow mixed audio focus (AppOps)")
                    }
                    OutlinedButton(
                        onClick = {
                            performAppAction("Original AppOps values restored") {
                                MixedAudioManager.restoreOriginal(context, app.packageName)
                            }
                        },
                        enabled = app.hasBackup && !actionInProgress,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Restore original AppOps")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { if (!actionInProgress) selectedApp = null }) {
                    Text("Close")
                }
            }
        )
    }

    if (showRestoreDialog) {
        AlertDialog(
            onDismissRequest = { if (!actionInProgress) showRestoreDialog = false },
            title = { Text("Restore original AppOps?") },
            text = {
                Text(
                    "Restore the saved PLAY_AUDIO and TAKE_AUDIO_FOCUS modes for $modifiedCount modified apps. Apps without a saved original state are not changed."
                )
            },
            confirmButton = {
                Button(
                    enabled = !actionInProgress,
                    onClick = {
                        showRestoreDialog = false
                        scope.launch {
                            actionInProgress = true
                            try {
                                val count = withContext(Dispatchers.IO) {
                                    MixedAudioManager.restoreAllOriginal(context)
                                }
                                actionMessage = "Original AppOps restored for $count apps"
                            } catch (error: Exception) {
                                actionMessage = error.message ?: "Could not restore all AppOps"
                            } finally {
                                actionInProgress = false
                                refreshTrigger++
                            }
                        }
                    }
                ) {
                    Text("Restore originals")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CapabilityCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Configuration ≠ playback verification", fontWeight = FontWeight.Bold)
            Text(
                "AppOps may affect audio-focus requests, but cannot override every app's audio behavior. The current focus owner, complete playback sessions, ducking, priority, and background playback controls are not exposed here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Mixed rule enabled: AppOps state only · Playback verified: No",
                style = MaterialTheme.typography.labelMedium,
                color = OmniTokens.brandPrimary()
            )
        }
    }
}

@Composable
private fun AppRuleCard(app: MixedAudioApp, onClick: () -> Unit) {
    val muted = app.playMode == "deny" || app.playMode == "ignore"
    val iconTint = when {
        muted -> MaterialTheme.colorScheme.error
        app.focusMode == "ignore" -> Color(0xFF34C759)
        else -> OmniTokens.brandPrimary()
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = OmniTokens.shapeMedium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = when {
                    muted -> Icons.AutoMirrored.Outlined.VolumeOff
                    app.focusMode == "ignore" -> Icons.Outlined.GraphicEq
                    else -> Icons.AutoMirrored.Outlined.VolumeUp
                },
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        app.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (app.hasBackup) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                "Modified",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                Text(
                    app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "PLAY_AUDIO: ${app.playMode ?: "Unknown"} · Focus: ${app.focusMode ?: "Unknown"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = iconTint
                )
                Text(
                    "Playback: Not verified · ${app.category.label()}${if (app.isSystemApp) " · System" else ""}" +
                        (app.lastModifiedMillis?.let { " · ${formatModified(it)}" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun Int.label(): String = when (this) {
    ApplicationInfo.CATEGORY_AUDIO -> "Music / Audio"
    ApplicationInfo.CATEGORY_VIDEO -> "Video"
    ApplicationInfo.CATEGORY_GAME -> "Game"
    else -> "Other"
}

private fun formatModified(timestamp: Long): String =
    "Modified ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))}"
