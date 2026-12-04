package moe.shizuku.manager.ui.screen

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.manage.ForceDark
import moe.shizuku.manager.manage.Hiding
import moe.shizuku.manager.manage.PackageTools
import moe.shizuku.manager.settings.DeveloperFeatures
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.ui.Detail
import moe.shizuku.manager.ui.component.FeaturePlateIcon
import moe.shizuku.manager.ui.component.ScrollToTopButton
import moe.shizuku.manager.ui.component.SegmentedCard
import moe.shizuku.manager.ui.component.SegmentedListItem
import moe.shizuku.manager.ui.televisionReturnFocus
import moe.shizuku.manager.manage.ActiveFeaturesRegistry
import moe.shizuku.manager.feature.custom.CustomLabAction
import moe.shizuku.manager.feature.custom.CustomLabEntry
import moe.shizuku.manager.feature.custom.CustomLabStore
import moe.shizuku.manager.feature.registry.FeatureRegistry
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults

/** The dot that says a feature named on a row is doing something. */
private val ActiveDotSize = 10.dp

/**
 * Deliberately not a theme role.
 *
 * The palette is seeded from the wallpaper, so a role here would come out teal on a teal phone,
 * amber on an amber one - and the one thing this dot has to do is mean the same thing on every
 * device. The home screen's Restart button is a fixed blue for the same reason.
 */
private val ActiveGreen = Color(0xFF34C759)

