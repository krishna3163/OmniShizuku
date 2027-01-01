package moe.shizuku.manager.ui.screen

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.DeveloperMode
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.component.televisionTextInput
import moe.shizuku.manager.ui.theme.OmniTokens
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import moe.shizuku.manager.labs.toolbox.ToolboxActions
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxPermissionBanner
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Add
import moe.shizuku.manager.labs.common.LabsShellHelper
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.ui.component.PillButtonQuiet
import moe.shizuku.manager.AppConstants
import moe.shizuku.manager.R
import moe.shizuku.manager.manage.BlockedGates
import moe.shizuku.manager.manage.LabsToggleController
import moe.shizuku.manager.manage.Hiding
import moe.shizuku.manager.manage.HidingGrants
import moe.shizuku.manager.manage.InstalledPackages
import moe.shizuku.manager.manage.PackageTools
import moe.shizuku.manager.manage.Signal
import moe.shizuku.manager.service.HidingWatchService
import moe.shizuku.manager.ui.component.AppFilterChip
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.ui.component.rowKey
import moe.shizuku.manager.ui.component.AppRowLine
import moe.shizuku.manager.ui.component.AppStatusChips
import moe.shizuku.manager.ui.component.ScrollToTopButton
import moe.shizuku.manager.ui.component.CenteredMessage
import moe.shizuku.manager.ui.component.ChoiceRow
import moe.shizuku.manager.ui.component.ExpressiveSwitch
import moe.shizuku.manager.ui.component.SegmentedCard
import moe.shizuku.manager.ui.component.appLabel
import moe.shizuku.manager.utils.ShizukuStateMachine

/**
 * One switch per app, over one state, with the filters that make such a list usable: everything,
 * what is blocked, and what is not.
 *
 * The two features that use it differ only in where that state lives. Autostart is an app op, and
 * the platform will hand over every app in it in a single command. The firewall's deny bit cannot
 * be asked for in bulk - the command takes one package, and six hundred round trips is not a
 * screen anyone waits for - so this list shows the rules it recorded after verification and
 * reports the platform chain status separately.
 *
 * A row is the row the Apps tab uses, a card per app with its icon and its switch, because this
 * is the same kind of list asking a different question.
 */
enum class AppToggleFeature(
    @StringRes val titleRes: Int,
    val icon: ImageVector,
    /** The setting this list hides, or null for the two lists that are about an app op. */
    val signal: Signal? = null
) {
    FIREWALL(R.string.tab_firewall, Icons.Outlined.Shield),
    AUTOSTART(R.string.tab_background_execution_control, Icons.Outlined.RestartAlt),
    HIDE_DEVELOPER_OPTIONS(
        R.string.tab_hide_developer_options,
        Icons.Outlined.DeveloperMode,
        Signal.DEVELOPER_OPTIONS
    ),

    HIDE_USB_DEBUGGING(
        R.string.tab_hide_usb_debugging,
        Icons.Outlined.Usb,
        Signal.USB_DEBUGGING
    ),

    HIDE_WIRELESS_DEBUGGING(
        R.string.tab_hide_wireless_debugging,
        Icons.Outlined.WifiOff,
        Signal.WIRELESS_DEBUGGING
    ),

    HIDE_ACCESSIBILITY(
        R.string.tab_hide_accessibility,
        Icons.Outlined.AccessibilityNew,
        Signal.ACCESSIBILITY
    ),

    HIDE_PRIVATE_DNS(
        R.string.tab_hide_private_dns,
        Icons.Outlined.Dns,
        Signal.PRIVATE_DNS
    ),

    HIDE_VPN(
        R.string.tab_hide_vpn,
        Icons.Outlined.VpnKey,
        Signal.VPN
    );

    /**
     * The background-execution AppOp behind Autostart. The firewall's bit is not an app op.
     */
    val op: String
        get() = "RUN_ANY_IN_BACKGROUND"

    /** What the count under the title is called: the hiding lists count apps, not blocked ones. */
    @get:StringRes
    val countRes: Int
        get() = if (signal != null) R.string.hiding_hidden_count else R.string.labs_blocked_count

    @get:StringRes
    val emptyRes: Int
        get() = if (signal != null) R.string.hiding_filter_empty else R.string.labs_blocked_empty

    @get:StringRes
    val onLabelRes: Int
        get() = when {
            signal != null -> R.string.hiding_filter_hidden
            this == AUTOSTART -> R.string.labs_filter_background_restricted
            else -> R.string.labs_filter_blocked
        }

    @get:StringRes
    val offLabelRes: Int
        get() = when {
            signal != null -> R.string.hiding_filter_shown
            this == AUTOSTART -> R.string.labs_filter_background_allowed
            else -> R.string.labs_filter_allowed
        }

    /**
     * Whether the list is only about apps somebody installed.
     *
     * A setting like this is not one a system app asks about: the packages that read developer
     * options to decide whether to run are the ones you installed, and six hundred system
     * packages listed against a question they never ask would bury the six that do.
     */
    val userAppsOnly: Boolean get() = signal != null

    @get:StringRes
    val descriptionRes: Int
        get() = when (this) {
            FIREWALL -> R.string.labs_firewall_desc
            AUTOSTART -> R.string.labs_autostart_desc
            else -> R.string.labs_hiding_desc
        }

    /** Whether the list cannot do anything at all without the shell. */
    val needsShell: Boolean get() = signal != null || this == AUTOSTART
}

