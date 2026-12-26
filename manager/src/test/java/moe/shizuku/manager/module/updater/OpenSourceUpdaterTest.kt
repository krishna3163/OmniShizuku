// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.module.updater

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenSourceUpdaterTest {

    @Test
    fun versionComparisonHandlesSemverAndVersionCode() {
        assertTrue(OpenSourceUpdaterParser.isNewerVersion("1.2.3", 10, "1.3.0", 11))
        assertFalse(OpenSourceUpdaterParser.isNewerVersion("2.0.0", 20, "1.9.9", 19))
        assertTrue(OpenSourceUpdaterParser.isNewerVersion("1.5.2", 0, "v1.5.3", null))
        assertFalse(OpenSourceUpdaterParser.isNewerVersion("v1.5.3", 0, "1.5.3", null))
    }

    @Test
    fun parseFdroidPackageDetectsUpdate() {
        val installed = InstalledAppInfo("me.timschneeberger.shizustore", "ShizuStore", "1.5.2", 152L)
        val json = """
            {
              "packageName": "me.timschneeberger.shizustore",
              "suggestedVersionCode": 153,
              "packages": [
                {"versionName": "1.5.3", "versionCode": 153},
                {"versionName": "1.5.2", "versionCode": 152}
              ]
            }
        """.trimIndent()
        val parsed = OpenSourceUpdaterParser.parseFdroidPackageResponse(installed, json)
        assertNotNull(parsed)
        assertTrue(parsed!!.isUpdateAvailable)
        assertEquals("1.5.3", parsed.latestVersionName)
        assertEquals("https://f-droid.org/repo/me.timschneeberger.shizustore_153.apk", parsed.downloadUrl)
    }

    @Test
    fun selectBestApkAssetPrefersArm64ReleaseOverDebug() {
        val assets = JSONArray().apply {
            put(JSONObject().put("name", "app-debug.apk").put("browser_download_url", "https://example.com/debug.apk"))
            put(JSONObject().put("name", "app-x86_64.apk").put("browser_download_url", "https://example.com/x86.apk"))
            put(JSONObject().put("name", "app-arm64-v8a-release.apk").put("browser_download_url", "https://example.com/arm64.apk"))
        }
        assertEquals("https://example.com/arm64.apk", OpenSourceUpdaterParser.selectBestApkAsset(assets, "arm64-v8a"))
    }

    @Test
    fun extractGithubReposFromAwesomeShizukuMarkdown() {
        val md = """
            - [ShizuStore](https://github.com/timschneeb/ShizuStore) - App store
            - [OmniShizuku](https://github.com/krishna3163/OmniShizuku) - Manager
            - Dup [ShizuStore](https://github.com/timschneeb/ShizuStore/)
        """.trimIndent()
        val repos = OpenSourceUpdaterParser.extractGithubReposFromMarkdown(md)
        assertEquals(listOf("timschneeb/ShizuStore", "krishna3163/OmniShizuku"), repos)
    }
}
