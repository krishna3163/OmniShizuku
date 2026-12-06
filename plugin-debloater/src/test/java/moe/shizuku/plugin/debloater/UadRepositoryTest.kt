package moe.shizuku.plugin.debloater

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UadRepositoryTest {

    @Test
    fun bundledUadAssetParsesCleanlyWithSafetyClassifications() {
        val assetFile = listOf(
            File("src/main/assets/uad_lists.json"),
            File("plugin-debloater/src/main/assets/uad_lists.json")
        ).firstOrNull { it.isFile }
            ?: error("Could not locate plugin-debloater uad_lists.json asset")

        // Pure-JVM org.json throws on the 3 duplicate package keys present in upstream uad_lists.json,
        // whereas Android's org.json overwrites duplicates (last-write wins). JsonParser uses LinkedTreeMap.put
        // so re-serializing via Gson produces duplicate-free JSON before exercising UadRepository.parseDatabase.
        val jsonObject = JsonParser.parseString(assetFile.readText(Charsets.UTF_8)).asJsonObject
        val parsed = UadRepository.parseDatabase(Gson().toJson(jsonObject))
        assertTrue("Expected >5000 UAD entries, got ${parsed.size}", parsed.size > 5000)

        val tiers = parsed.values.map { it.removal }.toSet()
        assertTrue(tiers.contains(UadRemoval.RECOMMENDED))
        assertTrue(tiers.contains(UadRemoval.ADVANCED))
        assertTrue(tiers.contains(UadRemoval.EXPERT))
        assertTrue(tiers.contains(UadRemoval.UNSAFE))
        assertEquals(UadRemoval.RECOMMENDED, parsed["org.lineageos.jelly"]?.removal)
        assertEquals(UadRemoval.UNSAFE, parsed["android.ext.shared"]?.removal)
    }

    @Test
    fun parseDatabaseReadsDependenciesAndHandlesCorruptJson() {
        val sample = """
            {
              "com.vendor.telemetry": {
                "list": "Oem",
                "description": "Vendor analytics service",
                "removal": "Recommended",
                "dependencies": ["com.vendor.core"],
                "neededBy": ["com.vendor.hub"]
              }
            }
        """.trimIndent()

        val db = UadRepository.parseDatabase(sample)
        val entry = db["com.vendor.telemetry"]
        assertEquals(UadRemoval.RECOMMENDED, entry?.removal)
        assertEquals("Oem", entry?.list)
        assertEquals(listOf("com.vendor.core"), entry?.dependencies)
        assertEquals(listOf("com.vendor.hub"), entry?.neededBy)

        assertTrue(UadRepository.parseDatabase("not valid json").isEmpty())
    }
}
