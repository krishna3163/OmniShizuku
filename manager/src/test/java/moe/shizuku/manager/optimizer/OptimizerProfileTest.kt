package moe.shizuku.manager.optimizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OptimizerProfileTest {

    @Test
    fun performanceProfilesHaveUniqueIdsAndExpectedOrder() {
        val profiles = PerformanceProfile.entries
        assertEquals(4, profiles.size)
        assertEquals(profiles.size, profiles.map { it.id }.toSet().size)
        assertTrue(profiles.all { it.title.isNotBlank() && it.desc.isNotBlank() })
        assertEquals(0, PerformanceProfile.BALANCED.id)
        assertEquals(1, PerformanceProfile.PERFORMANCE.id)
    }
}
