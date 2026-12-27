package moe.shizuku.manager.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Backward-compatible token facade for existing screens.
 * Delegates shared spacing, dimensions, shapes, and motion to [OmniDesignTokens]
 * so updating a central token propagates everywhere.
 */
@Immutable
object OmniTokens {

    // --- Colors ---
    @Composable @ReadOnlyComposable fun brandPrimary() = MaterialTheme.colorScheme.primary
    @Composable @ReadOnlyComposable fun semanticSuccess() = OmniDesignTokens.colors.success
    @Composable @ReadOnlyComposable fun semanticWarning() = OmniDesignTokens.colors.warning
    @Composable @ReadOnlyComposable fun semanticError() = OmniDesignTokens.colors.error
    @Composable @ReadOnlyComposable fun semanticInfo() = OmniDesignTokens.colors.info

    @Composable @ReadOnlyComposable fun statusConnectedColor() = semanticSuccess()
    @Composable @ReadOnlyComposable fun statusDisconnectedColor() = MaterialTheme.colorScheme.onSurfaceVariant
    @Composable @ReadOnlyComposable fun statusWarningColor() = semanticWarning()
    @Composable @ReadOnlyComposable fun statusErrorColor() = semanticError()
    @Composable @ReadOnlyComposable fun statusInfoColor() = semanticInfo()

    @Composable @ReadOnlyComposable fun hairlineColor() = MaterialTheme.colorScheme.outlineVariant
    @Composable @ReadOnlyComposable fun hairlineStrongColor() = MaterialTheme.colorScheme.outline

    // --- Typography ---
    @Composable @ReadOnlyComposable fun displayXLarge() = MaterialTheme.typography.displayLarge
    @Composable @ReadOnlyComposable fun displayLarge() = MaterialTheme.typography.displayMedium
    @Composable @ReadOnlyComposable fun displayMedium() = MaterialTheme.typography.displaySmall
    @Composable @ReadOnlyComposable fun bodyLarge() = MaterialTheme.typography.bodyLarge
    @Composable @ReadOnlyComposable fun bodyMedium() = MaterialTheme.typography.bodyMedium
    @Composable @ReadOnlyComposable fun bodySmall() = MaterialTheme.typography.bodySmall
    @Composable @ReadOnlyComposable fun labelLarge() = MaterialTheme.typography.labelLarge
    @Composable @ReadOnlyComposable fun labelMedium() = MaterialTheme.typography.labelMedium
    @Composable @ReadOnlyComposable fun captionStyle() = MaterialTheme.typography.labelSmall

    @Composable
    @ReadOnlyComposable
    fun terminalTypography(): TextStyle = MaterialTheme.typography.bodyMedium.copy(
        fontFamily = FontFamily.Monospace
    )

    // --- Spacing (delegated to OmniSpacing) ---
    val spaceXXS: Dp = OmniDesignTokens.spacing.Xxs
    val spaceXS: Dp = OmniDesignTokens.spacing.Xs
    val spaceS: Dp = OmniDesignTokens.spacing.Sm
    val spaceM: Dp = OmniDesignTokens.spacing.Md
    val spaceL: Dp = OmniDesignTokens.spacing.Lg
    val spaceXL: Dp = OmniDesignTokens.spacing.Xl
    val space2XL: Dp = OmniDesignTokens.spacing.Xxl
    val space3XL: Dp = OmniDesignTokens.spacing.Xxxl
    val space4XL: Dp = 48.dp

    // --- Shapes (preserved legacy radii; prefer OmniDesignTokens.shapes for new UI) ---
    val shapeNone = RoundedCornerShape(0.dp)
    val shapeSmall = RoundedCornerShape(4.dp)
    val shapeMedium = RoundedCornerShape(8.dp)
    val shapeLarge = RoundedCornerShape(12.dp)
    val shapeFull = CircleShape

    // --- Dimensions & Touch Targets (delegated to OmniDesignTokens) ---
    val hairlineWidth: Dp = OmniDesignTokens.dimensions.Hairline
    val touchTargetMin: Dp = OmniDesignTokens.touchTargets.Min
    val iconSizes = OmniDesignTokens.iconSizes
    val dimensions = OmniDesignTokens.dimensions

    // --- Motion (delegated to OmniMotion) ---
    val motionFastMs: Int = OmniDesignTokens.motion.DurationShortMs
    val motionStandardMs: Int = OmniDesignTokens.motion.DurationMediumMs
    val motionSlowMs: Int = OmniDesignTokens.motion.DurationLongMs
    val motionSpringStiffness: Float = 100f
    val motionSpringDamping: Float = 1.0f
}
