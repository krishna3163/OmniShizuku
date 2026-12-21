package moe.shizuku.manager.module.download

import moe.shizuku.manager.module.ArchiveValidationResult
import moe.shizuku.manager.module.AxPluginInstallTransaction
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

sealed class PackageVerificationResult {
    data class Verified(
        val sha256: String,
        val sizeBytes: Long,
        val entryCount: Int,
        val uncompressedBytes: Long
    ) : PackageVerificationResult()

    data class Invalid(
        val reason: String
    ) : PackageVerificationResult()
}

data class RangeDecision(
    val resumeFromByte: Long,
    val append: Boolean,
    val resetReason: String? = null
)

/**
 * Pure integrity, HTTP Range validation, and atomic file promotion helpers for downloaded
 * AxManager plugin packages. Reuses [AxPluginInstallTransaction.validateArchive] so security
 * checks are never duplicated.
 */
object PluginDownloadVerifier {

    private const val HASH_BUFFER_SIZE = 16 * 1024
    private val CONTENT_RANGE_REGEX = Regex("""^bytes\s+(\d+)-(\d+)/(\d+|\*)$""", RegexOption.IGNORE_CASE)

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(HASH_BUFFER_SIZE)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Verifies a completed `.part` file before atomic promotion:
     * 1. Non-empty file existence check
     * 2. Expected byte size check (when known)
     * 3. SHA-256 check (when trusted metadata supplies a checksum)
     * 4. ZIP structure & security check via [AxPluginInstallTransaction.validateArchive]
     */
    fun verifyPackage(
        tempFile: File,
        expectedSize: Long = -1L,
        expectedSha256: String? = null
    ): PackageVerificationResult {
        if (!tempFile.isFile) {
            return PackageVerificationResult.Invalid("Downloaded temporary file is missing.")
        }
        val actualSize = tempFile.length()
        if (actualSize <= 0L) {
            return PackageVerificationResult.Invalid("Downloaded file is empty (0 bytes).")
        }
        if (expectedSize > 0L && actualSize != expectedSize) {
            return PackageVerificationResult.Invalid(
                "Downloaded file size mismatch: got $actualSize bytes, expected $expectedSize bytes."
            )
        }

        val actualSha256 = try {
            computeSha256(tempFile)
        } catch (e: Exception) {
            return PackageVerificationResult.Invalid(
                "Failed to compute SHA-256 checksum: ${e.message ?: e::class.java.simpleName}"
            )
        }

        val normalizedExpected = expectedSha256?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (normalizedExpected != null && !MessageDigest.isEqual(
                actualSha256.toByteArray(Charsets.UTF_8),
                normalizedExpected.toByteArray(Charsets.UTF_8)
            )
        ) {
            return PackageVerificationResult.Invalid(
                "SHA-256 checksum mismatch for downloaded package."
            )
        }

        return when (val archiveResult = AxPluginInstallTransaction.validateArchive(tempFile)) {
            is ArchiveValidationResult.Valid -> PackageVerificationResult.Verified(
                sha256 = actualSha256,
                sizeBytes = actualSize,
                entryCount = archiveResult.entryCount,
                uncompressedBytes = archiveResult.totalUncompressedBytes
            )
            is ArchiveValidationResult.Invalid -> PackageVerificationResult.Invalid(
                archiveResult.reason
            )
        }
    }

    /**
     * Atomically promotes [tempFile] to [destinationFile] only after verification succeeds.
     * Falls back to copy + size verification + delete when cross-filesystem rename is unsupported.
     */
    fun promoteAtomically(tempFile: File, destinationFile: File): Boolean {
        if (!tempFile.isFile) return false
        destinationFile.parentFile?.mkdirs()
        if (destinationFile.exists()) {
            destinationFile.delete()
        }
        if (tempFile.renameTo(destinationFile)) {
            return destinationFile.isFile && destinationFile.length() > 0L
        }
        return try {
            val expectedSize = tempFile.length()
            tempFile.copyTo(destinationFile, overwrite = true)
            if (destinationFile.isFile && destinationFile.length() == expectedSize) {
                tempFile.delete()
                true
            } else {
                destinationFile.delete()
                false
            }
        } catch (_: Exception) {
            destinationFile.delete()
            false
        }
    }

    /**
     * Evaluates an HTTP response for safe Range-based resumption.
     * Never appends unless the server returned HTTP 206 with a matching `Content-Range` start offset
     * and unchanged `ETag` / `Last-Modified` validator headers (when previously recorded).
     */
    fun decideRangeResume(
        responseCode: Int,
        existingTempBytes: Long,
        contentRangeHeader: String?,
        expectedEtag: String?,
        serverEtag: String?,
        expectedLastModified: String?,
        serverLastModified: String?
    ): RangeDecision {
        if (existingTempBytes <= 0L) {
            return RangeDecision(resumeFromByte = 0L, append = false)
        }
        if (responseCode == 200) {
            return RangeDecision(
                resumeFromByte = 0L,
                append = false,
                resetReason = "Server does not support HTTP Range resume; restarting from byte 0."
            )
        }
        if (responseCode != 206) {
            return RangeDecision(
                resumeFromByte = 0L,
                append = false,
                resetReason = "Unexpected HTTP status $responseCode for Range request."
            )
        }
        if (!expectedEtag.isNullOrBlank() && !serverEtag.isNullOrBlank() && expectedEtag != serverEtag) {
            return RangeDecision(
                resumeFromByte = 0L,
                append = false,
                resetReason = "Remote file ETag changed; restarting download to prevent corruption."
            )
        }
        if (!expectedLastModified.isNullOrBlank() && !serverLastModified.isNullOrBlank() &&
            expectedLastModified != serverLastModified
        ) {
            return RangeDecision(
                resumeFromByte = 0L,
                append = false,
                resetReason = "Remote file Last-Modified changed; restarting download to prevent corruption."
            )
        }
        val match = contentRangeHeader?.trim()?.let { CONTENT_RANGE_REGEX.matchEntire(it) }
            ?: return RangeDecision(
                resumeFromByte = 0L,
                append = false,
                resetReason = "Missing or malformed Content-Range header; restarting from byte 0."
            )
        val rangeStart = match.groupValues[1].toLongOrNull()
        if (rangeStart == null || rangeStart != existingTempBytes) {
            return RangeDecision(
                resumeFromByte = 0L,
                append = false,
                resetReason = "Server Content-Range start ($rangeStart) does not match local offset ($existingTempBytes)."
            )
        }
        return RangeDecision(resumeFromByte = existingTempBytes, append = true)
    }

    fun parseTotalBytesFromContentRange(contentRangeHeader: String?): Long {
        val match = contentRangeHeader?.trim()?.let { CONTENT_RANGE_REGEX.matchEntire(it) } ?: return -1L
        return match.groupValues[3].toLongOrNull() ?: -1L
    }
}
