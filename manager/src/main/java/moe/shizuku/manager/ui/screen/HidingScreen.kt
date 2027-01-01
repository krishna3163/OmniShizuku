package moe.shizuku.manager.ui.screen

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.provider.Settings
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxActions
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.manage.Hiding
import moe.shizuku.manager.manage.HidingGrants
import moe.shizuku.manager.manage.Signal
import moe.shizuku.manager.service.HidingWatchService
import moe.shizuku.manager.ui.Detail
import moe.shizuku.manager.ui.component.ExpressiveSwitch
import moe.shizuku.manager.ui.component.FeaturePlateIcon
import moe.shizuku.manager.ui.component.ScrollToTopButton
import moe.shizuku.manager.ui.component.SegmentedCard
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.utils.EnvironmentUtils

/**
 * One mode, and the three things worth knowing about it from here.
 *
 * What is not here is the state of the hiding itself. Whether a setting is being lied about right
 * now is a question about the app in the foreground, answered and un-answered as apps come and go,
 * and a row that said "hidden" from the last read would be wrong within the second. The one state
 * this screen is the right place for is the mode's own switch, which nothing else moves.
 */
private data class ModeRow(
    val signal: Signal,
    val enabled: Boolean,
    val listed: Int,
    /**
     * Whether applying this mode would take the shell that applies it down with it, which is what
     * hiding USB or wireless debugging does while Shizuku is running over that same wire.
     */
    val carriesSession: Boolean
)

private enum class ReportedState(val labelRes: Int) {
    ENABLED(R.string.hiding_scan_enabled),
    DISABLED(R.string.hiding_scan_disabled),
    LIMITED(R.string.hiding_scan_limited),
    UNKNOWN(R.string.hiding_scan_unknown)
}

private data class EnvironmentReading(
    val labelRes: Int,
    val state: ReportedState,
    val sourceRes: Int
)

private data class CompatibilityRow(
    val labelRes: Int,
    val androidApiRes: Int,
    val shizukuRes: Int,
    val adbRes: Int,
    val rootRes: Int
)

private data class GraceAppRow(
    val packageName: String,
    val label: String,
    val customGraceSeconds: Int?
)

private data class HidingOverviewSnapshot(
    val restartOnOpen: Boolean,
    val gracePeriodSeconds: Int,
    val countdownNotification: Boolean,
    val canScheduleExactAlarms: Boolean,
    val modes: List<ModeRow>,
    val environment: List<EnvironmentReading>,
    val appsWithRules: Int,
    val listedApps: List<GraceAppRow>
)

private val gracePresetsSeconds = listOf(0, 15, 30, 60, 120, 300, 600)

