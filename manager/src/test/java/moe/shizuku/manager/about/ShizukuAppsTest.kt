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

    @Test
    fun parseAwesomeShizukuReadmeExtractsCategoriesSubcategoriesLicensesAndFilters() {
        val sample = """
            # awesome-shizuku

            ## Apps

            ### AI agents
            * [Agent-VScreen](https://github.com/kilolonion/agent-vscreen) - Background virtual display for AI agents `MIT`
            * [Shevery](https://github.com/HmnDev-Tech/shevery) - Should be filtered `Apache-2.0`

            ### Vendor-specific
            #### Google Pixel
            * [PixelApp](https://github.com/example/pixelapp) ✨ - Tool for Pixel devices `GPL-3.0`

            ### Closed-source apps
            * [ClosedApp](https://github.com/example/closed) - Should be skipped

            ## Development libraries
            * [LibApp](https://github.com/example/lib) - Outside Apps section
        """.trimIndent()

        val parsed = ShizukuApps.parseAwesomeShizukuReadme(sample)
        assertEquals(2, parsed.size)

        assertEquals("Agent-VScreen", parsed[0].name)
        assertEquals("AI agents", parsed[0].category)
        assertEquals("MIT", parsed[0].license)
        assertEquals("https://github.com/kilolonion/agent-vscreen", parsed[0].url)

        assertEquals("PixelApp", parsed[1].name)
        assertEquals("Vendor-specific — Google Pixel", parsed[1].category)
        assertEquals("GPL-3.0", parsed[1].license)
    }
}
