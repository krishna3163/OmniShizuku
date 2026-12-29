// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.hid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HidKeyValidatorTest {

    @Test
    fun validateAllowlistedKeyCode_acceptsBenignPresets() {
        val preset = HidKeyValidator.validateAllowlistedKeyCode(85).getOrThrow()
        assertEquals("KEYCODE_MEDIA_PLAY_PAUSE", preset.keyName)
        assertTrue(HidKeyValidator.isAllowlistedKeyCode(24))
    }

    @Test
    fun validateAllowlistedKeyCode_rejectsUnknownOrNegativeCodes() {
        assertFalse(HidKeyValidator.isAllowlistedKeyCode(-1))
        assertFalse(HidKeyValidator.isAllowlistedKeyCode(999))
        assertTrue(HidKeyValidator.validateAllowlistedKeyCode(999).isFailure)
    }

    @Test
    fun sanitizeLabel_stripsControlCharactersAndTruncates() {
        assertEquals("KEY_OK", HidKeyValidator.sanitizeLabel("KEY\u0000_\nOK\u007F"))
        assertEquals(10, HidKeyValidator.sanitizeLabel("A".repeat(20), maxLength = 10).length)
    }

    @Test
    fun formatEventSummary_formatsReadableLine() {
        val event = HidKeyEventLog(
            id = 1L,
            timestampMs = 1_700_000_000_000L,
            action = "DOWN",
            keyName = "KEYCODE_DPAD_UP",
            keyCode = 19,
            scanCode = 103,
            sourceLabel = "Hardware",
            allowlisted = true,
        )
        assertEquals(
            "DOWN KEYCODE_DPAD_UP (code=19, scan=103, src=Hardware)",
            HidKeyValidator.formatEventSummary(event),
        )
    }
}
