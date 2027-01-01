package moe.shizuku.manager.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipFile

class DiagnosticBundleExporterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun writeZipBundle_containsAllExpectedEntriesAndRedactsSecrets() {
        val entries = DiagnosticBundleExporter.buildBundleEntries(
            deviceSummary = "Device: Pixel, email=user@example.com",
            shizukuSummary = "Authorization: Bearer super_secret_token_123",
            activeFeaturesSummary = "ghp_1234567890abcdefghijklmnop",
            logcatText = "psk=\"my_wifi_pass\" [ro.serialno]: [ABC123456789]"
        )
        val zipFile = File(tempFolder.root, "diag.zip")
        DiagnosticBundleExporter.writeZipBundle(zipFile, entries)

        ZipFile(zipFile).use { zip ->
            val names = zip.entries().toList().map { it.name }.toSet()
            assertEquals(
                setOf("device_summary.txt", "shizuku_state.txt", "active_features.txt", "recent_logcat.txt"),
                names
            )
            val deviceText = zip.getInputStream(zip.getEntry("device_summary.txt")).bufferedReader().readText()
            assertFalse(deviceText.contains("user@example.com"))
            assertTrue(deviceText.contains("[REDACTED_EMAIL]"))

            val shizukuText = zip.getInputStream(zip.getEntry("shizuku_state.txt")).bufferedReader().readText()
            assertFalse(shizukuText.contains("super_secret_token_123"))

            val featuresText = zip.getInputStream(zip.getEntry("active_features.txt")).bufferedReader().readText()
            assertFalse(featuresText.contains("ghp_1234567890"))

            val logcatText = zip.getInputStream(zip.getEntry("recent_logcat.txt")).bufferedReader().readText()
            assertFalse(logcatText.contains("my_wifi_pass"))
            assertFalse(logcatText.contains("ABC123456789"))
        }
    }
}
