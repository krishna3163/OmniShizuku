@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package moe.shizuku.manager.settings

import android.content.ActivityNotFoundException
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import io.sentry.Sentry
import moe.shizuku.manager.about.AboutActivity
import moe.shizuku.manager.about.ShizukuApp
import moe.shizuku.manager.about.ShizukuApps
import moe.shizuku.manager.utils.FirebaseTelemetry
import android.os.Build
import android.text.TextUtils
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.clickable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.shizuku.manager.home.AppOpeningSplashScreen
import moe.shizuku.manager.home.StartupAnimationPreset
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.ShizukuSettings.LANGUAGE
import moe.shizuku.manager.ShizukuSettings.NIGHT_MODE
import moe.shizuku.manager.app.ThemeHelper
import moe.shizuku.manager.app.ThemeHelper.KEY_BLACK_NIGHT_THEME
import moe.shizuku.manager.app.ThemeHelper.KEY_USE_SYSTEM_COLOR
import moe.shizuku.manager.deviceowner.DeviceOwnerManager
import moe.shizuku.manager.accessibility.AccessibilityManagerActivity
import androidx.compose.material3.TextField
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.comput.agent.AgentSafetyMode
import moe.shizuku.manager.module.ModuleSettings
import moe.shizuku.manager.stealth.StealthApkGenerator
import moe.shizuku.manager.commandium.AiProviderRepository
import moe.shizuku.manager.ai.provider.AIProviderManager
import moe.shizuku.manager.ai.ui.DiagnosticHistoryScreen
import moe.shizuku.manager.ai.ui.OmniAiChatScreen
import moe.shizuku.manager.ai.ui.OmniAiProvidersScreen
import moe.shizuku.manager.module.update.AppUpdateSettingsGroup
import moe.shizuku.manager.adb.AdbArm
import moe.shizuku.manager.adb.AdbStarter
import moe.shizuku.manager.service.WatchdogManager
import moe.shizuku.manager.starter.StarterActivity
import moe.shizuku.manager.utils.CustomTabsHelper
import moe.shizuku.manager.utils.EnvironmentUtils
import moe.shizuku.manager.ui.components.communication.OmniCircularProgress
import moe.shizuku.manager.ui.components.selection.OmniRadioButton
import moe.shizuku.manager.ui.components.selection.OmniSlider
import moe.shizuku.manager.ui.compose.GroupDivider
import moe.shizuku.manager.ui.compose.MonospaceLog
import moe.shizuku.manager.ui.compose.SectionHeader
import moe.shizuku.manager.ui.compose.SettingsGroup
import moe.shizuku.manager.ui.compose.SettingsRow
import moe.shizuku.manager.ui.compose.ShizukuLazyScaffold
import moe.shizuku.manager.ui.compose.SwitchSettingsRow
import moe.shizuku.manager.ui.compose.htmlToPlainText
import moe.shizuku.manager.ui.theme.OmniTokens
import rikka.core.util.ResourceUtils
import rikka.core.util.ClipboardUtils
import rikka.material.app.LocaleDelegate
import rikka.shizuku.Shizuku
import rikka.shizuku.manager.ShizukuLocales
import java.util.Locale
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Lifecycle.State
import android.widget.Toast
import moe.shizuku.manager.utils.BackupRestoreUtil
import moe.shizuku.manager.utils.AiExplainUtil
import moe.shizuku.manager.search.model.DownloadStatus
import moe.shizuku.manager.search.model.SearchEngineInfo
import moe.shizuku.manager.search.model.SearchEngineRepositoryProvider
import moe.shizuku.manager.search.model.SearchEngineType
import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.components.communication.OmniLinearProgress
import moe.shizuku.manager.ui.theme.OmniShapes

enum class SettingsSection(
    @param:StringRes val titleRes: Int,
    @param:StringRes val summaryRes: Int,
    @param:DrawableRes val iconRes: Int,
) {
    APPLICATION(
        R.string.settings_application,
        R.string.settings_section_startup_summary,
        R.drawable.ic_settings_outline_24dp
    ),
    APPEARANCE(
        R.string.settings_appearance,
        R.string.settings_section_appearance_summary,
        R.drawable.ic_outline_dark_mode_24
    ),
    SECURITY(
        R.string.settings_security_title,
        R.string.settings_security_summary,
        R.drawable.ic_security_24dp
    ),
    DEVICE_OWNER(
        R.string.settings_device_owner_title,
        R.string.settings_device_owner_summary,
        R.drawable.ic_device_owner_24dp
    ),
    MODULES(
        R.string.modules_settings_title,
        R.string.settings_section_modules_summary,
        R.drawable.ic_adb_24dp
    ),
    UPDATES(
        R.string.settings_update_group_title,
        R.string.settings_section_updates_summary,
        R.drawable.ic_system_update_24
    ),
    AI(
        R.string.comput_settings,
        R.string.settings_section_ai_summary,
        R.drawable.ic_code_24dp
    ),
    SEARCH(
        R.string.search_settings_title,
        R.string.search_settings_summary,
        R.drawable.ic_code_24dp
    ),
    BACKUPS(
        R.string.settings_backups_title,
        R.string.settings_section_backups_summary,
        R.drawable.ic_settings_backup_restore_24dp
    ),
    AUTOMATION(
        R.string.automation_settings_title,
        R.string.automation_section_summary,
        R.drawable.ic_outline_play_arrow_24
    ),
    EXTRAS(
        R.string.settings_extras_title,
        R.string.settings_section_extras_summary,
        R.drawable.ic_system_icon
    ),
    ABOUT(
        R.string.action_about,
        R.string.settings_section_about_summary,
        R.drawable.ic_outline_info_24
    ),
}

private sealed interface SettingsNav {
    data object Hub : SettingsNav
    data class Section(val section: SettingsSection) : SettingsNav
    data object UpdateSettings : SettingsNav
    data object CompatStubs : SettingsNav
    data object DeviceOwnerTransfer : SettingsNav
    data object DeviceOwnerDelegation : SettingsNav
    data object ContributorsCredits : SettingsNav
    data object Recommendations : SettingsNav
    data object PlusSuite : SettingsNav
    data object Hiding : SettingsNav
    data class HidingDetail(val detail: moe.shizuku.manager.ui.Detail) : SettingsNav
}


