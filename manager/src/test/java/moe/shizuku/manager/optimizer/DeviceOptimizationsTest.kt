package moe.shizuku.manager.optimizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceOptimizationsTest {

    @Test
    fun `optimization catalog covers all six domain categories`() {
        val allSpecs = DeviceOptimizations.specs()
        val categories = allSpecs.map { it.category }.toSet()
        assertEquals(OptimizationCategory.entries.toSet(), categories)
        assertTrue(allSpecs.size >= 20)
    }

    @Test
    fun `dangerous hwui and surfaceflinger renderer props remain read-only`() {
        val hwui = DeviceOptimizations.specs().first { it.id == "gpu_hw2d_vulkan" }
        val sf = DeviceOptimizations.specs().first { it.id == "gpu_comp_force" }
        assertNull(hwui.applyCommand)
        assertNull(sf.applyCommand)
    }
}
