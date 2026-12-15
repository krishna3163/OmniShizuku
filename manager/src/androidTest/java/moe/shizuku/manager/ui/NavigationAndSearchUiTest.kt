package moe.shizuku.manager.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import moe.shizuku.manager.ui.compose.ExpressiveFloatingNavigationBar
import moe.shizuku.manager.ui.compose.LocalFloatingNavBarVisible
import moe.shizuku.manager.ui.compose.NavItem
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationAndSearchUiTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun searchButtonStaysVisibleAcrossAllFiveTabs() {
        var selected by mutableIntStateOf(0)
        val navItems = listOf(
            NavItem("Home", Icons.Rounded.Home),
            NavItem("Modules", Icons.Rounded.Apps),
            NavItem("System", Icons.Rounded.Terminal),
            NavItem("Device", Icons.Rounded.Science),
            NavItem("Settings", Icons.Rounded.Settings)
        )
        val visibleState = mutableStateOf(true)

        rule.setContent {
            ShizukuExpressiveTheme {
                CompositionLocalProvider(LocalFloatingNavBarVisible provides visibleState) {
                    ExpressiveFloatingNavigationBar(
                        items = navItems,
                        selectedIndex = selected,
                        onItemSelected = { selected = it },
                        onSearchClick = {},
                        showSearchButton = true
                    )
                }
            }
        }

        for (i in navItems.indices) {
            selected = i
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Search").assertIsDisplayed()
            rule.onNodeWithText(navItems[i].title).assertIsDisplayed()
        }
    }

    @Test
    fun tappingNavigationTabUpdatesSelectedDestination() {
        var selected = 0
        val navItems = listOf(
            NavItem("Home", Icons.Rounded.Home),
            NavItem("Modules", Icons.Rounded.Apps),
            NavItem("System", Icons.Rounded.Terminal),
            NavItem("Device", Icons.Rounded.Science),
            NavItem("Settings", Icons.Rounded.Settings)
        )
        val visibleState = mutableStateOf(true)

        rule.setContent {
            ShizukuExpressiveTheme {
                CompositionLocalProvider(LocalFloatingNavBarVisible provides visibleState) {
                    ExpressiveFloatingNavigationBar(
                        items = navItems,
                        selectedIndex = selected,
                        onItemSelected = { selected = it },
                        onSearchClick = {},
                        showSearchButton = true
                    )
                }
            }
        }

        rule.onNodeWithContentDescription("System").performClick()
        rule.runOnIdle { assert(selected == 2) }
    }
}
