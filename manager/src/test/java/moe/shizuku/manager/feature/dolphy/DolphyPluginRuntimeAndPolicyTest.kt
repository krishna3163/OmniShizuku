package moe.shizuku.manager.feature.dolphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DolphyPluginRuntimeAndPolicyTest {

    @Test
    fun parsesPythonBasePluginDundersAndPermissions() {
        val src = """
            __id__ = "hardware_status_check"
            __name__ = "Hardware Status"
            __version__ = "1.2.0"
            __author__ = "Dolphy"
            __icon__ = "memory"
            __description__ = "Inspects device radios"
            __permissions__ = ["wifi", "bluetooth", "shizuku"]

            class HardwarePlugin(BasePlugin):
                def on_plugin_load(self):
                    return True
        """.trimIndent()

        val result = DolphyPluginManifestParser.parseAndValidate(src)
        assertTrue(result.isSuccess)
        val manifest = result.getOrThrow()
        assertEquals("hardware_status_check", manifest.id)
        assertEquals("Hardware Status", manifest.name)
        assertEquals("1.2.0", manifest.version)
        assertEquals("Dolphy", manifest.author)
        assertEquals(listOf("wifi", "bluetooth", "shizuku"), manifest.permissions)
        assertEquals(DolphyPluginRuntimeType.PYTHON, manifest.runtime)
        assertEquals(
            DolphyCompatibilityStatus.REQUIRES_SHIZUKU,
            DolphyPluginManifestParser.evaluateCompatibility(manifest, src)
        )
    }

    @Test
    fun parsesEmbeddedDexAndMarksPartialBridge() {
        val fakeSha = "a".repeat(64)
        val src = """
            __id__ = "ble_scanner_dex_md3e"
            __name__ = "BLE Scanner DEX"
            __version__ = "2.0.0"
            __permissions__ = ["bluetooth"]
            DEX_SHA256 = "$fakeSha"
            DEX_DATA = "UEsDBBQAAAA="

            class BlePlugin(BasePlugin):
                def on_plugin_load(self):
                    pass
        """.trimIndent()

        val manifest = DolphyPluginManifestParser.parseAndValidate(src).getOrThrow()
        assertTrue(manifest.hasEmbeddedDex)
        assertEquals(fakeSha, manifest.dexSha256)
        assertEquals(DolphyPluginRuntimeType.PYTHON_WITH_DEX, manifest.runtime)
        assertEquals(
            DolphyCompatibilityStatus.PARTIAL_BRIDGE,
            DolphyPluginManifestParser.evaluateCompatibility(manifest, src)
        )
    }

    @Test
    fun parsesJsHeaders() {
        val src = """
            // @id js_morse_tool
            // @name Morse Tool
            // @version 1.0.3
            // @author Omni
            // @permissions network, clipboard
            function onLoad() { return true; }
        """.trimIndent()

        val manifest = DolphyPluginManifestParser.parseAndValidate(src).getOrThrow()
        assertEquals("js_morse_tool", manifest.id)
        assertEquals("Morse Tool", manifest.name)
        assertEquals("1.0.3", manifest.version)
        assertEquals(listOf("network", "clipboard"), manifest.permissions)
        assertEquals(DolphyPluginRuntimeType.JAVASCRIPT, manifest.runtime)
        assertEquals(
            DolphyCompatibilityStatus.COMPATIBLE,
            DolphyPluginManifestParser.evaluateCompatibility(manifest, src)
        )
    }

    @Test
    fun rejectsTraversalAndInvalidPluginIds() {
        assertFalse(DolphyPluginManifestParser.isValidPluginId("../evil"))
        assertFalse(DolphyPluginManifestParser.isValidPluginId("bad id"))
        assertFalse(DolphyPluginManifestParser.isValidPluginId("a"))
        assertTrue(DolphyPluginManifestParser.isValidPluginId("valid_plugin-1.0"))
    }

    @Test
    fun safetyPolicyBlocksDisruptionAndSpoofingPlugins() {
        val blockedCases = listOf(
            Triple("signal_jammer_v2", "Signal Jammer Root v2", listOf("root")),
            Triple("wifi_stresser", "WiFi Stresser", listOf("wifi")),
            Triple("fast_wifi_bruteforce", "Fast WiFi Bruteforce", listOf("wifi")),
            Triple("icloud_spoof", "iCloud Spoof", listOf("bluetooth")),
            Triple("bt_pwn_lab", "BT PWN Lab", listOf("bluetooth")),
            Triple("ble_advertiser", "BLE Spam Tool", listOf("ble_spam"))
        )

        for ((id, name, perms) in blockedCases) {
            val reason = DolphySafetyPolicy.evaluateSafetyBlockReason(id, name, perms, "class P(BasePlugin): pass")
            assertNotNull("Expected safety block for $id", reason)
        }

        assertNull(
            DolphySafetyPolicy.evaluateSafetyBlockReason(
                "morse_code_gen",
                "Morse Code Generator",
                listOf("flashlight"),
                "class MorsePlugin(BasePlugin): pass"
            )
        )
    }

    @Test
    fun comparesSemanticVersionsCorrectly() {
        assertTrue(DolphyPluginManifestParser.compareVersions("v2.1.0", "2.0.9") > 0)
        assertEquals(0, DolphyPluginManifestParser.compareVersions("v1.0.0", "1.0.0"))
        assertTrue(DolphyPluginManifestParser.compareVersions("1.2", "1.2.1") < 0)
    }

    @Test
    fun stripsMarkdownCodeFencesFromAiOutput() {
        val raw = """
            ```python
            __id__ = "ai_sample"
            __name__ = "AI Sample"
            class CustomPlugin(BasePlugin):
                pass
            ```
        """.trimIndent()
        val stripped = DolphyAiModuleGenerator.stripCodeFences(raw)
        assertFalse(stripped.contains("```"))
        assertTrue(stripped.startsWith("__id__ = \"ai_sample\""))
    }
}
