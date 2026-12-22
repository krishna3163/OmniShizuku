package moe.shizuku.manager.module

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleScriptRunnerHelperTest {

    @Test
    fun recommendedTimeoutSeconds_extendsHeavyScripts() {
        assertEquals(180L, ModuleScriptRunnerHelper.recommendedTimeoutSeconds("service.sh"))
        assertEquals(180L, ModuleScriptRunnerHelper.recommendedTimeoutSeconds("post-fs-data.sh"))
        assertEquals(60L, ModuleScriptRunnerHelper.recommendedTimeoutSeconds("action.sh"))
    }

    @Test
    fun isOverlayPackage_detectsOverlaysCorrectly() {
        assertTrue(ModuleScriptRunnerHelper.isOverlayPackage("com.google.android.overlay.gmsconfig.asi"))
        assertTrue(ModuleScriptRunnerHelper.isOverlayPackage("com.android.systemui.auto_generated_rro_product__"))
        assertFalse(ModuleScriptRunnerHelper.isOverlayPackage("com.google.android.gms"))
    }

    @Test
    fun diagnoseOutput_identifiesAllGmsoFailurePatterns() {
        val sampleLog = """
            java.lang.IllegalArgumentException: Unknown process:
            cmd: Can't find service: ufw
            cmd: Can't find service: tare
            Error: SDK sandbox state cannot be changed (permanently disabled).
            [!] Process timed out after 60s (exit code 124)
        """.trimIndent()

        val hints = ModuleScriptRunnerHelper.diagnoseOutput(sampleLog, exitCode = 124)
        val codes = hints.map { it.code }.toSet()

        assertTrue("EMPTY_PID_TRIM_MEMORY" in codes)
        assertTrue("MISSING_SYSTEM_SERVICE" in codes)
        assertTrue("SDK_SANDBOX_LOCKED" in codes)
        assertTrue("SCRIPT_TIMEOUT" in codes)
    }

    @Test
    fun diagnoseOutput_returnsEmptyForCleanRun() {
        val hints = ModuleScriptRunnerHelper.diagnoseOutput("[✓] Completed.", exitCode = 0)
        assertTrue(hints.isEmpty())
    }
}
