package moe.shizuku.manager.ui.components.navigation

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.theme.LocalTelevision
import moe.shizuku.manager.ui.theme.OmniSpacing

data class OmniNavDestination(
    val id: String,
    val label: String,
    val icon: @Composable () -> Unit
)

enum class OmniWindowTier {
    COMPACT,
    MEDIUM,
    EXPANDED,
    TELEVISION
}

fun resolveOmniWindowTier(widthDp: Int, isTelevision: Boolean): OmniWindowTier {
    if (isTelevision) return OmniWindowTier.TELEVISION
    return when {
        widthDp >= 840 -> OmniWindowTier.EXPANDED
        widthDp >= 600 -> OmniWindowTier.MEDIUM
        else -> OmniWindowTier.COMPACT
    }
}

@Composable
fun OmniTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null
) {
    TopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
        },
        navigationIcon = navigationIcon,
        actions = actions,
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = modifier
    )
}

@Composable
fun OmniLargeTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null
) {
    LargeTopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge
            )
        },
        navigationIcon = navigationIcon,
        actions = actions,
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.largeTopAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = modifier
    )
}

/**
 * Three-tier adaptive navigation scaffold:
 * - Compact (`< 600dp`, phones): bottom [NavigationBar] for one-handed reachability.
 * - Medium (`600dp..839dp`, foldables/portrait tablets) or TV: side [NavigationRail].
 * - Expanded (`>= 840dp`, landscape tablets/desktop): [PermanentNavigationDrawer] with
 *   a centered content ceiling (`1200dp`) so cards never stretch excessively.
 */
@Composable
fun OmniAdaptiveNavigationScaffold(
    destinations: List<OmniNavDestination>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    val isTelevision = LocalTelevision.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp && !isTelevision
        val useRail = (maxWidth >= 600.dp && !isExpanded) || isTelevision

        when {
            isExpanded -> {
                PermanentNavigationDrawer(
                    drawerContent = {
                        PermanentDrawerSheet(
                            modifier = Modifier.width(240.dp),
                            drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            destinations.forEach { dest ->
                                NavigationDrawerItem(
                                    selected = dest.id == selectedId,
                                    onClick = { onSelect(dest.id) },
                                    icon = dest.icon,
                                    label = { Text(dest.label) },
                                    modifier = Modifier.padding(horizontal = OmniSpacing.Md, vertical = OmniSpacing.Xxs)
                                )
                            }
                        }
                    }
                ) {
                    Scaffold(
                        topBar = topBar,
                        floatingActionButton = floatingActionButton,
                        snackbarHost = snackbarHost
                    ) { innerPadding ->
                        Box(
                            contentAlignment = Alignment.TopCenter,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            Box(modifier = Modifier.widthIn(max = 1200.dp).fillMaxSize()) {
                                content(PaddingValues(0.dp))
                            }
                        }
                    }
                }
            }
            useRail -> {
                Scaffold(
                    topBar = topBar,
                    floatingActionButton = floatingActionButton,
                    snackbarHost = snackbarHost
                ) { innerPadding ->
                    Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            destinations.forEach { dest ->
                                NavigationRailItem(
                                    selected = dest.id == selectedId,
                                    onClick = { onSelect(dest.id) },
                                    icon = dest.icon,
                                    label = { Text(dest.label) }
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.TopCenter,
                            modifier = Modifier.weight(1f).fillMaxSize()
                        ) {
                            Box(modifier = Modifier.widthIn(max = 1200.dp).fillMaxSize()) {
                                content(PaddingValues(0.dp))
                            }
                        }
                    }
                }
            }
            else -> {
                Scaffold(
                    topBar = topBar,
                    floatingActionButton = floatingActionButton,
                    snackbarHost = snackbarHost,
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            destinations.forEach { dest ->
                                NavigationBarItem(
                                    selected = dest.id == selectedId,
                                    onClick = { onSelect(dest.id) },
                                    icon = dest.icon,
                                    label = { Text(dest.label) }
                                )
                            }
                        }
                    },
                    content = content
                )
            }
        }
    }
}

@Composable
fun OmniAdaptiveNavigationScaffoldV2(
    destinations: List<OmniNavDestination>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues, OmniWindowTier) -> Unit
) {
    val isTelevision = LocalTelevision.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val tier = resolveOmniWindowTier(maxWidth.value.toInt(), isTelevision)

        when (tier) {
            OmniWindowTier.EXPANDED -> {
                PermanentNavigationDrawer(
                    drawerContent = {
                        PermanentDrawerSheet(
                            modifier = Modifier
                                .width(240.dp)
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .displayCutoutPadding(),
                            drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                destinations.forEach { dest ->
                                    NavigationDrawerItem(
                                        selected = dest.id == selectedId,
                                        onClick = { onSelect(dest.id) },
                                        icon = dest.icon,
                                        label = { Text(dest.label) },
                                        modifier = Modifier.padding(horizontal = OmniSpacing.Md, vertical = OmniSpacing.Xxs)
                                    )
                                }
                            }
                        }
                    }
                ) {
                    Scaffold(
                        topBar = topBar,
                        floatingActionButton = floatingActionButton,
                        snackbarHost = snackbarHost
                    ) { innerPadding ->
                        Box(
                            contentAlignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(modifier = Modifier.widthIn(max = 1200.dp).fillMaxSize()) {
                                content(innerPadding, tier)
                            }
                        }
                    }
                }
            }
            OmniWindowTier.MEDIUM, OmniWindowTier.TELEVISION -> {
                Scaffold(
                    topBar = topBar,
                    floatingActionButton = floatingActionButton,
                    snackbarHost = snackbarHost
                ) { innerPadding ->
                    Row(modifier = Modifier.fillMaxSize()) {
                        NavigationRail(
                            modifier = Modifier
                                .fillMaxHeight()
                                .focusGroup()
                                .statusBarsPadding()
                                .navigationBarsPadding(),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            destinations.forEach { dest ->
                                NavigationRailItem(
                                    selected = dest.id == selectedId,
                                    onClick = { onSelect(dest.id) },
                                    icon = dest.icon,
                                    label = { Text(dest.label) }
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.TopCenter,
                            modifier = Modifier.weight(1f).fillMaxSize()
                        ) {
                            Box(modifier = Modifier.widthIn(max = 1200.dp).fillMaxSize()) {
                                content(innerPadding, tier)
                            }
                        }
                    }
                }
            }
            OmniWindowTier.COMPACT -> {
                Scaffold(
                    topBar = topBar,
                    floatingActionButton = floatingActionButton,
                    snackbarHost = snackbarHost,
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            destinations.forEach { dest ->
                                NavigationBarItem(
                                    selected = dest.id == selectedId,
                                    onClick = { onSelect(dest.id) },
                                    icon = dest.icon,
                                    label = { Text(dest.label) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    content(innerPadding, tier)
                }
            }
        }
    }
}
