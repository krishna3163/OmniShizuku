package moe.shizuku.manager.module

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AxCatalogReliabilityTest {

    @Test
    fun stableCatalogIdIsOrderIndependentAndDeterministic() {
        val urlA = "https://www.magiskmodule.com/cpu-gpu-opt/"
        val urlB = "https://www.magiskmodule.com/cpu-gpu-opt"
        val urlC = "https://www.magiskmodule.com/other-plugin"

        val idA = AxCatalogReliability.stableCatalogId(urlA)
        val idB = AxCatalogReliability.stableCatalogId(urlB)
        val idC = AxCatalogReliability.stableCatalogId(urlC)

        assertEquals(idA, idB)
        assertNotEquals(idA, idC)
        assertTrue(idA > 0 && idC > 0)
    }

    @Test
    fun classifyAssetFiltersAllUnsupportedUpstreamFormats() {
        assertEquals(
            CatalogAssetKind.PLUGIN_ZIP to CatalogCompatibilityStatus.NOT_TESTED,
            AxCatalogReliability.classifyAsset("EX-SIMPLE[V10.3.8].zip")
        )
        assertEquals(
            CatalogAssetKind.APK_UNSUPPORTED to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT,
            AxCatalogReliability.classifyAsset("AxManager_v1.4.7.r343_14700-release.apk")
        )
        assertEquals(
            CatalogAssetKind.LOG_OR_DOC_UNSUPPORTED to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT,
            AxCatalogReliability.classifyAsset("AxManager_install_log_2026-04-02.log")
        )
        assertEquals(
            CatalogAssetKind.RAW_SCRIPT_UNSUPPORTED to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT,
            AxCatalogReliability.classifyAsset("action.sh")
        )
        assertEquals(
            CatalogAssetKind.UNSUPPORTED_ARCHIVE to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT,
            AxCatalogReliability.classifyAsset("tweak.rar")
        )
        assertEquals(
            CatalogAssetKind.UNSUPPORTED_ARCHIVE to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT,
            AxCatalogReliability.classifyAsset("tweak.7z")
        )
        assertEquals(
            CatalogAssetKind.BINARY_UNSUPPORTED to CatalogCompatibilityStatus.UNSUPPORTED_FORMAT,
            AxCatalogReliability.classifyAsset("lib.dll")
        )
        assertEquals(
            CatalogAssetKind.BUNDLE_REQUIRES_EXTRACT to CatalogCompatibilityStatus.BLOCKED,
            AxCatalogReliability.classifyAsset("AxManager.mais.de.40.módulos.zip")
        )
        assertEquals(
            CatalogAssetKind.INFO_PAGE_NOT_ARCHIVE to CatalogCompatibilityStatus.NOT_TESTED,
            AxCatalogReliability.classifyAsset("https://www.magiskmodule.com/cpu-gpu-opt")
        )
    }

    @Test
    fun parseCatalogJsonStrictReportsErrorsAndDeduplicatesEntries() {
        assertEquals(
            CatalogErrorKind.EMPTY_CATALOG,
            (AxCatalogReliability.parseCatalogJsonStrict("", "axmanager-plugin") as CatalogParseResult.Error).kind
        )
        assertEquals(
            CatalogErrorKind.INVALID_JSON,
            (AxCatalogReliability.parseCatalogJsonStrict("{broken", "axmanager-plugin") as CatalogParseResult.Error).kind
        )
        assertEquals(
            CatalogErrorKind.EMPTY_CATALOG,
            (AxCatalogReliability.parseCatalogJsonStrict("[]", "axmanager-plugin") as CatalogParseResult.Error).kind
        )

        val raw = """
            [
              {"id":"p1","name":"One","url":"https://www.magiskmodule.com/one","author":"a","version":"1.0"},
              {"id":"p1","name":"One Dup","url":"https://www.magiskmodule.com/one/","author":"a","version":"1.0"},
              {"id":"bad","name":"","url":"not-a-url"}
            ]
        """.trimIndent()
        val parsed = AxCatalogReliability.parseCatalogJsonStrict(raw, "axmanager-plugin") as CatalogParseResult.Success
        assertEquals(1, parsed.items.size)
        assertEquals(1, parsed.skippedInvalidEntries)
    }

    @Test
    fun parseCatalogJsonStrictPrioritizesOmniShizukuZipsAboveMagiskModule() {
        val raw = """
            [
              {"id":"web1","name":"MagiskModule Page","url":"https://www.magiskmodule.com/net-beast"},
              {"id":"otherzip","name":"External Zip","url":"https://example.com/releases/other.zip"},
              {"id":"ownrepo","name":"OmniShizuku Page","url":"https://github.com/krishna3163/OmniShizuku-AxPlugin/tree/main/plugins/demo"},
              {"id":"ownzip","name":"OmniShizuku Direct Zip","url":"https://raw.githubusercontent.com/krishna3163/OmniShizuku-AxPlugin/main/plugins/audio_balance/audio_balance.zip"},
              {"id":"web2","name":"MagiskModule Page 2","url":"https://www.magiskmodule.com/android"}
            ]
        """.trimIndent()
        val parsed = AxCatalogReliability.parseCatalogJsonStrict(raw, "axmanager-plugin") as CatalogParseResult.Success
        assertEquals(
            listOf(
                "OmniShizuku Direct Zip",
                "OmniShizuku Page",
                "External Zip",
                "MagiskModule Page",
                "MagiskModule Page 2"
            ),
            parsed.items.map { it.title }
        )

        assertTrue(
            AxCatalogReliability.isOmniShizukuRepoUrl(
                "https://raw.githubusercontent.com/krishna3163/OmniShizuku-AxPlugin/main/plugins/a/a.zip"
            )
        )
        assertFalse(AxCatalogReliability.isOmniShizukuRepoUrl("https://www.magiskmodule.com/net-beast"))
        assertTrue(
            AxCatalogReliability.isDirectPluginZipUrl(
                "https://raw.githubusercontent.com/krishna3163/OmniShizuku-AxPlugin/main/plugins/a/a.zip"
            )
        )
        assertFalse(AxCatalogReliability.isDirectPluginZipUrl("https://www.magiskmodule.com/net-beast"))
    }
}
