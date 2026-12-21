package moe.shizuku.manager.module.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginDownloadStateTest {

    @Test
    fun stateTransitionsEnforceValidLifecycle() {
        assertTrue(PluginDownloadStatus.canTransition(PluginDownloadStatus.QUEUED, PluginDownloadStatus.CONNECTING))
        assertTrue(PluginDownloadStatus.canTransition(PluginDownloadStatus.CONNECTING, PluginDownloadStatus.DOWNLOADING))
        assertTrue(PluginDownloadStatus.canTransition(PluginDownloadStatus.DOWNLOADING, PluginDownloadStatus.VERIFYING))
        assertTrue(PluginDownloadStatus.canTransition(PluginDownloadStatus.VERIFYING, PluginDownloadStatus.COMPLETED))
        assertTrue(PluginDownloadStatus.canTransition(PluginDownloadStatus.DOWNLOADING, PluginDownloadStatus.PAUSED))
        assertTrue(PluginDownloadStatus.canTransition(PluginDownloadStatus.PAUSED, PluginDownloadStatus.QUEUED))
        assertTrue(PluginDownloadStatus.canTransition(PluginDownloadStatus.FAILED, PluginDownloadStatus.QUEUED))

        assertFalse(PluginDownloadStatus.canTransition(PluginDownloadStatus.QUEUED, PluginDownloadStatus.COMPLETED))
        assertFalse(PluginDownloadStatus.canTransition(PluginDownloadStatus.COMPLETED, PluginDownloadStatus.DOWNLOADING))
        assertFalse(PluginDownloadStatus.canTransition(PluginDownloadStatus.CANCELLED, PluginDownloadStatus.VERIFYING))
    }

    @Test
    fun progressPercentHandlesKnownUnknownAndCompletedSizes() {
        val base = PluginDownloadRecord(
            downloadId = "abc",
            pluginId = "demo",
            pluginName = "Demo",
            version = "1.0.0",
            downloadUrl = "https://example.com/demo.zip",
            destinationPath = "/tmp/demo.zip",
            tempPath = "/tmp/demo.zip.part"
        )
        assertEquals(-1, base.progressPercent())
        assertEquals(50, base.copy(downloadedBytes = 500L, totalBytes = 1000L).progressPercent())
        assertEquals(100, base.copy(downloadedBytes = 1200L, totalBytes = 1000L).progressPercent())
        assertEquals(100, base.copy(status = PluginDownloadStatus.COMPLETED, downloadedBytes = 0L, totalBytes = -1L).progressPercent())
    }

    @Test
    fun dedupeKeyAndHttpsValidationWorkDeterministically() {
        assertEquals(
            PluginDownloadKeys.dedupeKey("BatteryOptimizer", "1.0.0"),
            PluginDownloadKeys.dedupeKey("batteryoptimizer", "1.0.0")
        )
        assertNotEquals(
            PluginDownloadKeys.dedupeKey("BatteryOptimizer", "1.0.0"),
            PluginDownloadKeys.dedupeKey("BatteryOptimizer", "2.0.0")
        )

        assertTrue(PluginDownloadKeys.isHttpsUrl("https://raw.githubusercontent.com/krishna3163/OmniShizuku-AxPlugin/main/plugins.json"))
        assertFalse(PluginDownloadKeys.isHttpsUrl("http://example.com/plugin.zip"))
        assertFalse(PluginDownloadKeys.isHttpsUrl("file:///sdcard/plugin.zip"))
        assertFalse(PluginDownloadKeys.isHttpsUrl(""))
    }

    @Test
    fun jsonRoundTripPreservesAllFields() {
        val original = PluginDownloadRecord(
            downloadId = "id123",
            pluginId = "battery_opt",
            pluginName = "Battery Optimizer",
            version = "2.1.0",
            downloadUrl = "https://example.com/battery_opt.zip",
            destinationPath = "/data/user/0/pkg/files/battery_opt.zip",
            tempPath = "/data/user/0/pkg/files/battery_opt.zip.part",
            downloadedBytes = 2048L,
            totalBytes = 4096L,
            expectedSha256 = "deadbeef",
            computedSha256 = null,
            etag = "\"etag-1\"",
            lastModified = "Mon, 21 Dec 2026 10:00:00 GMT",
            status = PluginDownloadStatus.PAUSED,
            retryCount = 1,
            errorMessage = "Paused by user",
            supportsRange = true,
            createdAtMillis = 100L,
            updatedAtMillis = 200L
        )
        val restored = PluginDownloadRecord.fromJson(original.toJson())
        assertNotNull(restored)
        assertEquals(original, restored)
    }
}
