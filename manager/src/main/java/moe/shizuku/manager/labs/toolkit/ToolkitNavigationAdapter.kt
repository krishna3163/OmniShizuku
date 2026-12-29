package moe.shizuku.manager.labs.toolkit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import moe.shizuku.manager.dolphy.viewmodel.DolphySection
import moe.shizuku.manager.labs.toolkit.ble.BleToolkitScreen

/**
 * Clean-room navigation bridge so `Detail.DOLPHY` in `DetailHost.kt` can route directly to
 * [ToolkitShellScreen] without breaking existing callers (`HomeActivity`, `LabsScreen`,
 * `NavBarCustomization`, or `SettingsCatalog`).
 */
object ToolkitNavigationAdapter {

    const val TOOL_ID_BLE_SCANNER = "ble_scanner"
    const val TOOL_ID_BLE_BEACON_LAB = "ble_beacon_lab"

    fun mapSectionToCategory(section: DolphySection?): ToolkitCategory = when (section) {
        DolphySection.BLUETOOTH -> ToolkitCategory.WIRELESS
        DolphySection.IR -> ToolkitCategory.INFRARED
        DolphySection.NFC -> ToolkitCategory.NFC_AND_HID
        DolphySection.NETWORK -> ToolkitCategory.NETWORK
        DolphySection.QR -> ToolkitCategory.UTILITIES
        else -> ToolkitCategory.ALL
    }

    fun bleTabForToolId(toolId: String): Int? = when (toolId) {
        TOOL_ID_BLE_SCANNER -> 0
        TOOL_ID_BLE_BEACON_LAB -> 1
        else -> null
    }
}

/**
 * Drop-in host composable matching the `Detail.DOLPHY` call signature in `DetailHost.kt`.
 */
@Composable
fun ToolkitHostScreen(
    onBackPress: () -> Unit,
    initialSection: DolphySection? = null,
    onOpenLabsStore: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeBleTab by rememberSaveable { mutableStateOf<Int?>(null) }

    val bleTab = activeBleTab
    if (bleTab != null) {
        BleToolkitScreen(
            onBack = { activeBleTab = null },
            initialTab = bleTab,
            modifier = modifier
        )
    } else {
        ToolkitShellScreen(
            onBack = onBackPress,
            initialCategory = ToolkitNavigationAdapter.mapSectionToCategory(initialSection),
            onOpenLabsStore = onOpenLabsStore,
            onLaunchTool = { tool ->
                ToolkitNavigationAdapter.bleTabForToolId(tool.id)?.let { tab ->
                    activeBleTab = tab
                }
            },
            modifier = modifier
        )
    }
}
