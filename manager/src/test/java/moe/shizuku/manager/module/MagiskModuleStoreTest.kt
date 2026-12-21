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

    @Test
    fun parseRemoteCatalogJsonAssignsStableIdsAndDeduplicatesCanonicalUrls() {
        val orderedA = """
            [
              {"name": "Alpha", "url": "https://example.com/alpha/"},
              {"name": "Beta", "url": "https://example.com/beta"},
              {"name": "Alpha Dup", "url": "https://example.com/alpha"}
            ]
        """.trimIndent()
        val orderedB = """
            [
              {"name": "Beta", "url": "https://example.com/beta"},
              {"name": "Alpha", "url": "https://example.com/alpha"}
            ]
        """.trimIndent()

        val a = MagiskModuleStore.parseRemoteCatalogJson(orderedA, MagiskModuleStore.CAT_AXMANAGER_PLUGIN)
        val b = MagiskModuleStore.parseRemoteCatalogJson(orderedB, MagiskModuleStore.CAT_AXMANAGER_PLUGIN)

        assertEquals(2, a.size)
        assertEquals(2, b.size)
        val aByName = a.associateBy { it.title }
        val bByName = b.associateBy { it.title }
        assertEquals(aByName["Alpha"]?.id, bByName["Alpha"]?.id)
        assertEquals(aByName["Beta"]?.id, bByName["Beta"]?.id)
    }

    @Test
    fun parseRemoteCatalogJsonDetailedReturnsInvalidJsonAndFiltersUnsupportedAssets() {
        val bad = MagiskModuleStore.parseRemoteCatalogJsonDetailed("{broken", MagiskModuleStore.CAT_AXMANAGER_PLUGIN)
        assertTrue(bad is CatalogParseResult.Error)
        assertEquals(CatalogErrorKind.INVALID_JSON, (bad as CatalogParseResult.Error).kind)

        val mixed = """
            [
              {"name": "Bad APK", "url": "https://example.com/files/app.apk"},
              {"name": "Raw Script", "url": "https://example.com/files/tweak.sh"},
              {"name": "Valid Zip", "url": "https://example.com/files/plugin.zip"}
            ]
        """.trimIndent()
        val filtered = MagiskModuleStore.parseRemoteCatalogJsonDetailed(mixed, MagiskModuleStore.CAT_AXMANAGER_PLUGIN)
        assertTrue(filtered is CatalogParseResult.Success)
        val success = filtered as CatalogParseResult.Success
        assertEquals(listOf("Valid Zip"), success.items.map { it.title })
        assertEquals(2, success.skippedInvalidEntries)
    }
}