/**
 * Whether the app is blocked. Its two named states are the only two there are, so the row holds
 * exactly those two and neither being chosen means both: unlike the kind of app, which has a
 * list to choose from, this has nothing else to offer.
 */
private enum class ToggleFilter { ALL, ALLOWED, BLOCKED }
private enum class ToggleKindFilter { ALL, USER, SYSTEM, DISABLED, HIDDEN }

/**
 * How much of itself a list keeps while its mode is switched off.
 *
 * Dimmed rather than absent: the list is *kept* while the gate is off - that is what the gate is
 * for - and what is kept is work somebody came back for, so it is shown as what it is, out of
 * effect rather than gone. Far enough down to read as out of effect, far enough up to read.
 */
internal const val GateOffAlpha = 0.45f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabsToggleScreen(
    feature: AppToggleFeature,
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val pm = context.packageManager

    var apps by remember { mutableStateOf<List<PackageInfo>>(emptyList()) }
    var blocked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pinned by remember(feature) {
        mutableStateOf(if (feature.signal != null) Hiding.pinnedApps() else emptySet())
    }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ToggleFilter.ALL) }
    // The other question the list answers, and the one the app-ops list already asked: what
    // kind of app it is, so a system package can be told from something you installed.
    var kind by remember(feature) {
        mutableStateOf(
            if (feature == AppToggleFeature.AUTOSTART) ToggleKindFilter.USER else ToggleKindFilter.ALL
        )
    }
    var version by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(ShizukuStateMachine.isRunning()) }
    var firewallChainEnabled by remember { mutableStateOf<Boolean?>(null) }
    var vpnClient by remember { mutableStateOf(Hiding.chosenVpnClient()) }
    var gateOn by remember {
        mutableStateOf(
            feature.signal?.let { Hiding.isSignalEnabled(it) }
                ?: BlockedGates.isEnabled(feature.name)
        )
    }
    // The name rather than the package, with the package as the fallback: what a person chose is
    // PairVPN, and "com.pairvpn" is the answer to a different question.
    val vpnClientLabel = vpnClient
        ?.let { chosen ->
            apps.firstOrNull { it.packageName == chosen }?.let { appLabel(pm, it) } ?: chosen
        }
        ?: stringResource(R.string.hiding_vpn_client_none)
    var pickingVpn by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    val selectedPackages = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var pendingBatchState by remember { mutableStateOf<Boolean?>(null) }
    var batchRunning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val controller = remember(context, feature) { LabsToggleController.forFeature(context, feature) }
    var transitionWarning by remember { mutableStateOf<String?>(null) }

    /** What putting one app on or off this list writes, whichever kind of list it is. */
    suspend fun writeBlocked(packageName: String, shouldBlock: Boolean): Boolean =
        controller.toggleBlockedWithOutcome(
            featureKey = feature.name,
            packageName = packageName,
            currentBlocked = blocked,
            targetBlocked = shouldBlock
        ).first == PackageTools.OpApplyOutcome.APPLIED

    LaunchedEffect(version) {
        loading = true
        Log.d(AppConstants.TAG, "${feature.name}: reading the apps and their state")

        apps = withContext(Dispatchers.IO) {
            InstalledPackages.all(context, 0)
        }
        val (loadedGate, loadedBlocked, loadedTransition) = withContext(Dispatchers.IO) {
            controller.loadBlocked(feature.name)
        }
        gateOn = loadedGate
        blocked = loadedBlocked
        transitionWarning = loadedTransition?.let { state ->
            "Previous transition was incomplete ($state). Review apps and retry."
        }
        if (transitionWarning != null) {
            Toast.makeText(context, transitionWarning, Toast.LENGTH_LONG).show()
        }
        running = ShizukuStateMachine.isRunning()
        firewallChainEnabled = if (feature == AppToggleFeature.FIREWALL && running) {
            withContext(Dispatchers.IO) { PackageTools.firewallChainEnabled() }
        } else {
            null
        }
        // Opening a list is as good a reason as any to make sure the watch is up: it may have
        // stood itself down while Shizuku was away, and a list that does nothing would look
        // like a broken switch.
        if (feature.signal != null) {
            // Opening a hiding list is the first time the feature could be used, so the two
            // grants it needs are asked for here rather than left to a settings page somebody
            // has to find. Nothing is shown: there is no decision in it.
            withContext(Dispatchers.IO) { HidingGrants.ensureQuietly() }
        }
        if (feature.signal != null && Hiding.isActive()) {
            withContext(Dispatchers.IO) { HidingWatchService.refresh(context) }
        }
        vpnClient = Hiding.chosenVpnClient()
        // Read back the same way it is first read, and for both kinds of list: the two that are about
        // an app op keep their gate in this app's settings, and reading "on" for them here would put
        // the switch back wherever it was before the tap that changed it.
        gateOn = loadedGate
        loading = false
    }

    /**
     * Flips one app, then reads the state back.
     *
     * The switch moves with the tap and the read is what settles it: a change the platform
     * refuses leaves the row where it was rather than showing something that did not happen,
     * which is the same trade the app-ops dialog makes.
     */
    fun toggle(packageName: String, shouldBlock: Boolean) {
        scope.launch {
            val (outcome, updated) = withContext(Dispatchers.IO) {
                controller.toggleBlockedWithOutcome(
                    featureKey = feature.name,
                    packageName = packageName,
                    currentBlocked = blocked,
                    targetBlocked = shouldBlock
                )
            }
            if (outcome != PackageTools.OpApplyOutcome.APPLIED) {
                Log.w(AppConstants.TAG, "${feature.name}: $packageName outcome=$outcome")
                val msg = if (feature == AppToggleFeature.AUTOSTART) {
                    val baseMsg = context.getString(R.string.labs_background_toggle_failed, packageName)
                    if (outcome == PackageTools.OpApplyOutcome.UNCERTAIN) {
                        "$baseMsg (read-back unverified)"
                    } else {
                        baseMsg
                    }
                } else {
                    context.getString(R.string.labs_toggle_failed, packageName)
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            if (feature.signal != null) {
                withContext(Dispatchers.IO) { HidingWatchService.refresh(context) }
            }
            val (_, refreshed, refreshedTransition) = withContext(Dispatchers.IO) {
                controller.loadBlocked(feature.name)
            }
            blocked = if (outcome == PackageTools.OpApplyOutcome.APPLIED) updated else refreshed
            transitionWarning = refreshedTransition?.let { state ->
                "Previous transition was incomplete ($state). Review apps and retry."
            }
            if (feature == AppToggleFeature.FIREWALL) {
                firewallChainEnabled = withContext(Dispatchers.IO) {
                    PackageTools.firewallChainEnabled()
                }
            }
        }
    }

    fun applyBatch(shouldBlock: Boolean) {
        val targets = selectedPackages.toList()
        if (targets.isEmpty() || batchRunning) return
        batchRunning = true
        scope.launch {
            targets.forEach { packageName ->
                withContext(Dispatchers.IO) {
                    when {
                        feature.signal != null -> writeBlocked(packageName, shouldBlock)
                        !BlockedGates.isEnabled(feature.name) -> {
                            val kept = BlockedGates.kept(feature.name)
                            BlockedGates.setKept(
                                feature.name,
                                if (shouldBlock) kept + packageName else kept - packageName
                            )
                            true
                        }
                        else -> writeBlocked(packageName, shouldBlock)
                    }
                }
            }
            blocked = withContext(Dispatchers.IO) { readBlocked(feature, context) }
            if (feature.signal != null) {
                withContext(Dispatchers.IO) { HidingWatchService.refresh(context) }
            }
            selectedPackages.clear()
            selectionMode = false
            pendingBatchState = null
            batchRunning = false
            version++
        }
    }

    // The one list that cannot be applied: the setting hides, and takes the shell that hid it
    // with it, so nothing is left to notice the app is gone. Saying so beats a switch that
    // appears to work and an app that dies on it.
    val carriesSession = feature.signal?.let { Hiding.carriesSession(it) } == true

    // What "hidden" means here as well: installed, and never in the app drawer. Asked of the
    // package manager once per app, off the main thread, which is why it is worked out once per
    // read rather than per keystroke.
    val systemPackages = remember(apps) {
        apps.filter { (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM != 0 }
            .map { it.packageName }.toSet()
    }
    val userPackages = remember(apps, systemPackages) {
        apps.filter { it.applicationInfo != null && it.packageName !in systemPackages }
            .map { it.packageName }.toSet()
    }
    val disabledPackages = remember(apps) {
        apps.filter {
            val ai = it.applicationInfo ?: return@filter false
            !ai.enabled || (ai.flags and ApplicationInfo.FLAG_SUSPENDED) != 0
        }.map { it.packageName }.toSet()
    }
    var launcherless by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(apps) {
        launcherless = if (apps.isEmpty()) {
            emptySet()
        } else {
            withContext(Dispatchers.IO) {
                InstalledPackages.launcherless(context, apps)
            }
        }
    }

    val shown = remember(apps, blocked, pinned, launcherless, systemPackages, userPackages, disabledPackages, query, filter, kind) {
        val byKind = if (feature.userAppsOnly) {
            apps.filter { it.packageName in userPackages }
        } else when (kind) {
            ToggleKindFilter.ALL -> apps
            ToggleKindFilter.USER -> apps.filter { it.packageName in userPackages }
            ToggleKindFilter.SYSTEM -> apps.filter { it.packageName in systemPackages }
            ToggleKindFilter.DISABLED -> apps.filter { it.packageName in disabledPackages }
            ToggleKindFilter.HIDDEN -> apps.filter { it.packageName in launcherless }
        }
        val byState = when (filter) {
            ToggleFilter.ALL -> byKind
            ToggleFilter.BLOCKED -> byKind.filter { it.packageName in blocked }
            ToggleFilter.ALLOWED -> byKind.filter { it.packageName !in blocked }
        }
        val trimmed = query.trim()
        val searched = if (trimmed.isBlank()) {
            byState
        } else {
            byState.filter {
                appLabel(pm, it).contains(trimmed, ignoreCase = true) ||
                    it.packageName.contains(trimmed, ignoreCase = true)
            }
        }
        // The apps this mode applies to first, then by name. The list is long - three hundred
        // packages on a phone - and the rows somebody opens this screen for are the ones already on
        // it, which sorting by name alone buries wherever the alphabet happens to put them. Inside
        // each group the order is still the name, so nothing moves except across the line between
        // applied and not.
        //
        // Each name is resolved once, before the sort rather than inside it: a comparator is asked
        // for its keys about n log n times, and this one runs again on every keystroke of the
        // search above it, so a lookup per comparison was the same few labels fetched over and over.
        searched
            .map { app -> app to appLabel(pm, app).lowercase() }
            .sortedWith(
                compareBy(
                    { (app, _) -> feature.signal != null && app.packageName !in pinned },
                    { (app, _) -> app.packageName !in blocked },
                    { (_, label) -> label }
                )
            )
            .map { (app, _) -> app }
    }
    val firewallConfiguredBlockedCount = remember(apps, blocked) {
        apps.count { it.packageName in blocked }
    }

    if (pickingVpn) {
        val candidates = remember(apps) { Hiding.vpnCandidates() }
        AlertDialog(
            onDismissRequest = { pickingVpn = false },
            title = { Text(stringResource(R.string.hiding_vpn_client)) },
            text = {
                LazyColumn {
                    items(
                        candidates.mapNotNull { pkg ->
                            apps.firstOrNull { it.packageName == pkg }
                        },
                        key = { it.rowKey() }
                    ) { pi ->
                        // The same row the rest of the app's single-choice lists use, with the
                        // app's icon after the radio: which app is chosen is a choice like any
                        // other, and the icon is only how the row is found among the rest.
                        ChoiceRow(
                            selected = pi.packageName == vpnClient,
                            label = appLabel(pm, pi),
                            supporting = pi.packageName,
                            leading = { AppIcon(pi) },
                            onClick = {
                                Hiding.chooseVpnClient(pi.packageName)
                                vpnClient = pi.packageName
                                pickingVpn = false
                                version++
                            }
                        )
                    }
                }
            },
            confirmButton = {
                PillButtonQuiet(onClick = { pickingVpn = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    // One place for what turning the mode on or off does, because the switch that does it sits in
    // the header: the setting, what the list applies, the screen's own state and telling the watch
    // to look again are four things that must not drift apart.
    fun setGate(checked: Boolean) {
        gateOn = checked
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val outcome = controller.setGateEnabled(
                    featureKey = feature.name,
                    enabled = checked,
                    currentBlocked = blocked
                )
                // The watch starts and stops with the gates, so it is told to look again.
                HidingWatchService.refresh(context)
                outcome
            }
            gateOn = result.gateEnabled
            blocked = result.blockedPackages
            transitionWarning = if (result.partialState) result.errorMessage else null
            result.errorMessage?.let { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            version++
        }
    }

    var showInfoDialog by remember { mutableStateOf(false) }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text(stringResource(feature.titleRes)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(feature.descriptionRes))
                    if (feature == AppToggleFeature.FIREWALL) {
                        FirewallDashboard(
                            totalApps = apps.size,
                            configuredBlocked = firewallConfiguredBlockedCount,
                            gateOn = gateOn,
                            shizukuRunning = running,
                            chainEnabled = firewallChainEnabled
                        )
                    } else if (feature == AppToggleFeature.AUTOSTART) {
                        AutostartDashboard(
                            totalApps = apps.size,
                            configuredRestricted = apps.count { it.packageName in blocked },
                            gateOn = gateOn,
                            shizukuRunning = running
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

    var favorites by remember { mutableStateOf(ToolboxActions.loadFavorites(context)) }
    val favKey = if (feature == AppToggleFeature.FIREWALL) "app_firewall" else feature.name.lowercase()
    val isFav = favKey in favorites

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxPalette.BgCanvas)
    ) {
        // Minimal newui.zip Top Bar (Back, Info, Select pill, Star)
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
            Surface(
                color = if (selectionMode) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurfaceElevated,
                shape = CircleShape,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .clickable(enabled = !batchRunning) {
                        selectionMode = !selectionMode
                        selectedPackages.clear()
                    },
            ) {
                Text(
                    text = if (selectionMode) "Cancel" else "Select",
                    color = if (selectionMode) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            IconButton(onClick = { favorites = ToolboxActions.toggleFavorite(context, favKey) }) {
                Icon(
                    imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (isFav) ToolboxPalette.AmberTint else ToolboxPalette.TextSecondary,
                )
            }
        }

        // newui.zip #100 Plug-In Socket Hero Card + Title + Primary Off/On Switch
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
                val cordColor = if (gateOn) ToolboxPalette.ActivePillBg else ToolboxPalette.TextMuted.copy(alpha = 0.65f)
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
                        icon = when (feature) {
                            AppToggleFeature.FIREWALL -> Icons.Outlined.LocalFireDepartment
                            AppToggleFeature.AUTOSTART -> Icons.Outlined.HourglassBottom
                            else -> feature.icon
                        },
                        size = 52.dp,
                        containerColor = if (gateOn) ToolboxPalette.ActivePillBg else ToolboxPalette.SocketStripBg,
                        contentColor = if (gateOn) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
                    )
                }
            }

            Column {
                Text(
                    text = when (feature) {
                        AppToggleFeature.FIREWALL -> "App firewall"
                        AppToggleFeature.AUTOSTART -> "Background limits"
                        else -> stringResource(feature.titleRes)
                    },
                    color = ToolboxPalette.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = when {
                        feature == AppToggleFeature.FIREWALL && !running ->
                            "$firewallConfiguredBlockedCount configured · Shizuku required"
                        feature == AppToggleFeature.FIREWALL && firewallChainEnabled == false ->
                            "$firewallConfiguredBlockedCount configured · backend inactive"
                        feature == AppToggleFeature.FIREWALL && firewallChainEnabled == null ->
                            "$firewallConfiguredBlockedCount configured · backend status unknown"
                        feature == AppToggleFeature.FIREWALL ->
                            "Takes single apps offline ($firewallConfiguredBlockedCount picked)"
                        feature == AppToggleFeature.AUTOSTART && !gateOn ->
                            "${blocked.size} saved background restrictions"
                        feature == AppToggleFeature.AUTOSTART ->
                            "${blocked.size} background restrictions"
                        !gateOn -> stringResource(R.string.hiding_gate_kept, blocked.size)
                        else -> stringResource(feature.countRes, blocked.size)
                    },
                    color = ToolboxPalette.TextSecondary,
                    fontSize = 12.5.sp,
                )
            }

            if (feature == AppToggleFeature.FIREWALL && !running) {
                ToolboxPermissionBanner(
                    text = "Needs Shizuku running to filter network traffic",
                    onClick = { showInfoDialog = true },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ToolboxPalette.CardSurface)
                    .clickable { setGate(!gateOn) }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (gateOn) "On" else "Off",
                    color = ToolboxPalette.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Switch(
                    checked = gateOn,
                    onCheckedChange = { checked -> setGate(checked) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ToolboxPalette.ActivePillText,
                        checkedTrackColor = ToolboxPalette.ActivePillBg,
                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                        uncheckedTrackColor = ToolboxPalette.SocketHoleDark,
                    ),
                )
            }
            if (feature == AppToggleFeature.AUTOSTART) {
                var bgLevelIdx by rememberSaveable { mutableIntStateOf(0) } // 0 = Limited, 1 = Strict
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(ToolboxPalette.CardSurface)
                        .padding(14.dp),
                ) {
                    Text(
                        text = "Level",
                        color = ToolboxPalette.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(10.dp))
                    ToolboxSegmentedRow(
                        options = listOf("Limited", "Strict"),
                        selectedIndex = bgLevelIdx,
                        onSelect = { idx ->
                            bgLevelIdx = idx
                            if (idx == 1 && blocked.isNotEmpty() && running) {
                                scope.launch(Dispatchers.IO) {
                                    blocked.forEach { pkg ->
                                        if (Regex("^[a-zA-Z0-9._]+$").matches(pkg)) {
                                            LabsShellHelper.runShizukuShell("am set-standby-bucket $pkg restricted")
                                        }
                                    }
                                }
                            } else if (idx == 0 && blocked.isNotEmpty() && running) {
                                scope.launch(Dispatchers.IO) {
                                    blocked.forEach { pkg ->
                                        if (Regex("^[a-zA-Z0-9._]+$").matches(pkg)) {
                                            LabsShellHelper.runShizukuShell("am set-standby-bucket $pkg working_set")
                                        }
                                    }
                                }
                            }
                        },
                    )
                }
                Surface(
                    color = ToolboxPalette.ActivePillBg,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectionMode = !selectionMode
                            selectedPackages.clear()
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = ToolboxPalette.ActivePillText,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (selectionMode) "Done picking" else "Limit apps",
                            color = ToolboxPalette.ActivePillText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ToolboxPalette.CardSurface)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (blocked.isEmpty()) "No app is limited by OmniShizuku." else "${blocked.size} app(s) limited (${if (bgLevelIdx == 0) "Limited" else "Strict"}).",
                        color = ToolboxPalette.TextSecondary,
                        fontSize = 12.5.sp,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = ToolboxPalette.TextMuted,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Limited apps can't start work after you leave them. Strict also lets them wake up only about once a day. Chats and alarms may come late, so leave those out.",
                        color = ToolboxPalette.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
                HowItWorksCard(
                    text = "Limited sets RUN_ANY_IN_BACKGROUND to ignore via AppOps so closed apps cannot keep running services. Strict also moves them to the restricted standby bucket using Shizuku (am set-standby-bucket).",
                )
            }
        }
        Spacer(Modifier.height(6.dp))

        if (feature.needsShell && !running) {
            Text(
                text = stringResource(R.string.apps_needs_shizuku),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        // Two rows, because they answer two questions and one row cannot say which is which:
        // what kind of app this is, and whether it is blocked. Five kind labels do not fit on a
        // phone, so that row scrolls like the app-ops list's does; the state row is two chips
        // and fits, and leaves room for the next kind to be added without moving anything.
        // The one list that has to be told what to act on, because a tunnel does not say whose
        // it is: eight apps on this device answer VpnService, and stopping the wrong one leaves a
        // VPN down that nothing knows how to bring back.
        //
        // A sibling of the chip rows and not inside one. It was inside the kind row, which
        // scrolls horizontally - and a scrolling row hands its children an unbounded width, so
        // a card that asked to fill the width hugged its own text and changed size with the
        // length of a package name.
        // The switch itself is in the header, so the body of the screen is the list and nothing
        // else: what used to be here was a card saying "Enabled" or "Disabled" above it, which is
        // the one thing a switch already says.

        // A mode that is switched off keeps its list, dimmed. Letting go of it was the wrong thing
        // to lose: it is what the gate exists to preserve, and the rows stay usable, because taking
        // an app off a list is one of the reasons to come back to one that is switched off.
        val contentAlpha = if (gateOn) 1f else GateOffAlpha

        if (feature.signal == Signal.VPN) {
            SegmentedCard(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                ListItem(
                    modifier = Modifier.clickable { pickingVpn = true },
                    headlineContent = { Text(stringResource(R.string.hiding_vpn_client)) },
                    supportingContent = { Text(vpnClientLabel) },
                    trailingContent = {
                        Icon(Icons.Filled.ChevronRight, contentDescription = null)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
        }

        // As wide as the row is: the first filter against one edge, the last against the other,
        // and the slack shared out between them rather than scrolled past.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(contentAlpha)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Not on a hiding list: everything on one is an app somebody installed, so there
            // is no second kind of app to tell it apart from.
            if (!feature.userAppsOnly) ToggleKindFilter.entries.forEach { option ->
                val count = when (option) {
                    ToggleKindFilter.ALL -> apps.size
                    ToggleKindFilter.USER -> userPackages.size
                    ToggleKindFilter.SYSTEM -> systemPackages.size
                    ToggleKindFilter.DISABLED -> disabledPackages.size
                    ToggleKindFilter.HIDDEN -> launcherless.size
                }
                AppFilterChip(
                    label = stringResource(
                        when (option) {
                            ToggleKindFilter.ALL -> R.string.manage_filter_all
                            ToggleKindFilter.USER -> R.string.manage_filter_user
                            ToggleKindFilter.SYSTEM -> R.string.manage_filter_system
                            ToggleKindFilter.DISABLED -> R.string.manage_filter_disabled
                            ToggleKindFilter.HIDDEN -> R.string.manage_filter_hidden
                        }
                    ),
                    count = count,
                    selected = kind == option,
                    enabled = gateOn,
                    // Hugging its label rather than filling a slot: a row that scrolls sizes
                    // each chip to its own text.
                    fill = false,
                    onClick = { kind = option }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(contentAlpha)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppFilterChip(
                modifier = Modifier.weight(1f),
                label = stringResource(feature.offLabelRes),
                count = apps.count { it.packageName !in blocked },
                selected = filter == ToggleFilter.ALLOWED,
                enabled = gateOn,
                // Tapping the chosen one again lets go of it: with no filter the list shows
                // both, which is what opening the screen should do.
                onClick = {
                    filter = if (filter == ToggleFilter.ALLOWED) ToggleFilter.ALL else ToggleFilter.ALLOWED
                }
            )
            AppFilterChip(
                modifier = Modifier.weight(1f),
                label = stringResource(feature.onLabelRes),
                count = apps.count { it.packageName in blocked },
                selected = filter == ToggleFilter.BLOCKED,
                enabled = gateOn,
                onClick = {
                    filter = if (filter == ToggleFilter.BLOCKED) ToggleFilter.ALL else ToggleFilter.BLOCKED
                }
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .alpha(contentAlpha)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .televisionTextInput(MaterialTheme.shapes.extraLarge),
            // A search is part of working through the list, and the list is shut while the gate is
            // off: what is shown then is what is being kept, not something to sieve.
            enabled = gateOn,
            placeholder = { Text(stringResource(R.string.app_management_search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(android.R.string.cancel)
                        )
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedBorderColor = OmniTokens.brandPrimary()
            )
        )

        if (selectionMode) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${selectedPackages.size} selected", style = MaterialTheme.typography.labelLarge)
                    TextButton(
                        onClick = {
                            val visible = shown.map { it.packageName }
                            if (visible.all { it in selectedPackages }) selectedPackages.removeAll(visible.toSet())
                            else selectedPackages.addAll(visible.filterNot { it in selectedPackages })
                        },
                        enabled = shown.isNotEmpty() && !batchRunning
                    ) { Text("Select visible") }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        modifier = Modifier.weight(1f),
                        onClick = { pendingBatchState = true },
                        enabled = selectedPackages.isNotEmpty() && !batchRunning
                    ) {
                        Text(
                            if (feature == AppToggleFeature.AUTOSTART) {
                                "Restrict selected"
                            } else {
                                "Hide selected"
                            }
                        )
                    }
                    TextButton(
                        modifier = Modifier.weight(1f),
                        onClick = { pendingBatchState = false },
                        enabled = selectedPackages.isNotEmpty() && !batchRunning
                    ) {
                        Text(
                            if (feature == AppToggleFeature.AUTOSTART) {
                                "Allow selected"
                            } else {
                                "Unhide selected"
                            }
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize().alpha(contentAlpha)) {
            val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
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
                // Said here rather than in one setting somewhere: the firewall's list is this
                // app's own record, and the app's page is where the platform is asked.
                if (carriesSession) {
                    item {
                        Text(
                            text = stringResource(
                                if (feature == AppToggleFeature.HIDE_WIRELESS_DEBUGGING) {
                                    R.string.hiding_carries_session_wireless
                                } else {
                                    R.string.hiding_carries_session_usb
                                }
                            ),
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .padding(bottom = 4.dp),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                items(shown, key = { it.rowKey() }) { pi ->
                    val isBlocked = pi.packageName in blocked
                    SegmentedCard {
                        ListItem(
                            leadingContent = {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = pi.packageName in selectedPackages,
                                        onCheckedChange = {
                                            if (it) selectedPackages.add(pi.packageName)
                                            else selectedPackages.remove(pi.packageName)
                                        },
                                        enabled = !batchRunning
                                    )
                                } else AppIcon(pi)
                            },
                            modifier = if (selectionMode) Modifier.clickable(enabled = !batchRunning) {
                                if (pi.packageName in selectedPackages) selectedPackages.remove(pi.packageName)
                                else selectedPackages.add(pi.packageName)
                            } else Modifier,
                            headlineContent = { Text(appLabel(pm, pi)) },
                            supportingContent = {
                                AppRowLine(pi.packageName) {
                                    // Hiding an app while it is starting is the only way that works
                                    // for a check made during startup, so the list can open an app
                                    // the way the watch cannot: hide first, then launch. Offered only
                                    // where hiding it is something this app can actually do.
                                    val openWithHiding = feature.signal?.takeIf {
                                        isBlocked && gateOn && !carriesSession &&
                                            (!feature.needsShell || running)
                                    }
                                    if (openWithHiding != null) {
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    withContext(Dispatchers.IO) {
                                                        Hiding.openWithHiding(
                                                            openWithHiding,
                                                            pi.packageName
                                                        )
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                Icons.Outlined.OpenInNew,
                                                contentDescription = stringResource(
                                                    R.string.hiding_open_with_hiding
                                                )
                                            )
                                        }
                                    }

                                    // The chips the other app lists carry, so an app says the
                                    // same things about itself wherever it is listed.
                                    AppStatusChips(pi, hidden = pi.packageName in launcherless)
                                    if (feature.signal != null) {
                                        val isPinned = pi.packageName in pinned
                                        IconButton(
                                            enabled = !selectionMode && !batchRunning,
                                            onClick = {
                                                val nextPinned = !isPinned
                                                Hiding.setPinned(pi.packageName, nextPinned)
                                                pinned = if (nextPinned) {
                                                    pinned + pi.packageName
                                                } else {
                                                    pinned - pi.packageName
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                                contentDescription = if (isPinned) "Unpin app" else "Pin app to top",
                                                tint = if (isPinned) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }
                                    ExpressiveSwitch(
                                        checked = isBlocked,
                                        // The gate off means the list is not being applied, and a
                                        // switch that changes nothing is a switch to stop offering:
                                        // it is dimmed with the rest of the list.
                                        enabled = !selectionMode && (!feature.needsShell || running) &&
                                            !carriesSession && gateOn,
                                        onCheckedChange = { checked ->
                                            blocked = if (checked) blocked + pi.packageName
                                            else blocked - pi.packageName
                                            toggle(pi.packageName, checked)
                                        }
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
            }

            if (loading || shown.isEmpty()) {
                if (loading) {
                    CenteredMessage { LoadingIndicator() }
                } else {
                    CenteredMessage {
                        when {
                            !running && feature.needsShell -> Text(
                                text = stringResource(R.string.apps_needs_shizuku),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )

                            query.isNotBlank() -> Text(
                                text = stringResource(R.string.apps_no_match),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )

                            filter == ToggleFilter.BLOCKED -> Text(
                                text = stringResource(feature.emptyRes),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )

                            kind != ToggleKindFilter.ALL -> Text(
                                text = stringResource(R.string.apps_filter_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )

                            else -> Text(
                                text = stringResource(R.string.apps_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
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

        pendingBatchState?.let { shouldBlock ->
            AlertDialog(
                onDismissRequest = { if (!batchRunning) pendingBatchState = null },
                title = {
                    Text(
                        when {
                            feature == AppToggleFeature.AUTOSTART && shouldBlock ->
                                "Restrict background execution?"
                            feature == AppToggleFeature.AUTOSTART ->
                                "Allow background execution?"
                            shouldBlock -> "Hide selected apps?"
                            else -> "Unhide selected apps?"
                        }
                    )
                },
                text = {
                    Text(
                        if (feature == AppToggleFeature.AUTOSTART) {
                            "${if (shouldBlock) "Apply the background restriction to" else "Remove the background restriction from"} " +
                                "${selectedPackages.size} selected apps. Boot receiver behavior may vary by device."
                        } else {
                            "${if (shouldBlock) "Add" else "Remove"} ${selectedPackages.size} apps ${if (shouldBlock) "to" else "from"} this list. System apps are included if selected."
                        }
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = { applyBatch(shouldBlock) },
                        enabled = !batchRunning && (!feature.needsShell || running) && !carriesSession
                    ) {
                        Text(
                            when {
                                batchRunning -> "Applying..."
                                feature == AppToggleFeature.AUTOSTART && shouldBlock -> "Restrict"
                                feature == AppToggleFeature.AUTOSTART -> "Allow"
                                shouldBlock -> "Hide"
                                else -> "Unhide"
                            }
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingBatchState = null }, enabled = !batchRunning) {
                        Text(stringResource(android.R.string.cancel))
                    }
                }
            )
        }
    }
}

/** The state this feature is about: which apps are blocked, according to its own source. */
private suspend fun readBlocked(
    feature: AppToggleFeature,
    context: android.content.Context
): Set<String> = when {
    // This app's own record, one list per setting: the platform can be asked about a setting
    // but not about which apps asked for it to be hidden.
    feature.signal != null -> Hiding.appsFor(feature.signal)

    // A gate that is off is keeping a list rather than applying it, so what the rows show is what
    // will be put back when it is switched on again.
    !BlockedGates.isEnabled(feature.name) -> BlockedGates.kept(feature.name)

    // One command for every app in the mode.
    feature == AppToggleFeature.AUTOSTART -> PackageTools.readOpRestrictedInstalled(feature.op)

    // This app's own record; the platform cannot be asked for the list.
    else -> PackageTools.readFirewallBlocked(context)
}

@Composable
private fun FirewallDashboard(
    totalApps: Int,
    configuredBlocked: Int,
    gateOn: Boolean,
    shizukuRunning: Boolean,
    chainEnabled: Boolean?
) {
    val backendState = when {
        !shizukuRunning -> "Permission required"
        chainEnabled == true -> "Active"
        chainEnabled == false -> "Inactive"
        else -> "Unsupported / unknown"
    }
    val backendDetails = when {
        !shizukuRunning ->
            "Shizuku is not running, so firewall status cannot be checked or changed."
        chainEnabled == false ->
            "The platform firewall chain is inactive. Saved rules are not currently filtering traffic."
        chainEnabled == true && !gateOn ->
            "The platform chain is enabled, but this module's saved rules are paused."
        chainEnabled == true ->
            "The platform chain is enabled. Per-app rules are stored by this app and cannot be enumerated in bulk."
        else ->
            "The platform did not expose its firewall status. Filtering is unverified."
    }
    val rulesWithActiveChain = when {
        chainEnabled == true && gateOn -> configuredBlocked.toString()
        chainEnabled == false || !gateOn -> "0"
        else -> "—"
    }
    val backendColor = when {
        chainEnabled == true -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }

    SegmentedCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Network backend", style = MaterialTheme.typography.titleSmall)
                Text(
                    backendState,
                    style = MaterialTheme.typography.labelLarge,
                    color = backendColor
                )
            }
            Text(
                backendDetails,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FirewallMetric("Installed apps", totalApps.toString(), Modifier.weight(1f))
                FirewallMetric("Configured blocks", configuredBlocked.toString(), Modifier.weight(1f))
                FirewallMetric("Saved rules (chain on)", rulesWithActiveChain, Modifier.weight(1f))
            }
            Text(
                "Blocked-connection counts and daily data usage are unavailable. " +
                    "Per-app Wi-Fi/mobile, domain, IP, and port filtering are not provided by this backend.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FirewallMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AutostartDashboard(
    totalApps: Int,
    configuredRestricted: Int,
    gateOn: Boolean,
    shizukuRunning: Boolean
) {
    val status = when {
        !shizukuRunning -> "Permission required"
        gateOn -> "Control enabled"
        else -> "Restrictions paused"
    }
    val details = when {
        !shizukuRunning ->
            "Start Shizuku and grant access to inspect or change app-op restrictions."
        gateOn ->
            "RUN_ANY_IN_BACKGROUND is a background AppOp. Boot-receiver behavior varies by Android version and device."
        else ->
            "Rules are saved locally but are not currently applied."
    }
    val restrictionsLabel =
        if (shizukuRunning && gateOn) "Observed AppOp restrictions" else "Saved restrictions"

    SegmentedCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Background execution", style = MaterialTheme.typography.titleSmall)
                Text(
                    status,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (shizukuRunning && gateOn) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
            Text(
                details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FirewallMetric("Installed apps", totalApps.toString(), Modifier.weight(1f))
                FirewallMetric(
                    restrictionsLabel,
                    configuredRestricted.toString(),
                    Modifier.weight(1f)
                )
            }
            Text(
                "Boot history, running services, wake locks, jobs, alarms, and battery usage are not monitored here. " +
                    "The list opens on User apps; avoid restricting critical phone, launcher, or system services. " +
                    "Force Stop and Disable are separate from this restriction.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
