// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.customsound

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow

@OptIn(ExperimentalMaterial3Api::class)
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

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    titleContentColor = ToolboxPalette.TextPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        "Custom Sound",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = ToolboxPalette.CardSurface,
                border = BorderStroke(1.dp, ToolboxPalette.Divider)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HexSocketBadge(
                            icon = Icons.Outlined.MusicNote,
                            size = 44.dp,
                            containerColor = if (canWrite) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                            contentColor = ToolboxPalette.TextPrimary,
                            showSocketPins = true
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (canWrite) "Modify System Settings Granted" else "Permission Needed",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (canWrite) Color(0xFF86EFAC) else ToolboxPalette.SwitchOrange
                            )
                            Text(
                                if (canWrite) "Ready to import and assign custom tones" else "Allow Modify System Settings to apply tones",
                                style = MaterialTheme.typography.bodySmall,
                                color = ToolboxPalette.TextSecondary
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { picker.launch(arrayOf("audio/*")) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ToolboxPalette.ActivePillBg,
                                contentColor = ToolboxPalette.ActivePillText
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(Icons.Outlined.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import Audio", fontWeight = FontWeight.SemiBold)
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
                                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("Grant Access", fontWeight = FontWeight.Medium)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { CustomSoundEngine.stopPreview() },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                                modifier = Modifier.height(46.dp)
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = "Stop preview", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = ToolboxPalette.CardSurface,
                border = BorderStroke(1.dp, ToolboxPalette.Divider)
            ) {
                ToolboxSegmentedRow(
                    options = listOf("Categories", "Library (${store.importedSounds.size})"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    modifier = Modifier.padding(6.dp)
                )
            }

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
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = ToolboxPalette.CardSurface,
                            border = BorderStroke(1.dp, ToolboxPalette.Divider)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                HexSocketBadge(
                                    icon = Icons.Outlined.MusicNote,
                                    size = 40.dp,
                                    containerColor = ToolboxPalette.SocketHoleDark,
                                    contentColor = ToolboxPalette.BannerText,
                                    showSocketPins = false
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        cat.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ToolboxPalette.TextPrimary
                                    )
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ToolboxPalette.TextSecondary
                                    )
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
                                            Icon(
                                                Icons.Outlined.Restore,
                                                contentDescription = "Restore original",
                                                tint = ToolboxPalette.TextSecondary
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            activeCategory = cat
                                            selectedTab = 1
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ToolboxPalette.ActivePillBg,
                                            contentColor = ToolboxPalette.ActivePillText
                                        )
                                    ) {
                                        Text("Pick", fontWeight = FontWeight.SemiBold)
                                    }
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
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = if (enabled) ToolboxPalette.SwitchOrange else ToolboxPalette.TextPrimary
                                        )
                                    ) {
                                        Text(if (enabled) "Mute" else "Enable")
                                    }
                                }
                            }
                        }
                    }

                    HowItWorksCard(
                        text = "Backs up original system tone URIs before applying any custom audio file (MP3, WAV, OGG, M4A, or FLAC up to 15 MB), and toggles system sound flags via Shizuku."
                    )
                } else {
                    if (store.importedSounds.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = ToolboxPalette.CardSurface,
                            border = BorderStroke(1.dp, ToolboxPalette.Divider)
                        ) {
                            Text(
                                "No imported sounds yet. Tap 'Import Audio' above (MP3, WAV, OGG, M4A, FLAC up to 15 MB).",
                                style = MaterialTheme.typography.bodySmall,
                                color = ToolboxPalette.TextSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        Text(
                            "Tap Apply to set as ${activeCategory.label}:",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToolboxPalette.TextSecondary
                        )
                        store.importedSounds.forEach { sound ->
                            val uri = Uri.parse(sound.uriString)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = ToolboxPalette.CardSurface,
                                border = BorderStroke(1.dp, ToolboxPalette.Divider)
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
                                        Icon(
                                            Icons.Outlined.PlayArrow,
                                            contentDescription = "Preview",
                                            tint = ToolboxPalette.ActivePillBg
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            sound.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ToolboxPalette.TextPrimary,
                                            maxLines = 1
                                        )
                                        Text(
                                            "${(sound.sizeBytes / 1024L).coerceAtLeast(1)} KB",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ToolboxPalette.TextSecondary
                                        )
                                    }
                                    Button(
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
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ToolboxPalette.ActivePillBg,
                                            contentColor = ToolboxPalette.ActivePillText
                                        )
                                    ) {
                                        Text("Apply", fontWeight = FontWeight.SemiBold)
                                    }
                                    IconButton(onClick = {
                                        val next = store.copy(importedSounds = store.importedSounds.filterNot { it.id == sound.id })
                                        store = next
                                        CustomSoundEngine.saveStore(context, next)
                                    }) {
                                        Icon(
                                            Icons.Outlined.Delete,
                                            contentDescription = "Delete",
                                            tint = ToolboxPalette.SwitchOrange
                                        )
                                    }
                                }
                            }
                        }

                        ToolboxTipRow(
                            text = "Tap the play icon to preview any imported audio clip before applying it as your ringtone or notification tone."
                        )
                    }
                }
                Spacer(Modifier.height(bottomPadding + 16.dp))
            }
        }
    }
}
