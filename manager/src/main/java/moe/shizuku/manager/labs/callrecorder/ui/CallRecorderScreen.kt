package moe.shizuku.manager.labs.callrecorder.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import moe.shizuku.manager.labs.callrecorder.domain.model.AudioQualityPreset
import moe.shizuku.manager.labs.callrecorder.domain.model.AudioSourceOption
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDirection
import moe.shizuku.manager.labs.callrecorder.domain.model.CallRecordEntry
import moe.shizuku.manager.labs.callrecorder.domain.model.CompatibilityReport
import moe.shizuku.manager.labs.callrecorder.domain.model.DiagnosticLevel
import moe.shizuku.manager.labs.callrecorder.domain.model.FileNamingTemplate
import moe.shizuku.manager.labs.callrecorder.domain.model.PermissionItemStatus
import moe.shizuku.manager.labs.callrecorder.domain.model.PlaybackState
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingFormat
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingSettings
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingSortOrder
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingState
import moe.shizuku.manager.labs.callrecorder.domain.model.RetentionPolicy
import moe.shizuku.manager.labs.callrecorder.ui.components.AnimatedRecordingWaveform
import moe.shizuku.manager.labs.callrecorder.ui.components.AudioPlayerBar
import moe.shizuku.manager.labs.callrecorder.ui.components.DeleteRecordingDialog
import moe.shizuku.manager.labs.callrecorder.ui.components.DiagnosticBadge
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.bounceScale
import moe.shizuku.manager.labs.callrecorder.ui.components.LegalConsentDialog
import moe.shizuku.manager.labs.callrecorder.ui.components.RecordingDetailsDialog
import moe.shizuku.manager.labs.callrecorder.ui.components.RenameRecordingDialog
import moe.shizuku.manager.labs.callrecorder.ui.components.formatDuration
import moe.shizuku.manager.labs.callrecorder.ui.components.formatFileSize
import moe.shizuku.manager.labs.callrecorder.viewmodel.CallRecorderTab
import moe.shizuku.manager.labs.callrecorder.viewmodel.CallRecorderViewModel
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.compose.BouncyFilterChip
import moe.shizuku.manager.ui.compose.SlidingPillFilterChipRow
import moe.shizuku.manager.ui.compose.SlidingPillOption
import moe.shizuku.manager.ui.compose.SlidingPillTabBar
import moe.shizuku.manager.ui.theme.LabsTuningTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CallRecorderScreen(
    onBack: () -> Unit,
    bottomPadding: Dp = 0.dp,
    viewModel: CallRecorderViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val filteredRecordings by viewModel.filteredRecordings.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val compatibility by viewModel.compatibilityReport.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val availableBytes by viewModel.availableStorageBytes.collectAsStateWithLifecycle()
    val usedBytes by viewModel.usedStorageBytes.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val directionFilter by viewModel.directionFilter.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val controllerNotice by viewModel.controllerNotice.collectAsStateWithLifecycle()
    val showConsentDialog by viewModel.showConsentDialog.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var renameTarget by remember { mutableStateOf<CallRecordEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<CallRecordEntry?>(null) }
    var detailsTarget by remember { mutableStateOf<CallRecordEntry?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshEnvironment(activity)
    }

    // Re-check permissions & storage every time user returns to the screen
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshEnvironment(activity)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(snackbarMessage, controllerNotice) {
        val msg = snackbarMessage ?: controllerNotice
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val requestPerm: (String) -> Unit = { perm ->
        viewModel.markPermissionRequested(perm)
        permissionLauncher.launch(perm)
    }

    LabsTuningTheme {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            LabToolScaffold(
                title = "Call Recorder",
                onBack = onBack,
                bottomPadding = bottomPadding,
                actions = {
                    IconButton(onClick = { viewModel.refreshEnvironment(activity) }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh status")
                    }
                }
            ) { innerPadding ->
                SlidingPillTabBar(
                    items = CallRecorderTab.entries.map { tab ->
                        val icon = when (tab) {
                            CallRecorderTab.OVERVIEW -> Icons.Outlined.Dashboard
                            CallRecorderTab.HISTORY -> Icons.Outlined.History
                            CallRecorderTab.SETTINGS -> Icons.Outlined.Settings
                            CallRecorderTab.PRIVACY -> Icons.Outlined.PrivacyTip
                            CallRecorderTab.DIAGNOSTICS -> Icons.Outlined.Tune
                        }
                        SlidingPillOption(tab.label, icon)
                    },
                    selectedIndex = selectedTab.ordinal,
                    onTabSelected = { idx -> viewModel.selectTab(CallRecorderTab.entries[idx]) },
                    scrollable = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )

                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (selectedTab) {
                        CallRecorderTab.OVERVIEW -> DashboardTabContent(
                            recordingState = recordingState,
                            recordings = recordings,
                            permissions = permissions,
                            settings = settings,
                            compatibility = compatibility,
                            availableBytes = availableBytes,
                            usedBytes = usedBytes,
                            contentPadding = innerPadding,
                            onStart = { viewModel.startManualRecording() },
                            onTogglePause = { viewModel.togglePauseResume() },
                            onStop = { viewModel.stopRecording() },
                            onClearError = { viewModel.clearError() },
                            onRequestMicPermission = { requestPerm(Manifest.permission.RECORD_AUDIO) },
                            onOpenHistory = { viewModel.selectTab(CallRecorderTab.HISTORY) },
                            onOpenPrivacy = { viewModel.selectTab(CallRecorderTab.PRIVACY) },
                            onOpenDiagnostics = { viewModel.selectTab(CallRecorderTab.DIAGNOSTICS) },
                            onOpenConsent = { viewModel.requestConsentDialog() }
                        )

                        CallRecorderTab.HISTORY -> HistoryTabContent(
                            recordings = filteredRecordings,
                            allRecordings = recordings,
                            allCount = recordings.size,
                            searchQuery = searchQuery,
                            directionFilter = directionFilter,
                            sortOrder = sortOrder,
                            playback = playback,
                            contentPadding = innerPadding,
                            onSearchChange = { viewModel.setSearchQuery(it) },
                            onDirectionFilter = { viewModel.setDirectionFilter(it) },
                            onSortChange = { viewModel.setSortOrder(it) },
                            onPlayToggle = { viewModel.playerManager.togglePlay(it) },
                            onSeekTo = { viewModel.playerManager.seekTo(it) },
                            onClosePlayer = { viewModel.playerManager.stop() },
                            onRename = { renameTarget = it },
                            onDelete = { deleteTarget = it },
                            onDetails = { detailsTarget = it },
                            onShare = { entry ->
                                val shareIntent = viewModel.buildShareIntent(entry)
                                if (shareIntent != null) {
                                    context.startActivity(Intent.createChooser(shareIntent, "Share recording"))
                                }
                            },
                            onExport = { viewModel.exportRecording(it) }
                        )

                        CallRecorderTab.SETTINGS -> SettingsTabContent(
                            settings = settings,
                            hasPhoneState = permissions.firstOrNull { it.id == "phone_state" }?.isGranted == true,
                            contentPadding = innerPadding,
                            onUpdate = { viewModel.updateSettings(it) },
                            onRequestPhonePermission = { requestPerm(Manifest.permission.READ_PHONE_STATE) },
                            onCleanupNow = { viewModel.runCleanupNow() }
                        )

                        CallRecorderTab.PRIVACY -> PrivacyTabContent(
                            permissions = permissions,
                            consentAcknowledged = settings.consentAcknowledged,
                            contentPadding = innerPadding,
                            onRequestPermission = requestPerm,
                            onOpenAppSettings = { context.startActivity(viewModel.buildAppSettingsIntent()) },
                            onOpenConsent = { viewModel.requestConsentDialog() }
                        )

                        CallRecorderTab.DIAGNOSTICS -> DiagnosticsTabContent(
                            report = compatibility,
                            contentPadding = innerPadding
                        )
                    }
                }

                SnackbarHost(hostState = snackbarHostState)
            }
        }

        if (showConsentDialog) {
            LegalConsentDialog(
                onAccept = { viewModel.acceptConsent() },
                onDismiss = { viewModel.dismissConsentDialog() }
            )
        }
        renameTarget?.let { entry ->
            RenameRecordingDialog(
                entry = entry,
                onConfirm = { newTitle ->
                    viewModel.renameRecording(entry.id, newTitle)
                    renameTarget = null
                },
                onDismiss = { renameTarget = null }
            )
        }
        deleteTarget?.let { entry ->
            DeleteRecordingDialog(
                entry = entry,
                onConfirm = {
                    viewModel.deleteRecording(entry)
                    deleteTarget = null
                },
                onDismiss = { deleteTarget = null }
            )
        }
        detailsTarget?.let { entry ->
            RecordingDetailsDialog(
                entry = entry,
                onDismiss = { detailsTarget = null }
            )
        }
    }
}

