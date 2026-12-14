package moe.shizuku.manager.home

import moe.shizuku.manager.ui.Detail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavBarConfigStoreTest {

    @Test
    fun defaultNavSlotsBalanceCleanlyAndPinnedDolphyResolves() {
        assertEquals(5, NavBarConfigStore.DEFAULT_IDS.size)
        assertTrue(
            "Expected Detail.DOLPHY in AVAILABLE_PINNABLE_LABS",
            NavBarConfigStore.AVAILABLE_PINNABLE_LABS.any { it.detail == Detail.DOLPHY && it.label == "Dolphy" }
        )

        val core = NavBarConfigStore.coreTabs("Home", "Modules", "System", "Device", "Settings")
        val defaultResolved = NavBarConfigStore.resolveSlots(NavBarConfigStore.DEFAULT_IDS, core)
        assertEquals(5, defaultResolved.size)

        val customResolved = NavBarConfigStore.resolveSlots(
            listOf("tab:0", "tab:1", "tab:2", "lab:DOLPHY", "tab:4"),
            core
        )
        assertTrue(customResolved.any { it is NavSlot.PinnedLab && it.detail == Detail.DOLPHY })
    }
}
