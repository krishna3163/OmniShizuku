package moe.shizuku.manager.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration

/**
 * Width size class matching Material 3 breakpoints (600dp / 840dp).
 */
enum class WindowWidthSizeClass {
    Compact,
    Medium,
    Expanded
}

/**
 * Navigation item for adaptive navigation.
 */
data class AdaptiveNavItem(
    val title: String,
    val icon: ImageVector,
    val route: String,
    val alwaysShow: Boolean = false
)

/**
 * Width size class of the current window, using the Material 3 breakpoints (600dp / 840dp).
 */
@Composable
fun rememberWindowWidthSizeClass(): WindowWidthSizeClass {
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    return remember(screenWidthDp) {
        when {
            screenWidthDp >= 840 -> WindowWidthSizeClass.Expanded
            screenWidthDp >= 600 -> WindowWidthSizeClass.Medium
            else -> WindowWidthSizeClass.Compact
        }
    }
}
