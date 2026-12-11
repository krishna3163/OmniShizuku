@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi::class
)

package moe.shizuku.manager.home

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.net.Uri
import android.view.Menu
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import moe.shizuku.manager.ui.compose.LocalFloatingNavBarVisible
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.hamondev.shevery.tasker.Command
import com.hamondev.shevery.tasker.PluginContract
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import moe.shizuku.manager.security.AuthManager
import moe.shizuku.manager.security.SecuritySettings
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import moe.shizuku.manager.ui.compose.scrollMotionBlur
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.Helps
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.settings.UsbDebuggingHideManager
import moe.shizuku.manager.settings.UsbDebuggingHideService
import moe.shizuku.manager.ui.theme.OmniTokens
import kotlinx.coroutines.CancellationException
import moe.shizuku.manager.settings.SettingsSection
import moe.shizuku.manager.adb.AdbArm
import moe.shizuku.manager.adb.AdbStarter
import moe.shizuku.manager.app.AppActivity
import moe.shizuku.manager.deviceowner.DeviceOwnerManager
import moe.shizuku.manager.management.ApplicationManagementActivity
import moe.shizuku.manager.module.AdbModuleManager
import moe.shizuku.manager.module.update.SheveryAppUpdateDialog
import moe.shizuku.manager.module.update.SheveryAppUpdateResult
import moe.shizuku.manager.search.model.SearchEngineRepository
import moe.shizuku.manager.search.model.SearchEngineRepositoryProvider
import moe.shizuku.manager.search.ui.UniversalSearchSheet
import moe.shizuku.manager.management.appsViewModel
import moe.shizuku.manager.model.ServiceStatus
import moe.shizuku.manager.shell.ShellTutorialActivity
import moe.shizuku.manager.starter.Starter
import moe.shizuku.manager.starter.StarterActivity
import moe.shizuku.manager.worker.WifiDebugReassert
import moe.shizuku.manager.ui.compose.HtmlText
import moe.shizuku.manager.ui.compose.htmlToPlainText
import moe.shizuku.manager.ui.compose.ShizukuIcon
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme
import moe.shizuku.manager.dolphy.viewmodel.DolphySection
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import moe.shizuku.manager.utils.CustomTabsHelper
import moe.shizuku.manager.utils.EnvironmentUtils
import moe.shizuku.manager.utils.UserHandleCompat
import moe.shizuku.manager.ui.compose.ExpressiveFloatingNavigationBar
import moe.shizuku.manager.ui.compose.RefreshedNavigationBar
import moe.shizuku.manager.ui.compose.MonospaceLog
import moe.shizuku.manager.ui.compose.NavItem
import rikka.core.util.ClipboardUtils
import rikka.lifecycle.Resource
import rikka.lifecycle.Status
import rikka.lifecycle.viewModels
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuApiConstants
import moe.shizuku.manager.module.ModuleSettings
import moe.shizuku.manager.module.update.SheveryUpdateChecker
import moe.shizuku.manager.compat.StubManager
import moe.shizuku.manager.utils.ShizukuStateMachine
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.rememberWindowSizeClass
import androidx.core.view.WindowCompat
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.foundation.layout.weight
import moe.shizuku.manager.ui.compose.AdaptiveNavItem
import moe.shizuku.manager.ui.compose.rememberAdaptiveNavItems
import moe.shizuku.manager.ui.NavigationSlot
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import java.io.File

