package moe.shizuku.manager.labs.assistant

import moe.shizuku.manager.feature.plugin.LabPlugin
import moe.shizuku.manager.module.AdbModule
import moe.shizuku.manager.settings.SettingsSection
import moe.shizuku.manager.ui.Detail

/**
 * Centralized settings catalog indexing real, existing screens and settings across OmniShizuku.
 * Every entry maps to a verified destination in [HomeActivity], [DetailHost], or [SettingsScreen].
 */
object SettingsCatalog {

    const val CATALOG_VERSION = 1

    val suggestedQueries: List<String> = listOf(
        "How do I enable dark mode?",
        "Find Shizuku connection settings",
        "Disable automatic updates",
        "Where can I manage installed plugins?",
        "Show battery optimization settings",
        "How can I configure ADB?",
        "Find notification settings",
        "How do I change the app theme?"
    )

    fun buildEntries(
        installedModules: List<AdbModule> = emptyList(),
        installedPlugins: List<LabPlugin> = emptyList()
    ): List<AssistantSettingEntry> {
        val list = ArrayList<AssistantSettingEntry>(baseEntries.size + installedModules.size + installedPlugins.size)
        list.addAll(baseEntries)

        installedModules.forEach { module ->
            list.add(
                AssistantSettingEntry(
                    id = "module:${module.id}",
                    title = "Module: ${module.name}",
                    description = module.description?.ifBlank { "Installed ADB / root module (${module.version})" } ?: "Installed ADB / root module (${module.version})",
                    category = AssistantCategory.MODULES,
                    keywords = listOf("module", module.id, module.name, "adb", "magisk", "kernelsu"),
                    aliases = listOf("open module ${module.name}", "configure ${module.name}"),
                    destination = AssistantDestination.OpenTab(1),
                    availabilityCondition = "Installed module"
                )
            )
        }

        installedPlugins.filter { it.installed }.forEach { plugin ->
            list.add(
                AssistantSettingEntry(
                    id = "plugin:${plugin.id}",
                    title = "Plugin: ${plugin.name}",
                    description = plugin.description.ifBlank { "Installed OmniShizuku Labs plugin" },
                    category = AssistantCategory.INSTALLED_PLUGINS,
                    keywords = listOf("plugin", plugin.id, plugin.name, "labs", "installed"),
                    aliases = listOf("open plugin ${plugin.name}", "manage ${plugin.name}"),
                    destination = AssistantDestination.OpenTab(2),
                    availabilityCondition = if (plugin.enabled) "Installed & enabled" else "Installed (disabled)"
                )
            )
        }

        return list
    }

