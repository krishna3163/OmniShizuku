package moe.shizuku.manager.module.download

import moe.shizuku.manager.module.ModuleProp
import moe.shizuku.manager.module.StoreCategoryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AxPluginDetailsModelTest {

    @Test
    fun missingMetadataUsesNotSpecifiedWithoutInventingValues() {
        val item = StoreCategoryItem(
            id = 42,
            title = "Sample Plugin",
            summary = "",
            contentHtml = "",
            link = "https://raw.githubusercontent.com/krishna3163/OmniShizuku-AxPlugin/main/plugins/Sample/Sample.zip",
            imageUrl = null,
            categorySlug = "axmanager-plugin"
        )
        val details = AxPluginDetailsModel.fromCatalogAndProp(item)

        assertEquals("Sample Plugin", details.name)
        assertEquals(AxPluginDetailsModel.NOT_SPECIFIED, details.overview)
        assertEquals(AxPluginDetailsModel.NOT_SPECIFIED, details.features)
        assertEquals(AxPluginDetailsModel.NOT_SPECIFIED, details.permissions)
        assertEquals(AxPluginDetailsModel.NOT_SPECIFIED, details.compatibility)
        assertEquals(AxPluginDetailsModel.NOT_SPECIFIED, details.version)
        assertEquals(AxPluginDetailsModel.NOT_SPECIFIED, details.installedVersion)
        assertEquals(AxPluginDetailsModel.NOT_SPECIFIED, details.packageSize)
        assertEquals(AxPluginDetailsModel.NOT_SPECIFIED, details.changelog)
        assertEquals(AxPluginDetailsModel.NOT_SPECIFIED, details.developer)
        assertFalse(details.updateAvailable)
    }

    @Test
    fun populatesRealMetadataAndDetectsAvailableUpdates() {
        val item = StoreCategoryItem(
            id = 7,
            title = "Battery Optimizer",
            summary = "Reduces background drain.",
            contentHtml = "",
            link = "https://raw.githubusercontent.com/krishna3163/OmniShizuku-AxPlugin/main/plugins/BatteryOptimizer/BatteryOptimizer.zip",
            imageUrl = null,
            categorySlug = "axmanager-plugin"
        )
        val prop = ModuleProp(
            id = "battery_opt",
            name = "Battery Optimizer",
            version = "2.1.0",
            versionCode = 210L,
            author = "krishna3163",
            description = "Adjusts doze timers via Shizuku.",
            banner = null,
            webUi = null,
            action = ModuleProp.DEFAULT_ACTION,
            usesShellBridge = true,
            axeronPlugin = 13100L,
            minSdk = 29
        )
        val details = AxPluginDetailsModel.fromCatalogAndProp(
            item = item,
            moduleProp = prop,
            installedVersionRaw = "v2.0.0",
            packageSizeBytes = 2048L,
            changelogRaw = "Bug fixes."
        )

        assertEquals("battery_opt", details.pluginId)
        assertEquals("krishna3163", details.developer)
        assertEquals("2.0 KB", details.packageSize)
        assertTrue(details.compatibility.contains("API 29+"))
        assertTrue(details.compatibility.contains("13100"))
        assertTrue(details.permissions.contains("shell bridge"))
        assertTrue(details.updateAvailable)
    }

    @Test
    fun compareVersionsHandlesPrefixesAndUnknownValues() {
        assertTrue(AxPluginDetailsModel.compareVersions("1.0.0", "1.2.0")!! > 0)
        assertEquals(0, AxPluginDetailsModel.compareVersions("v2.0.0", "2.0.0"))
        assertTrue(AxPluginDetailsModel.compareVersions("3.0.0", "2.9.9")!! < 0)
        assertNull(AxPluginDetailsModel.compareVersions(null, "1.0.0"))
        assertNull(AxPluginDetailsModel.compareVersions("1.0.0", "Not specified"))
    }
}
