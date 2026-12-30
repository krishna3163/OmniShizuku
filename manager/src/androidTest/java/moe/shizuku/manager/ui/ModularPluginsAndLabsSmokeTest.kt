package moe.shizuku.manager.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.feature.plugin.ModularPluginHostScreen
import moe.shizuku.manager.feature.plugin.ModularPluginSpec
import moe.shizuku.manager.ui.screen.LabsScreen
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test

class ModularPluginsAndLabsSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun modularPluginHostScreenDisplaysInstallAndStoreControls() {
        composeRule.setContent {
            MaterialTheme {
                ModularPluginHostScreen(
                    spec = ModularPluginSpec(
                        pluginId = "plugin.debloater",
                        title = "Universal Debloater (UAD)",
                        subtitle = "Standalone plugin test subtitle",
                        sizeNote = "Standalone OmniPluginContract APK",
                        highlights = listOf("Safety-ranked debloat database"),
                        icon = Icons.Outlined.Delete
                    ),
                    bottomPadding = 0.dp,
                    onBack = {},
                    onOpenLabsStore = {}
                )
            }
        }

        composeRule.onNodeWithText("Universal Debloater (UAD)").assertIsDisplayed()
        composeRule.onNodeWithText("Browse All Plugins in Labs Store").assertIsDisplayed()
        composeRule.onNodeWithText("Re-check Installed Plugin").assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun extractedAndBuiltInLabsNavigateToExpectedDetails() {
        var opened: Detail? = null
        composeRule.setContent {
            MaterialTheme {
                LabsScreen(bottomPadding = 0.dp, onOpenDetail = { opened = it })
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("labs_search_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("labs_search_input").performTextReplacement("debloater")
        composeRule.onNodeWithTag("labs_items_list").performScrollToNode(hasText("Universal Debloater (UAD)"))
        composeRule.onNodeWithText("Universal Debloater (UAD)").performClick()
        assert(opened == Detail.DEBLOATER)
    }
}
