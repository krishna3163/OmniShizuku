package com.droid.dolphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class IrPackStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun zipOf(entries: Map<String, String>): File {
        val zip = File(temp.root, "pack-${System.nanoTime()}.zip")
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            for ((name, content) in entries) {
                out.putNextEntry(ZipEntry(name))
                out.write(content.toByteArray())
                out.closeEntry()
            }
        }
        return zip
    }

    @Test
    fun `unzips a valid pack and counts files`() {
        val zip = zipOf(
            mapOf(
                "Flipper-IRDB-main/TV/LG/model.ir" to "name: Power\n",
                "Flipper-IRDB-main/AC/Daikin/model.ir" to "name: On\n",
            )
        )
        val dest = File(temp.root, "out")
        val count = IrPackStore.unzip(zip, dest)

        assertEquals(2, count)
        assertEquals("name: Power\n", File(dest, "Flipper-IRDB-main/TV/LG/model.ir").readText())
        assertEquals("name: On\n", File(dest, "Flipper-IRDB-main/AC/Daikin/model.ir").readText())
    }

    @Test
    fun `zip-slip entries are skipped`() {
        val zip = zipOf(
            mapOf(
                "Flipper-IRDB-main/TV/LG/model.ir" to "name: Power\n",
                "../escaped.txt" to "nope",
                "../../escaped2.txt" to "nope",
            )
        )
        val dest = File(temp.root, "safe/out")
        val count = IrPackStore.unzip(zip, dest)

        assertEquals(1, count)
        assertTrue(File(dest, "Flipper-IRDB-main/TV/LG/model.ir").isFile)
        assertFalse(File(temp.root, "escaped.txt").exists())
        assertFalse(File(temp.root, "safe/escaped.txt").exists())
        assertFalse(File(temp.root.parentFile, "escaped2.txt").exists())
    }

    @Test
    fun `an empty archive writes zero files`() {
        val zip = File(temp.root, "empty.zip")
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            out.putNextEntry(ZipEntry("Flipper-IRDB-main/TV/empty/"))
            out.closeEntry()
        }
        val dest = File(temp.root, "empty-out")
        assertEquals(0, IrPackStore.unzip(zip, dest))
    }
}
