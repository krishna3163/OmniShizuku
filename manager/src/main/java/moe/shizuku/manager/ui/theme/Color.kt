package moe.shizuku.manager.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * OmniShizuku Material 3 Expressive color palette.
 *
 * Brand identity: crisp white/light and charcoal/dark surfaces with intentional
 * amber-yellow (`#EAB308`) highlights for primary actions and key focal points.
 */
object OmniBrandColors {
    val YellowPrimary = Color(0xFFEAB308)
    val YellowLight = Color(0xFFFDE047)
    val YellowDark = Color(0xFFA16207)
    val YellowContainerLight = Color(0xFFFEF08A)
    val YellowContainerDark = Color(0xFF422006)
    val OnYellow = Color(0xFF18181B)

    // Light neutral surfaces (clean white & warm zinc tonal layers)
    val LightBackground = Color(0xFFFAFAFA)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceLowest = Color(0xFFFFFFFF)
    val LightSurfaceLow = Color(0xFFF4F4F5)
    val LightSurfaceContainer = Color(0xFFECECEE)
    val LightSurfaceHigh = Color(0xFFE4E4E7)
    val LightSurfaceHighest = Color(0xFFDCDCE0)
    val LightOnSurface = Color(0xFF18181B)
    val LightOnSurfaceVariant = Color(0xFF52525B)
    val LightOutline = Color(0xFFA1A1AA)
    val LightOutlineVariant = Color(0xFFE4E4E7)

    // Dark neutral surfaces (deep charcoal tonal layers — never purple/blue default)
    val DarkBackground = Color(0xFF111113)
    val DarkSurface = Color(0xFF141416)
    val DarkSurfaceLowest = Color(0xFF0C0C0E)
    val DarkSurfaceLow = Color(0xFF18181B)
    val DarkSurfaceContainer = Color(0xFF1F1F23)
    val DarkSurfaceHigh = Color(0xFF27272A)
    val DarkSurfaceHighest = Color(0xFF323236)
    val DarkOnSurface = Color(0xFFF4F4F5)
    val DarkOnSurfaceVariant = Color(0xFFA1A1AA)
    val DarkOutline = Color(0xFF52525B)
    val DarkOutlineVariant = Color(0xFF27272A)

    // Semantic status accents
    val SuccessLight = Color(0xFF15803D)
    val SuccessContainerLight = Color(0xFFDCFCE7)
    val SuccessDark = Color(0xFF4ADE80)
    val SuccessContainerDark = Color(0xFF052E16)

    val WarningLight = Color(0xFFB45309)
    val WarningContainerLight = Color(0xFFFEF3C7)
    val WarningDark = Color(0xFFFBBF24)
    val WarningContainerDark = Color(0xFF451A03)

    val ErrorLight = Color(0xFFDC2626)
    val ErrorContainerLight = Color(0xFFFEE2E2)
    val ErrorDark = Color(0xFFF87171)
    val ErrorContainerDark = Color(0xFF450A0A)

    val InfoLight = Color(0xFF0369A1)
    val InfoContainerLight = Color(0xFFE0F2FE)
    val InfoDark = Color(0xFF38BDF8)
    val InfoContainerDark = Color(0xFF082F49)
}

@Immutable
data class OmniSemanticColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color
)

val OmniLightSemanticColors = OmniSemanticColors(
    success = OmniBrandColors.SuccessLight,
    onSuccess = Color.White,
    successContainer = OmniBrandColors.SuccessContainerLight,
    onSuccessContainer = Color(0xFF14532D),
    warning = OmniBrandColors.WarningLight,
    onWarning = Color.White,
    warningContainer = OmniBrandColors.WarningContainerLight,
    onWarningContainer = Color(0xFF78350F),
    error = OmniBrandColors.ErrorLight,
    onError = Color.White,
    errorContainer = OmniBrandColors.ErrorContainerLight,
    onErrorContainer = Color(0xFF7F1D1D),
    info = OmniBrandColors.InfoLight,
    onInfo = Color.White,
    infoContainer = OmniBrandColors.InfoContainerLight,
    onInfoContainer = Color(0xFF0C4A6E)
)

