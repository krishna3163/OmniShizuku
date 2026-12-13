package moe.shizuku.manager.feature.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModularPluginCatalogTest {

    @Test
    fun builtInCatalogPointsFirstPartyModulesToOmniShizukuLabs() {
        val curatedById = BuiltInPluginCatalog.curated.associateBy { it.id }

        assertNull("plugin.wallyou should be hidden from BuiltInPluginCatalog", curatedById["plugin.wallyou"])

        val externalFirstPartyIds = listOf(
            "plugin.debloater",
            "plugin.dolphy",
            "plugin.enforcedoze",
            "plugin.shizutools"
        )

        for (id in externalFirstPartyIds) {
            val curated = curatedById[id]
            assertNotNull("Missing from BuiltInPluginCatalog.curated: $id", curated)
            assertEquals("Kind mismatch for $id", PluginKind.COMPANION_APK, curated?.kind)
            assertNull("Extracted companion APK must not declare host componentClassName: $id", curated?.componentClassName)
            assertTrue("Missing companion packageName for $id", curated?.packageName?.startsWith("com.krishna.omnishizuku.plugin.") == true)
            assertEquals("Expected OmniShizuku-Labs repo for $id", "krishna3163/OmniShizuku-Labs", curated?.githubRepo)
        }

        val tuner = curatedById["module.systemui_tuner"]
        assertNotNull("Missing module.systemui_tuner", tuner)
        assertEquals(PluginKind.ADB_MODULE, tuner?.kind)
        assertEquals("omnishizuku_systemui_tuner", tuner?.moduleId)
        assertEquals("krishna3163/OmniShizuku-Labs", tuner?.githubRepo)

        val callRecorder = curatedById["plugin.shizucallrecorder"]
        assertNotNull("Missing plugin.shizucallrecorder", callRecorder)
        assertEquals("com.kitsumed.shizucallrecorder", callRecorder?.packageName)
        assertEquals("kitsumed/ShizuCallRecorder", callRecorder?.githubRepo)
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
