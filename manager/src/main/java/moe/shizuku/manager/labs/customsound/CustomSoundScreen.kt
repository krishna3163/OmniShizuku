// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.customsound

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillTabBar

@Composable
fun CustomSoundScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var store by remember { mutableStateOf(CustomSoundEngine.loadStore(context)) }
    var canWrite by remember { mutableStateOf(CustomSoundEngine.canWriteSystemSettings(context)) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var activeCategory by remember { mutableStateOf(SoundCategory.NOTIFICATION) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canWrite = CustomSoundEngine.canWriteSystemSettings(context)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            CustomSoundEngine.importAudioUri(context, uri)
                .onSuccess {
                    store = CustomSoundEngine.loadStore(context)
                    Toast.makeText(context, "Imported ${it.displayName}", Toast.LENGTH_SHORT).show()
                    selectedTab = 1
                }
                .onFailure {
                    Toast.makeText(context, it.message ?: "Import failed", Toast.LENGTH_LONG).show()
                }
        }
    }

    DisposableEffect(Unit) {
        onDispose { CustomSoundEngine.stopPreview() }
    }

    LabToolScaffold(
        title = "Custom Sound",
        bottomPadding = bottomPadding,
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassPillSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                containerColor = GlassPillDefaults.containerColor(alpha = 0.72f),
                borderBrush = GlassPillDefaults.containerBorderBrush()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (canWrite) "Modify System Settings Granted" else "Permission Needed: Modify System Settings",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (canWrite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { picker.launch(arrayOf("audio/*")) },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import Audio")
                        }
                        if (!canWrite) {
                            OutlinedButton(
                                onClick = {
                                    val grantedViaShizuku = CustomSoundEngine.grantWriteSettingsViaShizuku(context)
                                    canWrite = CustomSoundEngine.canWriteSystemSettings(context)
                                    if (grantedViaShizuku && canWrite) {
                                        Toast.makeText(context, "Granted via Shizuku", Toast.LENGTH_SHORT).show()
                                    } else {
                                        CustomSoundEngine.openWriteSettingsScreen(context)
                                        canWrite = CustomSoundEngine.canWriteSystemSettings(context)
                                    }
                                },
                                shape = CircleShape,
                                modifier = Modifier.weight(1f)
                            ) { Text("Grant Access") }
                        } else {
                            OutlinedButton(
                                onClick = { CustomSoundEngine.stopPreview() },
                                shape = CircleShape
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = "Stop preview", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            SlidingPillTabBar(
                tabs = listOf("Categories", "Library (${store.importedSounds.size})"),
                selectedIndex = selectedTab,
                onTabSelected = { selectedTab = it },
                modifier = Modifier.fillMaxWidth()
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedTab == 0) {
                    SoundCategory.entries.forEach { cat ->
                        val label = remember(refreshTick, cat) { CustomSoundEngine.getCurrentSoundLabel(context, cat) }
                        val hasBackup = store.originalUris.containsKey(cat.name)
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.66f),
                            borderBrush = GlassPillDefaults.containerBorderBrush()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Outlined.MusicNote, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(cat.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (cat.supportedDirect) {
                                    if (hasBackup) {
                                        IconButton(onClick = {
                                            CustomSoundEngine.restoreOriginal(context, cat)
                                                .onSuccess {
                                                    refreshTick++
                                                    Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                                                }
                                                .onFailure {
                                                    Toast.makeText(context, it.message ?: "Restore failed", Toast.LENGTH_SHORT).show()
                                                }
                                        }) {
                                            Icon(Icons.Outlined.Restore, contentDescription = "Restore original")
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            activeCategory = cat
                                            selectedTab = 1
                                        },
                                        shape = CircleShape
                                    ) { Text("Pick") }
                                } else if (cat.shizukuToggleSetting != null) {
                                    val enabled = CustomSoundEngine.isShizukuToggleEnabled(context, cat) ?: true
                                    OutlinedButton(
                                        onClick = {
                                            CustomSoundEngine.toggleViaShizuku(context, cat, !enabled)
                                                .onSuccess {
                                                    refreshTick++
                                                    Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                                                }
                                                .onFailure {
                                                    Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_SHORT).show()
                                                }
                                        },
                                        shape = CircleShape
                                    ) { Text(if (enabled) "Mute" else "Enable") }
                                }
                            }
                        }
                    }
                } else {
                    if (store.importedSounds.isEmpty()) {
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.66f)
                        ) {
                            Text(
                                "No imported sounds yet. Tap 'Import Audio' above (MP3, WAV, OGG, M4A, FLAC up to 15 MB).",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        Text("Tap Apply to set as ${activeCategory.label}:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        store.importedSounds.forEach { sound ->
                            val uri = Uri.parse(sound.uriString)
                            GlassPillSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                containerColor = GlassPillDefaults.containerColor(alpha = 0.66f),
                                borderBrush = GlassPillDefaults.containerBorderBrush()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(onClick = {
                                        CustomSoundEngine.previewUri(context, uri)
                                            .onFailure { Toast.makeText(context, "Preview failed: ${it.message}", Toast.LENGTH_SHORT).show() }
                                    }) {
                                        Icon(Icons.Outlined.PlayArrow, contentDescription = "Preview", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(sound.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                        Text("${(sound.sizeBytes / 1024L).coerceAtLeast(1)} KB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            CustomSoundEngine.applySound(context, activeCategory, uri)
                                                .onSuccess {
                                                    store = CustomSoundEngine.loadStore(context)
                                                    refreshTick++
                                                    Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                                                }
                                                .onFailure {
                                                    Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_LONG).show()
                                                }
                                        },
                                        shape = CircleShape
                                    ) { Text("Apply") }
                                    IconButton(onClick = {
                                        val next = store.copy(importedSounds = store.importedSounds.filterNot { it.id == sound.id })
                                        store = next
                                        CustomSoundEngine.saveStore(context, next)
                                    }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(bottomPadding + 16.dp))
            }
        }
    }
}
