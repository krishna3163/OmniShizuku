package moe.shizuku.plugin.shizutools.themepatcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePatcherCoordinatorTest {

    @Test
    fun coordinatorProgressesThroughStartCancelAndReset() {
        val coordinator = ThemePatcherCoordinator()
        val transitions = mutableListOf<ThemePatcherState>()

        coordinator.addListener { _, _, _ -> error("listener failure should be isolated") }
        coordinator.addListener { _, next, _ -> transitions.add(next.state) }

        val gen = coordinator.nextGeneration()
        assertEquals(1L, gen)

        coordinator.transition(
            ThemePatcherEvent.StartRequested(
                generation = gen,
                storePackages = listOf("com.heytap.themestore"),
                timeoutDeadlineMs = 60_000L,
                currentTimeMs = 1000L
            )
        )
        assertTrue(coordinator.isRunning)
        assertEquals(ThemePatcherState.WATCHING_FOR_TRIAL, coordinator.state)

        coordinator.cancel()
        assertEquals(ThemePatcherState.CANCELLED, coordinator.state)
        assertFalse(coordinator.isRunning)

        coordinator.reset()
        assertEquals(ThemePatcherState.IDLE, coordinator.state)
        assertTrue(transitions.contains(ThemePatcherState.WATCHING_FOR_TRIAL))
        assertTrue(transitions.contains(ThemePatcherState.CANCELLED))
    }
}
