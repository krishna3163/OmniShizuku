// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.store

import moe.shizuku.manager.module.StoreChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DolphyStoreParserTest {

    @Test
    fun parseIndexJson_rewritesUpstreamRepoAndReadsLocalizedDescription() {
        val raw = """
            {
              "plugins": [
                {
                  "id": "demo-ble",
                  "name": "BLE Helper",
                  "author": "Krishna",
                  "version": "1.2.0-beta.1",
                  "file": "plugins/demo_ble.dolphyplugin",
                  "download_url": "https://raw.githubusercontent.com/unvoiddd/Dolphy-app-Plugins/main/plugins/demo_ble.dolphyplugin",
                  "description": { "en": "Inspect BLE frames." }
                }
              ]
            }
        """.trimIndent()

        val parsed = DolphyStoreParser.parseIndexJson(raw)
        assertEquals(1, parsed.size)
        val p = parsed.first()
        assertEquals("BLE Helper", p.name)
        assertEquals("Inspect BLE frames.", p.description)
        assertEquals(StoreChannel.BETA, p.channel)
        assertTrue(p.downloadUrl.contains("krishna3163/Dolphy-app-Plugins"))
    }

    @Test
    fun safePluginFileName_blocksPathTraversal() {
        val name = DolphyStoreParser.safePluginFileName("../../evil", "../../etc/passwd")
        assertTrue(!name.contains(".."))
        assertTrue(!name.contains("/"))
    }

    @Test
    fun formatBytes_formatsHumanReadableSizes() {
        assertEquals("512 B", DolphyStoreParser.formatBytes(512L))
        assertEquals("2.0 KB", DolphyStoreParser.formatBytes(2048L))
        assertEquals("1.5 MB", DolphyStoreParser.formatBytes(1_572_864L))
    }
}
