package moe.shizuku.manager.labs.toolkit

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import moe.shizuku.manager.dolphy.viewmodel.DolphySection

/**
 * Clean-room navigation bridge so `Detail.DOLPHY` in `DetailHost.kt` can route directly to
 * [ToolkitShellScreen] without breaking existing callers (`HomeActivity`, `LabsScreen`,
 * `NavBarCustomization`, or `SettingsCatalog`).
 */
object ToolkitNavigationAdapter {

    fun mapSectionToCategory(section: DolphySection?): ToolkitCategory = when (section) {
        DolphySection.BLUETOOTH -> ToolkitCategory.WIRELESS
        DolphySection.IR -> ToolkitCategory.INFRARED
        DolphySection.NFC -> ToolkitCategory.NFC_AND_HID
        DolphySection.NETWORK -> ToolkitCategory.NETWORK
        DolphySection.QR -> ToolkitCategory.UTILITIES
        else -> ToolkitCategory.ALL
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
    ToolkitShellScreen(
        onBack = onBackPress,
        initialCategory = ToolkitNavigationAdapter.mapSectionToCategory(initialSection),
        onOpenLabsStore = onOpenLabsStore,
        modifier = modifier
    )
}
