package moe.shizuku.manager.search.indexing

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.HideSource
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Wifi
import moe.shizuku.manager.dolphy.viewmodel.DolphySection
import moe.shizuku.manager.feature.registry.FeatureRegistry
import moe.shizuku.manager.module.AdbModule
import moe.shizuku.manager.search.model.SearchAction
import moe.shizuku.manager.search.model.SearchCategory
import moe.shizuku.manager.search.model.SearchIndex
import moe.shizuku.manager.search.model.SearchableItem
import moe.shizuku.manager.settings.SettingsSection
import moe.shizuku.manager.ui.Detail
import java.util.Locale

object SearchIndexBuilder {
    private const val INDEX_VERSION = 2

    fun buildIndex(
        context: Context,
        modules: List<AdbModule>,
        dolphyEnabled: Boolean,
        selectedTab: Int? = null
    ): SearchIndex {
        val items = mutableListOf<SearchableItem>()
        val actionableItems = buildActionableSettingsItems()
        val existingRoutes = actionableItems.mapNotNull { it.screenRoute?.uppercase(Locale.ROOT) }.toHashSet()
        items.addAll(buildHomeItems())
        items.addAll(actionableItems)
        items.addAll(buildModuleItems(modules))
        items.addAll(buildLabsItems().filterNot { it.screenRoute?.uppercase(Locale.ROOT) in existingRoutes })
        items.addAll(buildConsoleItems())
        items.addAll(buildSettingsItems())
        if (dolphyEnabled) {
            items.addAll(buildDolphyItems())
        }

        val targetCat = when (selectedTab) {
            0 -> SearchCategory.HOME
            1 -> SearchCategory.MODULES
            2 -> SearchCategory.LABS
            3 -> SearchCategory.CONSOLE
            4 -> SearchCategory.SETTINGS
            else -> null
        }
        val ordered = if (targetCat != null) {
            items.sortedByDescending { it.category == targetCat }
        } else items

        return SearchIndex(
            items = ordered,
            version = INDEX_VERSION,
            lastUpdated = System.currentTimeMillis()
        )
    }

    private fun buildHomeItems(): List<SearchableItem> = listOf(
        SearchableItem(
            id = "home:shizuku_start",
            title = "Start Shizuku Service",
            description = "Open Home screen to start Shizuku via ADB, root, or wireless",
            category = SearchCategory.HOME,
            keywords = listOf("shizuku", "start", "adb", "wireless", "service"),
            naturalLanguageQueries = listOf("start shizuku", "enable shizuku", "run shizuku", "turn on shizuku"),
            icon = Icons.Rounded.PlayCircle,
            action = SearchAction.OpenTab(0)
        ),
        SearchableItem(
            id = "home:modules_tab",
            title = "Show Modules & Plugins Tab",
            description = "Browse installed ADB modules and scripts",
            category = SearchCategory.MODULES,
            keywords = listOf("modules", "plugins", "show plugin", "scripts", "magisk"),
            naturalLanguageQueries = listOf("show plugin", "show plugins", "open modules", "manage plugins"),
            icon = Icons.Rounded.Extension,
            action = SearchAction.OpenTab(1)
        ),
        SearchableItem(
            id = "home:system_tab",
            title = "Open Console (Local Shell, Terminal, Shell, Logs)",
            description = "Switch to top-level Console pill navigation",
            category = SearchCategory.CONSOLE,
            keywords = listOf("console", "system", "local shell", "terminal", "shell", "logs", "logcat"),
            naturalLanguageQueries = listOf("open console", "open system tools", "open terminal", "view logs", "run command"),
            icon = Icons.Rounded.Terminal,
            action = SearchAction.OpenTab(3)
        ),
        SearchableItem(
            id = "home:labs_tab",
            title = "Show Labs & Hardware Tools Hub",
            description = "Open Hardware Lab, Optimizer, Installer Lab, Private DNS & Utilities",
            category = SearchCategory.LABS,
            keywords = listOf("labs", "device", "plugin", "plugins", "store", "tools", "show plugin"),
            naturalLanguageQueries = listOf("show plugin", "browse plugins", "install plugin", "open labs", "open tools"),
            icon = Icons.Rounded.Science,
            action = SearchAction.OpenTab(2)
        )
    )

