package moe.shizuku.manager.plusfeatures

import android.content.Context
import android.content.SharedPreferences
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.module.ModuleSettings

enum class ChangelogStyle(val key: String, val label: String, val subtitle: String) {
    TIMELINE("timeline", "Timeline", "All releases on a rail, grouped, filterable"),
    CLASSIC("classic", "Classic", "One release at a time, with version chips");

    companion object {
        fun fromKey(key: String?): ChangelogStyle =
            entries.firstOrNull { it.key == key } ?: TIMELINE
    }
}

enum class ChangelogCategory(val label: String) {
    ALL("All"),
    FEATURES("Features"),
    FIXES("Fixes"),
    UI("UI & polish"),
    DOCS("Docs")
}

enum class ChangelogSort(val label: String) {
    NEWEST_FIRST("Newest first"),
    OLDEST_FIRST("Oldest first")
}

data class ChangelogRelease(
    val version: String,
    val title: String,
    val installed: Boolean = false,
    val preRelease: Boolean = false,
    val timestampOrder: Int,
    val items: List<ChangelogItem>
)

data class ChangelogItem(
    val category: ChangelogCategory,
    val text: String
)

enum class DockStyle(val key: String, val label: String) {
    CARD("card", "Card"),
    FLOATING("floating", "Floating"),
    DOCKED("docked", "Docked");

    companion object {
        fun fromKey(key: String?): DockStyle = entries.firstOrNull { it.key == key } ?: FLOATING
    }
}

enum class SwitchRowDesign(val key: String, val label: String) {
    STANDARD("standard", "Standard"),
    COMPACT("compact", "Compact"),
    EXPRESSIVE("expressive", "Expressive");

    companion object {
        fun fromKey(key: String?): SwitchRowDesign = entries.firstOrNull { it.key == key } ?: EXPRESSIVE
    }
}

enum class NavBarCorners(val key: String, val label: String) {
    FOLLOW_SYSTEM("follow", "Follow Corner rounding"),
    PILL("pill", "Full pill"),
    SQUARE("square", "Subtle rounded");

    companion object {
        fun fromKey(key: String?): NavBarCorners = entries.firstOrNull { it.key == key } ?: FOLLOW_SYSTEM
    }
}

data class StartupBehaviorConfig(
    val startOnBoot: Boolean = false,
    val watchdogEnabled: Boolean = true,
    val restartAutomatically: Boolean = true,
    val restartAfterUpdate: Boolean = false,
    val allowAutomationApps: Boolean = false,
    val deviceHardeningKeepalive: Boolean = true,
    val rootToWirelessAdbFallback: Boolean = true,
    val wirelessAdbEnabled: Boolean = false,
    val intelligentAutoReconnect: Boolean = false,
    val numericalPairingKeyboard: Boolean = true,
    val legacyPairingDialog: Boolean = false,
    val adbTcpOnDeviceEnabled: Boolean = false,
    val bypassWifiCheckForWadb: Boolean = false,
    val localAdbProxyEnabled: Boolean = false,
    val localAdbProxyPort: Int = 15555,
    val autoDisableUsbDebugging: Boolean = false,
    val binderShieldEnabled: Boolean = false,
    val offlineAppDetailsInRequests: Boolean = false,
    val virusTotalEnabled: Boolean = false,
    val pithusEnabled: Boolean = false,
    val showProblemsOnHome: Boolean = true,
    val messagesOverOtherApps: Boolean = false,
    val liveActivityNotifications: Boolean = true,
    val legacyRishCompat: Boolean = false
)

