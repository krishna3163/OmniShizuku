package moe.shizuku.manager.module.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PluginDownloadSecurityTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun resolveRedirectBlocksHttpsDowngradeLoopsMissingLocationAndExcessHops() {
        val initial = "https://raw.githubusercontent.com/krishna3163/OmniShizuku-AxPlugin/main/a.zip"
        val visited = setOf(initial)

        val downgrade = PluginDownloadSecurity.resolveRedirect(
            currentUrl = initial,
            locationHeader = "http://example.com/a.zip",
            hopIndex = 0,
            visitedUrls = visited
        )
        assertTrue(downgrade is RedirectResolution.Reject)
        assertTrue((downgrade as RedirectResolution.Reject).reason.contains("non-HTTPS"))

        val loop = PluginDownloadSecurity.resolveRedirect(
            currentUrl = "https://example.com/b.zip",
            locationHeader = initial,
            hopIndex = 1,
            visitedUrls = visited
        )
        assertTrue(loop is RedirectResolution.Reject)
        assertTrue((loop as RedirectResolution.Reject).reason.contains("loop"))

        val tooMany = PluginDownloadSecurity.resolveRedirect(
            currentUrl = initial,
            locationHeader = "https://example.com/next.zip",
            hopIndex = PluginDownloadSecurity.MAX_REDIRECTS,
            visitedUrls = visited
        )
        assertTrue(tooMany is RedirectResolution.Reject)
        assertTrue((tooMany as RedirectResolution.Reject).reason.contains("Too many"))

        val missing = PluginDownloadSecurity.resolveRedirect(
            currentUrl = initial,
            locationHeader = "   ",
            hopIndex = 0,
            visitedUrls = visited
        )
        assertTrue(missing is RedirectResolution.Reject)
        assertTrue((missing as RedirectResolution.Reject).reason.contains("missing Location"))

        val valid = PluginDownloadSecurity.resolveRedirect(
            currentUrl = initial,
            locationHeader = "b.zip",
            hopIndex = 0,
            visitedUrls = visited
        )
        assertTrue(valid is RedirectResolution.Follow)
        assertEquals(
            "https://raw.githubusercontent.com/krishna3163/OmniShizuku-AxPlugin/main/b.zip",
            (valid as RedirectResolution.Follow).nextUrl
        )
    }

    @Test
    fun isStrictlyWithinDirectoryRejectsTraversalAndRoot() {
        val root = temp.newFolder("packages")
        val inside = File(root, "plugin.zip")
        val outside = File(root, "../escape.zip")

        assertTrue(PluginDownloadSecurity.isStrictlyWithinDirectory(root, inside))
        assertFalse(PluginDownloadSecurity.isStrictlyWithinDirectory(root, root))
        assertFalse(PluginDownloadSecurity.isStrictlyWithinDirectory(root, outside))
    }

    @Test
    fun isStrictlyWithinDirectoryRejectsSymlinkEscape() {
        val root = temp.newFolder("packages_symlink")
        val externalTarget = temp.newFile("outside.zip")
        val symlink = File(root, "escape_link.zip")
        try {
            Files.createSymbolicLink(symlink.toPath(), externalTarget.toPath())
        } catch (e: UnsupportedOperationException) {
            Assume.assumeNoException("Host filesystem does not support symlinks", e)
        }
        assertFalse(PluginDownloadSecurity.isStrictlyWithinDirectory(root, symlink))
    }

    @Test
    fun readModulePropFromZipRejectsOversizedEntry() {
        val oversizedZip = File(temp.root, "oversized_prop.zip")
        val payload = "id=big_mod\nname=Big\ndescription=" + "x".repeat(70_000)
        ZipOutputStream(oversizedZip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("module.prop"))
            zos.write(payload.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        assertNull(AxPluginNativeInstaller.readModulePropFromZip(oversizedZip))
    }
}