@Composable
private fun formatGraceDuration(seconds: Int): String = when {
    seconds <= 0 -> stringResource(R.string.hiding_grace_off)
    seconds == 60 -> stringResource(R.string.hiding_grace_one_minute)
    seconds % 60 == 0 -> stringResource(R.string.hiding_grace_minutes, seconds / 60)
    else -> stringResource(R.string.hiding_grace_seconds, seconds)
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

private val compatibilityRows = listOf(
    CompatibilityRow(
        R.string.hiding_matrix_settings,
        R.string.hiding_matrix_read_only,
        R.string.hiding_matrix_not_used,
        R.string.hiding_matrix_not_used,
        R.string.hiding_matrix_not_used
    ),
    CompatibilityRow(
        R.string.hiding_matrix_root_signal,
        R.string.hiding_matrix_limited,
        R.string.hiding_matrix_not_used,
        R.string.hiding_matrix_not_used,
        R.string.hiding_matrix_capability_check
    ),
    CompatibilityRow(
        R.string.hiding_matrix_limited_signals,
        R.string.hiding_matrix_limited,
        R.string.hiding_matrix_not_checked,
        R.string.hiding_matrix_not_checked,
        R.string.hiding_matrix_not_checked
    )
)

private fun readEnvironment(context: Context): List<EnvironmentReading> {
    val resolver = context.contentResolver

    fun globalEnabled(key: String): ReportedState =
        runCatching { Settings.Global.getInt(resolver, key, -1) }
            .getOrNull()
            ?.let { if (it == 1) ReportedState.ENABLED else if (it == 0) ReportedState.DISABLED else ReportedState.UNKNOWN }
            ?: ReportedState.UNKNOWN

    fun secureEnabled(key: String): ReportedState =
        runCatching { Settings.Secure.getInt(resolver, key, -1) }
            .getOrNull()
            ?.let { if (it == 1) ReportedState.ENABLED else if (it == 0) ReportedState.DISABLED else ReportedState.UNKNOWN }
            ?: ReportedState.UNKNOWN

    val privateDns = runCatching {
        Settings.Global.getString(resolver, "private_dns_mode")
    }.getOrNull()
    val connectivity = context.getSystemService(ConnectivityManager::class.java)
    val networkCapabilities = runCatching {
        connectivity?.let { manager -> manager.activeNetwork?.let(manager::getNetworkCapabilities) }
    }.getOrNull()
    val vpnState = networkCapabilities?.let {
        if (it.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) {
            ReportedState.ENABLED
        } else {
            ReportedState.DISABLED
        }
    } ?: ReportedState.UNKNOWN
    val proxyState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        runCatching {
            if (connectivity?.defaultProxy == null) ReportedState.DISABLED else ReportedState.ENABLED
        }.getOrDefault(ReportedState.UNKNOWN)
    } else {
        ReportedState.LIMITED
    }

    return listOf(
        EnvironmentReading(
            R.string.hiding_signal_developer_options,
            globalEnabled(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED),
            R.string.hiding_scan_source_settings
        ),
        EnvironmentReading(
            R.string.hiding_signal_usb_debugging,
            globalEnabled(Settings.Global.ADB_ENABLED),
            R.string.hiding_scan_source_settings
        ),
        EnvironmentReading(
            R.string.hiding_signal_wireless_debugging,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                globalEnabled("adb_wifi_enabled")
            } else {
                ReportedState.LIMITED
            },
            R.string.hiding_scan_source_settings
        ),
        EnvironmentReading(
            R.string.hiding_signal_accessibility,
            secureEnabled(Settings.Secure.ACCESSIBILITY_ENABLED),
            R.string.hiding_scan_source_settings
        ),
        EnvironmentReading(
            R.string.hiding_signal_private_dns,
            when (privateDns) {
                "off" -> ReportedState.DISABLED
                "opportunistic", "hostname" -> ReportedState.ENABLED
                else -> ReportedState.UNKNOWN
            },
            R.string.hiding_scan_source_settings
        ),
        EnvironmentReading(
            R.string.hiding_signal_vpn,
            vpnState,
            R.string.hiding_scan_source_connectivity
        ),
        EnvironmentReading(
            R.string.hiding_scan_proxy,
            proxyState,
            R.string.hiding_scan_source_connectivity
        ),
        EnvironmentReading(
            R.string.hiding_scan_root,
            runCatching {
                if (EnvironmentUtils.isRooted()) ReportedState.ENABLED else ReportedState.DISABLED
            }.getOrDefault(ReportedState.UNKNOWN),
            R.string.hiding_scan_source_root_check
        ),
        EnvironmentReading(
            R.string.hiding_scan_mock_location,
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                secureEnabled("mock_location")
            } else {
                ReportedState.LIMITED
            },
            R.string.hiding_scan_source_platform_limit
        ),
        EnvironmentReading(
            R.string.hiding_scan_bootloader,
            ReportedState.LIMITED,
            R.string.hiding_scan_source_platform_limit
        ),
        EnvironmentReading(
            R.string.hiding_scan_emulator,
            ReportedState.LIMITED,
            R.string.hiding_scan_source_platform_limit
        )
    )
}

