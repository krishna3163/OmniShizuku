package moe.shizuku.plugin.debloater

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class UadPluginUiSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun uadRemovalTiersRenderReadableLabels() {
        composeRule.setContent {
            MaterialTheme {
                androidx.compose.material3.Text(UadRemoval.RECOMMENDED.displayName)
            }
        }
        composeRule.onNodeWithText("Recommended").assertIsDisplayed()
    }
}
