package moe.shizuku.manager.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuAppsTest {

    @Test
    fun fallbackDirectoryContainsValidUniqueGithubUrlsAndKeyCompanionApps() {
        val apps = ShizukuApps.fallback
        assertTrue(apps.size >= 10)
        assertEquals(apps.size, apps.map { it.name.lowercase() }.toSet().size)
        for (app in apps) {
            assertTrue(app.name.isNotBlank())
            assertTrue(app.summary.isNotBlank())
            assertTrue("Expected HTTPS URL for ${app.name}: ${app.url}", app.url.startsWith("https://"))
        }
        val names = apps.map { it.name }.toSet()
        assertTrue("ShizuTools" in names)
        assertTrue("ShizuStore" in names)
        assertTrue("Canta" in names)
    }

    @Test
    fun randomPickHonorsPoolBounds() {
        assertTrue(ShizukuApps.randomPick(emptyList<String>(), 3).isEmpty())
        val two = listOf("a", "b")
        assertEquals(two.toSet(), ShizukuApps.randomPick(two, 5).toSet())
        val five = listOf("1", "2", "3", "4", "5")
        assertEquals(3, ShizukuApps.randomPick(five, 3).size)
    }
}