    private fun buildActionableSettingsItems(): List<SearchableItem> = listOf(
        SearchableItem(
            id = "toggle:hide_upgrade_banner",
            title = "Hide Upgrade / Update Button",
            description = "Dismiss or suppress the Home upgrade & update banner card",
            category = SearchCategory.SETTINGS,
            keywords = listOf("hide", "upgrade", "update", "button", "banner", "card", "dismiss", "suppress"),
            naturalLanguageQueries = listOf(
                "hide the upgrade button",
                "hide upgrade banner",
                "dismiss update card",
                "remove update button",
                "turn off upgrade prompt"
            ),
            icon = Icons.Rounded.HideSource,
            action = SearchAction.ToggleSetting("hide_upgrade_banner"),
            settingsKey = "hide_upgrade_banner"
        ),
        SearchableItem(
            id = "toggle:black_night_theme",
            title = "Toggle AMOLED Black Theme",
            description = "Switch pure black AMOLED surface mode for dark theme",
            category = SearchCategory.SETTINGS,
            keywords = listOf("dark", "amoled", "black", "night", "theme", "oled"),
            naturalLanguageQueries = listOf(
                "enable dark mode",
                "turn on pure black theme",
                "amoled night mode",
                "make background black"
            ),
            icon = Icons.Rounded.DarkMode,
            action = SearchAction.ToggleSetting("black_night_theme"),
            settingsKey = "black_night_theme"
        ),
        SearchableItem(
            id = "toggle:classic_nav",
            title = "Toggle Classic Navigation Bar",
            description = "Switch between floating pill navigation bar and classic bottom bar",
            category = SearchCategory.SETTINGS,
            keywords = listOf("navigation", "navbar", "classic", "floating", "bottom bar"),
            naturalLanguageQueries = listOf(
                "change navigation bar",
                "use classic nav",
                "hide floating nav bar",
                "switch bottom navigation"
            ),
            icon = Icons.Rounded.Settings,
            action = SearchAction.ToggleSetting("classic_nav"),
            settingsKey = "classic_nav"
        ),
        SearchableItem(
            id = "toggle:tcp_mode",
            title = "Toggle ADB TCP Mode (Port 5555)",
            description = "Keep wireless ADB port 5555 enabled automatically",
            category = SearchCategory.SETTINGS,
            keywords = listOf("tcp", "5555", "wireless", "adb", "wifi"),
            naturalLanguageQueries = listOf(
                "enable wireless adb",
                "keep tcp mode on",
                "open adb port 5555"
            ),
            icon = Icons.Rounded.Wifi,
            action = SearchAction.ToggleSetting("tcp_mode"),
            settingsKey = "tcp_mode"
        ),
        SearchableItem(
            id = "toggle:crash_reports",
            title = "Toggle Local Crash Capture",
            description = "Capture crash summaries locally for log export",
            category = SearchCategory.SETTINGS,
            keywords = listOf("crash", "logs", "bug", "report", "capture"),
            naturalLanguageQueries = listOf("turn on crash logs", "disable crash reports"),
            icon = Icons.Rounded.Update,
            action = SearchAction.ToggleSetting("crash_reports"),
            settingsKey = "crash_reports"
        ),
        SearchableItem(
            id = "labs:LABS_STORE_ITEM",
            title = "Open Labs Plugin Store",
            description = "Browse, install, update & manage companion plugins and modules",
            category = SearchCategory.LABS,
            keywords = listOf("plugin", "plugins", "store", "companion", "download", "install", "show plugin"),
            naturalLanguageQueries = listOf(
                "show plugin",
                "download plugins",
                "install companion apps",
                "open plugin store"
            ),
            icon = Icons.Rounded.AutoAwesome,
            action = SearchAction.OpenScreen,
            screenRoute = Detail.LABS_STORE.name
        ),
        SearchableItem(
            id = "labs:THEME_SETTINGS_ITEM",
            title = "Theme Studio & Material You Colors",
            description = "Customize Material 3 Expressive colors, seed palette & shapes",
            category = SearchCategory.SETTINGS,
            keywords = listOf("theme", "color", "material you", "wallpaper", "palette", "expressive"),
            naturalLanguageQueries = listOf("change app color", "customize theme", "material you dynamic colors"),
            icon = Icons.Rounded.Palette,
            action = SearchAction.OpenScreen,
            screenRoute = Detail.THEME_SETTINGS.name
        ),
        SearchableItem(
            id = "labs:APK_ANALYZER_ITEM",
            title = "APK Analyzer",
            description = "Inspect APK manifest, SDK levels, permissions, native ABIs & DEX count",
            category = SearchCategory.LABS,
            keywords = listOf("apk", "analyzer", "manifest", "dex", "abi", "permissions", "inspect"),
            naturalLanguageQueries = listOf("analyze apk file", "inspect app manifest", "compare two apks"),
            icon = Icons.Rounded.Inventory2,
            action = SearchAction.OpenScreen,
            screenRoute = Detail.APK_ANALYZER.name
        ),
        SearchableItem(
            id = "labs:HIDDEN_API_ITEM",
            title = "Hidden API Explorer",
            description = "Inspect Android hidden system classes, methods & test reflection calls",
            category = SearchCategory.LABS,
            keywords = listOf("hidden", "api", "reflection", "system", "bypass", "method"),
            naturalLanguageQueries = listOf("browse hidden apis", "inspect system methods", "test hidden api"),
            icon = Icons.Rounded.Code,
            action = SearchAction.OpenScreen,
            screenRoute = Detail.HIDDEN_API.name
        )
    )

