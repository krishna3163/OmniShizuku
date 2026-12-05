package moe.shizuku.manager.callrecorder

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import moe.shizuku.manager.utils.ShizukuStateMachine
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallRecorderScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { CallRecorderPrefs.prefs(context) }

    var recordIncoming by remember { mutableStateOf(prefs.getBoolean(CallRecorderPrefs.KEY_RECORD_INCOMING, true)) }
    var recordOutgoing by remember { mutableStateOf(prefs.getBoolean(CallRecorderPrefs.KEY_RECORD_OUTGOING, true)) }
    var recordContacts by remember { mutableStateOf(prefs.getBoolean(CallRecorderPrefs.KEY_RECORD_CONTACTS, true)) }
    var recordUnknown by remember { mutableStateOf(prefs.getBoolean(CallRecorderPrefs.KEY_RECORD_UNKNOWN, true)) }
    var floatingButton by remember { mutableStateOf(prefs.getBoolean(CallRecorderPrefs.KEY_FLOATING_BUTTON, true)) }
    var silentMode by remember { mutableStateOf(prefs.getBoolean(CallRecorderPrefs.KEY_SILENT_MODE, true)) }
    var autoRecord by remember {
        mutableStateOf(prefs.getBoolean(CallRecorderPrefs.KEY_AUTO_RECORD, false))
    }
    var format by remember {
        mutableStateOf(CallRecorderPrefs.format(context))
    }

    var showInfoDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    // A phone-state broadcast can arrive in a process this screen has not run in, so the stored
    // settings are what the holder is filled from rather than the other way round.
    LaunchedEffect(Unit) { CallRecorderPrefs.syncStateHolder(context) }

    /** Permissions auto-recording needs that are not granted yet. */
    fun missingAutoRecordPermissions(): Array<String> {
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_PHONE_STATE)
            if (recordContacts) add(Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        return needed
            .filter {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
            .toTypedArray()
    }

    val recordingsDir = remember { CallRecorderPrefs.recordingsDir(context) }
    var files by remember { mutableStateOf(recordingsDir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()) }
    var isRecording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var playingPath by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    fun refreshFiles() {
        files = recordingsDir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    LaunchedEffect(RecordingStateHolder.sessionState.value) {
        refreshFiles()
    }

    fun stopRecording() {
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        isRecording = false
        refreshFiles()
    }

    fun startRecording() {
        val outFile = CallRecorderPrefs.createOutputFile(context, format)
        val started = CallRecorderPrefs.startMediaRecorder(context, outFile, format)
        if (started != null) {
            recorder = started
            isRecording = true
        } else {
            runCatching { outFile.delete() }
            Toast.makeText(context, "Could not start recording", Toast.LENGTH_SHORT).show()
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording()
        else Toast.makeText(context, "Microphone permission required", Toast.LENGTH_SHORT).show()
    }

    val autoRecordPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.isNotEmpty() && granted.values.any { !it }) {
            Toast.makeText(
                context,
                "Auto-recording needs phone and microphone access",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.release() }
            runCatching { player?.release() }
        }
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text("Disclaimer & Info") },
            text = {
                Text(
                    "OmniShizuku Call Recorder records audio locally on your device without external announcements. " +
                        "Please ensure you comply with local call-recording laws in your region. " +
                        "Save location: ${recordingsDir.absolutePath}"
                )
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("OK") }
            }
        )
    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("Call Recorder Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingToggleRow("Auto-record calls", autoRecord) { enabled ->
                        autoRecord = enabled
                        prefs.edit().putBoolean(CallRecorderPrefs.KEY_AUTO_RECORD, enabled).apply()
                        CallRecorderPrefs.syncStateHolder(context)
                        if (enabled) {
                            val missing = missingAutoRecordPermissions()
                            if (missing.isNotEmpty()) autoRecordPermLauncher.launch(missing)
                        }
                    }
                    Text(
                        "Records calls on their own while Shizuku is running. " +
                            "The toggles below decide which calls.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SettingToggleRow("Incoming Calls", recordIncoming) {
                        recordIncoming = it
                        prefs.edit().putBoolean(CallRecorderPrefs.KEY_RECORD_INCOMING, it).apply()
                        CallRecorderPrefs.syncStateHolder(context)
                    }
                    SettingToggleRow("Outgoing Calls", recordOutgoing) {
                        recordOutgoing = it
                        prefs.edit().putBoolean(CallRecorderPrefs.KEY_RECORD_OUTGOING, it).apply()
                        CallRecorderPrefs.syncStateHolder(context)
                    }
                    SettingToggleRow("Contacts", recordContacts) {
                        recordContacts = it
                        prefs.edit().putBoolean(CallRecorderPrefs.KEY_RECORD_CONTACTS, it).apply()
                        CallRecorderPrefs.syncStateHolder(context)
                    }
                    SettingToggleRow("Unknown Numbers", recordUnknown) {
                        recordUnknown = it
                        prefs.edit().putBoolean(CallRecorderPrefs.KEY_RECORD_UNKNOWN, it).apply()
                        CallRecorderPrefs.syncStateHolder(context)
                    }
                    SettingToggleRow("Floating Call Button", floatingButton) {
                        floatingButton = it
                        prefs.edit().putBoolean("floating_button", it).apply()
                    }
                    SettingToggleRow("Silent (No Announcement)", silentMode) {
                        silentMode = it
                        prefs.edit().putBoolean("silent_mode", it).apply()
                    }
                    Text("Recording Format", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CallRecorderFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = format == fmt,
                                onClick = {
                                    format = fmt
                                    prefs.edit().putString(CallRecorderPrefs.KEY_FORMAT, fmt.name).apply()
                                },
                                label = { Text(fmt.ext.uppercase()) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) { Text("Done") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Call Recorder") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showInfoDialog = true }) {
                        Icon(Icons.Outlined.Info, contentDescription = "Disclaimer")
                    }
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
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
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isRecording) "Recording (${format.ext.uppercase()})..." else "Ready (${format.label})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Shizuku: ${if (ShizukuStateMachine.isRunning()) "Active" else "Inactive"} · " +
                                "${files.size} recordings" +
                                if (autoRecord) " · Auto-record on" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            if (isRecording) {
                                stopRecording()
                            } else if (ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                            ) {
                                startRecording()
                            } else {
                                permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    ) {
                        Icon(
                            if (isRecording) Icons.Outlined.Stop else Icons.Outlined.Mic,
                            contentDescription = null
                        )
                        Spacer(Modifier.padding(4.dp))
                        Text(if (isRecording) "Stop" else "Record")
                    }
                }
            }

            if (files.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No recordings yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomPadding + 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(files, key = { it.absolutePath }) { file ->
                        val isPlaying = playingPath == file.absolutePath
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            ListItem(
                                headlineContent = { Text(file.name) },
                                supportingContent = { Text("${file.length() / 1024} KB") },
                                trailingContent = {
                                    Row {
                                        IconButton(onClick = {
                                            if (isPlaying) {
                                                runCatching { player?.stop(); player?.release() }
                                                player = null
                                                playingPath = null
                                            } else {
                                                runCatching { player?.release() }
                                                val mp = MediaPlayer().apply {
                                                    setDataSource(file.absolutePath)
                                                    prepare()
                                                    start()
                                                    setOnCompletionListener { playingPath = null }
                                                }
                                                player = mp
                                                playingPath = file.absolutePath
                                            }
                                        }) {
                                            Icon(
                                                if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                                contentDescription = if (isPlaying) "Stop" else "Play"
                                            )
                                        }
                                        IconButton(onClick = {
                                            if (isPlaying) {
                                                runCatching { player?.stop(); player?.release() }
                                                player = null
                                                playingPath = null
                                            }
                                            file.delete()
                                            refreshFiles()
                                        }) {
                                            Icon(Icons.Outlined.Delete, contentDescription = "Delete")
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