abstract class HomeActivity : AppActivity() {

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        checkServerStatus()
        appsModel.load()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        AdbModuleManager.resetServiceRunGuard()
        checkServerStatus()
    }

    private val homeModel by viewModels { HomeViewModel() }
    private val appsModel by appsViewModel()
    private val permissionRefreshTick = mutableIntStateOf(0)
    private val isAppUnlocked = mutableStateOf(true)

    private var pendingLocalNetworkAction: (() -> Unit)? = null

    private val localNetworkPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionRefreshTick.intValue++
        val action = pendingLocalNetworkAction
        pendingLocalNetworkAction = null
        if (buildLocalNetworkPermissionState().granted) {
            EnvironmentUtils.requestIgnoreBatteryOptimizations(this@HomeActivity)
            action?.invoke()
        } else {
            Toast.makeText(this, R.string.home_local_network_permission_denied, Toast.LENGTH_LONG).show()
        }
    }

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            moe.shizuku.manager.service.SheveryNotificationManager.updateNotification(this)
        }
    }

    private val manageAppsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        appsModel.load(onlyCount = true)
    }

    private var onNavigateAutomationSettings: (() -> Unit)? = null

    private val incomingZipPath = mutableStateOf<String?>(null)

    private fun consumeZipIntent(intent: Intent?) {
        val path = intent?.getStringExtra(EXTRA_ZIP_PATH) ?: return
        incomingZipPath.value = path
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeZipIntent(intent)
        if (intent.getStringExtra(PluginContract.EXTRA_TARGET_SECTION) ==
            PluginContract.TARGET_SECTION_AUTOMATION
        ) {
            onNavigateAutomationSettings?.invoke()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeZipIntent(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (ModuleSettings.isCompatibilityStubEnabled() && !StubManager.isInstalled(this)) {
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    StubManager.install(applicationContext)
                } catch (t: Throwable) {
                    android.util.Log.w("HomeActivity", "Failed to install compatibility stub", t)
                }
            }
        }

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                // Arm adbd on launch only when the server is not already running
                // and no live TCP port is active; flipping adb_wifi_enabled 0 -> 1
                // while TCP mode (port 5555) is running restarts adbd and drops
                // the active session on OEM ROMs (Issue #278).
                if (!Shizuku.pingBinder() && (!ShizukuSettings.isTcpMode() || EnvironmentUtils.getLiveAdbTcpPort() <= 0)) {
                    AdbArm.arm(applicationContext)
                }
            } catch (_: Throwable) {
            }
        }

        isAppUnlocked.value = !SecuritySettings.isActionProtected(SecuritySettings.ProtectedAction.APP_OPEN) || AuthManager.isAppOpenSessionValid()

        setContent {
            val serviceResource by homeModel.serviceStatus.observeAsState()
            val serverState by homeModel.serverState.collectAsState()
            val grantedResource by appsModel.grantedCount.observeAsState()
            val localNetworkPermissionState = remember(permissionRefreshTick.intValue) {
                buildLocalNetworkPermissionState()
            }

            var showTcpPromptDialog by rememberSaveable { mutableStateOf(false) }
            var doNotRemindChecked by rememberSaveable { mutableStateOf(false) }
            var showStopDialog by rememberSaveable { mutableStateOf(false) }
            var showAdbCommandDialog by rememberSaveable { mutableStateOf(false) }
            var showWadbNotEnabledDialog by rememberSaveable { mutableStateOf(false) }
            var showAdbDiscoveryDialog by rememberSaveable { mutableStateOf(false) }
            var showAdbPairDialog by rememberSaveable { mutableStateOf(false) }

            // Experimental (Extras > Experimental): observed at activity scope so
            // the features work no matter which tab is visible. A Home-tab-scoped
            // implementation missed transitions whenever the home page was not
            // composed, which made the settings behave like dead switches.
            val serviceRunning = serverState == ShizukuStateMachine.State.RUNNING ||
                serviceResource?.data?.isRunning == true
            val serviceStarting = serverState == ShizukuStateMachine.State.STARTING
            val experimentalHaptics = ModuleSettings.isServiceStateHapticsEnabled()
            val keepScreenOnWhileStarting = ModuleSettings.isKeepScreenOnWhileStarting()
            val activityView = LocalView.current
            val activityContext = LocalContext.current

            var wasServiceRunning by remember { mutableStateOf<Boolean?>(null) }
            LaunchedEffect(serviceRunning) {
                if (wasServiceRunning != null && wasServiceRunning != serviceRunning && experimentalHaptics) {
                    // CONFIRM only exists since API 30 and is silently ignored on
                    // older devices, so fall back to CONTEXT_CLICK (API 23) instead
                    // of doing nothing on Android 7-10.
                    val feedback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        android.view.HapticFeedbackConstants.CONFIRM
                    } else {
                        android.view.HapticFeedbackConstants.CONTEXT_CLICK
                    }
                    activityView.performHapticFeedback(feedback)
                }
                wasServiceRunning = serviceRunning
            }

            DisposableEffect(serviceStarting, keepScreenOnWhileStarting) {
                var ctx: Context? = activityContext
                while (ctx is ContextWrapper && ctx !is Activity) {
                    ctx = ctx.baseContext
                }
                val window = (ctx as? Activity)?.window
                if (serviceStarting && keepScreenOnWhileStarting) {
                    window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    // Never leave the flag stuck: leaving this composition or
                    // finishing the activity must restore normal screen behavior.
                    window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            LaunchedEffect(serviceResource?.status, serviceResource?.data?.uid) {
                val status = serviceResource?.data ?: return@LaunchedEffect
                if (serviceResource?.status == Status.SUCCESS && status.isRunning) {
                    val currentMode = ShizukuSettings.getLastLaunchMode()
                    if (currentMode != ShizukuSettings.LaunchMethod.DHIZUKU) {
                        ShizukuSettings.setLastLaunchMode(
                            if (status.uid == 0) {
                                ShizukuSettings.LaunchMethod.ROOT
                            } else {
                                ShizukuSettings.LaunchMethod.ADB
                            }
                        )
                    }
                    try {
                        AdbModuleManager.runEnabledServicesIfAllowed(applicationContext)
                        WifiDebugReassert.reassertIfEnabled(applicationContext)
                    } catch (_: Throwable) {
                    }

                    val isAdbRunning = status.uid != 0
                    val needsTcpPrompt = isAdbRunning &&
                        !ShizukuSettings.isTcpMode() &&
                        !ShizukuSettings.isTcpModePromptSuppressed()

                    if (!hasPromptedTcpDialogThisSession && needsTcpPrompt) {
                        hasPromptedTcpDialogThisSession = true
                        showTcpPromptDialog = true
                    }
                }
            }

            val isTargetAutomation = remember(intent) {
                intent?.getStringExtra(PluginContract.EXTRA_TARGET_SECTION) ==
                    PluginContract.TARGET_SECTION_AUTOMATION
            }
            var selectedTab by rememberSaveable { mutableIntStateOf(if (isTargetAutomation) 4 else 0) }
            var tabBackProgress by remember { mutableFloatStateOf(0f) }
            var settingsTargetSection by remember {
                mutableStateOf(if (isTargetAutomation) SettingsSection.AUTOMATION else null)
            }
            var activeDetail by rememberSaveable { mutableStateOf<moe.shizuku.manager.ui.Detail?>(null) }

            DisposableEffect(Unit) {
                onNavigateAutomationSettings = {
                    settingsTargetSection = SettingsSection.AUTOMATION
                    selectedTab = 4
                }
                onDispose {
                    onNavigateAutomationSettings = null
                }
            }

            // Hoisted above the AnimatedContent tab switch: tab screens leave
            // composition on change, so state kept here survives; saveable
            // so it also survives rotation.
            val settingsListState = rememberSaveable(saver = LazyListState.Saver) {
                LazyListState()
            }
            val modulesListState = rememberSaveable(saver = LazyListState.Saver) {
                LazyListState()
            }
            val computListState = rememberSaveable(saver = LazyListState.Saver) {
                LazyListState()
            }
            val labsListState = rememberSaveable(saver = LazyListState.Saver) {
                LazyListState()
            }
            val labsGridState = rememberSaveable(saver = LazyGridState.Saver) {
                LazyGridState()
            }
            val cachedModules = remember {
                mutableStateOf<List<moe.shizuku.manager.module.AdbModule>>(emptyList(), neverEqualPolicy())
            }
            val modulesReloadTick by AdbModuleManager.modulesReloadTick.collectAsState()
            LaunchedEffect(modulesReloadTick) {
                cachedModules.value = AdbModuleManager.listModules(applicationContext)
            }
            
            // Search repository for universal search
            val searchRepository = remember {
                SearchEngineRepositoryProvider.create(applicationContext)
            }
            
            // Dolphy enabled state (default true, can be moved to settings later)
            val dolphyEnabled by remember { mutableStateOf(true) }
            // ZIP handed over by another app through "Install Module":
            // land on ADB Modules immediately and stream installation in the Live Console
            // on AdbModuleManager.operationScope so recomposition never cancels it.
            val incomingZip = incomingZipPath.value
            LaunchedEffect(incomingZip) {
                val path = incomingZip ?: return@LaunchedEffect
                incomingZipPath.value = null
                if (!consumedZipPaths.add(path)) return@LaunchedEffect
                selectedTab = 1
                val zipFile = File(path)
                AdbModuleManager.launchInstallFromUri(
                    context = applicationContext,
                    uri = Uri.fromFile(zipFile),
                    displayName = zipFile.name,
                    deleteFile = zipFile
                ) { result ->
                    result.onSuccess { module ->
                        Toast.makeText(
                            applicationContext,
                            getString(R.string.modules_install_success, module.name),
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure {
                        Toast.makeText(
                            applicationContext,
                            getString(R.string.modules_install_failed, it.message ?: it.javaClass.simpleName),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            val homeListState = rememberSaveable(saver = LazyListState.Saver) {
                LazyListState()
            }
            var useClassicNav by remember { mutableStateOf(ShizukuSettings.isClassicNav()) }
            var swipeBetweenTabs by remember { mutableStateOf(ShizukuSettings.isSwipeBetweenTabs()) }
            var motionBlurEnabled by remember { mutableStateOf(ShizukuSettings.isMotionBlurEnabled()) }
            var motionBlurIntensity by remember { mutableIntStateOf(ShizukuSettings.getMotionBlurIntensity()) }
            var motionBlurStrength by remember { mutableIntStateOf(ShizukuSettings.getMotionBlurStrength()) }
            var shakeToReportBug by remember { mutableStateOf(ShizukuSettings.isShakeToReportBug()) }
            DisposableEffect(Unit) {
                val prefs = ShizukuSettings.getPreferences()
                val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                    if (key == ShizukuSettings.USE_CLASSIC_NAV) {
                        useClassicNav = ShizukuSettings.isClassicNav()
                    }
                    if (key == ShizukuSettings.SWIPE_BETWEEN_TABS) {
                        swipeBetweenTabs = ShizukuSettings.isSwipeBetweenTabs()
                    }
                    if (key == ShizukuSettings.MOTION_BLUR_ENABLED) {
                        motionBlurEnabled = ShizukuSettings.isMotionBlurEnabled()
                    }
                    if (key == ShizukuSettings.MOTION_BLUR_INTENSITY) {
                        motionBlurIntensity = ShizukuSettings.getMotionBlurIntensity()
                    }
                    if (key == ShizukuSettings.MOTION_BLUR_STRENGTH) {
                        motionBlurStrength = ShizukuSettings.getMotionBlurStrength()
                    }
                    if (key == ShizukuSettings.SHAKE_TO_REPORT_BUG) {
                        shakeToReportBug = ShizukuSettings.isShakeToReportBug()
                    }
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose {
                    prefs.unregisterOnSharedPreferenceChangeListener(listener)
                }
            }
            val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
            DisposableEffect(shakeToReportBug, lifecycleOwner) {
                if (!shakeToReportBug) {
                    onDispose { }
                } else {
                    val detector = moe.shizuku.manager.utils.ShakeDetector(this@HomeActivity) {
                        runOnUiThread {
                            startActivity(Intent(this@HomeActivity, moe.shizuku.manager.settings.BugReportDialogActivity::class.java))
                        }
                    }
                    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                        when (event) {
                            androidx.lifecycle.Lifecycle.Event.ON_RESUME -> detector.start()
                            androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> detector.stop()
                            else -> Unit
                        }
                    }
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                        detector.start()
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        detector.stop()
                    }
                }
            }

            val unlocked by isAppUnlocked

            LaunchedEffect(unlocked) {
                if (!unlocked) {
                    AuthManager.authenticate(
                        activity = this@HomeActivity,
                        title = getString(R.string.security_auth_prompt_title),
                        subtitle = getString(R.string.security_auth_prompt_app_open),
                        onResult = { authenticated ->
                            if (authenticated) {
                                AuthManager.markAppOpenAuthenticated()
                                isAppUnlocked.value = true
                            }
                        }
                    )
                }
            }

            val floatingNavBarVisible = remember { mutableStateOf(true) }

            LaunchedEffect(selectedTab) {
                if (selectedTab != 4) {
                    floatingNavBarVisible.value = true
                }
            }

            ShizukuExpressiveTheme {
                CompositionLocalProvider(
                    LocalFloatingNavBarVisible provides floatingNavBarVisible
                ) {
                    // Startup animation: only on cold start and when enabled in settings
                    val startupAnimationSetting = remember { ShizukuSettings.getStartupAnimation() }
                    val isColdStart = HomeActivity.isColdStart()
                    val shouldShowSplash = remember(startupAnimationSetting, isColdStart) {
                        startupAnimationSetting != 0 && isColdStart
                    }
                    var showSplashAnimation by rememberSaveable { mutableStateOf(shouldShowSplash) }

                    // Mark warm start after first composition
                    LaunchedEffect(Unit) {
                        HomeActivity.markWarmStart()
                    }

                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1f - tabBackProgress * 0.04f
                                scaleY = 1f - tabBackProgress * 0.04f
                                translationX = size.width * tabBackProgress * 0.08f
                                alpha = 1f - tabBackProgress * 0.08f
                            }
                    ) {
                        if (showSplashAnimation) {
                            AppOpeningSplashScreen(
                                onAnimationEnd = {
                                    showSplashAnimation = false
                                },
                                animationType = startupAnimationSetting
                            )
                        } else if (!unlocked) {
                        LockedScreen(
                            onUnlock = {
                                AuthManager.authenticate(
                                    activity = this@HomeActivity,
                                    title = getString(R.string.security_auth_prompt_title),
                                    subtitle = getString(R.string.security_auth_prompt_app_open),
                                    onResult = { authenticated ->
                                        if (authenticated) {
                                            AuthManager.markAppOpenAuthenticated()
                                            isAppUnlocked.value = true
                                        }
                                    }
                                )
                            }
                        )
                    } else if (activeDetail != null) {
                        val currentDetail = activeDetail
                        BackHandler {
                            activeDetail = null
                        }
                        if (currentDetail != null) {
                            DetailHost(
                                detail = currentDetail,
                                onBack = { activeDetail = null },
                                onOpenDetail = { activeDetail = it }
                            )
                        }
                    } else {
                        PredictiveBackHandler(enabled = selectedTab != 0) { progress ->
                            try {
                                progress.collect { event ->
                                    tabBackProgress = event.progress
                                }
                                tabBackProgress = 0f
                                selectedTab = 0
                            } catch (e: CancellationException) {
                                tabBackProgress = 0f
                            }
                        }
                        // Adaptive navigation based on window size class
                        val windowSizeClass = rememberWindowSizeClass()
                        val windowWidthSizeClass = windowSizeClass.windowWidthSizeClass

                        // Build adaptive nav items from resolved nav slots
                        val adaptiveNavItems = remember(resolvedNavSlots) {
                            resolvedNavSlots.mapNotNull { slot ->
                                when (slot) {
                                    is NavSlot.CoreTab -> AdaptiveNavItem(
                                        title = slot.label,
                                        icon = slot.icon,
                                        route = "tab_${slot.tabIndex}",
                                        alwaysShow = true
                                    )
                                    is NavSlot.PinnedLab -> AdaptiveNavItem(
                                        title = slot.label,
                                        icon = slot.icon,
                                        route = "detail_${slot.detail.ordinal}",
                                        alwaysShow = false
                                    )
                                    else -> null
                                }
                            }
                        }

                        val tabContent: @Composable (Int) -> Unit = { targetTab ->
                            // Pages 1 (Modules) and 3 (Settings hub) scroll inside
                            // ShizukuLazyScaffold, which applies directional motion blur
                            // internally; pages 0 (Home) and 2 (Comput) use raw
                            // LazyColumns, so the blur is applied here instead.
                            // This keeps exactly one blur layer per page.
                            val needsOuterBlur = targetTab == 0 || targetTab == 3
                            val verticalListState = when (targetTab) {
                                0 -> homeListState
                                else -> computListState
                            }
                            Box(
                                modifier = Modifier.fillMaxSize()
                                    .then(
                                        if (needsOuterBlur) {
                                            Modifier.scrollMotionBlur(
                                                listState = verticalListState,
                                                enabled = motionBlurEnabled,
                                                intensity = motionBlurIntensity,
                                                strength = motionBlurStrength
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                            when (targetTab) {
                                0 -> HomeScreen(
                                    serviceResource = serviceResource,
                                    serverState = serverState,
                                    grantedResource = grantedResource,
                                    localNetworkPermissionState = localNetworkPermissionState,
                                    isPrimaryUser = UserHandleCompat.myUserId() == 0,
                                    isRooted = EnvironmentUtils.isRooted(),
                                    onSettings = { selectedTab = 4 },
                                    onAbout = {
                                        startActivity(Intent(this@HomeActivity, moe.shizuku.manager.about.AboutActivity::class.java))
                                    },
                                    onModules = { selectedTab = 1 },
                                    onLearnMore = {
                                        CustomTabsHelper.launchUrlOrCopy(this@HomeActivity, Helps.HOME.get())
                                    },
                                    onRefresh = {
                                        checkServerStatus()
                                        appsModel.load()
                                    },
                                    onStop = {
                                        AuthManager.executeWithAuth(
                                            activity = this@HomeActivity,
                                            action = SecuritySettings.ProtectedAction.SERVER_TOGGLE,
                                            title = getString(R.string.security_auth_prompt_title),
                                            subtitle = getString(R.string.security_auth_prompt_server)
                                        ) {
                                            if (!Shizuku.pingBinder()) {
                                                checkServerStatus()
                                                moe.shizuku.manager.service.SheveryNotificationManager.updateNotification(this@HomeActivity)
                                                Toast.makeText(this@HomeActivity, R.string.service_already_stopped, Toast.LENGTH_SHORT).show()
                                            } else {
                                                showStopDialog = true
                                            }
                                        }
                                    },
                                    onManageApps = {
                                        AuthManager.executeWithAuth(
                                            activity = this@HomeActivity,
                                            action = SecuritySettings.ProtectedAction.PERMISSIONS,
                                            title = getString(R.string.security_auth_prompt_title),
                                            subtitle = getString(R.string.security_auth_prompt_permissions)
                                        ) {
                                            manageAppsLauncher.launch(Intent(this@HomeActivity, ApplicationManagementActivity::class.java))
                                        }
                                    },
                                    onTerminal = { startActivity(Intent(this@HomeActivity, ShellTutorialActivity::class.java)) },
                                    onStartRoot = {
                                        AuthManager.executeWithAuth(
                                            activity = this@HomeActivity,
                                            action = SecuritySettings.ProtectedAction.SERVER_TOGGLE,
                                            title = getString(R.string.security_auth_prompt_title),
                                            subtitle = getString(R.string.security_auth_prompt_server)
                                        ) {
                                            startRoot()
                                        }
                                    },
                                    onStartWirelessAdb = {
                                        AuthManager.executeWithAuth(
                                            activity = this@HomeActivity,
                                            action = SecuritySettings.ProtectedAction.SERVER_TOGGLE,
                                            title = getString(R.string.security_auth_prompt_title),
                                            subtitle = getString(R.string.security_auth_prompt_server)
                                        ) {
                                            runWithLocalNetworkAccess {
                                                startWirelessAdb(
                                                    onShowDiscoveryDialog = { showAdbDiscoveryDialog = true },
                                                    onWadbNotEnabled = { showWadbNotEnabledDialog = true }
                                                )
                                            }
                                        }
                                    },
                                    onPairWirelessAdb = {
                                        runWithLocalNetworkAccess {
                                            pairWirelessAdb(
                                                onShowPairDialog = { showAdbPairDialog = true }
                                            )
                                        }
                                    },
                                    onOpenWirelessGuide = { CustomTabsHelper.launchUrlOrCopy(this@HomeActivity, Helps.ADB_ANDROID11.get()) },
                                    onShowAdbCommand = { showAdbCommandDialog = true },
                                    onOpenAdbHelp = { CustomTabsHelper.launchUrlOrCopy(this@HomeActivity, Helps.ADB.get()) },
                                    onOpenAdbPermissionHelp = { CustomTabsHelper.launchUrlOrCopy(this@HomeActivity, Helps.ADB_PERMISSION.get()) },
                                    onCopyDiagnostics = { copyDiagnostics(it) },
                                    onRequestLocalNetworkPermission = {
                                        requestLocalNetworkPermission { permissionRefreshTick.intValue++ }
                                    },
                                    onStartDhizuku = { startDhizukuMode() },
                                    dhizukuEnabled = ModuleSettings.isDhizukuEnabled(),
                                    onOpenAutomationSettings = {
                                        settingsTargetSection = SettingsSection.AUTOMATION
                                        selectedTab = 4
                                    },
                                    isVisible = targetTab == 0 && selectedTab == 0,
                                    onOpenDeviceInfo = {
                                        activeDetail = moe.shizuku.manager.ui.Detail.DEVICE_INFO
                                    },
                                    listState = homeListState
                                )
                                1 -> moe.shizuku.manager.module.ModulesScreen(onOpenWebUi = {
                                    startActivity(
                                        Intent(this@HomeActivity, moe.shizuku.manager.module.ModuleWebViewActivity::class.java)
                                            .putExtra(moe.shizuku.manager.module.ModuleWebViewActivity.EXTRA_MODULE_ID, it)
                                    )
                                },
                                    listState = modulesListState,
                                    modulesState = cachedModules
                                )
                                2 -> moe.shizuku.manager.ui.screen.LabsScreen(
                                    bottomPadding = 80.dp,
                                    listState = labsListState,
                                    gridState = labsGridState,
                                    onOpenDetail = { activeDetail = it },
                                    onOpenModuleWebUi = { id ->
                                        startActivity(
                                            Intent(this@HomeActivity, moe.shizuku.manager.module.ModuleWebViewActivity::class.java)
                                                .putExtra(moe.shizuku.manager.module.ModuleWebViewActivity.EXTRA_MODULE_ID, id)
                                        )
                                    }
                                )
                                3 -> moe.shizuku.manager.logs.ComputScreen(listState = computListState)
                                4 -> moe.shizuku.manager.settings.SettingsScreen(
                                    listState = settingsListState,
                                    targetSection = settingsTargetSection,
                                    onTargetSectionConsumed = { settingsTargetSection = null }
                                )
                            }
                                }
                            }

                        Box(Modifier.fillMaxSize()) {
                            when (windowWidthSizeClass) {
                                WindowWidthSizeClass.COMPACT -> {
                            // Phone: Current HorizontalPager + bottom nav
                            PhoneLayout(
                                selectedTab = selectedTab,
                                onTabSelected = { selectedTab = it },
                                swipeBetweenTabs = swipeBetweenTabs,
                                motionBlurEnabled = motionBlurEnabled,
                                motionBlurIntensity = motionBlurIntensity,
                                motionBlurStrength = motionBlurStrength,
                                tabContent = tabContent,
                                navItems = navItems,
                                selectedNavIndex = selectedNavIndex,
                                onNavIndexSelected = onNavIndexSelected,
                                useClassicNav = useClassicNav,
                                showCustomizeNavSheet = showCustomizeNavSheet,
                                onCustomizeNavSheetDismiss = { showCustomizeNavSheet = false },
                                showContextSearchSheet = showContextSearchSheet,
                                navSlotIds = navSlotIds,
                                coreTabs = coreTabs,
                                onNavSlotIdsChanged = { navSlotIds = it }
                            )
                                }
                                WindowWidthSizeClass.MEDIUM, WindowWidthSizeClass.EXPANDED -> {
                                    // Tablet/Desktop: Navigation rail + content
                                    TabletDesktopLayout(
                                        windowWidthSizeClass = windowWidthSizeClass,
                                        adaptiveNavItems = adaptiveNavItems,
                                        selectedRoute = if (activeDetail != null) {
                                            "detail_${activeDetail!!.ordinal}"
                                        } else {
                                            "tab_$selectedTab"
                                        },
                                        onItemSelected = { route ->
                                            when {
                                                route.startsWith("tab_") -> {
                                                    activeDetail = null
                                                    selectedTab = route.substringAfter("tab_").toIntOrNull() ?: 0
                                                }
                                                route.startsWith("detail_") -> {
                                                    val detailIndex = route.substringAfter("detail_").toIntOrNull()
                                                    if (detailIndex != null) {
                                                        activeDetail = Detail.values().getOrNull(detailIndex)
                                                    }
                                                }
                                            }
                                        },
                                        tabContent = tabContent,
                                        selectedTab = selectedTab,
                                        activeDetail = activeDetail,
                                        isPersistent = windowWidthSizeClass == WindowWidthSizeClass.EXPANDED
                                    )
                        }
                    }
                }

                if (showCustomizeNavSheet) {
                    CustomizeNavBarSheet(
                        currentSlotIds = navSlotIds,
                        coreTabs = coreTabs,
                        onApply = onNavSlotIdsChanged,
                        onDismiss = onCustomizeNavSheetDismiss
                    )
                }
            }
        }

        /**
         * Phone layout (COMPACT): HorizontalPager + bottom navigation bar
         */
        @Composable
        private fun PhoneLayout(
            selectedTab: Int,
            onTabSelected: (Int) -> Unit,
            swipeBetweenTabs: Boolean,
            motionBlurEnabled: Boolean,
            motionBlurIntensity: Float,
            motionBlurStrength: Float,
            tabContent: @Composable (Int) -> Unit,
            navItems: List<NavItem>,
            selectedNavIndex: Int,
            onNavIndexSelected: (Int) -> Unit,
            useClassicNav: Boolean,
            showCustomizeNavSheet: Boolean,
            onCustomizeNavSheetDismiss: () -> Unit,
            showContextSearchSheet: Boolean,
            navSlotIds: List<Any>,
            coreTabs: List<Any>,
            onNavSlotIdsChanged: (List<Any>) -> Unit
        ) {
            val pagerState = rememberPagerState(pageCount = 5, initialPage = selectedTab)
            val scope = rememberCoroutineScope()

            if (swipeBetweenTabs) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = true,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                        .scrollMotionBlur(
                            pagerState = pagerState,
                            enabled = motionBlurEnabled && swipeBetweenTabs,
                            intensity = motionBlurIntensity,
                            strength = motionBlurStrength
                        )
                ) { page ->
                    val pageOffset = pagerState.currentPage - page +
                        pagerState.currentPageOffsetFraction
                    val horizontalBlur = pagerOffsetBlur(
                        enabled = motionBlurEnabled && swipeBetweenTabs,
                        offsetFraction = pageOffset,
                        intensity = motionBlurIntensity,
                        strength = motionBlurStrength
                    )
                    Box(
                        modifier = Modifier.fillMaxSize()
                            .then(if (horizontalBlur > 0.dp) Modifier.blur(horizontalBlur) else Modifier)
                    ) {
                        tabContent(page)
                    }
                }
            } else {
                androidx.compose.animation.AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(300)) togetherWith
                            fadeOut(animationSpec = tween(300))
                    },
                    label = "tab_transition"
                ) { targetTab ->
                    tabContent(targetTab)
                }
            }

            if (useClassicNav) {
                RefreshedNavigationBar(
                    items = navItems,
                    selectedIndex = selectedNavIndex,
                    onItemSelected = onNavIndexSelected,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            } else {
                ExpressiveFloatingNavigationBar(
                    items = navItems,
                    selectedIndex = selectedNavIndex,
                    onItemSelected = onNavIndexSelected,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onLongPress = { showCustomizeNavSheet = true },
                    onSearchClick = { showContextSearchSheet = true },
                    showSearchButton = selectedTab != 2 // Hide search on Labs tab (has own search)
                )
            }
        }

        /**
         * Tablet/Desktop layout (MEDIUM/EXPANDED): Navigation rail + content
         */
        @Composable
        private fun TabletDesktopLayout(
    windowWidthSizeClass: WindowWidthSizeClass,
    adaptiveNavItems: List<AdaptiveNavItem>,
    selectedRoute: String,
    onItemSelected: (String) -> Unit,
    tabContent: @Composable (Int) -> Unit,
    selectedTab: Int,
    activeDetail: moe.shizuku.manager.ui.Detail?,
    isPersistent: Boolean
) {
    val railItems = adaptiveNavItems.filter { it.alwaysShow }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp)
    ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize()) {
            NavigationRail(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(if (isPersistent) 280.dp else 72.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                selectedIndex = railItems.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0),
                onItemClicked = { index ->
                    if (index < railItems.size) {
                        onItemSelected(railItems[index].route)
                    }
                },
                itemLabelsEnabled = isPersistent,
                itemDivider = { },
                singleItemContentPadding = if (isPersistent) {
                    androidx.compose.material3.NavigationRailDefaults.PaddingValues(
                        start = 16.dp,
                        top = 8.dp,
                        end = 16.dp,
                        bottom = 8.dp
                    )
                } else {
                    androidx.compose.material3.NavigationRailDefaults.PaddingValues(8.dp)
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                railItems.forEachIndexed { index, item ->
                    val selected = item.route == selectedRoute
                    NavigationRailItem(
                        selected = selected,
                        onClick = { onItemSelected(item.route) },
                        icon = {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.title,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        label = if (isPersistent) {
                            {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            null
                        },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Show the selected tab content
                val targetTab = when {
                    activeDetail != null -> -1
                    else -> selectedTab
                }
                if (targetTab >= 0) {
                    tabContent(targetTab)
                } else {
                    // Detail screen is handled by the parent
                    Box(modifier = Modifier.fillMaxSize()) {
                        Text("Detail view: ${activeDetail?.name}")
                    }
                }
            }
        }
    }
}

companion object {
    // Track cold start: true only on first launch after process death
    @Volatile private var isColdStart = true

    fun markWarmStart() {
        isColdStart = false
    }

    fun isColdStart(): Boolean {
        return isColdStart
    }

    fun resetColdStart() {
        isColdStart = true
    }
}

@Composable
private fun AutomationBottomSheet(

        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
    }

    override fun onResume() {
        super.onResume()
        val locked = getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        if (!locked || !UsbDebuggingHideManager.isLockscreenRestrictionEnabled()) {
            UsbDebuggingHideManager.restore(this)
        }
        UsbDebuggingHideService.refresh(this)
        if (SecuritySettings.isActionProtected(SecuritySettings.ProtectedAction.APP_OPEN) && !AuthManager.isAppOpenSessionValid()) {
            isAppUnlocked.value = false
        }
        if (ModuleSettings.isAutoRefreshOnResume()) {
            checkServerStatus()
        }
        permissionRefreshTick.intValue++
    }

    private fun checkServerStatus() {
        homeModel.reload()
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.clear()
        return false
    }

    private fun startRoot() {
        moe.shizuku.manager.service.WatchdogManager.clearUserStopRequest(this@HomeActivity)
        startActivity(
            Intent(this, StarterActivity::class.java).apply {
                putExtra(StarterActivity.EXTRA_IS_ROOT, true)
            }
        )
    }

    private fun startWirelessAdb(
        onShowDiscoveryDialog: () -> Unit,
        onWadbNotEnabled: () -> Unit
    ) {
        moe.shizuku.manager.service.WatchdogManager.clearUserStopRequest(this@HomeActivity)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            onShowDiscoveryDialog()
            return
        }

        lifecycleScope.launch(Dispatchers.IO) {
            val livePort = EnvironmentUtils.getActiveAdbPort().takeIf { it > 0 }
            withContext(Dispatchers.Main) {
                if (livePort != null) {
                    startActivity(
                        Intent(this@HomeActivity, StarterActivity::class.java).apply {
                            putExtra(StarterActivity.EXTRA_IS_ROOT, false)
                            putExtra(StarterActivity.EXTRA_HOST, "127.0.0.1")
                            putExtra(StarterActivity.EXTRA_PORT, livePort)
                        }
                    )
                } else {
                    onWadbNotEnabled()
                }
            }
        }
    }

    private fun pairWirelessAdb(onShowPairDialog: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return

        if ((display?.displayId ?: -1) > 0 || isInMultiWindowMode) {
            onShowPairDialog()
        } else {
            startActivity(Intent(this, moe.shizuku.manager.adb.AdbPairingTutorialActivity::class.java))
        }
    }

    private fun runWithLocalNetworkAccess(action: () -> Unit) {
        val state = buildLocalNetworkPermissionState()
        if (!state.required || state.granted) {
            EnvironmentUtils.requestIgnoreBatteryOptimizations(this@HomeActivity)
            action()
            return
        }

        pendingLocalNetworkAction = action
        localNetworkPermissionLauncher.launch(state.missingPermissions.toTypedArray())
    }

    private fun requestLocalNetworkPermission(onGranted: () -> Unit) {
        val state = buildLocalNetworkPermissionState()
        if (!state.required || state.granted) {
            onGranted()
            return
        }

        pendingLocalNetworkAction = onGranted
        localNetworkPermissionLauncher.launch(state.missingPermissions.toTypedArray())
    }

    private fun buildLocalNetworkPermissionState(): LocalNetworkPermissionState {
        val permissions = buildList {
            if (Build.VERSION.SDK_INT >= SDK_ANDROID_17) {
                add(PERMISSION_ACCESS_LOCAL_NETWORK)
                if (isPermissionDefined(PERMISSION_USE_LOOPBACK_INTERFACE)) {
                    add(PERMISSION_USE_LOOPBACK_INTERFACE)
                }
            }
            if (Build.VERSION.SDK_INT >= SDK_ANDROID_13) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }
        val missingPermissions = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        return LocalNetworkPermissionState(
            permissions = permissions,
            missingPermissions = missingPermissions
        )
    }

    private fun copyDiagnostics(text: String) {
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText(getString(R.string.home_diagnostics_title), text))
        Toast.makeText(this, R.string.home_diagnostics_copied, Toast.LENGTH_SHORT).show()
    }
    private fun startDhizukuMode() {
        moe.shizuku.manager.service.WatchdogManager.clearUserStopRequest(this@HomeActivity)
        startActivity(
            Intent(this, StarterActivity::class.java).apply {
                putExtra(StarterActivity.EXTRA_IS_ROOT, false)
                putExtra(StarterActivity.EXTRA_IS_DHIZUKU, true)
            }
        )
    }

    private fun isPermissionDefined(permission: String): Boolean {
        return try {
            packageManager.getPermissionInfo(permission, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private const val SDK_ANDROID_13 = 33
        private const val SDK_ANDROID_17 = 37
        private const val PERMISSION_ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
        private const val PERMISSION_USE_LOOPBACK_INTERFACE = "android.permission.USE_LOOPBACK_INTERFACE"
        private var hasPromptedTcpDialogThisSession = false

        const val EXTRA_ZIP_PATH = "moe.shizuku.manager.extra.ZIP_PATH"

        /** Main-thread only: guards against re-installing the same shared ZIP after a config change. */
        private val consumedZipPaths = mutableSetOf<String>()
    }
}

internal data class LocalNetworkPermissionState(
    val permissions: List<String>,
    val missingPermissions: List<String>
) {
    val required: Boolean
        get() = permissions.isNotEmpty()
    val granted: Boolean
        get() = missingPermissions.isEmpty()
    val label: String
        get() = permissions.takeIf { it.isNotEmpty() }
            ?.joinToString { it.substringAfterLast('.') }
            ?: "none"
}

private fun pagerOffsetBlur(
    enabled: Boolean,
    offsetFraction: Float,
    intensity: Int,
    strength: Int
): androidx.compose.ui.unit.Dp {
    if (!enabled) return 0.dp
    val offset = kotlin.math.abs(offsetFraction).coerceIn(0f, 1f)
    if (offset <= 0.001f) return 0.dp
    val maxRadius = (intensity.coerceIn(0, 100) / 100f) * 24f
    if (maxRadius <= 0.01f) return 0.dp
    val sensitivity = 0.5f + (strength.coerceIn(0, 100) / 100f)
    return (offset * maxRadius * sensitivity).dp
}

internal data class HomeButtonSpec(
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int = 0,
    val imageVector: androidx.compose.ui.graphics.vector.ImageVector? = null,
    val primary: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

@Composable
private fun HomeScreen(
    serviceResource: Resource<ServiceStatus>?,
    serverState: ShizukuStateMachine.State = ShizukuStateMachine.State.STOPPED,
    grantedResource: Resource<Int>?,
    localNetworkPermissionState: LocalNetworkPermissionState,
    isPrimaryUser: Boolean,
    isRooted: Boolean,
    onSettings: () -> Unit,
    onAbout: () -> Unit,
    onModules: () -> Unit,
    onLearnMore: () -> Unit,
    onRefresh: () -> Unit,
    onStop: () -> Unit,
    onManageApps: () -> Unit,
    onTerminal: () -> Unit,
    onStartRoot: () -> Unit,
    onStartWirelessAdb: () -> Unit,
    onPairWirelessAdb: () -> Unit,
    onOpenWirelessGuide: () -> Unit,
    onShowAdbCommand: () -> Unit,
    onOpenAdbHelp: () -> Unit,
    onOpenAdbPermissionHelp: () -> Unit,
    onCopyDiagnostics: (String) -> Unit,
    onRequestLocalNetworkPermission: () -> Unit,
    onStartDhizuku: () -> Unit,
    dhizukuEnabled: Boolean,
    isVisible: Boolean,
    onOpenDeviceInfo: () -> Unit,
    onOpenAutomationSettings: () -> Unit = {},
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val status = serviceResource?.data ?: ServiceStatus()
    val grantedCount = grantedResource?.data ?: 0
    val running = serverState == ShizukuStateMachine.State.RUNNING || status.isRunning
    val adbPermission = status.permission
    if (EnvironmentUtils.isWatch(context)) {
        WearHomeScreen(
            serviceResource = serviceResource,
            grantedResource = grantedResource,
            localNetworkPermissionState = localNetworkPermissionState,
            isPrimaryUser = isPrimaryUser,
            isRooted = isRooted,
            onRefresh = onRefresh,
            onSettings = onSettings,
            onAbout = onAbout,
            onStop = onStop,
            onModules = onModules,
            onManageApps = onManageApps,
            onTerminal = onTerminal,
            onStartRoot = onStartRoot,
            onStartWirelessAdb = onStartWirelessAdb,
            onPairWirelessAdb = onPairWirelessAdb,
            onOpenWirelessGuide = onOpenWirelessGuide,
            onShowAdbCommand = onShowAdbCommand,
            onOpenAdbHelp = onOpenAdbHelp,
            onOpenAdbPermissionHelp = onOpenAdbPermissionHelp,
            onLearnMore = onLearnMore,
            onCopyDiagnostics = onCopyDiagnostics,
            onRequestLocalNetworkPermission = onRequestLocalNetworkPermission
        )
        return
    }
    val canUseWirelessAdb by produceState(
        initialValue = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R || ShizukuSettings.isTcpMode(),
        key1 = status.isRunning
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R || ShizukuSettings.isTcpMode()) {
            value = true
        } else {
            value = withContext(Dispatchers.IO) {
                EnvironmentUtils.isAdbPortLive(AdbStarter.TCP_MODE_PORT) ||
                    EnvironmentUtils.getLiveAdbTcpPort() > 0
            }
        }
    }
    val watchdogEnabled = ModuleSettings.isWatchdogEnabled()
    val tcpMode = ShizukuSettings.isTcpMode()
    val launchMode = ShizukuSettings.getLastLaunchMode()

    // Experimental (Extras > Experimental): uptime itself is recorded by the
    // process-scoped [ServiceUptime] tracker (backed by the state machine, so it
    // survives tab switches); this block only polls it for display while the
    // home tab is visible. One-second ticks keep values like "45s" moving
    // instead of appearing frozen behind a 30s refresh.
    val showUptime = ModuleSettings.isServiceUptimeShown()
    val uptimeNow by produceState(
        initialValue = ServiceUptime.uptimeMs(),
        key1 = running,
        key2 = showUptime
    ) {
        if (!showUptime || !running) return@produceState
        while (true) {
            value = ServiceUptime.uptimeMs()
            delay(1_000L)
        }
    }
    val uptimeText = if (showUptime && running && ServiceUptime.sinceMs != 0L) {
        formatServiceUptime(uptimeNow)
    } else {
        null
    }
    val diagnostics = remember(status, grantedCount, localNetworkPermissionState, isRooted, watchdogEnabled, dhizukuEnabled, tcpMode, launchMode) {
        buildDiagnostics(context, status, grantedCount, localNetworkPermissionState, isRooted, watchdogEnabled, dhizukuEnabled, tcpMode, launchMode)
    }
    val scope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }
    var showAutomationSheet by remember { mutableStateOf(false) }
    val pullToRefreshState = rememberPullToRefreshState()

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PullToRefreshBox(
                modifier = Modifier.fillMaxSize(),
                isRefreshing = isRefreshing,
                onRefresh = {
                    scope.launch {
                        isRefreshing = true
                        onRefresh()
                        delay(500L)
                        isRefreshing = false
                    }
                },
                state = pullToRefreshState,
                indicator = {}
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
            item {
                StatusHero(
                    serviceResource = serviceResource,
                    status = status,
                    running = running,
                    serverState = serverState,
                    adbPermission = adbPermission,
                    isPrimaryUser = isPrimaryUser,
                    isRooted = isRooted,
                    canUseWirelessAdb = canUseWirelessAdb,
                    dhizukuEnabled = dhizukuEnabled,
                    onStartRoot = onStartRoot,
                    onStartWirelessAdb = onStartWirelessAdb,
                    onStartDhizuku = onStartDhizuku,
                    onManageApps = onManageApps,
                    onStop = onStop,
                    uptime = uptimeText
                )
            }

            item {
                val pendingVersion = remember { mutableStateOf<String?>(null) }
                val pendingUrl = remember { mutableStateOf<String?>(null) }
                val ctx = LocalContext.current
                LaunchedEffect(Unit) {
                    val storedVersion = ModuleSettings.getPendingUpdateVersion()
                    val storedUrl = ModuleSettings.getPendingUpdateUrl()
                    val storedValid = !storedVersion.isNullOrEmpty() && !storedUrl.isNullOrEmpty() &&
                        SheveryUpdateChecker.isTagNewerThanInstalled(storedVersion) &&
                        !ModuleSettings.isUpdateDismissed(storedVersion)
                    if (storedValid) {
                        pendingVersion.value = storedVersion
                        pendingUrl.value = storedUrl
                    } else {
                        if (!storedVersion.isNullOrEmpty() || !storedUrl.isNullOrEmpty()) {
                            ModuleSettings.clearPendingUpdate()
                        }
                        pendingVersion.value = null
                        pendingUrl.value = null
                    }

                    if (ModuleSettings.isAppUpdateAutoCheckEnabled()) {
                        val live = runCatching {
                            SheveryUpdateChecker.getInstance().checkAppUpdate(ctx)
                        }.getOrNull()
                        if (live != null && live.error == null) {
                            val liveVersion = live.latestVersion
                            val liveUrl = live.downloadUrl
                            if (live.hasUpdate && !liveVersion.isNullOrBlank() && !liveUrl.isNullOrBlank() &&
                                SheveryUpdateChecker.isTagNewerThanInstalled(liveVersion)
                            ) {
                                if (!ModuleSettings.isUpdateDismissed(liveVersion)) {
                                    ModuleSettings.setPendingUpdate(
                                        version = liveVersion,
                                        url = liveUrl,
                                        detectedAt = System.currentTimeMillis()
                                    )
                                    pendingVersion.value = liveVersion
                                    pendingUrl.value = liveUrl
                                } else {
                                    pendingVersion.value = null
                                    pendingUrl.value = null
                                }
                            } else {
                                ModuleSettings.clearPendingUpdate()
                                pendingVersion.value = null
                                pendingUrl.value = null
                            }
                        }
                    }
                }
                val version = pendingVersion.value
                val url = pendingUrl.value
                val showAppUpdateInstall = remember { mutableStateOf(false) }
                if (!version.isNullOrEmpty() && !url.isNullOrEmpty()) {
                    if (showAppUpdateInstall.value) {
                        SheveryAppUpdateDialog(
                            result = SheveryAppUpdateResult(
                                hasUpdate = true,
                                currentVersion = BuildConfig.VERSION_NAME,
                                latestVersion = version,
                                releaseTitle = null,
                                releaseNotes = null,
                                downloadUrl = url,
                                htmlUrl = null,
                                isPreRelease = false,
                                publishedAt = null,
                                error = null
                            ),
                            onDismiss = { showAppUpdateInstall.value = false },
                        )
                    }
                    HomeCard(
                        icon = R.drawable.ic_outline_info_24,
                        title = ctx.getString(R.string.home_update_available_title, version),
                        body = ctx.getString(R.string.home_update_available_body),
                        enabled = true,
                        onClick = { showAppUpdateInstall.value = true },
                        trailing = {
                            IconButton(
                                onClick = {
                                    ModuleSettings.dismissPendingUpdate(version)
                                    pendingVersion.value = null
                                    pendingUrl.value = null
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss update",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    )
                }
            }

            item {
                QuickActionsPills(
                    running = running,
                    isPrimaryUser = isPrimaryUser,
                    onTerminal = onTerminal,
                    onStartWirelessAdb = onStartWirelessAdb,
                    onPairWirelessAdb = onPairWirelessAdb,
                    onOpenWirelessGuide = onOpenWirelessGuide
                )
            }

            if (running && !adbPermission) {
                item {
                    HomeCard(
                        icon = R.drawable.ic_warning_24,
                        title = stringResource(R.string.home_adb_is_limited_title),
                        body = stringResource(R.string.home_adb_is_limited_description)
                    ) {
                        HomeButtons(
                            listOf(
                                HomeButtonSpec(
                                    label = R.string.home_adb_button_view_help,
                                    icon = R.drawable.ic_help_outline_24dp,
                                    primary = true,
                                    onClick = onOpenAdbPermissionHelp
                                )
                            )
                        )
                    }
                }
            }

            if (localNetworkPermissionState.required && !localNetworkPermissionState.granted) {
                item {
                    LocalNetworkPermissionCard(
                        localNetworkPermissionState = localNetworkPermissionState,
                        onRequestLocalNetworkPermission = onRequestLocalNetworkPermission
                    )
                }
            }

            if (adbPermission) {
                item {
                    ManageAppsCard(
                        status = status,
                        grantedCount = grantedCount,
                        onClick = onManageApps
                    )
                }
            }

            if (isPrimaryUser) {
                item {
                    AdbCommandCard(
                        onShowAdbCommand = onShowAdbCommand,
                        onOpenAdbHelp = onOpenAdbHelp
                    )
                }
                if (isRooted && !running) {
                    item {
                        RootCard(onStartRoot)
                    }
                }
                if (dhizukuEnabled) {
                    item {
                        DhizukuCard(onStartDhizuku)
                    }
                }
            }

            item {
                AutomationCard(
                    onViewIntents = { showAutomationSheet = true }
                )
            }

            item {
                HomeCurrentUsageCard(isVisible = isVisible)
            }

            item {
                DiagnosticsCard(
                    diagnostics = diagnostics,
                    onCopyDiagnostics = onCopyDiagnostics
                )
            }

            item {
                HomeDeviceInfoCard(onClick = onOpenDeviceInfo)
            }
        }
    }
    PullToRefreshDefaults.LoadingIndicator(
        state = pullToRefreshState,
        isRefreshing = isRefreshing,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 8.dp)
    )

    if (showAutomationSheet) {
        AutomationBottomSheet(
            onDismiss = { showAutomationSheet = false },
            onOpenAutomationSettings = {
                showAutomationSheet = false
                onOpenAutomationSettings()
            }
        )
    }
}
}
}

@Composable
private fun StatusHero(
    serviceResource: Resource<ServiceStatus>?,
    status: ServiceStatus,
    running: Boolean,
    serverState: ShizukuStateMachine.State = ShizukuStateMachine.State.STOPPED,
    adbPermission: Boolean,
    isPrimaryUser: Boolean,
    isRooted: Boolean,
    canUseWirelessAdb: Boolean,
    dhizukuEnabled: Boolean,
    onStartRoot: () -> Unit,
    onStartWirelessAdb: () -> Unit,
    onStartDhizuku: () -> Unit,
    onManageApps: () -> Unit,
    onStop: () -> Unit,
    uptime: String? = null
) {
    val context = LocalContext.current
    val title = if (running) {
        stringResource(R.string.home_status_service_is_running, stringResource(R.string.app_name))
    } else {
        stringResource(R.string.home_status_service_not_running, stringResource(R.string.app_name))
    }
    val summary = remember(status, running) {
        buildServiceSummary(context, status)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = if (running) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    color = if (running) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        ShizukuIcon(
                            icon = if (running) R.drawable.ic_server_ok_24dp else R.drawable.ic_server_error_24dp,
                            contentDescription = null,
                            tint = if (running) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (running) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    if (summary.isNotBlank()) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (running) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    if (!uptime.isNullOrEmpty()) {
                        Text(
                            text = stringResource(R.string.home_status_uptime, uptime),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (running) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            if (serviceResource == null || serverState == ShizukuStateMachine.State.STARTING) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LoadingIndicator(Modifier.size(24.dp))
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (running) {
                    if (adbPermission) {
                        Button(onClick = onManageApps) {
                            ButtonIcon(R.drawable.ic_system_icon)
                            Text(stringResource(R.string.home_manage_apps_button))
                        }
                    }
                    if (status.uid == 0) {
                        FilledTonalButton(onClick = onStartRoot) {
                            ButtonIcon(R.drawable.ic_server_restart)
                            Text(stringResource(R.string.home_root_button_restart))
                        }
                    }
                    FilledTonalButton(onClick = onStop) {
                        ButtonIcon(R.drawable.ic_close_24)
                        Text(stringResource(R.string.action_stop))
                    }
                } else if (isPrimaryUser) {
                    if (isRooted) {
                        Button(onClick = onStartRoot) {
                            ButtonIcon(R.drawable.ic_server_start_24dp)
                            Text(stringResource(R.string.home_root_button_start))
                        }
                    }
                    if (canUseWirelessAdb) {
                        FilledTonalButton(onClick = onStartWirelessAdb) {
                            ButtonIcon(R.drawable.ic_wadb_24)
                            Text(stringResource(R.string.home_wireless_adb_title))
                        }
                    }
                    if (dhizukuEnabled) {
                        FilledTonalButton(onClick = onStartDhizuku) {
                            ButtonIcon(R.drawable.ic_system_icon)
                            Text(stringResource(R.string.home_dhizuku_title))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManageAppsCard(
    status: ServiceStatus,
    grantedCount: Int,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val running = status.isRunning
    val title = if (running) {
        context.resources.getQuantityString(
            R.plurals.home_app_management_authorized_apps_count,
            grantedCount,
            grantedCount
        )
    } else {
        stringResource(R.string.home_app_management_title)
    }
    val body = if (running) {
        stringResource(R.string.home_app_management_view_authorized_apps)
    } else {
        stringResource(R.string.home_status_service_not_running, stringResource(R.string.app_name))
    }

    SimpleActionCard(
        icon = R.drawable.ic_system_icon,
        title = title,
        body = body,
        enabled = running,
        onClick = onClick
    )
}

@Composable
private fun QuickActionsPills(
    running: Boolean,
    isPrimaryUser: Boolean,
    onTerminal: () -> Unit,
    onStartWirelessAdb: () -> Unit,
    onPairWirelessAdb: () -> Unit,
    onOpenWirelessGuide: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionPill(
                icon = Icons.Rounded.Terminal,
                label = stringResource(R.string.home_quick_terminal),
                enabled = running,
                onClick = onTerminal
            )
            if (isPrimaryUser) {
                QuickActionPill(
                    icon = Icons.Rounded.Wifi,
                    label = stringResource(R.string.home_quick_wireless),
                    onClick = onStartWirelessAdb
                )
                QuickActionPill(
                    icon = Icons.Rounded.NearMe,
                    label = stringResource(R.string.adb_pairing),
                    onClick = onPairWirelessAdb
                )
            }
        }
        if (isPrimaryUser) {
            TextButton(onClick = onOpenWirelessGuide) {
                Text(stringResource(R.string.home_wireless_adb_view_guide_button))
            }
        }
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(percent = 50),
        color = if (enabled) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun AdbCommandCard(
    onShowAdbCommand: () -> Unit,
    onOpenAdbHelp: () -> Unit
) {
    HomeCard(
        icon = R.drawable.ic_adb_24dp,
        title = HtmlText(R.string.home_adb_title),
        body = HtmlText(R.string.home_adb_description, Helps.ADB.get())
    ) {
        HomeButtons(
            listOf(
                HomeButtonSpec(
                    label = R.string.home_adb_button_view_command,
                    icon = R.drawable.ic_code_24dp,
                    primary = true,
                    onClick = onShowAdbCommand
                ),
                HomeButtonSpec(
                    label = R.string.home_adb_button_view_help,
                    icon = R.drawable.ic_help_outline_24dp,
                    onClick = onOpenAdbHelp
                )
            )
        )
    }
}

@Composable
private fun LocalNetworkPermissionCard(
    localNetworkPermissionState: LocalNetworkPermissionState,
    onRequestLocalNetworkPermission: () -> Unit
) {
    HomeCard(
        icon = R.drawable.ic_warning_24,
        title = stringResource(R.string.home_local_network_title),
        body = stringResource(
            R.string.home_local_network_description,
            localNetworkPermissionState.label
        )
    ) {
        HomeButtons(
            listOf(
                HomeButtonSpec(
                    label = R.string.home_local_network_grant,
                    icon = R.drawable.ic_settings_outline_24dp,
                    primary = true,
                    onClick = onRequestLocalNetworkPermission
                )
            )
        )
    }
}

@Composable
private fun DiagnosticsCard(
    diagnostics: String,
    onCopyDiagnostics: (String) -> Unit
) {
    HomeCard(
        icon = R.drawable.ic_outline_info_24,
        title = stringResource(R.string.home_diagnostics_title),
        body = diagnostics
    ) {
        HomeButtons(
            listOf(
                HomeButtonSpec(
                    label = R.string.home_diagnostics_copy,
                    icon = R.drawable.ic_content_copy_24,
                    primary = true,
                    onClick = { onCopyDiagnostics(diagnostics) }
                )
            )
        )
    }
}

@Composable
private fun AutomationCard(
    onViewIntents: () -> Unit
) {
    HomeCard(
        icon = R.drawable.ic_outline_play_arrow_24,
        title = stringResource(R.string.home_automation_title),
        body = stringResource(R.string.home_automation_description)
    ) {
        HomeButtons(
            listOf(
                HomeButtonSpec(
                    label = R.string.home_automation_button_view_intents,
                    icon = R.drawable.ic_code_24dp,
                    primary = true,
                    onClick = onViewIntents
                )
            )
        )
    }
}

@Composable
private fun AutomationBottomSheet(
    onDismiss: () -> Unit,
    onOpenAutomationSettings: () -> Unit
) {
    val context = LocalContext.current
    var selectedCommand by remember { mutableStateOf(Command.START) }
    var authToken by remember { mutableStateOf(ShizukuSettings.getAuthToken()) }
    var showRegenerateDialog by remember { mutableStateOf(false) }

    val action = when (selectedCommand) {
        Command.START -> PluginContract.ACTION_DIRECT_START
        Command.STOP -> PluginContract.ACTION_DIRECT_STOP
        Command.RESTART -> PluginContract.ACTION_DIRECT_RESTART
        Command.TOGGLE -> PluginContract.ACTION_DIRECT_TOGGLE
    }

    val shellCommand = "am broadcast -a $action -p ${context.packageName} -e auth $authToken"
    val isConnectorEnabled = ModuleSettings.isConnectorEnabled()

    fun copy(text: String) {
        ClipboardUtils.put(context, text)
        Toast.makeText(context, R.string.automation_copied_to_clipboard, Toast.LENGTH_SHORT).show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.home_automation_bottom_sheet_intents),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = stringResource(R.string.home_automation_bottom_sheet_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!isConnectorEnabled) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(MaterialTheme.colorScheme.error, CircleShape)
                            )
                            Text(
                                text = stringResource(R.string.home_automation_connectors_disabled_status),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = stringResource(R.string.home_automation_connectors_disabled_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Button(
                            onClick = onOpenAutomationSettings,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ShizukuIcon(
                                icon = R.drawable.ic_settings_outline_24dp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onError
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.home_automation_open_settings))
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.home_automation_connectors_active),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = stringResource(R.string.home_automation_connectors_active_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !EnvironmentUtils.isTelevision() && !EnvironmentUtils.isRooted()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = stringResource(R.string.home_automation_device_restriction, "adb tcpip 5555"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Command.START to stringResource(R.string.automation_action_start),
                    Command.STOP to stringResource(R.string.automation_action_stop),
                    Command.RESTART to stringResource(R.string.automation_action_restart),
                    Command.TOGGLE to stringResource(R.string.automation_action_toggle)
                ).forEach { (cmd, label) ->
                    FilterChip(
                        selected = selectedCommand == cmd,
                        onClick = { selectedCommand = cmd },
                        label = { Text(label) }
                    )
                }
            }

            AutomationFieldRow(
                label = stringResource(R.string.home_automation_label_action),
                value = action,
                onCopy = { copy(action) }
            )

            AutomationFieldRow(
                label = stringResource(R.string.home_automation_label_package),
                value = context.packageName,
                onCopy = { copy(context.packageName) }
            )

            AutomationFieldRow(
                label = stringResource(R.string.home_automation_label_target),
                value = "${context.packageName}/${PluginContract.MANAGER_PACKAGE}.tasker.PluginReceiver",
                onCopy = { copy("${context.packageName}/com.hamondev.shevery.tasker.PluginReceiver") }
            )

            AutomationFieldRow(
                label = stringResource(R.string.home_automation_label_extras),
                value = "auth: $authToken",
                onCopy = { copy(authToken) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showRegenerateDialog = true }) {
                            ShizukuIcon(
                                icon = R.drawable.ic_server_restart,
                                contentDescription = stringResource(R.string.home_automation_regenerate_token),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { copy(authToken) }) {
                            ShizukuIcon(
                                icon = R.drawable.ic_content_copy_24,
                                contentDescription = stringResource(R.string.automation_copied_to_clipboard),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )

            AutomationFieldRow(
                label = stringResource(R.string.home_automation_label_shell),
                value = shellCommand,
                onCopy = { copy(shellCommand) }
            )

            FilledTonalButton(
                onClick = onOpenAutomationSettings,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                ShizukuIcon(
                    icon = R.drawable.ic_settings_outline_24dp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.home_automation_open_settings))
            }
        }
    }

    if (showRegenerateDialog) {
        AlertDialog(
            onDismissRequest = { showRegenerateDialog = false },
            title = { Text(stringResource(R.string.home_automation_regenerate_token)) },
            text = { Text(stringResource(R.string.home_automation_regenerate_token_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val newToken = ShizukuSettings.generateAuthToken()
                        authToken = newToken
                        showRegenerateDialog = false
                    }
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRegenerateDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun AutomationFieldRow(
    label: String,
    value: String,
    onCopy: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCopy),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                )
            }
            if (trailing != null) {
                trailing()
            } else {
                IconButton(onClick = onCopy) {
                    ShizukuIcon(
                        icon = R.drawable.ic_content_copy_24,
                        contentDescription = stringResource(R.string.automation_copied_to_clipboard),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SimpleActionCard(
    @DrawableRes icon: Int,
    title: String,
    body: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    HomeCard(
        icon = icon,
        title = title,
        body = body,
        enabled = enabled,
        onClick = onClick
    )
}

@Composable
internal fun HomeCard(
    @DrawableRes icon: Int = 0,
    imageVector: androidx.compose.ui.graphics.vector.ImageVector? = null,
    title: String,
    body: String = "",
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit = {}
) {
    val clickableModifier = if (onClick != null) {
        Modifier.clickable(enabled = enabled, onClick = onClick)
    } else {
        Modifier
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(clickableModifier)
            .alpha(if (enabled) 1f else 0.56f),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(OmniTokens.hairlineWidth, OmniTokens.hairlineColor())
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (imageVector != null) {
                        ShizukuIcon(
                            imageVector = imageVector,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    } else if (icon != 0) {
                        ShizukuIcon(
                            icon = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (body.isNotBlank()) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                content()
            }
            if (trailing != null) {
                trailing()
            }
        }
    }
}

@Composable
internal fun HomeButtons(buttons: List<HomeButtonSpec>) {
    if (buttons.isEmpty()) return

    Spacer(Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        buttons.forEach { button ->
            if (button.primary) {
                Button(
                    enabled = button.enabled,
                    onClick = button.onClick,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    ButtonIcon(button.icon, button.imageVector)
                    Text(stringResource(button.label))
                }
            } else if (button.enabled) {
                FilledTonalButton(
                    onClick = button.onClick,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    ButtonIcon(button.icon, button.imageVector)
                    Text(stringResource(button.label))
                }
            } else {
                OutlinedButton(
                    enabled = false,
                    onClick = button.onClick,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    ButtonIcon(button.icon, button.imageVector)
                    Text(stringResource(button.label))
                }
            }
        }
    }
}

@Composable
private fun ButtonIcon(
    @DrawableRes icon: Int = 0,
    imageVector: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    if (imageVector != null) {
        ShizukuIcon(
            imageVector = imageVector,
            contentDescription = null,
            modifier = Modifier
                .padding(end = 8.dp)
                .size(18.dp)
        )
    } else if (icon != 0) {
        ShizukuIcon(
            icon = icon,
            contentDescription = null,
            modifier = Modifier
                .padding(end = 8.dp)
                .size(18.dp)
        )
    }
}

private fun formatServiceUptime(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        minutes > 0 -> "${minutes}m"
        else -> "${seconds}s"
    }
}

internal fun buildServiceSummary(context: android.content.Context, status: ServiceStatus): String {
    if (!status.isRunning) return ""

    val user = when {
        ShizukuSettings.getLastLaunchMode() == ShizukuSettings.LaunchMethod.DHIZUKU -> "dhizuku"
        status.uid == 0 -> "root"
        else -> "adb"
    }
    val version = "${status.apiVersion}.${status.patchVersion}"
    val latestVersion = "${Shizuku.getLatestServiceVersion()}.${ShizukuApiConstants.SERVER_PATCH_VERSION}"
    val raw = if (
        status.apiVersion != Shizuku.getLatestServiceVersion() ||
        status.patchVersion != ShizukuApiConstants.SERVER_PATCH_VERSION
    ) {
        context.getString(R.string.home_status_service_version_update, user, version, latestVersion)
    } else {
        context.getString(R.string.home_status_service_version, user, version)
    }
    return htmlToPlainText(raw)
}


@Composable
private fun RootCard(onStartRoot: () -> Unit) {
    HomeCard(
        icon = R.drawable.ic_server_start_24dp,
        title = HtmlText(R.string.home_root_title),
        body = HtmlText(R.string.home_root_description, Helps.SUI.get())
    ) {
        HomeButtons(
            listOf(
                HomeButtonSpec(
                    label = R.string.home_root_button_start,
                    icon = R.drawable.ic_server_start_24dp,
                    primary = true,
                    onClick = onStartRoot
                )
            )
        )
    }
}

@Composable
private fun DhizukuCard(onStartDhizuku: () -> Unit) {
    HomeCard(
        icon = R.drawable.ic_system_icon,
        title = HtmlText(R.string.home_dhizuku_title),
        body = HtmlText(R.string.home_dhizuku_description)
    ) {
        HomeButtons(
            listOf(
                HomeButtonSpec(
                    label = R.string.home_root_button_start,
                    icon = R.drawable.ic_server_start_24dp,
                    primary = true,
                    onClick = onStartDhizuku
                )
            )
        )
    }
}

@Composable
private fun DialogTitleText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun LockedScreen(onUnlock: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(
                painter = androidx.compose.ui.res.painterResource(R.drawable.ic_security_24dp),
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.security_locked_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.security_locked_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onUnlock,
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(stringResource(R.string.security_unlock_button))
            }
        }
    }
}