private enum class LabCategory(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int
) {
    APP_MANAGEMENT(R.string.labs_category_app_management, R.string.labs_category_app_management_desc),
    SYSTEM_CONTROLS(R.string.labs_category_system_controls, R.string.labs_category_system_controls_desc),
    UTILITIES(R.string.labs_category_utilities, R.string.labs_category_utilities_desc),
    COMPANION_APPS(R.string.labs_category_companion_apps, R.string.labs_category_companion_apps_desc),
    MY_SERVICES(R.string.labs_category_my_services, R.string.labs_category_my_services_desc)
}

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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabsScreen(
    bottomPadding: Dp,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() },
    gridState: LazyGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() },
    onOpenDetail: (Detail) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember {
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

    // The user's own rows. Read once and then kept in step by the add/remove dialog, so a change
    // shows up behind it immediately rather than after the next time the tab is opened.
    var customEntries by remember { mutableStateOf(CustomLabStore.load(context)) }
    var showCustomLabsDialog by rememberSaveable { mutableStateOf(false) }
    var pendingShellCommand by remember { mutableStateOf<CustomLabEntry?>(null) }
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refresh++
        essentialsHubUnlocked = DeveloperFeatures.isEssentialsHubUnlocked(context)
        isDefaultInstaller = isOmniShizukuDefaultInstaller(context)
    }
    LaunchedEffect(refresh) {
        active = withContext(Dispatchers.IO) { ActiveFeaturesRegistry.getActiveDetails(context) }
    }
    // The full Labs catalogue. Descriptive terms are indexed alongside the visible names so a
    // search can find common alternate names without adding duplicate entries to the list.
    val builtInEntries = remember {
        listOf(
            LabEntry(
                R.string.tab_manage, Icons.Outlined.AdminPanelSettings, Detail.APP_OPS,
                LabCategory.APP_MANAGEMENT, "app permissions app ops"
            ),
            LabEntry(
                R.string.essentials_battery_center_title, Icons.Outlined.BatteryChargingFull, Detail.BATTERY_CENTER,
                LabCategory.SYSTEM_CONTROLS, "battery health charging cycle"
            ),
            LabEntry(
                R.string.essentials_pocket_mode_title, Icons.Outlined.PhonelinkLock, Detail.POCKET_MODE,
                LabCategory.SYSTEM_CONTROLS, "pocket proximity lock"
            ),
            LabEntry(
                R.string.essentials_shut_up_title, Icons.Outlined.VolumeOff, Detail.SHUT_UP,
                LabCategory.SYSTEM_CONTROLS, "shut up mute apps"
            ),
            LabEntry(
                R.string.tab_shell, Icons.Outlined.Terminal, Detail.SHELL,
                LabCategory.UTILITIES, "command line shell"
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
                "auto start startup launch at boot"
            ),
            // The six hiding modes are one row rather than six: they are the same list with a
            // different setting behind it, and six rows of the same shape was most of the list.
            LabEntry(
                R.string.tab_hiding, Icons.Outlined.VisibilityOff, Detail.HIDING,
                LabCategory.APP_MANAGEMENT, "hide apps packages"
            ),
            LabEntry(
                R.string.tab_log, Icons.AutoMirrored.Outlined.ReceiptLong, Detail.LOG,
                LabCategory.UTILITIES, "logs diagnostics"
            ),
            LabEntry(
                R.string.tab_device_info, Icons.Outlined.PhoneAndroid, Detail.DEVICE_INFO,
                LabCategory.UTILITIES, "device details phone hardware"
            ),
            LabEntry(
                R.string.tab_force_dark, Icons.Outlined.DarkMode, Detail.FORCE_DARK,
                LabCategory.APP_MANAGEMENT, "dark mode applications"
            ),
            LabEntry(
                R.string.tab_activities, Icons.Outlined.Widgets, Detail.ACTIVITIES,
                LabCategory.UTILITIES, "launch activities"
            ),
            LabEntry(
                R.string.tab_power, Icons.Outlined.PowerSettingsNew, Detail.POWER,
                LabCategory.SYSTEM_CONTROLS, "power menu reboot"
            ),
            LabEntry(
                R.string.tab_display, Icons.Outlined.AspectRatio, Detail.DISPLAY,
                LabCategory.SYSTEM_CONTROLS, "screen resolution density"
            ),
            LabEntry(
                R.string.tab_wifi_passwords, Icons.Outlined.Wifi, Detail.WIFI_PASSWORDS,
                LabCategory.SYSTEM_CONTROLS, "wireless network credentials"
            ),
            LabEntry(
                R.string.tab_files, Icons.Outlined.FolderOpen, Detail.FILES,
                LabCategory.UTILITIES, "file manager browse"
            ),
            LabEntry(
                R.string.tab_install, Icons.Outlined.Android, Detail.INSTALL,
                LabCategory.UTILITIES,
                "install apk package apks apkm xapk split bundle bulk zip shizuku"
            ),
            LabEntry(
                R.string.tab_debloater, Icons.Outlined.Delete, Detail.DEBLOATER,
                LabCategory.APP_MANAGEMENT, "debloat remove uninstall apps"
            ),
            LabEntry(
                R.string.tab_freezer, Icons.Outlined.AcUnit, Detail.FREEZER,
                LabCategory.APP_MANAGEMENT, "freeze suspend applications"
            ),
            LabEntry(
                R.string.tab_systemui_tuner, Icons.Outlined.Settings, Detail.SYSTEMUI_TUNER,
                LabCategory.SYSTEM_CONTROLS, "system ui settings status bar"
            ),
            LabEntry(
                R.string.tab_enforce_doze, Icons.Outlined.DarkMode, Detail.ENFORCE_DOZE,
                LabCategory.SYSTEM_CONTROLS, "doze battery idle"
            ),
            LabEntry(
                R.string.tab_private_dns, Icons.Outlined.Wifi, Detail.PRIVATE_DNS,
                LabCategory.SYSTEM_CONTROLS, "dns domain name server"
            ),
            LabEntry(
                R.string.tab_audio_master, Icons.Outlined.VolumeUp, Detail.AUDIO_MASTER,
                LabCategory.SYSTEM_CONTROLS, "volume sound audio"
            ),
            LabEntry(
                R.string.tab_carrier_tether, Icons.Outlined.WifiTethering, Detail.TETHER,
                LabCategory.SYSTEM_CONTROLS, "hotspot tethering bypass proxy vpn"
            ),
            LabEntry(
                R.string.lab_mixed_audio, Icons.Outlined.GraphicEq, Detail.MIXED_AUDIO,
                LabCategory.SYSTEM_CONTROLS, "mixed audio appops focus multiple stream volume"
            ),
            LabEntry(
                R.string.lab_sound_master, Icons.Outlined.Tune, Detail.SOUND_MASTER,
                LabCategory.SYSTEM_CONTROLS, "per app volume soundmaster routing mixer equalizer"
            ),
            LabEntry(
                R.string.universalpip, Icons.Outlined.PictureInPicture, Detail.UNIVERSAL_PIP,
                LabCategory.SYSTEM_CONTROLS, "force pip picture in picture virtual display floating window"
            ),
            LabEntry(
                R.string.tab_screen_security, Icons.Outlined.Security, Detail.SECURITY,
                LabCategory.SYSTEM_CONTROLS, "screen capture protection secure record screenshot drm restriction"
            ),
            LabEntry(
                R.string.tab_autodnd, Icons.Outlined.DoNotDisturbOn, Detail.AUTODND,
                LabCategory.SYSTEM_CONTROLS, "do not disturb notifications zen mode silence alerts"
            ),
            LabEntry(
                R.string.tab_optimizer, Icons.Outlined.Speed, Detail.OPTIMIZER,
                LabCategory.APP_MANAGEMENT, "app optimization performance axeron gaming beast fps booster"
            ),
            LabEntry(
                R.string.tools_terminal, Icons.Outlined.Terminal, Detail.TERMINAL,
                LabCategory.UTILITIES, "terminal command prompt bash sh"
            ),
            LabEntry(
                R.string.localshell, Icons.Outlined.Code, Detail.LOCAL_SHELL,
                LabCategory.UTILITIES, "localshell raw adb command intentshell script"
            ),
            LabEntry(
                R.string.intents_title, Icons.Outlined.Bolt, Detail.INTENTS,
                LabCategory.UTILITIES, "intent activity broadcast fire component"
            ),
            LabEntry(
                R.string.tools_stealth, Icons.Outlined.VisibilityOff, Detail.STEALTH,
                LabCategory.UTILITIES, "hide shizuku root detection bypass detection"
            ),
            LabEntry(
                R.string.settings_permissions, Icons.Outlined.VerifiedUser, Detail.PERMISSIONS,
                LabCategory.UTILITIES, "permission access grant revoke manage"
            ),
            LabEntry(
                R.string.lab_more_apps, Icons.Outlined.ShoppingBag, Detail.MORE_APPS,
                LabCategory.UTILITIES, "more applications discover shizuku store repository"
            ),
            LabEntry(
                R.string.lab_call_recording,
                Icons.Outlined.Call,
                Detail.CALL_RECORDING,
                LabCategory.UTILITIES,
                "call recording shizucallrecorder phone calls voice recorder audio two-way"
            ),
            LabEntry(
                R.string.lab_dfroot,
                Icons.Outlined.Security,
                Detail.DFROOT,
                LabCategory.SYSTEM_CONTROLS,
                "dfroot dirtyfrag root cve-2026-43284 kernelsu su manager exploit soft-root"
            ),
            LabEntry(
                R.string.lab_quick_tiles,
                Icons.Outlined.Widgets,
                Detail.QUICK_TILES,
                LabCategory.SYSTEM_CONTROLS,
                "quick settings tiles private dns usb debugging auto revert toggle qs panel shortcut"
            ),
            LabEntry(
                R.string.lab_shizuwall,
                Icons.Outlined.Security,
                Detail.SHIZUWALL,
                LabCategory.SYSTEM_CONTROLS,
                "shizuwall firewall network block internet security socket trackers iptables"
            ),
            LabEntry(
                R.string.lab_caffeinate,
                Icons.Outlined.Coffee,
                Detail.CAFFEINATE,
                LabCategory.SYSTEM_CONTROLS,
                "caffeinate keep screen awake display timeout wake lock awake tile"
            ),
            LabEntry(
                R.string.lab_theme_patcher, Icons.Outlined.ColorLens, Detail.THEME_PATCHER,
                LabCategory.SYSTEM_CONTROLS, "theme patcher customization colors styles"
            ),
            LabEntry(
                R.string.lab_wallyou, Icons.Outlined.Wallpaper, Detail.WALLYOU,
                LabCategory.UTILITIES, "wallpaper wall you backgrounds customization"
            ),
        )
    }

    // Added last so they get a section of their own at the end of the list: a custom row is a
    // shortcut, and a shortcut sorted in among the built-in tools would be hard to tell apart
    // from one.
    val entries = remember(builtInEntries, customEntries) {
        builtInEntries + customEntries.map { it.asLabEntry() }
    }

    val hiddenLabDetails = remember {
        emptySet<Detail>()
    }
    val visibleEntries = remember(entries, hiddenLabDetails) {
        entries.filterNot { it.detail in hiddenLabDetails }
    }
    var filterActiveOnly by rememberSaveable { mutableStateOf(false) }

    val filteredByFilter = remember(visibleEntries, filterActiveOnly, active) {
        if (!filterActiveOnly) visibleEntries
        else visibleEntries.filter { it.detail != null && it.detail in active }
    }
    val displayEntries = remember(filteredByFilter, context) {
        filteredByFilter.map { entry ->
            LabDisplayEntry(
                entry = entry,
                label = entry.labelString ?: if (entry.labelRes != 0) context.getString(entry.labelRes) else "",
                categoryLabel = context.getString(entry.category.titleRes),
                categoryDescription = context.getString(entry.category.descriptionRes)
            )
        }
    }
    val searchItems = remember(displayEntries) {
        displayEntries.map { row ->
            val registryKeywords = row.entry.detail
                ?.let { FeatureRegistry.get(it)?.searchKeywords?.joinToString(" ") }
                .orEmpty()
            LabsSearchItem(
                value = row,
                name = row.label,
                description = "${row.entry.searchTerms} $registryKeywords",
                aliases = registryKeywords,
                category = row.categoryLabel
            )
        }
    }
    val groupedEntries = remember(searchItems, query) {
        val filteredEntries = filterLabsSearchItems(searchItems, query).map { it.value }
        filteredEntries
            .groupBy { it.entry.category }
            .toSortedMap(compareBy { it.ordinal })
    }

    val onEntryClick: (LabEntry) -> Unit = { entry ->
        val custom = entry.custom
        when {
            custom != null && custom.action == CustomLabAction.SHELL -> pendingShellCommand = custom
            custom != null -> runCustomLabAction(context, custom)
            entry.packageName != null && entry.releaseUrl != null ->
                openCompanionTool(context, entry.packageName, entry.releaseUrl)
            else -> entry.detail?.let(onOpenDetail)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.tab_labs)) },
            actions = {
                IconButton(onClick = { showCustomLabsDialog = true }) {
                    Icon(
                        imageVector = Icons.Outlined.Extension,
                        contentDescription = stringResource(R.string.labs_custom_add)
                    )
                }
                IconButton(
                    onClick = {
                        isGridView = !isGridView
                        prefs.edit().putBoolean("is_grid_view_v2", isGridView).apply()
                    }
                ) {
                    Icon(
                        imageVector = if (isGridView) Icons.Outlined.ViewList else Icons.Outlined.GridView,
                        contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view"
                    )
                }
            },
            windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = OmniTokens.brandPrimary(),
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            placeholder = { Text(stringResource(R.string.labs_search_hint)) },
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = filterActiveOnly,
                onClick = { filterActiveOnly = !filterActiveOnly },
                label = { Text(stringResource(R.string.lab_filter_active_now)) },
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(ActiveGreen, CircleShape)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
            var filterExperimentalOnly by rememberSaveable { mutableStateOf(false) }
            FilterChip(
                selected = filterExperimentalOnly,
                onClick = { filterExperimentalOnly = !filterExperimentalOnly },
                label = { Text("Experimental features") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Science,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            )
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

            if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = 10.dp,
                        end = 16.dp,
                        bottom = bottomPadding + 8.dp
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
                                LabGridCard(
                                    entry = entry,
                                    label = row.label,
                                    categoryLabel = row.categoryLabel,
                                    isActive = entry.detail?.let { it in active } == true,
                                    modifier = entry.detail?.let {
                                        Modifier.televisionReturnFocus(it)
                                    } ?: Modifier,
                                    onClick = { onEntryClick(entry) }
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
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = 10.dp,
                        end = 16.dp,
                        bottom = bottomPadding + 8.dp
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
                                SegmentedCard {
                                    SegmentedListItem(
                                        modifier = entry.detail?.let {
                                            Modifier.televisionReturnFocus(it)
                                        } ?: Modifier,
                                        centerSlots = true,
                                        leadingContent = {
                                            Box {
                                                FeaturePlateIcon(entry.icon)
                                                if (entry.detail?.let { it in active } == true) {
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
                                        headlineContent = { Text(row.label) },
                                        trailingContent = {
                                            Icon(
                                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = { onEntryClick(entry) }
                                    )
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

        if (showCustomLabsDialog) {
            CustomLabDialog(
                entries = customEntries,
                onDismiss = { showCustomLabsDialog = false },
                onAdd = { entry -> customEntries = CustomLabStore.add(context, entry) },
                onDelete = { entry -> customEntries = CustomLabStore.remove(context, entry.id) }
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
    val intents = buildList {
        add(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            add(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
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
                PackageTools.readOpDeniedInstalled(feature.op).size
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
    val custom: CustomLabEntry? = null
) {
    /** Unique across a list of rows, including two custom rows with the same name. */
    fun key(): String = custom?.id
        ?: "$labelRes:${labelString.orEmpty()}:${packageName.orEmpty()}"

    constructor(
        @StringRes labelRes: Int,
        icon: ImageVector,
        detail: Detail? = null,
        category: LabCategory,
        searchTerms: String,
        packageName: String? = null,
        releaseUrl: String? = null
    ) : this(
        labelRes = labelRes,
        icon = icon,
        detail = detail,
        category = category,
        searchTerms = searchTerms,
        packageName = packageName,
        releaseUrl = releaseUrl,
        labelString = null
    )

    constructor(
        labelString: String,
        icon: ImageVector,
        detail: Detail? = null,
        category: LabCategory,
        searchTerms: String,
        packageName: String? = null,
        releaseUrl: String? = null
    ) : this(
        icon = icon,
        detail = detail,
        category = category,
        searchTerms = searchTerms,
        packageName = packageName,
        releaseUrl = releaseUrl,
        labelString = labelString,
        labelRes = 0
    )
}

private fun CustomLabEntry.asLabEntry(): LabEntry = LabEntry(
    icon = when (action) {
        CustomLabAction.APP -> Icons.Outlined.Apps
        CustomLabAction.URL -> Icons.Outlined.Public
        CustomLabAction.SHELL -> Icons.Outlined.Terminal
    },
    category = LabCategory.MY_SERVICES,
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
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(999.dp)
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
private fun LabGridCard(
    entry: LabEntry,
    label: String,
    categoryLabel: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(136.dp)
            .clickable(onClick = onClick)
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
                if (entry.packageName != null && entry.releaseUrl != null) {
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


