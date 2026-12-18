package moe.shizuku.manager.labs.audiofocus

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityBanner
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.theme.OmniTokens

@Composable
fun MixedAudioFocusScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var capability by remember { mutableStateOf<LabCapability?>(null) }
    var store by remember { mutableStateOf(MixedAudioFocusManager.loadStore(context)) }
    var outputDevices by remember { mutableStateOf<List<AudioOutputDeviceInfo>>(emptyList()) }
    var activeSessions by remember { mutableStateOf<List<ActivePlaybackSessionInfo>>(emptyList()) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var targetPackage by remember { mutableStateOf("") }

    val focusState by MixedAudioFocusManager.currentFocusState.collectAsStateWithLifecycle()
    val focusEvents by MixedAudioFocusManager.focusEvents.collectAsStateWithLifecycle()

    fun refresh() {
        scope.launch {
            capability = MixedAudioFocusManager.checkCapability(context)
            store = MixedAudioFocusManager.loadStore(context)
            outputDevices = MixedAudioFocusManager.listOutputDevices(context)
            activeSessions = MixedAudioFocusManager.listActivePlaybackSessions(context)
        }
    }

    LaunchedEffect(Unit) { refresh() }

    LabToolScaffold(
        title = "Mixed Audio & Focus",
        description = "Audio focus management, AppOps concurrent playback, output routing, and session diagnostics.",
        onBack = onBack,
        bottomPadding = bottomPadding,
        actions = {
            IconButton(onClick = { refresh() }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            capability?.let { cap ->
                LabCapabilityBanner(
                    capability = cap,
                    actionLabel = "Grant Shizuku",
                    onAction = { LabOperationEngine.requestShizukuPermissionIfNeeded() }
                )
                Spacer(Modifier.height(8.dp))
            }

            PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                listOf("Focus", "Profiles", "Routing", "Mixer & AppOps", "Diagnostics").forEachIndexed { idx, label ->
                    Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(label) })
                }
            }
            Spacer(Modifier.height(8.dp))

            when (selectedTab) {
                0 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("OmniShizuku Audio Focus State", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(focusState, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { MixedAudioFocusManager.requestOmniAudioFocus(context, FocusGainType.GAIN) }) {
                                    Text("Gain")
                                }
                                OutlinedButton(onClick = { MixedAudioFocusManager.requestOmniAudioFocus(context, FocusGainType.GAIN_TRANSIENT_MAY_DUCK) }) {
                                    Text("Duck")
                                }
                                OutlinedButton(onClick = { MixedAudioFocusManager.abandonOmniAudioFocus(context) }) {
                                    Text("Abandon")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Pause on interruption", modifier = Modifier.weight(1f))
                        Switch(
                            checked = store.pauseOnInterruption,
                            onCheckedChange = {
                                store = MixedAudioFocusManager.updateStore(context) { s -> s.copy(pauseOnInterruption = it) }
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Resume after interruption", modifier = Modifier.weight(1f))
                        Switch(
                            checked = store.resumeOnInterruption,
                            onCheckedChange = {
                                store = MixedAudioFocusManager.updateStore(context) { s -> s.copy(resumeOnInterruption = it) }
                            }
                        )
                    }
                }
                1 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudioFocusProfile.entries.forEach { profile ->
                        val active = store.activeProfile == profile
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    MixedAudioFocusManager.applyProfile(context, profile)
                                    store = MixedAudioFocusManager.loadStore(context)
                                }
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(profile.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(profile.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                2 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Detected Audio Output Devices (${outputDevices.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    outputDevices.forEach { dev ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(dev.productName, fontWeight = FontWeight.SemiBold)
                                Text("${dev.typeLabel} · Sample rates: ${dev.sampleRates.joinToString().ifBlank { "Auto" }}", style = MaterialTheme.typography.bodySmall)
                                Text("Channels: ${dev.channelCounts.joinToString().ifBlank { "Auto" }}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                3 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Concurrent Focus Override (AppOps TAKE_AUDIO_FOCUS)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Stock Android does not expose independent volume sliders for arbitrary third-party apps. Via Shizuku/Root AppOps, you can prevent an app from stealing audio focus.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = targetPackage,
                                onValueChange = { targetPackage = it },
                                label = { Text("Target package name (e.g. com.spotify.music)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    scope.launch {
                                        val res = MixedAudioFocusManager.setAppTakeAudioFocusAllowed(context, targetPackage.trim(), false)
                                        val msg = when (res) {
                                            is LabOperationResult.Success -> res.message
                                            is LabOperationResult.Failure -> res.message
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }) { Text("Allow Concurrent (Ignore Focus)") }
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        val res = MixedAudioFocusManager.setAppTakeAudioFocusAllowed(context, targetPackage.trim(), true)
                                        val msg = when (res) {
                                            is LabOperationResult.Success -> res.message
                                            is LabOperationResult.Failure -> res.message
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }) { Text("Restore Default") }
                            }
                        }
                    }

                    Text("OmniShizuku Internal Mixer Channels", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    store.mixerChannels.forEach { ch ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text("${ch.name} (${(ch.volume * 100).toInt()}%)", fontWeight = FontWeight.SemiBold)
                                Slider(
                                    value = ch.volume,
                                    onValueChange = { v ->
                                        store = MixedAudioFocusManager.updateStore(context) { s ->
                                            s.copy(mixerChannels = s.mixerChannels.map { if (it.id == ch.id) it.copy(volume = v) else it })
                                        }
                                    },
                                    valueRange = 0f..1f
                                )
                            }
                        }
                    }
                }
                4 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Active Playback Sessions (${activeSessions.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (activeSessions.isEmpty()) {
                        Text("No active audio playback sessions detected.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        activeSessions.forEach { sess ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(sess.packageName ?: "UID ${sess.clientUid}", fontWeight = FontWeight.SemiBold)
                                    Text("${sess.usageLabel} · ${sess.contentTypeLabel} · ${sess.playerState}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Audio Focus Event Log", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (focusEvents.isEmpty()) {
                        Text("No focus events recorded in this session.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        focusEvents.forEach { ev ->
                            Text(ev, style = OmniTokens.terminalTypography())
                        }
                    }
                }
            }
        }
    }
}
