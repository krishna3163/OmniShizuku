package moe.shizuku.manager.labs.toolkit

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.WifiFind

/**
 * Clean-room registry of Labs Toolkit modules.
 * Every entry is authored natively for OmniShizuku Labs with no upstream assets or payloads.
 */
object ToolkitCatalog {

    val entries: List<ToolkitToolSpec> = listOf(
        ToolkitToolSpec(
            id = "dolphy_plugin_store",
            title = "Dolphy Plugin Store",
            summary = "Browse and one-click install plugins from krishna3163/Dolphy-app-Plugins using the unified store UI.",
            category = ToolkitCategory.UTILITIES,
            icon = Icons.Rounded.Storefront,
            privilege = PrivilegeRequirement.NONE,
            hardware = HardwareRequirement.NONE,
            status = ToolkitModuleStatus.READY,
            safetyNote = "Downloads use HTTPS only, a 5 MB cap, path-traversal protection, and SHA-256 checks when provided."
        ),
        ToolkitToolSpec(
            id = "ble_scanner",
            title = "BLE Device Inspector",
            summary = "Inspect nearby Bluetooth Low Energy advertisements, RSSI trends, and service UUIDs.",
            category = ToolkitCategory.WIRELESS,
            icon = Icons.Rounded.BluetoothSearching,
            privilege = PrivilegeRequirement.RUNTIME_PERMISSION,
            hardware = HardwareRequirement.BLUETOOTH_LE,
            status = ToolkitModuleStatus.READY,
            safetyNote = "Scan results stay strictly local on this device."
        ),
        ToolkitToolSpec(
            id = "ble_beacon_lab",
            title = "BLE Beacon Sandbox",
            summary = "Test custom Bluetooth LE advertising frames and interval presets in controlled environments.",
            category = ToolkitCategory.WIRELESS,
            icon = Icons.Rounded.Bluetooth,
            privilege = PrivilegeRequirement.RUNTIME_PERMISSION,
            hardware = HardwareRequirement.BLUETOOTH_LE,
            status = ToolkitModuleStatus.READY,
            safetyNote = "Use only on devices and test benches you own or have permission to evaluate."
        ),
        ToolkitToolSpec(
            id = "ir_remote_hub",
            title = "IR Remote Lab",
            summary = "Transmit NEC/RC5/raw consumer IR patterns and import user-supplied remote packs.",
            category = ToolkitCategory.INFRARED,
            icon = Icons.Rounded.SettingsRemote,
            privilege = PrivilegeRequirement.NONE,
            hardware = HardwareRequirement.CONSUMER_IR,
            status = ToolkitModuleStatus.READY,
            safetyNote = "Requires a built-in IR emitter or a supported USB-IR adapter."
        ),
        ToolkitToolSpec(
            id = "usb_ir_bridge",
            title = "USB IR Bridge",
            summary = "Encode and transmit infrared bursts over USB OTG adapters without bundled binary packs.",
            category = ToolkitCategory.INFRARED,
            icon = Icons.Rounded.Usb,
            privilege = PrivilegeRequirement.RUNTIME_PERMISSION,
            hardware = HardwareRequirement.USB_HOST,
            status = ToolkitModuleStatus.READY
        ),
        ToolkitToolSpec(
            id = "nfc_tag_inspector",
            title = "NFC Tag Reader",
            summary = "Read NDEF records, tag technology metadata, and UID details without exported launch filters.",
            category = ToolkitCategory.NFC_AND_HID,
            icon = Icons.Rounded.Nfc,
            privilege = PrivilegeRequirement.NONE,
            hardware = HardwareRequirement.NFC,
            status = ToolkitModuleStatus.READY,
            safetyNote = "Strictly read-only via foreground reader mode; no write, clone, or emulation actions."
        ),
        ToolkitToolSpec(
            id = "hid_key_tester",
            title = "HID Input Studio",
            summary = "Inspect hardware key events and test allowlisted benign navigation and media keys locally.",
            category = ToolkitCategory.NFC_AND_HID,
            icon = Icons.Rounded.Keyboard,
            privilege = PrivilegeRequirement.NONE,
            hardware = HardwareRequirement.NONE,
            status = ToolkitModuleStatus.READY,
            safetyNote = "No offensive scripts, BadUSB payloads, or automated shell injection are bundled."
        ),
        ToolkitToolSpec(
            id = "lan_service_probe",
            title = "LAN Service Discovery",
            summary = "Discover local mDNS services and check device reachability on your current Wi-Fi subnet.",
            category = ToolkitCategory.NETWORK,
            icon = Icons.Rounded.WifiFind,
            privilege = PrivilegeRequirement.RUNTIME_PERMISSION,
            hardware = HardwareRequirement.WIFI,
            status = ToolkitModuleStatus.READY
        ),
        ToolkitToolSpec(
            id = "dns_diagnostics",
            title = "DNS & Port Check",
            summary = "Verify local resolver latency, IPv4/IPv6 routes, and authorized TCP service health.",
            category = ToolkitCategory.NETWORK,
            icon = Icons.Rounded.Dns,
            privilege = PrivilegeRequirement.NONE,
            hardware = HardwareRequirement.NONE,
            status = ToolkitModuleStatus.READY
        ),
        ToolkitToolSpec(
            id = "qr_payload_builder",
            title = "QR Utility Studio",
            summary = "Build and validate structured Wi-Fi, vCard, URL, and text QR payloads fully offline.",
            category = ToolkitCategory.UTILITIES,
            icon = Icons.Rounded.QrCode2,
            privilege = PrivilegeRequirement.NONE,
            hardware = HardwareRequirement.NONE,
            status = ToolkitModuleStatus.READY
        ),
        ToolkitToolSpec(
            id = "ipp_print_tester",
            title = "IPP Printer Check",
            summary = "Query capabilities and send clean plain-text test pages to IPP-compatible network printers.",
            category = ToolkitCategory.UTILITIES,
            icon = Icons.Rounded.Print,
            privilege = PrivilegeRequirement.NONE,
            hardware = HardwareRequirement.WIFI,
            status = ToolkitModuleStatus.READY,
            safetyNote = "Use only on network printers you own or have permission to test."
        )
    )

    fun filter(
        category: ToolkitCategory,
        query: String
    ): List<ToolkitToolSpec> {
        val normalizedQuery = query.trim()
        return entries.filter { item ->
            val categoryMatches = category == ToolkitCategory.ALL || item.category == category
            val queryMatches = normalizedQuery.isEmpty() ||
                item.title.contains(normalizedQuery, ignoreCase = true) ||
                item.summary.contains(normalizedQuery, ignoreCase = true) ||
                item.category.label.contains(normalizedQuery, ignoreCase = true)
            categoryMatches && queryMatches
        }
    }

    fun findById(id: String): ToolkitToolSpec? = entries.firstOrNull { it.id == id }
}
