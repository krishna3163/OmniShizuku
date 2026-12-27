// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GhostNetworkMaskTest {

    @Test
    fun parseBinaryMask() {
        val output = "getAllowedNetworkTypesForReason - user: 01000001000000000000"
        assertEquals(GhostNetworkMask.LTE_ONLY, GhostNetworkMask.parse(output))
    }

    @Test
    fun parseHexMask() {
        val expected = java.lang.Long.toBinaryString(0x41000L).padStart(20, '0')
        assertEquals(expected, GhostNetworkMask.parse("allowedNetworkTypes=0x41000"))
    }

    @Test
    fun parseDecimalMask() {
        val expected = java.lang.Long.toBinaryString(851967L).padStart(20, '0')
        assertEquals(expected, GhostNetworkMask.parse("bitmask: 851967"))
    }

    @Test
    fun parseLabelList() {
        val parsed = GhostNetworkMask.parse("LTE|NR")
        assertEquals(GhostNetworkMask.fromTypes(setOf(13, 20)), parsed)
    }

    @Test
    fun parseInvalidReturnsNull() {
        assertNull(GhostNetworkMask.parse("unknown output with no mask"))
    }

    @Test
    fun blocksLegacyVoiceDetectsLteOnly() {
        assertTrue(GhostNetworkMask.blocksLegacyVoice(GhostNetworkMask.LTE_ONLY))
        assertFalse(GhostNetworkMask.blocksLegacyVoice(GhostNetworkMask.FALLBACK_ALL))
    }
}
