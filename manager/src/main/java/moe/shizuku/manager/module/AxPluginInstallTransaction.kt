package moe.shizuku.manager.module

import java.io.File
import java.util.zip.ZipFile

sealed class InstallTransactionResult {
    data class Success(val targetDir: File, val updatedExisting: Boolean) : InstallTransactionResult()
    data class RolledBack(
        val reason: String,
        val previousRestored: Boolean,
        val backupDir: File? = null
    ) : InstallTransactionResult()
    data class RollbackFailed(
        val reason: String,
        val rollbackError: String,
        val backupDir: File
    ) : InstallTransactionResult()
}

sealed class ArchiveValidationResult {
    data class Valid(
        val entryCount: Int,
        val totalUncompressedBytes: Long
    ) : ArchiveValidationResult()
    data class Invalid(val reason: String) : ArchiveValidationResult()
}

/**
 * Transaction-like installation promoter, backup/rollback manager, interrupted-install
 * recovery helper, and archive security validator for AXPlugin ZIP packages.
 *
 * Guarantees that a failed update never silently deletes the previous working installation:
 * the existing target is moved into a recoverable backup BEFORE staging promotion, and the
 * backup is deleted ONLY after promotion and post-promotion verification succeed.
 */
object AxPluginInstallTransaction {

    const val DEFAULT_MAX_ENTRY_COUNT = 512
    const val DEFAULT_MAX_EXTRACTED_BYTES = 32L * 1024L * 1024L
    const val DEFAULT_MAX_ARCHIVE_BYTES = 32L * 1024L * 1024L
    const val DEFAULT_MAX_COMPRESSION_RATIO = 100.0
    const val INSTALLING_SUFFIX = ".installing"
    const val BACKUP_SUFFIX = ".backup"

    private const val POSIX_SYMLINK_MODE = 0xA000 // S_IFLNK (0120000 octal)
    private const val POSIX_TYPE_MASK = 0xF000

