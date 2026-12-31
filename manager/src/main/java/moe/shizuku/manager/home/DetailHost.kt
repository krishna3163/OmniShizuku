package moe.shizuku.manager.home

import android.view.HapticFeedbackConstants
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import moe.shizuku.manager.ui.theme.OmniMotion
import moe.shizuku.manager.ui.theme.rememberReducedMotionEnabled
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import moe.shizuku.manager.about.AboutActivity
import moe.shizuku.manager.accessibility.AccessibilityManagerActivity
import moe.shizuku.manager.labs.assistant.AssistantDestination
import moe.shizuku.manager.labs.assistant.SettingsAssistantScreen
import moe.shizuku.manager.management.ApplicationManagementActivity
import moe.shizuku.manager.settings.SettingsSection
import moe.shizuku.manager.starter.StarterActivity
import moe.shizuku.manager.ui.Detail
import moe.shizuku.manager.dolphy.DolphyScreen
import moe.shizuku.manager.dolphy.viewmodel.DolphySection
import moe.shizuku.manager.ui.screen.ApkAnalyzerScreen
import moe.shizuku.manager.ui.screen.HiddenApiExplorerScreen
import moe.shizuku.manager.ui.screen.ActivitiesScreen
import moe.shizuku.manager.ui.screen.CatalogKind
import moe.shizuku.manager.ui.screen.CatalogScreen
import moe.shizuku.manager.ui.screen.DeviceInfoScreen
import moe.shizuku.manager.ui.screen.DisplayScreen
import moe.shizuku.manager.ui.screen.FilesScreen
import moe.shizuku.manager.ui.screen.ForceDarkScreen
import moe.shizuku.manager.ui.screen.HidingScreen
import moe.shizuku.manager.ui.screen.InstallerScreen
import moe.shizuku.manager.ui.screen.IntentsScreen
import moe.shizuku.manager.debloater.DebloaterScreen
import moe.shizuku.manager.ui.screen.LabsToggleScreen
import moe.shizuku.manager.ui.screen.LogScreen
import moe.shizuku.manager.ui.screen.ManageScreen
import moe.shizuku.manager.ui.screen.MultiDeviceShizukuScreen
import moe.shizuku.manager.ui.screen.PermissionsScreen
import moe.shizuku.manager.ui.screen.PowerScreen
import moe.shizuku.manager.ui.screen.ShellScreen
import moe.shizuku.manager.ui.screen.StealthScreen
import moe.shizuku.manager.ui.screen.TerminalScreen
import moe.shizuku.manager.ui.screen.ThemeSettingsScreen
import moe.shizuku.manager.ui.screen.WifiPasswordsScreen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import moe.shizuku.manager.feature.plugin.ModularPluginHostScreen
import moe.shizuku.manager.feature.plugin.ModularPluginSpec
import moe.shizuku.manager.dns.PrivateDnsScreen
import moe.shizuku.manager.wallpaper.ui.WallpaperHubScreen
import moe.shizuku.manager.wallpaper.viewmodel.WallpaperHubTab

