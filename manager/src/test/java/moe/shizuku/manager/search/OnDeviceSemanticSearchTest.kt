package moe.shizuku.manager.search

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.HideSource
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import moe.shizuku.manager.search.model.OnDeviceSemanticSearch
import moe.shizuku.manager.search.model.SearchAction
import moe.shizuku.manager.search.model.SearchCategory
import moe.shizuku.manager.search.model.SearchableItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnDeviceSemanticSearchTest {

    private val sampleItems = listOf(
        SearchableItem(
            id = "toggle:hide_upgrade_banner",
            title = "Hide Upgrade / Update Button",
            description = "Dismiss or suppress the Home upgrade & update banner card",
            category = SearchCategory.SETTINGS,
            keywords = listOf("hide", "upgrade", "update", "button", "banner"),
            naturalLanguageQueries = listOf("hide the upgrade button", "dismiss update card"),
            icon = Icons.Rounded.HideSource,
            action = SearchAction.ToggleSetting("hide_upgrade_banner"),
            settingsKey = "hide_upgrade_banner"
        ),
        SearchableItem(
            id = "labs:LABS_STORE_ITEM",
            title = "Open Labs Plugin Store",
            description = "Browse, install, update & manage companion plugins and modules",
            category = SearchCategory.LABS,
            keywords = listOf("plugin", "plugins", "store", "companion", "show plugin"),
            naturalLanguageQueries = listOf("show plugin", "install companion apps"),
            icon = Icons.Rounded.Science,
            action = SearchAction.OpenScreen,
            screenRoute = "LABS_STORE"
        ),
        SearchableItem(
            id = "toggle:black_night_theme",
            title = "Toggle AMOLED Black Theme",
            description = "Switch pure black AMOLED surface mode for dark theme",
            category = SearchCategory.SETTINGS,
            keywords = listOf("dark", "amoled", "black", "night"),
            naturalLanguageQueries = listOf("enable dark mode"),
            icon = Icons.Rounded.DarkMode,
            action = SearchAction.ToggleSetting("black_night_theme")
        ),
        SearchableItem(
            id = "settings:GENERAL",
            title = "General Settings",
            description = "Core app settings",
            category = SearchCategory.SETTINGS,
            keywords = listOf("settings", "general"),
            naturalLanguageQueries = listOf("open general settings"),
            icon = Icons.Rounded.Settings,
            action = SearchAction.OpenScreen
        )
    )

    @Test
    fun semanticSearch_matchesNaturalLanguageQueriesAccurately() {
        val upgradeResults = OnDeviceSemanticSearch.searchSemantic(
            query = "hide the upgrade button",
            items = sampleItems,
            maxResults = 5,
            intentBoost = true
        )
        assertTrue(upgradeResults.isNotEmpty())
        assertEquals("toggle:hide_upgrade_banner", upgradeResults.first().item.id)

        val pluginResults = OnDeviceSemanticSearch.searchSemantic(
            query = "show plugin",
            items = sampleItems,
            maxResults = 5,
            intentBoost = true
        )
        assertTrue(pluginResults.isNotEmpty())
        assertEquals("labs:LABS_STORE_ITEM", pluginResults.first().item.id)

        val darkSynonyms = OnDeviceSemanticSearch.searchSemantic(
            query = "oled night background",
            items = sampleItems,
            maxResults = 5,
            intentBoost = false
        )
        assertTrue(darkSynonyms.any { it.item.id == "toggle:black_night_theme" })
    }
}
