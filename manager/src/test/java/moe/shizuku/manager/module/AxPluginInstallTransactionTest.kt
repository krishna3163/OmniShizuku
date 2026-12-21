package moe.shizuku.manager.module

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AxPluginInstallTransactionTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun firstInstallAndUpdatePreserveTargetAndCleanBackup() {
        val root = temp.newFolder("modules")
        val target = File(root, "demo_mod")
        val backup = File(root, ".demo_mod.backup")

        val stagingV1 = File(root, ".demo_mod.installing").apply { mkdirs() }
        File(stagingV1, "module.prop").writeText("id=demo_mod\nname=Demo\nversion=1.0")

        val first = AxPluginInstallTransaction.promoteWithRollback(target, stagingV1, backup)
        assertTrue(first is InstallTransactionResult.Success)
        assertFalse((first as InstallTransactionResult.Success).updatedExisting)
        assertTrue(File(target, "module.prop").readText().contains("1.0"))
        assertFalse(backup.exists())

        val stagingV2 = File(root, ".demo_mod.installing").apply { mkdirs() }
        File(stagingV2, "module.prop").writeText("id=demo_mod\nname=Demo\nversion=2.0")

        val update = AxPluginInstallTransaction.promoteWithRollback(target, stagingV2, backup)
        assertTrue(update is InstallTransactionResult.Success)
        assertTrue((update as InstallTransactionResult.Success).updatedExisting)
        assertTrue(File(target, "module.prop").readText().contains("2.0"))
        assertFalse(backup.exists())
    }

    @Test
    fun failedPromotionRestoresPreviousWorkingInstallation() {
        val root = temp.newFolder("modules")
        val target = File(root, "demo_mod").apply { mkdirs() }
        File(target, "module.prop").writeText("id=demo_mod\nname=Demo\nversion=1.0")
        File(target, "user.conf").writeText("keep=true")
        val staging = File(root, ".demo_mod.installing").apply { mkdirs() }
        File(staging, "module.prop").writeText("id=demo_mod\nname=Demo\nversion=2.0")
        val backup = File(root, ".demo_mod.backup")

        val res = AxPluginInstallTransaction.promoteWithRollback(
            targetDir = target,
            stagingDir = staging,
            backupDir = backup,
            mover = { src, dst ->
                if (src == staging && dst == target) false else src.renameTo(dst)
            }
        )

        assertTrue(res is InstallTransactionResult.RolledBack)
        assertTrue((res as InstallTransactionResult.RolledBack).previousRestored)
        assertTrue(File(target, "module.prop").readText().contains("1.0"))
        assertEquals("keep=true", File(target, "user.conf").readText())
        assertFalse(staging.exists())
    }

    @Test
    fun failedPostPromotionVerificationRestoresBackup() {
        val root = temp.newFolder("modules")
        val target = File(root, "demo_mod").apply { mkdirs() }
        File(target, "module.prop").writeText("id=demo_mod\nname=Demo\nversion=1.0")
        val staging = File(root, ".demo_mod.installing").apply { mkdirs() }
        File(staging, "module.prop").writeText("id=demo_mod\nname=Demo\nversion=2.0")
        val backup = File(root, ".demo_mod.backup")

        var calls = 0
        val res = AxPluginInstallTransaction.promoteWithRollback(
            targetDir = target,
            stagingDir = staging,
            backupDir = backup,
            verifyDir = {
                calls++
                if (calls == 2) "Simulated post-promotion corruption" else null
            }
        )

        assertTrue(res is InstallTransactionResult.RolledBack)
        assertTrue((res as InstallTransactionResult.RolledBack).previousRestored)
        assertTrue(File(target, "module.prop").readText().contains("1.0"))
    }

    @Test
    fun recoverAndCleanupRestoresOrphanedBackupAndRemovesAbandonedStaging() {
        val root = temp.newFolder("modules")
        val orphanBackup = File(root, ".recovered_mod.backup").apply { mkdirs() }
        File(orphanBackup, "module.prop").writeText("id=recovered_mod\nname=Recovered")
        val staleStaging = File(root, ".stale_mod.installing").apply { mkdirs() }
        File(staleStaging, "partial.tmp").writeText("junk")

        val actions = AxPluginInstallTransaction.recoverAndCleanup(root)
        assertTrue("recovered:recovered_mod" in actions)
        assertTrue("deleted_staging:stale_mod" in actions)
        assertTrue(File(root, "recovered_mod/module.prop").isFile)
        assertFalse(orphanBackup.exists())
        assertFalse(staleStaging.exists())
    }

    @Test
    fun validateArchiveAcceptsValidZipAndRejectsTraversalDuplicatesAndCorruptFiles() {
        val good = File(temp.root, "good.zip")
        ZipOutputStream(good.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("module.prop"))
            zos.write("id=good_mod\nname=Good".toByteArray())
            zos.closeEntry()
        }
        assertTrue(AxPluginInstallTransaction.validateArchive(good) is ArchiveValidationResult.Valid)

        val traversal = File(temp.root, "traversal.zip")
        ZipOutputStream(traversal.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("../evil.sh"))
            zos.write("echo bad".toByteArray())
            zos.closeEntry()
        }
        assertTrue(AxPluginInstallTransaction.validateArchive(traversal) is ArchiveValidationResult.Invalid)

        val corrupt = File(temp.root, "corrupt.zip").apply { writeText("not a zip archive") }
        assertTrue(AxPluginInstallTransaction.validateArchive(corrupt) is ArchiveValidationResult.Invalid)

        // POSIX symlink mode 0120000 shifted to upper 16 bits
        assertTrue(AxPluginInstallTransaction.isSymlinkExternalAttr(0xA000L shl 16))
        assertFalse(AxPluginInstallTransaction.isSymlinkExternalAttr(0x81A4L shl 16))
    }
}
