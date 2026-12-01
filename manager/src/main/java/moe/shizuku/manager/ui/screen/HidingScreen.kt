package moe.shizuku.manager.ui.screen

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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

private data class HidingOverviewSnapshot(
    val restartOnOpen: Boolean,
    val modes: List<ModeRow>,
    val environment: List<EnvironmentReading>,
    val appsWithRules: Int
)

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
            val mapped = Signal.entries.map { signal ->
                ModeRow(
                    signal = signal,
                    enabled = Hiding.isSignalEnabled(signal),
                    listed = Hiding.appsFor(signal).size,
                    carriesSession = Hiding.carriesSession(signal)
                )
            }
            HidingOverviewSnapshot(
                restartOnOpen = restart,
                modes = mapped,
                environment = readEnvironment(context),
                appsWithRules = Signal.entries.flatMap(Hiding::appsFor).toSet().size
            )
        }
        restartOnOpen = loaded.restartOnOpen
        rows = loaded.modes
        environment = loaded.environment
        appsWithRules = loaded.appsWithRules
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
            text = { Text(stringResource(R.string.labs_hiding_screen_desc)) },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.tab_hiding)) },
            windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
            },
            actions = {
                IconButton(onClick = { showInfoDialog = true }) {
                    Icon(Icons.Outlined.Info, contentDescription = "Info")
                }
            }
        )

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
            item(key = "environment_overview") {
                SegmentedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(0.6f)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.hiding_scan_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.hiding_scan_description),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(
                                R.string.hiding_scan_overview,
                                appsWithRules,
                                rows.count { it.enabled && it.listed > 0 }
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )

                        if (environment.isEmpty()) {
                            Text(
                                text = stringResource(R.string.hiding_scan_loading),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else {
                            environment.forEach { reading ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(reading.labelRes),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = stringResource(reading.sourceRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = stringResource(reading.state.labelRes),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.hiding_scan_global_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )

                        Text(
                            text = stringResource(R.string.hiding_matrix_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        compatibilityRows.forEach { matrix ->
                            Text(
                                text = stringResource(matrix.labelRes),
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = stringResource(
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
                        Text(
                            text = stringResource(R.string.hiding_scan_verification_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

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
                        ListItem(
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
