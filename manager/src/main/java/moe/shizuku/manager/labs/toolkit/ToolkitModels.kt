package moe.shizuku.manager.labs.toolkit

import androidx.compose.ui.graphics.vector.ImageVector

/**
 * High-level grouping for clean-room Labs Toolkit features.
 */
enum class ToolkitCategory(val label: String) {
    ALL("All"),
    WIRELESS("Wireless"),
    INFRARED("IR & USB"),
    NFC_AND_HID("NFC & HID"),
    NETWORK("Network"),
    UTILITIES("Utilities")
}

/**
 * Permission or privilege tier needed to run a toolkit feature.
 */
enum class PrivilegeRequirement(val badgeLabel: String) {
    NONE("Standard"),
    SHIZUKU("Shizuku"),
    RUNTIME_PERMISSION("Permission"),
    ROOT_OPTIONAL("Root optional")
}

/**
 * Optional hardware capability checked before launching a hardware-backed tool.
 */
enum class HardwareRequirement(val label: String) {
    NONE("No extra hardware"),
    BLUETOOTH_LE("Bluetooth LE"),
    CONSUMER_IR("IR Blaster"),
    USB_HOST("USB OTG"),
    NFC("NFC"),
    WIFI("Wi-Fi")
}

/**
 * Honest delivery status so the UI never advertises unbuilt phases as active.
 */
enum class ToolkitModuleStatus(val label: String) {
    READY("Ready"),
    PLANNED_PHASE_2("Phase 2"),
    PLANNED_PHASE_3("Phase 3"),
    PLANNED_PHASE_4("Phase 4")
}

/**
 * Immutable metadata descriptor for a Labs Toolkit entry.
 */
data class ToolkitToolSpec(
    val id: String,
    val title: String,
    val summary: String,
    val category: ToolkitCategory,
    val icon: ImageVector,
    val privilege: PrivilegeRequirement = PrivilegeRequirement.NONE,
    val hardware: HardwareRequirement = HardwareRequirement.NONE,
    val status: ToolkitModuleStatus = ToolkitModuleStatus.READY,
    val requiresConsent: Boolean = true,
    val safetyNote: String? = null
) {
    val isLaunchable: Boolean
        get() = status == ToolkitModuleStatus.READY
}
