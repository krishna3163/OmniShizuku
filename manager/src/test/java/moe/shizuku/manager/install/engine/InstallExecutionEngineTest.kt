package moe.shizuku.manager.install.engine

import moe.shizuku.manager.install.AppInstall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallExecutionEngineTest {

    @Test
    fun `classifies pm installation errors accurately`() {
        assertEquals(
            InstallFailureReason.SIGNATURE_MISMATCH,
            InstallExecutionEngine.classifyPmFailure("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures do not match]")
        )
        assertEquals(
            InstallFailureReason.VERSION_DOWNGRADE_REJECTED,
            InstallExecutionEngine.classifyPmFailure("Failure [INSTALL_FAILED_VERSION_DOWNGRADE]")
        )
        assertEquals(
            InstallFailureReason.INSUFFICIENT_STORAGE,
            InstallExecutionEngine.classifyPmFailure("Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE]")
        )
        assertEquals(
            InstallFailureReason.PERMISSION_DENIED,
            InstallExecutionEngine.classifyPmFailure("java.lang.SecurityException: Permission denied")
        )
        assertEquals(
            InstallFailureReason.USER_CANCELLED,
            InstallExecutionEngine.classifyPmFailure("INSTALL_FAILED_ABORTED: User cancelled")
        )
        assertEquals(
            InstallFailureReason.UNSUPPORTED_PACKAGE,
            InstallExecutionEngine.classifyPmFailure("Failure [INSTALL_FAILED_NO_MATCHING_ABIS]")
        )
        assertEquals(
            InstallFailureReason.BACKEND_UNAVAILABLE,
            InstallExecutionEngine.classifyPmFailure("Shizuku binder not running")
        )
    }

    @Test
    fun `no privilege and standard never claim privileged status`() {
        assertFalse(InstallBackendMode.NO_PRIVILEGE.requiresPrivilege)
        assertFalse(InstallBackendMode.STANDARD.requiresPrivilege)
        assertTrue(InstallBackendMode.SHIZUKU.requiresPrivilege)
        assertTrue(InstallBackendMode.ROOT.requiresPrivilege)
        assertTrue(InstallBackendMode.DHIZUKU.requiresPrivilege)
        assertTrue(InstallBackendMode.LSPOSED.requiresPrivilege)
        assertTrue(InstallBackendMode.CUSTOM.requiresPrivilege)
    }

    @Test
    fun `buildPmCommand includes flags safely`() {
        val cmd = InstallExecutionEngine.buildPmCommand(
            stagedPath = "/data/local/tmp/my app.apk",
            options = AppInstall.Options(
                replace = true,
                downgrade = true,
                grantAll = true,
                allowTest = true,
                skipVerification = true,
                user = "0",
                installerPackage = "com.android.vending"
            )
        )
        assertTrue(cmd.contains("pm install"))
        assertTrue(cmd.contains("-r"))
        assertTrue(cmd.contains("-d"))
        assertTrue(cmd.contains("-g"))
        assertTrue(cmd.contains("-t"))
        assertTrue(cmd.contains("-S"))
        assertTrue(cmd.contains("--user 0"))
        assertTrue(cmd.contains("-i com.android.vending"))
        assertTrue(cmd.endsWith("'/data/local/tmp/my app.apk'"))
    }
}
