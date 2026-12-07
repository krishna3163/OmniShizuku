package moe.shizuku.manager.home

import moe.shizuku.manager.ui.Detail
import org.junit.Assert.assertTrue
import org.junit.Test

class NavBarConfigStoreTest {

    @Test
    fun defaultNavSlotsIncludeDolphyAndResolveCleanly() {
        assertTrue("Expected lab:DOLPHY in DEFAULT_IDS", "lab:DOLPHY" in NavBarConfigStore.DEFAULT_IDS)
        assertTrue(
            "Expected Detail.DOLPHY in AVAILABLE_PINNABLE_LABS",
            NavBarConfigStore.AVAILABLE_PINNABLE_LABS.any { it.detail == Detail.DOLPHY && it.label == "Dolphy" }
        )

        val core = NavBarConfigStore.coreTabs("Home", "Modules", "Labs", "Comput", "Settings")
        val resolved = NavBarConfigStore.resolveSlots(NavBarConfigStore.DEFAULT_IDS, core)
        assertTrue(resolved.any { it is NavSlot.PinnedLab && it.detail == Detail.DOLPHY })
    }
}
