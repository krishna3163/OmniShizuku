package moe.shizuku.manager.settings

import android.content.DialogInterface
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.FileProvider
import androidx.fragment.app.DialogFragment
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import moe.shizuku.manager.R
import moe.shizuku.manager.utils.BUG_REPORT_EMAIL
import moe.shizuku.manager.utils.buildDiagnosticSummary
import moe.shizuku.manager.utils.buildMailtoUri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser
import java.io.File

/**
 * Runtime smoke tests covering previously regressed OS/R8 integrations across all API levels:
 * FileProvider log sharing URI minting, Gmail bug report dialog inflation, and XmlPullParser
 * vector drawable inflation.
 */
@RunWith(AndroidJUnit4::class)
class BugReportAndRuntimeSmokeTest {

    @Test
    fun fileProviderMintsReadableLogUriWithoutMissingMetaData() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val logFile = File(context.cacheDir, "shizuku-log.txt")
        logFile.writeText("OmniShizuku FileProvider runtime smoke test\n")

        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                logFile
            )
            assertEquals("content", uri.scheme)
            val content = context.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader().readText()
            }
            assertNotNull("Expected readable FileProvider stream", content)
            assertTrue(content!!.contains("FileProvider runtime smoke test"))
        } finally {
            logFile.delete()
        }
    }

    @Test
    fun bugReportDialogActivityLaunchesAndDisplaysGmailAction() {
        ActivityScenario.launch(BugReportDialogActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.supportFragmentManager.executePendingTransactions()
                val dialogFragment = activity.supportFragmentManager
                    .findFragmentByTag("BugReportDialog") as? DialogFragment
                assertNotNull("BugReportDialog fragment should be attached", dialogFragment)
                val alert = dialogFragment!!.dialog as? AlertDialog
                assertNotNull("BugReportDialog should host an AlertDialog", alert)
                assertTrue("BugReportDialog should be showing", alert!!.isShowing)
                assertEquals(
                    "Gmail",
                    alert.getButton(DialogInterface.BUTTON_NEGATIVE).text.toString()
                )
                assertEquals(
                    "GitHub",
                    alert.getButton(DialogInterface.BUTTON_POSITIVE).text.toString()
                )
            }
        }
    }

    @Test
    fun vectorDrawableXmlParsingDoesNotThrowXmlPullParserNpe() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val drawables = listOf(
            R.drawable.baseline_add_24,
            R.drawable.baseline_audiotrack_24
        )
        drawables.forEach { resId ->
            context.resources.getXml(resId).use { parser ->
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    event = parser.next()
                }
            }
            assertNotNull(AppCompatResources.getDrawable(context, resId))
        }
    }

    @Test
    fun diagnosticSummaryAndMailtoUriContainRecipientAndContext() {
        val summary = buildDiagnosticSummary(
            appName = "OmniShizuku",
            packageName = "com.krishna.omnishizuku",
            versionName = "test",
            versionCode = 1,
            manufacturer = "Google",
            model = "Emulator",
            androidRelease = "15",
            sdkInt = 35,
            shizukuRunning = false,
            localCrashCaptureEnabled = true,
            extraDetails = "Instrumentation check"
        )
        assertTrue(summary.contains("Instrumentation check"))
        assertTrue(summary.contains("Local crash capture enabled: true"))

        val mailto = buildMailtoUri(BUG_REPORT_EMAIL, "Subject Line", summary)
        assertEquals("mailto", mailto.scheme)
        assertTrue(mailto.toString().startsWith("mailto:$BUG_REPORT_EMAIL?"))
    }
}
