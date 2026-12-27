package moe.shizuku.manager.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable

/**
 * Unified facade for OmniShizuku Material 3 Expressive design tokens.
 * Complements existing [OmniTokens] for gradual migration across all screens.
 */
object OmniDesignTokens {
    val colors: OmniSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalOmniSemanticColors.current

    val spacing = OmniSpacing
    val elevation = OmniElevation
    val shapes = OmniShapes
    val motion = OmniMotion
    val dimensions = OmniDimensions
    val iconSizes = OmniIconSizes
    val touchTargets = OmniTouchTargets

    val screenTitleStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.headlineLarge

    val sectionTitleStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.titleMedium

    val monoStyle = OmniMonoTextStyle
}
