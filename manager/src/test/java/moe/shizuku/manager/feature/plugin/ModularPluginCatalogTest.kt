package moe.shizuku.manager.feature.plugin

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ModularPluginCatalogTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun storeJsonAndBuiltInCatalogStayInSyncForAllCuratedPlugins() {
        val storeFile = listOf(File("../plugins/store.json"), File("plugins/store.json"))
            .firstOrNull { it.isFile }
            ?: error("Could not locate plugins/store.json")

        val records = json.decodeFromString(
            ListSerializer(StorePluginRecord.serializer()),
            storeFile.readText(Charsets.UTF_8)
        )
        val recordById = records.associateBy { it.id }
        val curatedById = BuiltInPluginCatalog.curated.associateBy { it.id }

        assertNull("plugin.wallyou should be hidden from store.json", recordById["plugin.wallyou"])
        assertNull("plugin.wallyou should be hidden from BuiltInPluginCatalog", curatedById["plugin.wallyou"])

        val modularIds = listOf(
            "plugin.shizucallrecorder",
            "plugin.debloater",
            "plugin.dolphy",
            "module.systemui_tuner",
            "plugin.enforcedoze",
            "plugin.shizutools"
        )

        for (id in modularIds) {
            val rec = recordById[id]
            val curated = curatedById[id]
            assertNotNull("Missing from plugins/store.json: $id", rec)
            assertNotNull("Missing from BuiltInPluginCatalog.curated: $id", curated)
            assertEquals("Kind mismatch for $id", curated?.kind, rec?.kind)
            if (curated?.componentClassName == null) {
                assertEquals("Package mismatch for $id", curated?.packageName, rec?.packageName)
            } else {
                assertNull("Bundled features must not have a companion APK package: $id", curated?.packageName)
                assertTrue("Bundled feature must declare a host Activity: $id", curated?.componentClassName?.isNotBlank() == true)
            }
            assertEquals("ModuleId mismatch for $id", curated?.moduleId, rec?.moduleId)
        }
    }

    @Test
    fun omniPluginContractConstantsAreStable() {
        assertEquals("moe.shizuku.plugin.ACTION_LAB_PLUGIN", OmniPluginContract.ACTION_LAB_PLUGIN)
        assertTrue(OmniPluginContract.META_PLUGIN_ID.startsWith("moe.shizuku.plugin."))
        assertTrue(OmniPluginContract.EXTRA_CALLER_PACKAGE.startsWith("moe.shizuku.plugin.extra."))
        assertEquals(
            "https://raw.githubusercontent.com/krishna3163/OmniShizuku-Labs/main/store.json",
            LabsPluginStoreCatalog.OMNISHIZUKU_LABS_STORE_URL
        )
    }
}
