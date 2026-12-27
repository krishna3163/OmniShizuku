// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared component dimension tokens for OmniShizuku's universal Compose UI system.
 * Change a value here to update every consumer automatically.
 */
@Immutable
object OmniDimensions {
    val Hairline: Dp = 1.dp
    val BorderStrong: Dp = 1.5.dp

    val ButtonHeightSmall: Dp = 36.dp
    val ButtonHeightMedium: Dp = 44.dp
    val ButtonHeightLarge: Dp = 52.dp
    val ButtonHorizontalPaddingSmall: Dp = 14.dp
    val ButtonHorizontalPaddingMedium: Dp = 20.dp
    val ButtonHorizontalPaddingLarge: Dp = 24.dp

    val IconButtonSizeSmall: Dp = 36.dp
    val IconButtonSizeMedium: Dp = 44.dp
    val IconButtonSizeLarge: Dp = 52.dp

    val FabSizeSmall: Dp = 40.dp
    val FabSizeStandard: Dp = 56.dp
    val FabSizeLarge: Dp = 72.dp

    val TopBarHeight: Dp = 64.dp
    val BottomBarHeight: Dp = 72.dp
    val NavigationRailWidth: Dp = 80.dp

    val InputHeight: Dp = 56.dp
    val SearchBarHeight: Dp = 52.dp
    val CardPaddingCompact: Dp = 12.dp
    val CardPaddingDefault: Dp = 16.dp
    val CardPaddingLarge: Dp = 20.dp

    val BadgeHeight: Dp = 24.dp
    val ProgressLinearHeight: Dp = 6.dp
    val ProgressCircularSize: Dp = 24.dp
    val ProgressCircularSizeSmall: Dp = 18.dp
    val ProgressCircularStroke: Dp = 2.5.dp

    val SkeletonCorner: Dp = 8.dp
    val SkeletonLineHeight: Dp = 14.dp
    val DialogMaxWidth: Dp = 420.dp
    val TooltipMaxWidth: Dp = 280.dp
}

/**
 * Shared icon sizing scale across all Omni* components.
 */
@Immutable
object OmniIconSizes {
    val Xs: Dp = 14.dp
    val Sm: Dp = 16.dp
    val Md: Dp = 20.dp
    val Lg: Dp = 24.dp
    val Xl: Dp = 32.dp
    val Hero: Dp = 48.dp
    val EmptyState: Dp = 56.dp
}

/**
 * Accessibility minimum touch-target dimensions (WCAG / Material 3).
 */
@Immutable
object OmniTouchTargets {
    val Min: Dp = 48.dp
    val Comfortable: Dp = 56.dp
    val Large: Dp = 64.dp
}
