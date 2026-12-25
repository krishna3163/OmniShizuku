package moe.shizuku.manager.ui.navigation

import moe.shizuku.manager.ui.components.navigation.OmniWindowTier
import moe.shizuku.manager.ui.components.navigation.resolveOmniWindowTier
import org.junit.Assert.assertEquals
import org.junit.Test

class OmniWindowTierTest {

    @Test
    fun `phone width resolves to compact`() {
        assertEquals(OmniWindowTier.COMPACT, resolveOmniWindowTier(widthDp = 360, isTelevision = false))
        assertEquals(OmniWindowTier.COMPACT, resolveOmniWindowTier(widthDp = 599, isTelevision = false))
    }

    @Test
    fun `foldable and portrait tablet resolve to medium`() {
        assertEquals(OmniWindowTier.MEDIUM, resolveOmniWindowTier(widthDp = 600, isTelevision = false))
        assertEquals(OmniWindowTier.MEDIUM, resolveOmniWindowTier(widthDp = 839, isTelevision = false))
    }

    @Test
    fun `landscape tablet and desktop resolve to expanded`() {
        assertEquals(OmniWindowTier.EXPANDED, resolveOmniWindowTier(widthDp = 840, isTelevision = false))
        assertEquals(OmniWindowTier.EXPANDED, resolveOmniWindowTier(widthDp = 1280, isTelevision = false))
    }

    @Test
    fun `television always resolves to television regardless of width`() {
        assertEquals(OmniWindowTier.TELEVISION, resolveOmniWindowTier(widthDp = 960, isTelevision = true))
        assertEquals(OmniWindowTier.TELEVISION, resolveOmniWindowTier(widthDp = 1920, isTelevision = true))
        assertEquals(OmniWindowTier.TELEVISION, resolveOmniWindowTier(widthDp = 720, isTelevision = true))
    }
}
