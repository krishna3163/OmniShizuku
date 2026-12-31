package moe.shizuku.manager.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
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

        composeRule.onNodeWithTag("labs_search_input").performTextReplacement("audio")
        composeRule.onNodeWithTag("labs_items_list").performScrollToNode(hasText("Audio Stream Master"))
        composeRule.onNodeWithText("Audio Stream Master").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Clear search").performClick()
        composeRule.onNodeWithTag("labs_search_input").performTextReplacement("display")
        composeRule.onNodeWithTag("labs_items_list").performScrollToNode(hasText("Display"))
        composeRule.onNodeWithText("Display").assertIsDisplayed()
    }

    @Test
    fun selectingLabInvokesDetailCallback() {
        var selected: Detail? = null
        composeRule.setContent {
            MaterialTheme {
                LabsScreen(bottomPadding = 0.dp, onOpenDetail = { selected = it })
            }
        }

        composeRule.onNodeWithTag("labs_search_input").performTextReplacement("audio")
        composeRule.onNodeWithTag("labs_items_list").performScrollToNode(hasText("Audio Stream Master"))
        composeRule.onNodeWithText("Audio Stream Master").performClick()

        assert(selected == Detail.AUDIO_MASTER)
    }
}
