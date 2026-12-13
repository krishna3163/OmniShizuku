package moe.shizuku.manager.search.indexing

import android.content.Context
import androidx.compose.material.icons.Icons
import moe.shizuku.manager.dolphy.viewmodel.DolphySection
import moe.shizuku.manager.feature.registry.FeatureRegistry
import moe.shizuku.manager.module.AdbModule
import moe.shizuku.manager.search.model.*
import moe.shizuku.manager.settings.SettingsSection
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Terminal
import java.util.Locale

object SearchIndexBuilder {
    private const val INDEX_VERSION = 1

    fun buildIndex(
        context: Context,
        modules: List<AdbModule>,
        dolphyEnabled: Boolean
    ): SearchIndex {
        val items = mutableListOf<SearchableItem>()
        
        // Add Home/Universal items
        items.addAll(buildHomeItems())
        
        // Add ADB Modules
        items.addAll(buildModuleItems(modules))
        
        // Add Labs/Features
        items.addAll(buildLabsItems(context))
        
        // Add Console snippets
        items.addAll(buildConsoleItems())
        
        // Add Settings
        items.addAll(buildSettingsItems())
        
        // Add Dolphy items if enabled
        if (dolphyEnabled) {
            items.addAll(buildDolphyItems())
        }
        
        return SearchIndex(
            items = items,
            version = INDEX_VERSION,
            lastUpdated = System.currentTimeMillis()
        )
    }

    private fun buildHomeItems(): List<SearchableItem> = listOf(
        SearchableItem(
            id = "home:shizuku_start",
            title = "Start Shizuku",
            description = "Start Shizuku service via ADB or wireless",
            category = SearchCategory.HOME,
            keywords = listOf("shizuku", "start", "adb", "wireless", "service"),
            naturalLanguageQueries = listOf("start shizuku", "enable shizuku", "run shizuku"),
            icon = Icons.Rounded.PlayCircle,
            action = SearchAction.OpenScreen,
            screenRoute = "shizuku_start"
        ),
        SearchableItem(
            id = "home:shizuku_stop",
            title = "Stop Shizuku",
            description = "Stop Shizuku service",
            category = SearchCategory.HOME,
            keywords = listOf("shizuku", "stop", "disable", "service"),
            naturalLanguageQueries = listOf("stop shizuku", "disable shizuku"),
            icon = Icons.Rounded.StopCircle,
            action = SearchAction.OpenScreen,
            screenRoute = "shizuku_stop"
        )
    )

    private fun buildModuleItems(modules: List<AdbModule>): List<SearchableItem> {
        return modules.map { mod ->
            SearchableItem(
                id = "module:${mod.id}",
                title = mod.name,
                description = "${mod.version ?: "Unknown version"} • ${mod.author ?: "Unknown author"}",
                category = SearchCategory.MODULES,
                keywords = listOf("module", "adb", "webui", mod.id),
                naturalLanguageQueries = listOf("open ${mod.name}", "run ${mod.name}", "module ${mod.name}"),
                icon = Icons.Rounded.Extension,
                action = SearchAction.OpenScreen,
                screenRoute = "module_webui",
                settingsKey = mod.id
            )
        }
    }

    private fun buildLabsItems(context: Context): List<SearchableItem> {
        return FeatureRegistry.all.map { entry ->
            val detail = entry.detail
            val keywords = entry.searchKeywords + listOf("labs", "tool", "feature")
            val nlq = entry.searchKeywords.map { "open $it" } + listOf("labs ${entry.title.lowercase()}")
            
            SearchableItem(
                id = "labs:${detail.name}",
                title = entry.title,
                description = entry.searchKeywords.take(5).joinToString(", "),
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
            "settings put global" to "Change global setting",
            "settings put secure" to "Change secure setting",
            "settings put system" to "Change system setting"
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
            SearchableItem(
                id = "settings:${section.name}",
                title = section.name.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() },
                description = "Jump to ${section.name.lowercase()} settings",
                category = SearchCategory.SETTINGS,
                keywords = listOf("settings", "config", "preference") + section.name.split("_"),
                naturalLanguageQueries = listOf("open ${section.name.lowercase()} settings", "change ${section.name.lowercase()}"),
                icon = Icons.Rounded.Settings,
                action = SearchAction.OpenScreen,
                screenRoute = "settings_${section.name.lowercase()}",
                settingsKey = section.name
            )
        }
    }

    private fun buildDolphyItems(): List<SearchableItem> {
        val sections = listOf(
            DolphySection.BLUETOOTH to listOf(
                "BLE Spam" to "Spam BLE advertisements with custom payloads",
                "WhisperPair" to "Apple continuity & fast pair spoofing",
                "Bond Spam" to "Bluetooth bonding spam attacks",
                "Audio Stress" to "Bluetooth audio stress testing",
                "Scanner" to "BLE device scanner"
            ),
            DolphySection.NFC to listOf(
                "NFC Tools" to "Read, write, and analyze NFC tags",
                "NFC Emulation" to "Emulate NFC tags (Type 4, etc.)",
                "NFC Trolls" to "NFC pranks and fun tools",
                "Audio Spoofer" to "NFC audio spoofing"
            ),
            DolphySection.IR to listOf(
                "TV Remotes" to "Universal TV remote database (Flipper IRDB)",
                "IR Storm" to "IR flooding and jamming",
                "IR Jammer" to "IR signal jammer",
                "Favorites" to "Saved IR remotes"
            ),
            DolphySection.NETWORK to listOf(
                "LAN Scanner" to "Scan local network devices",
                "Camera Scanner" to "Find IP cameras on network",
                "WiFi Print" to "Print via IPP/Network",
                "Smart TV Cast" to "Cast to Smart TVs"
            ),
            DolphySection.QR to listOf(
                "QR Generator" to "Generate QR codes",
                "QR Scanner" to "Scan QR codes",
                "QR Audio Spoofer" to "QR audio spoofing"
            ),
            DolphySection.PLUGINS to listOf(
                "Plugin Store" to "Browse and install Dolphy plugins",
                "Installed Plugins" to "Manage installed plugins",
                "Plugin Security" to "Plugin permissions and sandbox"
            )
        )

        val items = mutableListOf<SearchableItem>()
        
        sections.forEach { (section, features) ->
            features.forEachIndexed { index, (title, desc) ->
                val sectionLower = section.name.lowercase(Locale.ROOT)
                items.add(SearchableItem(
                    id = "dolphy:$sectionLower:$index",
                    title = title,
                    description = desc,
                    category = SearchCategory.DOLPHY,
                    keywords = listOf("dolphy", sectionLower) + title.lowercase(Locale.ROOT).split(" "),
                    naturalLanguageQueries = listOf("dolphy $title", "open dolphy $sectionLower"),
                    icon = Icons.Rounded.Memory,
                    action = SearchAction.OpenDolphySection(section.name),
                    dolphySection = section.name
                ))
            }
        }
        
        return items
    }
}