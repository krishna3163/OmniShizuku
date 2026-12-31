package moe.shizuku.manager.labs.localvpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalVpnStateMachineTest {

    @Test
    fun validLifecycleTransitionsSucceed() {
        assertTrue(TunnelStateMachine.canTransition(TunnelState.DISCONNECTED, TunnelState.PREPARING))
        assertTrue(TunnelStateMachine.canTransition(TunnelState.PREPARING, TunnelState.CONNECTING))
        assertTrue(TunnelStateMachine.canTransition(TunnelState.CONNECTING, TunnelState.CONNECTED))
        assertTrue(TunnelStateMachine.canTransition(TunnelState.CONNECTED, TunnelState.PAUSED))
        assertTrue(TunnelStateMachine.canTransition(TunnelState.PAUSED, TunnelState.CONNECTED))
        assertTrue(TunnelStateMachine.canTransition(TunnelState.CONNECTED, TunnelState.STOPPING))
        assertTrue(TunnelStateMachine.canTransition(TunnelState.STOPPING, TunnelState.DISCONNECTED))
    }

    @Test
    fun invalidTransitionsAreBlocked() {
        assertFalse(TunnelStateMachine.canTransition(TunnelState.DISCONNECTED, TunnelState.PAUSED))
        assertFalse(TunnelStateMachine.canTransition(TunnelState.STOPPING, TunnelState.CONNECTED))
        assertEquals(TunnelState.DISCONNECTED, TunnelStateMachine.transition(TunnelState.DISCONNECTED, TunnelState.PAUSED))
    }

    @Test
    fun repeatedStateIsIdempotent() {
        assertEquals(TunnelState.DISCONNECTED, TunnelStateMachine.transition(TunnelState.DISCONNECTED, TunnelState.DISCONNECTED))
        assertEquals(TunnelState.CONNECTED, TunnelStateMachine.transition(TunnelState.CONNECTED, TunnelState.CONNECTED))
    }

    @Test
    fun profileDiffReportsExactChanges() {
        val current = LocalVpnConfig(
            activeProfileId = NetworkProfileId.BALANCED,
            dnsMode = DnsMode.DOH,
            selectedEndpointId = "cloudflare",
            enabledCategories = setOf(BlockCategory.ADS, BlockCategory.TRACKERS),
            mtu = 1500
        )
        val privacy = LocalVpnRepository.BUILT_IN_PROFILES.first { it.id == NetworkProfileId.PRIVACY }
        val diffs = LocalVpnRepository.computeProfileDiff(current, privacy)
        assertTrue(diffs.any { it.setting == "DNS Resolver" && it.beforeValue == "cloudflare" && it.afterValue == "quad9" })
        assertTrue(diffs.any { it.setting == "TUN MTU" && it.beforeValue == "1500" && it.afterValue == "1400" })
        assertTrue(diffs.any { it.setting == "Block Categories" })
    }
}
