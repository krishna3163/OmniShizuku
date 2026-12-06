package moe.shizuku.plugin.shizutools.audio

import android.content.Intent
import android.app.AppOpsManager
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioMasterScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var streams by remember { mutableStateOf<List<AudioStreamInfo>>(emptyList()) }
    var devices by remember { mutableStateOf<List<AudioOutputDevice>>(emptyList()) }
    var grantPackage by remember { mutableStateOf("") }
    var profiles by remember { mutableStateOf<List<SoundProfile>>(emptyList()) }
    var profileMessage by remember { mutableStateOf<String?>(null) }
    var customName by remember { mutableStateOf("") }
    var diagnostics by remember { mutableStateOf(AudioMasterManager.getDiagnostics(context)) }
    var recordingStatus by remember { mutableStateOf<RecordingPermissionStatus?>(null) }
    var recordingMessage by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                AudioMasterSnapshot(
                    streams = AudioMasterManager.getStreamVolumes(context),
                    devices = AudioMasterManager.getOutputDevices(context),
                    profiles = SoundProfileManager.builtIns(context) + SoundProfileManager.customProfiles(context),
                    diagnostics = AudioMasterManager.getDiagnostics(context)
                )
            }
            streams = result.streams
            devices = result.devices
            profiles = result.profiles
            diagnostics = result.diagnostics
        }
    }

    LaunchedEffect(Unit) {
        refresh()
    }

    var showInfoDialog by remember { mutableStateOf(false) }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text("Audio Overview") },
            text = {
                AudioDiagnosticsCard(
                    diagnostics = diagnostics,
                    outputCount = devices.size,
                    onTestAudio = {
                        Toast.makeText(
                            context,
                            if (AudioMasterManager.playTestTone()) {
                                "Test tone sent through the system-selected output"
                            } else {
                                "Could not play test audio"
                            },
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("OK") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text("Audio Stream Master"); Text("Control supported audio streams and volumes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) } },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showInfoDialog = true }) {
                        Icon(Icons.Outlined.Info, contentDescription = "Info")
                    }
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
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    "SOUND PROFILES",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "Apply a reversible volume and sound-mode preset.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = customName,
                            onValueChange = { customName = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Custom profile name") }
                        )
                        OutlinedButton(
                            onClick = {
                                val name = customName.trim()
                                if (name.isNotEmpty()) {
                                    val current = SoundProfileManager.capture(context)
                                    SoundProfileManager.saveCustom(context, current.copy(
                                        name = name,
                                        kind = SoundProfileKind.CUSTOM
                                    ))
                                    customName = ""
                                    profileMessage = "$name saved"
                                    refresh()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save current state as profile")
                        }
                        profiles.forEach { profile ->
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        SoundProfileManager.saveSnapshot(context)
                                        val result = SoundProfileManager.apply(context, profile)
                                        profileMessage = when {
                                            result.applied -> "${profile.name} applied"
                                            !result.ringerModeApplied ->
                                                "${profile.name} volumes applied; notification-policy access is required for sound mode"
                                            else -> "Could not apply ${profile.name}"
                                        }
                                        refresh()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(profile.name)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val result = SoundProfileManager.restoreSnapshot(context)
                                    profileMessage = if (result.applied) {
                                        "Previous sound state restored"
                                    } else {
                                        "No restorable sound state was found"
                                    }
                                    refresh()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Restore previous state")
                        }
                        profileMessage?.let {
                            Text(
                                it,
                                modifier = Modifier.padding(top = 6.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "STREAM VOLUME CHANNELS",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            items(streams, key = { it.name }) { streamInfo ->
                var currentVal by remember(streamInfo.currentVolume) { mutableFloatStateOf(streamInfo.currentVolume.toFloat()) }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(streamInfo.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                "${currentVal.toInt()} / ${streamInfo.maxVolume} Â· min ${streamInfo.minVolume}",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            if (!streamInfo.supported) "Unsupported on this device"
                            else if (streamInfo.isMuted) "Muted"
                            else "Available",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (streamInfo.supported && streamInfo.maxVolume > streamInfo.minVolume) {
                            Slider(
                                value = currentVal.coerceIn(
                                    streamInfo.minVolume.toFloat(),
                                    streamInfo.maxVolume.toFloat()
                                ),
                                onValueChange = { currentVal = it },
                                onValueChangeFinished = {
                                    scope.launch {
                                        AudioMasterManager.setStreamVolume(
                                            context,
                                            streamInfo.streamType,
                                            currentVal.toInt().coerceIn(
                                                streamInfo.minVolume,
                                                streamInfo.maxVolume
                                            )
                                        )
                                    }
                                },
                                valueRange = streamInfo.minVolume.toFloat()..streamInfo.maxVolume.toFloat(),
                                steps = (streamInfo.maxVolume - streamInfo.minVolume - 1).coerceAtLeast(0)
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "AVAILABLE AUDIO OUTPUT DEVICES",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            items(devices) { dev ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Speaker,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(dev.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(dev.typeName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "Sample rates: ${dev.sampleRates.takeIf { it.isNotEmpty() }?.joinToString { "$it Hz" } ?: "not exposed"}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Channel counts: ${dev.channelCounts.takeIf { it.isNotEmpty() }?.joinToString() ?: "not exposed"}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Text(
                        "These are available output devices, not a verified active route. Android does not expose a universal active-route selector to ordinary apps. Bluetooth media/call volume usually follows the Media/Voice Call streams.",
                        modifier = Modifier.padding(14.dp),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Text(
                    "CALL RECORDING COMPATIBILITY",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "Permission and AppOps status",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "This read-only check does not change permissions. Android version, OEM audio policy, and privileged access determine whether call audio is available; granted permissions do not guarantee call recording.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = grantPackage,
                            onValueChange = {
                                grantPackage = it
                                recordingStatus = null
                                recordingMessage = null
                            },
                            placeholder = { Text("Target package (e.g. com.recorder.app)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        recordingStatus?.let { status ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Microphone: ${if (status.recordAudioGranted) "granted" else "not granted"} Â· AppOp: ${appOpLabel(status.recordAudioAppOpMode)}",
                                fontSize = 12.sp
                            )
                            Text(
                                "Phone state: ${if (status.phoneStateGranted) "granted" else "not granted"} Â· AppOp: ${appOpLabel(status.phoneStateAppOpMode)}",
                                fontSize = 12.sp
                            )
                        }
                        recordingMessage?.let {
                            Text(
                                it,
                                modifier = Modifier.padding(top = 6.dp),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                val packageName = grantPackage.trim()
                                if (packageName.isNotEmpty()) {
                                    scope.launch {
                                        val status = withContext(Dispatchers.IO) {
                                            AudioMasterManager.inspectRecordingPermissions(context, packageName)
                                        }
                                        recordingStatus = status
                                        recordingMessage = if (status == null) {
                                            "Package not found or permission status unavailable."
                                        } else {
                                            "This status is informational and cannot verify call-audio access."
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Check permission status")
                        }
                        Button(
                            enabled = recordingStatus != null,
                            onClick = {
                                val packageName = grantPackage.trim()
                                if (packageName.isNotEmpty()) {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", packageName, null)
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Review permissions in App Settings")
                        }
                    }
                }
            }
        }
    }
}

private data class AudioMasterSnapshot(
    val streams: List<AudioStreamInfo>,
    val devices: List<AudioOutputDevice>,
    val profiles: List<SoundProfile>,
    val diagnostics: AudioDiagnostics
)

@Composable
private fun AudioDiagnosticsCard(
    diagnostics: AudioDiagnostics,
    outputCount: Int,
    onTestAudio: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text("Device capabilities", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("Audio service: ${if (diagnostics.audioServiceAvailable) "available" else "unavailable"}")
            Text("Volume control: ${if (diagnostics.volumeFixed) "fixed by device policy" else "system volume control available"}")
            Text("Audio mode: ${audioModeLabel(diagnostics.audioMode)} Â· Ringer: ${ringerModeLabel(diagnostics.ringerMode)}")
            Text("Music playback active: ${if (diagnostics.musicActive) "yes" else "no"}")
            Text("Microphone permission for this app: ${if (diagnostics.microphonePermissionGranted) "granted" else "not granted"}")
            Text("Connected output devices: $outputCount Â· Output sample rate: ${diagnostics.outputSampleRate ?: "not exposed"}")
            Text(
                "Active audio-focus owner, all playback sessions, route forcing, volume lock, and per-app profiles are not exposed/supported here. Profiles are manual presets; Bluetooth commonly shares Media and Voice Call volume.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onTestAudio,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Test audio on system-selected output")
            }
        }
    }
}

private fun audioModeLabel(mode: Int): String = when (mode) {
    AudioManager.MODE_NORMAL -> "Normal"
    AudioManager.MODE_RINGTONE -> "Ringtone"
    AudioManager.MODE_IN_CALL -> "In call"
    AudioManager.MODE_IN_COMMUNICATION -> "In communication"
    else -> "Unknown ($mode)"
}

private fun ringerModeLabel(mode: Int): String = when (mode) {
    AudioManager.RINGER_MODE_NORMAL -> "Normal"
    AudioManager.RINGER_MODE_SILENT -> "Silent"
    AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
    else -> "Unknown ($mode)"
}

private fun appOpLabel(mode: Int?): String = when (mode) {
    AppOpsManager.MODE_ALLOWED -> "allowed"
    AppOpsManager.MODE_IGNORED -> "ignored"
    AppOpsManager.MODE_ERRORED -> "errored"
    AppOpsManager.MODE_DEFAULT -> "default"
    AppOpsManager.MODE_FOREGROUND -> "foreground"
    null -> "unavailable"
    else -> "mode $mode"
}
