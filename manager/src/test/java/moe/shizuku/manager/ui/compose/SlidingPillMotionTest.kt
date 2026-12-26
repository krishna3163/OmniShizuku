// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.compose

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlidingPillMotionTest {

    @Test
    fun motionSpecsRespectReducedMotionPreference() {
        assertTrue(SlidingPillMotion.floatSpec(reducedMotion = true) is SnapSpec)
        assertTrue(SlidingPillMotion.floatSpec(reducedMotion = false) is SpringSpec)
        assertTrue(SlidingPillMotion.dotAlphaSpec(reducedMotion = true) is SnapSpec)
        assertTrue(SlidingPillMotion.dotAlphaSpec(reducedMotion = false) is TweenSpec)
    }

    @Test
    fun slidingPillStateRecordsAndTrimsBounds() {
        val state = SlidingPillState()
        val rect0 = Rect(0f, 0f, 100f, 40f)
        val rect1 = Rect(108f, 0f, 220f, 40f)
        val rect2 = Rect(228f, 0f, 340f, 40f)

        state.recordBounds(0, rect0)
        state.recordBounds(1, rect1)
        state.recordBounds(2, rect2)

        assertEquals(rect0, state.boundsFor(0))
        assertEquals(rect1, state.boundsFor(1))
        assertEquals(rect2, state.boundsFor(2))

        state.trimTo(2)
        assertEquals(rect0, state.boundsFor(0))
        assertEquals(rect1, state.boundsFor(1))
        assertNull(state.boundsFor(2))
    }

    @Test
    fun slidingPillOptionUsesExpectedDefaults() {
        val option = SlidingPillOption(label = "Local")
        assertEquals("Local", option.label)
        assertNull(option.icon)
        assertTrue(option.enabled)
    }
}
