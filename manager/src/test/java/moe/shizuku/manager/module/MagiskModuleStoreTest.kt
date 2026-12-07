package moe.shizuku.manager.module

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MagiskModuleStoreTest {

    @Test
    fun remoteStoreUrlsPointToDedicatedStoreRepositories() {
        assertEquals(
            "https://raw.githubusercontent.com/krishna3163/OmniShizuku-AxPlugin/main/plugins.json",
            MagiskModuleStore.remoteUrlFor(MagiskModuleStore.CAT_AXMANAGER_PLUGIN)
        )
        assertEquals(
            "https://raw.githubusercontent.com/krishna3163/OmniShizuku-ADB-Magisk/main/root-modules.json",
            MagiskModuleStore.remoteUrlFor(MagiskModuleStore.CAT_ROOT_MODULES)
        )
        assertEquals(
            "https://raw.githubusercontent.com/krishna3163/OmniShizuku-ADB-Magisk/main/non-root-modules.json",
            MagiskModuleStore.remoteUrlFor(MagiskModuleStore.CAT_NON_ROOT_MODULES)
        )
    }

    @Test
    fun parseRemoteCatalogJsonExtractsPluginMetadataAndIgnoresMalformedRows() {
        val sample = """
            [
              {
                "id": "abc1",
                "name": "NexaCore",
                "author": "@EnriqueBrach",
                "version": "v2.0.0",
                "installs": "78.8k",
                "size": "0.12 MB",
                "summary": "Core optimization engine",
                "thumbnail": "https://www.magiskmodule.com/uploads/thumb.webp",
                "url": "https://www.magiskmodule.com/nexacore-1"
              },
              {
                "name": "",
                "url": "https://www.magiskmodule.com/broken"
              }
            ]
        """.trimIndent()

        val items = MagiskModuleStore.parseRemoteCatalogJson(sample, MagiskModuleStore.CAT_AXMANAGER_PLUGIN)
        assertEquals(1, items.size)
        val first = items.single()
        assertEquals("NexaCore", first.title)
        assertEquals("https://www.magiskmodule.com/nexacore-1", first.link)
        assertEquals("https://www.magiskmodule.com/uploads/thumb.webp", first.imageUrl)
        assertTrue(first.summary.contains("@EnriqueBrach"))
        assertTrue(first.summary.contains("v2.0.0"))
        assertTrue(first.summary.contains("78.8k installs"))
    }
}
