package moe.shizuku.manager.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RootBinaryDetectorTest {

    @Test
    fun findSuBinaryPaths_detectsProductBinSu() {
        val found = RootBinaryDetector.findSuBinaryPaths(
            pathEnv = "/product/bin:/system/bin",
            existsCheck = { it == "/product/bin/su" }
        )
        assertEquals(listOf("/product/bin/su"), found)
    }

    @Test
    fun findSuBinaryPaths_scansCustomPathWithoutDuplicates() {
        val customDir = "/custom/root/bin"
        val sep = File.pathSeparator
        val found = RootBinaryDetector.findSuBinaryPaths(
            pathEnv = "/product/bin$sep$customDir$sep$customDir/",
            existsCheck = { it == "/product/bin/su" || it == "$customDir/su" }
        )
        assertTrue(found.contains("/product/bin/su"))
        assertTrue(found.contains("$customDir/su"))
        assertEquals(2, found.size)
    }
}
