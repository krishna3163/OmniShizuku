package moe.shizuku.manager.module

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CuratedAppFeedStoreTest {

    @Test
    fun buildEntriesJoinsReleasesStatusAndReadmeWithLicenseAndMirrorApk() {
        val readme = """
            ## Essential Apps

            | App | Description | License | Links |
            | --- | --- | --- | --- |
            | **[Shizuku](https://github.com/RikkaApps/Shizuku)** | Use system APIs without root. | Apache-2.0 | [GitHub](https://github.com/RikkaApps/Shizuku) |
            | **[Hail](https://github.com/aistra0528/Hail)** | Freeze Android apps. | GPL-3.0 | [GitHub](https://github.com/aistra0528/Hail) |
        """.trimIndent()

        val releases = """
            {
              "shizuku": {
                "source_repository": "RikkaApps/Shizuku",
                "source_tag": "v13.6.0",
                "mirror_release_tag": "shizuku-v13.6.0",
                "mirror_release_url": "https://github.com/krishna3163/best_shizuku_apps_for_android_no_root/releases/tag/shizuku-v13.6.0",
                "assets": [
                  {
                    "filename": "shizuku-v13.6.0-release.apk",
                    "sha256": "6e273ab0e991c4e79bc8b1bbb9b9dd739ccac1a8712a541a214078886b7b790f",
                    "file_size": 2571773,
                    "architecture": "arm64-v8a, armeabi-v7a"
                  }
                ]
              }
            }
        """.trimIndent()

        val status = """
            {
              "shizuku": {
                "status": "no-update",
                "latest_version": "v13.6.0"
              }
            }
        """.trimIndent()

        val entries = CuratedAppFeedStore.buildEntries(
            kind = CuratedAppFeedKind.SHIZUKU_NO_ROOT,
            releasesRaw = releases,
            statusRaw = status,
            readmeRaw = readme,
            deviceAbis = listOf("arm64-v8a")
        )

        assertEquals(2, entries.size)
        val shizuku = entries.first { it.name == "Shizuku" }
        assertEquals("Apache-2.0", shizuku.license)
        assertEquals("v13.6.0", shizuku.version)
        assertEquals(
            "https://github.com/krishna3163/best_shizuku_apps_for_android_no_root/releases/download/shizuku-v13.6.0/shizuku-v13.6.0-release.apk",
            shizuku.apkDownloadUrl
        )
        assertNotNull(shizuku.sha256)

        val hail = entries.first { it.name == "Hail" }
        assertEquals("GPL-3.0", hail.license)
        assertTrue(hail.projectUrl.contains("aistra0528/Hail"))
    }
}
