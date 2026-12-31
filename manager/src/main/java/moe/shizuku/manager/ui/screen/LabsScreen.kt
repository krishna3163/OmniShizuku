package moe.shizuku.manager.ui.screen

import moe.shizuku.manager.ktx.isUserUnlockedCompat

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.HapticFeedbackConstants
import moe.shizuku.manager.R
import moe.shizuku.manager.manage.ForceDark
import moe.shizuku.manager.manage.Hiding
import moe.shizuku.manager.manage.PackageTools
import moe.shizuku.manager.settings.DeveloperFeatures
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.ui.components.actions.OmniButton
import moe.shizuku.manager.ui.components.actions.OmniButtonVariant
import moe.shizuku.manager.ui.components.communication.OmniCircularProgress
import moe.shizuku.manager.ui.components.containment.OmniCard
import moe.shizuku.manager.ui.components.containment.OmniCardVariant
import moe.shizuku.manager.ui.components.feedback.OmniDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import moe.shizuku.manager.labs.common.LabCapabilityDetector
import moe.shizuku.manager.labs.common.EnvironmentSnapshot
import moe.shizuku.manager.labs.common.LabOperationHistoryStore
import moe.shizuku.manager.ui.Detail
import moe.shizuku.manager.ui.component.FeaturePlateIcon
import androidx.compose.ui.graphics.SolidColor
import moe.shizuku.manager.ui.compose.BouncyFilterChip
import moe.shizuku.manager.ui.component.ScrollToTopButton
import moe.shizuku.manager.ui.component.SegmentedCard
import moe.shizuku.manager.ui.component.SegmentedListItem
import moe.shizuku.manager.ui.televisionReturnFocus
import moe.shizuku.manager.manage.ActiveFeaturesRegistry
import moe.shizuku.manager.feature.custom.CustomLabAction
import moe.shizuku.manager.feature.custom.CustomLabEntry
import moe.shizuku.manager.feature.custom.CustomLabStore
import moe.shizuku.manager.feature.plugin.BuiltInLabVisibilityStore
import moe.shizuku.manager.feature.plugin.LabPlugin
import moe.shizuku.manager.feature.plugin.LabPluginManager
import moe.shizuku.manager.feature.plugin.LabPluginStore
import moe.shizuku.manager.feature.plugin.LabsPluginStoreCatalog
import moe.shizuku.manager.feature.plugin.LabsOfflineStoreRepository
import moe.shizuku.manager.feature.plugin.LabsStoreSyncWorker
import moe.shizuku.manager.feature.plugin.PluginKind
import moe.shizuku.manager.feature.plugin.PluginOperationResult
import moe.shizuku.manager.feature.plugin.PluginUpdateStore
import moe.shizuku.manager.feature.plugin.PluginBackupStore
import moe.shizuku.manager.feature.plugin.PreparedPluginScan
import moe.shizuku.manager.feature.plugin.StorePluginEntry
import moe.shizuku.manager.feature.registry.FeatureRegistry
import moe.shizuku.manager.module.ModuleWebViewActivity
import moe.shizuku.manager.security.safety.AntivirusVerdict
import com.topjohnwu.superuser.Shell
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.ExistingPeriodicWorkPolicy
import java.util.concurrent.TimeUnit
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.fillMaxHeight
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.wrapContentSize

/** The dot that says a feature named on a row is doing something. */
private val ActiveDotSize = 10.dp
private val VALID_PACKAGE_NAME_REGEX = Regex("""^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)+$""")

/**
 * Deliberately not a theme role.
 *
 * The palette is seeded from the wallpaper, so a role here would come out teal on a teal phone,
 * amber on an amber one - and the one thing this dot has to do is mean the same thing on every
 * device. The home screen's Restart button is a fixed blue for the same reason.
 */
private val ActiveGreen = Color(0xFF34C759)

