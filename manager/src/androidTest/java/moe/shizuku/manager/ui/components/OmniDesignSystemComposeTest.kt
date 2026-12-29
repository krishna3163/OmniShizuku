// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.components.actions.OmniButton
import moe.shizuku.manager.ui.components.actions.OmniIconButton
import moe.shizuku.manager.ui.components.communication.OmniAlert
import moe.shizuku.manager.ui.components.communication.OmniStatusTone
import moe.shizuku.manager.ui.components.containment.OmniCard
import moe.shizuku.manager.ui.components.selection.OmniRadioButton
import moe.shizuku.manager.ui.components.selection.OmniSegmentedControl
import moe.shizuku.manager.ui.gallery.OmniComponentGalleryScreen
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalOmniSemanticColors
import moe.shizuku.manager.ui.theme.OmniDarkSemanticColors
import moe.shizuku.manager.ui.theme.OmniShizukuAmoledColorScheme
import moe.shizuku.manager.ui.theme.OmniShizukuDarkColorScheme
import moe.shizuku.manager.ui.theme.OmniShizukuShapes
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class OmniDesignSystemComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun setOmniContent(amoled: Boolean = false, content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAmoledTheme provides amoled,
                LocalOmniSemanticColors provides OmniDarkSemanticColors
            ) {
                MaterialTheme(
                    colorScheme = if (amoled) OmniShizukuAmoledColorScheme else OmniShizukuDarkColorScheme,
                    shapes = OmniShizukuShapes,
                    content = content
                )
            }
        }
    }

    @Test
    fun omniButtonHandlesClickDisabledAndLoadingStates() {
        var clicks = 0
        // setContent may run only once per test, so the second state is driven by state.
        var loading by mutableStateOf(false)
        setOmniContent {
            OmniButton(
                text = if (loading) "Loading" else "Active",
                onClick = { clicks++ },
                isLoading = loading
            )
        }
        composeRule.onNodeWithText("Active").performClick()
        assertEquals(1, clicks)

        loading = true
        composeRule.waitForIdle()
        val loadingNode = composeRule.onNodeWithText("Loading")
        loadingNode.assertIsNotEnabled()
        val stateDesc = loadingNode.fetchSemanticsNode().config.getOrElse(SemanticsProperties.StateDescription) { "" }
        assertEquals("Loading", stateDesc)
    }

    @Test
    fun omniIconButtonMeetsMinimumTouchTarget() {
        setOmniContent {
            OmniIconButton(icon = Icons.Filled.Settings, contentDescription = "Settings", onClick = {})
        }
        composeRule.onNodeWithContentDescription("Settings")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun omniCardAndSegmentedControlRespectDisabledState() {
        var cardClicks = 0
        var selected = 0
        setOmniContent {
            OmniCard(enabled = false, onClick = { cardClicks++ }) {
                Text("Disabled Card")
            }
            OmniSegmentedControl(
                options = listOf("One", "Two"),
                selectedIndex = selected,
                onSelected = { selected = it },
                enabled = false
            )
        }
        composeRule.onNodeWithText("Disabled Card").performClick()
        composeRule.onNodeWithText("Two").performClick()
        assertEquals(0, cardClicks)
        assertEquals(0, selected)
    }

    @Test
    fun omniRadioButtonTransitionsSelection() {
        var selected by mutableIntStateOf(0)
        setOmniContent {
            OmniRadioButton(selected = selected == 0, onClick = { selected = 0 }, label = "Auto")
            OmniRadioButton(selected = selected == 1, onClick = { selected = 1 }, label = "Manual")
        }
        composeRule.onNodeWithText("Manual").performClick()
        assertEquals(1, selected)
    }

    @Test
    fun omniAlertAndGalleryRenderAcrossThemes() {
        setOmniContent(amoled = true) {
            OmniAlert(title = "Warning", message = "Check port", tone = OmniStatusTone.WARNING)
            OmniComponentGalleryScreen()
        }
        composeRule.onNodeWithText("Component Gallery").assertIsDisplayed()
        composeRule.onNodeWithText("AMOLED").performClick()
        composeRule.onNodeWithText("Light").performClick()
        composeRule.onNodeWithText("Dark").performClick()
    }
}
