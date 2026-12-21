package moe.shizuku.manager.module.download

import moe.shizuku.manager.module.InstallTransactionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AxPluginNativeInstallerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class FakeShizukuChecker(
        private val available: Boolean,
        private val granted: Boolean
    ) : ShizukuAccessChecker {
        override fun isShizukuAvailable(): Boolean = available
        override fun hasPermission(): Boolean = granted
    }

    private fun createPluginZip(name: String, propContent: String?): File {
        val file = File(temp.root, name)
        ZipOutputStream(file.outputStream()).use { zos ->
            if (propContent != null) {
                zos.putNextEntry(ZipEntry("module.prop"))
                zos.write(propContent.toByteArray())
                zos.closeEntry()
            } else {
                zos.putNextEntry(ZipEntry("readme.txt"))
                zos.write("no module.prop here".toByteArray())
                zos.closeEntry()
            }
        }
        return file
    }

    @Test
    fun preflightPassesWhenPackageShizukuPermissionAndSdkAreValid() {
        val zip = createPluginZip(
            "valid_plugin.zip",
            "id=valid_plugin\nname=Valid Plugin\nversion=1.2.0\nminSdk=26\nusesShellBridge=true"
        )
        val sha = PluginDownloadVerifier.computeSha256(zip)
        val result = AxPluginNativeInstaller.preflight(
            packageFile = zip,
            expectedSha256 = sha,
            expectedSize = zip.length(),
            currentSdk = 34,
            shizukuChecker = FakeShizukuChecker(available = true, granted = true)
        )
        assertTrue(result is PluginInstallPreflightResult.ReadyToConfirm)
        val ready = result as PluginInstallPreflightResult.ReadyToConfirm
        assertEquals("valid_plugin", ready.moduleProp.id)
        assertEquals(sha, ready.sha256)
        assertTrue(ready.warnings.any { it.contains("shell bridge") })
    }

    @Test
    fun preflightHandlesShizukuUnavailablePermissionDeniedAndIncompatibleSdk() {
        val zip = createPluginZip(
            "sdk_plugin.zip",
            "id=sdk_plugin\nname=SDK Plugin\nversion=1.0.0\nminSdk=34"
        )

        val unavailable = AxPluginNativeInstaller.preflight(
            packageFile = zip,
            currentSdk = 34,
            shizukuChecker = FakeShizukuChecker(available = false, granted = false)
        )
        assertTrue(unavailable is PluginInstallPreflightResult.ShizukuUnavailable)

        val denied = AxPluginNativeInstaller.preflight(
            packageFile = zip,
            currentSdk = 34,
            shizukuChecker = FakeShizukuChecker(available = true, granted = false)
        )
        assertTrue(denied is PluginInstallPreflightResult.PermissionDenied)

        val tooOld = AxPluginNativeInstaller.preflight(
            packageFile = zip,
            currentSdk = 30,
            shizukuChecker = FakeShizukuChecker(available = true, granted = true)
        )
        assertTrue(tooOld is PluginInstallPreflightResult.IncompatibleAndroidVersion)
        assertEquals(34, (tooOld as PluginInstallPreflightResult.IncompatibleAndroidVersion).requiredSdk)
    }

    @Test
    fun preflightRejectsMissingModulePropAndCorruptArchive() {
        val missingProp = createPluginZip("missing.zip", propContent = null)
        val missingRes = AxPluginNativeInstaller.preflight(
            packageFile = missingProp,
            currentSdk = 34,
            shizukuChecker = FakeShizukuChecker(available = true, granted = true)
        )
        assertTrue(missingRes is PluginInstallPreflightResult.InvalidPackage)

        val corrupt = File(temp.root, "corrupt.zip").apply { writeText("not a zip") }
        val corruptRes = AxPluginNativeInstaller.preflight(
            packageFile = corrupt,
            currentSdk = 34,
            shizukuChecker = FakeShizukuChecker(available = true, granted = true)
        )
        assertTrue(corruptRes is PluginInstallPreflightResult.InvalidPackage)
    }

    @Test
    fun commitStagingWithRollbackPreservesWorkingInstallOnInvalidStaging() {
        val root = temp.newFolder("modules")
        val target = File(root, "demo_mod").apply { mkdirs() }
        File(target, "module.prop").writeText("id=demo_mod\nname=Demo\nversion=1.0")
        val badStaging = File(root, ".demo_mod.installing").apply { mkdirs() }

        val res = AxPluginNativeInstaller.commitStagingWithRollback(root, "demo_mod", badStaging)
        assertTrue(res is InstallTransactionResult.RolledBack)
        assertTrue((res as InstallTransactionResult.RolledBack).previousRestored)
        assertTrue(File(target, "module.prop").readText().contains("1.0"))
    }
}
