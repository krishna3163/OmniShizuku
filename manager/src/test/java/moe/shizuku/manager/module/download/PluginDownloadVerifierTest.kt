package moe.shizuku.manager.module.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PluginDownloadVerifierTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun verifyPackageChecksSizeSha256AndZipSecurity() {
        val validZip = File(temp.root, "valid.zip.part")
        ZipOutputStream(validZip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("module.prop"))
            zos.write("id=valid_mod\nname=Valid Mod\nversion=1.0".toByteArray())
            zos.closeEntry()
        }
        val sha = PluginDownloadVerifier.computeSha256(validZip)
        val ok = PluginDownloadVerifier.verifyPackage(validZip, expectedSize = validZip.length(), expectedSha256 = sha)
        assertTrue(ok is PackageVerificationResult.Verified)
        assertEquals(sha, (ok as PackageVerificationResult.Verified).sha256)

        val badSha = PluginDownloadVerifier.verifyPackage(validZip, expectedSha256 = "0".repeat(64))
        assertTrue(badSha is PackageVerificationResult.Invalid)
        assertTrue((badSha as PackageVerificationResult.Invalid).reason.contains("SHA-256"))

        val badSize = PluginDownloadVerifier.verifyPackage(validZip, expectedSize = validZip.length() + 10L)
        assertTrue(badSize is PackageVerificationResult.Invalid)
        assertTrue((badSize as PackageVerificationResult.Invalid).reason.contains("size mismatch"))

        val zipSlip = File(temp.root, "slip.zip.part")
        ZipOutputStream(zipSlip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("../evil.sh"))
            zos.write("echo bad".toByteArray())
            zos.closeEntry()
        }
        val rejected = PluginDownloadVerifier.verifyPackage(zipSlip)
        assertTrue(rejected is PackageVerificationResult.Invalid)
    }

    @Test
    fun promoteAtomicallyMovesTempFileToFinalDestination() {
        val part = File(temp.root, "pkg.zip.part").apply { writeBytes("zipdata".toByteArray()) }
        val finalFile = File(temp.root, "out/pkg.zip")

        assertTrue(PluginDownloadVerifier.promoteAtomically(part, finalFile))
        assertFalse(part.exists())
        assertTrue(finalFile.isFile)
        assertEquals("zipdata", finalFile.readText())
    }

    @Test
    fun decideRangeResumeHandles206_200_ValidatorMismatchAndBadContentRange() {
        val resumeOk = PluginDownloadVerifier.decideRangeResume(
            responseCode = 206,
            existingTempBytes = 500L,
            contentRangeHeader = "bytes 500-999/1000",
            expectedEtag = "\"v1\"",
            serverEtag = "\"v1\"",
            expectedLastModified = "Mon, 21 Dec 2026 00:00:00 GMT",
            serverLastModified = "Mon, 21 Dec 2026 00:00:00 GMT"
        )
        assertTrue(resumeOk.append)
        assertEquals(500L, resumeOk.resumeFromByte)
        assertEquals(1000L, PluginDownloadVerifier.parseTotalBytesFromContentRange("bytes 500-999/1000"))

        val noRange = PluginDownloadVerifier.decideRangeResume(
            responseCode = 200,
            existingTempBytes = 500L,
            contentRangeHeader = null,
            expectedEtag = "\"v1\"",
            serverEtag = "\"v1\"",
            expectedLastModified = null,
            serverLastModified = null
        )
        assertFalse(noRange.append)
        assertEquals(0L, noRange.resumeFromByte)
        assertNotNull(noRange.resetReason)

        val etagChanged = PluginDownloadVerifier.decideRangeResume(
            responseCode = 206,
            existingTempBytes = 500L,
            contentRangeHeader = "bytes 500-999/1000",
            expectedEtag = "\"v1\"",
            serverEtag = "\"v2\"",
            expectedLastModified = null,
            serverLastModified = null
        )
        assertFalse(etagChanged.append)
        assertTrue(etagChanged.resetReason!!.contains("ETag"))

        val wrongOffset = PluginDownloadVerifier.decideRangeResume(
            responseCode = 206,
            existingTempBytes = 500L,
            contentRangeHeader = "bytes 400-999/1000",
            expectedEtag = null,
            serverEtag = null,
            expectedLastModified = null,
            serverLastModified = null
        )
        assertFalse(wrongOffset.append)
        assertTrue(wrongOffset.resetReason!!.contains("start"))
    }
}
