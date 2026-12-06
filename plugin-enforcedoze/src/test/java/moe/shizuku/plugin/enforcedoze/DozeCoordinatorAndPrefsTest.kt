package moe.shizuku.plugin.enforcedoze

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DozeCoordinatorAndPrefsTest {

    @Test
    fun coordinatorDispatchesTransitionsAndSurvivesThrowingListener() {
        val coordinator = DozeCoordinator()
        val observed = mutableListOf<DozeState>()

        coordinator.addListener { _, _, _ -> error("boom") }
        coordinator.addListener { _, next, _ -> observed.add(next.state) }

        val started = coordinator.transition(
            DozeEvent.ServiceStarted(
                isScreenOn = true,
                isCharging = false
            )
        )
        assertEquals(DozeState.INACTIVE, started.state)

        val entering = coordinator.transition(
            DozeEvent.ScreenTurnedOff(
                isCharging = false,
                isCallActive = false,
                delayMs = 0L,
                currentTimeMs = 2000L
            )
        )
        assertEquals(DozeState.ENTERING_DOZE, coordinator.state)

        coordinator.transition(
            DozeEvent.DozeApplied(
                generation = entering.generation,
                idleMode = "IDLE",
                wakeLockAcquired = true
            )
        )
        assertTrue(coordinator.isDozing)
        assertEquals(DozeState.DEEP_DOZING, coordinator.state)

        coordinator.stopService()
        assertFalse(coordinator.isDozing)
        assertEquals(DozeState.INACTIVE, coordinator.state)

        coordinator.reset()
        assertEquals(DozeState.INACTIVE, coordinator.state)
        assertTrue(observed.contains(DozeState.DEEP_DOZING))
    }

    @Test
    fun deviceRadioSnapshotRestoresOnlyModifiedSettings() {
        val before = DeviceRadioSnapshot(
            wifiEnabled = true,
            bluetoothEnabled = false,
            modifiedSettings = setOf(DeviceRadioSnapshot.SETTING_WIFI)
        )
        val live = DeviceRadioSnapshot(
            wifiEnabled = false,
            bluetoothEnabled = false
        )
        assertEquals(
            setOf(DeviceRadioSnapshot.SETTING_WIFI),
            before.computeRequiredRestorations(live)
        )
    }
}
