package moe.shizuku.manager.dolphy

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.feature.plugin.ModularPluginHostScreen
import moe.shizuku.manager.feature.plugin.ModularPluginSpec

@Composable
fun DolphyScreen(
    onBackPress: () -> Unit,
    onOpenLabsStore: () -> Unit = {}
) {
    ModularPluginHostScreen(
        spec = ModularPluginSpec(
            pluginId = "plugin.dolphy",
            title = "Dolphy Hardware Lab",
            subtitle = "Standalone Dolphy companion plugin APK hosted in OmniShizuku-Labs with Dolphy-app-Plugins support.",
            sizeNote = "Standalone OmniPluginContract APK · Hosted in OmniShizuku-Labs",
            highlights = listOf(
                "IR remotes, Flipper-IRDB assets, BLE tools, NFC/RFID & BadUSB lab",
                "Network diagnostics, QR tools & direct Dolphy-app-Plugins store",
                "Runs cleanly as an external GPL-3.0 plugin installed from OmniShizuku-Labs"
            ),
            icon = Icons.Outlined.Memory
        ),
        bottomPadding = 0.dp,
        onBack = onBackPress,
        onOpenLabsStore = onOpenLabsStore
    )
}
