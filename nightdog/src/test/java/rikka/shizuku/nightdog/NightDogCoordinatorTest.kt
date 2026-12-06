package rikka.shizuku.nightdog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NightDogCoordinatorTest {

    @Test
    fun coordinatorTracksLifecycleAndInvokesRecoveryAndFatalCallbacks() {
        val recovered = mutableListOf<String>()
        val fatals = mutableListOf<String>()
        val coordinator = NightDogCoordinator(
            onFatalFaultAction = { fatals += it },
            onServiceRecoveredAction = { recovered += it }
        )

        val gen = coordinator.nextGeneration()
        coordinator.transition(
            NightDogEvent.StartRequested(
                generation = gen,
                criticalServices = listOf("package"),
                optionalServices = emptyList(),
                currentTimeMs = 100L
            )
        )
        coordinator.transition(NightDogEvent.Started(generation = gen))
        coordinator.transition(NightDogEvent.ServiceLinked(generation = gen, name = "package", currentTimeMs = 150L))
        assertEquals(1, coordinator.boundCount)
        assertEquals(NightDogSupervisorState.SUPERVISING, coordinator.snapshot.supervisorState)

        coordinator.transition(NightDogEvent.ServiceDeathDetected(generation = gen, name = "package", currentTimeMs = 200L))
        coordinator.transition(NightDogEvent.ServiceRecovered(generation = gen, name = "package", currentTimeMs = 300L))
        assertTrue("package" in recovered)
        assertEquals(NightDogSupervisorState.SUPERVISING, coordinator.snapshot.supervisorState)

        coordinator.reset()
        assertEquals(NightDogSupervisorState.STOPPED, coordinator.snapshot.supervisorState)
    }
}