data class RootCompatConfig(
    val crashFallbackEnabled: Boolean = true,
    val suBridgeEnabled: Boolean = false,
    val customSuPath: String = "",
    val buildPropRedirection: Boolean = false,
    val autoApprovalBridge: Boolean = false,
    val smartFileInterceptor: Boolean = false,
    val packageQueryFilter: Boolean = false,
    val firewallSuccessMocking: Boolean = false,
    val magiskEnvMocking: Boolean = false,
    val busyBoxSimulation: Boolean = false,
    val dhizukuModeEnabled: Boolean = false,
    val appCloakingShield: Boolean = false,
    val hiddenPackagesCsv: String = "",
    val autoHideWhileForegrounded: Boolean = false,
    val freezeWithDeviceOwner: Boolean = false,
    val screenCaptureLockdown: Boolean = false,
    val usbDataLockdown: Boolean = false
)

data class ExperimentalConfig(
    val appIconCustomization: Boolean = false,
    val deviceControlHomeCard: Boolean = false,
    val fullColourSchemes: Boolean = false,
    val materialScreenTransitions: Boolean = true,
    val expressiveControlsPreview: Boolean = true,
    val editSettingsLayout: Boolean = false,
    val switchesMatchIconColour: Boolean = false,
    val greyscaleOffIcons: Boolean = false,
    val quickCardMoves: Boolean = false,
    val dhizukuLimitedMode: Boolean = false,
    val compactHomeCards: Boolean = false,
    val switchRowDesign: SwitchRowDesign = SwitchRowDesign.EXPRESSIVE,
    val navBarCorners: NavBarCorners = NavBarCorners.FOLLOW_SYSTEM,
    val searchAndFiltersBottom: Boolean = false,
    val dockStyle: DockStyle = DockStyle.FLOATING,
    val displayTunerEnabled: Boolean = false,
    val windowTunerEnabled: Boolean = false,
    val systemThemingBridgeEnabled: Boolean = false
)

/**
 * Pure, testable tracker for consecutive crashes (triggers stock Shizuku fallback at 3 crashes).
 */
object CrashFallbackLogic {
    const val DEFAULT_THRESHOLD = 3

    fun recordCrash(currentCount: Int): Int =
        if (currentCount >= Int.MAX_VALUE) Int.MAX_VALUE else (currentCount + 1).coerceAtLeast(1)

    fun shouldOfferFallback(enabled: Boolean, consecutiveCrashes: Int, threshold: Int = DEFAULT_THRESHOLD): Boolean =
        enabled && consecutiveCrashes >= threshold

    fun reset(): Int = 0
}

/**
 * Pure, testable validators for ports, custom SU binary paths, display overrides, and changelog filters.
 */
object OmniPlusValidators {
    fun isValidProxyPort(port: Int): Boolean = port in 1024..65535

    fun sanitizeProxyPort(port: Int, defaultPort: Int = 15555): Int =
        if (isValidProxyPort(port)) port else defaultPort

    private val SAFE_SU_PATH_REGEX = Regex("""^/(?:[a-zA-Z0-9._-]+/)*[a-zA-Z0-9._-]+$""")
    private val VALID_PACKAGE_REGEX = Regex("""^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$""")

    fun isValidCustomSuPath(path: String): Boolean {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return true
        if (!SAFE_SU_PATH_REGEX.matches(trimmed)) return false
        val segments = trimmed.removePrefix("/").split("/")
        return segments.none { it == "." || it == ".." }
    }

    fun buildWmSizeCommand(width: Int, height: Int): String? {
        if (width !in 320..4320 || height !in 320..7680) return null
        return "wm size ${width}x$height"
    }

    fun buildWmDensityCommand(dpi: Int): String? {
        if (dpi !in 120..960) return null
        return "wm density $dpi"
    }

    fun parseHiddenPackages(csv: String): List<String> =
        csv.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() && VALID_PACKAGE_REGEX.matches(it) }
            .distinct()

    fun filterAndSortReleases(
        releases: List<ChangelogRelease>,
        category: ChangelogCategory,
        sort: ChangelogSort
    ): List<ChangelogRelease> {
        val filtered = releases.mapNotNull { release ->
            val items = if (category == ChangelogCategory.ALL) {
                release.items
            } else {
                release.items.filter { it.category == category }
            }
            if (items.isEmpty()) null else release.copy(items = items)
        }
        return when (sort) {
            ChangelogSort.NEWEST_FIRST -> filtered.sortedByDescending { it.timestampOrder }
            ChangelogSort.OLDEST_FIRST -> filtered.sortedBy { it.timestampOrder }
        }
    }
}

