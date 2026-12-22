package moe.shizuku.manager.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * OmniShizuku Material 3 Expressive typography hierarchy.
 *
 * Uses clear display-to-body contrast, emphasized headline weights for screen titles,
 * and readable line heights/tracking for metadata, badges, and terminal output.
 * Scales cleanly with Android system font scaling and optional in-app [fontScale].
 */
val OmniShizukuTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 48.sp,
        lineHeight = 56.sp,
        letterSpacing = (-0.5).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.25).sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
        letterSpacing = 0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.25).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)

/** Monospace text style for terminal logs, shell scripts, and module runner output. */
val OmniMonoTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Normal,
    fontSize = 12.5.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.sp
)

fun Typography.scaledBy(factor: Float): Typography {
    val safe = factor.coerceIn(0.8f, 1.5f)
    if (safe == 1.0f) return this
    return Typography(
        displayLarge = displayLarge.copy(fontSize = (displayLarge.fontSize.value * safe).sp),
        displayMedium = displayMedium.copy(fontSize = (displayMedium.fontSize.value * safe).sp),
        displaySmall = displaySmall.copy(fontSize = (displaySmall.fontSize.value * safe).sp),
        headlineLarge = headlineLarge.copy(fontSize = (headlineLarge.fontSize.value * safe).sp),
        headlineMedium = headlineMedium.copy(fontSize = (headlineMedium.fontSize.value * safe).sp),
        headlineSmall = headlineSmall.copy(fontSize = (headlineSmall.fontSize.value * safe).sp),
        titleLarge = titleLarge.copy(fontSize = (titleLarge.fontSize.value * safe).sp),
        titleMedium = titleMedium.copy(fontSize = (titleMedium.fontSize.value * safe).sp),
        titleSmall = titleSmall.copy(fontSize = (titleSmall.fontSize.value * safe).sp),
        bodyLarge = bodyLarge.copy(fontSize = (bodyLarge.fontSize.value * safe).sp),
        bodyMedium = bodyMedium.copy(fontSize = (bodyMedium.fontSize.value * safe).sp),
        bodySmall = bodySmall.copy(fontSize = (bodySmall.fontSize.value * safe).sp),
        labelLarge = labelLarge.copy(fontSize = (labelLarge.fontSize.value * safe).sp),
        labelMedium = labelMedium.copy(fontSize = (labelMedium.fontSize.value * safe).sp),
        labelSmall = labelSmall.copy(fontSize = (labelSmall.fontSize.value * safe).sp)
    )
}
