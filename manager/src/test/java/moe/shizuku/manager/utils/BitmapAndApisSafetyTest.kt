package moe.shizuku.manager.utils

import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class BitmapAndApisSafetyTest {

    @Test
    fun computeBitmapSampleSize_downsamplesHugeImagesBelowCanvasLimit() {
        assertEquals(1, computeBitmapSampleSize(400, 300, 1024, 512))
        // 8192x4096 exceeds 1024x512 by 8x -> sample size 8 gives 1024x512
        assertEquals(8, computeBitmapSampleSize(8192, 4096, 1024, 512))
        // Guard against invalid dimensions
        assertEquals(1, computeBitmapSampleSize(0, 0, 512, 512))
    }

    @Test
    fun decodeSampledBitmapFromFile_returnsNullForMissingOrEmptyFile() {
        val missing = File("does_not_exist_${System.nanoTime()}.png")
        assertNull(decodeSampledBitmapFromFile(missing, 512, 512))

        val empty = Files.createTempFile("omni_empty_", ".png").toFile()
        try {
            assertNull(decodeSampledBitmapFromFile(empty, 512, 512))
        } finally {
            empty.delete()
        }
    }

    @Test
    fun safeBinderGuard_catchesSecurityExceptionWithoutCrashing() {
        val packageInfoResult: String? = ShizukuBinderGuard.executeSafely(fallback = null) {
            throw SecurityException("Permission Denial: transactRemote from pid=16419 requires permission")
        }
        assertNull(packageInfoResult)

        val denied = ShizukuBinderGuard.executeSafely(fallback = PackageManager.PERMISSION_DENIED) {
            throw SecurityException("transactRemote denied")
        }
        assertEquals(PackageManager.PERMISSION_DENIED, denied)
        assertTrue(ShizukuBinderGuard.executeSafely(fallback = emptyList<String>()) { listOf("ok") }.size == 1)
    }
}
