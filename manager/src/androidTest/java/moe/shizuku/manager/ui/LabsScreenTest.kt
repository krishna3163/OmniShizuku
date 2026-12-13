package moe.shizuku.manager.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.screen.LabsScreen
import org.junit.Rule
import org.junit.Test

class LabsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun searchFiltersLabsAndClearRestoresCatalogue() {
        composeRule.setContent {
            MaterialTheme {
                LabsScreen(bottomPadding = 0.dp, onOpenDetail = {})
            }
        }

        composeRule.onNodeWithText("Search tools").performTextReplacement("audio")
        composeRule.onNodeWithText("Audio Stream Master").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Clear search").performClick()
        composeRule.onNodeWithText("Search tools").performTextReplacement("display")
        composeRule.onNodeWithText("Display").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun selectingLabInvokesDetailCallback() {
        var selected: Detail? = null
        composeRule.setContent {
            MaterialTheme {
                LabsScreen(bottomPadding = 0.dp, onOpenDetail = { selected = it })
            }
        }

        composeRule.onNodeWithText("Search tools").performTextReplacement("audio")
        composeRule.onNodeWithText("Audio Stream Master").performScrollTo().performClick()

        assert(selected == Detail.AUDIO_MASTER)
    }
}