    private fun buildModuleItems(modules: List<AdbModule>): List<SearchableItem> {
        return modules.map { mod ->
            SearchableItem(
                id = "module:${mod.id}",
                title = mod.name,
                description = "${mod.version ?: "Unknown version"} • ${mod.author ?: "Unknown author"}",
                category = SearchCategory.MODULES,
                keywords = listOf("module", "plugin", "adb", "webui", mod.id),
                naturalLanguageQueries = listOf("open ${mod.name}", "run ${mod.name}", "module ${mod.name}", "show plugin ${mod.name}"),
                icon = Icons.Rounded.Extension,
                action = if (mod.hasWebUi) SearchAction.OpenScreen else SearchAction.OpenTab(1),
                screenRoute = if (mod.hasWebUi) "module_webui" else null,
                settingsKey = mod.id
            )
        }
    }

    private fun buildLabsItems(): List<SearchableItem> {
        return FeatureRegistry.all.map { entry ->
            val detail = entry.detail
            val keywords = entry.searchKeywords + listOf("labs", "tool", "feature")
            val nlq = entry.searchKeywords.map { "open $it" } + listOf("labs ${entry.title.lowercase(Locale.ROOT)}")

            SearchableItem(
                id = "labs:${detail.name}",
                title = entry.title,
                description = entry.searchKeywords.take(6).joinToString(", "),
                category = SearchCategory.LABS,
                keywords = keywords.toList(),
                naturalLanguageQueries = nlq,
                icon = Icons.Rounded.Science,
                action = SearchAction.OpenScreen,
                screenRoute = detail.name
            )
        }
    }

