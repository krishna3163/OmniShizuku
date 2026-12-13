package moe.shizuku.manager.dolphy

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import moe.shizuku.manager.dolphy.bluetooth.BluetoothContainerScreen
import moe.shizuku.manager.dolphy.ir.IRHomeScreen
import moe.shizuku.manager.dolphy.nfc.NfcToolsScreen
import moe.shizuku.manager.dolphy.network.NetworkDiagnosticHubScreen
import moe.shizuku.manager.dolphy.plugin.PluginManagerScreen
import moe.shizuku.manager.dolphy.qr.QrToolsScreen
import moe.shizuku.manager.dolphy.viewmodel.DolphyMainViewModel
import moe.shizuku.manager.dolphy.viewmodel.DolphySection

@Composable
fun DolphyNavHost(viewModel: DolphyMainViewModel, onBackPress: () -> Unit) {
    val navController = rememberNavController()
    val currentSection by viewModel.currentSection.collectAsStateWithLifecycle()
    
    // Navigate when viewModel section changes
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    androidx.compose.runtime.LaunchedEffect(currentSection) {
        val targetRoute = currentSection.name.lowercase()
        val currentRoute = currentBackStackEntry?.destination?.route
        if (currentRoute != targetRoute) {
            navController.navigate(targetRoute) {
                launchSingleTop = true
                popUpTo(navController.graph.startDestinationId) { saveState = true }
            }
        }
    }

    androidx.navigation.compose.NavHost(
        navController = navController,
        startDestination = "bluetooth",
        modifier = Modifier.fillMaxSize()
    ) {
        composable("bluetooth") {
            BluetoothContainerScreen(
                onNavigateToSection = { section -> viewModel.navigateTo(section) },
                onBackPress = { viewModel.onBackPress() }
            )
        }
        composable("nfc") {
            NfcToolsScreen(
                onNavigateToSection = { section -> viewModel.navigateTo(section) },
                onBackPress = { viewModel.onBackPress() }
            )
        }
        composable("ir") {
            IRHomeScreen(
                onNavigateToSection = { section -> viewModel.navigateTo(section) },
                onBackPress = { viewModel.onBackPress() }
            )
        }
        composable("network") {
            NetworkDiagnosticHubScreen(
                onNavigateToSection = { section -> viewModel.navigateTo(section) },
                onBackPress = { viewModel.onBackPress() }
            )
        }
        composable("qr") {
            QrToolsScreen(
                onNavigateToSection = { section -> viewModel.navigateTo(section) },
                onBackPress = { viewModel.onBackPress() }
            )
        }
        composable("plugins") {
            PluginManagerScreen(
                onNavigateToSection = { section -> viewModel.navigateTo(section) },
                onBackPress = { viewModel.onBackPress() }
            )
        }
        composable("settings") {
            DolphySettingsScreen(
                onNavigateToSection = { section -> viewModel.navigateTo(section) },
                onBackPress = { viewModel.onBackPress() }
            )
        }
    }

    // Bottom navigation bar
    DolphyBottomNavBar(
        currentSection = currentSection,
        onSectionSelected = { viewModel.navigateTo(it) }
    )
}

@Composable
fun DolphyBottomNavBar(
    currentSection: DolphySection,
    onSectionSelected: (DolphySection) -> Unit
) {
    val items = listOf(
        DolphyNavItem(DolphySection.BLUETOOTH, "Bluetooth", androidx.compose.material.icons.Icons.Rounded.Bluetooth),
        DolphyNavItem(DolphySection.NFC, "NFC", androidx.compose.material.icons.Icons.Rounded.Nfc),
        DolphyNavItem(DolphySection.IR, "IR", androidx.compose.material.icons.Icons.Rounded.SettingsRemote),
        DolphyNavItem(DolphySection.NETWORK, "Network", androidx.compose.material.icons.Icons.Rounded.Router),
        DolphyNavItem(DolphySection.QR, "QR", androidx.compose.material.icons.Icons.Rounded.QrCodeScanner),
        DolphyNavItem(DolphySection.PLUGINS, "Plugins", androidx.compose.material.icons.Icons.Rounded.Extension),
        DolphyNavItem(DolphySection.SETTINGS, "Settings", androidx.compose.material.icons.Icons.Rounded.Settings),
    )

    androidx.compose.material3.NavigationBar(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        items.forEach { item ->
            val selected = currentSection == item.section
            NavigationBarItem(
                selected = selected,
                onClick = { onSectionSelected(item.section) },
                icon = {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.title,
                        modifier = Modifier.padding(8.dp)
                    )
                },
                label = {
                    Text(
                        text = item.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 10.sp
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    }
}

data class DolphyNavItem(
    val section: DolphySection,
    val title: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
fun DolphySettingsScreen(
    onNavigateToSection: (DolphySection) -> Unit,
    onBackPress: () -> Unit
) {
    MaterialTheme {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)
            ) {
                Text("Dolphy Settings", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Settings screen coming soon...", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}