package moe.shizuku.manager.home

import android.view.HapticFeedbackConstants
import androidx.activity.compose.PredictiveBackHandler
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import moe.shizuku.manager.ui.Detail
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

@Composable
fun DetailHost(
    detail: Detail,
    onBack: () -> Unit,
    onOpenDetail: (Detail) -> Unit
) {
    var backProgress by remember(detail) { mutableFloatStateOf(0f) }
    val view = LocalView.current

    PredictiveBackHandler { progress ->
        try {
            progress.collect { backEvent ->
                backProgress = backEvent.progress
            }
            backProgress = 0f
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onBack()
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val scale = 1f - (backProgress * 0.08f)
                scaleX = scale
                scaleY = scale
                translationX = size.width * backProgress * 0.08f
                alpha = 1f - (backProgress * 0.25f)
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
                when (detail) {
                    Detail.APP_OPS -> ManageScreen(
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.SHELL -> ShellScreen(
                        bottomPadding = 0.dp,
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
                    Detail.HIDE_VPN -> LabsToggleScreen(
                        feature = requireNotNull(detail.feature),
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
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
                        path = null,
                        bottomPadding = 0.dp,
                        onBack = onBack
                    )
                    Detail.DISPLAY -> DisplayScreen(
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
                    Detail.DEBLOATER -> ModularPluginHostScreen(
                        spec = ModularPluginSpec(
                            pluginId = "plugin.debloater",
                            title = "Universal Debloater (UAD)",
                            subtitle = "Extracted into the standalone OmniShizuku Debloater plugin APK (including the 1.6 MB UAD-NG database) to keep the core manager lightweight.",
                            sizeNote = "Standalone OmniPluginContract APK · Saves ~1.65 MB from core APK",
                            highlights = listOf(
                                "Full UAD-NG Recommended / Advanced / Expert / Unsafe safety classifications",
                                "Per-user uninstall, disable, clear data, force-stop & 1-tap restore",
                                "Dependencies & impact analyzer + offline database auto-refresh"
                            ),
                            icon = Icons.Outlined.Delete
                        ),
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onOpenLabsStore = { onOpenDetail(Detail.LABS_STORE) }
                    )
                    Detail.DOLPHY -> ModularPluginHostScreen(
                        spec = ModularPluginSpec(
                            pluginId = "plugin.dolphy",
                            title = "Dolphy Hardware Lab",
                            subtitle = "Extracted into the standalone Dolphy companion plugin APK in OmniShizuku-Labs (with Dolphy-app-Plugins catalog support) to keep the core manager lightweight.",
                            sizeNote = "Standalone OmniPluginContract APK · Hosted in OmniShizuku-Labs",
                            highlights = listOf(
                                "IR remotes, Flipper-IRDB assets, BLE tools, NFC/RFID & BadUSB lab",
                                "Network diagnostics, QR tools & direct Dolphy-app-Plugins store",
                                "Runs cleanly as an external GPL-3.0 plugin installed from OmniShizuku-Labs"
                            ),
                            icon = Icons.Outlined.Memory
                        ),
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onOpenLabsStore = { onOpenDetail(Detail.LABS_STORE) }
                    )
                    Detail.SYSTEMUI_TUNER -> ModularPluginHostScreen(
                        spec = ModularPluginSpec(
                            pluginId = "module.systemui_tuner",
                            title = "SystemUI Tuner",
                            subtitle = "Packaged as a lightweight offline ADB Module WebUI plugin to shrink the core APK while preserving full status bar, immersive policy & animation controls.",
                            sizeNote = "ADB Module ZIP (< 20 KB) · Uses window.Shizuku WebUI bridge",
                            highlights = listOf(
                                "Status bar icon blacklist toggles plus Minimal & Show All presets",
                                "Clock seconds, clock alignment, and battery percentage controls",
                                "Global Immersive Mode & 0.0x–1.5x window/transition/animator scales"
                            ),
                            icon = Icons.Outlined.Tune
                        ),
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onOpenLabsStore = { onOpenDetail(Detail.LABS_STORE) }
                    )
                    Detail.ENFORCE_DOZE -> ModularPluginHostScreen(
                        spec = ModularPluginSpec(
                            pluginId = "plugin.enforcedoze",
                            title = "EnforceDoze (Deep Sleep)",
                            subtitle = "Extracted into the standalone OmniShizuku EnforceDoze plugin APK to keep background Doze receivers and services modular.",
                            sizeNote = "Standalone OmniPluginContract APK · Saves 129 KB + 6 Doze components",
                            highlights = listOf(
                                "Immediate deep Doze entry on screen-off & motion sensor disabling",
                                "device_idle tunables editor, app blocklists & custom Doze schedules",
                                "Dedicated Deep Sleep & EnforceDoze Quick Settings tiles"
                            ),
                            icon = Icons.Outlined.DarkMode
                        ),
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onOpenLabsStore = { onOpenDetail(Detail.LABS_STORE) }
                    )
                    Detail.PRIVATE_DNS -> PrivateDnsScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.FREEZER -> ModularPluginHostScreen(
                        spec = shizuToolsSpec(
                            title = "App Freezer",
                            featureKey = "freezer",
                            subtitle = "Suspend or unfreeze apps via the standalone ShizuTools plugin APK.",
                            icon = Icons.Outlined.AcUnit,
                            highlights = listOf(
                                "Per-app & tag-batch suspension via pm suspend",
                                "Custom tags & emergency unfreeze recovery"
                            )
                        ),
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onOpenLabsStore = { onOpenDetail(Detail.LABS_STORE) }
                    )
                    Detail.AUDIO_MASTER -> ModularPluginHostScreen(
                        spec = shizuToolsSpec(
                            title = "Audio Stream Master",
                            featureKey = "audio_master",
                            subtitle = "Audio volume stream controls and custom profiles via ShizuTools plugin APK.",
                            icon = Icons.AutoMirrored.Outlined.VolumeUp,
                            highlights = listOf(
                                "Per-stream volume control (media, ring, alarm, call)",
                                "Save & restore custom sound profiles"
                            )
                        ),
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onOpenLabsStore = { onOpenDetail(Detail.LABS_STORE) }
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
                    Detail.TERMINAL -> TerminalScreen(onBack = onBack)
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
                    Detail.MIXED_AUDIO -> ModularPluginHostScreen(
                        spec = shizuToolsSpec(
                            title = "Mixed Audio & Focus",
                            featureKey = "mixed_audio",
                            subtitle = "Per-app AppOps audio focus & concurrent playback via ShizuTools plugin APK.",
                            icon = Icons.Outlined.GraphicEq,
                            highlights = listOf(
                                "Allow concurrent multi-app audio focus",
                                "Per-app AppOps audio focus & mute overrides"
                            )
                        ),
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onOpenLabsStore = { onOpenDetail(Detail.LABS_STORE) }
                    )
                    Detail.SOUND_MASTER -> ModularPluginHostScreen(
                        spec = shizuToolsSpec(
                            title = "SoundMaster Mixer",
                            featureKey = "sound_master",
                            subtitle = "Per-app volume sliders, stereo balance & output routing via ShizuTools plugin APK.",
                            icon = Icons.Outlined.Tune,
                            highlights = listOf(
                                "Independent app volume sliders, EQ bands & balance",
                                "Per-app audio output routing & MediaProjection mixer"
                            )
                        ),
                        bottomPadding = 0.dp,
                        onBack = onBack,
                        onOpenLabsStore = { onOpenDetail(Detail.LABS_STORE) }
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
                    Detail.LOCAL_SHELL -> moe.shizuku.manager.shell.LocalShellScreen(onBack = onBack)
                    Detail.DFROOT -> moe.shizuku.manager.dfroot.DFRootScreen(onBack = onBack)
                    Detail.SHIZUWALL -> moe.shizuku.manager.shizuwall.ShizuWallScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.QUICK_TILES -> moe.shizuku.manager.quicktiles.QuickTileSettingsScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.LABS_STORE -> moe.shizuku.manager.ui.screen.LabsStoreScreen(bottomPadding = 0.dp, onBack = onBack)
                    Detail.MULTI_DEVICE_SHIZUKU -> MultiDeviceShizukuScreen(onBackPress = onBack)
                    Detail.THEME_SETTINGS -> ThemeSettingsScreen(onBackPress = onBack)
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