/**
 * SharedPreferences-backed store for What's New, Startup & behavior, Root & compatibility,
 * and Experimental features.
 */
object OmniPlusPreferences {
    private const val PREFS_NAME = "omni_plus_features"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getChangelogStyle(context: Context): ChangelogStyle =
        ChangelogStyle.fromKey(prefs(context).getString("changelog_style", ChangelogStyle.TIMELINE.key))

    fun setChangelogStyle(context: Context, style: ChangelogStyle) {
        prefs(context).edit().putString("changelog_style", style.key).apply()
    }

    fun loadStartup(context: Context): StartupBehaviorConfig {
        val p = prefs(context)
        return StartupBehaviorConfig(
            startOnBoot = ShizukuSettings.getStartOnBoot(),
            watchdogEnabled = ModuleSettings.isWatchdogEnabled(),
            restartAutomatically = p.getBoolean("su_restart_auto", true),
            restartAfterUpdate = p.getBoolean("su_restart_update", false),
            allowAutomationApps = p.getBoolean("su_automation", false),
            deviceHardeningKeepalive = p.getBoolean("su_hardening", true),
            rootToWirelessAdbFallback = p.getBoolean("su_root_wadb_fallback", true),
            wirelessAdbEnabled = ModuleSettings.isWifiReassertEnabled(),
            intelligentAutoReconnect = p.getBoolean("su_auto_reconnect", false),
            numericalPairingKeyboard = p.getBoolean("su_num_keypad", true),
            legacyPairingDialog = p.getBoolean("su_legacy_pairing", false),
            adbTcpOnDeviceEnabled = ShizukuSettings.isTcpMode(),
            bypassWifiCheckForWadb = p.getBoolean("su_bypass_wifi", false),
            localAdbProxyEnabled = p.getBoolean("su_local_proxy", false),
            localAdbProxyPort = OmniPlusValidators.sanitizeProxyPort(p.getInt("su_local_proxy_port", 15555)),
            autoDisableUsbDebugging = ShizukuSettings.getAutoDisableUsbDebugging(),
            binderShieldEnabled = p.getBoolean("su_binder_shield", false),
            offlineAppDetailsInRequests = p.getBoolean("su_offline_details", false),
            virusTotalEnabled = p.getBoolean("su_vt_check", false),
            pithusEnabled = p.getBoolean("su_pithus_check", false),
            showProblemsOnHome = p.getBoolean("su_show_problems", true),
            messagesOverOtherApps = p.getBoolean("su_overlay_msgs", false),
            liveActivityNotifications = ModuleSettings.isNotifyOnServiceDeath(),
            legacyRishCompat = ModuleSettings.isCompatibilityStubEnabled()
        )
    }

