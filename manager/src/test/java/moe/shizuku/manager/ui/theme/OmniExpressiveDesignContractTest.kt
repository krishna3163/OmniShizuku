package moe.shizuku.manager.ui.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM design contract tests for OmniShizuku's Material 3 Expressive system.
 * Guards spacing tokens, shape preferences, typography scaling clamps, and reduced-motion specs.
 */
class OmniExpressiveDesignContractTest {

    @Test
    fun spacingScaleIncreasesMonotonically() {
        assertTrue(OmniSpacing.Xxs < OmniSpacing.Xs)
        assertTrue(OmniSpacing.Xs < OmniSpacing.Sm)
        assertTrue(OmniSpacing.Sm < OmniSpacing.Md)
        assertTrue(OmniSpacing.Md < OmniSpacing.Lg)
        assertTrue(OmniSpacing.Lg < OmniSpacing.Xl)
        assertTrue(OmniSpacing.Xl < OmniSpacing.Xxl)
        assertTrue(OmniSpacing.Xxl < OmniSpacing.Xxxl)
        assertEquals(48.dp, OmniSpacing.TouchTargetMin)
    }

    @Test
    fun typographyScaledByClampsToReadableBounds() {
        val minScaled = OmniShizukuTypography.scaledBy(0.2f)
        val expectedMin = OmniShizukuTypography.bodyMedium.fontSize.value * 0.8f
        assertEquals(expectedMin, minScaled.bodyMedium.fontSize.value, 0.01f)

        val maxScaled = OmniShizukuTypography.scaledBy(3.0f)
        val expectedMax = OmniShizukuTypography.bodyMedium.fontSize.value * 1.5f
        assertEquals(expectedMax, maxScaled.bodyMedium.fontSize.value, 0.01f)

        val identity = OmniShizukuTypography.scaledBy(1.0f)
        assertEquals(OmniShizukuTypography.bodyMedium.fontSize, identity.bodyMedium.fontSize)
    }

    @Test
    fun shapePreferenceMappingReturnsExpectedScales() {
        assertEquals(OmniShizukuShapes, OmniShapes.forPreference("Default"))
        val small = OmniShapes.forPreference("Small")
        val large = OmniShapes.forPreference("Large")
        val extraLarge = OmniShapes.forPreference("ExtraLarge")
        val full = OmniShapes.forPreference("Full")

        assertTrue(small != large)
        assertTrue(large != extraLarge)
        assertTrue(extraLarge != full)
    }
}
