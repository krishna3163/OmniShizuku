// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.theme

import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.components.core.OmniComponentSize
import moe.shizuku.manager.ui.components.core.OmniInteractionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OmniDesignTokensTest {

    @Test
    fun legacyOmniTokensDelegateToCentralOmniDesignTokens() {
        assertEquals(OmniDesignTokens.spacing.Xxs, OmniTokens.spaceXXS)
        assertEquals(OmniDesignTokens.spacing.Xs, OmniTokens.spaceXS)
        assertEquals(OmniDesignTokens.spacing.Sm, OmniTokens.spaceS)
        assertEquals(OmniDesignTokens.spacing.Md, OmniTokens.spaceM)
        assertEquals(OmniDesignTokens.spacing.Lg, OmniTokens.spaceL)
        assertEquals(OmniDesignTokens.spacing.Xl, OmniTokens.spaceXL)
        assertEquals(OmniDesignTokens.spacing.Xxl, OmniTokens.space2XL)
        assertEquals(OmniDesignTokens.spacing.Xxxl, OmniTokens.space3XL)

        assertEquals(OmniDesignTokens.dimensions.Hairline, OmniTokens.hairlineWidth)
        assertEquals(OmniDesignTokens.touchTargets.Min, OmniTokens.touchTargetMin)

        assertEquals(OmniDesignTokens.motion.DurationShortMs, OmniTokens.motionFastMs)
        assertEquals(OmniDesignTokens.motion.DurationMediumMs, OmniTokens.motionStandardMs)
        assertEquals(OmniDesignTokens.motion.DurationLongMs, OmniTokens.motionSlowMs)
    }

    @Test
    fun touchTargetsAndDimensionsRespectAccessibilityFloors() {
        assertTrue(OmniDesignTokens.touchTargets.Min >= 48.dp)
        assertTrue(OmniDesignTokens.touchTargets.Comfortable >= OmniDesignTokens.touchTargets.Min)
        assertTrue(OmniDesignTokens.dimensions.ButtonHeightSmall < OmniDesignTokens.dimensions.ButtonHeightMedium)
        assertTrue(OmniDesignTokens.dimensions.ButtonHeightMedium < OmniDesignTokens.dimensions.ButtonHeightLarge)
        assertTrue(OmniDesignTokens.iconSizes.Sm < OmniDesignTokens.iconSizes.Md)
        assertTrue(OmniDesignTokens.iconSizes.Md < OmniDesignTokens.iconSizes.Lg)
    }

    @Test
    fun semanticColorsResolveProperlyAcrossLightDarkAndAmoled() {
        val light = resolveOmniSemanticColors(isDark = false, isAmoled = false)
        val dark = resolveOmniSemanticColors(isDark = true, isAmoled = false)
        val amoled = resolveOmniSemanticColors(isDark = false, isAmoled = true)

        assertEquals(OmniLightSemanticColors, light)
        assertEquals(OmniDarkSemanticColors, dark)
        assertEquals(OmniDarkSemanticColors, amoled)
        assertNotEquals(light.success, dark.success)
    }

    @Test
    fun interactionStateTransitionsExposeCorrectInteractivity() {
        assertTrue(OmniInteractionState.Ready.isInteractive)
        assertFalse(OmniInteractionState.Loading.isInteractive)
        assertFalse(OmniInteractionState.Disabled.isInteractive)
        assertFalse(OmniInteractionState.Error("boom").isInteractive)
        assertEquals(3, OmniComponentSize.entries.size)
    }
}