/**
 * The things that are gone to rather than lived in.
 *
 * Every one of these was a tab of its own before, which is most of the bar's width spent on
 * screens that are largely empty when you land on them: you open the app-ops list to look one
 * app up, and you open the shell to run something and leave. A tab is for a place the app keeps
 * you in, so this is a list of the others instead, and the next one to earn a place here costs a
 * line rather than a fifth of the bar.
 *
 * It used to be a grid of tiles. A grid has to be told how many columns it is, and a count that
 * is not a multiple of that number leaves a partly empty last row - three columns and thirteen
 * features did exactly that. A list has no such arithmetic: it takes any number of rows, a long
 * name like "Hide wireless debugging" reads on one line, and it is the shape every other list in
 * the app already has.
 */

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LabsScreen(
    bottomPadding: Dp,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() },
    gridState: LazyGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() },
    onOpenDetail: (Detail) -> Unit,
    onOpenModuleWebUi: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember(context) {
        context.getSharedPreferences("labs_preferences", Context.MODE_PRIVATE)
    }
    var isGridView by rememberSaveable {
        mutableStateOf(
            if (prefs.contains("is_grid_view_v2")) {
                prefs.getBoolean("is_grid_view_v2", true)
            } else {
                prefs.edit().putBoolean("is_grid_view_v2", true).apply()
                true
            }
        )
    }
    var query by rememberSaveable { mutableStateOf("") }

    // Offline-first state
    var isOnline by remember { mutableStateOf(LabsOfflineStoreRepository.isOnline(context)) }
    val cacheEntries by LabsOfflineStoreRepository.getStoreEntriesFlow(context).collectAsStateWithLifecycle(initialValue = emptyList())
    var isCacheStale by remember { mutableStateOf(false) }
    var cacheAge by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var pendingInstalls by remember { mutableStateOf<List<LabsOfflineStoreRepository.PendingInstall>>(emptyList()) }
    var showOfflineBanner by remember { mutableStateOf(false) }

    // Schedule periodic sync (24h)
    LaunchedEffect(Unit) {
        if (context.isUserUnlockedCompat()) {
            val workRequest = PeriodicWorkRequest.Builder(LabsStoreSyncWorker::class.java, 24, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                LabsStoreSyncWorker.WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest
            )
        }
    }

    // Check cache staleness on resume
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            isOnline = LabsOfflineStoreRepository.isOnline(context)
            val stale = LabsOfflineStoreRepository.isCacheStale(context)
            isCacheStale = stale
            cacheAge = LabsOfflineStoreRepository.getCacheAge(context)
            pendingInstalls = LabsOfflineStoreRepository.getPendingInstalls(context)
            if (stale || !isOnline) {
                showOfflineBanner = true
            }
            // Try to sync on start
            LabsOfflineStoreRepository.syncIfNeeded(context)
        }
    }

    // What each feature is doing, so the list can be read without opening eight screens to find
    // out. It is the only place every one of them is in sight at once, and a hiding mode that is
    // on with apps listed looks exactly like one that is off from here.
    //
    // Re-read whenever the tab is come back to, which is when a change made in one of the lists
    // is about to be looked at.
    var refresh by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf<Set<Detail>>(emptySet()) }
    var essentialsHubUnlocked by remember {
        mutableStateOf(DeveloperFeatures.isEssentialsHubUnlocked(context))
    }
    var isDefaultInstaller by remember { mutableStateOf(isOmniShizukuDefaultInstaller(context)) }

    // The user's own rows and installable plugins. Kept in step by the Plugin Hub and
    // refreshed whenever the tab resumes so external APK installs/uninstalls show immediately.
    var customEntries by remember { mutableStateOf(CustomLabStore.load(context)) }
    var plugins by remember { mutableStateOf<List<LabPlugin>>(emptyList()) }
    var disabledBuiltIns by remember { mutableStateOf(BuiltInLabVisibilityStore.loadDisabled(context)) }
    var hiddenCuratedCount by remember { mutableIntStateOf(LabPluginStore.loadHiddenCuratedIds(context).size) }
    var showPluginHubDialog by rememberSaveable { mutableStateOf(false) }
    var showGuideDialog by rememberSaveable { mutableStateOf(false) }
    var showAiAssistantDialog by rememberSaveable { mutableStateOf(false) }
    var showUploadDialog by rememberSaveable { mutableStateOf(false) }
    var pendingAuditPlugin by remember { mutableStateOf<Pair<StorePluginEntry, LabPlugin>?>(null) }
    var pendingAntivirusScan by remember { mutableStateOf<PreparedPluginScan.Scanned?>(null) }
    // Track pending system installer confirmation (package name, plugin name)
    var pendingSystemInstall by remember { mutableStateOf<Pair<String, String>?>(null) }
    var busyPluginId by remember { mutableStateOf<String?>(null) }
    var hubStatusMessage by remember { mutableStateOf<String?>(null) }
    var pendingPluginAction by remember { mutableStateOf<LabPlugin?>(null) }
    var pendingRemoveBuiltIn by remember { mutableStateOf<Pair<Detail, String>?>(null) }
    var pendingShellCommand by remember { mutableStateOf<CustomLabEntry?>(null) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val hapticView = LocalView.current
    val openModuleWebUi: (String) -> Unit = { moduleId ->
        if (onOpenModuleWebUi != null) {
            onOpenModuleWebUi(moduleId)
        } else {
            runCatching {
                context.startActivity(
                    Intent(context, ModuleWebViewActivity::class.java)
                        .putExtra(ModuleWebViewActivity.EXTRA_MODULE_ID, moduleId)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
    fun reloadPluginState() {
        scope.launch {
            plugins = LabPluginManager.loadPlugins(context)
            disabledBuiltIns = BuiltInLabVisibilityStore.loadDisabled(context)
            hiddenCuratedCount = LabPluginStore.loadHiddenCuratedIds(context).size
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refresh++
        essentialsHubUnlocked = DeveloperFeatures.isEssentialsHubUnlocked(context)
        isDefaultInstaller = isOmniShizukuDefaultInstaller(context)
        // Check if any pending system installer confirmation completed
        pendingSystemInstall?.let { (pkgName, pluginName) ->
            if (LabPluginManager.checkPendingInstall(context, pkgName)) {
                Log.d("LabsScreen", "Pending system install completed: $pkgName ($pluginName)")
                Toast.makeText(context, "$pluginName installed successfully!", Toast.LENGTH_SHORT).show()
                pendingSystemInstall = null
                refresh++ // Trigger reload via LaunchedEffect
            }
        }
        // Process queued offline installs when coming online
        if (isOnline && pendingInstalls.isNotEmpty()) {
            scope.launch {
                LabsOfflineStoreRepository.processPendingInstalls(
                    context = context,
                    onStatus = { hubStatusMessage = it },
                    onResult = { name, result ->
                        hubStatusMessage = LabPluginManager.handleResultInUi(context, result, openModuleWebUi)
                    }
                )
                pendingInstalls = LabsOfflineStoreRepository.getPendingInstalls(context)
            }
        }
    }
    LaunchedEffect(refresh) {
        active = withContext(Dispatchers.IO) { ActiveFeaturesRegistry.getActiveDetails(context) }
        plugins = LabPluginManager.loadPlugins(context)
        disabledBuiltIns = BuiltInLabVisibilityStore.loadDisabled(context)
        hiddenCuratedCount = LabPluginStore.loadHiddenCuratedIds(context).size
        if (LabPluginManager.syncRemoteLabsCatalog(context)) {
            plugins = LabPluginManager.loadPlugins(context)
        }
    }
    // The full Labs catalogue. Descriptive terms are indexed alongside the visible names so a
    // search can find common alternate names without adding duplicate entries to the list.
    val builtInEntries = remember {
        listOf(
            // 1. App Management
            LabEntry(
                R.string.tab_manage, Icons.Outlined.AdminPanelSettings, Detail.APP_OPS,
                LabCategory.APP_MANAGEMENT, "app permissions app ops"
            ),
            LabEntry(
                AppToggleFeature.FIREWALL.titleRes,
                AppToggleFeature.FIREWALL.icon,
                Detail.FIREWALL,
                LabCategory.APP_MANAGEMENT,
                "network block internet deny"
            ),
            LabEntry(
                AppToggleFeature.AUTOSTART.titleRes,
                AppToggleFeature.AUTOSTART.icon,
                Detail.AUTOSTART,
                LabCategory.APP_MANAGEMENT,
                "background execution run_any_in_background auto start startup launch at boot"
            ),
            LabEntry(
                R.string.tab_hiding, Icons.Outlined.VisibilityOff, Detail.HIDING,
                LabCategory.APP_MANAGEMENT, "hide apps packages"
            ),
            LabEntry(
                R.string.tab_force_dark, Icons.Outlined.Contrast, Detail.FORCE_DARK,
                LabCategory.APP_MANAGEMENT, "dark mode applications"
            ),
            LabEntry(
                R.string.tab_debloater, Icons.Outlined.CleaningServices, Detail.DEBLOATER,
                LabCategory.APP_MANAGEMENT, "debloat remove uninstall apps"
            ),
            LabEntry(
                R.string.tab_freezer, Icons.Outlined.AcUnit, Detail.FREEZER,
                LabCategory.APP_MANAGEMENT, "freeze suspend applications"
            ),
            LabEntry(
                R.string.lab_active_app_monitor, Icons.Outlined.Terminal, Detail.ACTIVE_APP_MONITOR,
                LabCategory.APP_MANAGEMENT,
                "running apps services processes developer options stop force stop active app monitor pid rss pss memory cpu"
            ),

            // 2. Device & Power
            LabEntry(
                R.string.essentials_battery_center_title, Icons.Outlined.BatteryChargingFull, Detail.BATTERY_CENTER,
                LabCategory.DEVICE_POWER, "battery health charging cycle"
            ),
            LabEntry(
                R.string.tab_power, Icons.Outlined.PowerSettingsNew, Detail.POWER,
                LabCategory.DEVICE_POWER, "power menu reboot"
            ),
            LabEntry(
                R.string.essentials_pocket_mode_title, Icons.Outlined.PhonelinkLock, Detail.POCKET_MODE,
                LabCategory.DEVICE_POWER, "pocket proximity lock"
            ),
            LabEntry(
                icon = Icons.Outlined.Speed,
                detail = Detail.GAME_BOOST,
                category = LabCategory.DEVICE_POWER,
                searchTerms = "game boost optimize preset refresh rate animation blur touch dns vulkan recording heat alert",
                labelString = "Game Boost & Optimize"
            ),
            LabEntry(
                R.string.tab_enforce_doze, Icons.Outlined.Bedtime, Detail.ENFORCE_DOZE,
                LabCategory.DEVICE_POWER, "doze battery idle"
            ),
            LabEntry(
                R.string.lab_caffeinate,
                Icons.Outlined.Coffee,
                Detail.CAFFEINATE,
                LabCategory.DEVICE_POWER,
                "caffeinate keep screen awake display timeout wake lock awake tile"
            ),

            // 3. Network & Connectivity
            LabEntry(
                R.string.tab_local_vpn, Icons.Outlined.VpnKey, Detail.LOCAL_VPN,
                LabCategory.NETWORK_CONNECTIVITY, "local vpn dns doh dot adblock tracker filter split tunnel diagnostics",
                isBeta = true
            ),
            LabEntry(
                R.string.tab_ghost_network_controller, Icons.Outlined.CellTower, Detail.GHOST_NETWORK_CONTROLLER,
                LabCategory.NETWORK_CONNECTIVITY, "ghost network telephony sim presets scheduling diagnostics",
                isBeta = true
            ),
            LabEntry(
                R.string.tab_private_dns, Icons.Outlined.Dns, Detail.PRIVATE_DNS,
                LabCategory.NETWORK_CONNECTIVITY, "dns domain name server"
            ),
            LabEntry(
                R.string.tab_wifi_passwords, Icons.Outlined.Password, Detail.WIFI_PASSWORDS,
                LabCategory.NETWORK_CONNECTIVITY, "wireless network credentials"
            ),
            LabEntry(
                R.string.tab_carrier_tether, Icons.Outlined.WifiTethering, Detail.TETHER,
                LabCategory.NETWORK_CONNECTIVITY, "hotspot tethering bypass proxy vpn"
            ),
            LabEntry(
                icon = Icons.Outlined.CellTower,
                detail = Detail.SIGNAL_LOCK,
                category = LabCategory.NETWORK_CONNECTIVITY,
                searchTerms = "signal lock band lock cell lock plmn earfcn arfcn pci 4g lte 5g nr wcdma gsm volte vowifi radio hal modem at console",
                labelString = "SignalLock"
            ),
            LabEntry(
                icon = Icons.Outlined.LocationOn,
                detail = Detail.LOCATION_SIMULATION,
                category = LabCategory.NETWORK_CONNECTIVITY,
                searchTerms = "location simulation mock gps coordinates route saved",
                labelString = "Location Simulation",
                isBeta = true
            ),
            LabEntry(
                R.string.lab_shizuwall,
                Icons.Outlined.Shield,
                Detail.SHIZUWALL,
                LabCategory.NETWORK_CONNECTIVITY,
                "shizuwall firewall network block internet security socket trackers iptables"
            ),

            // 4. Audio & Media
            LabEntry(
                R.string.lab_sound_master, Icons.Outlined.Equalizer, Detail.SOUND_MASTER,
                LabCategory.AUDIO_MEDIA, "per app volume soundmaster routing mixer equalizer"
            ),
            LabEntry(
                R.string.tab_audio_master, Icons.AutoMirrored.Outlined.VolumeUp, Detail.AUDIO_MASTER,
                LabCategory.AUDIO_MEDIA, "volume sound audio"
            ),
            LabEntry(
                R.string.lab_mixed_audio, Icons.Outlined.GraphicEq, Detail.MIXED_AUDIO,
                LabCategory.AUDIO_MEDIA, "mixed audio appops focus multiple stream volume"
            ),
            LabEntry(
                R.string.lab_custom_sound, Icons.AutoMirrored.Outlined.VolumeUp, Detail.CUSTOM_SOUND,
                LabCategory.AUDIO_MEDIA, "custom sound ringtone notification alarm import restore"
            ),
            LabEntry(
                R.string.lab_custom_haptic, Icons.Outlined.Speed, Detail.CUSTOM_HAPTIC,
                LabCategory.AUDIO_MEDIA, "custom haptic vibration pattern editor intensity waveform"
            ),
            LabEntry(
                R.string.lab_volume_booster, Icons.AutoMirrored.Outlined.VolumeUp, Detail.VOLUME_BOOSTER,
                LabCategory.AUDIO_MEDIA, "volume booster stream loudness dsp preset history"
            ),
            LabEntry(
                R.string.lab_bass_booster, Icons.Outlined.GraphicEq, Detail.BASS_BOOSTER,
                LabCategory.AUDIO_MEDIA, "bass booster subwoofer equalizer 31hz 62hz 125hz preset"
            ),
            LabEntry(
                R.string.lab_call_recorder, Icons.Outlined.Call, Detail.CALL_RECORDER,
                LabCategory.AUDIO_MEDIA, "call recorder voice audio capture history playback privacy",
                isBeta = true
            ),
            LabEntry(
                R.string.universalpip, Icons.Outlined.PictureInPictureAlt, Detail.UNIVERSAL_PIP,
                LabCategory.AUDIO_MEDIA, "force pip picture in picture virtual display floating window",
                isBeta = true
            ),

            // 5. Display & Personalization
            LabEntry(
                R.string.tab_display, Icons.Outlined.DisplaySettings, Detail.DISPLAY,
                LabCategory.DISPLAY_PERSONALIZATION, "screen resolution density"
            ),
            LabEntry(
                R.string.tab_rotation, Icons.Outlined.ScreenRotation, Detail.ROTATION,
                LabCategory.DISPLAY_PERSONALIZATION, "per app screen rotation portrait landscape auto orientation"
            ),
            LabEntry(
                R.string.lab_theme_patcher, Icons.Outlined.ColorLens, Detail.THEME_PATCHER,
                LabCategory.DISPLAY_PERSONALIZATION, "theme patcher customization colors styles"
            ),
            LabEntry(
                "Theme Settings", Icons.Outlined.Palette, Detail.THEME_SETTINGS,
                LabCategory.DISPLAY_PERSONALIZATION, "theme settings material you dynamic color customization"
            ),
            LabEntry(
                "Wallpaper Labs", Icons.Outlined.Science, Detail.WALLPAPER_LABS,
                LabCategory.DISPLAY_PERSONALIZATION, "wallpaper labs experiments palette parallax blur live video api"
            ),
            LabEntry(
                "Wallpaper Studio", Icons.Outlined.Wallpaper, Detail.WALLPAPER,
                LabCategory.DISPLAY_PERSONALIZATION, "wallpaper studio hd 4k material you editor download collections"
            ),
            LabEntry(
                R.string.tab_systemui_tuner, Icons.Outlined.Tune, Detail.SYSTEMUI_TUNER,
                LabCategory.DISPLAY_PERSONALIZATION, "system ui settings status bar"
            ),
            LabEntry(
                R.string.lab_quick_tiles,
                Icons.Outlined.DashboardCustomize,
                Detail.QUICK_TILES,
                LabCategory.DISPLAY_PERSONALIZATION,
                "quick settings tiles private dns usb debugging auto revert toggle qs panel shortcut"
            ),

            // 6. Privacy & Security
            LabEntry(
                R.string.settings_permissions, Icons.Outlined.VerifiedUser, Detail.PERMISSIONS,
                LabCategory.PRIVACY_SECURITY, "permission access grant revoke manage"
            ),
            LabEntry(
                R.string.tab_screen_security, Icons.Outlined.ScreenshotMonitor, Detail.SECURITY,
                LabCategory.PRIVACY_SECURITY, "screen capture protection secure record screenshot drm restriction"
            ),
            LabEntry(
                R.string.lab_dfroot,
                Icons.Outlined.DeveloperMode,
                Detail.DFROOT,
                LabCategory.PRIVACY_SECURITY,
                "root privilege check su shizuku uid environment"
            ),
            LabEntry(
                R.string.tools_stealth, Icons.Outlined.HideSource, Detail.STEALTH,
                LabCategory.PRIVACY_SECURITY, "hide shizuku root detection bypass detection"
            ),

            // 7. Automation & Smart Controls
            LabEntry(
                R.string.tab_autodnd, Icons.Outlined.DoNotDisturbOn, Detail.AUTODND,
                LabCategory.AUTOMATION, "do not disturb notifications zen mode silence alerts"
            ),
            LabEntry(
                R.string.lab_advanced_gestures, Icons.Outlined.Speed, Detail.ADVANCED_GESTURES,
                LabCategory.AUTOMATION, "back tap twist camera flip dnd shake torch gestures"
            ),
            LabEntry(
                R.string.tab_activities, Icons.Outlined.Widgets, Detail.ACTIVITIES,
                LabCategory.AUTOMATION, "launch activities"
            ),
            LabEntry(
                R.string.intents_title, Icons.Outlined.Bolt, Detail.INTENTS,
                LabCategory.AUTOMATION, "intent activity broadcast fire component"
            ),
            LabEntry(
                R.string.essentials_shut_up_title, Icons.AutoMirrored.Outlined.VolumeOff, Detail.SHUT_UP,
                LabCategory.AUTOMATION, "shut up mute apps"
            ),
            LabEntry(
                R.string.lab_multi_device_shizuku,
                Icons.Outlined.Devices,
                Detail.MULTI_DEVICE_SHIZUKU,
                LabCategory.AUTOMATION,
                "multi device shizuku remote adb wireless pairing management"
            ),
            LabEntry(
                icon = Icons.Outlined.AutoAwesome,
                detail = Detail.OMNI_PLUS_SUITE,
                category = LabCategory.AUTOMATION,
                searchTerms = "omni plus suite startup root compat experimental",
                labelString = "Plus Suite & Experimental",
                isBeta = true
            ),

            // 8. Developer & Diagnostics
            LabEntry(
                R.string.tab_shell, Icons.Outlined.Terminal, Detail.SHELL,
                LabCategory.DEVELOPER_DIAGNOSTICS, "command line shell"
            ),
            LabEntry(
                R.string.localshell, Icons.Outlined.Code, Detail.LOCAL_SHELL,
                LabCategory.DEVELOPER_DIAGNOSTICS, "localshell raw adb command intentshell script"
            ),
            LabEntry(
                R.string.tools_terminal, Icons.Outlined.Terminal, Detail.TERMINAL,
                LabCategory.DEVELOPER_DIAGNOSTICS, "terminal command prompt bash sh"
            ),
            LabEntry(
                R.string.tab_log, Icons.AutoMirrored.Outlined.ReceiptLong, Detail.LOG,
                LabCategory.DEVELOPER_DIAGNOSTICS, "logs diagnostics"
            ),
            LabEntry(
                R.string.tab_device_info, Icons.Outlined.PhoneAndroid, Detail.DEVICE_INFO,
                LabCategory.DEVELOPER_DIAGNOSTICS, "device details phone hardware"
            ),
            LabEntry(
                R.string.tab_files, Icons.Outlined.FolderOpen, Detail.FILES,
                LabCategory.DEVELOPER_DIAGNOSTICS, "file manager browse"
            ),
            LabEntry(
                R.string.tab_install, Icons.Outlined.InstallMobile, Detail.INSTALL,
                LabCategory.DEVELOPER_DIAGNOSTICS,
                "install apk package apks apkm xapk split bundle bulk zip shizuku"
            ),
            LabEntry(
                "AI Settings Assistant", Icons.Outlined.AutoAwesome, Detail.SETTINGS_ASSISTANT,
                LabCategory.DEVELOPER_DIAGNOSTICS, "ai assistant settings search gemini nano embedding natural language help"
            ),
            *(if (moe.shizuku.manager.BuildConfig.DOLPHY_INCLUDED) {
                arrayOf(
                    LabEntry(
                        "Dolphy Hardware Lab", Icons.Outlined.Memory, Detail.DOLPHY,
                        LabCategory.DEVELOPER_DIAGNOSTICS, "dolphy hardware lab ble nfc ir flipper plugins companion"
                    )
                )
            } else {
                emptyArray()
            }),

            // 9. Plugins & Extensions
            LabEntry(
                "Labs Store", Icons.Outlined.Storefront, Detail.LABS_STORE,
                LabCategory.PLUGINS_EXTENSIONS, "labs store plugin market zip apk github audit install"
            ),
            LabEntry(
                R.string.lab_more_apps, Icons.Outlined.ShoppingBag, Detail.MORE_APPS,
                LabCategory.PLUGINS_EXTENSIONS, "more applications discover shizuku store repository"
            ),
        )
    }

    // Added last so they get a section of their own at the end of the list: a custom row is a
    // shortcut, and a shortcut sorted in among the built-in tools would be hard to tell apart
    // from one.
    val cachedStoreEntries = remember(cacheEntries, context) {
        cacheEntries.map { entry ->
            LabEntry(
                labelString = entry.name,
                icon = Icons.Outlined.Extension,
                detail = null,
                category = LabCategory.PLUGINS_EXTENSIONS,
                searchTerms = "${entry.name} ${entry.description} ${entry.author} ${entry.category} ${entry.repoFullName}",
                packageName = entry.packageName,
                releaseUrl = entry.htmlUrl,
                plugin = LabPlugin(
                    definition = entry.toLabPluginDefinition(),
                    installed = false,
                    enabled = false,
                ),
            )
        }
    }

    val hostedBuiltInPluginIds = remember(disabledBuiltIns) {
        buildSet {
            if (Detail.DEBLOATER !in disabledBuiltIns) add("plugin.debloater")
            if (Detail.ENFORCE_DOZE !in disabledBuiltIns) add("plugin.enforcedoze")
            if (moe.shizuku.manager.BuildConfig.DOLPHY_INCLUDED && Detail.DOLPHY !in disabledBuiltIns) add("plugin.dolphy")
            if (Detail.SYSTEMUI_TUNER !in disabledBuiltIns) add("module.systemui_tuner")
        }
    }

    val entries = remember(builtInEntries, plugins, customEntries, cachedStoreEntries, hostedBuiltInPluginIds) {
        val visibleBuiltIns = builtInEntries.filterNot { it.detail != null && it.detail in disabledBuiltIns }
        val nonHostedPlugins = LabPluginManager.sortForDisplay(plugins)
            .filterNot { it.id in hostedBuiltInPluginIds }
        val knownPluginIds = buildSet {
            addAll(hostedBuiltInPluginIds)
            nonHostedPlugins.forEach { add(it.id) }
            customEntries.forEach { add(it.id) }
        }
        visibleBuiltIns +
            nonHostedPlugins.map { it.asLabEntry() } +
            customEntries.map { it.asLabEntry() } +
            cachedStoreEntries.filterNot { it.plugin?.id in knownPluginIds }
    }

    var selectedCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCategory = remember(selectedCategoryName) {
        selectedCategoryName?.let { name -> LabCategory.entries.firstOrNull { it.name == name } }
    }
    var statusFilter by rememberSaveable { mutableStateOf(LabStatusFilter.ALL) }
    var sortOption by rememberSaveable { mutableStateOf(LabSortOption.DEFAULT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var favorites by remember { mutableStateOf(LabsRegistry.loadFavorites(context)) }
    var recents by remember { mutableStateOf(LabsRegistry.loadRecents(context)) }
    var usageCounts by remember { mutableStateOf(LabsRegistry.loadUsageCounts(context)) }

    val visibleEntries = entries
    val categoryCounts = remember(visibleEntries) {
        visibleEntries.groupingBy { it.category }.eachCount()
    }

    val filteredByFilter = remember(
        visibleEntries,
        selectedCategory,
        statusFilter,
        favorites,
        context
    ) {
        visibleEntries.filter { entry ->
            if (selectedCategory != null && entry.category != selectedCategory) return@filter false
            when (statusFilter) {
                LabStatusFilter.ALL -> true
                LabStatusFilter.FAVORITES -> entry.key() in favorites
                LabStatusFilter.INSTALLED -> entry.plugin == null || entry.plugin.installed
                LabStatusFilter.AVAILABLE -> entry.plugin != null && !entry.plugin.installed
                LabStatusFilter.BETA -> entry.isBeta || entry.detail?.let { FeatureRegistry.get(it)?.experimental } == true
                LabStatusFilter.COMPATIBLE -> LabsRegistry.isCompatible(context, entry.detail)
            }
        }
    }
    val displayEntries = remember(filteredByFilter, context) {
        filteredByFilter.map { entry ->
            LabDisplayEntry(
                entry = entry,
                label = entry.labelString ?: if (entry.labelRes != 0) context.getString(entry.labelRes) else "",
                categoryLabel = entry.category.title,
                categoryDescription = entry.category.description
            )
        }
    }
    val searchItems = remember(displayEntries) {
        displayEntries.map { row ->
            val registryKeywords = row.entry.detail
                ?.let { FeatureRegistry.get(it)?.searchKeywords?.joinToString(" ") }
                .orEmpty()
            val synonyms = LabsRegistry.synonymsFor(row.entry.detail)
            LabsSearchItem(
                value = row,
                name = row.label,
                description = "${row.entry.searchTerms} $registryKeywords $synonyms",
                aliases = "$registryKeywords $synonyms",
                category = row.categoryLabel
            )
        }
    }
    val groupedEntries = remember(searchItems, query, sortOption, usageCounts, recents) {
        val filteredEntries = filterLabsSearchItems(searchItems, query).map { it.value }
        val sortedEntries = when (sortOption) {
            LabSortOption.DEFAULT -> filteredEntries
            LabSortOption.AZ -> filteredEntries.sortedBy { it.label.lowercase() }
            LabSortOption.MOST_USED -> filteredEntries.sortedByDescending { usageCounts[it.entry.key()] ?: 0 }
            LabSortOption.RECENT -> {
                val rank = recents.withIndex().associate { (idx, id) -> id to idx }
                filteredEntries.sortedBy { rank[it.entry.key()] ?: Int.MAX_VALUE }
            }
        }
        sortedEntries
            .groupBy { it.entry.category }
            .toSortedMap(compareBy { it.ordinal })
    }

    fun runInstallPlugin(plugin: LabPlugin) {
        if (busyPluginId != null) return
        busyPluginId = plugin.id
        hubStatusMessage = "15% · Downloading & scanning ${plugin.name}..."
        scope.launch {
            var step = 25
            when (val prep = LabPluginManager.prepareAndScanPlugin(context, plugin.definition) { msg ->
                step = (step + 20).coerceAtMost(95)
                hubStatusMessage = "$step% · $msg"
            }) {
                is PreparedPluginScan.Scanned -> {
                    hubStatusMessage = null
                    pendingAntivirusScan = prep
                }
                is PreparedPluginScan.FallbackBrowser -> {
                    hubStatusMessage = null
                    moe.shizuku.manager.utils.CustomTabsHelper.launchUrlOrCopy(context, prep.url)
                }
                is PreparedPluginScan.InstalledDirectly -> {
                    hubStatusMessage = prep.message
                    Toast.makeText(context, prep.message, Toast.LENGTH_LONG).show()
                }
                is PreparedPluginScan.Error -> {
                    hubStatusMessage = prep.message
                    Toast.makeText(context, prep.message, Toast.LENGTH_LONG).show()
                }
            }
            busyPluginId = null
            reloadPluginState()
        }
    }

    fun requestInstallPlugin(plugin: LabPlugin) {
        if (busyPluginId != null) return

        // Queue for offline installation if not online
        if (!isOnline) {
            scope.launch {
                LabsOfflineStoreRepository.addPendingInstall(context, plugin.id, plugin.name)
                pendingInstalls = LabsOfflineStoreRepository.getPendingInstalls(context)
                showOfflineBanner = true
                hubStatusMessage = "${plugin.name} queued for installation when online"
                Toast.makeText(context, "Queued for install when online", Toast.LENGTH_SHORT).show()
            }
            return
        }

        val def = plugin.definition
        val repo = def.githubRepo.orEmpty()
        if (repo.isNotBlank() || !def.zipUrl.isNullOrBlank() || !def.apkUrl.isNullOrBlank()) {
            val seedMatch = LabsPluginStoreCatalog.seedEntries().firstOrNull { it.id == def.id }
            val storeEntry = seedMatch ?: StorePluginEntry(
                id = def.id,
                name = def.name,
                description = def.description,
                author = repo.substringBefore('/').ifBlank { "Community" },
                repoFullName = repo,
                htmlUrl = if (repo.isNotBlank()) "https://github.com/$repo" else def.releaseUrl.orEmpty(),
                category = def.category,
                kind = def.kind,
                packageName = def.packageName,
                moduleId = def.moduleId,
                zipUrl = def.zipUrl,
                apkUrl = def.apkUrl,
                sourceArchiveUrl = def.zipUrl ?: LabsPluginStoreCatalog.defaultSourceArchiveUrl(repo),
                requiresShizuku = def.requiresShizuku,
                verifiedByCurator = def.curated,
                stars = 0,
            )
            pendingAuditPlugin = storeEntry to plugin
        } else {
            runInstallPlugin(plugin)
        }
    }

    fun runLaunchPlugin(plugin: LabPlugin) {
        if (busyPluginId != null) return
        if (!plugin.installed) {
            requestInstallPlugin(plugin)
            return
        }
        scope.launch {
            val result = LabPluginManager.launchPlugin(context, plugin)
            val toastMsg = LabPluginManager.handleResultInUi(context, result, openModuleWebUi)
            hubStatusMessage = toastMsg
            if (!toastMsg.isNullOrBlank()) {
                Toast.makeText(context, toastMsg, Toast.LENGTH_LONG).show()
            }
            reloadPluginState()
        }
    }

    fun runUninstallPlugin(plugin: LabPlugin) {
        if (busyPluginId != null) return
        busyPluginId = plugin.id
        scope.launch {
            val result = LabPluginManager.uninstallPlugin(context, plugin)
            val toastMsg = LabPluginManager.handleResultInUi(context, result, openModuleWebUi)
            hubStatusMessage = toastMsg
            if (!toastMsg.isNullOrBlank()) {
                Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
            }
            busyPluginId = null
            reloadPluginState()
        }
    }

    fun checkForUpdates() {
        if (busyPluginId != null) return
        busyPluginId = "check-updates"
        hubStatusMessage = "Checking for plugin updates..."
        scope.launch {
            val updates = PluginUpdateStore.checkForUpdates(context, plugins)
            val updateCount = updates.count { it.value != null }
            if (updateCount > 0) {
                hubStatusMessage = "Found $updateCount plugin update(s) available!"
                Toast.makeText(context, "Found $updateCount plugin update(s)", Toast.LENGTH_LONG).show()
            } else {
                hubStatusMessage = "All plugins are up to date."
                Toast.makeText(context, "All plugins are up to date", Toast.LENGTH_SHORT).show()
            }
            busyPluginId = null
            reloadPluginState()
        }
    }

    val onEntryClick: (LabEntry) -> Unit = { entry ->
        val entryKey = entry.key()
        LabsRegistry.recordUse(context, entryKey)
        recents = LabsRegistry.loadRecents(context)
        usageCounts = LabsRegistry.loadUsageCounts(context)
        val custom = entry.custom
        val plugin = entry.plugin
        when {
            plugin != null -> runLaunchPlugin(plugin)
            custom != null && custom.action == CustomLabAction.SHELL -> pendingShellCommand = custom
            custom != null -> runCustomLabAction(context, custom)
            entry.packageName != null && entry.releaseUrl != null ->
                openCompanionTool(context, entry.packageName, entry.releaseUrl)
            else -> entry.detail?.let(onOpenDetail)
        }
    }

    val onEntryLongClick: (LabEntry, String) -> Unit = { entry, label ->
        when {
            entry.plugin != null -> pendingPluginAction = entry.plugin
            entry.detail != null && entry.detail != Detail.MORE_APPS && entry.detail != Detail.LABS_STORE -> {
                pendingRemoveBuiltIn = entry.detail to label
            }
            entry.custom != null -> showPluginHubDialog = true
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.tab_labs),
                    maxLines = 1,
                    softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            },
            actions = {
                IconButton(onClick = { onOpenDetail(Detail.LABS_STORE) }) {
                    Icon(
                        imageVector = Icons.Outlined.Storefront,
                        contentDescription = "Labs Store"
                    )
                }
                IconButton(onClick = { showAiAssistantDialog = true }) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = "AI Assistant"
                    )
                }
                IconButton(onClick = { showGuideDialog = true }) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "Plugin Maker & AI Guide"
                    )
                }
                IconButton(onClick = { showPluginHubDialog = true }) {
                    Icon(
                        imageVector = Icons.Outlined.Extension,
                        contentDescription = "Manage Labs Plugins"
                    )
                }
                IconButton(
                    onClick = {
                        isGridView = !isGridView
                        prefs.edit().putBoolean("is_grid_view_v2", isGridView).apply()
                    }
                ) {
                    Icon(
                        imageVector = if (isGridView) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                        contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view"
                    )
                }
            }
        )

        androidx.compose.animation.AnimatedVisibility(
            visible = !isOnline || isCacheStale,
            enter = androidx.compose.animation.expandVertically(),
            exit = androidx.compose.animation.shrinkVertically()
        ) {
            val containerColor = if (!isOnline) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.secondaryContainer
            }
            val contentColor = if (!isOnline) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSecondaryContainer
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = containerColor,
                contentColor = contentColor,
                onClick = {
                    scope.launch {
                        LabsOfflineStoreRepository.syncIfNeeded(context)
                        isOnline = LabsOfflineStoreRepository.isOnline(context)
                        isCacheStale = LabsOfflineStoreRepository.isCacheStale(context)
                        cacheAge = LabsOfflineStoreRepository.getCacheAge(context)
                    }
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (!isOnline) Icons.Outlined.CloudOff else Icons.Outlined.WarningAmber,
                        contentDescription = if (!isOnline) "Offline" else "Stale cache",
                        modifier = Modifier.size(16.dp),
                        tint = contentColor
                    )
                    Text(
                        text = if (!isOnline) stringResource(R.string.labs_offline_mode)
                        else stringResource(R.string.labs_cache_stale),
                        style = MaterialTheme.typography.labelMedium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isOnline) {
                        Text(
                            text = "Tap to sync",
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("labs_search_input"),
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = OmniTokens.brandPrimary(),
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            placeholder = { Text("Search tools, features, or actions...") },
            leadingIcon = {
                Icon(
                    Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            Icons.Filled.Clear,
                            contentDescription = stringResource(R.string.labs_clear_search)
                        )
                    }
                }
            } else {
                null
            }
        )

        // Material 3 Category, Status/Sort, and Recent filter rows — collapse on scroll down, expand on scroll up.
        var showFilterRows by remember { mutableStateOf(true) }
        LaunchedEffect(isGridView, listState, gridState) {
            var prevIndex = if (isGridView) gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
            var prevOffset = if (isGridView) gridState.firstVisibleItemScrollOffset else listState.firstVisibleItemScrollOffset
            androidx.compose.runtime.snapshotFlow {
                if (isGridView) {
                    gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
                } else {
                    listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                }
            }.collect { (index, offset) ->
                if (index == 0 && offset <= 12) {
                    showFilterRows = true
                } else {
                    val scrolledDown = index > prevIndex || (index == prevIndex && offset > prevOffset + 24)
                    val scrolledUp = index < prevIndex || (index == prevIndex && offset + 24 < prevOffset)
                    if (scrolledDown) {
                        showFilterRows = false
                    } else if (scrolledUp) {
                        showFilterRows = true
                    }
                }
                prevIndex = index
                prevOffset = offset
            }
        }

        val recentRows = remember(recents, visibleEntries, context) {
            val byKey = visibleEntries.associateBy { it.key() }
            recents.mapNotNull { id ->
                val e = byKey[id] ?: return@mapNotNull null
                val lbl = e.labelString ?: if (e.labelRes != 0) context.getString(e.labelRes) else ""
                e to lbl
            }.take(6)
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = showFilterRows,
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Material 3 Category Filter Chips (9 functional categories)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategoryName = null },
                        label = { Text("All (${visibleEntries.size})") }
                    )
                    LabCategory.entries.forEach { cat ->
                        val count = categoryCounts[cat] ?: 0
                        if (count > 0) {
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = {
                                    selectedCategoryName = if (selectedCategory == cat) null else cat.name
                                },
                                label = { Text("${cat.title} ($count)") }
                            )
                        }
                    }
                }

                // Material 3 Status Filters & Sort Options
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LabStatusFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = statusFilter == filter,
                            onClick = { statusFilter = filter },
                            leadingIcon = if (filter == LabStatusFilter.FAVORITES) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = { Text(filter.label) }
                        )
                    }
                    Box {
                        FilterChip(
                            selected = sortOption != LabSortOption.DEFAULT,
                            onClick = { showSortMenu = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.FilterList,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Sort: ${sortOption.label}") }
                        )
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            LabSortOption.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt.label) },
                                    onClick = {
                                        sortOption = opt
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Recently Used quick-access strip
                if (recentRows.isNotEmpty() && query.isBlank() && selectedCategory == null && statusFilter == LabStatusFilter.ALL) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        recentRows.forEach { (recentEntry, recentLabel) ->
                            FilterChip(
                                selected = false,
                                onClick = { onEntryClick(recentEntry) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = recentEntry.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(recentLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            }
        }

        var hideDefaultInstallerBanner by remember {
            mutableStateOf(prefs.getBoolean("labs_hide_default_installer_banner", false))
        }

        androidx.compose.animation.AnimatedVisibility(visible = !hideDefaultInstallerBanner) {
            Card(
                onClick = { openDefaultAppsSettings(context) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isDefaultInstaller) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ),
                shape = RoundedCornerShape(24.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isDefaultInstaller) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = if (isDefaultInstaller) {
                                    Icons.Outlined.CheckCircle
                                } else {
                                    Icons.Outlined.InstallMobile
                                },
                                contentDescription = null,
                                tint = if (isDefaultInstaller) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSecondary
                                }
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = if (isDefaultInstaller) {
                                "OmniShizuku is the default installer"
                            } else {
                                "Set OmniShizuku as default installer"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDefaultInstaller) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                        Text(
                            text = if (isDefaultInstaller) {
                                "APK and split-package installs are routed through OmniShizuku"
                            } else {
                                "Open Android settings to approve OmniShizuku"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = {
                            hideDefaultInstallerBanner = true
                            prefs.edit().putBoolean("labs_hide_default_installer_banner", true).apply()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Clear,
                            contentDescription = "Dismiss",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            var lastQuery by rememberSaveable { mutableStateOf<String?>(null) }
            LaunchedEffect(query) {
                if (lastQuery != null && lastQuery != query) {
                    listState.scrollToItem(0)
                    gridState.scrollToItem(0)
                }
                lastQuery = query
            }

            val pullRefreshState = rememberPullToRefreshState()
            var isRefreshing by remember { mutableStateOf(false) }
            val onPullRefresh: () -> Unit = {
                if (!isRefreshing) {
                    isRefreshing = true
                    scope.launch {
                        runCatching { LabsOfflineStoreRepository.syncIfNeeded(context, force = true) }
                        isRefreshing = false
                    }
                }
            }

            if (isGridView) {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onPullRefresh,
                    state = pullRefreshState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 150.dp),
                        state = gridState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("labs_items_list"),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 10.dp,
                            end = 16.dp,
                            bottom = bottomPadding + 24.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (groupedEntries.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "empty-search-grid") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = stringResource(R.string.labs_search_empty_title),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = stringResource(R.string.labs_search_empty_message),
                                        modifier = Modifier.padding(top = 6.dp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        onClick = { query = "" },
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        Text(stringResource(R.string.labs_clear_search))
                                    }
                                }
                            }
                        } else {
                            groupedEntries.forEach { (category, rows) ->
                                item(span = { GridItemSpan(maxLineSpan) }, key = "category-${category.name}") {
                                    LabsCategoryHeader(
                                        title = rows.first().categoryLabel,
                                        description = rows.first().categoryDescription,
                                        count = rows.size
                                    )
                                }
                                items(
                                    items = rows,
                                    key = { row -> row.entry.key() }
                                ) { row ->
                                    val entry = row.entry
                                    val plugin = entry.plugin
                                    LabGridCard(
                                        entry = entry,
                                        label = row.label,
                                        categoryLabel = when {
                                            plugin == null -> row.categoryLabel
                                            plugin.installed -> "Tap to open • Hold: uninstall"
                                            else -> "Tap to install"
                                        },
                                        isActive = (entry.detail?.let { it in active } == true) ||
                                            (plugin?.installed == true && plugin.enabled),
                                        isBusy = plugin != null && busyPluginId == plugin.id,
                                        isFavorite = entry.key() in favorites,
                                        onToggleFavorite = {
                                            favorites = LabsRegistry.toggleFavorite(context, entry.key())
                                        },
                                        modifier = entry.detail?.let {
                                            Modifier.televisionReturnFocus(it)
                                        } ?: Modifier,
                                        onClick = { onEntryClick(entry) },
                                        onLongClick = { onEntryLongClick(entry, row.label) }
                                    )
                                }
                            }
                        }
                    }

                    ScrollToTopButton(
                        gridState = gridState,
                        bottomPadding = bottomPadding,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
            } else {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onPullRefresh,
                    state = pullRefreshState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("labs_items_list"),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 10.dp,
                            end = 16.dp,
                            bottom = bottomPadding + 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(13.dp)
                    ) {
                        if (groupedEntries.isEmpty()) {
                            item(key = "empty-search-list") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = stringResource(R.string.labs_search_empty_title),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = stringResource(R.string.labs_search_empty_message),
                                        modifier = Modifier.padding(top = 6.dp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        onClick = { query = "" },
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        Text(stringResource(R.string.labs_clear_search))
                                    }
                                }
                            }
                        } else {
                            groupedEntries.forEach { (category, rows) ->
                                item(key = "category-${category.name}") {
                                    LabsCategoryHeader(
                                        title = rows.first().categoryLabel,
                                        description = rows.first().categoryDescription,
                                        count = rows.size
                                    )
                                }
                                items(
                                    items = rows,
                                    key = { row -> row.entry.key() }
                                ) { row ->
                                    val entry = row.entry
                                    val plugin = entry.plugin
                                    val canSwipeDismiss = plugin != null && plugin.installed && busyPluginId == null && !LabPluginManager.isSystemPackage(context, plugin)
                                    if (canSwipeDismiss) {
                                        val dismissState = rememberSwipeToDismissBoxState()
                                        LaunchedEffect(dismissState.currentValue) {
                                            if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
                                                val targetPlugin = plugin ?: return@LaunchedEffect
                                                hapticView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                val undo = snackbarHostState.showSnackbar(
                                                    message = "Uninstall ${targetPlugin.name}?",
                                                    actionLabel = "Undo",
                                                    withDismissAction = false,
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (undo != SnackbarResult.ActionPerformed) {
                                                    runUninstallPlugin(targetPlugin)
                                                }
                                                dismissState.reset()
                                            }
                                        }
                                        SwipeToDismissBox(
                                            state = dismissState,
                                            enableDismissFromStartToEnd = false,
                                            backgroundContent = {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.errorContainer,
                                                    shape = MaterialTheme.shapes.medium,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .wrapContentSize(Alignment.CenterEnd)
                                                        .padding(end = 24.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(horizontal = 16.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.End
                                                    ) {
                                                        Icon(
                                                            Icons.Outlined.Delete,
                                                            contentDescription = "Uninstall",
                                                            tint = MaterialTheme.colorScheme.onErrorContainer
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                        Text(
                                                            text = "Uninstall",
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            },
                                        ) {
                                            SegmentedCard(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                            ) {
                                                SegmentedListItem(
                                                    modifier = (entry.detail?.let {
                                                        Modifier.televisionReturnFocus(it)
                                                    } ?: Modifier).combinedClickable(
                                                        onClick = { onEntryClick(entry) },
                                                        onLongClick = { onEntryLongClick(entry, row.label) }
                                                    ),
                                                    focusableOnTelevision = false,
                                                    centerSlots = true,
                                                    leadingContent = {
                                                        Box {
                                                            FeaturePlateIcon(entry.icon)
                                                            if ((entry.detail?.let { it in active } == true) ||
                                                                (plugin?.installed == true && plugin.enabled)
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .align(Alignment.BottomEnd)
                                                                        .offset(x = 2.dp, y = 2.dp)
                                                                        .size(ActiveDotSize)
                                                                        .background(ActiveGreen, CircleShape)
                                                                )
                                                            }
                                                        }
                                                    },
                                                    headlineContent = {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Text(
                                                                text = row.label,
                                                                modifier = Modifier.weight(1f, fill = false),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            if (entry.isBeta) {
                                                                LabBetaBadge()
                                                            }
                                                        }
                                                    },
                                                    supportingContent = if (plugin != null) {
                                                        {
                                                            Text(
                                                                text = if (plugin.installed) {
                                                                    "Installed • Tap to open • Hold to uninstall"
                                                                } else {
                                                                    "Plugin available • Tap to install"
                                                                },
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    } else null,
                                                    trailingContent = {
                                                        if (plugin != null && busyPluginId == plugin.id) {
                                                            OmniCircularProgress(
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        } else if (plugin?.installed == true) {
                                                            Icon(
                                                                Icons.AutoMirrored.Filled.OpenInNew,
                                                                contentDescription = "Open",
                                                                tint = MaterialTheme.colorScheme.primary
                                                            )
                                                        } else {
                                                            Icon(
                                                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                                contentDescription = null
                                                            )
                                                        }
                                                    },
                                                    onClick = null
                                                )
                                            }
                                        }
                                    } else {
                                        SegmentedCard {
                                            SegmentedListItem(
                                                modifier = (entry.detail?.let {
                                                    Modifier.televisionReturnFocus(it)
                                                } ?: Modifier).combinedClickable(
                                                    onClick = { onEntryClick(entry) },
                                                    onLongClick = { onEntryLongClick(entry, row.label) }
                                                ),
                                                focusableOnTelevision = false,
                                                centerSlots = true,
                                                leadingContent = {
                                                    Box {
                                                        FeaturePlateIcon(entry.icon)
                                                        if ((entry.detail?.let { it in active } == true) ||
                                                            (plugin?.installed == true && plugin.enabled)
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomEnd)
                                                                    .offset(x = 2.dp, y = 2.dp)
                                                                    .size(ActiveDotSize)
                                                                    .background(ActiveGreen, CircleShape)
                                                            )
                                                        }
                                                    }
                                                },
                                                headlineContent = {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = row.label,
                                                            modifier = Modifier.weight(1f, fill = false),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (entry.isBeta) {
                                                            LabBetaBadge()
                                                        }
                                                    }
                                                },
                                                supportingContent = if (plugin != null) {
                                                    {
                                                        Text(
                                                            text = if (plugin.installed) {
                                                                "Installed • Tap to open • Hold to uninstall"
                                                            } else {
                                                                "Plugin available • Tap to install"
                                                            },
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                } else null,
                                                trailingContent = {
                                                    if (plugin != null && busyPluginId == plugin.id) {
                                                        OmniCircularProgress(
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    } else if (plugin?.installed == true) {
                                                        Icon(
                                                            Icons.AutoMirrored.Filled.OpenInNew,
                                                            contentDescription = "Open",
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    } else {
                                                        Icon(
                                                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                            contentDescription = null
                                                        )
                                                    }
                                                },
                                                onClick = null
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
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp)
            )
        }

        if (showPluginHubDialog) {
            val builtInItems = remember(builtInEntries, context) {
                builtInEntries.mapNotNull { entry ->
                    val detail = entry.detail ?: return@mapNotNull null
                    val label = entry.labelString ?: if (entry.labelRes != 0) context.getString(entry.labelRes) else detail.name
                    detail to label
                }
            }
            LabsPluginHubDialog(
                plugins = plugins,
                customShortcuts = customEntries,
                builtInItems = builtInItems,
                disabledBuiltIns = disabledBuiltIns,
                hiddenCuratedCount = hiddenCuratedCount,
                busyPluginId = busyPluginId,
                statusMessage = hubStatusMessage,
                onDismiss = {
                    showPluginHubDialog = false
                    hubStatusMessage = null
                },
                onInstallPlugin = { plugin -> requestInstallPlugin(plugin) },
                onLaunchPlugin = { plugin -> runLaunchPlugin(plugin) },
                onUninstallPlugin = { plugin -> runUninstallPlugin(plugin) },
                onRemovePluginEntry = { plugin ->
                    if (plugin.definition.curated) {
                        LabPluginStore.setCuratedHidden(context, plugin.id, true)
                    } else {
                        LabPluginStore.removeCustom(context, plugin.id)
                    }
                    reloadPluginState()
                },
                onInstallLocalZip = { uri ->
                    if (busyPluginId == null) {
                        busyPluginId = "local-scan"
                        hubStatusMessage = "Scanning selected ZIP/APK with Antivirus..."
                        scope.launch {
                            when (val prep = LabPluginManager.prepareAndScanLocalUri(
                                context = context,
                                uri = uri,
                                displayName = uri.lastPathSegment ?: "plugin.zip"
                            )) {
                                is PreparedPluginScan.Scanned -> {
                                    hubStatusMessage = null
                                    pendingAntivirusScan = prep
                                }
                                is PreparedPluginScan.Error -> hubStatusMessage = prep.message
                                else -> hubStatusMessage = null
                            }
                            busyPluginId = null
                        }
                    }
                },
                onOpenStore = { onOpenDetail(Detail.LABS_STORE) },
                onAddPluginDefinition = { def ->
                    LabPluginStore.upsertCustom(context, def)
                    hubStatusMessage = "${def.name} added to Plugins."
                    reloadPluginState()
                },
                onRestoreCurated = {
                    LabPluginStore.loadHiddenCuratedIds(context).forEach { id ->
                        LabPluginStore.setCuratedHidden(context, id, false)
                    }
                    reloadPluginState()
                },
                onAddShortcut = { entry -> customEntries = CustomLabStore.add(context, entry) },
                onDeleteShortcut = { entry -> customEntries = CustomLabStore.remove(context, entry.id) },
                onToggleBuiltIn = { detail, enabled ->
                    disabledBuiltIns = BuiltInLabVisibilityStore.setDisabled(context, detail, !enabled)
                },
                onRestoreAllBuiltIns = {
                    disabledBuiltIns = BuiltInLabVisibilityStore.restoreAll(context)
                },
                onCheckUpdates = { checkForUpdates() },
                onBackupPlugins = { uri ->
                    scope.launch {
                        PluginBackupStore.exportBackupAsBase64(context)?.let { base64 ->
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(base64.toByteArray())
                            }
                            hubStatusMessage = "Backup exported successfully"
                            Toast.makeText(context, "Backup exported", Toast.LENGTH_SHORT).show()
                        } ?: run {
                            hubStatusMessage = "Failed to create backup"
                            Toast.makeText(context, "Failed to create backup", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onRestorePlugins = { uri ->
                    if (busyPluginId == null) {
                        busyPluginId = "restore-backup"
                        hubStatusMessage = "Restoring backup..."
                        scope.launch {
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                val base64 = input.bufferedReader().readText()
                                val success = PluginBackupStore.importBackupFromBase64(context, base64)
                                if (success) {
                                    hubStatusMessage = "Backup restored successfully"
                                    Toast.makeText(context, "Backup restored", Toast.LENGTH_SHORT).show()
                                } else {
                                    hubStatusMessage = "Failed to restore backup"
                                    Toast.makeText(context, "Failed to restore backup", Toast.LENGTH_SHORT).show()
                                }
                                reloadPluginState()
                                busyPluginId = null
                            }
                        }
                    }
                },
            )
        }

        pendingPluginAction?.let { plugin ->
            AlertDialog(
                onDismissRequest = { pendingPluginAction = null },
                title = { Text(plugin.name) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (plugin.description.isNotBlank()) {
                            Text(
                                text = plugin.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (plugin.installed) {
                            val meta = listOfNotNull(
                                plugin.definition.packageName,
                                plugin.installedVersion?.takeIf { it.isNotBlank() }?.let { "v${it.removePrefix("v")}" }
                            ).joinToString(" • ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            val pkgName = plugin.definition.packageName
                            val hasUpdate = moe.shizuku.manager.feature.plugin.PluginUpdateStore.isUpdateAvailable(context, plugin.id)
                            val isLauncherHidden = remember(pkgName) {
                                !pkgName.isNullOrBlank() && runCatching {
                                    val ai = context.packageManager.getApplicationInfo(pkgName, 0)
                                    !ai.enabled
                                }.getOrDefault(false)
                            }
                            if (hasUpdate) {
                                FilledTonalButton(
                                    onClick = {
                                        hapticView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        pendingPluginAction = null
                                        requestInstallPlugin(plugin)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Update Available • Install Update")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        hapticView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        pendingPluginAction = null
                                        val validPkg = pkgName?.takeIf {
                                            VALID_PACKAGE_NAME_REGEX.matches(it)
                                        }
                                        if (isLauncherHidden && validPkg != null) {
                                            scope.launch(Dispatchers.IO) {
                                                runCatching {
                                                    rikka.shizuku.Shizuku.getBinder()?.let { b ->
                                                        val svc = moe.shizuku.server.IShizukuService.Stub.asInterface(b)
                                                        val proc = svc.newProcess(arrayOf("pm", "enable", validPkg), null, null)
                                                        if (proc != null && !proc.waitForTimeout(5, java.util.concurrent.TimeUnit.SECONDS.name)) {
                                                            proc.destroy()
                                                        }
                                                    }
                                                }
                                                withContext(Dispatchers.Main) {
                                                    runLaunchPlugin(plugin)
                                                }
                                            }
                                        } else {
                                            runLaunchPlugin(plugin)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Open")
                                }
                                OmniButton(
                                    text = "Uninstall",
                                    onClick = {
                                        hapticView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        pendingPluginAction = null
                                        runUninstallPlugin(plugin)
                                    },
                                    variant = OmniButtonVariant.DESTRUCTIVE,
                                    leadingIcon = Icons.Outlined.Delete,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (!pkgName.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        hapticView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        pendingPluginAction = null
                                        scope.launch(Dispatchers.IO) {
                                            val cmd = if (isLauncherHidden) {
                                                "pm enable $pkgName"
                                            } else {
                                                "pm disable-user --user 0 $pkgName"
                                            }
                                            val ok = runCatching {
                                                val b = rikka.shizuku.Shizuku.getBinder() ?: return@runCatching false
                                                val proc = moe.shizuku.server.IShizukuService.Stub.asInterface(b)
                                                    .newProcess(arrayOf("sh", "-c", cmd), null, null)
                                                proc.waitFor() == 0
                                            }.getOrDefault(false)
                                            withContext(Dispatchers.Main) {
                                                Toast.makeText(
                                                    context,
                                                    when {
                                                        !ok -> "Start Shizuku to hide/show apps from drawer"
                                                        isLauncherHidden -> "${plugin.name} restored to app drawer"
                                                        else -> "${plugin.name} hidden from app drawer (still accessible from Labs)"
                                                    },
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                reloadPluginState()
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        if (isLauncherHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isLauncherHidden) "Show in App Drawer" else "Hide from App Drawer")
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    if (!plugin.installed) {
                        TextButton(
                            onClick = {
                                hapticView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                pendingPluginAction = null
                                requestInstallPlugin(plugin)
                            }
                        ) {
                            Text("Install")
                        }
                    }
                },
                dismissButton = {
                    if (plugin.installed) {
                        TextButton(onClick = { pendingPluginAction = null }) {
                            Text(stringResource(R.string.labs_custom_cancel))
                        }
                    } else {
                        TextButton(
                            onClick = {
                                pendingPluginAction = null
                                if (plugin.definition.curated) {
                                    LabPluginStore.setCuratedHidden(context, plugin.id, true)
                                } else {
                                    LabPluginStore.removeCustom(context, plugin.id)
                                }
                                reloadPluginState()
                            }
                        ) {
                            Text("Hide")
                        }
                    }
                }
            )
        }

        pendingRemoveBuiltIn?.let { (detail, label) ->
            AlertDialog(
                onDismissRequest = { pendingRemoveBuiltIn = null },
                title = { Text("Remove $label?") },
                text = { Text("Hide $label from Labs? You can restore it anytime from the Plugin Hub.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            disabledBuiltIns = BuiltInLabVisibilityStore.setDisabled(context, detail, true)
                            pendingRemoveBuiltIn = null
                        }
                    ) {
                        Text("Remove")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRemoveBuiltIn = null }) {
                        Text(stringResource(R.string.labs_custom_cancel))
                    }
                }
            )
        }

        pendingAuditPlugin?.let { (storeEntry, plugin) ->
            PluginSafetyAuditDialog(
                entry = storeEntry,
                onDismiss = { pendingAuditPlugin = null },
                onConfirmInstall = { runInstallPlugin(plugin) }
            )
        }

        pendingAntivirusScan?.let { scanned ->
            PluginAntivirusDialog(
                scanned = scanned,
                onDismiss = {
                    scanned.stagedFile.delete()
                    pendingAntivirusScan = null
                },
                onConfirmInstall = {
                    pendingAntivirusScan = null
                    busyPluginId = scanned.plugin.id
                    hubStatusMessage = "20% · Installing ${scanned.plugin.name}..."
                    scope.launch {
                        var step = 35
                        val result = LabPluginManager.installScannedFile(
                            context = context,
                            scanned = scanned,
                            allowUnsafeOverride = scanned.report.verdict == AntivirusVerdict.MALICIOUS
                        ) { msg ->
                            step = (step + 25).coerceAtMost(95)
                            hubStatusMessage = "$step% · $msg"
                        }
                        val msg = LabPluginManager.handleResultInUi(context, result, openModuleWebUi)
                        hubStatusMessage = msg
                        if (!msg.isNullOrBlank()) {
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                        // Check if this was a system installer confirmation needed
                        if (result is PluginOperationResult.NeedsUserAction) {
                            result.pendingPackageName?.let { pkgName ->
                                result.pendingPluginName?.let { pluginName ->
                                    pendingSystemInstall = pkgName to pluginName
                                    Log.d("LabsScreen", "Pending system install: $pkgName ($pluginName)")
                                }
                            }
                            // Don't reload immediately - wait for user to confirm in system dialog
                            busyPluginId = null
                        } else {
                            busyPluginId = null
                            reloadPluginState()
                        }
                    }
                }
            )
        }

        if (showAiAssistantDialog) {
            OmniAiAssistantDialog(
                onDismiss = { showAiAssistantDialog = false }
            )
        }

        if (showGuideDialog) {
            LabsAiGuideDialog(
                onDismiss = { showGuideDialog = false },
                onOpenUploadPlugin = { showUploadDialog = true }
            )
        }

        if (showUploadDialog) {
            PluginUploadDialog(
                onDismiss = { showUploadDialog = false },
                onAddLocally = { def ->
                    LabPluginStore.upsertCustom(context, def)
                    Toast.makeText(context, "${def.name} added to Labs Plugins", Toast.LENGTH_SHORT).show()
                    reloadPluginState()
                }
            )
        }

        // A command from a row you wrote is still a command that runs as root, so it is asked
        // about every time rather than trusted because you typed it yourself.
        pendingShellCommand?.let { command ->
            AlertDialog(
                onDismissRequest = { pendingShellCommand = null },
                title = { Text(stringResource(R.string.labs_custom_shell_confirm_title)) },
                text = { Text(command.target) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingShellCommand = null
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    runCatching { Shell.cmd(command.target).exec().isSuccess }
                                        .getOrDefault(false)
                                }
                                Toast.makeText(
                                    context,
                                    if (ok) R.string.labs_custom_shell_done
                                    else R.string.labs_custom_shell_failed,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    ) {
                        Text(stringResource(R.string.labs_custom_run))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingShellCommand = null }) {
                        Text(stringResource(R.string.labs_custom_cancel))
                    }
                }
            )
        }
    }
}

@Suppress("DEPRECATION")
private fun isOmniShizukuDefaultInstaller(context: Context): Boolean =
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            setDataAndType(
                Uri.parse("content://storage/emulated/0/omnishizuku-package.apk"),
                "application/vnd.android.package-archive"
            )
        }
        val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        resolved?.activityInfo?.packageName == context.packageName
    }.getOrDefault(false)

private fun openDefaultAppsSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        !context.packageManager.canRequestPackageInstalls()
    ) {
        val unknownSourcesIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(unknownSourcesIntent); true }.getOrDefault(false)) {
            Toast.makeText(
                context,
                "Allow 'Install unknown apps' for OmniShizuku first",
                Toast.LENGTH_LONG
            ).show()
            return
        }
    }

    @Suppress("DEPRECATION")
    val currentDefaultPkg = runCatching {
        val apkIntent = Intent(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            setDataAndType(
                Uri.parse("content://storage/emulated/0/omnishizuku-package.apk"),
                "application/vnd.android.package-archive"
            )
        }
        context.packageManager
            .resolveActivity(apkIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo
            ?.packageName
    }.getOrNull()

    val targetPkg = if (!currentDefaultPkg.isNullOrBlank() &&
        currentDefaultPkg != context.packageName &&
        currentDefaultPkg != "android"
    ) {
        Toast.makeText(
            context,
            "Open 'Open by default' → Clear defaults, then pick OmniShizuku (Always) when opening an APK",
            Toast.LENGTH_LONG
        ).show()
        currentDefaultPkg
    } else {
        Toast.makeText(
            context,
            "Open an .apk file and select OmniShizuku → Always to set it as default installer",
            Toast.LENGTH_LONG
        ).show()
        context.packageName
    }

    val intents = buildList {
        add(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:$targetPkg"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        add(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    for (intent in intents) {
        if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) return
    }
}

/**
 * The Lab features that are doing something right now.
 *
 * A list counts only when it is switched on *and* has apps on it. The switch arms a hiding mode
 * and the list is what it acts on, so either without the other is a setting rather than a state -
 * and a dot that lit up for an empty list would say a phone was hiding something it was not.
 *
 * Every answer here but one is this app's own record, which is a preference read. Autostart is the
 * exception: its list belongs to the platform, and the platform is asked one command for all of
 * it. That, and the size of the hiding lists, is why this is worked out off the main thread once
 * when the tab is shown rather than inside each row.
 *
 * Two features are left out on purpose, and not because they were forgotten. App ops is a browser
 * rather than a mode: nothing about it is on or off, and the one change it can make that is
 * recorded at all - blocking an app's network - writes the firewall's list, which already has a
 * dot of its own. Activities, device info, the log, the shell and More Apps are places to look
 * rather than things that run, so there is no state of theirs to report either.
 */
private fun activeFeatures(context: Context): Set<Detail> = buildSet {
    AppToggleFeature.entries.forEach { feature ->
        // Every hiding signal answers for the grouped row rather than for a detail of its own:
        // whichever of the six is doing something lights the one dot, and the set is what keeps
        // six answers from becoming six entries.
        val detail = if (feature.signal != null) {
            Detail.HIDING
        } else {
            Detail.of(feature) ?: return@forEach
        }

        val count = when {
            // The mode has to be on for the list to be doing anything, which is the whole
            // difference between the two hiding lists that look alike from here.
            feature.signal != null ->
                if (Hiding.isSignalEnabled(feature.signal)) Hiding.appsFor(feature.signal).size
                else 0

            feature == AppToggleFeature.AUTOSTART ->
                PackageTools.readOpRestrictedInstalled(feature.op).size
            else -> PackageTools.readFirewallBlocked(context).size
        }

        if (count > 0) add(detail)
    }

    // The other switch in the list, and the same question asked of it: on, and with apps to act
    // on.
    if (ForceDark.hasWorkToDo()) add(Detail.FORCE_DARK)
}

/** One row of the list: what it is called, what is on it, and where it goes. */
private data class LabEntry(
    val icon: ImageVector,
    val detail: Detail? = null,
    val category: LabCategory,
    val searchTerms: String,
    val packageName: String? = null,
    val releaseUrl: String? = null,
    val labelString: String? = null,
    @StringRes val labelRes: Int = 0,
    /** Set only on entries the user added, and what makes a row run instead of open a screen. */
    val custom: CustomLabEntry? = null,
    /** Set only on modular plugins managed through [LabPluginManager]. */
    val plugin: LabPlugin? = null,
    /** Marks experimental/beta lab items with a visible BETA pill badge. */
    val isBeta: Boolean = false,
) {
    /** Unique across a list of rows, including two custom rows with the same name. */
    fun key(): String = plugin?.let { "plugin:${it.id}" }
        ?: custom?.id
        ?: "$labelRes:${labelString.orEmpty()}:${packageName.orEmpty()}"

    constructor(
        @StringRes labelRes: Int,
        icon: ImageVector,
        detail: Detail? = null,
        category: LabCategory,
        searchTerms: String,
        packageName: String? = null,
        releaseUrl: String? = null,
        isBeta: Boolean = false
    ) : this(
        labelRes = labelRes,
        icon = icon,
        detail = detail,
        category = category,
        searchTerms = searchTerms,
        packageName = packageName,
        releaseUrl = releaseUrl,
        labelString = null,
        isBeta = isBeta
    )

    constructor(
        labelString: String,
        icon: ImageVector,
        detail: Detail? = null,
        category: LabCategory,
        searchTerms: String,
        packageName: String? = null,
        releaseUrl: String? = null,
        isBeta: Boolean = false
    ) : this(
        icon = icon,
        detail = detail,
        category = category,
        searchTerms = searchTerms,
        packageName = packageName,
        releaseUrl = releaseUrl,
        labelString = labelString,
        labelRes = 0,
        isBeta = isBeta
    )
}

private fun LabPlugin.asLabEntry(): LabEntry {
    val keyLower = "$id $name ${definition.category}".lowercase()
    val resolvedIcon = when {
        id == "plugin.shizucallrecorder" || "callrecorder" in keyLower || "call recorder" in keyLower -> Icons.Outlined.Call
        id == "plugin.debloater" || "debloat" in keyLower -> Icons.Outlined.CleaningServices
        id == "plugin.enforcedoze" || "doze" in keyLower -> Icons.Outlined.Bedtime
        id == "plugin.shizutools" || "shizutools" in keyLower -> Icons.Outlined.Handyman
        id == "plugin.wallyou" || "wallpaper" in keyLower || "wallyou" in keyLower -> Icons.Outlined.Wallpaper
        id == "plugin.dolphy" || "dolphy" in keyLower -> Icons.Outlined.Memory
        "systemui" in keyLower || "tuner" in keyLower -> Icons.Outlined.Tune
        "audio" in keyLower || "sound" in keyLower -> Icons.Outlined.GraphicEq
        "battery" in keyLower || "power" in keyLower -> Icons.Outlined.BatterySaver
        "firewall" in keyLower || "security" in keyLower || "privacy" in keyLower -> Icons.Outlined.Shield
        "network" in keyLower || "dns" in keyLower || "wifi" in keyLower -> Icons.Outlined.Public
        kind == PluginKind.ADB_MODULE -> Icons.Outlined.Layers
        else -> Icons.Outlined.Extension
    }
    val isBetaPlugin = id == "plugin.shizucallrecorder" ||
        "callrecorder" in keyLower ||
        "call recorder" in keyLower
    return LabEntry(
        icon = resolvedIcon,
        category = LabCategory.PLUGINS_EXTENSIONS,
        searchTerms = "$name $description ${definition.packageName.orEmpty()} ${definition.category} plugin ${if (installed) "installed" else "installable"}",
        labelString = name,
        plugin = this,
        isBeta = isBetaPlugin
    )
}

private fun CustomLabEntry.asLabEntry(): LabEntry = LabEntry(
    icon = when (action) {
        CustomLabAction.APP -> Icons.Outlined.Apps
        CustomLabAction.URL -> Icons.Outlined.Public
        CustomLabAction.SHELL -> Icons.Outlined.Terminal
    },
    category = LabCategory.AUTOMATION,
    searchTerms = "$label $description $target ${action.name.lowercase()} custom service",
    labelString = label,
    custom = this
)

/**
 * Runs one of the user's own rows.
 *
 * A shell command is not here: it needs a confirmation first, which is the caller's job.
 */
private fun runCustomLabAction(context: Context, entry: CustomLabEntry) {
    when (entry.action) {
        CustomLabAction.APP -> {
            val intent = context.packageManager.getLaunchIntentForPackage(entry.target)
            if (intent == null) {
                Toast.makeText(
                    context,
                    context.getString(R.string.labs_custom_app_missing, entry.target),
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                Toast.makeText(
                    context,
                    context.getString(R.string.labs_custom_app_missing, entry.target),
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        CustomLabAction.URL -> {
            val uri = runCatching { Uri.parse(entry.target) }.getOrNull()
            val opened = uri != null && runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
            if (!opened) {
                Toast.makeText(context, R.string.labs_custom_url_failed, Toast.LENGTH_LONG).show()
            }
        }

        CustomLabAction.SHELL -> Unit
    }
}

private data class LabDisplayEntry(
    val entry: LabEntry,
    val label: String,
    val categoryLabel: String,
    val categoryDescription: String
)

@Composable
private fun LabsCategoryHeader(title: String, description: String, count: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 12.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            GlassPillSurface(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.86f),
                borderBrush = SolidColor(MaterialTheme.colorScheme.secondary.copy(alpha = 0.30f)),
                tonalElevation = 1.dp
            ) {
                Text(
                    text = stringResource(R.string.labs_tools_count, count),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun openCompanionTool(context: Context, packageName: String, releaseUrl: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        ?: Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl))
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.lab_companion_open_failed, Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun GlassPillSurface(
    modifier: Modifier = Modifier,
    containerColor: androidx.compose.ui.graphics.Color,
    borderBrush: androidx.compose.ui.graphics.Brush,
    tonalElevation: androidx.compose.ui.unit.Dp = 0.dp,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderBrush),
        tonalElevation = tonalElevation,
        content = content
    )
}

@Composable
private fun LabBetaBadge(modifier: Modifier = Modifier) {
    GlassPillSurface(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
        borderBrush = SolidColor(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
        tonalElevation = 1.dp
    ) {
        Text(
            text = "BETA",
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LabGridCard(
    entry: LabEntry,
    label: String,
    categoryLabel: String,
    isActive: Boolean,
    isBusy: Boolean = false,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(136.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .then(
                if (LocalAmoledTheme.current) {
                    Modifier.border(
                        width = OmniTokens.hairlineWidth,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = OmniTokens.shapeMedium
                    )
                } else {
                    Modifier
                }
            ),
        shape = OmniTokens.shapeMedium,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box {
                    FeaturePlateIcon(entry.icon)
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 2.dp, y = 2.dp)
                                .size(ActiveDotSize)
                                .background(ActiveGreen, CircleShape)
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (entry.isBeta) {
                        LabBetaBadge()
                    }
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(22.dp)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                            modifier = Modifier.size(16.dp),
                            tint = if (isFavorite) OmniTokens.brandPrimary() else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isBusy) {
                        OmniCircularProgress(
                            modifier = Modifier.size(16.dp)
                        )
                    } else if (entry.plugin != null && !entry.plugin.installed) {
                        Icon(
                            Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    } else if (entry.plugin?.installed == true) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    } else if (entry.packageName != null && entry.releaseUrl != null) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = OmniTokens.bodyMedium(),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = categoryLabel,
                    style = OmniTokens.labelMedium(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}



@Composable
private fun LabsSuiteOverviewCard(
    activeCount: Int,
    onOpenDetail: (Detail) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var snapshot by remember { mutableStateOf<EnvironmentSnapshot?>(null) }
    LaunchedEffect(Unit) {
        snapshot = LabCapabilityDetector.snapshot(context)
        LabOperationHistoryStore.ensureLoaded(context)
    }
    val recentOpsCount = LabOperationHistoryStore.entries.value.size
    val suiteItems = remember {
        listOf(
            "AI Settings Assistant" to Detail.SETTINGS_ASSISTANT,
            "App Freezer" to Detail.FREEZER,
            "System UI Tuner" to Detail.SYSTEMUI_TUNER,
            "EnforceDoze" to Detail.ENFORCE_DOZE,
            "Local VPN Lab" to Detail.LOCAL_VPN,
            "Ghost Network" to Detail.GHOST_NETWORK_CONTROLLER,
            "Location Simulation" to Detail.LOCATION_SIMULATION,
            "SignalLock" to Detail.SIGNAL_LOCK,
            "Tethering" to Detail.TETHER,
            "Mixed Audio" to Detail.MIXED_AUDIO,
            "SoundMaster" to Detail.SOUND_MASTER,
            "Quick Tiles" to Detail.QUICK_TILES
        )
    }

    OmniCard(
        variant = OmniCardVariant.FILLED,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        "OmniShizuku Labs Suite",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Modes: ${snapshot?.availableModes?.joinToString { it.displayName } ?: "Detecting..."}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                GlassPillSurface(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.86f),
                    borderBrush = SolidColor(MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)),
                    tonalElevation = 1.dp
                ) {
                    Text(
                        "$activeCount active • $recentOpsCount ops",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suiteItems.forEach { (label, detail) ->
                    BouncyFilterChip(
                        selected = false,
                        onClick = { onOpenDetail(detail) },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }
        }
    }
}
