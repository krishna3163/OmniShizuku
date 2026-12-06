package moe.shizuku.plugin.debloater

import org.junit.Assert.assertEquals
import org.junit.Test

class UadModelsTest {

    @Test
    fun parsesUadRemovalTiersCaseInsensitively() {
        assertEquals(UadRemoval.RECOMMENDED, UadRemoval.fromString("Recommended"))
        assertEquals(UadRemoval.ADVANCED, UadRemoval.fromString(" advanced "))
        assertEquals(UadRemoval.EXPERT, UadRemoval.fromString("EXPERT"))
        assertEquals(UadRemoval.UNSAFE, UadRemoval.fromString("unsafe"))
        assertEquals(UadRemoval.SYSTEM, UadRemoval.fromString("system"))
        assertEquals(UadRemoval.UNKNOWN, UadRemoval.fromString(null))
    }

    @Test
    fun mapsUadRemovalToRemovalRisk() {
        val app = DebloatApp(
            packageName = "com.example.framework",
            label = "Framework",
            isSystem = true,
            state = AppState.ACTIVE,
            uadEntry = UadEntry(packageName = "com.example.framework", removal = UadRemoval.UNSAFE)
        )
        assertEquals(RemovalRisk.CRITICAL, app.removalRisk)
    }
}
