package moe.shizuku.manager.module.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PluginDownloadRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun persistsMetadataAcrossSimulatedRestartAndReconcilesInFlightDownloads() {
        val storageDir = temp.newFolder("downloads")
        val repo1 = PluginDownloadRepository(storageDir)

        val dest = repo1.destinationFileFor("adpf_engine", "v5")
        val part = repo1.tempFileFor(dest)
        part.parentFile?.mkdirs()
        part.writeBytes(ByteArray(512) { 1 })

        val id = PluginDownloadKeys.dedupeKey("adpf_engine", "v5")
        repo1.upsert(
            PluginDownloadRecord(
                downloadId = id,
                pluginId = "adpf_engine",
                pluginName = "ADPF Engine",
                version = "v5",
                downloadUrl = "https://example.com/adpf.zip",
                destinationPath = dest.absolutePath,
                tempPath = part.absolutePath,
                downloadedBytes = 256L,
                totalBytes = 1024L,
                status = PluginDownloadStatus.DOWNLOADING
            )
        )
        assertNotNull(repo1.findActiveForPluginVersion("adpf_engine", "v5"))

        // Simulate process death & restart by constructing a new repository instance over the same directory
        val repo2 = PluginDownloadRepository(storageDir)
        val reconciled = repo2.get(id)
        assertNotNull(reconciled)
        assertEquals(PluginDownloadStatus.PAUSED, reconciled!!.status)
        assertEquals(512L, reconciled.downloadedBytes)
        assertEquals(
            PluginDownloadStatus.PAUSED,
            repo2.downloads.value.firstOrNull { it.downloadId == id }?.status
        )
        assertNull(repo2.findActiveForPluginVersion("adpf_engine", "v5"))
        assertTrue(part.isFile)
    }

    @Test
    fun completedLookupRequiresExistingDestinationFileAndRemoveDeletesWhenRequested() {
        val storageDir = temp.newFolder("downloads2")
        val repo = PluginDownloadRepository(storageDir)
        val dest = repo.destinationFileFor("demo", "1.0")
        val part = repo.tempFileFor(dest)
        dest.writeBytes(ByteArray(128) { 2 })
        part.writeBytes(ByteArray(64) { 3 })

        val id = PluginDownloadKeys.dedupeKey("demo", "1.0")
        repo.upsert(
            PluginDownloadRecord(
                downloadId = id,
                pluginId = "demo",
                pluginName = "Demo",
                version = "1.0",
                downloadUrl = "https://example.com/demo.zip",
                destinationPath = dest.absolutePath,
                tempPath = part.absolutePath,
                downloadedBytes = 128L,
                totalBytes = 128L,
                status = PluginDownloadStatus.COMPLETED
            )
        )

        assertNotNull(repo.findCompletedForPluginVersion("demo", "1.0"))

        assertTrue(repo.remove(id, deleteFiles = true))
        assertNull(repo.get(id))
        assertFalse(dest.exists())
        assertFalse(part.exists())
    }
}