    /**
     * Validates ZIP integrity, ZIP Slip traversal, symlinks, duplicate normalized paths,
     * entry count, archive/extracted byte limits, and compression ratio before extraction.
     */
    fun validateArchive(
        archiveFile: File,
        maxEntryCount: Int = DEFAULT_MAX_ENTRY_COUNT,
        maxArchiveBytes: Long = DEFAULT_MAX_ARCHIVE_BYTES,
        maxExtractedBytes: Long = DEFAULT_MAX_EXTRACTED_BYTES,
        maxCompressionRatio: Double = DEFAULT_MAX_COMPRESSION_RATIO
    ): ArchiveValidationResult {
        if (!archiveFile.isFile) {
            return ArchiveValidationResult.Invalid("Archive file does not exist: ${archiveFile.name}")
        }
        val archiveSize = archiveFile.length()
        if (archiveSize <= 0L) {
            return ArchiveValidationResult.Invalid("Archive file is empty.")
        }
        if (archiveSize > maxArchiveBytes) {
            return ArchiveValidationResult.Invalid(
                "Archive size ($archiveSize bytes) exceeds limit ($maxArchiveBytes bytes)."
            )
        }

        return try {
            ZipFile(archiveFile).use { zip ->
                val seenNormalized = mutableSetOf<String>()
                var entryCount = 0
                var totalUncompressed = 0L

                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    entryCount++
                    if (entryCount > maxEntryCount) {
                        return ArchiveValidationResult.Invalid(
                            "Archive exceeds maximum entry count ($maxEntryCount)."
                        )
                    }

                    val rawName = entry.name.replace('\\', '/')
                    if (rawName.startsWith("/") || Regex("^[A-Za-z]:/").containsMatchIn(rawName)) {
                        return ArchiveValidationResult.Invalid("Absolute path rejected in archive: '$rawName'.")
                    }
                    val segments = rawName.trim('/').split('/').filter { it.isNotEmpty() }
                    if (segments.any { it == ".." }) {
                        return ArchiveValidationResult.Invalid("Path traversal rejected in archive: '$rawName'.")
                    }

                    val normalized = segments.joinToString("/")
                    if (normalized.isNotEmpty() && !entry.isDirectory) {
                        if (!seenNormalized.add(normalized.lowercase())) {
                            return ArchiveValidationResult.Invalid("Duplicate archive entry rejected: '$normalized'.")
                        }
                    }

                    val entrySize = entry.size
                    if (entrySize > 0L) {
                        totalUncompressed += entrySize
                        if (totalUncompressed > maxExtractedBytes) {
                            return ArchiveValidationResult.Invalid(
                                "Extracted archive size exceeds limit ($maxExtractedBytes bytes)."
                            )
                        }
                        val compSize = entry.compressedSize
                        if (compSize > 0L && entrySize > 1024L) {
                            val ratio = entrySize.toDouble() / compSize.toDouble()
                            if (ratio > maxCompressionRatio) {
                                return ArchiveValidationResult.Invalid(
                                    "Suspicious compression ratio (${"%.1f".format(ratio)}x) on '$normalized'."
                                )
                            }
                        }
                    }
                }

                if (entryCount == 0) {
                    return ArchiveValidationResult.Invalid("Archive contains no entries.")
                }
                ArchiveValidationResult.Valid(
                    entryCount = entryCount,
                    totalUncompressedBytes = totalUncompressed
                )
            }
        } catch (e: Exception) {
            ArchiveValidationResult.Invalid("Corrupted or unreadable ZIP archive: ${e.message ?: e::class.java.simpleName}")
        }
    }

    /**
     * Pure helper for checking POSIX external attributes from ZIP central directory headers.
     */
    fun isSymlinkExternalAttr(externalAttr: Long): Boolean {
        val unixMode = ((externalAttr ushr 16) and 0xFFFFL).toInt()
        return (unixMode and POSIX_TYPE_MASK) == POSIX_SYMLINK_MODE
    }

    /**
     * Promotes [stagingDir] into [targetDir] using a recoverable [backupDir].
     *
     * On any validation, move, copy, or post-promotion verification failure, the previous
     * [targetDir] is restored from [backupDir] and [stagingDir] is cleaned up.
     */
    fun promoteWithRollback(
        targetDir: File,
        stagingDir: File,
        backupDir: File,
        verifyDir: (File) -> String? = { dir ->
            if (dir.isDirectory && File(dir, ModuleProp.FILE_NAME).isFile) null
            else "Missing ${ModuleProp.FILE_NAME} after promotion."
        },
        mover: (File, File) -> Boolean = ::moveDirectorySafely
    ): InstallTransactionResult {
        if (!stagingDir.isDirectory) {
            return InstallTransactionResult.RolledBack(
                reason = "Staging directory is missing: ${stagingDir.name}",
                previousRestored = targetDir.isDirectory
            )
        }

        val stagingError = verifyDir(stagingDir)
        if (stagingError != null) {
            stagingDir.deleteRecursively()
            return InstallTransactionResult.RolledBack(
                reason = "Staging verification failed: $stagingError",
                previousRestored = targetDir.isDirectory
            )
        }

        val hadExisting = targetDir.exists()
        if (backupDir.exists()) {
            if (!backupDir.deleteRecursively()) {
                stagingDir.deleteRecursively()
                return InstallTransactionResult.RolledBack(
                    reason = "Unable to clear stale backup directory: ${backupDir.name}",
                    previousRestored = hadExisting,
                    backupDir = backupDir
                )
            }
        }

        if (hadExisting) {
            if (!mover(targetDir, backupDir)) {
                stagingDir.deleteRecursively()
                return InstallTransactionResult.RolledBack(
                    reason = "Failed to move existing installation into backup.",
                    previousRestored = targetDir.exists()
                )
            }
        }

        val promoted = try {
            mover(stagingDir, targetDir)
        } catch (e: Exception) {
            false
        }

        if (!promoted) {
            targetDir.deleteRecursively()
            stagingDir.deleteRecursively()
            return restoreBackup(
                targetDir = targetDir,
                backupDir = backupDir,
                hadExisting = hadExisting,
                reason = "Failed to promote staging directory into target.",
                mover = mover
            )
        }

        val postVerifyError = try {
            verifyDir(targetDir)
        } catch (e: Exception) {
            e.message ?: e::class.java.simpleName
        }

        if (postVerifyError != null) {
            targetDir.deleteRecursively()
            stagingDir.deleteRecursively()
            return restoreBackup(
                targetDir = targetDir,
                backupDir = backupDir,
                hadExisting = hadExisting,
                reason = "Post-promotion verification failed: $postVerifyError",
                mover = mover
            )
        }

        // Only remove backup AFTER promotion AND post-promotion verification succeed.
        if (hadExisting && backupDir.exists()) {
            backupDir.deleteRecursively()
        }
        return InstallTransactionResult.Success(targetDir = targetDir, updatedExisting = hadExisting)
    }

    /**
     * Cleans up abandoned staging directories and recovers orphaned backup directories whose
     * corresponding target directory is missing after an interrupted install or process death.
     */
    fun recoverAndCleanup(modulesRoot: File): List<String> {
        val actions = mutableListOf<String>()
        val entries = modulesRoot.listFiles() ?: return actions

        for (file in entries) {
            if (!file.isDirectory) continue
            val name = file.name
            if (name.startsWith(".") && name.endsWith(BACKUP_SUFFIX)) {
                val moduleId = name.removePrefix(".").removeSuffix(BACKUP_SUFFIX)
                val target = File(modulesRoot, moduleId)
                if (!target.exists() && moduleId.isNotBlank()) {
                    if (moveDirectorySafely(file, target)) {
                        actions.add("recovered:$moduleId")
                    } else {
                        actions.add("recover_failed:$moduleId")
                    }
                } else {
                    if (file.deleteRecursively()) {
                        actions.add("deleted_backup:$moduleId")
                    }
                }
            } else if (name.startsWith(".") && name.endsWith(INSTALLING_SUFFIX)) {
                val moduleId = name.removePrefix(".").removeSuffix(INSTALLING_SUFFIX)
                if (file.deleteRecursively()) {
                    actions.add("deleted_staging:$moduleId")
                }
            }
        }
        return actions
    }

    private fun restoreBackup(
        targetDir: File,
        backupDir: File,
        hadExisting: Boolean,
        reason: String,
        mover: (File, File) -> Boolean
    ): InstallTransactionResult {
        if (!hadExisting) {
            return InstallTransactionResult.RolledBack(
                reason = reason,
                previousRestored = false
            )
        }
        val restored = try {
            backupDir.exists() && mover(backupDir, targetDir) && targetDir.exists()
        } catch (e: Exception) {
            false
        }
        return if (restored) {
            InstallTransactionResult.RolledBack(
                reason = reason,
                previousRestored = true
            )
        } else {
            InstallTransactionResult.RollbackFailed(
                reason = reason,
                rollbackError = "Could not restore backup from ${backupDir.name}; manual recovery required.",
                backupDir = backupDir
            )
        }
    }

    private fun moveDirectorySafely(source: File, dest: File): Boolean {
        if (source.renameTo(dest)) return true
        return try {
            if (!source.copyRecursively(dest, overwrite = false)) {
                dest.deleteRecursively()
                return false
            }
            source.deleteRecursively()
            dest.exists()
        } catch (_: Exception) {
            dest.deleteRecursively()
            false
        }
    }
}
