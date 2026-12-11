@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi::class
)

package moe.shizuku.manager.ui.compose

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.NavigationSuiteScaffold
import androidx.compose.material3.NavigationSuiteType
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.R
import moe.shizuku.manager.ui.theme.OmniTokens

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
 * Adaptive navigation bar that switches between bottom bar, rail, and side navigation
 * based on the window size class.
 */
@Composable
fun AdaptiveNavigationScaffold(
    items: List<AdaptiveNavItem>,
    selectedRoute: String,
    onItemSelected: (String) -> Unit,
    windowSizeClass: WindowSizeClass,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit
) {
    val windowWidthSizeClass = windowSizeClass.windowWidthSizeClass

    when (windowWidthSizeClass) {
        WindowWidthSizeClass.COMPACT -> {
            // Phone: Bottom navigation bar
            BottomNavScaffold(
                items = items,
                selectedRoute = selectedRoute,
                onItemSelected = onItemSelected,
                modifier = modifier,
                content = content
            )
        }
        WindowWidthSizeClass.MEDIUM -> {
            // Tablet: Navigation rail
            NavigationRailScaffold(
                items = items,
                selectedRoute = selectedRoute,
                onItemSelected = onItemSelected,
                modifier = modifier,
                content = content
            )
        }
        WindowWidthSizeClass.EXPANDED -> {
            // Desktop/Large tablet: Navigation rail (persistent)
            NavigationRailScaffold(
                items = items,
                selectedRoute = selectedRoute,
                onItemSelected = onItemSelected,
                modifier = modifier,
                content = content,
                isPersistent = true
            )
        }
    }
}

/**
 * Bottom navigation bar for phones (COMPACT).
 */
@Composable
fun BottomNavScaffold(
    items: List<AdaptiveNavItem>,
    selectedRoute: String,
    onItemSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = {
            NavigationBar(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 16.dp, start = 12.dp, end = 12.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ) {
                items.forEachIndexed { index, item ->
                    val selected = item.route == selectedRoute
                    NavigationBarItem(
                        selected = selected,
                        onClick = { onItemSelected(item.route) },
                        icon = {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.title,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                            )
                        },
                        label = {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
                            unselectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        content(innerPadding)
    }
}

/**
 * Navigation rail for tablets/desktop (MEDIUM/EXPANDED).
 */
@Composable
fun NavigationRailScaffold(
    items: List<AdaptiveNavItem>,
    selectedRoute: String,
    onItemSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
    isPersistent: Boolean = false
) {
    val railItems = items.filter { it.alwaysShow || true } // Show all items in rail
    
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0.dp)
    ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize()) {
            NavigationRail(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(if (isPersistent) 280.dp else 72.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                selectedIndex = railItems.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0),
                onItemClicked = { index ->
                    if (index < railItems.size) {
                        onItemSelected(railItems[index].route)
                    }
                },
                itemLabelsEnabled = isPersistent,
                itemDivider = { },
                singleItemContentPadding = if (isPersistent) {
                    androidx.compose.material3.NavigationRailDefaults.PaddingValues(
                        start = 16.dp,
                        top = 8.dp,
                        end = 16.dp,
                        bottom = 8.dp
                    )
                } else {
                    androidx.compose.material3.NavigationRailDefaults.PaddingValues(8.dp)
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                railItems.forEachIndexed { index, item ->
                    val selected = item.route == selectedRoute
                    NavigationRailItem(
                        selected = selected,
                        onClick = { onItemSelected(item.route) },
                        icon = {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.title,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        label = if (isPersistent) {
                            {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            null
                        },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }
            }
            
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                content(innerPadding)
            }
        }
    }
}

/**
 * Get the current WindowSizeClass from the window.
 * This should be used at the top level of the app (e.g., in HomeActivity).
 */
@Composable
fun rememberWindowSizeClass(): WindowSizeClass {
    val context = LocalContext.current
    val windowSizeClass = remember {
        mutableStateOf(WindowSizeClass.COMPACT)
    }
    
    DisposableEffect(Unit) {
        val window = context.getWindow()
        val callback = object : androidx.core.view.WindowCompat.OnWindowSizeClassChangedCallback() {
            override fun onWindowSizeClassChanged(windowSizeClass: WindowSizeClass) {
                this@rememberWindowSizeClass.windowSizeClass.value = windowSizeClass
            }
        }
        androidx.core.view.WindowCompat.setOnWindowSizeClassChangedCallback(window, callback)
        onDispose {
            androidx.core.view.WindowCompat.setOnWindowSizeClassChangedCallback(window, null)
        }
    }
    
    return windowSizeClass.value
}

/**
 * Calculate the adaptive navigation items from the existing nav slots.
 */
@Composable
fun rememberAdaptiveNavItems(
    navSlotIds: List<Any>,
    coreTabs: List<Any>,
    stringResource: (Int) -> String
): List<AdaptiveNavItem> {
    // This is a placeholder - the actual implementation would convert NavSlot to AdaptiveNavItem
    // For now, return the core tabs as adaptive nav items
    return coreTabs.mapIndexed { index, tab ->
        val (title, icon) = when (index) {
            0 -> stringResource(R.string.app_name) to Icons.Rounded.Home
            1 -> stringResource(R.string.modules_title) to Icons.Rounded.Apps
            2 -> stringResource(R.string.tab_labs) to Icons.Rounded.Science
            3 -> stringResource(R.string.comput_title) to Icons.Rounded.Terminal
            4 -> stringResource(R.string.settings_title) to Icons.Rounded.Settings
            else -> "" to Icons.Rounded.Apps
        }
        AdaptiveNavItem(
            title = title,
            icon = icon,
            route = "tab_$index",
            alwaysShow = true
        )
    }
}