    fun saveStartup(context: Context, c: StartupBehaviorConfig) {
        val safePort = OmniPlusValidators.sanitizeProxyPort(c.localAdbProxyPort)
        prefs(context).edit()
            .putBoolean("su_boot", c.startOnBoot)
            .putBoolean("su_watchdog", c.watchdogEnabled)
            .putBoolean("su_restart_auto", c.restartAutomatically)
            .putBoolean("su_restart_update", c.restartAfterUpdate)
            .putBoolean("su_automation", c.allowAutomationApps)
            .putBoolean("su_hardening", c.deviceHardeningKeepalive)
            .putBoolean("su_root_wadb_fallback", c.rootToWirelessAdbFallback)
            .putBoolean("su_wadb", c.wirelessAdbEnabled)
            .putBoolean("su_auto_reconnect", c.intelligentAutoReconnect)
            .putBoolean("su_num_keypad", c.numericalPairingKeyboard)
            .putBoolean("su_legacy_pairing", c.legacyPairingDialog)
            .putBoolean("su_adb_tcp", c.adbTcpOnDeviceEnabled)
            .putBoolean("su_bypass_wifi", c.bypassWifiCheckForWadb)
            .putBoolean("su_local_proxy", c.localAdbProxyEnabled)
            .putInt("su_local_proxy_port", safePort)
            .putBoolean("su_auto_disable_usb", c.autoDisableUsbDebugging)
            .putBoolean("su_binder_shield", c.binderShieldEnabled)
            .putBoolean("su_offline_details", c.offlineAppDetailsInRequests)
            .putBoolean("su_vt_check", c.virusTotalEnabled)
            .putBoolean("su_pithus_check", c.pithusEnabled)
            .putBoolean("su_show_problems", c.showProblemsOnHome)
            .putBoolean("su_overlay_msgs", c.messagesOverOtherApps)
            .putBoolean("su_live_notif", c.liveActivityNotifications)
            .putBoolean("su_legacy_rish", c.legacyRishCompat)
            .apply()

        // Sync overlapping toggles with authoritative app settings.
        ShizukuSettings.setStartOnBoot(context.applicationContext, c.startOnBoot)
        ModuleSettings.setWatchdogEnabled(c.watchdogEnabled)
        ModuleSettings.setWifiReassertEnabled(c.wirelessAdbEnabled)
        ShizukuSettings.setTcpMode(c.adbTcpOnDeviceEnabled)
        ShizukuSettings.setAutoDisableUsbDebugging(c.autoDisableUsbDebugging)
        ModuleSettings.setNotifyOnServiceDeath(c.liveActivityNotifications)
        ModuleSettings.setCompatibilityStubEnabled(c.legacyRishCompat)
    }

    fun loadRootCompat(context: Context): RootCompatConfig {
        val p = prefs(context)
        return RootCompatConfig(
            crashFallbackEnabled = p.getBoolean("rc_crash_fallback", true),
            suBridgeEnabled = p.getBoolean("rc_su_bridge", false),
            customSuPath = p.getString("rc_custom_su_path", "") ?: "",
            buildPropRedirection = p.getBoolean("rc_build_prop", false),
            autoApprovalBridge = p.getBoolean("rc_auto_approve", false),
            smartFileInterceptor = p.getBoolean("rc_file_interceptor", false),
            packageQueryFilter = p.getBoolean("rc_pkg_query_filter", false),
            firewallSuccessMocking = p.getBoolean("rc_fw_mock", false),
            magiskEnvMocking = p.getBoolean("rc_magisk_mock", false),
            busyBoxSimulation = p.getBoolean("rc_busybox_sim", false),
            dhizukuModeEnabled = ModuleSettings.isDhizukuEnabled(),
            appCloakingShield = p.getBoolean("rc_cloaking", false),
            hiddenPackagesCsv = p.getString("rc_hidden_pkgs", "") ?: "",
            autoHideWhileForegrounded = p.getBoolean("rc_auto_hide_fg", false),
            freezeWithDeviceOwner = p.getBoolean("rc_do_freeze", false),
            screenCaptureLockdown = p.getBoolean("rc_screen_lockdown", false),
            usbDataLockdown = p.getBoolean("rc_usb_lockdown", false)
        )
    }

