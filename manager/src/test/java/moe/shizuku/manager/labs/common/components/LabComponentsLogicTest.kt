// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * Copyright (C) 2026 OmniShizuku Contributors
 */

package moe.shizuku.manager.labs.common.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabComponentsLogicTest {

    @Test
    fun sliderSpec_clampsAndSnapsToStep() {
        val spec = LabSliderSpec(
            min = -12f,
            max = 12f,
            step = 0.5f,
            defaultValue = 0f,
            unit = "dB",
            decimals = 1
        )

        assertEquals(-12f, spec.normalize(-20f), 0.001f)
        assertEquals(12f, spec.normalize(99f), 0.001f)
        assertEquals(3.5f, spec.normalize(3.62f), 0.001f)
        assertEquals(0f, spec.normalize(Float.NaN), 0.001f)
        assertEquals(0f, spec.normalize(Float.POSITIVE_INFINITY), 0.001f)
        assertEquals(47, spec.sliderSteps)
    }

    @Test
    fun sliderSpec_formatsValuesAndUnits() {
        val speedSpec = LabSliderSpec(min = 0f, max = 10f, step = 0.5f, defaultValue = 1f, unit = "x", decimals = 1)
        assertEquals("1.5x", speedSpec.format(1.5f))

        val percentSpec = LabSliderSpec(min = 0f, max = 100f, step = 1f, defaultValue = 0f, unit = "%", decimals = 0)
        assertEquals("45%", percentSpec.format(45.2f))

        val dbSpec = LabSliderSpec(min = -12f, max = 12f, step = 0.5f, defaultValue = 0f, unit = "dB", decimals = 1)
        assertEquals("-3.0 dB", dbSpec.format(-3f))
    }

    @Test
    fun sliderSpec_parsesValidInputAndRejectsInvalidText() {
        val spec = LabSliderSpec(min = 0f, max = 100f, step = 5f, defaultValue = 20f, unit = "%", decimals = 0)

        assertEquals(25f, spec.parseInput("24%"))
        assertEquals(100f, spec.parseInput("150"))
        assertEquals(0f, spec.parseInput("-10"))
        assertNull(spec.parseInput(""))
        assertNull(spec.parseInput("abc"))
        assertNull(spec.parseInput("NaN"))
    }

    @Test
    fun sliderSpec_detectsDefaultValue() {
        val spec = LabSliderSpec(min = 0f, max = 100f, step = 1f, defaultValue = 50f, unit = "%", decimals = 0)

        assertTrue(spec.isDefault(50f))
        assertFalse(spec.isDefault(55f))
    }

    @Test
    fun operationState_classifiesBusyAndTerminalStates() {
        assertTrue(LabOperationState.CHECKING_CAPABILITY.isBusy)
        assertTrue(LabOperationState.WAITING_FOR_PERMISSION.isBusy)
        assertTrue(LabOperationState.RUNNING.isBusy)
        assertTrue(LabOperationState.ROLLING_BACK.isBusy)
        assertFalse(LabOperationState.IDLE.isBusy)
        assertFalse(LabOperationState.SUCCESS.isBusy)

        assertTrue(LabOperationState.SUCCESS.isTerminal)
        assertTrue(LabOperationState.FAILED.isTerminal)
        assertTrue(LabOperationState.CANCELLED.isTerminal)
        assertFalse(LabOperationState.RUNNING.isTerminal)
        assertFalse(LabOperationState.IDLE.isTerminal)
    }

    @Test(expected = IllegalArgumentException::class)
    fun sliderSpec_rejectsInvalidBounds() {
        LabSliderSpec(min = 10f, max = 5f, step = 1f, defaultValue = 7f)
    }
}
