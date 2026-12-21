package moe.shizuku.manager.module

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AxServiceLifecycleTest {

    @Test
    fun lifecycleTransitionsFollowExplicitStateMachine() {
        assertTrue(AxServiceLifecycle.canTransition(ServiceLifecycleState.INSTALLED, ServiceLifecycleState.STARTING))
        assertTrue(AxServiceLifecycle.canTransition(ServiceLifecycleState.STARTING, ServiceLifecycleState.RUNNING))
        assertTrue(AxServiceLifecycle.canTransition(ServiceLifecycleState.RUNNING, ServiceLifecycleState.STOPPING))
        assertTrue(AxServiceLifecycle.canTransition(ServiceLifecycleState.STOPPING, ServiceLifecycleState.STOPPED))
        assertFalse(AxServiceLifecycle.canTransition(ServiceLifecycleState.NOT_INSTALLED, ServiceLifecycleState.RUNNING))
        assertFalse(AxServiceLifecycle.canTransition(ServiceLifecycleState.INSTALLED, ServiceLifecycleState.STOPPING))
    }

    @Test
    fun ownerVerifiedCommandsPreventBroadKillAndTrackOwnerToken() {
        val start = AxServiceLifecycle.buildOwnerTaggedStartCommand(
            scriptPath = "/data/local/tmp/simple_perf/service.sh",
            pidFile = "/data/local/tmp/simple_perf/logs/service.pid",
            logFile = "/data/local/tmp/simple_perf/logs/service-last.log",
            ownerToken = "omni_simple_perf_tok123"
        )
        assertTrue(start.contains("OMNISHIZUKU_SERVICE_OWNER='omni_simple_perf_tok123'"))
        assertTrue(start.contains("ALREADY_RUNNING:"))
        assertTrue(start.contains("STARTED:"))

        val stop = AxServiceLifecycle.buildOwnerVerifiedStopCommand(
            pidFile = "/data/local/tmp/simple_perf/logs/service.pid",
            ownerToken = "omni_simple_perf_tok123"
        )
        assertTrue(stop.contains("OWNER_MISMATCH:"))
        assertTrue(stop.contains("STOPPED:"))
        assertTrue(stop.contains("/proc/\$pid/environ"))
        assertFalse(stop.contains("pkill"))
    }
}
