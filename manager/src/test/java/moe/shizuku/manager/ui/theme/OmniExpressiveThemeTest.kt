package moe.shizuku.manager.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class OmniExpressiveThemeTest {

    private fun contrastRatio(a: Color, b: Color): Float {
        val l1 = max(a.luminance(), b.luminance())
        val l2 = min(a.luminance(), b.luminance())
        return (l1 + 0.05f) / (l2 + 0.05f)
    }

    @Test
    fun primaryAndSurfacePairsMeetWcagContrast() {
        assertTrue(
            "Light primary/onPrimary contrast too low",
            contrastRatio(OmniShizukuLightColorScheme.primary, OmniShizukuLightColorScheme.onPrimary) >= 4.5f
        )
        assertTrue(
            "Light surface/onSurface contrast too low",
            contrastRatio(OmniShizukuLightColorScheme.surface, OmniShizukuLightColorScheme.onSurface) >= 4.5f
        )
        assertTrue(
            "Dark primary/onPrimary contrast too low",
            contrastRatio(OmniShizukuDarkColorScheme.primary, OmniShizukuDarkColorScheme.onPrimary) >= 4.5f
        )
        assertTrue(
            "Dark surface/onSurface contrast too low",
            contrastRatio(OmniShizukuDarkColorScheme.surface, OmniShizukuDarkColorScheme.onSurface) >= 4.5f
        )
    }

    @Test
    fun amoledSchemeUsesPureBlackSurfaces() {
        assertEquals(Color.Black, OmniShizukuAmoledColorScheme.background)
        assertEquals(Color.Black, OmniShizukuAmoledColorScheme.surface)
        assertEquals(Color.Black, OmniShizukuAmoledColorScheme.surfaceContainer)
    }

    @Test
    fun semanticColorsResolveForLightDarkAndAmoled() {
        assertEquals(
            OmniLightSemanticColors,
            resolveOmniSemanticColors(isDark = false, isAmoled = false)
        )
        assertEquals(
            OmniDarkSemanticColors,
            resolveOmniSemanticColors(isDark = true, isAmoled = false)
        )
        assertEquals(
            OmniDarkSemanticColors,
            resolveOmniSemanticColors(isDark = true, isAmoled = true)
        )
        assertEquals(
            OmniDarkSemanticColors,
            resolveOmniSemanticColors(isDark = false, isAmoled = true)
        )
    }

    @Test
    fun typographyHierarchyDecreasesDisplayToBody() {
        assertTrue(OmniShizukuTypography.displayLarge.fontSize > OmniShizukuTypography.headlineLarge.fontSize)
        assertTrue(OmniShizukuTypography.headlineLarge.fontSize > OmniShizukuTypography.titleLarge.fontSize)
        assertTrue(OmniShizukuTypography.titleLarge.fontSize > OmniShizukuTypography.bodyLarge.fontSize)
        assertTrue(OmniShizukuTypography.bodyLarge.fontSize > OmniShizukuTypography.bodySmall.fontSize)
    }

    @Test
    fun motionDurationsAndTouchTargetRespectStandards() {
        assertTrue(OmniMotion.DurationShortMs < OmniMotion.DurationMediumMs)
        assertTrue(OmniMotion.DurationMediumMs < OmniMotion.DurationLongMs)
        assertTrue(OmniSpacing.TouchTargetMin >= 48.dp)
        assertEquals(0, OmniMotion.fastEffectsTween<Float>(reducedMotion = true).durationMillis)
    }
}