    private fun buildConsoleItems(): List<SearchableItem> {
        val commands = listOf(
            "pm list packages -3" to "List third-party installed packages",
            "dumpsys battery" to "Inspect battery & charging state",
            "dumpsys deviceidle whitelist" to "Show Doze whitelist packages",
            "settings list global" to "List global Android settings",
            "wm density" to "Check or override screen DPI",
            "am force-stop" to "Force stop an app",
            "pm disable-user" to "Disable an app",
            "pm enable" to "Enable an app",
            "cmd appops set" to "Modify AppOps permissions",
            "settings put global" to "Change global setting"
        )

        return commands.map { (cmd, desc) ->
            SearchableItem(
                id = "console:${cmd.hashCode()}",
                title = cmd,
                description = desc,
                category = SearchCategory.CONSOLE,
                keywords = listOf("console", "shell", "command", "terminal", "adb") + cmd.split(" "),
                naturalLanguageQueries = listOf("run $cmd", "execute $cmd", "shell $cmd"),
                icon = Icons.Rounded.Terminal,
                action = SearchAction.RunCommand(cmd),
                shellCommand = cmd
            )
        }
    }

    private fun buildSettingsItems(): List<SearchableItem> {
        return SettingsSection.entries.map { section ->
            val niceName = section.name.replace("_", " ").lowercase(Locale.ROOT)
                .replaceFirstChar { it.uppercase() }
            SearchableItem(
                id = "settings:${section.name}",
                title = "$niceName Settings",
                description = "Jump directly to $niceName settings",
                category = SearchCategory.SETTINGS,
                keywords = listOf("settings", "config", "preference") + section.name.lowercase(Locale.ROOT).split("_"),
                naturalLanguageQueries = buildList {
                    val lower = section.name.lowercase(Locale.ROOT).replace("_", " ")
                    add("open $lower settings")
                    add("change $lower")
                    if (section.name.contains("SEARCH", ignoreCase = true)) {
                        add("download ai search")
                        add("ai search engines")
                    }
                },
                icon = Icons.Rounded.Settings,
                action = SearchAction.OpenScreen,
                screenRoute = "settings_${section.name.lowercase(Locale.ROOT)}",
                settingsKey = section.name
            )
        }
    }

    private fun buildDolphyItems(): List<SearchableItem> {
        val sections = listOf(
            DolphySection.BLUETOOTH to listOf(
                "BLE & Bluetooth Scanner" to "Scan nearby BLE devices & inspect RSSI/services"
            ),
            DolphySection.NFC to listOf(
                "NFC Tools" to "Read & inspect NFC hardware and HCE tags"
            ),
            DolphySection.IR to listOf(
                "IR Remotes & Flipper-IRDB" to "Consumer IR transmitter & on-demand Flipper IRDB packs"
            ),
            DolphySection.NETWORK to listOf(
                "Network & LAN Probe" to "Local IP info, gateway & fast TCP port scanner"
            ),
            DolphySection.QR to listOf(
                "QR Code Generator" to "Generate Wi-Fi, URL & Shizuku command QR codes"
            ),
            DolphySection.PLUGINS to listOf(
                "Dolphy Plugin Store" to "Browse and install Dolphy-app-Plugins packs"
            )
        )

        val items = mutableListOf<SearchableItem>()
        sections.forEach { (section, features) ->
            features.forEachIndexed { index, (title, desc) ->
                val sectionLower = section.name.lowercase(Locale.ROOT)
                items.add(
                    SearchableItem(
                        id = "dolphy:$sectionLower:$index",
                        title = title,
                        description = desc,
                        category = SearchCategory.DOLPHY,
                        keywords = listOf("dolphy", sectionLower) + title.lowercase(Locale.ROOT).split(" "),
                        naturalLanguageQueries = listOf("dolphy $title", "open dolphy $sectionLower"),
                        icon = Icons.Rounded.Memory,
                        action = SearchAction.OpenDolphySection(section.name),
                        dolphySection = section.name
                    )
                )
            }
        }
        return items
    }
}
