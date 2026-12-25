package moe.shizuku.manager.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.layout
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.components.navigation.OmniAdaptiveNavigationScaffoldV2
import moe.shizuku.manager.ui.components.navigation.OmniNavDestination
import moe.shizuku.manager.ui.components.navigation.OmniWindowTier
import moe.shizuku.manager.ui.theme.LocalTelevision
import org.junit.Rule
import org.junit.Test

class AdaptiveNavigationUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val destinations = listOf(
        OmniNavDestination("home", "Home") { Icon(Icons.Default.Home, contentDescription = "Home") },
        OmniNavDestination("settings", "Settings") { Icon(Icons.Default.Settings, contentDescription = "Settings") }
    )

    @Test
    fun tabletExpandedWidth_showsExpandedTierAndAllDestinations() {
        composeRule.setContent {
            CompositionLocalProvider(LocalTelevision provides false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layout { measurable, constraints ->
                            val targetWidth = 1024.dp.roundToPx()
                            val placeable = measurable.measure(
                                constraints.copy(minWidth = targetWidth, maxWidth = targetWidth)
                            )
                            layout(constraints.maxWidth, placeable.height) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                ) {
                    OmniAdaptiveNavigationScaffoldV2(
                        destinations = destinations,
                        selectedId = "home",
                        onSelect = {}
                    ) { _, tier ->
                        Text("Tier:${tier.name}")
                    }
                }
            }
        }
        composeRule.onNodeWithText("Tier:${OmniWindowTier.EXPANDED.name}").assertExists()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
    }

    @Test
    fun televisionMode_showsTelevisionTierWithRail() {
        composeRule.setContent {
            CompositionLocalProvider(LocalTelevision provides true) {
                Box(modifier = Modifier.width(960.dp).fillMaxSize()) {
                    OmniAdaptiveNavigationScaffoldV2(
                        destinations = destinations,
                        selectedId = "home",
                        onSelect = {}
                    ) { _, tier ->
                        Text("Tier:${tier.name}")
                    }
                }
            }
        }
        composeRule.onNodeWithText("Tier:${OmniWindowTier.TELEVISION.name}").assertIsDisplayed()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
    }
}
