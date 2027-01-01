package moe.shizuku.manager.labs.audiofocus

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityBanner
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxSliderCard
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.ui.theme.OmniTokens

@OptIn(ExperimentalMaterial3Api::class)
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

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = ToolboxPalette.TextPrimary,
        checkedTrackColor = ToolboxPalette.SwitchOrange,
        uncheckedThumbColor = ToolboxPalette.TextSecondary,
        uncheckedTrackColor = ToolboxPalette.SwitchOff
    )

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    titleContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        "Mixed Audio & Focus",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    IconButton(onClick = { refresh() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            capability?.let { cap ->
                LabCapabilityBanner(
                    capability = cap,
                    actionLabel = "Grant Shizuku",
                    onAction = { LabOperationEngine.requestShizukuPermissionIfNeeded() }
                )
                Spacer(Modifier.height(10.dp))
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = ToolboxPalette.CardSurface,
                border = BorderStroke(1.dp, ToolboxPalette.Divider)
            ) {
                ToolboxSegmentedRow(
                    options = listOf("Focus", "Profiles", "Routing", "Mixer", "Logs"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    modifier = Modifier.padding(6.dp)
                )
            }
            Spacer(Modifier.height(12.dp))

            when (selectedTab) {
                0 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = ToolboxPalette.CardSurface,
                        border = BorderStroke(1.dp, ToolboxPalette.Divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                HexSocketBadge(
                                    icon = Icons.Outlined.GraphicEq,
                                    size = 44.dp,
                                    containerColor = ToolboxPalette.PlugActiveBlueGrey,
                                    contentColor = ToolboxPalette.TextPrimary,
                                    showSocketPins = true
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Audio Focus State",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ToolboxPalette.TextPrimary
                                    )
                                    Text(
                                        "Test focus gain, ducking & abandonment",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ToolboxPalette.TextSecondary
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFF78350F).copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.DoNotDisturbOn,
                                        contentDescription = null,
                                        tint = Color(0xFFFCD34D),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        focusState,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(0xFFFEF3C7)
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ToolboxPalette.ActivePillBg,
                                        contentColor = ToolboxPalette.ActivePillText
                                    ),
                                    onClick = { MixedAudioFocusManager.requestOmniAudioFocus(context, FocusGainType.GAIN) }
                                ) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Gain", fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                                    onClick = { MixedAudioFocusManager.requestOmniAudioFocus(context, FocusGainType.GAIN_TRANSIENT_MAY_DUCK) }
                                ) {
                                    Icon(Icons.Outlined.Waves, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Duck")
                                }
                                OutlinedButton(
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.SwitchOrange),
                                    onClick = { MixedAudioFocusManager.abandonOmniAudioFocus(context) }
                                ) {
                                    Icon(Icons.Outlined.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Abandon")
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = ToolboxPalette.CardSurface,
                        border = BorderStroke(1.dp, ToolboxPalette.Divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "Interruption Behavior",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ToolboxPalette.TextPrimary
                            )
                            HorizontalDivider(color = ToolboxPalette.Divider)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Pause,
                                    contentDescription = null,
                                    tint = ToolboxPalette.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        "Pause on interruption",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = ToolboxPalette.TextPrimary
                                    )
                                    Text(
                                        "Pause media when another app requests audio focus",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ToolboxPalette.TextSecondary
                                    )
                                }
                                Switch(
                                    checked = store.pauseOnInterruption,
                                    onCheckedChange = {
                                        store = MixedAudioFocusManager.updateStore(context) { s -> s.copy(pauseOnInterruption = it) }
                                    },
                                    colors = switchColors
                                )
                            }
                            HorizontalDivider(color = ToolboxPalette.Divider)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    tint = ToolboxPalette.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        "Resume after interruption",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = ToolboxPalette.TextPrimary
                                    )
                                    Text(
                                        "Automatically resume once other app releases focus",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ToolboxPalette.TextSecondary
                                    )
                                }
                                Switch(
                                    checked = store.resumeOnInterruption,
                                    onCheckedChange = {
                                        store = MixedAudioFocusManager.updateStore(context) { s -> s.copy(resumeOnInterruption = it) }
                                    },
                                    colors = switchColors
                                )
                            }
                        }
                    }

                    HowItWorksCard(
                        text = "Coordinates Android audio focus requests and AppOps TAKE_AUDIO_FOCUS overrides via Shizuku so multiple apps can play simultaneously without fighting for focus."
                    )

                    ToolboxTipRow(
                        text = "Use the Mixer tab to ignore TAKE_AUDIO_FOCUS for a specific package name or tune OmniShizuku internal mixer channel volumes."
                    )

                    Spacer(Modifier.height(bottomPadding + 16.dp))
                }
                1 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AudioFocusProfile.entries.forEach { profile ->
                        val active = store.activeProfile == profile
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (active) ToolboxPalette.CardSurfaceElevated else ToolboxPalette.CardSurface,
                            border = BorderStroke(
                                1.dp,
                                if (active) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    MixedAudioFocusManager.applyProfile(context, profile)
                                    store = MixedAudioFocusManager.loadStore(context)
                                }
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        profile.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ToolboxPalette.TextPrimary
                                    )
                                    if (active) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = ToolboxPalette.ActivePillBg
                                        ) {
                                            Text(
                                                "Active",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ToolboxPalette.ActivePillText,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    profile.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.TextSecondary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(bottomPadding + 16.dp))
                }
                2 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Detected Audio Output Devices (${outputDevices.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ToolboxPalette.TextPrimary
                    )
                    outputDevices.forEach { dev ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = ToolboxPalette.CardSurface,
                            border = BorderStroke(1.dp, ToolboxPalette.Divider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    dev.productName,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ToolboxPalette.TextPrimary
                                )
                                Text(
                                    "${dev.typeLabel} · Sample rates: ${dev.sampleRates.joinToString().ifBlank { "Auto" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.TextSecondary
                                )
                                Text(
                                    "Channels: ${dev.channelCounts.joinToString().ifBlank { "Auto" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ToolboxPalette.TextMuted
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(bottomPadding + 16.dp))
                }
                3 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = ToolboxPalette.CardSurface,
                        border = BorderStroke(1.dp, ToolboxPalette.Divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Concurrent Focus Override (AppOps)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ToolboxPalette.TextPrimary
                            )
                            Text(
                                "Stock Android does not expose independent volume sliders for arbitrary third-party apps. Via Shizuku/Root AppOps, you can prevent an app from stealing audio focus.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ToolboxPalette.TextSecondary
                            )
                            OutlinedTextField(
                                value = targetPackage,
                                onValueChange = { targetPackage = it },
                                label = { Text("Target package (e.g. com.spotify.music)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = ToolboxPalette.TextPrimary,
                                    unfocusedTextColor = ToolboxPalette.TextPrimary,
                                    focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
                                    unfocusedBorderColor = ToolboxPalette.Divider,
                                    focusedLabelColor = ToolboxPalette.BannerText,
                                    unfocusedLabelColor = ToolboxPalette.TextSecondary,
                                    cursorColor = ToolboxPalette.SwitchOrange,
                                    focusedContainerColor = ToolboxPalette.CardSurfaceElevated,
                                    unfocusedContainerColor = ToolboxPalette.SocketHoleDark
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ToolboxPalette.ActivePillBg,
                                        contentColor = ToolboxPalette.ActivePillText
                                    ),
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        scope.launch {
                                            val res = MixedAudioFocusManager.setAppTakeAudioFocusAllowed(context, targetPackage.trim(), false)
                                            val msg = when (res) {
                                                is LabOperationResult.Success -> res.message
                                                is LabOperationResult.Failure -> res.message
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Text("Allow Concurrent", fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        scope.launch {
                                            val res = MixedAudioFocusManager.setAppTakeAudioFocusAllowed(context, targetPackage.trim(), true)
                                            val msg = when (res) {
                                                is LabOperationResult.Success -> res.message
                                                is LabOperationResult.Failure -> res.message
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Text("Restore Default")
                                }
                            }
                        }
                    }

                    Text(
                        "Internal Mixer Channels",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ToolboxPalette.TextPrimary
                    )
                    store.mixerChannels.forEach { ch ->
                        ToolboxSliderCard(
                            label = ch.name,
                            valueText = "${(ch.volume * 100).toInt()}%",
                            value = ch.volume,
                            valueRange = 0f..1f,
                            onValueChange = { v ->
                                store = MixedAudioFocusManager.updateStore(context) { s ->
                                    s.copy(mixerChannels = s.mixerChannels.map { if (it.id == ch.id) it.copy(volume = v) else it })
                                }
                            }
                        )
                    }
                    Spacer(Modifier.height(bottomPadding + 16.dp))
                }
                4 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Active Playback Sessions (${activeSessions.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ToolboxPalette.TextPrimary
                    )
                    if (activeSessions.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = ToolboxPalette.CardSurface,
                            border = BorderStroke(1.dp, ToolboxPalette.Divider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "No active audio playback sessions detected.",
                                color = ToolboxPalette.TextMuted,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        activeSessions.forEach { sess ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = ToolboxPalette.CardSurface,
                                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        sess.packageName ?: "UID ${sess.clientUid}",
                                        fontWeight = FontWeight.SemiBold,
                                        color = ToolboxPalette.TextPrimary
                                    )
                                    Text(
                                        "${sess.usageLabel} · ${sess.contentTypeLabel} · ${sess.playerState}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ToolboxPalette.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Audio Focus Event Log",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ToolboxPalette.TextPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = ToolboxPalette.CardSurface,
                        border = BorderStroke(1.dp, ToolboxPalette.Divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (focusEvents.isEmpty()) {
                                Text(
                                    "No focus events recorded in this session.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.TextMuted
                                )
                            } else {
                                focusEvents.forEach { ev ->
                                    Text(
                                        ev,
                                        style = OmniTokens.terminalTypography(),
                                        color = ToolboxPalette.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(bottomPadding + 16.dp))
                }
            }
        }
    }
}