    fun saveRootCompat(context: Context, c: RootCompatConfig) {
        prefs(context).edit()
            .putBoolean("rc_crash_fallback", c.crashFallbackEnabled)
            .putBoolean("rc_su_bridge", c.suBridgeEnabled)
            .putString("rc_custom_su_path", c.customSuPath)
            .putBoolean("rc_build_prop", c.buildPropRedirection)
            .putBoolean("rc_auto_approve", c.autoApprovalBridge)
            .putBoolean("rc_file_interceptor", c.smartFileInterceptor)
            .putBoolean("rc_pkg_query_filter", c.packageQueryFilter)
            .putBoolean("rc_fw_mock", c.firewallSuccessMocking)
            .putBoolean("rc_magisk_mock", c.magiskEnvMocking)
            .putBoolean("rc_busybox_sim", c.busyBoxSimulation)
            .putBoolean("rc_dhizuku", c.dhizukuModeEnabled)
            .putBoolean("rc_cloaking", c.appCloakingShield)
            .putString("rc_hidden_pkgs", c.hiddenPackagesCsv)
            .putBoolean("rc_auto_hide_fg", c.autoHideWhileForegrounded)
            .putBoolean("rc_do_freeze", c.freezeWithDeviceOwner)
            .putBoolean("rc_screen_lockdown", c.screenCaptureLockdown)
            .putBoolean("rc_usb_lockdown", c.usbDataLockdown)
            .apply()

        ModuleSettings.setDhizukuEnabled(c.dhizukuModeEnabled)
    }

    fun loadExperimental(context: Context): ExperimentalConfig {
        val p = prefs(context)
        return ExperimentalConfig(
            appIconCustomization = p.getBoolean("ex_app_icon", false),
            deviceControlHomeCard = p.getBoolean("ex_dev_ctrl_card", false),
            fullColourSchemes = p.getBoolean("ex_full_colour", false),
            materialScreenTransitions = p.getBoolean("ex_transitions", true),
            expressiveControlsPreview = p.getBoolean("ex_expressive", true),
            editSettingsLayout = p.getBoolean("ex_edit_layout", false),
            switchesMatchIconColour = p.getBoolean("ex_switch_icon_color", false),
            greyscaleOffIcons = p.getBoolean("ex_greyscale_off", false),
            quickCardMoves = p.getBoolean("ex_quick_card_moves", false),
            dhizukuLimitedMode = p.getBoolean("ex_dhizuku_limited", false),
            compactHomeCards = p.getBoolean("ex_compact_home", false),
            switchRowDesign = SwitchRowDesign.fromKey(p.getString("ex_switch_design", null)),
            navBarCorners = NavBarCorners.fromKey(p.getString("ex_nav_corners", null)),
            searchAndFiltersBottom = p.getBoolean("ex_search_bottom", false),
            dockStyle = DockStyle.fromKey(p.getString("ex_dock_style", null)),
            displayTunerEnabled = p.getBoolean("ex_display_tuner", false),
            windowTunerEnabled = p.getBoolean("ex_window_tuner", false),
            systemThemingBridgeEnabled = p.getBoolean("ex_rro_bridge", false)
        )
    }

    fun saveExperimental(context: Context, c: ExperimentalConfig) {
        prefs(context).edit()
            .putBoolean("ex_app_icon", c.appIconCustomization)
            .putBoolean("ex_dev_ctrl_card", c.deviceControlHomeCard)
            .putBoolean("ex_full_colour", c.fullColourSchemes)
            .putBoolean("ex_transitions", c.materialScreenTransitions)
            .putBoolean("ex_expressive", c.expressiveControlsPreview)
            .putBoolean("ex_edit_layout", c.editSettingsLayout)
            .putBoolean("ex_switch_icon_color", c.switchesMatchIconColour)
            .putBoolean("ex_greyscale_off", c.greyscaleOffIcons)
            .putBoolean("ex_quick_card_moves", c.quickCardMoves)
            .putBoolean("ex_dhizuku_limited", c.dhizukuLimitedMode)
            .putBoolean("ex_compact_home", c.compactHomeCards)
            .putString("ex_switch_design", c.switchRowDesign.key)
            .putString("ex_nav_corners", c.navBarCorners.key)
            .putBoolean("ex_search_bottom", c.searchAndFiltersBottom)
            .putString("ex_dock_style", c.dockStyle.key)
            .putBoolean("ex_display_tuner", c.displayTunerEnabled)
            .putBoolean("ex_window_tuner", c.windowTunerEnabled)
            .putBoolean("ex_rro_bridge", c.systemThemingBridgeEnabled)
            .apply()
    }
}
