package moe.shizuku.manager.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import moe.shizuku.manager.ai.diagnostics.DeviceContextProvider
import moe.shizuku.manager.ai.diagnostics.DiagnosticCategory
import moe.shizuku.manager.ai.diagnostics.DiagnosticConfidence
import moe.shizuku.manager.ai.diagnostics.DiagnosticModule
import moe.shizuku.manager.ai.diagnostics.DiagnosticPrivacyFilter
import moe.shizuku.manager.ai.diagnostics.DiagnosticSeverity
import moe.shizuku.manager.ai.diagnostics.ErrorClassifier
import moe.shizuku.manager.ai.diagnostics.LocalDiagnosticEngine
import moe.shizuku.manager.ai.diagnostics.StructuredError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class OmniDiagnosticEngineTest {

    @Test
    fun privacyFilter_redactsApiKeysTokensAndSecrets() {
        val raw = "Authorization: Bearer sk-1234567890abcdef123456 google=AIzaSyA12345678901234567890 email=user@example.com"
        val clean = DiagnosticPrivacyFilter.redact(raw)
        assertFalse(clean.contains("sk-1234567890abcdef123456"))
        assertFalse(clean.contains("AIzaSyA12345678901234567890"))
        assertFalse(clean.contains("user@example.com"))
    }

    @Test
    fun classifier_handlesApkInstallationFailures() {
        val (sigCat, sigSev) = ErrorClassifier.classify(
            DiagnosticModule.APP_INSTALLER,
            "INSTALL_FAILED_UPDATE_INCOMPATIBLE",
            "signatures do not match",
        )
        assertEquals(DiagnosticCategory.SIGNATURE_MISMATCH, sigCat)
        assertEquals(DiagnosticSeverity.HIGH, sigSev)

        val (storageCat, _) = ErrorClassifier.classify(
            DiagnosticModule.APP_INSTALLER,
            "INSTALL_FAILED_INSUFFICIENT_STORAGE",
            "no space left on device",
        )
        assertEquals(DiagnosticCategory.INSUFFICIENT_STORAGE, storageCat)

        val (sdkCat, _) = ErrorClassifier.classify(
            DiagnosticModule.APP_INSTALLER,
            "INSTALL_FAILED_OLDER_SDK",
            "minSdk mismatch",
        )
        assertEquals(DiagnosticCategory.INCOMPATIBLE_ANDROID_VERSION, sdkCat)
    }

    @Test
    fun classifier_handlesShizukuPluginDownloadTimeoutAndCancel() {
        assertEquals(
            DiagnosticCategory.SHIZUKU_UNAVAILABLE,
            ErrorClassifier.classify(DiagnosticModule.SHIZUKU_ADB, "", "Shizuku service not running").first,
        )
        assertEquals(
            DiagnosticCategory.CONTRACT_MISMATCH,
            ErrorClassifier.classify(DiagnosticModule.AX_PLUGIN, "", "Plugin contract version mismatch").first,
        )
        assertEquals(
            DiagnosticCategory.CHECKSUM_MISMATCH,
            ErrorClassifier.classify(DiagnosticModule.DOWNLOAD_MANAGER, "", "SHA-256 checksum mismatch").first,
        )
        assertEquals(
            DiagnosticCategory.PROCESS_TIMEOUT,
            ErrorClassifier.classify(DiagnosticModule.SHIZUKU_ADB, "", "timeout", SocketTimeoutException()).first,
        )
        assertEquals(
            DiagnosticCategory.OPERATION_CANCELLED,
            ErrorClassifier.classify(DiagnosticModule.LABS_GENERIC, "", "cancelled", CancellationException()).first,
        )
        assertEquals(
            DiagnosticCategory.NETWORK_UNAVAILABLE,
            ErrorClassifier.classify(DiagnosticModule.NETWORK_HTTP, "", "offline", UnknownHostException()).first,
        )
        assertEquals(
            DiagnosticCategory.UNKNOWN,
            ErrorClassifier.classify(DiagnosticModule.AX_PLUGIN, "", "unexpected plugin error").first,
        )
    }

    @Test
    fun localDiagnosticEngine_returnsOfflineExplanationForSignatureMismatch() {
        val err = StructuredError(
            id = "e1",
            module = DiagnosticModule.APP_INSTALLER,
            operation = "install_apk",
            errorCode = "INSTALL_FAILED_UPDATE_INCOMPATIBLE",
            title = "Install failed",
            rawMessage = "INSTALL_FAILED_UPDATE_INCOMPATIBLE",
            sanitizedMessage = "INSTALL_FAILED_UPDATE_INCOMPATIBLE",
            category = DiagnosticCategory.SIGNATURE_MISMATCH,
            severity = DiagnosticSeverity.HIGH,
        )
        val diag = LocalDiagnosticEngine.diagnose(err)
        assertFalse(diag.isAiGenerated)
        assertEquals(DiagnosticConfidence.HIGH, diag.confidence)
        assertTrue(diag.simpleExplanation.contains("signing certificate", ignoreCase = true))
        assertTrue(diag.recommendations.isNotEmpty())
    }

    @Test
    fun oemHints_coverMajorManufacturers() {
        assertTrue(DeviceContextProvider.oemTroubleshootingHint("Samsung").contains("One UI"))
        assertTrue(DeviceContextProvider.oemTroubleshootingHint("Xiaomi").contains("USB"))
        assertTrue(DeviceContextProvider.oemTroubleshootingHint("OnePlus").contains("OxygenOS"))
        assertTrue(DeviceContextProvider.oemTroubleshootingHint("Motorola").contains("Motorola"))
    }
}