@Composable
fun SettingsScreen(
    listState: LazyListState = rememberLazyListState(),
    targetSection: SettingsSection? = null,
    onTargetSectionConsumed: (() -> Unit)? = null,
    onCustomizeNavClick: (() -> Unit)? = null,
    onOpenDetail: ((moe.shizuku.manager.ui.Detail) -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = context as? Activity

    val prefs = ShizukuSettings.getPreferences()

    var startOnBoot by remember {
        mutableStateOf(ShizukuSettings.getStartOnBoot())
    }
    var rooted by remember { mutableStateOf(false) }
    var watchdog by remember {
        mutableStateOf(ModuleSettings.isWatchdogEnabled())
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Root check + one-time stale-pref cleanup on first composition
    LaunchedEffect(Unit) {
        rooted = withContext(Dispatchers.IO) { EnvironmentUtils.isRooted() }
        if (!rooted && ShizukuSettings.getStartOnBoot()) {
            withContext(Dispatchers.IO) {
                ShizukuSettings.setStartOnBoot(context, false)
                startOnBoot = false
            }
        }
    }

    // Re-check root and watchdog state whenever the activity is in the foreground
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            watchdog = ModuleSettings.isWatchdogEnabled()
            withContext(Dispatchers.IO) {
                rooted = EnvironmentUtils.isRooted()
            }
        }
    }
    var adbStartOnBoot by remember {
        mutableStateOf(ShizukuSettings.getStartOnBootAdb())
    }
    var dhizukuEnabled by remember {
        mutableStateOf(ModuleSettings.isDhizukuEnabled())
    }
    var showStealthDialog by remember { mutableStateOf(false) }
    var stealthFileName by remember {
        mutableStateOf("SystemToolkit-v${BuildConfig.VERSION_NAME}")
    }
    var stealthAppName by remember { mutableStateOf(StealthApkGenerator.TEMPLATE_APP_NAME) }
    var stealthPackage by remember { mutableStateOf(StealthApkGenerator.randomPackage()) }
    var notifyDeath by remember {
        mutableStateOf(ModuleSettings.isNotifyOnServiceDeath())
    }
    var showDhizukuDialog by remember { mutableStateOf(false) }
    var wifiReassert by remember {
        mutableStateOf(ModuleSettings.isWifiReassertEnabled())
    }
    var startupAnimation by remember { mutableIntStateOf(ShizukuSettings.getStartupAnimation()) }
    var startupChime by remember { mutableStateOf(ShizukuSettings.isStartupAnimationChimeEnabled()) }
    var showStartupPicker by remember { mutableStateOf(false) }
    var previewPreset by remember { mutableStateOf<Int?>(null) }
    var autoDisableUsbDebugging by remember {
        mutableStateOf(ShizukuSettings.getAutoDisableUsbDebugging())
    }
    var tcpMode by remember {
        mutableStateOf(ShizukuSettings.isTcpMode())
    }
    var languageTag by remember {
        mutableStateOf(prefs.getString(LANGUAGE, "SYSTEM") ?: "SYSTEM")
    }
    var nightMode by remember {
        mutableIntStateOf(ShizukuSettings.getNightMode())
    }
    var blackNightTheme by remember {
        mutableStateOf(ThemeHelper.isBlackNightTheme(context))
    }
    var festiveFireworks by remember {
        mutableStateOf(ShizukuSettings.isFestiveFireworksEnabled())
    }
    var useSystemColor by remember {
        mutableStateOf(ThemeHelper.isUsingSystemColor())
    }
    var classicNav by remember {
        mutableStateOf(ShizukuSettings.isClassicNav())
    }
    var swipeBetweenTabs by remember {
        mutableStateOf(ShizukuSettings.isSwipeBetweenTabs())
    }
    var motionBlur by remember {
        mutableStateOf(ShizukuSettings.isMotionBlurEnabled())
    }
    var motionBlurIntensity by remember {
        mutableIntStateOf(ShizukuSettings.getMotionBlurIntensity())
    }
    var motionBlurStrength by remember {
        mutableIntStateOf(ShizukuSettings.getMotionBlurStrength())
    }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showNightDialog by remember { mutableStateOf(false) }
    var showModuleModeDialog by remember { mutableStateOf(false) }
    var showCustomPermissionsDialog by remember { mutableStateOf(false) }
    var pendingTcpModeChange by remember { mutableStateOf<Boolean?>(null) }

    var moduleAccessMode by remember {
        mutableStateOf(ModuleSettings.getAccessMode())
    }
    var customPermissions by remember {
        mutableStateOf(ModuleSettings.getCustomPermissions())
    }
    var moduleBackground by remember {
        mutableStateOf(ModuleSettings.allowBackgroundActions())
    }
    var recommandWebUi by remember {
        mutableStateOf(ModuleSettings.recommandForWebUi())
    }
    var recommandAction by remember {
        mutableStateOf(ModuleSettings.recommandForAction())
    }
    var computAiName by remember {
        mutableStateOf(ModuleSettings.getComputAiName())
    }
    var computAiBaseUrl by remember {
        mutableStateOf(ModuleSettings.getComputAiBaseUrl())
    }
    var computAiModel by remember {
        mutableStateOf(ModuleSettings.getComputAiModel())
    }
    var computRecommand by remember {
        mutableStateOf(ModuleSettings.isComputRecommandEnabled())
    }
    var agentSafetyMode by remember {
        mutableStateOf(ModuleSettings.getAgentSafetyMode())
    }
    var agentMaxSteps by remember {
        mutableStateOf(ModuleSettings.getAgentMaxSteps())
    }
    var agentAskShell by remember {
        mutableStateOf(ModuleSettings.isAgentAskShell())
    }
    var agentAskModule by remember {
        mutableStateOf(ModuleSettings.isAgentAskModuleService())
    }
    var showAgentModeDialog by remember { mutableStateOf(false) }
    var showAgentStepsDialog by remember { mutableStateOf(false) }
    var showAiManager by remember { mutableStateOf(false) }
    var showOmniAiProviders by remember { mutableStateOf(false) }
    var showOmniAiChat by remember { mutableStateOf(false) }
    var omniAiInitialPrompt by remember { mutableStateOf("") }
    var showDiagnosticHistory by remember { mutableStateOf(false) }
    var aiProvidersVersion by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var showMissingPermissionDialog by remember { mutableStateOf(false) }
    var connectorEnabled by remember { mutableStateOf(ModuleSettings.isConnectorEnabled()) }
    var authToken by remember { mutableStateOf(ShizukuSettings.getAuthToken()) }
    var showRegenerateTokenDialog by remember { mutableStateOf(false) }
    var verboseLogging by remember { mutableStateOf(ModuleSettings.isVerboseLogging()) }
    var notifyRecovery by remember { mutableStateOf(ModuleSettings.isNotifyOnRecovery()) }
    var autoRefresh by remember { mutableStateOf(ModuleSettings.isAutoRefreshOnResume()) }
    val searchRepository = remember { SearchEngineRepositoryProvider.create(context) }
    var aiExplain by remember { mutableStateOf(ModuleSettings.isComputAiExplainEnabled()) }
    var expHaptics by remember { mutableStateOf(ModuleSettings.isServiceStateHapticsEnabled()) }
    var expUptime by remember { mutableStateOf(ModuleSettings.isServiceUptimeShown()) }
    var expKeepScreen by remember { mutableStateOf(ModuleSettings.isKeepScreenOnWhileStarting()) }
    var shakeToReportBug by remember { mutableStateOf(ShizukuSettings.isShakeToReportBug()) }
    var showUnsafeDialog by remember { mutableStateOf(false) }
    var showRevokeDialog by remember { mutableStateOf(false) }
    var recreateTick by remember { mutableIntStateOf(0) }
    var nav by remember {
        mutableStateOf<SettingsNav>(
            if (targetSection != null) SettingsNav.Section(targetSection) else SettingsNav.Hub
        )
    }

    LaunchedEffect(targetSection) {
        if (targetSection != null) {
            nav = SettingsNav.Section(targetSection)
            onTargetSectionConsumed?.invoke()
        }
    }

    // AI Provider manager replaces the whole Settings screen while open:
    // composing it after the Scaffold stacked a second TopAppBar over this
    // screen's (dead touches on its buttons); early-return keeps one top bar.
    if (showOmniAiChat) {
        BackHandler { showOmniAiChat = false }
        OmniAiChatScreen(
            initialPrompt = omniAiInitialPrompt,
            bottomPadding = 112.dp,
            onNavigateUp = { showOmniAiChat = false },
            onOpenProviders = {
                showOmniAiChat = false
                showOmniAiProviders = true
            }
        )
        return
    }

    if (showDiagnosticHistory) {
        BackHandler { showDiagnosticHistory = false }
        DiagnosticHistoryScreen(
            onNavigateUp = { showDiagnosticHistory = false },
            onAskAi = { prompt ->
                omniAiInitialPrompt = prompt
                showDiagnosticHistory = false
                showOmniAiChat = true
            }
        )
        return
    }

    if (showOmniAiProviders) {
        BackHandler { showOmniAiProviders = false }
        OmniAiProvidersScreen(
            onNavigateUp = {
                showOmniAiProviders = false
                aiProvidersVersion++
            },
            onOpenChat = {
                omniAiInitialPrompt = ""
                showOmniAiProviders = false
                showOmniAiChat = true
            },
            onOpenHistory = {
                showOmniAiProviders = false
                showDiagnosticHistory = true
            }
        )
        return
    }

    if (showAiManager) {
        BackHandler { showAiManager = false }
        AiManagerScreen(
            onNavigateUp = { showAiManager = false },
            onChanged = {
                aiProvidersVersion++
                computAiName = ModuleSettings.getComputAiName()
                computAiBaseUrl = ModuleSettings.getComputAiBaseUrl()
                computAiModel = ModuleSettings.getComputAiModel()
            }
        )
        return
    }

    fun tcpModeNeedsRestart(enabled: Boolean): Boolean {
        val currentPort = EnvironmentUtils.getActiveAdbPort()
        return Shizuku.pingBinder() && currentPort > 0 && when {
            enabled -> currentPort != AdbStarter.TCP_MODE_PORT
            else -> currentPort == AdbStarter.TCP_MODE_PORT
        }
    }

    fun restartAdbForTcpMode() {
        val port = EnvironmentUtils.getActiveAdbPort().takeIf { it > 0 } ?: return
        WatchdogManager.clearUserStopRequest(context)
        activity?.startActivity(
            Intent(context, StarterActivity::class.java).apply {
                putExtra(StarterActivity.EXTRA_IS_ROOT, false)
                putExtra(StarterActivity.EXTRA_HOST, "127.0.0.1")
                putExtra(StarterActivity.EXTRA_PORT, port)
            }
        )
    }

    fun applyTcpMode(enabled: Boolean, restart: Boolean = false) {
        ShizukuSettings.setTcpMode(enabled)
        tcpMode = ShizukuSettings.isTcpMode()
        if (restart) {
            restartAdbForTcpMode()
        }
    }

    val scope = rememberCoroutineScope()

    fun handleStealthSave(fileName: String, appName: String, packageName: String) {
        scope.launch {
            val savedName = try {
                withContext(Dispatchers.IO) {
                    StealthApkGenerator.saveToDownloads(context, fileName, packageName, appName)
                }
            } catch (_: Throwable) {
                null
            }
            if (savedName != null) {
                Toast.makeText(
                    context,
                    context.getString(R.string.settings_stealth_saved, savedName),
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Toast.makeText(
                    context,
                    context.getString(R.string.settings_stealth_save_failed),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        BackupRestoreUtil.backup(context, output)
                    } ?: error("Failed to open output stream")
                }
            }.onSuccess {
                Toast.makeText(context, "Backup completed successfully", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Backup failed: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        BackupRestoreUtil.restore(context, input)
                    } ?: error("Failed to open input stream")
                }
            }.onSuccess {
                Toast.makeText(context, "Restore completed successfully", Toast.LENGTH_SHORT).show()
                startOnBoot = ShizukuSettings.getStartOnBoot()
                adbStartOnBoot = ShizukuSettings.getStartOnBootAdb()
                watchdog = ModuleSettings.isWatchdogEnabled()
                dhizukuEnabled = ModuleSettings.isDhizukuEnabled()
                notifyDeath = ModuleSettings.isNotifyOnServiceDeath()
                languageTag = prefs.getString(LANGUAGE, "SYSTEM") ?: "SYSTEM"
                nightMode = ShizukuSettings.getNightMode()
                blackNightTheme = ThemeHelper.isBlackNightTheme(context)
                festiveFireworks = ShizukuSettings.isFestiveFireworksEnabled()
                useSystemColor = ThemeHelper.isUsingSystemColor()
                moduleAccessMode = ModuleSettings.getAccessMode()
                customPermissions = ModuleSettings.getCustomPermissions()
                moduleBackground = ModuleSettings.allowBackgroundActions()
                recommandWebUi = ModuleSettings.recommandForWebUi()
                recommandAction = ModuleSettings.recommandForAction()
                computAiName = ModuleSettings.getComputAiName()
                computAiBaseUrl = ModuleSettings.getComputAiBaseUrl()
                computAiModel = ModuleSettings.getComputAiModel()
                computRecommand = ModuleSettings.isComputRecommandEnabled()
                classicNav = ShizukuSettings.isClassicNav()
                swipeBetweenTabs = ShizukuSettings.isSwipeBetweenTabs()
                motionBlur = ShizukuSettings.isMotionBlurEnabled()
                motionBlurIntensity = ShizukuSettings.getMotionBlurIntensity()
                motionBlurStrength = ShizukuSettings.getMotionBlurStrength()
                connectorEnabled = ModuleSettings.isConnectorEnabled()
                verboseLogging = ModuleSettings.isVerboseLogging()
                notifyRecovery = ModuleSettings.isNotifyOnRecovery()
                autoRefresh = ModuleSettings.isAutoRefreshOnResume()
                aiExplain = ModuleSettings.isComputAiExplainEnabled()
                expHaptics = ModuleSettings.isServiceStateHapticsEnabled()
                expUptime = ModuleSettings.isServiceUptimeShown()
                expKeepScreen = ModuleSettings.isKeepScreenOnWhileStarting()
                agentSafetyMode = ModuleSettings.getAgentSafetyMode()
                agentMaxSteps = ModuleSettings.getAgentMaxSteps()
                agentAskShell = ModuleSettings.isAgentAskShell()
                agentAskModule = ModuleSettings.isAgentAskModuleService()
                recreateTick++
            }.onFailure {
                Toast.makeText(context, "Restore failed: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val localeOptions = remember(languageTag) {
        buildLocaleOptions(context, languageTag)
    }
    val languageSummary = localeOptions.firstOrNull { it.tag == languageTag }
        ?.let { it.summary ?: it.title }
        ?: stringResource(rikka.core.R.string.follow_system)
    val nightValues = context.resources.getIntArray(R.array.night_mode_value).toList()
    val nightLabels = stringArrayResource(R.array.night_mode).toList()
    val nightSummary = when (nightMode) {
        AppCompatDelegate.MODE_NIGHT_NO -> nightLabels.getOrElse(0) {
            stringResource(rikka.core.R.string.follow_system)
        }
        AppCompatDelegate.MODE_NIGHT_YES -> nightLabels.getOrElse(1) {
            stringResource(rikka.core.R.string.follow_system)
        }
        else -> nightLabels.getOrElse(2) {
            stringResource(rikka.core.R.string.follow_system)
        }
    }
    LaunchedEffect(recreateTick) {
        if (recreateTick > 0) {
            delay(260)
            activity?.recreate()
        }
    }

    AnimatedContent(
        targetState = nav,
        transitionSpec = {
            val forward = when {
                targetState is SettingsNav.Hub -> false
                initialState is SettingsNav.Hub -> true
                targetState is SettingsNav.UpdateSettings -> true
                initialState is SettingsNav.UpdateSettings -> false
                targetState is SettingsNav.CompatStubs -> true
                initialState is SettingsNav.CompatStubs -> false
                targetState is SettingsNav.DeviceOwnerTransfer -> true
                initialState is SettingsNav.DeviceOwnerTransfer -> false
                targetState is SettingsNav.DeviceOwnerDelegation -> true
                initialState is SettingsNav.DeviceOwnerDelegation -> false
                targetState is SettingsNav.ContributorsCredits -> true
                initialState is SettingsNav.ContributorsCredits -> false
                targetState is SettingsNav.Recommendations -> true
                initialState is SettingsNav.Recommendations -> false
                targetState is SettingsNav.PlusSuite -> true
                initialState is SettingsNav.PlusSuite -> false
                targetState is SettingsNav.HidingDetail -> true
                initialState is SettingsNav.HidingDetail -> false
                targetState is SettingsNav.Hiding -> true
                initialState is SettingsNav.Hiding -> false
                else -> true
            }
            if (forward) {
                (slideInHorizontally(animationSpec = tween(300)) { fullWidth -> fullWidth } +
                    fadeIn(animationSpec = tween(300)))
                    .togetherWith(
                        slideOutHorizontally(animationSpec = tween(300)) { fullWidth -> -fullWidth / 4 } +
                            fadeOut(animationSpec = tween(300))
                    )
            } else {
                (slideInHorizontally(animationSpec = tween(300)) { fullWidth -> -fullWidth / 4 } +
                    fadeIn(animationSpec = tween(300)))
                    .togetherWith(
                        slideOutHorizontally(animationSpec = tween(300)) { fullWidth -> fullWidth } +
                            fadeOut(animationSpec = tween(300))
                    )
            }
        },
        label = "settings-nav"
    ) { current ->
        when (current) {
            SettingsNav.UpdateSettings -> {
                BackHandler { nav = SettingsNav.Section(SettingsSection.UPDATES) }
                moe.shizuku.manager.module.update.UpdateSettingsScreen(
                    onNavigateUp = { nav = SettingsNav.Section(SettingsSection.UPDATES) }
                )
            }
            SettingsNav.CompatStubs -> {
                BackHandler { nav = SettingsNav.Section(SettingsSection.APPLICATION) }
                CompatStubsScreen(
                    onNavigateUp = { nav = SettingsNav.Section(SettingsSection.APPLICATION) }
                )
            }
            SettingsNav.DeviceOwnerTransfer -> {
                BackHandler { nav = SettingsNav.Section(SettingsSection.DEVICE_OWNER) }
                DeviceOwnerTransferScreen(
                    onNavigateUp = { nav = SettingsNav.Section(SettingsSection.DEVICE_OWNER) }
                )
            }
            SettingsNav.DeviceOwnerDelegation -> {
                BackHandler { nav = SettingsNav.Section(SettingsSection.DEVICE_OWNER) }
                DeviceOwnerDelegationScreen(
                    onNavigateUp = { nav = SettingsNav.Section(SettingsSection.DEVICE_OWNER) }
                )
            }
            SettingsNav.ContributorsCredits -> {
                BackHandler { nav = SettingsNav.Section(SettingsSection.ABOUT) }
                ContributorsCreditsScreen(
                    onNavigateUp = { nav = SettingsNav.Section(SettingsSection.ABOUT) }
                )
            }
            SettingsNav.Recommendations -> {
                BackHandler { nav = SettingsNav.Section(SettingsSection.ABOUT) }
                RecommendationsScreen(
                    onNavigateUp = { nav = SettingsNav.Section(SettingsSection.ABOUT) }
                )
            }
            SettingsNav.PlusSuite -> {
                BackHandler { nav = SettingsNav.Hub }
                moe.shizuku.manager.plusfeatures.OmniPlusSettingsScreen(
                    onBack = { nav = SettingsNav.Hub },
                    bottomPadding = 112.dp
                )
            }
            SettingsNav.Hiding -> {
                BackHandler { nav = SettingsNav.Hub }
                moe.shizuku.manager.ui.screen.HidingScreen(
                    bottomPadding = 112.dp,
                    onBack = { nav = SettingsNav.Hub },
                    onOpenDetail = { detail -> nav = SettingsNav.HidingDetail(detail) }
                )
            }
            is SettingsNav.HidingDetail -> {
                BackHandler { nav = SettingsNav.Hiding }
                val feature = current.detail.feature
                if (feature != null) {
                    moe.shizuku.manager.ui.screen.LabsToggleScreen(
                        feature = feature,
                        bottomPadding = 112.dp,
                        onBack = { nav = SettingsNav.Hiding }
                    )
                } else {
                    LaunchedEffect(current.detail) { nav = SettingsNav.Hiding }
                }
            }
            is SettingsNav.Section -> {
                BackHandler { nav = SettingsNav.Hub }
                val sectionListState = rememberSaveable(current.section, saver = LazyListState.Saver) { LazyListState() }
                ShizukuLazyScaffold(
                    title = stringResource(current.section.titleRes),
                    onNavigateUp = { nav = SettingsNav.Hub },
                    bottomInset = 112.dp,
                    listState = sectionListState
                ) {
                    when (current.section) {
                        SettingsSection.APPLICATION -> {
                            item {
                                moe.shizuku.manager.telemetry.OmniTelemetrySettingsCard(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                            applicationSectionContent(
                            rooted = rooted,
                            startOnBoot = startOnBoot,
                            adbStartOnBoot = adbStartOnBoot,
                            tcpMode = tcpMode,
                            watchdog = watchdog,
                            dhizukuEnabled = dhizukuEnabled,
                            notifyDeath = notifyDeath,
                            wifiReassert = wifiReassert,
                            autoDisableUsbDebugging = autoDisableUsbDebugging,
                            showStealthRow = true,
                            stealthSummary = context.getString(R.string.settings_stealth_version_summary),
                            onOpenCompatStubs = { nav = SettingsNav.CompatStubs },
                            onOpenStealthDialog = {
                                stealthFileName = "SystemToolkit-v${BuildConfig.VERSION_NAME}"
                                stealthAppName = StealthApkGenerator.TEMPLATE_APP_NAME
                                stealthPackage = StealthApkGenerator.randomPackage()
                                showStealthDialog = true
                            },
                            onStartOnBootChange = { enabled ->
                                ShizukuSettings.setStartOnBoot(context, enabled)
                                startOnBoot = ShizukuSettings.getStartOnBoot()
                                if (enabled) {
                                    EnvironmentUtils.requestIgnoreBatteryOptimizations(context)
                                }
                            },
                            onAdbStartOnBootChange = { enabled ->
                                if (enabled) {
                                    val hasPermission = AdbArm.canArm(context)
                                    if (hasPermission) {
                                        ShizukuSettings.setStartOnBootAdb(context, true)
                                        adbStartOnBoot = true
                                        if (!tcpMode) {
                                            Toast.makeText(
                                                context,
                                                R.string.settings_start_on_boot_adb_warning_no_tcp,
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    } else {
                                        showMissingPermissionDialog = true
                                    }
                                } else {
                                    ShizukuSettings.setStartOnBootAdb(context, false)
                                    adbStartOnBoot = false
                                }
                            },
                            onWatchdogChange = { enabled ->
                                ModuleSettings.setWatchdogEnabled(enabled)
                                watchdog = ModuleSettings.isWatchdogEnabled()
                                moe.shizuku.manager.service.WatchdogManager.reconcileService(context)
                            },
                            onDhizukuToggle = { enabled ->
                                if (enabled) {
                                    showDhizukuDialog = true
                                } else {
                                    ModuleSettings.setDhizukuEnabled(false)
                                    dhizukuEnabled = false
                                }
                            },
                            onNotifyDeathChange = { enabled ->
                                ModuleSettings.setNotifyOnServiceDeath(enabled)
                                notifyDeath = ModuleSettings.isNotifyOnServiceDeath()
                            },
                            onWifiReassertChange = { enabled ->
                                ModuleSettings.setWifiReassertEnabled(enabled)
                                wifiReassert = ModuleSettings.isWifiReassertEnabled()
                            },
                            onAutoDisableUsbDebuggingChange = { enabled ->
                                ShizukuSettings.setAutoDisableUsbDebugging(enabled)
                                autoDisableUsbDebugging = ShizukuSettings.getAutoDisableUsbDebugging()
                            },
                            onTcpModeChange = { enabled ->
                                if (tcpModeNeedsRestart(enabled)) {
                                    pendingTcpModeChange = enabled
                                } else {
                                    applyTcpMode(enabled)
                                }
                            }
                        )
                        }
                        SettingsSection.APPEARANCE -> {
                            appearanceSectionContent(
                                languageSummary = languageSummary,
                                nightSummary = nightSummary,
                                nightMode = nightMode,
                                blackNightTheme = blackNightTheme,
                                useSystemColor = useSystemColor,
                                festiveFireworks = festiveFireworks,
                                onFestiveFireworksChange = { enabled ->
                                    ShizukuSettings.setFestiveFireworksEnabled(enabled)
                                    festiveFireworks = enabled
                                },
                                classicNav = classicNav,
                                onLanguageClick = { showLanguageDialog = true },
                                onNightClick = { showNightDialog = true },
                                onBlackNightChange = { enabled ->
                                    prefs.edit().putBoolean(KEY_BLACK_NIGHT_THEME, enabled).apply()
                                    blackNightTheme = enabled
                                    if (ResourceUtils.isNightMode(context.resources.configuration)) {
                                        recreateTick++
                                    }
                                },
                                onUseSystemColorChange = { enabled ->
                                    prefs.edit().putBoolean(KEY_USE_SYSTEM_COLOR, enabled).apply()
                                    useSystemColor = enabled
                                    recreateTick++
                                },
                                onClassicNavChange = { enabled ->
                                    ShizukuSettings.setClassicNav(enabled)
                                    classicNav = enabled
                                },
                                swipeBetweenTabs = swipeBetweenTabs,
                                motionBlur = motionBlur,
                                motionBlurIntensity = motionBlurIntensity,
                                motionBlurStrength = motionBlurStrength,
                                onSwipeBetweenTabsChange = { enabled ->
                                    ShizukuSettings.setSwipeBetweenTabs(enabled)
                                    swipeBetweenTabs = enabled
                                },
                                onMotionBlurChange = { enabled ->
                                    ShizukuSettings.setMotionBlurEnabled(enabled)
                                    motionBlur = enabled
                                },
                                onMotionBlurIntensityChange = { value ->
                                    ShizukuSettings.setMotionBlurIntensity(value)
                                    motionBlurIntensity = value
                                },
                                onMotionBlurStrengthChange = { value ->
                                    ShizukuSettings.setMotionBlurStrength(value)
                                    motionBlurStrength = value
                                },
                                startupAnimation = startupAnimation,
                                onOpenStartupPicker = { showStartupPicker = true },
                                startupChime = startupChime,
                                onStartupChimeChange = { enabled ->
                                    startupChime = enabled
                                    ShizukuSettings.setStartupAnimationChimeEnabled(enabled)
                                },
                                onCustomizeNavClick = onCustomizeNavClick
                            )
                        }
                        SettingsSection.SECURITY -> {
                            item {
                                SecuritySettingsContent()
                            }
                        }
                        SettingsSection.DEVICE_OWNER -> {
                            item {
                                DeviceOwnerContent(
                                    onOpenTransfer = { nav = SettingsNav.DeviceOwnerTransfer },
                                    onOpenDelegation = { nav = SettingsNav.DeviceOwnerDelegation }
                                )
                            }
                        }
                        SettingsSection.MODULES -> modulesSectionContent(
                            moduleAccessMode = moduleAccessMode,
                            moduleBackground = moduleBackground,
                            recommandWebUi = recommandWebUi,
                            recommandAction = recommandAction,
                            onAccessModeClick = { showModuleModeDialog = true },
                            onCustomPermissionsClick = { showCustomPermissionsDialog = true },
                            onBackgroundChange = { enabled ->
                                ModuleSettings.setAllowBackgroundActions(enabled)
                                moduleBackground = enabled
                            },
                            onRecommandWebUiChange = { enabled ->
                                ModuleSettings.setRecommandForWebUi(enabled)
                                recommandWebUi = enabled
                            },
                            onRecommandActionChange = { enabled ->
                                ModuleSettings.setRecommandForAction(enabled)
                                recommandAction = enabled
                            }
                        )
                        SettingsSection.UPDATES -> updatesSectionContent(
                            onUpdateSettingsClick = { nav = SettingsNav.UpdateSettings }
                        )
                        SettingsSection.AI -> aiSectionContent(
                            aiProvidersVersion = aiProvidersVersion,
                            computAiBaseUrl = computAiBaseUrl,
                            computRecommand = computRecommand,
                            onOpenAiManager = { showAiManager = true },
                            onOpenOmniAiProviders = { showOmniAiProviders = true },
                            onOpenOmniAiChat = {
                                omniAiInitialPrompt = ""
                                showOmniAiChat = true
                            },
                            onOpenDiagnosticHistory = { showDiagnosticHistory = true },
                            onComputRecommandChange = { enabled ->
                                ModuleSettings.setComputRecommandEnabled(enabled)
                                computRecommand = enabled
                            },
                            agentSafetyMode = agentSafetyMode,
                            agentMaxSteps = agentMaxSteps,
                            agentAskShell = agentAskShell,
                            agentAskModule = agentAskModule,
                            onAgentModeClick = { showAgentModeDialog = true },
                            onAgentStepsClick = { showAgentStepsDialog = true },
                            onAgentAskShellChange = { enabled ->
                                ModuleSettings.setAgentAskShell(enabled)
                                agentAskShell = enabled
                            },
                            onAgentAskModuleChange = { enabled ->
                                ModuleSettings.setAgentAskModuleService(enabled)
                                agentAskModule = enabled
                            }
                        )
                        SettingsSection.SEARCH -> searchSectionContent(
                            searchRepository = searchRepository
                        )
                        SettingsSection.BACKUPS -> backupsSectionContent(
                            onBackup = {
                                try {
                                    backupLauncher.launch("omnishizuku_backup_${System.currentTimeMillis()}.zip")
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(context, "No file picker available on this device.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onRestore = {
                                try {
                                    restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(context, "No file picker available on this device.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        SettingsSection.AUTOMATION -> automationSectionContent(
                            context = context,
                            connectorEnabled = connectorEnabled,
                            authToken = authToken,
                            onConnectorToggle = { enabled ->
                                if (enabled) {
                                    showUnsafeDialog = true
                                } else {
                                    connectorEnabled = false
                                    ModuleSettings.setConnectorEnabled(false)
                                }
                            },
                            onRegenerateTokenClick = { showRegenerateTokenDialog = true },
                            onCopy = { text ->
                                ClipboardUtils.put(context, text)
                                Toast.makeText(context, R.string.automation_copied_to_clipboard, Toast.LENGTH_SHORT).show()
                            }
                        )
                        SettingsSection.EXTRAS -> extrasSectionContent(
                            context = context,
                            notifyRecovery = notifyRecovery,
                            autoRefresh = autoRefresh,
                            verboseLogging = verboseLogging,
                            aiExplain = aiExplain,
                            expHaptics = expHaptics,
                            expUptime = expUptime,
                            expKeepScreen = expKeepScreen,
                            shakeToReportBug = shakeToReportBug,
                            onNotifyRecoveryChange = { value ->
                                notifyRecovery = value
                                ModuleSettings.setNotifyOnRecovery(value)
                            },
                            onAutoRefreshChange = { value ->
                                autoRefresh = value
                                ModuleSettings.setAutoRefreshOnResume(value)
                            },
                            onVerboseLoggingChange = { value ->
                                verboseLogging = value
                                ModuleSettings.setVerboseLogging(value)
                            },
                            onAiExplainChange = { value ->
                                aiExplain = value
                                ModuleSettings.setComputAiExplainEnabled(value)
                            },
                            onExpHapticsChange = { value ->
                                expHaptics = value
                                ModuleSettings.setServiceStateHapticsEnabled(value)
                            },
                            onExpUptimeChange = { value ->
                                expUptime = value
                                ModuleSettings.setServiceUptimeShown(value)
                            },
                            onExpKeepScreenChange = { value ->
                                expKeepScreen = value
                                ModuleSettings.setKeepScreenOnWhileStarting(value)
                            },
                            onShakeToReportBugChange = { value ->
                                shakeToReportBug = value
                                ShizukuSettings.setShakeToReportBug(value)
                            },
                            onOpenAccessibility = {
                                context.startActivity(Intent(context, AccessibilityManagerActivity::class.java))
                            },
                            onRestartService = {
                                WatchdogManager.attemptRestart(context, force = true)
                                Toast.makeText(context, "Restart requested", Toast.LENGTH_SHORT).show()
                            },
                            onClearUpdateBanner = {
                                ModuleSettings.clearPendingUpdate()
                                Toast.makeText(context, "Update banner dismissed", Toast.LENGTH_SHORT).show()
                            },
                            onRevokeTrusted = { showRevokeDialog = true }
                        )
                        SettingsSection.ABOUT -> aboutSectionContent(
                            onOpenAbout = {
                                context.startActivity(Intent(context, AboutActivity::class.java))
                            },
                            onOpenContributorsCredits = {
                                nav = SettingsNav.ContributorsCredits
                            },
                            onOpenRecommendations = {
                                nav = SettingsNav.Recommendations
                            }
                        )
                    }
                }
            }
            SettingsNav.Hub -> {
                ShizukuLazyScaffold(
                    title = stringResource(R.string.settings_title),
                    onNavigateUp = null,
                    bottomInset = 112.dp,
                    listState = listState
                ) {
                    fun openSection(section: SettingsSection) {
                        val fragActivity = context as? androidx.fragment.app.FragmentActivity
                        if (fragActivity != null && section == SettingsSection.DEVICE_OWNER) {
                            moe.shizuku.manager.security.AuthManager.executeWithAuth(
                                activity = fragActivity,
                                action = moe.shizuku.manager.security.SecuritySettings.ProtectedAction.DEVICE_OWNER,
                                title = context.getString(R.string.security_auth_prompt_title),
                                subtitle = context.getString(R.string.security_auth_prompt_device_owner)
                            ) {
                                nav = SettingsNav.Section(section)
                            }
                        } else if (fragActivity != null && section == SettingsSection.SECURITY && moe.shizuku.manager.security.SecuritySettings.isAuthEnabled) {
                            moe.shizuku.manager.security.AuthManager.executeWithAuth(
                                activity = fragActivity,
                                action = moe.shizuku.manager.security.SecuritySettings.ProtectedAction.APP_OPEN,
                                title = context.getString(R.string.security_auth_prompt_title),
                                subtitle = context.getString(R.string.settings_security_title)
                            ) {
                                nav = SettingsNav.Section(section)
                            }
                        } else {
                            nav = SettingsNav.Section(section)
                        }
                    }

                    item(key = "settings_group_general") {
                        SettingsGroup(title = "GENERAL") {
                            SettingsHubRow(SettingsSection.APPLICATION.iconRes, "Application", "Boot start, watchdog & connection") {
                                openSection(SettingsSection.APPLICATION)
                            }
                            GroupDivider()
                            SettingsHubRow(SettingsSection.APPEARANCE.iconRes, "Appearance", "Language, themes & colors") {
                                openSection(SettingsSection.APPEARANCE)
                            }
                            GroupDivider()
                            SettingsHubRow(SettingsSection.SECURITY.iconRes, "Security", "Biometric authentication & protection") {
                                openSection(SettingsSection.SECURITY)
                            }
                            GroupDivider()
                            SettingsHubRow(SettingsSection.UPDATES.iconRes, "Update", "App updates & module catalog") {
                                openSection(SettingsSection.UPDATES)
                            }
                        }
                    }

                    item(key = "settings_group_device_system") {
                        SettingsGroup(title = "DEVICE & SYSTEM") {
                            SettingsHubRow(SettingsSection.DEVICE_OWNER.iconRes, "Device Owner", "Ownership, delegation & privileges") {
                                openSection(SettingsSection.DEVICE_OWNER)
                            }
                            GroupDivider()
                            SettingsHubRow(SettingsSection.MODULES.iconRes, "Modules", "Access mode & background actions") {
                                openSection(SettingsSection.MODULES)
                            }
                            GroupDivider()
                            SettingsHubRow(R.drawable.ic_security_24dp, "Hiding & App Visibility", "Apps, packages & debugging signals") {
                                if (onOpenDetail != null) {
                                    onOpenDetail(moe.shizuku.manager.ui.Detail.HIDING)
                                } else {
                                    nav = SettingsNav.Hiding
                                }
                            }
                        }
                    }

                    item(key = "settings_group_intelligence_search") {
                        SettingsGroup(title = "INTELLIGENCE & SEARCH") {
                            SettingsHubRow(SettingsSection.AI.iconRes, "Compute Console", "AI providers & recommendations") {
                                openSection(SettingsSection.AI)
                            }
                            GroupDivider()
                            SettingsHubRow(SettingsSection.SEARCH.iconRes, "Universal Search", "AI-powered search engines") {
                                openSection(SettingsSection.SEARCH)
                            }
                        }
                    }

                    item(key = "settings_group_tools_automation") {
                        SettingsGroup(title = "TOOLS & AUTOMATION") {
                            SettingsHubRow(SettingsSection.BACKUPS.iconRes, "Backups", "Backup & restore settings") {
                                openSection(SettingsSection.BACKUPS)
                            }
                            GroupDivider()
                            SettingsHubRow(SettingsSection.AUTOMATION.iconRes, "Automation", "Tasker, MacroDroid & broadcast intents") {
                                openSection(SettingsSection.AUTOMATION)
                            }
                            GroupDivider()
                            SettingsHubRow(SettingsSection.EXTRAS.iconRes, "Extras", "Accessibility, diagnostics & experiments") {
                                openSection(SettingsSection.EXTRAS)
                            }
                        }
                    }

                    item(key = "settings_group_advanced_about") {
                        SettingsGroup(title = "ADVANCED & ABOUT") {
                            SettingsHubRow(R.drawable.ic_settings_outline_24dp, "Plus Suite & Experimental", "Advanced tweaks & compatibility") {
                                if (onOpenDetail != null) {
                                    onOpenDetail(moe.shizuku.manager.ui.Detail.OMNI_PLUS_SUITE)
                                } else {
                                    nav = SettingsNav.PlusSuite
                                }
                            }
                            GroupDivider()
                            SettingsHubRow(SettingsSection.ABOUT.iconRes, "About OmniShizuku", "Version, licenses & links") {
                                openSection(SettingsSection.ABOUT)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLanguageDialog) {
        ChoiceDialog(
            title = stringResource(R.string.settings_language),
            choices = localeOptions.map {
                ChoiceOption(
                    title = it.title,
                    summary = it.summary,
                    icon = R.drawable.ic_outline_translate_24
                )
            },
            selectedIndex = localeOptions.indexOfFirst { it.tag == languageTag },
            onDismiss = { showLanguageDialog = false },
            onSelect = { index ->
                val tag = localeOptions[index].tag
                moe.shizuku.manager.utils.AppLocale.select(context, tag)
                languageTag = tag
                showLanguageDialog = false
                activity?.recreate()
            }
        )
    }

    if (showStartupPicker) {
        AlertDialog(
            onDismissRequest = { showStartupPicker = false },
            title = { Text(stringResource(R.string.settings_startup_animation)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StartupAnimationPreset.entries.forEach { preset ->
                        val selected = preset.id == startupAnimation
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    startupAnimation = preset.id
                                    ShizukuSettings.setStartupAnimation(preset.id)
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OmniRadioButton(
                                selected = selected,
                                onClick = {
                                    startupAnimation = preset.id
                                    ShizukuSettings.setStartupAnimation(preset.id)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${preset.title} • ${preset.badge}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = preset.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                OmniTextButton(onClick = { showStartupPicker = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                if (startupAnimation != StartupAnimationPreset.OFF.id) {
                    OmniTextButton(
                        onClick = {
                            showStartupPicker = false
                            previewPreset = startupAnimation
                        }
                    ) {
                        Text("Preview")
                    }
                }
            }
        )
    }

    previewPreset?.let { presetId ->
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { previewPreset = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            AppOpeningSplashScreen(
                animationType = presetId,
                playChime = startupChime,
                onAnimationEnd = { previewPreset = null }
            )
        }
    }

    if (showNightDialog) {
        ChoiceDialog(
            title = stringResource(rikka.core.R.string.dark_theme),
            choices = nightValues.mapIndexed { index, _ ->
                ChoiceOption(
                    title = nightLabels[index],
                    icon = when (nightValues[index]) {
                        AppCompatDelegate.MODE_NIGHT_NO -> R.drawable.ic_outline_light_mode_24
                        AppCompatDelegate.MODE_NIGHT_YES -> R.drawable.ic_outline_dark_mode_24
                        else -> R.drawable.ic_settings_outline_24dp
                    }
                )
            },
            selectedIndex = when (nightMode) {
                AppCompatDelegate.MODE_NIGHT_NO -> 0
                AppCompatDelegate.MODE_NIGHT_YES -> 1
                else -> 2
            },
            onDismiss = { showNightDialog = false },
            onSelect = { index ->
                val value = nightValues[index]
                prefs.edit().putInt(NIGHT_MODE, value).apply()
                nightMode = value
                AppCompatDelegate.setDefaultNightMode(value)
                showNightDialog = false
                activity?.recreate()
            }
        )
    }

    pendingTcpModeChange?.let { enabled ->
        AlertDialog(
            onDismissRequest = { pendingTcpModeChange = null },
            title = { Text(stringResource(R.string.settings_restart_dialog_title)) },
            text = {
                Text(
                    htmlToPlainText(
                        context.getString(R.string.settings_restart_dialog_message) +
                            if (enabled) context.getString(R.string.settings_restart_dialog_message_wifi_required) else ""
                    )
                )
            },
            confirmButton = {
                OmniTextButton(
                    onClick = {
                        pendingTcpModeChange = null
                        applyTcpMode(enabled, restart = true)
                    }
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                OmniTextButton(onClick = { pendingTcpModeChange = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = OmniTokens.shapeLarge
        )
    }

    if (showDhizukuDialog) {
        AlertDialog(
            onDismissRequest = { showDhizukuDialog = false },
            title = { Text(stringResource(R.string.dhizuku_warning_title)) },
            text = { Text(stringResource(R.string.dhizuku_warning_message)) },
            confirmButton = {
                OmniTextButton(
                    onClick = {
                        ModuleSettings.setDhizukuEnabled(true)
                        dhizukuEnabled = true
                        showDhizukuDialog = false
                    }
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                OmniTextButton(onClick = { showDhizukuDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = OmniTokens.shapeLarge
        )
    }

    if (showStealthDialog) {
        AlertDialog(
            onDismissRequest = { showStealthDialog = false },
            title = { Text(stringResource(R.string.settings_stealth_dialog_title)) },
            text = {
                Column {
                    Text(
                        context.getString(
                            R.string.settings_stealth_dialog_message,
                            stealthPackage,
                            BuildConfig.VERSION_NAME
                        )
                    )
                    TextField(
                        value = stealthAppName,
                        onValueChange = { stealthAppName = it },
                        label = { Text(stringResource(R.string.settings_stealth_appname_label)) },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    TextField(
                        value = stealthFileName,
                        onValueChange = { stealthFileName = it },
                        label = { Text(stringResource(R.string.settings_stealth_filename_label)) },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                OmniTextButton(
                    onClick = {
                        showStealthDialog = false
                        handleStealthSave(stealthFileName, stealthAppName, stealthPackage)
                    }
                ) {
                    Text(stringResource(R.string.settings_stealth_action_save))
                }
            },
            dismissButton = {
                OmniTextButton(onClick = { showStealthDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = OmniTokens.shapeLarge
        )
    }

    if (showRegenerateTokenDialog) {
        AlertDialog(
            onDismissRequest = { showRegenerateTokenDialog = false },
            title = { Text(stringResource(R.string.home_automation_regenerate_token)) },
            text = { Text(stringResource(R.string.home_automation_regenerate_token_confirm)) },
            confirmButton = {
                OmniTextButton(
                    onClick = {
                        val newToken = ShizukuSettings.generateAuthToken()
                        authToken = newToken
                        showRegenerateTokenDialog = false
                    }
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                OmniTextButton(onClick = { showRegenerateTokenDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = OmniTokens.shapeLarge
        )
    }

    if (showModuleModeDialog) {
        val moduleModes = listOf(
            ModuleSettings.AccessMode.SAFE,
            ModuleSettings.AccessMode.CUSTOM,
            ModuleSettings.AccessMode.FULL
        )
        ChoiceDialog(
            title = stringResource(R.string.modules_access_mode),
            choices = moduleModes.map {
                ChoiceOption(
                    title = stringResource(it.labelRes),
                    summary = stringResource(it.summaryRes),
                    icon = R.drawable.ic_adb_24dp
                )
            },
            selectedIndex = moduleModes.indexOf(moduleAccessMode),
            onDismiss = { showModuleModeDialog = false },
            onSelect = { index ->
                val mode = moduleModes[index]
                ModuleSettings.setAccessMode(mode)
                moduleAccessMode = mode
                showModuleModeDialog = false
            }
        )
    }

    if (showCustomPermissionsDialog) {
        CustomPermissionsDialog(
            value = customPermissions,
            onDismiss = { showCustomPermissionsDialog = false },
            onSave = { value ->
                ModuleSettings.setCustomPermissions(value)
                customPermissions = value
                showCustomPermissionsDialog = false
            }
        )
    }

    if (showAgentModeDialog) {
        val agentModes = listOf(
            AgentSafetyMode.SECURE,
            AgentSafetyMode.TURBO,
            AgentSafetyMode.CUSTOM
        )
        ChoiceDialog(
            title = stringResource(R.string.comput_agent_safety_title),
            choices = agentModes.map { mode ->
                ChoiceOption(
                    title = stringResource(
                        when (mode) {
                            AgentSafetyMode.SECURE -> R.string.comput_agent_mode_secure
                            AgentSafetyMode.TURBO -> R.string.comput_agent_mode_turbo
                            AgentSafetyMode.CUSTOM -> R.string.comput_agent_mode_custom
                        }
                    ),
                    summary = stringResource(
                        when (mode) {
                            AgentSafetyMode.SECURE -> R.string.comput_agent_mode_secure_summary
                            AgentSafetyMode.TURBO -> R.string.comput_agent_mode_turbo_summary
                            AgentSafetyMode.CUSTOM -> R.string.comput_agent_mode_custom_summary
                        }
                    ),
                    icon = R.drawable.ic_code_24dp
                )
            },
            selectedIndex = agentModes.indexOf(agentSafetyMode),
            onDismiss = { showAgentModeDialog = false },
            onSelect = { index ->
                val mode = agentModes[index]
                ModuleSettings.setAgentSafetyMode(mode)
                agentSafetyMode = mode
                showAgentModeDialog = false
            }
        )
    }

    if (showAgentStepsDialog) {
        val stepOptions = listOf(3, 5, 10)
        ChoiceDialog(
            title = stringResource(R.string.comput_agent_max_steps),
            choices = stepOptions.map { steps ->
                ChoiceOption(
                    title = stringResource(R.string.comput_agent_max_steps_value, steps),
                    icon = R.drawable.ic_outline_play_arrow_24
                )
            },
            selectedIndex = stepOptions.indexOf(agentMaxSteps).takeIf { it >= 0 } ?: 1,
            onDismiss = { showAgentStepsDialog = false },
            onSelect = { index ->
                val steps = stepOptions[index]
                ModuleSettings.setAgentMaxSteps(steps)
                agentMaxSteps = steps
                showAgentStepsDialog = false
            }
        )
    }

    // AI Provider manager - early-returned at the top of this composable.

    if (showMissingPermissionDialog) {
        val serviceRunning = Shizuku.pingBinder()
        val grantCommand = "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
        AlertDialog(
            onDismissRequest = { showMissingPermissionDialog = false },
            title = { Text(stringResource(R.string.settings_start_on_boot_adb_missing_permission_title)) },
            text = {
                Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                    if (!serviceRunning) {
                        Text(stringResource(R.string.settings_start_on_boot_adb_not_running))
                    } else {
                        Text(stringResource(R.string.settings_start_on_boot_adb_grant_failed))
                        Spacer(Modifier.height(12.dp))
                        MonospaceLog(text = grantCommand)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.settings_start_on_boot_adb_missing_permission_instruction),
                            style = OmniTokens.bodySmall(),
                            color = OmniTokens.semanticInfo()
                        )
                        if (!tcpMode) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.settings_start_on_boot_adb_warning_no_tcp),
                                style = OmniTokens.bodySmall(),
                                color = OmniTokens.semanticInfo()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (serviceRunning) {
                    OmniTextButton(
                        onClick = {
                            ClipboardUtils.put(context, grantCommand)
                            showMissingPermissionDialog = false
                        }
                    ) {
                        Text(stringResource(R.string.settings_start_on_boot_adb_missing_permission_copy))
                    }
                } else {
                    OmniTextButton(
                        onClick = { showMissingPermissionDialog = false }
                    ) {
                        Text(stringResource(android.R.string.ok))
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }

    if (showUnsafeDialog) {
        AlertDialog(
            onDismissRequest = { showUnsafeDialog = false },
            title = { Text(stringResource(R.string.unsafe_warning_title)) },
            text = { Text(stringResource(R.string.unsafe_warning_message)) },
            confirmButton = {
                OmniTextButton(
                    onClick = {
                        showUnsafeDialog = false
                        connectorEnabled = true
                        ModuleSettings.setConnectorEnabled(true)
                    }
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                OmniTextButton(onClick = { showUnsafeDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = OmniTokens.shapeLarge
        )
    }

    if (showRevokeDialog) {
        AlertDialog(
            onDismissRequest = { showRevokeDialog = false },
            title = { Text(stringResource(R.string.lab_revoke_trusted_warning_title)) },
            text = { Text(stringResource(R.string.lab_revoke_trusted_warning_message)) },
            confirmButton = {
                OmniTextButton(
                    onClick = {
                        showRevokeDialog = false
                        ModuleSettings.clearTrustedModules()
                        Toast.makeText(context, "Trusted modules revoked", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                OmniTextButton(onClick = { showRevokeDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = OmniTokens.shapeLarge
        )
    }
}

private fun LazyListScope.applicationSectionContent(
    rooted: Boolean,
    startOnBoot: Boolean,
    adbStartOnBoot: Boolean,
    tcpMode: Boolean,
    watchdog: Boolean,
    dhizukuEnabled: Boolean,
    notifyDeath: Boolean,
    wifiReassert: Boolean,
    autoDisableUsbDebugging: Boolean,
    showStealthRow: Boolean,
    stealthSummary: String,
    onOpenCompatStubs: () -> Unit,
    onOpenStealthDialog: () -> Unit,
    onStartOnBootChange: (Boolean) -> Unit,
    onAdbStartOnBootChange: (Boolean) -> Unit,
    onWatchdogChange: (Boolean) -> Unit,
    onDhizukuToggle: (Boolean) -> Unit,
    onNotifyDeathChange: (Boolean) -> Unit,
    onWifiReassertChange: (Boolean) -> Unit,
    onAutoDisableUsbDebuggingChange: (Boolean) -> Unit,
    onTcpModeChange: (Boolean) -> Unit
) {
    item {
        SettingsGroup(title = stringResource(R.string.settings_application)) {
            SectionHeader(stringResource(R.string.settings_startup))
            if (rooted) {
                SwitchSettingsRow(
                    icon = R.drawable.ic_server_restart,
                    title = stringResource(R.string.settings_start_on_boot),
                    summary = stringResource(R.string.settings_start_on_boot_summary),
                    checked = startOnBoot,
                    onCheckedChange = onStartOnBootChange
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                SwitchSettingsRow(
                    icon = R.drawable.ic_wadb_24,
                    title = stringResource(R.string.settings_start_on_boot_adb),
                    summary = stringResource(
                        if (tcpMode) R.string.settings_start_on_boot_adb_summary
                        else R.string.settings_start_on_boot_adb_summary_no_tcp
                    ),
                    checked = adbStartOnBoot,
                    onCheckedChange = onAdbStartOnBootChange
                )
            }
            GroupDivider()
            SectionHeader(stringResource(R.string.settings_service_group))
            SwitchSettingsRow(
                icon = R.drawable.ic_server_restart,
                title = stringResource(R.string.error_protect_title),
                summary = stringResource(R.string.error_protect_summary),
                checked = watchdog,
                onCheckedChange = onWatchdogChange
            )
            if (!DeviceOwnerManager.isOwner(LocalContext.current)) {
                GroupDivider()
                SwitchSettingsRow(
                    icon = R.drawable.ic_outline_info_24,
                    title = stringResource(R.string.dhizuku_mode_title),
                    summary = stringResource(R.string.dhizuku_mode_summary),
                    checked = dhizukuEnabled,
                    onCheckedChange = onDhizukuToggle
                )
            }
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_outline_notifications_active_24,
                title = stringResource(R.string.lab_notify_death_title),
                summary = stringResource(R.string.lab_notify_death_summary),
                checked = notifyDeath,
                onCheckedChange = onNotifyDeathChange
            )
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_adb_24dp,
                title = stringResource(R.string.settings_wifi_reassert_title),
                summary = stringResource(R.string.settings_wifi_reassert_summary),
                checked = wifiReassert,
                onCheckedChange = onWifiReassertChange
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_system_icon,
                title = stringResource(R.string.settings_compat_stubs_title),
                summary = stringResource(R.string.settings_compat_stubs_summary),
                onClick = onOpenCompatStubs
            )
            if (showStealthRow) {
                SettingsRow(
                    icon = R.drawable.ic_system_icon,
                    title = stringResource(R.string.settings_stealth_version),
                    summary = stealthSummary,
                    onClick = onOpenStealthDialog
                )
            }
            SwitchSettingsRow(
                icon = R.drawable.ic_adb_24dp,
                title = stringResource(R.string.settings_auto_disable_usb_debugging),
                summary = stringResource(R.string.settings_auto_disable_usb_debugging_summary),
                checked = autoDisableUsbDebugging,
                onCheckedChange = onAutoDisableUsbDebuggingChange
            )
            SwitchSettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = stringResource(R.string.settings_tcp_mode),
                summary = stringResource(R.string.settings_tcp_mode_summary),
                checked = tcpMode,
                onCheckedChange = onTcpModeChange
            )
        }
    }
}

private fun LazyListScope.appearanceSectionContent(
    languageSummary: String,
    nightSummary: String,
    nightMode: Int,
    blackNightTheme: Boolean,
    useSystemColor: Boolean,
    festiveFireworks: Boolean,
    onFestiveFireworksChange: (Boolean) -> Unit,
    classicNav: Boolean,
    onLanguageClick: () -> Unit,
    onNightClick: () -> Unit,
    onBlackNightChange: (Boolean) -> Unit,
    onUseSystemColorChange: (Boolean) -> Unit,
    onClassicNavChange: (Boolean) -> Unit,
    swipeBetweenTabs: Boolean,
    motionBlur: Boolean,
    motionBlurIntensity: Int,
    motionBlurStrength: Int,
    onSwipeBetweenTabsChange: (Boolean) -> Unit,
    onMotionBlurChange: (Boolean) -> Unit,
    onMotionBlurIntensityChange: (Int) -> Unit,
    onMotionBlurStrengthChange: (Int) -> Unit,
    startupAnimation: Int,
    onOpenStartupPicker: () -> Unit,
    startupChime: Boolean,
    onStartupChimeChange: (Boolean) -> Unit,
    onCustomizeNavClick: (() -> Unit)? = null
) {
    item {
        SettingsGroup(title = stringResource(R.string.settings_language)) {
            SettingsRow(
                icon = R.drawable.ic_outline_translate_24,
                title = stringResource(R.string.settings_language),
                summary = languageSummary,
                onClick = onLanguageClick
            )
        }
    }
    item {
        SettingsGroup(title = stringResource(R.string.settings_appearance)) {
            SettingsRow(
                icon = R.drawable.ic_outline_dark_mode_24,
                title = stringResource(rikka.core.R.string.dark_theme),
                summary = nightSummary,
                onClick = onNightClick
            )
            if (nightMode != AppCompatDelegate.MODE_NIGHT_NO) {
                GroupDivider()
                SwitchSettingsRow(
                    icon = R.drawable.ic_outline_dark_mode_24,
                    title = stringResource(R.string.settings_black_night_theme),
                    summary = stringResource(R.string.settings_black_night_theme_summary),
                    checked = blackNightTheme,
                    onCheckedChange = onBlackNightChange
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                GroupDivider()
                SwitchSettingsRow(
                    icon = R.drawable.ic_settings_outline_24dp,
                    title = stringResource(R.string.settings_use_system_color),
                    checked = useSystemColor,
                    onCheckedChange = onUseSystemColorChange
                )
            }
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_outline_auto_awesome_24,
                title = stringResource(R.string.settings_festive_fireworks),
                summary = stringResource(R.string.settings_festive_fireworks_summary),
                checked = festiveFireworks,
                onCheckedChange = onFestiveFireworksChange
            )
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_system_icon,
                title = stringResource(R.string.settings_classic_nav),
                summary = stringResource(R.string.settings_classic_nav_summary),
                checked = classicNav,
                onCheckedChange = onClassicNavChange
            )

            if (onCustomizeNavClick != null) {
                GroupDivider()
                SettingsRow(
                    icon = R.drawable.ic_system_icon,
                    title = "Customize Navigation Bar",
                    summary = "Reorder tabs or pin Labs tools to bottom navigation",
                    onClick = onCustomizeNavClick
                )
            }
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_outline_play_arrow_24,
                title = stringResource(R.string.settings_swipe_between_tabs),
                summary = stringResource(R.string.settings_swipe_between_tabs_summary),
                checked = swipeBetweenTabs,
                onCheckedChange = onSwipeBetweenTabsChange
            )
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_code_24dp,
                title = stringResource(R.string.settings_motion_blur),
                summary = stringResource(R.string.settings_motion_blur_summary),
                checked = motionBlur,
                onCheckedChange = onMotionBlurChange
            )
            if (motionBlur) {
                GroupDivider()
                MotionBlurSliderRow(
                    icon = R.drawable.ic_code_24dp,
                    title = stringResource(R.string.settings_motion_blur_intensity),
                    summary = stringResource(R.string.settings_motion_blur_intensity_summary, motionBlurIntensity),
                    value = motionBlurIntensity,
                    onValueChange = onMotionBlurIntensityChange
                )
                GroupDivider()
                MotionBlurSliderRow(
                    icon = R.drawable.ic_code_24dp,
                    title = stringResource(R.string.settings_motion_blur_strength),
                    summary = stringResource(R.string.settings_motion_blur_strength_summary, motionBlurStrength),
                    value = motionBlurStrength,
                    onValueChange = onMotionBlurStrengthChange
                )
            }
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_outline_play_arrow_24,
                title = stringResource(R.string.settings_startup_animation),
                summary = stringResource(R.string.settings_startup_animation_summary),
                onClick = onOpenStartupPicker
            ) {
                Text(
                    text = StartupAnimationPreset.fromId(startupAnimation).title,
                    style = OmniTokens.labelLarge(),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (startupAnimation != StartupAnimationPreset.OFF.id) {
                GroupDivider()
                SwitchSettingsRow(
                    icon = R.drawable.ic_outline_play_arrow_24,
                    title = stringResource(R.string.settings_startup_animation_chime),
                    summary = stringResource(R.string.settings_startup_animation_chime_summary),
                    checked = startupChime,
                    onCheckedChange = onStartupChimeChange
                )
            }
        }
    }
}

@Composable
private fun MotionBlurSliderRow(
    icon: Int,
    title: String,
    summary: String,
    value: Int,
    onValueChange: (Int) -> Unit
) {
    var sliderValue by remember(value) { mutableStateOf(value.toFloat()) }
    SettingsRow(
        icon = icon,
        title = title,
        summary = summary,
        trailing = {
            Text(
                text = "$value%",
                style = OmniTokens.labelLarge(),
                color = MaterialTheme.colorScheme.primary
            )
        }
    )
    OmniSlider(
        value = sliderValue,
        onValueChange = { sliderValue = it },
        onValueChangeFinished = { onValueChange(sliderValue.toInt()) },
        valueRange = 0f..100f,
        steps = 19,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 12.dp)
    )
}

private fun LazyListScope.modulesSectionContent(
    moduleAccessMode: ModuleSettings.AccessMode,
    moduleBackground: Boolean,
    recommandWebUi: Boolean,
    recommandAction: Boolean,
    onAccessModeClick: () -> Unit,
    onCustomPermissionsClick: () -> Unit,
    onBackgroundChange: (Boolean) -> Unit,
    onRecommandWebUiChange: (Boolean) -> Unit,
    onRecommandActionChange: (Boolean) -> Unit
) {
    item {
        SettingsGroup(title = stringResource(R.string.modules_settings_title)) {
            SettingsRow(
                icon = R.drawable.ic_settings_outline_24dp,
                title = stringResource(R.string.modules_access_mode),
                summary = stringResource(moduleAccessMode.labelRes),
                onClick = onAccessModeClick
            )
            if (moduleAccessMode == ModuleSettings.AccessMode.CUSTOM) {
                GroupDivider()
                SettingsRow(
                    icon = R.drawable.ic_add_24,
                    title = stringResource(R.string.modules_custom_permissions),
                    summary = stringResource(R.string.modules_custom_permissions_summary),
                    onClick = onCustomPermissionsClick
                )
            }
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_outline_play_arrow_24,
                title = stringResource(R.string.modules_background_actions),
                summary = stringResource(R.string.modules_background_actions_summary),
                checked = moduleBackground,
                onCheckedChange = onBackgroundChange
            )
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_warning_24,
                title = stringResource(R.string.modules_recommand_webui),
                summary = stringResource(R.string.modules_recommand_webui_summary),
                checked = recommandWebUi,
                onCheckedChange = onRecommandWebUiChange
            )
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_warning_24,
                title = stringResource(R.string.modules_recommand_action),
                summary = stringResource(R.string.modules_recommand_action_summary),
                checked = recommandAction,
                onCheckedChange = onRecommandActionChange
            )
        }
    }
}

private fun LazyListScope.updatesSectionContent(
    onUpdateSettingsClick: () -> Unit
) {
    item {
        SettingsGroup(title = stringResource(R.string.settings_update_group_title)) {
            SettingsRow(
                icon = R.drawable.ic_settings_outline_24dp,
                title = stringResource(R.string.update_settings_title),
                summary = stringResource(R.string.update_settings_catalog_enabled_summary),
                onClick = onUpdateSettingsClick
            )
        }
    }
    item {
        AppUpdateSettingsGroup()
    }
}

private fun LazyListScope.aiSectionContent(
    aiProvidersVersion: Int,
    computAiBaseUrl: String?,
    computRecommand: Boolean,
    onOpenAiManager: () -> Unit,
    onOpenOmniAiProviders: () -> Unit,
    onOpenOmniAiChat: () -> Unit,
    onOpenDiagnosticHistory: () -> Unit,
    onComputRecommandChange: (Boolean) -> Unit,
    agentSafetyMode: AgentSafetyMode,
    agentMaxSteps: Int,
    agentAskShell: Boolean,
    agentAskModule: Boolean,
    onAgentModeClick: () -> Unit,
    onAgentStepsClick: () -> Unit,
    onAgentAskShellChange: (Boolean) -> Unit,
    onAgentAskModuleChange: (Boolean) -> Unit
) {
    item {
        SettingsGroup(title = "Omni AI") {
            SettingsRow(
                icon = R.drawable.ic_code_24dp,
                title = "AI Providers",
                summary = aiProvidersVersion.let {
                    AIProviderManager.getDefaultConfig()?.let { cfg ->
                        "${cfg.displayName} • ${cfg.selectedModel.ifBlank { "default model" }}"
                    } ?: "Configure OpenAI, Gemini, Claude, Groq, Ollama & custom endpoints"
                },
                onClick = onOpenOmniAiProviders
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_code_24dp,
                title = "Omni AI Chat",
                summary = "Ask about Shizuku, ADB failures, modules, or diagnostic logs",
                onClick = onOpenOmniAiChat
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_warning_24,
                title = "Diagnostic History",
                summary = "View captured errors, offline explanations, and AI analyses",
                onClick = onOpenDiagnosticHistory
            )
        }
    }
    item {
        SettingsGroup(title = stringResource(R.string.comput_settings)) {
            SettingsRow(
                icon = R.drawable.ic_code_24dp,
                title = stringResource(R.string.comput_ai_provider_title),
                summary = aiProvidersVersion.let {
                    AiProviderRepository.getActive()?.let { active ->
                        computProviderSummary(
                            active.name,
                            active.model.ifBlank { AiExplainUtil.resolveModel(active.baseUrl) },
                        )
                    } ?: computAiBaseUrl
                },
                onClick = onOpenAiManager
            )
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_warning_24,
                title = stringResource(R.string.comput_recommand_title),
                summary = stringResource(R.string.comput_recommand_summary),
                checked = computRecommand,
                onCheckedChange = onComputRecommandChange
            )
        }
    }
    item {
        SettingsGroup(title = stringResource(R.string.comput_agent_title)) {
            SettingsRow(
                icon = R.drawable.ic_code_24dp,
                title = stringResource(R.string.comput_agent_safety_title),
                summary = stringResource(
                    when (agentSafetyMode) {
                        AgentSafetyMode.SECURE -> R.string.comput_agent_mode_secure
                        AgentSafetyMode.TURBO -> R.string.comput_agent_mode_turbo
                        AgentSafetyMode.CUSTOM -> R.string.comput_agent_mode_custom
                    }
                ),
                onClick = onAgentModeClick
            )
            if (agentSafetyMode == AgentSafetyMode.CUSTOM) {
                GroupDivider()
                SettingsRow(
                    icon = R.drawable.ic_outline_play_arrow_24,
                    title = stringResource(R.string.comput_agent_max_steps),
                    summary = stringResource(R.string.comput_agent_max_steps_value, agentMaxSteps),
                    onClick = onAgentStepsClick
                )
                GroupDivider()
                SwitchSettingsRow(
                    icon = R.drawable.ic_warning_24,
                    title = stringResource(R.string.comput_agent_ask_shell_title),
                    summary = stringResource(R.string.comput_agent_ask_shell_summary),
                    checked = agentAskShell,
                    onCheckedChange = onAgentAskShellChange
                )
                GroupDivider()
                SwitchSettingsRow(
                    icon = R.drawable.ic_warning_24,
                    title = stringResource(R.string.comput_agent_ask_module_title),
                    summary = stringResource(R.string.comput_agent_ask_module_summary),
                    checked = agentAskModule,
                    onCheckedChange = onAgentAskModuleChange
                )
            }
        }
    }
}

private fun LazyListScope.searchSectionContent(
    searchRepository: moe.shizuku.manager.search.model.SearchEngineRepository
) {
    item {
        val engineInfos by searchRepository.engineInfosFlow.collectAsStateWithLifecycle()
        var currentEngine by remember { mutableStateOf(searchRepository.currentEngine) }
        var showEngineDialog by remember { mutableStateOf(false) }
        var pendingDownloadType by remember { mutableStateOf<SearchEngineType?>(null) }
        var pendingDeleteType by remember { mutableStateOf<SearchEngineType?>(null) }
        val scope = rememberCoroutineScope()
        val effectiveInfos = if (engineInfos.isNotEmpty()) engineInfos else searchRepository.engineInfos

        if (showEngineDialog) {
            AlertDialog(
                onDismissRequest = { showEngineDialog = false },
                title = { Text(stringResource(R.string.search_engine_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SearchEngineType.entries.forEach { type ->
                            val info = effectiveInfos[type]
                            val canSelect = type == SearchEngineType.KEYWORD ||
                                (info?.isAvailable == true && info.downloadStatus == DownloadStatus.DOWNLOADED)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (canSelect) {
                                            scope.launch {
                                                searchRepository.setCurrentEngine(type)
                                                currentEngine = type
                                            }
                                            showEngineDialog = false
                                        } else if (info?.isAvailable == true) {
                                            showEngineDialog = false
                                            pendingDownloadType = type
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OmniRadioButton(
                                    selected = currentEngine == type,
                                    onClick = {
                                        if (canSelect) {
                                            scope.launch {
                                                searchRepository.setCurrentEngine(type)
                                                currentEngine = type
                                            }
                                            showEngineDialog = false
                                        } else if (info?.isAvailable == true) {
                                            showEngineDialog = false
                                            pendingDownloadType = type
                                        }
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(type.displayName, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = if (info?.isAvailable != true && type != SearchEngineType.KEYWORD) {
                                            "Requires Android ${type.minApiLevel}+ (this device can use Non-AI Search or Gemma Embeddings)"
                                        } else {
                                            type.description
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    OmniTextButton(onClick = { showEngineDialog = false }) {
                        Text(stringResource(android.R.string.ok))
                    }
                }
            )
        }

        pendingDownloadType?.let { targetType ->
            AlertDialog(
                onDismissRequest = { pendingDownloadType = null },
                title = { Text("Setup ${targetType.displayName}?") },
                text = {
                    Text(
                        "Prepares on-device semantic search (~${targetType.estimatedSizeMb} MB class, downloads/initializes once locally so everything you type stays private on your phone)."
                    )
                },
                confirmButton = {
                    OmniTextButton(
                        onClick = {
                            pendingDownloadType = null
                            scope.launch {
                                if (searchRepository.downloadModel(targetType) {}) {
                                    currentEngine = searchRepository.currentEngine
                                }
                            }
                        }
                    ) {
                        Text("Download / Enable")
                    }
                },
                dismissButton = {
                    OmniTextButton(onClick = { pendingDownloadType = null }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                }
            )
        }

        pendingDeleteType?.let { targetType ->
            AlertDialog(
                onDismissRequest = { pendingDeleteType = null },
                title = { Text("Remove ${targetType.displayName}?") },
                text = { Text("Removes local model data and switches back to Non-AI Search.") },
                confirmButton = {
                    OmniTextButton(
                        onClick = {
                            searchRepository.deleteModel(targetType)
                            currentEngine = searchRepository.currentEngine
                            pendingDeleteType = null
                        }
                    ) {
                        Text("Remove")
                    }
                },
                dismissButton = {
                    OmniTextButton(onClick = { pendingDeleteType = null }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                }
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsGroup(title = stringResource(R.string.search_settings_title)) {
                SettingsRow(
                    icon = R.drawable.ic_code_24dp,
                    title = stringResource(R.string.search_engine_title),
                    summary = currentEngine.displayName,
                    onClick = { showEngineDialog = true }
                )
            }
            SettingsGroup(title = stringResource(R.string.search_engines_title)) {
                effectiveInfos.entries.forEach { (type, info) ->
                    SettingsRow(
                        icon = R.drawable.ic_code_24dp,
                        title = if (currentEngine == type) "${type.displayName} (Active)" else type.displayName,
                        summary = if (!info.isAvailable && type != SearchEngineType.KEYWORD) {
                            "Unavailable on this Android version (API ${type.minApiLevel}+)"
                        } else if (type.estimatedSizeMb > 0) {
                            "${type.description} • ~${type.estimatedSizeMb}MB"
                        } else {
                            type.description
                        },
                        onClick = {
                            if (type == SearchEngineType.KEYWORD ||
                                (info.isAvailable && info.downloadStatus == DownloadStatus.DOWNLOADED)
                            ) {
                                scope.launch {
                                    searchRepository.setCurrentEngine(type)
                                    currentEngine = type
                                }
                            } else if (info.isAvailable) {
                                pendingDownloadType = type
                            }
                        }
                    )
                    if (type != SearchEngineType.KEYWORD && info.isAvailable) {
                        GroupDivider()
                        val progress = info.downloadProgress
                        when (info.downloadStatus) {
                            DownloadStatus.NOT_DOWNLOADED -> {
                                SettingsRow(
                                    icon = R.drawable.ic_system_update_24,
                                    title = "Download & Enable ${type.displayName}",
                                    summary = "Setup offline model pack (~${type.estimatedSizeMb}MB class)",
                                    onClick = { pendingDownloadType = type }
                                )
                            }
                            DownloadStatus.DOWNLOADING -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { searchRepository.cancelDownload(type) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Downloading ${type.displayName}...",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            text = "${(progress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    moe.shizuku.manager.ui.components.communication.OmniLinearProgress(
                                        progress = progress,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = "Tap to cancel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            DownloadStatus.DOWNLOADED -> {
                                SettingsRow(
                                    icon = R.drawable.ic_outline_check_circle_24,
                                    title = "Model Ready (Tap to remove)",
                                    summary = "${type.displayName} runs locally on your phone",
                                    onClick = { pendingDeleteType = type }
                                )
                            }
                            DownloadStatus.FAILED -> {
                                SettingsRow(
                                    icon = R.drawable.ic_server_error_24dp,
                                    title = "Setup Failed",
                                    summary = "Tap to retry",
                                    onClick = { pendingDownloadType = type }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.backupsSectionContent(
    onBackup: () -> Unit,
    onRestore: () -> Unit
) {
    item {
        SettingsGroup(title = stringResource(R.string.backup_section_title)) {
            SettingsRow(
                icon = R.drawable.ic_backup_24dp,
                title = stringResource(R.string.backup_title),
                summary = stringResource(R.string.backup_summary),
                onClick = onBackup
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_settings_backup_restore_24dp,
                title = stringResource(R.string.restore_title),
                summary = stringResource(R.string.restore_summary),
                onClick = onRestore
            )
        }
    }
}

private fun LazyListScope.automationSectionContent(
    context: Context,
    connectorEnabled: Boolean,
    authToken: String,
    onConnectorToggle: (Boolean) -> Unit,
    onRegenerateTokenClick: () -> Unit,
    onCopy: (String) -> Unit
) {
    val targetComponent = "${context.packageName}/com.hamondev.shevery.tasker.PluginReceiver"
    val shellCommand = "am broadcast -a com.krishna.omnishizuku.action.START_SERVER -p ${context.packageName} -e auth $authToken"

    item {
        SettingsGroup(title = stringResource(R.string.shizuku_connectors_title)) {
            SwitchSettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = stringResource(R.string.shizuku_connectors_title),
                summary = stringResource(R.string.shizuku_connectors_summary),
                checked = connectorEnabled,
                onCheckedChange = onConnectorToggle
            )
        }
    }
    item {
        SettingsGroup(title = stringResource(R.string.automation_security_group_title)) {
            Text(
                text = stringResource(R.string.automation_security_description),
                style = OmniTokens.bodyMedium(),
                color = OmniTokens.semanticInfo(),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_code_24dp,
                title = stringResource(R.string.home_automation_label_extras),
                summary = authToken,
                onClick = { onCopy(authToken) }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_server_restart,
                title = stringResource(R.string.home_automation_regenerate_token),
                summary = stringResource(R.string.automation_regenerate_token_summary),
                onClick = onRegenerateTokenClick
            )
        }
    }
    item {
        SettingsGroup(title = stringResource(R.string.automation_tasker_macrodroid_title)) {
            Text(
                text = stringResource(R.string.automation_dialog_description),
                style = OmniTokens.bodyMedium(),
                color = OmniTokens.semanticInfo(),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_outline_info_24,
                title = stringResource(R.string.automation_plugin_method_title),
                summary = stringResource(R.string.automation_plugin_method_summary)
            )
            GroupDivider()
            SectionHeader(stringResource(R.string.automation_dialog_actions_header))
            listOf(
                "com.krishna.omnishizuku.action.START_SERVER" to stringResource(R.string.automation_action_start),
                "com.krishna.omnishizuku.action.STOP_SERVER" to stringResource(R.string.automation_action_stop),
                "com.krishna.omnishizuku.action.RESTART_SERVER" to stringResource(R.string.automation_action_restart),
                "com.krishna.omnishizuku.action.TOGGLE_SERVER" to stringResource(R.string.automation_action_toggle),
            ).forEach { (action, label) ->
                SettingsRow(
                    icon = R.drawable.ic_outline_play_arrow_24,
                    title = label,
                    summary = action,
                    onClick = { onCopy(action) }
                )
                GroupDivider()
            }
            SectionHeader(stringResource(R.string.automation_dialog_target_header))
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = stringResource(R.string.automation_package_label),
                summary = context.packageName,
                onClick = { onCopy(context.packageName) }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = stringResource(R.string.automation_target_component_label),
                summary = targetComponent,
                onClick = { onCopy(targetComponent) }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_terminal_24,
                title = stringResource(R.string.home_automation_label_shell),
                summary = shellCommand,
                onClick = { onCopy(shellCommand) }
            )
        }
    }
}

private fun LazyListScope.extrasSectionContent(
    context: Context,
    notifyRecovery: Boolean,
    autoRefresh: Boolean,
    verboseLogging: Boolean,
    aiExplain: Boolean,
    expHaptics: Boolean,
    expUptime: Boolean,
    expKeepScreen: Boolean,
    shakeToReportBug: Boolean,
    onNotifyRecoveryChange: (Boolean) -> Unit,
    onAutoRefreshChange: (Boolean) -> Unit,
    onVerboseLoggingChange: (Boolean) -> Unit,
    onAiExplainChange: (Boolean) -> Unit,
    onExpHapticsChange: (Boolean) -> Unit,
    onExpUptimeChange: (Boolean) -> Unit,
    onExpKeepScreenChange: (Boolean) -> Unit,
    onShakeToReportBugChange: (Boolean) -> Unit,
    onOpenAccessibility: () -> Unit,
    onRestartService: () -> Unit,
    onClearUpdateBanner: () -> Unit,
    onRevokeTrusted: () -> Unit
) {
    item {
        SettingsGroup(title = stringResource(R.string.accessibility_manager_lab_group)) {
            SettingsRow(
                icon = R.drawable.ic_system_icon,
                title = stringResource(R.string.accessibility_manager_lab_title),
                summary = stringResource(R.string.accessibility_manager_lab_summary),
                onClick = onOpenAccessibility
            )
        }
    }

    item {
        SettingsGroup(title = stringResource(R.string.lab_service_behavior_title)) {
            SwitchSettingsRow(
                icon = R.drawable.ic_outline_notifications_active_24,
                title = stringResource(R.string.lab_notify_recovery_title),
                summary = stringResource(R.string.lab_notify_recovery_summary),
                checked = notifyRecovery,
                onCheckedChange = onNotifyRecoveryChange
            )
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_server_restart,
                title = stringResource(R.string.lab_auto_refresh_title),
                summary = stringResource(R.string.lab_auto_refresh_summary),
                checked = autoRefresh,
                onCheckedChange = onAutoRefreshChange
            )
        }
    }

    item {
        SettingsGroup(title = stringResource(R.string.lab_debugging_title)) {
            SwitchSettingsRow(
                icon = R.drawable.ic_adb_24dp,
                title = stringResource(R.string.lab_verbose_logging_title),
                summary = stringResource(R.string.lab_verbose_logging_summary),
                checked = verboseLogging,
                onCheckedChange = onVerboseLoggingChange
            )
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_warning_24,
                title = stringResource(R.string.settings_shake_to_report_title),
                summary = stringResource(R.string.settings_shake_to_report_summary),
                checked = shakeToReportBug,
                onCheckedChange = onShakeToReportBugChange
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_adb_24dp,
                title = stringResource(R.string.usb_debugging_hide_title),
                summary = stringResource(R.string.usb_debugging_hide_open_summary),
                onClick = {
                    context.startActivity(Intent(context, UsbDebuggingHideActivity::class.java))
                }
            )
        }
    }

    item {
        SettingsGroup(title = stringResource(R.string.network_firewall_title)) {
            SettingsRow(
                icon = R.drawable.ic_security_24dp,
                title = stringResource(R.string.network_firewall_title),
                summary = stringResource(R.string.network_firewall_open_summary),
                onClick = {
                    context.startActivity(Intent(context, NetworkFirewallActivity::class.java))
                }
            )
        }
    }

    item {
        SettingsGroup(title = stringResource(R.string.lab_ai_title)) {
            SwitchSettingsRow(
                icon = R.drawable.ic_code_24dp,
                title = stringResource(R.string.lab_ai_explain_title),
                summary = stringResource(R.string.lab_ai_explain_summary),
                checked = aiExplain,
                onCheckedChange = onAiExplainChange
            )
        }
    }

    item {
        SettingsGroup(title = stringResource(R.string.lab_maintenance_title)) {
            SettingsRow(
                icon = R.drawable.ic_server_restart,
                title = stringResource(R.string.lab_restart_service_title),
                summary = stringResource(R.string.lab_restart_service_summary),
                onClick = onRestartService
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_outline_notifications_active_24,
                title = stringResource(R.string.lab_clear_update_title),
                summary = stringResource(R.string.lab_clear_update_summary),
                onClick = onClearUpdateBanner
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_warning_24,
                title = stringResource(R.string.lab_revoke_trusted_title),
                summary = stringResource(R.string.lab_revoke_trusted_summary),
                onClick = onRevokeTrusted
            )
        }
    }

    // New experimental features live here; existing settings stay where they are.
    item {
        SettingsGroup(title = stringResource(R.string.lab_experimental_title)) {
            SwitchSettingsRow(
                icon = R.drawable.ic_system_icon,
                title = stringResource(R.string.lab_exp_haptics_title),
                summary = stringResource(R.string.lab_exp_haptics_summary),
                checked = expHaptics,
                onCheckedChange = onExpHapticsChange
            )
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_outline_info_24,
                title = stringResource(R.string.lab_exp_uptime_title),
                summary = stringResource(R.string.lab_exp_uptime_summary),
                checked = expUptime,
                onCheckedChange = onExpUptimeChange
            )
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_server_restart,
                title = stringResource(R.string.lab_exp_keep_screen_title),
                summary = stringResource(R.string.lab_exp_keep_screen_summary),
                checked = expKeepScreen,
                onCheckedChange = onExpKeepScreenChange
            )
        }
    }
}

private fun LazyListScope.aboutSectionContent(
    onOpenAbout: () -> Unit,
    onOpenContributorsCredits: () -> Unit,
    onOpenRecommendations: () -> Unit
) {
    item {
        SettingsGroup(title = stringResource(R.string.action_about)) {
            val context = LocalContext.current
            val versionName = remember(context) {
                try {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
                } catch (e: Exception) { "" }
            }
            SettingsRow(
                icon = R.drawable.ic_outline_info_24,
                title = stringResource(R.string.app_name),
                summary = if (versionName.isNotBlank()) {
                    if (versionName.startsWith("v", ignoreCase = true)) versionName else "v$versionName"
                } else null,
                onClick = onOpenAbout
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_action_about_24dp,
                title = "Contributors and Credits",
                summary = "The people behind OmniShizuku and the projects it is built on",
                onClick = onOpenContributorsCredits
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_learn_more_24dp,
                title = "Recommendations",
                summary = "Shizuku-powered apps picked for OmniShizuku",
                onClick = onOpenRecommendations
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_warning_24,
                title = stringResource(R.string.settings_report_bug),
                summary = "Send diagnostic logs via Gmail, Telegram, or open a GitHub issue",
                onClick = {
                    context.startActivity(Intent(context, BugReportDialogActivity::class.java))
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = "Join Telegram Group (@OmniShizuku)",
                summary = "Community support, updates, testing & bug discussion (t.me/OmniShizuku)",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, moe.shizuku.manager.utils.TELEGRAM_GROUP_URL)
                }
            )
            GroupDivider()
            var crashReportsEnabled by remember {
                mutableStateOf(ShizukuSettings.isCrashReportsEnabled())
            }
            SwitchSettingsRow(
                icon = R.drawable.ic_outline_notifications_active_24,
                title = stringResource(R.string.settings_crash_reports),
                summary = stringResource(R.string.settings_crash_reports_summary),
                checked = crashReportsEnabled,
                onCheckedChange = { enabled ->
                    crashReportsEnabled = enabled
                    FirebaseTelemetry.setEnabled(context, enabled)
                }
            )
            GroupDivider()
            var bugsinkDsn by remember { mutableStateOf(ShizukuSettings.getBugsinkDsn()) }
            var showDsnDialog by remember { mutableStateOf(false) }
            if (showDsnDialog) {
                var draftDsn by remember(bugsinkDsn) { mutableStateOf(bugsinkDsn) }
                AlertDialog(
                    onDismissRequest = { showDsnDialog = false },
                    title = { Text("GlitchTip / Bugsink Diagnostics") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "GlitchTip Sentry SDK (project 30542) is active automatically for crash telemetry. You can also set a custom self-hosted Bugsink/GlitchTip DSN override below.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            androidx.compose.material3.OutlinedTextField(
                                value = draftDsn,
                                onValueChange = { draftDsn = it },
                                label = { Text("Optional Custom DSN (https://<key>@host/<id>)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OmniOutlinedButton(
                                onClick = {
                                    Sentry.captureException(Exception("Test GlitchTip error!"))
                                    android.widget.Toast.makeText(
                                        context,
                                        "Test GlitchTip exception sent",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Send Test GlitchTip Error")
                            }
                        }
                    },
                    confirmButton = {
                        OmniTextButton(
                            onClick = {
                                ShizukuSettings.setBugsinkDsn(draftDsn)
                                bugsinkDsn = ShizukuSettings.getBugsinkDsn()
                                showDsnDialog = false
                            }
                        ) {
                            Text(stringResource(android.R.string.ok))
                        }
                    },
                    dismissButton = {
                        OmniTextButton(
                            onClick = {
                                ShizukuSettings.setBugsinkDsn("")
                                bugsinkDsn = ""
                                showDsnDialog = false
                            }
                        ) {
                            Text("Clear")
                        }
                    }
                )
            }
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = "GlitchTip / Self-Hosted DSN",
                summary = if (bugsinkDsn.isBlank()) {
                    "GlitchTip connected (Sentry SDK 8.x • sample rate 0.01)"
                } else {
                    "GlitchTip connected + custom override DSN configured"
                },
                onClick = { showDsnDialog = true }
            )
        }
    }
}

private data class Contributor(
    val name: String,
    val role: String,
    val url: String
)

private val contributors = listOf(
    Contributor(
        "Krishna (krishna3163)",
        "Creator & Lead Architect — OmniShizuku, Multi-Platform TV & Wear UI, Build Systems, Automation & Maintenance",
        "https://github.com/krishna3163"
    ),
    Contributor(
        "HmnDev-Tech",
        "Upstream lead & Shevery base architecture",
        "https://github.com/HmnDev-Tech"
    ),
    Contributor(
        "Landon Moran",
        "AI providers and Commandium, Material 3 Expressive, ADB hardening, Compose migrations, i18n, code cleanup",
        "https://github.com/LandonMoran"
    ),
    Contributor(
        "OptionString",
        "Expressive floating navigation, Comput M3 redesign, launcher icons, settings layout and release workflow",
        "https://github.com/superman32432432"
    ),
    Contributor(
        "CodexofLost",
        "Material 3 tokens, wireless ADB and starter reliability, permission auth, watchdog and server startup fixes",
        "https://github.com/CodexofLost"
    ),
    Contributor(
        "Codex",
        "Service reliability: ADB lifecycle, TCP mode, watchdog keep-alive, notification controls, dialog migration",
        "https://github.com/codex"
    ),
    Contributor(
        "arysm4a",
        "Wireless-debugging boot autostart, Dhizuku compatibility stubs, biometric auth & session security, Jetpack Compose UI/UX modernization",
        "https://github.com/tim1540"
    ),
    Contributor(
        "Jursin",
        "About screen, zh-CN translations, README wording",
        "https://github.com/Jursin"
    ),
    Contributor(
        "Fancy Fonts",
        "Asset and resource updates, translation strings, workflow cleanup",
        "https://github.com/blockawa"
    ),
    Contributor(
        "tura-ai-agent",
        "README localization (Japanese, Chinese) and language links",
        "https://github.com/tura-ai-agent"
    )
)

private val credits = listOf(
    Contributor(
        "Krishna (krishna3163)",
        "Creator & Lead Maintainer of OmniShizuku",
        "https://github.com/krishna3163"
    ),
    Contributor(
        "Shizuku (RikkaApps)",
        "The original Shizuku project, API (MIT) and core architecture (Apache-2.0) combined under GPL-3.0",
        "https://github.com/RikkaApps/Shizuku"
    ),
    Contributor(
        "Shizuku Fork (thedjchi)",
        "Upstream ADB reliability and compatibility improvements (Apache-2.0)",
        "https://github.com/thedjchi/Shizuku"
    ),
    Contributor(
        "Shizuku-Next (rushiranpise)",
        "Extended Shizuku fork & community module index ecosystem (Apache-2.0)",
        "https://github.com/rushiranpise/Shizuku-Next"
    ),
    Contributor(
        "Dhizuku (iamr0s)",
        "Device Owner architecture, API sharing and management integrated into OmniShizuku (GPL-3.0)",
        "https://github.com/iamr0s/Dhizuku"
    ),
    Contributor(
        "Shevery (HmnDev-Tech)",
        "Upstream base code, utilities, settings hub and modular extensions (Apache-2.0)",
        "https://github.com/HmnDev-Tech/shevery"
    ),
    Contributor(
        "ShizuTools (legendsayantan)",
        "MixedAudio, SoundMaster, LookBack, ThemePatcher, Freeze & IntentReceiver components (GPL-3.0)",
        "https://github.com/legendsayantan/ShizuTools"
    ),
    Contributor(
        "Universal Android Debloater (UAD-NG)",
        "Bundled debloater safety classifications database in uad_lists.json (GPL-3.0)",
        "https://github.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation"
    ),
    Contributor(
        "EnforceDoze (Akylas / ForceDoze)",
        "Aggressive Doze background service, motion sensor killing and tunables (GPL-3.0)",
        "https://github.com/Akylas/EnforceDoze"
    ),
    Contributor(
        "Quick-Tile-Settings (RBN-Apps)",
        "Private DNS & USB Debugging Quick Settings tiles, auto-revert & shortcuts (GPL-3.0)",
        "https://github.com/RBN-Apps/Quick-Tile-Settings"
    ),
    Contributor(
        "ShizuWall & Exodus Privacy",
        "Native zero-VPN firewall & tracker scanner (GPL-3.0); offline tracker database (ODbL v1.0)",
        "https://github.com/AhmetCanArslan/ShizuWall"
    ),
    Contributor(
        "Dolphy-App (unvoiddd)",
        "Dolphy module integration (GPL-3.0; bundled Flipper-IRDB CC0-1.0)",
        "https://github.com/unvoiddd/Dolphy-App"
    ),
    Contributor(
        "wallpaper-apis (you-apps / @Bnyro)",
        "Maven Central library for standalone plugin-wallyou (GPL-3.0)",
        "https://repo1.maven.org/maven2/io/github/you-apps/wallpaper-apis/"
    ),
    Contributor(
        "Essentials (sameerasw)",
        "Caffeinate wake-lock service, battery/thermal utilities & watermark engine (MIT)",
        "https://github.com/sameerasw/essentials"
    ),
    Contributor(
        "Shizuku-Keeper (protonpony)",
        "Autostart on boot via Wireless Debugging (MIT)",
        "https://github.com/protonpony/Shizuku-Keeper"
    ),
    Contributor(
        "ShizuStore & AxManager",
        "Shizuku module store inspiration (GPL-3.0-or-later) & AxManager plugin catalog (Apache-2.0)",
        "https://github.com/timschneeb/ShizuStore"
    ),
    Contributor(
        "Nightzuku (kerneldroid)",
        "Parts of the app UI, module catalog concepts and Android 17 support (Apache-2.0)",
        "https://github.com/kerneldroid/Nightzuku"
    ),
    Contributor(
        "aShellYou (DP-Hridayan)",
        "Parts of the \"Comput\" UI (GPL-3.0)",
        "https://github.com/DP-Hridayan/aShellYou"
    )
)

@Composable
private fun ContributorRow(contributor: Contributor) {
    val context = LocalContext.current
    SettingsRow(
        icon = null,
        title = contributor.name,
        summary = contributor.role,
        onClick = {
            CustomTabsHelper.launchUrlOrCopy(context, contributor.url)
        }
    )
}

@Composable
private fun ContributorsCreditsScreen(onNavigateUp: () -> Unit) {
    ShizukuLazyScaffold(
        title = "Contributors and Credits",
        onNavigateUp = onNavigateUp,
        bottomInset = 112.dp
    ) {
        item {
            SettingsGroup(title = "Contributors") {
                contributors.forEachIndexed { index, contributor ->
                    if (index > 0) GroupDivider()
                    ContributorRow(contributor)
                }
            }
        }
        item {
            SettingsGroup(title = "Credits") {
                Text(
                    text = "Projects this fork is built on — code and ideas taken over with thanks, " +
                        "their authors did not commit to this repository.",
                    style = OmniTokens.bodyMedium(),
                    color = OmniTokens.semanticInfo(),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                credits.forEachIndexed { index, credit ->
                    GroupDivider()
                    ContributorRow(credit)
                }
            }
        }
    }
}

@Composable
private fun RecommendationsScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<ShizukuApp>>(emptyList()) }
    var isLive by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshTick) {
        isLoading = true
        val state = withContext(Dispatchers.IO) { ShizukuApps.refresh(context) }
        apps = state.apps
        isLive = state.isLive
        isLoading = false
    }

    ShizukuLazyScaffold(
        title = "Recommendations",
        onNavigateUp = onNavigateUp,
        bottomInset = 112.dp
    ) {
        item {
            SettingsGroup(title = "Recommendations") {
                Text(
                    text = if (isLive) {
                        "Shizuku-powered apps from GitHub. Tap Refresh to reload the list."
                    } else {
                        "Shizuku-powered apps (offline list). Add a GitHub token in Settings for a live GitHub list. Tap Refresh to retry."
                    },
                    style = OmniTokens.bodyMedium(),
                    color = OmniTokens.semanticInfo(),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OmniOutlinedButton(
                        onClick = { refreshTick++ },
                        enabled = !isLoading
                    ) {
                        Text(if (isLoading) "Loading…" else "Refresh")
                    }
                    if (isLoading) {
                        OmniCircularProgress(modifier = Modifier.size(20.dp))
                    } else {
                        Text(
                            text = if (isLive) "Live from GitHub" else "Offline",
                            style = OmniTokens.bodySmall(),
                            color = OmniTokens.semanticInfo()
                        )
                    }
                }

                SectionHeader("Apps that need Shizuku")
                if (apps.isEmpty() && isLoading) {
                    Text(
                        text = "Loading…",
                        style = OmniTokens.bodyMedium(),
                        color = OmniTokens.semanticInfo(),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                } else {
                    ShizukuAppsRows(apps = apps, context = context)
                }
            }
        }
    }
}

@Composable
private fun ShizukuAppsRows(
    apps: List<ShizukuApp>,
    context: Context
) {
    apps.forEachIndexed { index, app ->
        if (index > 0) GroupDivider()
        val summary = if (app.stars > 0 && app.summary.isNotBlank()) {
            "${app.summary} ★${app.stars}"
        } else if (app.stars > 0) {
            "★${app.stars}"
        } else {
            app.summary.ifBlank { null }
        }
        SettingsRow(
            icon = null,
            title = app.name,
            summary = summary,
            onClick = { CustomTabsHelper.launchUrlOrCopy(context, app.url) }
        )
    }
}

private data class LocaleOption(
    val tag: String,
    val title: String,
    val summary: String?
)private fun buildLocaleOptions(context: android.content.Context, currentTag: String): List<LocaleOption> {
    val localeTags = ShizukuLocales.LOCALES
    val displayLocaleTags = ShizukuLocales.DISPLAY_LOCALES
    val currentLocale = ShizukuSettings.getLocale()

    return localeTags.mapIndexed { index, tag ->
        if (index == 0) {
            LocaleOption(tag.toString(), context.getString(rikka.core.R.string.follow_system), null)
        } else {
            val locale = Locale.forLanguageTag(displayLocaleTags[index].toString())
            val localeName = if (!TextUtils.isEmpty(locale.script)) {
                locale.getDisplayScript(locale)
            } else {
                locale.getDisplayName(locale)
            }
            val localizedLocaleName = if (!TextUtils.isEmpty(locale.script)) {
                locale.getDisplayScript(currentLocale)
            } else {
                locale.getDisplayName(currentLocale)
            }
            LocaleOption(
                tag = tag.toString(),
                title = if (tag.toString() == currentTag) localizedLocaleName else localeName,
                summary = if (tag.toString() == currentTag || localeName == localizedLocaleName) {
                    null
                } else {
                    localizedLocaleName
                }
            )
        }
    }
}

@Composable
private fun CustomPermissionsDialog(
    value: ModuleSettings.CustomPermissions,
    onDismiss: () -> Unit,
    onSave: (ModuleSettings.CustomPermissions) -> Unit
) {
    var draft by remember(value) { mutableStateOf(value) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.modules_custom_permissions)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                SwitchSettingsRow(
                    icon = R.drawable.ic_outline_play_arrow_24,
                    title = stringResource(R.string.modules_permission_action),
                    summary = stringResource(R.string.modules_permission_action_summary),
                    checked = draft.action,
                    onCheckedChange = { draft = draft.copy(action = it) }
                )
                GroupDivider()
                SwitchSettingsRow(
                    icon = R.drawable.ic_terminal_24,
                    title = stringResource(R.string.modules_permission_service),
                    summary = stringResource(R.string.modules_permission_service_summary),
                    checked = draft.service,
                    onCheckedChange = { draft = draft.copy(service = it) }
                )
                GroupDivider()
                SwitchSettingsRow(
                    icon = R.drawable.ic_code_24dp,
                    title = stringResource(R.string.modules_permission_web_bridge),
                    summary = stringResource(R.string.modules_permission_web_bridge_summary),
                    checked = draft.webBridge,
                    onCheckedChange = { enabled ->
                        draft = if (enabled) {
                            draft.copy(webBridge = true, webNetwork = false)
                        } else {
                            draft.copy(webBridge = false)
                        }
                    }
                )
                GroupDivider()
                SwitchSettingsRow(
                    icon = R.drawable.ic_baseline_link_24,
                    title = stringResource(R.string.modules_permission_web_network),
                    summary = stringResource(R.string.modules_permission_web_network_summary),
                    checked = draft.webNetwork,
                    onCheckedChange = { enabled ->
                        draft = if (enabled) {
                            draft.copy(webNetwork = true, webBridge = false)
                        } else {
                            draft.copy(webNetwork = false)
                        }
                    }
                )
                GroupDivider()
                SwitchSettingsRow(
                    icon = R.drawable.ic_outline_arrow_upward_24,
                    title = stringResource(R.string.modules_permission_web_download),
                    summary = stringResource(R.string.modules_permission_web_download_summary),
                    checked = draft.webDownload,
                    onCheckedChange = { draft = draft.copy(webDownload = it) }
                )
            }
        },
        confirmButton = {
            OmniTextButton(onClick = { onSave(draft) }) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            OmniTextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = OmniShapes.Dialog
    )
}

private data class ChoiceOption(
    val title: String,
    val summary: String? = null,
    @param:androidx.annotation.DrawableRes val icon: Int? = null
)

@Composable
private fun ChoiceDialog(
    title: String,
    choices: List<ChoiceOption>,
    selectedIndex: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                choices.forEachIndexed { index, choice ->
                    SettingsRow(
                        icon = choice.icon,
                        title = choice.title,
                        summary = choice.summary,
                        onClick = { onSelect(index) },
                        trailing = {
                            OmniRadioButton(
                                selected = index == selectedIndex,
                                onClick = { onSelect(index) }
                            )
                        }
                    )
                }
            }
        },
        confirmButton = {
            OmniTextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = OmniShapes.Dialog
    )
}

@Composable
private fun SettingsHubRow(
    @DrawableRes iconRes: Int,
    title: String,
    summary: String,
    onClick: () -> Unit
) {
    SettingsRow(
        icon = iconRes,
        title = title,
        summary = summary,
        onClick = onClick,
        trailing = {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    )
}
