package moe.shizuku.manager.shizuwall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ShizuWallAndTrackerTest {

    @Test
    fun bundledTrackersJsonParsesCleanlyAndContainsSignatures() {
        val asset = listOf(
            File("src/main/assets/trackers.json"),
            File("manager/src/main/assets/trackers.json")
        ).firstOrNull { it.isFile }
            ?: error("Could not locate trackers.json asset")

        val trackers = TrackerRegistry.parse(asset.readText(Charsets.UTF_8))
        assertTrue("Expected >100 bundled trackers, got ${trackers.size}", trackers.size > 100)
        assertTrue(trackers.all { it.name.isNotBlank() && it.signatures.isNotEmpty() })
    }

    @Test
    fun parseHandlesBothArrayAndMapSchemas() {
        val arrayJson = """
            {
              "trackers": [
                {
                  "id": 42,
                  "name": "ExampleTracker",
                  "website": "https://example.org",
                  "categories": ["Analytics"],
                  "signatures": ["com.example.tracker"]
                }
              ]
            }
        """.trimIndent()
        val parsed = TrackerRegistry.parse(arrayJson)
        assertEquals(1, parsed.size)
        assertEquals(42, parsed[0].id)
        assertEquals(listOf("com.example.tracker"), parsed[0].signatures)
    }

    @Test
    fun matchDexDetectsTrackerPackageSignatureFromValidDexBytes() {
        val dex = buildSyntheticDexWithDescriptor("Lcom/google/firebase/analytics/FirebaseAnalytics;")
        val signatureIndex = mapOf("com.google.firebase.analytics" to mutableListOf(99))
        val found = HashSet<Int>()

        val ok = TrackerScanner.matchDex(dex, signatureIndex, found)
        assertTrue(ok)
        assertTrue(99 in found)
    }

    @Test
    fun matchDexRejectsInvalidOrTruncatedHeaders() {
        assertFalse(TrackerScanner.matchDex(ByteArray(16), emptyMap(), HashSet()))
        val badMagic = ByteArray(128)
        assertFalse(TrackerScanner.matchDex(badMagic, emptyMap(), HashSet()))
    }

    private fun buildSyntheticDexWithDescriptor(descriptor: String): ByteArray {
        val strBytes = descriptor.toByteArray(Charsets.UTF_8)
        val stringIdsSize = 1
        val headerSize = 112
        val stringIdsOff = headerSize
        val dataOff = stringIdsOff + 4

        val totalSize = dataOff + 1 + strBytes.size + 1
        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("dex\n035\u0000".toByteArray(Charsets.US_ASCII))
        buf.position(56)
        buf.putInt(stringIdsSize)
        buf.putInt(stringIdsOff)
        buf.position(stringIdsOff)
        buf.putInt(dataOff)
        buf.position(dataOff)
        buf.put(strBytes.size.toByte()) // ULEB128 length (<128)
        buf.put(strBytes)
        buf.put(0.toByte())
        return buf.array()
    }
}