/**
 * All of hiding on one screen: the modes, whether each is on, and what each covers.
 *
 * Six of these were six tiles in the grid and six screens behind them, each a list with a switch
 * per app over a different setting. That is the right screen for working one mode out, and the
 * wrong one for the question a person actually arrives with - what is hiding, and is it on - which
 * took six screens to answer and could not be answered at all while the settings were being
 * flipped. So the modes are listed here with their own switches, and each row is still the way
 * into its list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HidingScreen(
    bottomPadding: Dp,
    onBack: () -> Unit,
    onOpenDetail: (Detail) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var rows by remember { mutableStateOf<List<ModeRow>>(emptyList()) }
    var environment by remember { mutableStateOf<List<EnvironmentReading>>(emptyList()) }
    var appsWithRules by remember { mutableIntStateOf(0) }
    var restartOnOpen by remember { mutableStateOf(false) }
    var gracePeriodSeconds by remember { mutableIntStateOf(Hiding.DEFAULT_GRACE_SECONDS) }
    var countdownNotification by remember { mutableStateOf(true) }
    var canScheduleExactAlarms by remember { mutableStateOf(true) }
    var listedApps by remember { mutableStateOf<List<GraceAppRow>>(emptyList()) }
    var showGraceDialog by remember { mutableStateOf(false) }
    var editingAppGrace by remember { mutableStateOf<GraceAppRow?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    // Read whenever this screen is come back to. The switches here are not the only place a mode
    // is turned off - its own list has one in its header - so coming back is exactly when the two
    // are about to be compared.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }

    LaunchedEffect(refresh) {
        val loaded = withContext(Dispatchers.IO) {
            // The first screen most people reach hiding from, so the two grants it needs are asked
            // for here and not left to a settings page somebody has to go and find. Nothing is
            // shown for it: there is no decision in it.
            HidingGrants.ensureQuietly()

            val restart = Hiding.isRestartOnOpenEnabled()
            val grace = Hiding.getGracePeriodSeconds()
            val countdown = Hiding.isCountdownNotificationEnabled()
            val exactAlarms = Hiding.canScheduleExactAlarms(context)
            val mapped = Signal.entries.map { signal ->
                ModeRow(
                    signal = signal,
                    enabled = Hiding.isSignalEnabled(signal),
                    listed = Hiding.appsFor(signal).size,
                    carriesSession = Hiding.carriesSession(signal)
                )
            }
            val uniquePackages = Signal.entries.flatMap(Hiding::appsFor).toSet()
            val pm = context.packageManager
            val appRows = uniquePackages.map { pkg ->
                val label = runCatching {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                }.getOrDefault(pkg)
                GraceAppRow(
                    packageName = pkg,
                    label = label,
                    customGraceSeconds = Hiding.getPerAppGraceSeconds(pkg)
                )
            }.sortedBy { it.label.lowercase() }
            HidingOverviewSnapshot(
                restartOnOpen = restart,
                gracePeriodSeconds = grace,
                countdownNotification = countdown,
                canScheduleExactAlarms = exactAlarms,
                modes = mapped,
                environment = readEnvironment(context),
                appsWithRules = uniquePackages.size,
                listedApps = appRows
            )
        }
        restartOnOpen = loaded.restartOnOpen
        gracePeriodSeconds = loaded.gracePeriodSeconds
        countdownNotification = loaded.countdownNotification
        canScheduleExactAlarms = loaded.canScheduleExactAlarms
        rows = loaded.modes
        environment = loaded.environment
        appsWithRules = loaded.appsWithRules
        listedApps = loaded.listedApps
    }

    /**
     * Flips one mode, then reads it back.
     *
     * The switch moves with the tap and the read is what settles it, the same trade the lists make:
     * a mode switched on for a phone whose shell is not up hides nothing, and the read is what puts
     * the switch back where it belongs rather than showing what did not happen.
     */
    fun setEnabled(signal: Signal, enabled: Boolean) {
        rows = rows.map { row -> if (row.signal == signal) row.copy(enabled = enabled) else row }

        scope.launch {
            withContext(Dispatchers.IO) {
                Hiding.setSignalEnabled(signal, enabled)
                // The watch starts and stops with the modes, so it is told to look again: turning
                // the last one off leaves it nothing to do.
                HidingWatchService.refresh(context)
            }
            refresh++
        }
    }

    var showInfoDialog by remember { mutableStateOf(false) }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text(stringResource(R.string.tab_hiding)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(stringResource(R.string.labs_hiding_screen_desc))
                    Text(
                        text = stringResource(R.string.hiding_scan_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = stringResource(
                            R.string.hiding_scan_overview,
                            appsWithRules,
                            rows.count { it.enabled && it.listed > 0 }
                        ),
                        style = MaterialTheme.typography.labelMedium
                    )
                    environment.forEach { reading ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(reading.labelRes),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = stringResource(reading.sourceRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = stringResource(reading.state.labelRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.hiding_matrix_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    compatibilityRows.forEach { matrix ->
                        Text(
                            text = "${stringResource(matrix.labelRes)}: " + stringResource(
                                R.string.hiding_matrix_row,
                                stringResource(R.string.hiding_matrix_android_api),
                                stringResource(matrix.androidApiRes),
                                stringResource(R.string.hiding_matrix_shizuku),
                                stringResource(matrix.shizukuRes),
                                stringResource(R.string.hiding_matrix_adb),
                                stringResource(matrix.adbRes),
                                stringResource(R.string.hiding_matrix_backend_root),
                                stringResource(matrix.rootRes)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        )
    }

    if (showGraceDialog) {
        AlertDialog(
            onDismissRequest = { showGraceDialog = false },
            title = { Text(stringResource(R.string.hiding_grace_period)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    gracePresetsSeconds.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    gracePeriodSeconds = preset
                                    showGraceDialog = false
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            Hiding.setGracePeriodSeconds(preset)
                                        }
                                        refresh++
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = gracePeriodSeconds == preset,
                                onClick = {
                                    gracePeriodSeconds = preset
                                    showGraceDialog = false
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            Hiding.setGracePeriodSeconds(preset)
                                        }
                                        refresh++
                                    }
                                }
                            )
                            Text(
                                text = formatGraceDuration(preset),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGraceDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    editingAppGrace?.let { app ->
        val defaultLabel = formatGraceDuration(gracePeriodSeconds)
        AlertDialog(
            onDismissRequest = { editingAppGrace = null },
            title = { Text(app.label) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editingAppGrace = null
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        Hiding.setPerAppGraceSeconds(app.packageName, null)
                                    }
                                    refresh++
                                }
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = app.customGraceSeconds == null,
                            onClick = {
                                editingAppGrace = null
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        Hiding.setPerAppGraceSeconds(app.packageName, null)
                                    }
                                    refresh++
                                }
                            }
                        )
                        Text(
                            text = stringResource(R.string.hiding_grace_use_default, defaultLabel),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    gracePresetsSeconds.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingAppGrace = null
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            Hiding.setPerAppGraceSeconds(app.packageName, preset)
                                        }
                                        refresh++
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = app.customGraceSeconds == preset,
                                onClick = {
                                    editingAppGrace = null
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            Hiding.setPerAppGraceSeconds(app.packageName, preset)
                                        }
                                        refresh++
                                    }
                                }
                            )
                            Text(
                                text = formatGraceDuration(preset),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingAppGrace = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    var favorites by remember { mutableStateOf(ToolboxActions.loadFavorites(context)) }
    val isFav = "hiding" in favorites

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxPalette.BgCanvas)
    ) {
        // Minimal newui.zip Top Bar (Back, Info, Star)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ToolboxPalette.TextPrimary)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { showInfoDialog = true }) {
                Icon(Icons.Outlined.Info, contentDescription = "Info", tint = ToolboxPalette.TextSecondary)
            }
            IconButton(onClick = { favorites = ToolboxActions.toggleFavorite(context, "hiding") }) {
                Icon(
                    imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (isFav) ToolboxPalette.AmberTint else ToolboxPalette.TextSecondary,
                )
            }
        }

        // newui.zip Socket Plug-In Hero Card + Title
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(ToolboxPalette.SocketStripBg.copy(alpha = 0.55f)),
            ) {
                val cordColor = ToolboxPalette.ActivePillBg
                val stripColor = ToolboxPalette.SocketStripBg.copy(alpha = 0.85f)
                val holeColor = ToolboxPalette.SocketHoleDark
                val pinDotColor = ToolboxPalette.TextSecondary.copy(alpha = 0.7f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cy = size.height / 2f
                    val leftX = size.width * 0.25f
                    val rightX = size.width * 0.72f
                    val cord = Path().apply {
                        moveTo(0f, size.height)
                        cubicTo(size.width * 0.08f, size.height * 0.78f, size.width * 0.12f, cy, leftX, cy)
                    }
                    drawPath(
                        path = cord,
                        color = cordColor,
                        style = Stroke(width = 10f, cap = StrokeCap.Round),
                    )
                    drawRoundRect(
                        color = stripColor,
                        topLeft = Offset(rightX - 80f, cy - 68f),
                        size = Size(160f, 136f),
                        cornerRadius = CornerRadius(34f, 34f),
                    )
                    drawCircle(holeColor, radius = 44f, center = Offset(rightX, cy))
                    drawCircle(pinDotColor, radius = 6.5f, center = Offset(rightX - 16f, cy - 6f))
                    drawCircle(pinDotColor, radius = 6.5f, center = Offset(rightX + 16f, cy - 6f))
                    drawCircle(pinDotColor, radius = 7.5f, center = Offset(rightX, cy + 12f))
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 56.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    HexSocketBadge(
                        icon = Icons.Outlined.VisibilityOff,
                        size = 52.dp,
                        containerColor = ToolboxPalette.ActivePillBg,
                        contentColor = ToolboxPalette.ActivePillText,
                    )
                }
            }
            Column {
                Text(
                    text = stringResource(R.string.tab_hiding),
                    color = ToolboxPalette.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = "Temporarily hide Developer, USB, Accessibility, DNS and VPN signals from selected apps",
                    color = ToolboxPalette.TextSecondary,
                    fontSize = 12.5.sp,
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 4.dp,
                    end = 16.dp,
                    bottom = bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {

            items(rows, key = { it.signal.name }) { row ->
                // The icon and the route both come from the feature the signal belongs to, which
                // is where the two are decided; a signal with no feature has no list to open.
                val feature = AppToggleFeature.entries.firstOrNull { it.signal == row.signal }

                SegmentedCard {
                    ListItem(
                        modifier = Modifier.clickable(enabled = feature != null) {
                            feature?.let { Detail.of(it) }?.let(onOpenDetail)
                        },
                        leadingContent = {
                            feature?.let { toggle -> FeaturePlateIcon(toggle.icon) }
                        },
                        headlineContent = { Text(stringResource(row.signal.labelRes)) },
                        supportingContent = {
                            Column {
                                // The mode's own answer while it is off, and what it covers while
                                // it is on. The count is of the apps that name it, which is what
                                // the list behind the row is made of.
                                Text(
                                    text = if (row.enabled) {
                                        stringResource(R.string.hiding_hidden_count, row.listed)
                                    } else {
                                        stringResource(R.string.hiding_gate_disabled)
                                    }
                                )

                                // Said here as well as on the list, because a switch that turns a
                                // mode on and appears to do nothing is the one thing this screen
                                // must not do: over this wire there is nothing it can do.
                                if (row.carriesSession) {
                                    Text(
                                        text = stringResource(
                                            if (row.signal == Signal.WIRELESS_DEBUGGING) {
                                                R.string.hiding_carries_session_wireless
                                            } else {
                                                R.string.hiding_carries_session_usb
                                            }
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        },
                        trailingContent = {
                            ExpressiveSwitch(
                                checked = row.enabled,
                                onCheckedChange = { setEnabled(row.signal, it) }
                            )
                        }
                    )
                }
            }

                item {
                    SegmentedCard {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ListItem(
                                leadingContent = {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                headlineContent = { Text(stringResource(R.string.hiding_restart_on_open)) },
                                supportingContent = {
                                    Text(stringResource(R.string.hiding_restart_on_open_summary))
                                },
                                trailingContent = {
                                    ExpressiveSwitch(
                                        checked = restartOnOpen,
                                        onCheckedChange = { checked ->
                                            restartOnOpen = checked
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    Hiding.setRestartOnOpen(checked)
                                                }
                                                refresh++
                                            }
                                        }
                                    )
                                }
                            )

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )

                            ListItem(
                                modifier = Modifier.clickable { showGraceDialog = true },
                                leadingContent = {
                                    Icon(
                                        imageVector = Icons.Outlined.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                headlineContent = { Text(stringResource(R.string.hiding_grace_period)) },
                                supportingContent = {
                                    val durationLabel = formatGraceDuration(gracePeriodSeconds)
                                    Text(
                                        text = if (gracePeriodSeconds <= 0) {
                                            stringResource(R.string.hiding_grace_period_off_summary)
                                        } else {
                                            stringResource(R.string.hiding_grace_period_summary, durationLabel)
                                        }
                                    )
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canScheduleExactAlarms) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )

                                ListItem(
                                    modifier = Modifier.clickable { openExactAlarmSettings(context) },
                                    leadingContent = {
                                        Icon(
                                            imageVector = Icons.Outlined.Info,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    headlineContent = {
                                        Text(
                                            text = stringResource(R.string.hiding_exact_alarm_prompt),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    trailingContent = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                )
                            }

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )

                            ListItem(
                                leadingContent = {
                                    Icon(
                                        imageVector = Icons.Outlined.NotificationsActive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                headlineContent = { Text(stringResource(R.string.hiding_countdown_notification)) },
                                supportingContent = {
                                    Text(stringResource(R.string.hiding_countdown_notification_summary))
                                },
                                trailingContent = {
                                    ExpressiveSwitch(
                                        checked = countdownNotification,
                                        onCheckedChange = { checked ->
                                            countdownNotification = checked
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    Hiding.setCountdownNotificationEnabled(checked)
                                                    HidingWatchService.refresh(context)
                                                }
                                                refresh++
                                            }
                                        }
                                    )
                                }
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.hiding_grace_per_app),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp)
                    )
                }

                if (listedApps.isEmpty()) {
                    item {
                        SegmentedCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.hiding_grace_per_app_empty),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalIconButton(
                                    onClick = {
                                        scope.launch {
                                            listState.animateScrollToItem(0)
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = stringResource(R.string.hiding_scroll_to_top)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item {
                        SegmentedCard {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                listedApps.forEachIndexed { index, app ->
                                    if (index > 0) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        )
                                    }
                                    val defaultLabel = formatGraceDuration(gracePeriodSeconds)
                                    val graceText = app.customGraceSeconds?.let {
                                        formatGraceDuration(it)
                                    } ?: stringResource(R.string.hiding_grace_use_default, defaultLabel)

                                    ListItem(
                                        modifier = Modifier.clickable { editingAppGrace = app },
                                        headlineContent = { Text(app.label) },
                                        supportingContent = { Text(graceText) },
                                        trailingContent = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ScrollToTopButton(
                listState = listState,
                bottomPadding = bottomPadding,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
    }
}
