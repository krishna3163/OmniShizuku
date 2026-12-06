package moe.shizuku.plugin.wallyou

import net.youapps.wallpaper_apis.Wallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallYouModelsAndPrefsTest {

    @Test
    fun enginesCatalogCoversAllConfiguredSources() {
        val names = ENGINES.map { it.name }.toSet()
        assertTrue(names.size >= 15)
        for (required in listOf("Wallhaven", "Unsplash", "Pixabay", "Bing", "NASA", "Google Pixel")) {
            assertTrue("Missing engine $required", required in names)
        }
        assertTrue(ENGINES.first { it.name == "Wallhaven" }.supportsSearch)
    }

    @Test
    fun autoChangerEnumsAndWallpaperModelConstructCleanly() {
        assertEquals("Home Screen", WallpaperTargetMode.HOME.title)
        assertEquals("Lock Screen", WallpaperTargetMode.LOCK.title)
        assertEquals("Both Screens", WallpaperTargetMode.BOTH.title)
        assertTrue(WallpaperSourceType.entries.size >= 3)
        assertTrue(WallpaperNetworkFilter.entries.size >= 2)

        val wall = Wallpaper(
            imgSrc = "https://example.invalid/wall.jpg",
            title = "Sample Wall",
            category = "Nature"
        )
        assertEquals("https://example.invalid/wall.jpg", wall.imgSrc)
    }
}
