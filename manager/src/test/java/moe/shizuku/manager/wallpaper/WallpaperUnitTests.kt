package moe.shizuku.manager.wallpaper

import androidx.work.NetworkType
import moe.shizuku.manager.wallpaper.data.WallpaperApiRegistry
import moe.shizuku.manager.wallpaper.model.ExperimentSupportStatus
import moe.shizuku.manager.wallpaper.model.WallpaperEditorState
import moe.shizuku.manager.wallpaper.model.WallpaperFilterState
import moe.shizuku.manager.wallpaper.model.WallpaperFitMode
import moe.shizuku.manager.wallpaper.model.WallpaperItem
import moe.shizuku.manager.wallpaper.model.WallpaperLabConfig
import moe.shizuku.manager.wallpaper.model.WallpaperLabExperiment
import moe.shizuku.manager.wallpaper.model.WallpaperOrientation
import moe.shizuku.manager.wallpaper.model.WallpaperQuality
import moe.shizuku.manager.wallpaper.model.WallpaperResolutionFilter
import moe.shizuku.manager.wallpaper.model.WallpaperSettings
import moe.shizuku.manager.wallpaper.model.WallpaperSortBy
import moe.shizuku.manager.wallpaper.worker.WallpaperAutoWorker
import net.youapps.wallpaper_apis.Wallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperUnitTests {

    @Test
    fun `wallpaper-apis 17_1 library is available with 15 providers`() {
        assertTrue(WallpaperApiRegistry.isLibraryAvailable())
        assertEquals(15, WallpaperApiRegistry.descriptors.size)
        val wallhaven = WallpaperApiRegistry.descriptors.first { it.key == "wallhaven" }
        assertTrue(wallhaven.supportsTags)
        assertTrue(wallhaven.availableFilters.isNotEmpty())

        val api = WallpaperApiRegistry.createApi(
            sourceKey = "reddit",
            tags = listOf("amoled"),
            communityName = "Amoledbackgrounds"
        )
        assertEquals("Amoledbackgrounds", api.communityName)
    }

    @Test
    fun `WallpaperItem maps resolution, orientation, aspect ratio, and format`() {
        val raw = Wallpaper(
            imgSrc = "https://example.com/mountain_4k.png",
            title = "Alpine Sunrise",
            author = "Photographer",
            category = "Nature, Mountains",
            resolution = "3840x2160",
            fileSize = 4_200_000L,
            thumb = "https://example.com/thumb.webp"
        )
        val item = WallpaperItem.fromApi(raw, sourceKey = "wallhaven", sourceName = "Wallhaven")
        assertEquals("Alpine Sunrise", item.title)
        assertEquals(3840, item.width)
        assertEquals(2160, item.height)
        assertEquals(WallpaperOrientation.LANDSCAPE, item.orientation)
        assertEquals("16:9", item.aspectRatioLabel)
        assertEquals("PNG", item.inferredFormat)
        assertEquals("https://example.com/thumb.webp", item.previewUrl)
    }

    @Test
    fun `WallpaperFilterState filters by query, orientation, resolution, format, and sorts`() {
        val items = listOf(
            WallpaperItem(
                id = "1",
                imgSrc = "https://example.com/a.jpg",
                title = "Neon City",
                category = "City",
                resolution = "1080x2400",
                width = 1080,
                height = 2400,
                downloadCount = 12
            ),
            WallpaperItem(
                id = "2",
                imgSrc = "https://example.com/b.png",
                title = "Deep Space",
                category = "Space",
                resolution = "3840x2160",
                width = 3840,
                height = 2160,
                downloadCount = 95,
                isFavorite = true
            ),
            WallpaperItem(
                id = "3",
                imgSrc = "https://example.com/c.png",
                title = "AMOLED Void",
                category = "AMOLED",
                resolution = "1440x3200",
                width = 1440,
                height = 3200,
                downloadCount = 40
            )
        )

        val portraitPng = WallpaperFilterState(
            orientation = WallpaperOrientation.PORTRAIT,
            minResolution = WallpaperResolutionFilter.QHD,
            formatFilter = "PNG",
            sortBy = WallpaperSortBy.NAME
        ).applyTo(items)
        assertEquals(listOf("3"), portraitPng.map { it.id })

        val sortedByDownloads = WallpaperFilterState(
            sortBy = WallpaperSortBy.DOWNLOADS
        ).applyTo(items)
        assertEquals(listOf("2", "3", "1"), sortedByDownloads.map { it.id })

        val queryMatch = WallpaperFilterState(query = "space").applyTo(items)
        assertEquals(listOf("2"), queryMatch.map { it.id })
    }

    @Test
    fun `WallpaperEditorState tracks modifications and quality presets`() {
        val clean = WallpaperEditorState()
        assertFalse(clean.isModified)

        val modified = clean.copy(brightness = 0.25f, saturation = 1.4f, sepia = true)
        assertTrue(modified.isModified)
        assertEquals(1280, WallpaperQuality.HD.maxWidth)
        assertEquals(3840, WallpaperQuality.UHD_4K.maxWidth)
        assertEquals(null, WallpaperQuality.ORIGINAL.maxWidth)
    }

    @Test
    fun `WallpaperAutoWorker constraints respect Wi-Fi and battery settings`() {
        val strict = WallpaperAutoWorker.buildConstraints(
            WallpaperSettings(autoRotateWifiOnly = true, autoRotateBatterySafe = true)
        )
        assertEquals(NetworkType.UNMETERED, strict.requiredNetworkType)
        assertTrue(strict.requiresBatteryNotLow())

        val relaxed = WallpaperAutoWorker.buildConstraints(
            WallpaperSettings(autoRotateWifiOnly = false, autoRotateBatterySafe = false)
        )
        assertEquals(NetworkType.CONNECTED, relaxed.requiredNetworkType)
        assertFalse(relaxed.requiresBatteryNotLow())
    }

    @Test
    fun `WallpaperLabConfig and ExperimentSupportStatus defaults are valid`() {
        val cfg = WallpaperLabConfig()
        assertTrue(cfg.dynamicPaletteEnabled)
        assertTrue(cfg.parallaxMotionEnabled)
        assertTrue(cfg.renderEffectBlurEnabled)
        assertEquals(0.55f, cfg.parallaxIntensity)
        val exp = WallpaperLabExperiment(
            id = "test",
            title = "Test",
            description = "Desc",
            status = ExperimentSupportStatus.EXPERIMENTAL,
            enabled = true,
            availabilityReason = "Available"
        )
        assertEquals("Experimental", exp.status.label)
    }

    @Test
    fun `WallpaperFitMode includes Scrollable and WallpaperSettings defaults to Fill`() {
        assertEquals(listOf(WallpaperFitMode.FILL, WallpaperFitMode.FIT, WallpaperFitMode.SCROLLABLE), WallpaperFitMode.entries)
        assertEquals("Scrollable", WallpaperFitMode.SCROLLABLE.label)
        assertEquals(WallpaperFitMode.FILL, WallpaperSettings().autoRotateFitMode)
    }
}
