// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.manage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KirizukuEngineeringTest {

    @Test
    fun validatesLoopbackEndpointsAndPorts() {
        assertTrue(LoopbackAdbDiscovery.isValidLoopbackEndpoint("127.0.0.1", 5555))
        assertTrue(LoopbackAdbDiscovery.isValidLoopbackEndpoint("localhost", 38411))
        assertFalse(LoopbackAdbDiscovery.isValidLoopbackEndpoint("192.168.1.5", 5555))
        assertFalse(LoopbackAdbDiscovery.isValidLoopbackEndpoint("127.0.0.1", 80))
        assertNull(LoopbackAdbDiscovery.parsePort("invalid"))
        assertEquals(41234, LoopbackAdbDiscovery.parsePort(" 41234 "))
    }

    @Test
    fun boundsLoopbackBackoffDuration() {
        assertEquals(1_000L, LoopbackAdbDiscovery.nextBackoffMs(0))
        assertEquals(4_000L, LoopbackAdbDiscovery.nextBackoffMs(2))
        assertEquals(30_000L, LoopbackAdbDiscovery.nextBackoffMs(10))
    }

    @Test
    fun serverUpgradeDecisionsProtectWorkingServer() {
        assertEquals(
            ServerUpgradeDecision.WAIT_FOR_INSTALL,
            ServerUpgradeVerifier.decide(10, 11, "aaa", "bbb", packageUpdateInProgress = true)
        )
        assertEquals(
            ServerUpgradeDecision.FALLBACK_KEEP_CURRENT,
            ServerUpgradeVerifier.decide(10, 11, "aaa", null, packageUpdateInProgress = false)
        )
        assertEquals(
            ServerUpgradeDecision.UP_TO_DATE,
            ServerUpgradeVerifier.decide(11, 11, "bbb", "bbb", packageUpdateInProgress = false)
        )
        assertEquals(
            ServerUpgradeDecision.UPGRADE_SAFE,
            ServerUpgradeVerifier.decide(10, 11, "aaa", "bbb", packageUpdateInProgress = false)
        )
    }
}
