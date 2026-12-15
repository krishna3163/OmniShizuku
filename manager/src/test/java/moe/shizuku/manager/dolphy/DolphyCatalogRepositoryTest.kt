package moe.shizuku.manager.dolphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class DolphyCatalogRepositoryTest {

    @Test
    fun `parses dolphy-plugins-v1 index json with description and rewritten legacy urls`() {
        val sampleJson = """
            {
              "format": "dolphy-plugins-v1",
              "count": 2,
              "plugins": [
                {
                  "id": 16,
                  "name": "Anti Device Detector",
                  "version": "1.0.0",
                  "author": "L1tWin",
                  "description": {
                    "ru": "RU text",
                    "en": "Reduces device wireless visibility."
                  },
                  "file": "plugins/anti_device_detector/anti_device_detector.dolphyplugin",
                  "download_url": "https://raw.githubusercontent.com/unvoiddd/Dolphy-app-Plugins/main/plugins/anti_device_detector/anti_device_detector.dolphyplugin",
                  "post_url": "https://t.me/OmniShizuku",
                  "updated_at": "2026-09-29 12:00:17"
                },
                {
                  "id": 38,
                  "name": "Scanner Beta",
                  "version": "2.0.0-beta1",
                  "author": "Tester",
                  "description": {
                    "en": "Beta experimental scanner."
                  },
                  "file": "plugins/scanner/scanner.js",
                  "updated_at": "2026-10-01 08:00:00"
                }
              ]
            }
        """.trimIndent()

        val parsed = DolphyPluginsRepository.parseDolphyIndexJson(sampleJson)
        assertEquals(2, parsed.size)
        assertEquals("Anti Device Detector", parsed[0].name)
        assertEquals("1.0.0", parsed[0].version)
        assertEquals("L1tWin", parsed[0].author)
        assertEquals("Reduces device wireless visibility.", parsed[0].description)
        assertTrue(parsed[0].downloadUrl.contains("krishna3163/Dolphy-app-Plugins"))
        assertFalse(parsed[0].downloadUrl.contains("unvoiddd"))
        assertEquals(ReleaseChannel.STABLE, parsed[0].channel)

        assertEquals("Scanner Beta", parsed[1].name)
        assertEquals(ReleaseChannel.BETA, parsed[1].channel)
        assertEquals("JS", parsed[1].category)
    }

    @Test
    fun `parses companion releases json for signed dolphy apk`() {
        val sampleReleases = """
            [
              {
                "tag_name": "companion-v1.0.0",
                "name": "OmniShizuku Companion Plugins v1.0.0",
                "prerelease": false,
                "published_at": "2026-12-13T12:21:33Z",
                "body": "Companion release",
                "assets": [
                  {
                    "name": "com.krishna.omnishizuku.plugin.dolphy.apk",
                    "browser_download_url": "$DOLPHY_COMPANION_APK_URL",
                    "size": 95268173,
                    "digest": "sha256:$DOLPHY_COMPANION_SHA256"
                  }
                ]
              }
            ]
        """.trimIndent()

        val builds = DolphyPluginsRepository.parseCompanionReleasesJson(sampleReleases)
        assertEquals(1, builds.size)
        assertEquals("companion-v1.0.0", builds[0].tag)
        assertEquals(ReleaseChannel.LATEST, builds[0].channel)
        assertEquals(DOLPHY_COMPANION_APK_URL, builds[0].apkUrl)
        assertEquals(DOLPHY_COMPANION_SHA256, builds[0].apkSha256)
        assertEquals(95268173L, builds[0].apkSizeBytes)
    }

    @Test
    fun `formats http 403 rate limit and network offline clearly`() {
        val msg403 = DolphyPluginsRepository.formatCatalogError(IOException("HTTP 403"))
        assertTrue(msg403.contains("403"))

        val msg404 = DolphyPluginsRepository.formatCatalogError(IOException("HTTP 404"))
        assertTrue(msg404.contains("404"))

        val msgTimeout = DolphyPluginsRepository.formatCatalogError(IOException("Socket timeout"))
        assertTrue(msgTimeout.contains("Network", ignoreCase = true) || msgTimeout.contains("timed out", ignoreCase = true))
    }

    @Test
    fun `raw index url avoids api github rate limiting`() {
        assertTrue(DolphyPluginsRepository.DOLPHY_RAW_INDEX_URL.startsWith("https://raw.githubusercontent.com/"))
        assertEquals("com.krishna.omnishizuku.plugin.dolphy", DOLPHY_COMPANION_PACKAGE)
    }
}
