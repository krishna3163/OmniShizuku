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

    @Test
    fun parsesAllFiveOfficialDolphyPluginExamples() {
        val candidates = listOf(
            "src/main/assets/dolphy/examples",
            "manager/src/main/assets/dolphy/examples"
        ).map { java.io.File(it) }.firstOrNull { it.isDirectory }
        assertNotNull("Expected bundled plugin examples directory", candidates)
        val dir = candidates!!

        val expected = mapOf(
            "ble_asset_pack.dolphyplugin" to ("ble_asset_pack" to DolphyPluginRuntimeType.PYTHON),
            "ble_scanner_dex_md3e.dolphyplugin" to ("ble_scanner_dex_md3e" to DolphyPluginRuntimeType.PYTHON_WITH_DEX),
            "integration_hooks.dolphyplugin" to ("integration_hooks" to DolphyPluginRuntimeType.PYTHON),
            "radio_lab.dolphyplugin" to ("radio_lab" to DolphyPluginRuntimeType.PYTHON),
            "wifi_scanner_md3e.dolphyplugin" to ("wifi_scanner_md3e" to DolphyPluginRuntimeType.PYTHON)
        )

        for ((fileName, spec) in expected) {
            val file = java.io.File(dir, fileName)
            assertTrue("Missing official plugin example: $fileName", file.isFile)
            val text = file.readText(Charsets.UTF_8)
            val parsed = DolphyPluginManifestParser.parseAndValidate(text)
            assertTrue("Failed to parse $fileName: ${parsed.exceptionOrNull()?.message}", parsed.isSuccess)
            val manifest = parsed.getOrThrow()
            assertEquals(spec.first, manifest.id)
            assertEquals(spec.second, manifest.runtime)
        }
    }

    @Test
    fun verifiesEmbeddedDexSha256AndRejectsMismatch() {
        val payload = "dolphy-dex-test".toByteArray(Charsets.UTF_8)
        val sha = DolphyDexLoader.computeSha256(payload)
        DolphyDexLoader.verifySha256(sha, sha)
        val rejected = runCatching { DolphyDexLoader.verifySha256(sha, "0".repeat(64)) }.exceptionOrNull()
        assertTrue(rejected is SecurityException)
    }

    @Test
    fun safetyPolicyAllowsDiagnosticExamplesAndBlocksBleSpamPack() {
        val dir = listOf(
            "src/main/assets/dolphy/examples",
            "manager/src/main/assets/dolphy/examples"
        ).map { java.io.File(it) }.first { it.isDirectory }

        val allowed = listOf("radio_lab.dolphyplugin", "wifi_scanner_md3e.dolphyplugin", "integration_hooks.dolphyplugin", "ble_scanner_dex_md3e.dolphyplugin")
        for (name in allowed) {
            val src = java.io.File(dir, name).readText(Charsets.UTF_8)
            val manifest = DolphyPluginManifestParser.parseAndValidate(src).getOrThrow()
            assertNull(
                "Diagnostic plugin $name should not be blocked by safety policy",
                DolphySafetyPolicy.evaluateSafetyBlockReason(manifest.id, manifest.name, manifest.permissions, src)
            )
        }

        val assetPackSrc = java.io.File(dir, "ble_asset_pack.dolphyplugin").readText(Charsets.UTF_8)
        val assetPack = DolphyPluginManifestParser.parseAndValidate(assetPackSrc).getOrThrow()
        assertNotNull(
            "ble_asset_pack declares ble_spam and should require safety review",
            DolphySafetyPolicy.evaluateSafetyBlockReason(assetPack.id, assetPack.name, assetPack.permissions, assetPackSrc)
        )
    }

    @Test
    fun rejectsUnsafeBundledAssetUrlsAndAllowsOfficialExamples() {
        assertTrue(DolphyPluginManager.isSafeBundledAssetUrl("asset://dolphy/examples/radio_lab.dolphyplugin"))
        assertTrue(DolphyPluginManager.isSafeBundledAssetUrl("asset://dolphy/examples/ble_scanner_dex_md3e.dolphyplugin"))
        assertFalse(DolphyPluginManager.isSafeBundledAssetUrl("asset://dolphy/examples/../secret.dolphyplugin"))
        assertFalse(DolphyPluginManager.isSafeBundledAssetUrl("asset://other/radio_lab.dolphyplugin"))
        assertFalse(DolphyPluginManager.isSafeBundledAssetUrl("https://evil.example/radio_lab.dolphyplugin"))
        assertFalse(DolphyPluginManager.isSafeBundledAssetUrl("asset://dolphy/examples/README.md"))
    }
}
