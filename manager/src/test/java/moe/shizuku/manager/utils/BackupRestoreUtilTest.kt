package moe.shizuku.manager.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupRestoreUtilTest {

    @Test
    fun sanitizeEntryNameRejectsTraversalAndNullBytes() {
        assertNull(BackupRestoreUtil.sanitizeEntryName("../evil.sh"))
        assertNull(BackupRestoreUtil.sanitizeEntryName("modules/../../evil.sh"))
        assertNull(BackupRestoreUtil.sanitizeEntryName("/etc/passwd"))
        assertNull(BackupRestoreUtil.sanitizeEntryName("modules/test\u0000.sh"))
        assertEquals("modules/qs_tiles/module.prop", BackupRestoreUtil.sanitizeEntryName("modules/qs_tiles/module.prop"))
    }

    @Test
    fun inspectBackupReturnsPreviewForValidArchive() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            zos.putNextEntry(ZipEntry("settings.json"))
            zos.write("""{"tcp_mode":{"type":"Boolean","value":true}}""".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("allowed_apps.json"))
            zos.write("""["com.example.app1","com.example.app2"]""".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("modules/qs_tiles/module.prop"))
            zos.write("id=qs_tiles\nname=QS Tiles\n".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("backup_manifest.json"))
            zos.write("""{"formatVersion":2}""".toByteArray())
            zos.closeEntry()
        }

        val preview = BackupRestoreUtil.inspectBackup(ByteArrayInputStream(out.toByteArray()))
        assertEquals(2, preview.formatVersion)
        assertTrue(preview.hasSettings)
        assertEquals(1, preview.settingsCount)
        assertTrue(preview.hasAllowedApps)
        assertEquals(2, preview.allowedAppsCount)
        assertEquals(listOf("qs_tiles"), preview.moduleIds)
    }

    @Test(expected = IllegalArgumentException::class)
    fun inspectBackupRejectsPathTraversalEntry() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            zos.putNextEntry(ZipEntry("modules/../../evil.sh"))
            zos.write("echo pwn".toByteArray())
            zos.closeEntry()
        }
        BackupRestoreUtil.inspectBackup(ByteArrayInputStream(out.toByteArray()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun inspectBackupRejectsExcessiveEntryCount() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for (i in 0..(BackupRestoreUtil.MAX_ENTRIES + 2)) {
                zos.putNextEntry(ZipEntry("modules/mod/f_$i.txt"))
                zos.closeEntry()
            }
        }
        BackupRestoreUtil.inspectBackup(ByteArrayInputStream(out.toByteArray()))
    }
}