@Composable
private fun DashboardTabContent(
    recordingState: RecordingState,
    recordings: List<CallRecordEntry>,
    permissions: List<PermissionItemStatus>,
    settings: RecordingSettings,
    compatibility: CompatibilityReport,
    availableBytes: Long,
    usedBytes: Long,
    contentPadding: PaddingValues,
    onStart: () -> Unit,
    onTogglePause: () -> Unit,
    onStop: () -> Unit,
    onClearError: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenConsent: () -> Unit
) {
    val micGranted = permissions.firstOrNull { it.id == "record_audio" }?.isGranted == true
    val shizukuReady = compatibility.shizukuRunning && compatibility.shizukuAuthorized
    val active = recordingState as? RecordingState.Recording
    val error = recordingState as? RecordingState.Error
    val lastRecording = recordings.firstOrNull()

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Hero Recording Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(
                    1.dp,
                    if (active != null && !active.isPaused) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (micGranted) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                            contentDescription = null,
                            tint = if (active != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = when {
                                active != null && active.isPaused -> "Paused"
                                active != null -> "Recording (${active.direction.displayName})"
                                recordingState is RecordingState.Starting -> "Starting..."
                                recordingState is RecordingState.Stopping -> "Saving..."
                                error != null -> "Attention needed"
                                else -> "Ready to record"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Text(
                        text = formatDuration(active?.elapsedMs ?: 0L),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = if (active != null && !active.isPaused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )

                    AnimatedRecordingWaveform(
                        amplitude = active?.amplitudeNormalized ?: 0f,
                        isActive = active != null,
                        isPaused = active?.isPaused == true
                    )

                    if (active != null) {
                        Text(
                            text = "${active.format.displayName} · ${active.audioSource.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = error != null) {
                        error?.let {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(it.message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    TextButton(onClick = onClearError) { Text("Dismiss") }
                                }
                            }
                        }
                    }

                    if (active == null) {
                        val startInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = {
                                when {
                                    !settings.consentAcknowledged -> onOpenConsent()
                                    !micGranted -> onRequestMicPermission()
                                    else -> onStart()
                                }
                            },
                            enabled = recordingState !is RecordingState.Starting && recordingState !is RecordingState.Stopping,
                            shape = CircleShape,
                            interactionSource = startInteraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .bounceScale(startInteraction)
                        ) {
                            Icon(Icons.Outlined.Mic, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    !settings.consentAcknowledged -> "Review Consent & Start"
                                    !micGranted -> "Grant Microphone & Record"
                                    else -> "Start Recording"
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        val pauseInteraction = remember { MutableInteractionSource() }
                        val stopInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onTogglePause,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, GlassPillDefaults.containerBorderColor()),
                                interactionSource = pauseInteraction,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .bounceScale(pauseInteraction)
                            ) {
                                Icon(
                                    if (active.isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (active.isPaused) "Resume" else "Pause")
                            }
                            Button(
                                onClick = onStop,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                shape = CircleShape,
                                interactionSource = stopInteraction,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .bounceScale(stopInteraction)
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Stop & Save")
                            }
                        }
                    }
                }
            }
        }

        // Honest status metrics row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile("Recordings", "${recordings.size}", Modifier.weight(1f), onOpenHistory)
                MetricTile("Used", formatFileSize(usedBytes), Modifier.weight(1f), onOpenHistory)
                MetricTile("Free", formatFileSize(availableBytes), Modifier.weight(1f), onOpenDiagnostics)
            }
        }

        // Readiness checklist card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Status & Readiness", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    StatusRow("Microphone permission", if (micGranted) DiagnosticLevel.SUPPORTED else DiagnosticLevel.ACTION_NEEDED)
                    StatusRow("Legal consent notice", if (settings.consentAcknowledged) DiagnosticLevel.SUPPORTED else DiagnosticLevel.ACTION_NEEDED)
                    StatusRow("Shizuku diagnostics", if (shizukuReady) DiagnosticLevel.SUPPORTED else DiagnosticLevel.BEST_EFFORT)
                    StatusRow("Two-sided cellular audio", compatibility.twoSidedCallAudioLevel)
                    Text(
                        "Local-only private storage. Shizuku does not bypass Android's CAPTURE_AUDIO_OUTPUT restriction for standard app processes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenPrivacy) { Text("Permissions & Privacy") }
                        TextButton(onClick = onOpenDiagnostics) { Text("Diagnostics") }
                    }
                }
            }
        }

        // Last recording card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Last Recording", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = onOpenHistory) { Text("View History") }
                    }
                    if (lastRecording == null) {
                        Text(
                            "No recordings yet. Tap Start Recording above to create your first local audio capture.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(lastRecording.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "${formatDuration(lastRecording.durationMs)} · ${formatFileSize(lastRecording.sizeBytes)} · ${lastRecording.format.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun StatusRow(label: String, level: DiagnosticLevel) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        DiagnosticBadge(level)
    }
}

@Composable
private fun HistoryTabContent(
    recordings: List<CallRecordEntry>,
    allRecordings: List<CallRecordEntry>,
    allCount: Int,
    searchQuery: String,
    directionFilter: CallDirection?,
    sortOrder: RecordingSortOrder,
    playback: PlaybackState,
    contentPadding: PaddingValues,
    onSearchChange: (String) -> Unit,
    onDirectionFilter: (CallDirection?) -> Unit,
    onSortChange: (RecordingSortOrder) -> Unit,
    onPlayToggle: (CallRecordEntry) -> Unit,
    onSeekTo: (Long) -> Unit,
    onClosePlayer: () -> Unit,
    onRename: (CallRecordEntry) -> Unit,
    onDelete: (CallRecordEntry) -> Unit,
    onDetails: (CallRecordEntry) -> Unit,
    onShare: (CallRecordEntry) -> Unit,
    onExport: (CallRecordEntry) -> Unit
) {
    var showSortMenu by remember { mutableStateOf(false) }
    val activeEntry = allRecordings.firstOrNull { it.id == playback.activeRecordingId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search recordings...") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val dirOptions = listOf<CallDirection?>(null) + CallDirection.entries
            SlidingPillFilterChipRow(
                chips = dirOptions.map { it?.displayName ?: "All" },
                selectedIndex = dirOptions.indexOf(directionFilter).coerceAtLeast(0),
                onChipSelected = { idx ->
                    val picked = dirOptions[idx]
                    onDirectionFilter(if (picked != null && directionFilter == picked) null else picked)
                },
                scrollable = true,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { showSortMenu = true }) {
                Text(sortOrder.displayName)
                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    RecordingSortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = { Text(order.displayName) },
                            onClick = {
                                onSortChange(order)
                                showSortMenu = false
                            }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        if (activeEntry != null) {
            AudioPlayerBar(
                entry = activeEntry,
                playback = playback,
                onTogglePlay = { onPlayToggle(activeEntry) },
                onSeekTo = onSeekTo,
                onClose = onClosePlayer
            )
            Spacer(Modifier.height(10.dp))
        }

        if (recordings.isEmpty()) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.AudioFile, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (allCount == 0) "No recordings yet" else "No matching recordings",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (allCount == 0) "Recordings stay private on your device and appear here after saving."
                        else "Try clearing the search query or direction filter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
            LazyColumn(
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(recordings, key = { it.id }) { entry ->
                    val isPlaying = playback.activeRecordingId == entry.id && playback.isPlaying
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = if (playback.activeRecordingId == entry.id) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                IconButton(onClick = { onPlayToggle(entry) }) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        entry.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${dateFmt.format(Date(entry.createdAtMs))} · ${formatDuration(entry.durationMs)} · ${formatFileSize(entry.sizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${entry.direction.displayName} · ${entry.format.extension.uppercase(Locale.US)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row {
                                    IconButton(onClick = { onDetails(entry) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Outlined.Info, contentDescription = "Details", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onRename(entry) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = "Rename", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onShare(entry) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Outlined.Share, contentDescription = "Share", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onExport(entry) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Outlined.FileDownload, contentDescription = "Export", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onDelete(entry) }, modifier = Modifier.size(36.dp)) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTabContent(
    settings: RecordingSettings,
    hasPhoneState: Boolean,
    contentPadding: PaddingValues,
    onUpdate: ((RecordingSettings) -> RecordingSettings) -> Unit,
    onRequestPhonePermission: () -> Unit,
    onCleanupNow: () -> Unit
) {
    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SettingsCard("Audio Format & Quality") {
                Text("Format", style = MaterialTheme.typography.labelLarge)
                val formats = RecordingFormat.entries
                SlidingPillFilterChipRow(
                    chips = formats.map { it.displayName },
                    selectedIndex = formats.indexOf(settings.format).coerceAtLeast(0),
                    onChipSelected = { idx -> onUpdate { it.copy(format = formats[idx]) } },
                    scrollable = true,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Text("Quality", style = MaterialTheme.typography.labelLarge)
                AudioQualityPreset.entries.forEach { preset ->
                    BouncyFilterChip(
                        selected = settings.quality == preset,
                        onClick = { onUpdate { it.copy(quality = preset) } },
                        label = { Text(preset.displayName) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            SettingsCard("Audio Source") {
                AudioSourceOption.entries.forEach { source ->
                    Surface(
                        onClick = { onUpdate { it.copy(audioSource = source) } },
                        shape = RoundedCornerShape(14.dp),
                        color = if (settings.audioSource == source) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (settings.audioSource == source) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(source.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                DiagnosticBadge(source.tier)
                            }
                            Text(source.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item {
            SettingsCard("Automatic Call Detection (Opt-In)") {
                ToggleRow(
                    title = "Enable auto-recording",
                    subtitle = if (hasPhoneState) "Uses ACTION_PHONE_STATE broadcasts" else "Requires READ_PHONE_STATE permission",
                    checked = settings.autoRecordEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && !hasPhoneState) {
                            onRequestPhonePermission()
                        } else {
                            onUpdate { it.copy(autoRecordEnabled = enabled) }
                        }
                    }
                )
                ToggleRow(
                    title = "Incoming calls",
                    subtitle = "Trigger when an incoming call connects",
                    checked = settings.detectIncoming,
                    enabled = settings.autoRecordEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(detectIncoming = v) } }
                )
                ToggleRow(
                    title = "Outgoing calls",
                    subtitle = "Trigger when an outgoing call starts",
                    checked = settings.detectOutgoing,
                    enabled = settings.autoRecordEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(detectOutgoing = v) } }
                )
                ToggleRow(
                    title = "Record unknown / redacted numbers",
                    subtitle = "Android often omits phone numbers without READ_CALL_LOG",
                    checked = settings.recordUnknownNumbers,
                    enabled = settings.autoRecordEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(recordUnknownNumbers = v) } }
                )
            }
        }

        item {
            SettingsCard("Storage & Retention") {
                Text("File naming", style = MaterialTheme.typography.labelLarge)
                val templates = FileNamingTemplate.entries
                SlidingPillFilterChipRow(
                    chips = templates.map { it.displayName },
                    selectedIndex = templates.indexOf(settings.namingTemplate).coerceAtLeast(0),
                    onChipSelected = { idx -> onUpdate { it.copy(namingTemplate = templates[idx]) } },
                    scrollable = true,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Text("Auto-delete policy", style = MaterialTheme.typography.labelLarge)
                val policies = RetentionPolicy.entries
                SlidingPillFilterChipRow(
                    chips = policies.map { it.displayName },
                    selectedIndex = policies.indexOf(settings.retentionPolicy).coerceAtLeast(0),
                    onChipSelected = { idx -> onUpdate { it.copy(retentionPolicy = policies[idx]) } },
                    scrollable = true,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                ToggleRow(
                    title = "Auto-cleanup on startup",
                    subtitle = "Remove recordings older than the retention policy",
                    checked = settings.autoCleanupOnStartup,
                    onCheckedChange = { v -> onUpdate { it.copy(autoCleanupOnStartup = v) } }
                )
                OutlinedButton(onClick = onCleanupNow) {
                    Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Run Cleanup Now")
                }
            }
        }
    }
}

@Composable
private fun PrivacyTabContent(
    permissions: List<PermissionItemStatus>,
    consentAcknowledged: Boolean,
    contentPadding: PaddingValues,
    onRequestPermission: (String) -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenConsent: () -> Unit
) {
    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Privacy Guarantees", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "• Stored strictly in app-private local storage.\n• No cloud uploads, no AI transcription, and no audio telemetry.\n• No hidden recording — ongoing notification is always shown.\n• Minimal permissions: no READ_CALL_LOG and no MANAGE_EXTERNAL_STORAGE.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            if (consentAcknowledged) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = if (consentAcknowledged) Color(0xFF16A34A) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            if (consentAcknowledged) "Legal consent notice acknowledged."
                            else "Legal consent acknowledgment required before recording.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenConsent) {
                            Text(if (consentAcknowledged) "Review" else "Accept")
                        }
                    }
                }
            }
        }

        items(permissions.filter { it.isApplicableOnDevice }, key = { it.id }) { item ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        DiagnosticBadge(
                            if (item.isGranted) DiagnosticLevel.SUPPORTED
                            else if (item.isMandatory) DiagnosticLevel.ACTION_NEEDED
                            else DiagnosticLevel.BEST_EFFORT
                        )
                    }
                    Text(
                        "${if (item.isMandatory) "Mandatory" else "Optional"} · Used by ${item.featureUsingIt}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(item.purpose, style = MaterialTheme.typography.bodySmall)
                    Text("If denied: ${item.denialBehaviour}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Revoke: ${item.howToRevoke}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!item.isGranted) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (item.androidPermission != null && !item.isPermanentlyDenied) {
                                Button(onClick = { onRequestPermission(item.androidPermission) }) {
                                    Text("Grant")
                                }
                            }
                            if (item.androidPermission != null) {
                                OutlinedButton(onClick = onOpenAppSettings) {
                                    Text("Open App Settings")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsTabContent(
    report: CompatibilityReport,
    contentPadding: PaddingValues
) {
    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${report.manufacturer} ${report.model}".trim().ifBlank { "Android Device" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Android ${report.androidRelease} · API ${report.apiLevel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(report.summary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        items(report.checks, key = { it.label }) { check ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(check.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        DiagnosticBadge(check.level)
                    }
                    Text(check.value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Text(check.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Known Limitations & Troubleshooting", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    report.limitations.forEach { limit ->
                        Text("• $limit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