val OmniDarkSemanticColors = OmniSemanticColors(
    success = OmniBrandColors.SuccessDark,
    onSuccess = Color(0xFF052E16),
    successContainer = OmniBrandColors.SuccessContainerDark,
    onSuccessContainer = Color(0xFFBBF7D0),
    warning = OmniBrandColors.WarningDark,
    onWarning = Color(0xFF451A03),
    warningContainer = OmniBrandColors.WarningContainerDark,
    onWarningContainer = Color(0xFFFDE68A),
    error = OmniBrandColors.ErrorDark,
    onError = Color(0xFF450A0A),
    errorContainer = OmniBrandColors.ErrorContainerDark,
    onErrorContainer = Color(0xFFFECACA),
    info = OmniBrandColors.InfoDark,
    onInfo = Color(0xFF082F49),
    infoContainer = OmniBrandColors.InfoContainerDark,
    onInfoContainer = Color(0xFFBAE6FD)
)

fun resolveOmniSemanticColors(isDark: Boolean, isAmoled: Boolean = false): OmniSemanticColors =
    if (isDark || isAmoled) OmniDarkSemanticColors else OmniLightSemanticColors

val LocalOmniSemanticColors = staticCompositionLocalOf { OmniLightSemanticColors }

val OmniShizukuLightColorScheme: ColorScheme = lightColorScheme(
    primary = OmniBrandColors.YellowDark,
    onPrimary = Color.White,
    primaryContainer = OmniBrandColors.YellowContainerLight,
    onPrimaryContainer = OmniBrandColors.OnYellow,
    secondary = Color(0xFF52525B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E4E7),
    onSecondaryContainer = Color(0xFF18181B),
    tertiary = Color(0xFF713F12),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF9C3),
    onTertiaryContainer = Color(0xFF422006),
    background = OmniBrandColors.LightBackground,
    onBackground = OmniBrandColors.LightOnSurface,
    surface = OmniBrandColors.LightSurface,
    onSurface = OmniBrandColors.LightOnSurface,
    surfaceVariant = OmniBrandColors.LightSurfaceLow,
    onSurfaceVariant = OmniBrandColors.LightOnSurfaceVariant,
    surfaceContainerLowest = OmniBrandColors.LightSurfaceLowest,
    surfaceContainerLow = OmniBrandColors.LightSurfaceLow,
    surfaceContainer = OmniBrandColors.LightSurfaceContainer,
    surfaceContainerHigh = OmniBrandColors.LightSurfaceHigh,
    surfaceContainerHighest = OmniBrandColors.LightSurfaceHighest,
    outline = OmniBrandColors.LightOutline,
    outlineVariant = OmniBrandColors.LightOutlineVariant,
    error = OmniBrandColors.ErrorLight,
    onError = Color.White,
    errorContainer = OmniBrandColors.ErrorContainerLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

val OmniShizukuDarkColorScheme: ColorScheme = darkColorScheme(
    primary = OmniBrandColors.YellowPrimary,
    onPrimary = OmniBrandColors.OnYellow,
    primaryContainer = OmniBrandColors.YellowContainerDark,
    onPrimaryContainer = OmniBrandColors.YellowLight,
    secondary = Color(0xFFA1A1AA),
    onSecondary = Color(0xFF18181B),
    secondaryContainer = Color(0xFF27272A),
    onSecondaryContainer = Color(0xFFF4F4F5),
    tertiary = Color(0xFFFACC15),
    onTertiary = Color(0xFF422006),
    tertiaryContainer = Color(0xFF3F2305),
    onTertiaryContainer = Color(0xFFFEF08A),
    background = OmniBrandColors.DarkBackground,
    onBackground = OmniBrandColors.DarkOnSurface,
    surface = OmniBrandColors.DarkSurface,
    onSurface = OmniBrandColors.DarkOnSurface,
    surfaceVariant = OmniBrandColors.DarkSurfaceLow,
    onSurfaceVariant = OmniBrandColors.DarkOnSurfaceVariant,
    surfaceContainerLowest = OmniBrandColors.DarkSurfaceLowest,
    surfaceContainerLow = OmniBrandColors.DarkSurfaceLow,
    surfaceContainer = OmniBrandColors.DarkSurfaceContainer,
    surfaceContainerHigh = OmniBrandColors.DarkSurfaceHigh,
    surfaceContainerHighest = OmniBrandColors.DarkSurfaceHighest,
    outline = OmniBrandColors.DarkOutline,
    outlineVariant = OmniBrandColors.DarkOutlineVariant,
    error = OmniBrandColors.ErrorDark,
    onError = Color(0xFF450A0A),
    errorContainer = OmniBrandColors.ErrorContainerDark,
    onErrorContainer = Color(0xFFFECACA)
)

val OmniShizukuAmoledColorScheme: ColorScheme = OmniShizukuDarkColorScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceBright = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color.Black,
    surfaceContainer = Color.Black,
    surfaceContainerHigh = Color.Black,
    surfaceContainerHighest = Color.Black
)
