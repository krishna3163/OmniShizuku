package moe.shizuku.plugin.wallyou

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class WallYouPluginUiSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun wallYouScreenDisplaysHeaderAndTabs() {
        composeRule.setContent {
            MaterialTheme {
                WallYouScreen(onBack = {}, onOpenSettings = {})
            }
        }
        composeRule.onNodeWithText("WallYou").assertIsDisplayed()
        composeRule.onNodeWithText("Explore").assertIsDisplayed()
        composeRule.onNodeWithText("Favorites (0)").assertIsDisplayed()
    }
}