@Composable
fun DetailHost(
    detail: Detail,
    dolphySection: DolphySection? = null,
    installPath: String? = null,
    onBack: () -> Unit,
    onOpenDetail: (Detail) -> Unit,
    onOpenSettingsSection: (SettingsSection) -> Unit = {},
    onOpenTab: (Int) -> Unit = {}
) {
    val view = LocalView.current
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotionEnabled()

    val backProgress = remember { Animatable(0f) }
    var backSwipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    val backScope = rememberCoroutineScope()

    // Reset predictive gesture offset when switching between detail destinations.
    LaunchedEffect(detail) {
        backProgress.snapTo(0f)
    }

    PredictiveBackHandler(enabled = true) { progress ->
        try {
            progress.collect { event ->
                backSwipeEdge = event.swipeEdge
                backProgress.snapTo(event.progress.coerceIn(0f, 1f))
            }
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            backProgress.snapTo(0f)
            // Let WindowOnBackInvokedDispatcher/BackProgressAnimator finish its current
            // Choreographer frame before unmounting DetailHost and disposing this handler.
            kotlinx.coroutines.delay(32)
            onBack()
        } catch (_: CancellationException) {
            backScope.launch {
                backProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(stiffness = 600f, dampingRatio = 0.85f)
                )
            }
        }
    }

    val p = backProgress.value
    val swipeDirection = if (backSwipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (p > 0f && !reducedMotion) {
                    val scale = 1f - (p * 0.08f)
                    scaleX = scale
                    scaleY = scale
                    translationX = swipeDirection * p * size.width * 0.14f
                    shape = RoundedCornerShape((p * 28f).dp)
                    clip = true
                    shadowElevation = p * 16f
                    alpha = 1f - (p * 0.12f)
                } else if (p > 0f) {
                    alpha = 1f - (p * 0.15f)
                }
            },
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .fillMaxHeight()
            ) {
                AnimatedContent(
                    targetState = detail,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(animationSpec = OmniMotion.fastEffectsTween(true)) togetherWith
                                fadeOut(animationSpec = OmniMotion.fastEffectsTween(true))
                        } else {
                            (fadeIn(animationSpec = OmniMotion.defaultEffectsTween(false)) +
                                slideInHorizontally(animationSpec = OmniMotion.fastSpatialSpec<androidx.compose.ui.unit.IntOffset>(false) as androidx.compose.animation.core.FiniteAnimationSpec<androidx.compose.ui.unit.IntOffset>) { it / 16 }) togetherWith
                                (fadeOut(animationSpec = OmniMotion.fastEffectsTween(false)) +
                                    slideOutHorizontally(animationSpec = OmniMotion.fastSpatialSpec<androidx.compose.ui.unit.IntOffset>(false) as androidx.compose.animation.core.FiniteAnimationSpec<androidx.compose.ui.unit.IntOffset>) { -it / 20 })
                        }
                    },
                    label = "detail_host_transition"
                ) { activeDetail ->
                when (activeDetail) {
                    Detail.APP_OPS -> ManageScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.SHELL -> moe.shizuku.manager.shell.UnifiedTerminalScreen(
                        bottomPadding = 0.dp,
                        initialSection = 0,
                        initialBackend = moe.shizuku.manager.shell.ShellBackend.SHIZUKU,
                        onBack = onBack
                    )
                    Detail.HIDING -> HidingScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onOpenDetail = onOpenDetail
                    )
                    Detail.FIREWALL,
                    Detail.AUTOSTART,
                    Detail.HIDE_DEVELOPER_OPTIONS,
                    Detail.HIDE_USB_DEBUGGING,
                    Detail.HIDE_WIRELESS_DEBUGGING,
                    Detail.HIDE_ACCESSIBILITY,
                    Detail.HIDE_PRIVATE_DNS,
                    Detail.HIDE_VPN -> activeDetail.feature?.let { feature ->
                        LabsToggleScreen(
                            feature = feature,
                            bottomPadding = 0.dp,
                            onBack = onBack
                        )
                    }
                    Detail.DEVICE_INFO -> DeviceInfoScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.FORCE_DARK -> ForceDarkScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.ACTIVITIES -> ActivitiesScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.WIFI_PASSWORDS -> WifiPasswordsScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.FILES -> FilesScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.INSTALL -> InstallerScreen(
                        path = installPath,
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.DISPLAY -> DisplayScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.ROTATION -> moe.shizuku.manager.rotation.RotationScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.POWER -> PowerScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.LOG -> LogScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.MORE_APPS -> CatalogScreen(
                        kind = CatalogKind.APPS,
                        installedKeys = emptySet(),
                        onBack = onBack,
                        onInstalled = {}
                    )
                    Detail.STEALTH -> StealthScreen(onBack = onBack)
                    Detail.DEBLOATER -> DebloaterScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.DOLPHY -> moe.shizuku.manager.labs.toolkit.ToolkitHostScreen(
                        onBackPress = onBack,
                        initialSection = dolphySection,
                        onOpenLabsStore = { onOpenDetail(Detail.LABS_STORE) }
                    )
                    Detail.SYSTEMUI_TUNER -> moe.shizuku.manager.labs.systemuituner.SystemUiTunerScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.ENFORCE_DOZE -> moe.shizuku.manager.labs.enforcedoze.EnforceDozeScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.GHOST_NETWORK_CONTROLLER -> moe.shizuku.manager.labs.ghostnetwork.GhostNetworkScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.LOCAL_VPN -> moe.shizuku.manager.labs.localvpn.LocalVpnScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.LOCATION_SIMULATION -> {
                        val locContext = LocalContext.current
                        val locRepo = remember(locContext) {
                            moe.shizuku.manager.labs.locationsimulation.LocationSimulationRepository(locContext)
                        }
                        val simState by moe.shizuku.manager.labs.locationsimulation.LocationSimulationStateStore.state.collectAsState()
                        var savedLocations by remember(locRepo) {
                            mutableStateOf(locRepo.loadSavedLocations())
                        }
                        moe.shizuku.manager.labs.locationsimulation.LocationSimulationScreen(
                            state = simState,
                            savedLocations = savedLocations,
                            onStartFixed = { coord, label ->
                                val started = moe.shizuku.manager.labs.locationsimulation.LocationSimulationService.startFixed(locContext, coord, label)
                                if (!started) {
                                    moe.shizuku.manager.labs.locationsimulation.LocationSimulationStateStore.update(
                                        moe.shizuku.manager.labs.locationsimulation.LocationSimulationState(
                                            status = moe.shizuku.manager.labs.locationsimulation.LocationSimulationStatus.ERROR,
                                            errorMessage = "Could not start Location Simulation service."
                                        )
                                    )
                                }
                            },
                            onStop = {
                                moe.shizuku.manager.labs.locationsimulation.LocationSimulationService.stop(locContext)
                            },
                            onSaveLocation = { loc ->
                                locRepo.saveLocation(loc)
                                savedLocations = locRepo.loadSavedLocations()
                            }
                        )
                    }
                    Detail.SIGNAL_LOCK -> moe.shizuku.manager.labs.signallock.SignalLockScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.OMNI_PLUS_SUITE -> moe.shizuku.manager.plusfeatures.OmniPlusSettingsScreen(
                        onBack = onBack
                    )
                    Detail.GAME_BOOST -> moe.shizuku.manager.optimizer.LabsTuningHubScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onOpenDetail = onOpenDetail
                    )
                    Detail.PRIVATE_DNS -> PrivateDnsScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.FREEZER -> moe.shizuku.manager.labs.freezer.FreezerScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.AUDIO_MASTER -> moe.shizuku.manager.labs.audiomaster.AudioStreamMasterScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.TETHER -> moe.shizuku.manager.tether.TetherScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.SECURITY -> moe.shizuku.manager.security.ScreenSecurityScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.AUTODND -> moe.shizuku.manager.dnd.AutoDndScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.OPTIMIZER -> moe.shizuku.manager.optimizer.OptimizerScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.EDGE_LIGHTING -> moe.shizuku.manager.essentials.EdgeLightingScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.CAFFEINATE -> moe.shizuku.manager.essentials.CaffeinateScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.MEDIA_KEYS -> moe.shizuku.manager.essentials.MediaKeyScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.ESSENTIALS -> moe.shizuku.manager.essentials.EssentialsScreen(bottomPadding = 0.dp, onBack = onBack, onOpenDetail = onOpenDetail)
                    Detail.ISLAND -> moe.shizuku.manager.essentials.IslandScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.BATTERY_CENTER -> moe.shizuku.manager.essentials.BatteryCenterScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.SMART_PIXELS -> moe.shizuku.manager.essentials.SmartPixelsScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.POCKET_MODE -> moe.shizuku.manager.essentials.PocketModeScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.SHUT_UP -> moe.shizuku.manager.essentials.ShutUpScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.TERMINAL -> moe.shizuku.manager.shell.UnifiedTerminalScreen(
                        bottomPadding = 0.dp,
                        initialSection = 1,
                        onBack = onBack
                    )
                    Detail.INTENTS -> IntentsScreen(onBack = onBack)
                    Detail.PERMISSIONS -> PermissionsScreen(onBack = onBack)
                    Detail.THEME_PATCHER -> ModularPluginHostScreen(
                        spec = shizuToolsSpec(
                            title = "Theme Patcher",
                            featureKey = "theme_patcher",
                            subtitle = "System theme overlays & OEM theme trial patching via ShizuTools plugin APK.",
                            icon = Icons.Outlined.Palette,
                            highlights = listOf(
                                "Enable/disable RRO overlay packages",
                                "Oppo / OnePlus / Realme theme store trial patcher"
                            )
                        ),
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onOpenLabsStore = { onOpenDetail(Detail.LABS_STORE) }
                    )
                    Detail.MIXED_AUDIO -> moe.shizuku.manager.labs.audiofocus.MixedAudioFocusScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.SOUND_MASTER -> moe.shizuku.manager.labs.soundmaster.SoundMasterScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.CUSTOM_HAPTIC -> moe.shizuku.manager.labs.haptics.CustomHapticScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.CUSTOM_SOUND -> moe.shizuku.manager.labs.customsound.CustomSoundScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.VOLUME_BOOSTER -> moe.shizuku.manager.labs.volumebooster.VolumeBoosterScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.BASS_BOOSTER -> moe.shizuku.manager.labs.bassbooster.BassBoosterScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.ADVANCED_GESTURES -> moe.shizuku.manager.labs.gestures.AdvancedGesturesScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.ACTIVE_APP_MONITOR -> moe.shizuku.manager.labs.appmonitor.ActiveAppMonitorScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.CALL_RECORDER -> moe.shizuku.manager.labs.callrecorder.ui.CallRecorderScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.LOOKBACK -> ModularPluginHostScreen(
                        spec = shizuToolsSpec(
                            title = "LookBack (App Downgrade)",
                            featureKey = "lookback",
                            subtitle = "Install older APK versions while preserving app data via ShizuTools plugin APK.",
                            icon = Icons.Outlined.History,
                            highlights = listOf(
                                "Downgrade installed apps with pm install -r -d",
                                "Keeps existing application data intact"
                            )
                        ),
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onOpenLabsStore = { onOpenDetail(Detail.LABS_STORE) }
                    )
                    Detail.UNIVERSAL_PIP -> moe.shizuku.manager.pip.UniversalPiPScreen(onBack = onBack)
                    Detail.LOCAL_SHELL -> moe.shizuku.manager.shell.UnifiedTerminalScreen(
                        bottomPadding = 0.dp,
                        initialSection = 0,
                        initialBackend = moe.shizuku.manager.shell.ShellBackend.LOCAL,
                        onBack = onBack
                    )
                    Detail.DFROOT -> moe.shizuku.manager.dfroot.DFRootScreen(onBack = onBack)
                    Detail.SHIZUWALL -> moe.shizuku.manager.shizuwall.ShizuWallScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.QUICK_TILES -> moe.shizuku.manager.quicktiles.QuickTileSettingsScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.LABS_STORE -> moe.shizuku.manager.ui.screen.LabsStoreScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.MULTI_DEVICE_SHIZUKU -> MultiDeviceShizukuScreen(onBackPress = onBack)
                    Detail.THEME_SETTINGS -> ThemeSettingsScreen(onBackPress = onBack)
                    Detail.APK_ANALYZER -> ApkAnalyzerScreen(onBack = onBack)
                    Detail.HIDDEN_API -> HiddenApiExplorerScreen(onBack = onBack)
                    Detail.WALLPAPER -> WallpaperHubScreen(initialTab = WallpaperHubTab.DISCOVER, onBack = onBack)
                    Detail.WALLPAPER_LABS -> WallpaperHubScreen(initialTab = WallpaperHubTab.LABS, onBack = onBack)
                    Detail.SETTINGS_ASSISTANT -> SettingsAssistantScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onNavigate = { dest ->
                            when (dest) {
                                is AssistantDestination.OpenTab -> onOpenTab(dest.tabIndex)
                                is AssistantDestination.OpenSettingsSection -> onOpenSettingsSection(dest.section)
                                is AssistantDestination.OpenDetail -> onOpenDetail(dest.detail)
                                AssistantDestination.OpenAbout ->
                                    context.startActivity(Intent(context, AboutActivity::class.java))
                                AssistantDestination.OpenAccessibilityManager ->
                                    context.startActivity(Intent(context, AccessibilityManagerActivity::class.java))
                                AssistantDestination.OpenAppManagement ->
                                    context.startActivity(Intent(context, ApplicationManagementActivity::class.java))
                                AssistantDestination.OpenStarter ->
                                    context.startActivity(Intent(context, StarterActivity::class.java))
                            }
                        }
                    )
                }
                }
            }
        }
    }
}

private fun shizuToolsSpec(
    title: String,
    featureKey: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlights: List<String>
) = ModularPluginSpec(
    pluginId = "plugin.shizutools",
    title = title,
    subtitle = subtitle,
    sizeNote = "Standalone OmniPluginContract APK · Saves ~274 KB + 36 ShizuTools files",
    highlights = highlights,
    icon = icon,
    launchExtras = mapOf("moe.shizuku.plugin.extra.FEATURE" to featureKey)
)