    val baseEntries: List<AssistantSettingEntry> = listOf(
        // --- General Settings ---
        AssistantSettingEntry(
            id = "general:application",
            title = "General & Startup Settings",
            description = "Configure app language, startup on boot, ADB boot start, and core application behavior.",
            category = AssistantCategory.GENERAL,
            keywords = listOf("general", "application", "startup", "boot", "language", "locale", "start on boot"),
            aliases = listOf(
                "change app language",
                "start shizuku on boot",
                "general settings",
                "application preferences"
            ),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.APPLICATION),
            troubleshooting = "Root boot start requires Magisk or KernelSU; ADB boot start requires wireless debugging."
        ),
        AssistantSettingEntry(
            id = "general:updates",
            title = "App Updates & Auto-Update",
            description = "Manage automatic update checks, release channels, and app update preferences.",
            category = AssistantCategory.GENERAL,
            keywords = listOf("update", "updates", "automatic", "auto update", "check", "channel", "beta", "stable"),
            aliases = listOf(
                "disable automatic updates",
                "turn off auto update",
                "check for updates",
                "enable beta updates"
            ),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.UPDATES)
        ),
        AssistantSettingEntry(
            id = "general:security",
            title = "Security & App Lock",
            description = "Protect OmniShizuku and sensitive actions with biometric or device credential authentication.",
            category = AssistantCategory.GENERAL,
            keywords = listOf("security", "lock", "biometric", "fingerprint", "pin", "auth", "protection"),
            aliases = listOf("lock app with fingerprint", "enable biometric lock", "security settings"),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.SECURITY)
        ),
        AssistantSettingEntry(
            id = "general:automation",
            title = "Automation, Tasker & Intents",
            description = "Configure Tasker / MacroDroid integration, automation intents, and connector triggers.",
            category = AssistantCategory.GENERAL,
            keywords = listOf("automation", "tasker", "macrodroid", "intent", "connector", "trigger"),
            aliases = listOf("tasker settings", "enable automation", "configure intents"),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.AUTOMATION)
        ),
        AssistantSettingEntry(
            id = "general:search_settings",
            title = "Universal Search Engine Settings",
            description = "Choose and manage the search engine used by the global search sheet.",
            category = AssistantCategory.GENERAL,
            keywords = listOf("search", "universal search", "engine", "ai search", "model"),
            aliases = listOf("configure search engine", "change search model"),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.SEARCH)
        ),
        AssistantSettingEntry(
            id = "general:ai_providers",
            title = "AI Providers & Comput Agent",
            description = "Configure AI providers, local models, safety mode, and agent step limits.",
            category = AssistantCategory.GENERAL,
            keywords = listOf("ai", "comput", "agent", "provider", "model", "llm", "safety"),
            aliases = listOf("configure ai provider", "comput settings", "ai explain"),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.AI)
        ),

        // --- Appearance & Themes ---
        AssistantSettingEntry(
            id = "appearance:dark_mode",
            title = "Appearance & Dark Mode",
            description = "Switch between Light, Dark, System Default, and AMOLED pure black night theme.",
            category = AssistantCategory.APPEARANCE,
            keywords = listOf("dark mode", "night mode", "light mode", "amoled", "black theme", "appearance"),
            aliases = listOf(
                "how do i enable dark mode",
                "turn on dark theme",
                "enable amoled black mode",
                "switch to light mode"
            ),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.APPEARANCE)
        ),
        AssistantSettingEntry(
            id = "appearance:theme_studio",
            title = "Theme Studio & Material You Colors",
            description = "Customize seed colors, dynamic Material You, palette styles, corner radius, and font scale.",
            category = AssistantCategory.APPEARANCE,
            keywords = listOf("theme", "color", "palette", "material you", "accent", "yellow", "seed", "font", "corner"),
            aliases = listOf(
                "how do i change the app theme",
                "customize app colors",
                "change accent color",
                "material you dynamic color"
            ),
            destination = AssistantDestination.OpenDetail(Detail.THEME_SETTINGS)
        ),
        AssistantSettingEntry(
            id = "appearance:theme_patcher",
            title = "System Theme Patcher",
            description = "Apply system-level theme overlays and custom UI color patches via Shizuku.",
            category = AssistantCategory.APPEARANCE,
            keywords = listOf("theme patcher", "overlay", "system theme", "patch", "colors"),
            aliases = listOf("patch system theme", "theme overlay"),
            destination = AssistantDestination.OpenDetail(Detail.THEME_PATCHER),
            requiredPermissions = listOf("Shizuku / Root")
        ),
        AssistantSettingEntry(
            id = "appearance:force_dark",
            title = "Force Dark Mode Per-App",
            description = "Override individual apps to use dark mode even if they do not support it natively.",
            category = AssistantCategory.APPEARANCE,
            keywords = listOf("force dark", "dark", "per app", "override", "night"),
            aliases = listOf("force dark mode on apps", "dark mode for specific apps"),
            destination = AssistantDestination.OpenDetail(Detail.FORCE_DARK),
            requiredPermissions = listOf("Shizuku / Root")
        ),

        // --- Shizuku ---
        AssistantSettingEntry(
            id = "shizuku:home_status",
            title = "Shizuku Service & Connection Status",
            description = "View Shizuku binder status, start or stop the service, and authorize connected apps.",
            category = AssistantCategory.SHIZUKU,
            keywords = listOf("shizuku", "connection", "service", "start", "stop", "status", "binder", "home"),
            aliases = listOf(
                "find shizuku connection settings",
                "start shizuku service",
                "check shizuku status",
                "is shizuku running"
            ),
            destination = AssistantDestination.OpenTab(0),
            troubleshooting = "If Shizuku stops unexpectedly, enable Watchdog and disable battery optimization."
        ),
        AssistantSettingEntry(
            id = "shizuku:authorized_apps",
            title = "Authorized Apps & Permissions",
            description = "Manage which installed apps are allowed to use Shizuku privileged APIs.",
            category = AssistantCategory.SHIZUKU,
            keywords = listOf("authorized", "apps", "permissions", "grant", "revoke", "shizuku access"),
            aliases = listOf("manage shizuku apps", "revoke app permission", "grant shizuku access"),
            destination = AssistantDestination.OpenAppManagement
        ),
        AssistantSettingEntry(
            id = "shizuku:starter",
            title = "Shizuku Starter & Recovery",
            description = "Launch the Shizuku starter to initialize the service via root or wireless ADB.",
            category = AssistantCategory.SHIZUKU,
            keywords = listOf("starter", "start", "launch", "bootstrap", "recover"),
            aliases = listOf("run shizuku starter", "restart shizuku"),
            destination = AssistantDestination.OpenStarter
        ),
        AssistantSettingEntry(
            id = "shizuku:multi_device",
            title = "Multi-Device Shizuku",
            description = "Connect and manage Shizuku instances across multiple devices over the network.",
            category = AssistantCategory.SHIZUKU,
            keywords = listOf("multi device", "remote", "network", "lan", "devices"),
            aliases = listOf("connect another device", "remote shizuku"),
            destination = AssistantDestination.OpenDetail(Detail.MULTI_DEVICE_SHIZUKU),
            requiredPermissions = listOf("Local Network / Wi-Fi")
        ),
        AssistantSettingEntry(
            id = "shizuku:device_owner",
            title = "Device Owner & Dhizuku Mode",
            description = "Configure Dhizuku / Device Owner mode, delegation, and ownership transfer.",
            category = AssistantCategory.SHIZUKU,
            keywords = listOf("dhizuku", "device owner", "dpc", "delegation", "transfer", "admin"),
            aliases = listOf("enable dhizuku", "device owner settings"),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.DEVICE_OWNER)
        ),

        // --- ADB ---
        AssistantSettingEntry(
            id = "adb:wireless_tcp",
            title = "ADB & Wireless TCP Mode (Port 5555)",
            description = "Configure wireless ADB pairing, TCP/IP port 5555 persistence, and Wi-Fi reassertion.",
            category = AssistantCategory.ADB,
            keywords = listOf("adb", "wireless", "tcp", "5555", "wifi", "pairing", "debug", "reassert"),
            aliases = listOf(
                "how can i configure adb",
                "enable wireless adb",
                "adb tcp mode 5555",
                "pair wireless debugging"
            ),
            destination = AssistantDestination.OpenTab(0),
            availabilityCondition = "Wireless Debugging requires Android 11+ (API 30+)",
            troubleshooting = "Ensure Wireless Debugging is enabled in Developer Options and you are on a Wi-Fi network."
        ),
        AssistantSettingEntry(
            id = "adb:hide_usb_debugging",
            title = "Hide USB Debugging",
            description = "Mask USB debugging status from selected apps that check developer flags.",
            category = AssistantCategory.ADB,
            keywords = listOf("hide", "usb", "debugging", "adb", "mask", "detection", "banking"),
            aliases = listOf("hide usb debugging from apps", "bypass usb debugging check"),
            destination = AssistantDestination.OpenDetail(Detail.HIDE_USB_DEBUGGING),
            requiredPermissions = listOf("Shizuku / WRITE_SECURE_SETTINGS")
        ),
        AssistantSettingEntry(
            id = "adb:hide_wireless_debugging",
            title = "Hide Wireless Debugging",
            description = "Hide active wireless ADB debugging indicators from apps.",
            category = AssistantCategory.ADB,
            keywords = listOf("hide", "wireless", "debugging", "adb", "wifi", "mask"),
            aliases = listOf("hide wireless adb", "bypass wireless debugging check"),
            destination = AssistantDestination.OpenDetail(Detail.HIDE_WIRELESS_DEBUGGING),
            requiredPermissions = listOf("Shizuku / WRITE_SECURE_SETTINGS")
        ),
        AssistantSettingEntry(
            id = "adb:local_shell",
            title = "Interactive ADB Shell & Console",
            description = "Run ADB or root shell commands directly with command history and library snippets.",
            category = AssistantCategory.ADB,
            keywords = listOf("shell", "adb shell", "console", "command", "terminal", "rish"),
            aliases = listOf("open adb shell", "run shell command", "open terminal"),
            destination = AssistantDestination.OpenTab(3),
            requiredPermissions = listOf("Shizuku / Root")
        ),

        // --- KernelSU ---
        AssistantSettingEntry(
            id = "kernelsu:dfroot",
            title = "KernelSU & Root Environment (DFRoot)",
            description = "Inspect KernelSU / su root availability, UID status, and root privilege diagnostics.",
            category = AssistantCategory.KERNELSU,
            keywords = listOf("kernelsu", "ksu", "root", "dfroot", "su", "uid", "privilege"),
            aliases = listOf("check kernelsu status", "kernelsu root settings", "verify root access"),
            destination = AssistantDestination.OpenDetail(Detail.DFROOT),
            availabilityCondition = "Requires Root (KernelSU or Magisk)",
            troubleshooting = "If KernelSU is not detected, grant root permission to OmniShizuku in the KernelSU Manager app."
        ),

        // --- Magisk ---
        AssistantSettingEntry(
            id = "magisk:root_modules",
            title = "Magisk Root & Start on Boot",
            description = "Configure root-based Shizuku startup on boot and Magisk/su module compatibility.",
            category = AssistantCategory.MAGISK,
            keywords = listOf("magisk", "root", "su", "boot", "zygisk", "superuser"),
            aliases = listOf("magisk settings", "start with magisk root", "magisk boot"),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.APPLICATION),
            availabilityCondition = "Requires Magisk / su root",
            troubleshooting = "Ensure OmniShizuku is granted Superuser access in Magisk Manager."
        ),

        // --- Modules ---
        AssistantSettingEntry(
            id = "modules:tab",
            title = "ADB & Shizuku Modules",
            description = "Browse, install from ZIP, enable, disable, and manage ADB modules and scripts.",
            category = AssistantCategory.MODULES,
            keywords = listOf("modules", "zip", "adb modules", "scripts", "install module", "webui"),
            aliases = listOf("manage modules", "install module zip", "open modules tab"),
            destination = AssistantDestination.OpenTab(1)
        ),
        AssistantSettingEntry(
            id = "modules:settings",
            title = "Module Execution & Access Settings",
            description = "Configure module access mode, custom permissions, background actions, and WebUI recommendations.",
            category = AssistantCategory.MODULES,
            keywords = listOf("module settings", "access mode", "background", "webui", "permissions"),
            aliases = listOf("configure module permissions", "allow module background actions"),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.MODULES)
        ),

        // --- Plugin Store ---
        AssistantSettingEntry(
            id = "plugin_store:labs_store",
            title = "OmniShizuku Labs Plugin Store",
            description = "Discover, verify, download, and install companion plugins and extensions.",
            category = AssistantCategory.PLUGIN_STORE,
            keywords = listOf("plugin store", "store", "download plugins", "catalog", "install plugin", "github"),
            aliases = listOf("open plugin store", "browse plugins", "download new plugins"),
            destination = AssistantDestination.OpenDetail(Detail.LABS_STORE)
        ),

        // --- Installed Plugins ---
        AssistantSettingEntry(
            id = "installed_plugins:labs_hub",
            title = "Installed Plugins & Labs Hub",
            description = "View, launch, update, or uninstall installed Labs plugins and custom services.",
            category = AssistantCategory.INSTALLED_PLUGINS,
            keywords = listOf("installed plugins", "manage plugins", "plugins", "uninstall plugin", "labs"),
            aliases = listOf(
                "where can i manage installed plugins",
                "show installed plugins",
                "remove plugin"
            ),
            destination = AssistantDestination.OpenTab(2)
        ),
    ) + (if (moe.shizuku.manager.BuildConfig.DOLPHY_INCLUDED) {
        listOf(
            AssistantSettingEntry(
                id = "installed_plugins:dolphy",
                title = "Dolphy Hardware & Companion Plugins",
                description = "Manage Dolphy hardware plugins (BLE, NFC, IR, companion tools).",
                category = AssistantCategory.INSTALLED_PLUGINS,
                keywords = listOf("dolphy", "hardware", "ble", "nfc", "ir", "companion", "plugins"),
                aliases = listOf("open dolphy plugins", "hardware plugins"),
                destination = AssistantDestination.OpenDetail(Detail.DOLPHY)
            )
        )
    } else {
        emptyList()
    }) + listOf(
        // --- Notifications ---
        AssistantSettingEntry(
            id = "notifications:watchdog_alerts",
            title = "Service Death & Recovery Notifications",
            description = "Configure Watchdog alerts, service death notifications, and recovery notifications.",
            category = AssistantCategory.NOTIFICATIONS,
            keywords = listOf("notification", "notifications", "alert", "watchdog", "service death", "recovery"),
            aliases = listOf(
                "find notification settings",
                "turn off shizuku notifications",
                "service death alert",
                "watchdog notifications"
            ),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.EXTRAS),
            requiredPermissions = listOf("POST_NOTIFICATIONS (Android 13+)"),
            troubleshooting = "If notifications don't appear, check Android system notification settings for OmniShizuku."
        ),
        AssistantSettingEntry(
            id = "notifications:auto_dnd",
            title = "Auto Do Not Disturb (DND)",
            description = "Automatically toggle Do Not Disturb based on schedule or app rules.",
            category = AssistantCategory.NOTIFICATIONS,
            keywords = listOf("dnd", "do not disturb", "silent", "notifications", "schedule"),
            aliases = listOf("configure auto dnd", "do not disturb settings"),
            destination = AssistantDestination.OpenDetail(Detail.AUTODND)
        ),

        // --- Storage ---
        AssistantSettingEntry(
            id = "storage:files_manager",
            title = "Privileged File Manager & Storage",
            description = "Browse protected Android/data, Android/obb, and system storage via Shizuku.",
            category = AssistantCategory.STORAGE,
            keywords = listOf("storage", "files", "file manager", "android/data", "obb", "folder"),
            aliases = listOf("open file manager", "browse android data", "manage storage"),
            destination = AssistantDestination.OpenDetail(Detail.FILES),
            requiredPermissions = listOf("Shizuku / Root")
        ),
        AssistantSettingEntry(
            id = "storage:apk_installer",
            title = "Privileged APK Installer",
            description = "Install APK and split-APK packages directly using Shizuku.",
            category = AssistantCategory.STORAGE,
            keywords = listOf("install", "apk", "installer", "package", "split apk"),
            aliases = listOf("install apk", "open installer"),
            destination = AssistantDestination.OpenDetail(Detail.INSTALL),
            requiredPermissions = listOf("Shizuku / Root")
        ),

        // --- Backup & Restore ---
        AssistantSettingEntry(
            id = "backup:backup_restore",
            title = "Backup & Restore Settings",
            description = "Export or import OmniShizuku configuration, preferences, and plugin backups as a ZIP archive.",
            category = AssistantCategory.BACKUP_RESTORE,
            keywords = listOf("backup", "restore", "export", "import", "zip", "migrate", "save settings"),
            aliases = listOf(
                "backup settings",
                "restore configuration",
                "export app data",
                "import backup"
            ),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.BACKUPS)
        ),

        // --- Developer Options ---
        AssistantSettingEntry(
            id = "dev:hide_developer_options",
            title = "Hide Developer Options",
            description = "Conceal Android Developer Options status from apps that refuse to run when enabled.",
            category = AssistantCategory.DEVELOPER_OPTIONS,
            keywords = listOf("developer options", "hide developer", "dev options", "bypass"),
            aliases = listOf("hide developer options", "bypass developer mode check"),
            destination = AssistantDestination.OpenDetail(Detail.HIDE_DEVELOPER_OPTIONS),
            requiredPermissions = listOf("Shizuku / WRITE_SECURE_SETTINGS")
        ),
        AssistantSettingEntry(
            id = "dev:hidden_api",
            title = "Hidden API Explorer",
            description = "Inspect and test Android hidden APIs and system service methods.",
            category = AssistantCategory.DEVELOPER_OPTIONS,
            keywords = listOf("hidden api", "reflection", "system api", "developer", "explorer"),
            aliases = listOf("explore hidden apis", "hidden api bypass"),
            destination = AssistantDestination.OpenDetail(Detail.HIDDEN_API)
        ),
        AssistantSettingEntry(
            id = "dev:stealth_apk",
            title = "Stealth APK & Compatibility Stubs",
            description = "Generate disguised Stealth APKs or manage compatibility stub packages.",
            category = AssistantCategory.DEVELOPER_OPTIONS,
            keywords = listOf("stealth", "apk", "stub", "compatibility", "hide app", "disguise"),
            aliases = listOf("create stealth apk", "compatibility stubs"),
            destination = AssistantDestination.OpenDetail(Detail.STEALTH)
        ),
        AssistantSettingEntry(
            id = "dev:extras",
            title = "Experimental & Developer Extras",
            description = "Verbose logging, service state haptics, uptime display, keep screen on, and shake to report.",
            category = AssistantCategory.DEVELOPER_OPTIONS,
            keywords = listOf("extras", "experimental", "verbose", "haptics", "uptime", "shake", "developer"),
            aliases = listOf("enable verbose logging", "experimental settings", "developer extras"),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.EXTRAS)
        ),

        // --- Labs ---
        AssistantSettingEntry(
            id = "labs:battery_center",
            title = "Battery Center & Optimization",
            description = "Monitor battery health, configure charge limits, charging modes, and battery optimization.",
            category = AssistantCategory.LABS,
            keywords = listOf("battery", "optimization", "charge limit", "power", "charging", "doze"),
            aliases = listOf(
                "show battery optimization settings",
                "battery settings",
                "charge limit",
                "battery health"
            ),
            destination = AssistantDestination.OpenDetail(Detail.BATTERY_CENTER)
        ),
        AssistantSettingEntry(
            id = "labs:enforce_doze",
            title = "EnforceDoze",
            description = "Aggressively enter Android Doze mode after screen off to save standby battery.",
            category = AssistantCategory.LABS,
            keywords = listOf("doze", "enforce doze", "battery", "standby", "idle", "sleep"),
            aliases = listOf("enable enforce doze", "deep sleep battery"),
            destination = AssistantDestination.OpenDetail(Detail.ENFORCE_DOZE),
            requiredPermissions = listOf("Shizuku / DUMP + WRITE_SECURE_SETTINGS")
        ),
        AssistantSettingEntry(
            id = "labs:freezer",
            title = "App Freezer",
            description = "Freeze and defrost background apps without uninstalling them.",
            category = AssistantCategory.LABS,
            keywords = listOf("freeze", "freezer", "disable app", "hibernate", "background"),
            aliases = listOf("freeze apps", "app freezer"),
            destination = AssistantDestination.OpenDetail(Detail.FREEZER),
            requiredPermissions = listOf("Shizuku / Root")
        ),
        AssistantSettingEntry(
            id = "labs:debloater",
            title = "Universal App Debloater",
            description = "Safely disable or uninstall system bloatware using the UAD database.",
            category = AssistantCategory.LABS,
            keywords = listOf("debloat", "debloater", "bloatware", "system apps", "uninstall"),
            aliases = listOf("remove bloatware", "debloat system apps"),
            destination = AssistantDestination.OpenDetail(Detail.DEBLOATER),
            requiredPermissions = listOf("Shizuku / Root")
        ),
        AssistantSettingEntry(
            id = "labs:shizuwall",
            title = "ShizuWall Firewall",
            description = "Block per-app network and internet access without root VPN.",
            category = AssistantCategory.LABS,
            keywords = listOf("firewall", "shizuwall", "network", "block internet", "iptables"),
            aliases = listOf("block app internet", "open firewall"),
            destination = AssistantDestination.OpenDetail(Detail.SHIZUWALL),
            requiredPermissions = listOf("Shizuku / Root")
        ),
        AssistantSettingEntry(
            id = "labs:private_dns",
            title = "Private DNS Manager",
            description = "Switch Private DNS providers (AdGuard, Cloudflare, Quad9, custom) with one tap.",
            category = AssistantCategory.LABS,
            keywords = listOf("dns", "private dns", "adguard", "cloudflare", "quad9", "adblock"),
            aliases = listOf("configure private dns", "change dns"),
            destination = AssistantDestination.OpenDetail(Detail.PRIVATE_DNS),
            requiredPermissions = listOf("Shizuku / WRITE_SECURE_SETTINGS")
        ),
        AssistantSettingEntry(
            id = "labs:quick_tiles",
            title = "Quick Settings Tiles",
            description = "Add and customize Android Quick Settings tiles for Labs tools, Private DNS, and ADB.",
            category = AssistantCategory.LABS,
            keywords = listOf("quick tiles", "qs", "quick settings", "tile", "shortcut"),
            aliases = listOf("add quick settings tile", "configure qs tiles"),
            destination = AssistantDestination.OpenDetail(Detail.QUICK_TILES)
        ),
        AssistantSettingEntry(
            id = "labs:systemui_tuner",
            title = "SystemUI Tuner",
            description = "Customize status bar icons, clock seconds, battery percentage, and animation scales.",
            category = AssistantCategory.LABS,
            keywords = listOf("systemui", "tuner", "status bar", "clock", "animation scale", "icons"),
            aliases = listOf("hide status bar icons", "change animation speed", "systemui tuner"),
            destination = AssistantDestination.OpenDetail(Detail.SYSTEMUI_TUNER),
            requiredPermissions = listOf("Shizuku / WRITE_SECURE_SETTINGS")
        ),
        AssistantSettingEntry(
            id = "labs:display",
            title = "Display & Resolution Profiles",
            description = "Adjust screen resolution, DPI density, and refresh rate with automatic rollback safety.",
            category = AssistantCategory.LABS,
            keywords = listOf("display", "resolution", "dpi", "density", "refresh rate", "screen"),
            aliases = listOf("change screen dpi", "change display resolution"),
            destination = AssistantDestination.OpenDetail(Detail.DISPLAY),
            requiredPermissions = listOf("Shizuku / Root")
        ),
        AssistantSettingEntry(
            id = "labs:sound_master",
            title = "SoundMaster DSP & Equalizer",
            description = "System-wide parametric EQ, AutoEQ presets, and audio processing.",
            category = AssistantCategory.LABS,
            keywords = listOf("sound", "audio", "equalizer", "eq", "dsp", "autoeq"),
            aliases = listOf("audio equalizer", "sound settings"),
            destination = AssistantDestination.OpenDetail(Detail.SOUND_MASTER)
        ),
        AssistantSettingEntry(
            id = "labs:hiding_hub",
            title = "Privacy & Hiding Hub",
            description = "Hide developer options, USB/wireless debugging, accessibility services, VPN, and Private DNS.",
            category = AssistantCategory.LABS,
            keywords = listOf("hiding", "privacy", "hide", "accessibility", "vpn", "detection"),
            aliases = listOf("open hiding settings", "hide accessibility service", "hide vpn"),
            destination = AssistantDestination.OpenDetail(Detail.HIDING)
        ),
        AssistantSettingEntry(
            id = "labs:accessibility_manager",
            title = "Accessibility Keep-Alive Manager",
            description = "Manage and keep accessibility services alive across system restarts.",
            category = AssistantCategory.LABS,
            keywords = listOf("accessibility", "keep alive", "service", "a11y"),
            aliases = listOf("accessibility settings", "keep accessibility alive"),
            destination = AssistantDestination.OpenAccessibilityManager
        ),

        // --- About & Diagnostics ---
        AssistantSettingEntry(
            id = "diagnostics:logs",
            title = "Live Logs & Logcat Viewer",
            description = "View real-time application logs, Shizuku service output, and export diagnostic logs.",
            category = AssistantCategory.ABOUT_DIAGNOSTICS,
            keywords = listOf("log", "logs", "logcat", "diagnostics", "debug", "export logs"),
            aliases = listOf("view logs", "open logcat", "diagnostic logs"),
            destination = AssistantDestination.OpenDetail(Detail.LOG)
        ),
        AssistantSettingEntry(
            id = "diagnostics:device_info",
            title = "Device Info & Diagnostics",
            description = "Inspect Android version, ABI, kernel, root/Shizuku status, and hardware details.",
            category = AssistantCategory.ABOUT_DIAGNOSTICS,
            keywords = listOf("device info", "hardware", "kernel", "abi", "diagnostics", "specs"),
            aliases = listOf("check device info", "system specifications"),
            destination = AssistantDestination.OpenDetail(Detail.DEVICE_INFO)
        ),
        AssistantSettingEntry(
            id = "diagnostics:apk_analyzer",
            title = "APK Analyzer",
            description = "Inspect APK manifests, permissions, signatures, and native libraries.",
            category = AssistantCategory.ABOUT_DIAGNOSTICS,
            keywords = listOf("apk analyzer", "manifest", "signature", "permissions", "inspect apk"),
            aliases = listOf("analyze apk file", "inspect apk"),
            destination = AssistantDestination.OpenDetail(Detail.APK_ANALYZER)
        ),
        AssistantSettingEntry(
            id = "diagnostics:about_settings",
            title = "About OmniShizuku & Credits",
            description = "View app version, build channel, GitHub repository, contributors, and licenses.",
            category = AssistantCategory.ABOUT_DIAGNOSTICS,
            keywords = listOf("about", "version", "credits", "contributors", "license", "github"),
            aliases = listOf("about omnishizuku", "check app version", "open about"),
            destination = AssistantDestination.OpenSettingsSection(SettingsSection.ABOUT)
        ),
        AssistantSettingEntry(
            id = "diagnostics:about_activity",
            title = "About Dialog & Build Info",
            description = "Open the About activity with commit hash, build date, and open-source notices.",
            category = AssistantCategory.ABOUT_DIAGNOSTICS,
            keywords = listOf("about", "build", "commit", "open source", "notices"),
            aliases = listOf("build info", "open source licenses"),
            destination = AssistantDestination.OpenAbout
        )
    )
}
