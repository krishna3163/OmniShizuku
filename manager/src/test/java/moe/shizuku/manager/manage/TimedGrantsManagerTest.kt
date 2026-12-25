// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.manage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimedGrantsManagerTest {

    @Test
    fun fiveMinuteGrantExpiresAtMonotonicDeadline() {
        var elapsed = 1_000L
        val mgr = TimedGrantsManager({ elapsed }, { "boot-uuid-1" })
        val lease = mgr.grant(10200, "com.example.app", TimedGrantOption.ALLOW_FIVE_MINUTES)
        assertNotNull(lease)
        assertTrue(mgr.authorize(10200))

        elapsed += 5 * 60 * 1000L
        assertFalse(mgr.authorize(10200))
        assertEquals(0, mgr.activeLeases().size)
    }

    @Test
    fun allowOnceIsConsumedAfterSingleAuthorization() {
        val mgr = TimedGrantsManager({ 500L }, { "boot-uuid-1" })
        mgr.grant(10300, "com.example.once", TimedGrantOption.ALLOW_ONCE)
        assertTrue(mgr.authorize(10300))
        assertFalse(mgr.authorize(10300))
    }

    @Test
    fun bootIdMismatchImmediatelyInvalidatesLease() {
        var bootId = "boot-uuid-A"
        val mgr = TimedGrantsManager({ 1000L }, { bootId })
        mgr.grant(10400, "com.example.app", TimedGrantOption.ALLOW_FIVE_MINUTES)
        assertTrue(mgr.authorize(10400))

        bootId = "boot-uuid-B"
        assertFalse(mgr.authorize(10400))
    }

    @Test
    fun elapsedCounterRollbackInvalidatesLease() {
        var elapsed = 10_000L
        val mgr = TimedGrantsManager({ elapsed }, { "boot-uuid-1" })
        mgr.grant(10500, "com.example.app", TimedGrantOption.CUSTOM_EXPIRY, customDurationMs = 60_000L)
        assertTrue(mgr.authorize(10500))

        elapsed = 5_000L
        assertFalse(mgr.authorize(10500))
    }
}
