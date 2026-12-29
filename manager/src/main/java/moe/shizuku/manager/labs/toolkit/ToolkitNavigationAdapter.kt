package moe.shizuku.manager.labs.toolkit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import moe.shizuku.manager.dolphy.viewmodel.DolphySection
import moe.shizuku.manager.labs.toolkit.ble.BleToolkitScreen
import moe.shizuku.manager.labs.toolkit.hid.HidToolkitScreen
import moe.shizuku.manager.labs.toolkit.ipp.IppToolkitScreen
import moe.shizuku.manager.labs.toolkit.ir.IrToolkitScreen
import moe.shizuku.manager.labs.toolkit.network.NetworkToolkitScreen
import moe.shizuku.manager.labs.toolkit.nfc.NfcToolkitScreen
import moe.shizuku.manager.labs.toolkit.qr.QrUtilityScreen
import moe.shizuku.manager.labs.toolkit.store.DolphyPluginStoreScreen

/**
 * Clean-room navigation bridge so `Detail.DOLPHY` in `DetailHost.kt` can route directly to
 * [ToolkitShellScreen] without breaking existing callers (`HomeActivity`, `LabsScreen`,
 * `NavBarCustomization`, or `SettingsCatalog`).
 */
object ToolkitNavigationAdapter {

    const val TOOL_ID_PLUGIN_STORE = "dolphy_plugin_store"
    const val TOOL_ID_BLE_SCANNER = "ble_scanner"
    const val TOOL_ID_BLE_BEACON_LAB = "ble_beacon_lab"
    const val TOOL_ID_IR_REMOTE_HUB = "ir_remote_hub"
    const val TOOL_ID_USB_IR_BRIDGE = "usb_ir_bridge"
    const val TOOL_ID_DNS_DIAGNOSTICS = "dns_diagnostics"
    const val TOOL_ID_LAN_SERVICE_PROBE = "lan_service_probe"
    const val TOOL_ID_QR_PAYLOAD_BUILDER = "qr_payload_builder"
    const val TOOL_ID_NFC_TAG_INSPECTOR = "nfc_tag_inspector"
    const val TOOL_ID_IPP_PRINT_TESTER = "ipp_print_tester"
    const val TOOL_ID_HID_KEY_TESTER = "hid_key_tester"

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

    fun irTabForToolId(toolId: String): Int? = when (toolId) {
        TOOL_ID_IR_REMOTE_HUB -> 0
        TOOL_ID_USB_IR_BRIDGE -> 1
        else -> null
    }

    fun networkTabForToolId(toolId: String): Int? = when (toolId) {
        TOOL_ID_DNS_DIAGNOSTICS -> 0
        TOOL_ID_LAN_SERVICE_PROBE -> 1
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
    var activeToolId by rememberSaveable { mutableStateOf<String?>(null) }

    val toolId = activeToolId
    val bleTab = toolId?.let(ToolkitNavigationAdapter::bleTabForToolId)
    val irTab = toolId?.let(ToolkitNavigationAdapter::irTabForToolId)
    val networkTab = toolId?.let(ToolkitNavigationAdapter::networkTabForToolId)

    when {
        toolId == ToolkitNavigationAdapter.TOOL_ID_PLUGIN_STORE -> DolphyPluginStoreScreen(
            onBack = { activeToolId = null },
            modifier = modifier
        )
        bleTab != null -> BleToolkitScreen(
            onBack = { activeToolId = null },
            initialTab = bleTab,
            modifier = modifier
        )
        irTab != null -> IrToolkitScreen(
            onBack = { activeToolId = null },
            initialTab = irTab,
            modifier = modifier
        )
        networkTab != null -> NetworkToolkitScreen(
            onBack = { activeToolId = null },
            initialTab = networkTab,
            modifier = modifier
        )
        toolId == ToolkitNavigationAdapter.TOOL_ID_QR_PAYLOAD_BUILDER -> QrUtilityScreen(
            onBack = { activeToolId = null },
            modifier = modifier
        )
        toolId == ToolkitNavigationAdapter.TOOL_ID_NFC_TAG_INSPECTOR -> NfcToolkitScreen(
            onBack = { activeToolId = null },
            modifier = modifier
        )
        toolId == ToolkitNavigationAdapter.TOOL_ID_IPP_PRINT_TESTER -> IppToolkitScreen(
            onBack = { activeToolId = null },
            modifier = modifier
        )
        toolId == ToolkitNavigationAdapter.TOOL_ID_HID_KEY_TESTER -> HidToolkitScreen(
            onBack = { activeToolId = null },
            modifier = modifier
        )
        else -> ToolkitShellScreen(
            onBack = onBackPress,
            initialCategory = ToolkitNavigationAdapter.mapSectionToCategory(initialSection),
            onOpenLabsStore = onOpenLabsStore,
            onLaunchTool = { tool ->
                if (
                    tool.id == ToolkitNavigationAdapter.TOOL_ID_PLUGIN_STORE ||
                    ToolkitNavigationAdapter.bleTabForToolId(tool.id) != null ||
                    ToolkitNavigationAdapter.irTabForToolId(tool.id) != null ||
                    ToolkitNavigationAdapter.networkTabForToolId(tool.id) != null ||
                    tool.id == ToolkitNavigationAdapter.TOOL_ID_QR_PAYLOAD_BUILDER ||
                    tool.id == ToolkitNavigationAdapter.TOOL_ID_NFC_TAG_INSPECTOR ||
                    tool.id == ToolkitNavigationAdapter.TOOL_ID_IPP_PRINT_TESTER ||
                    tool.id == ToolkitNavigationAdapter.TOOL_ID_HID_KEY_TESTER
                ) {
                    activeToolId = tool.id
                }
            },
            modifier = modifier
        )
    }
}
