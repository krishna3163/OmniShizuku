package moe.shizuku.manager.ai.diagnostics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

object ErrorClassifier {
    fun classify(
        module: DiagnosticModule,
        errorCode: String,
        message: String,
        throwable: Throwable? = null,
        httpStatus: Int? = null,
    ): Pair<DiagnosticCategory, DiagnosticSeverity> {
        val hay = "$errorCode $message ${throwable?.javaClass?.simpleName.orEmpty()}".uppercase()

        if (throwable is TimeoutCancellationException || throwable is SocketTimeoutException || "TIMEOUT" in hay || "TIMED OUT" in hay) {
            return DiagnosticCategory.PROCESS_TIMEOUT to DiagnosticSeverity.MEDIUM
        }
        if (throwable is CancellationException || "OPERATION_CANCELLED" in hay || "CANCELLED" in hay) {
            return DiagnosticCategory.OPERATION_CANCELLED to DiagnosticSeverity.INFO
        }
        if (throwable is UnknownHostException || "UNKNOWNHOST" in hay || "NO INTERNET" in hay || "NETWORK UNREACHABLE" in hay) {
            return DiagnosticCategory.NETWORK_UNAVAILABLE to DiagnosticSeverity.MEDIUM
        }
        if (httpStatus != null && httpStatus >= 400) {
            val sev = if (httpStatus >= 500 || httpStatus == 401 || httpStatus == 403) DiagnosticSeverity.HIGH else DiagnosticSeverity.MEDIUM
            return DiagnosticCategory.HTTP_ERROR to sev
        }

        return when {
            "INSTALL_FAILED_UPDATE_INCOMPATIBLE" in hay || "SIGNATURE_MISMATCH" in hay || "SIGNING CERTIFICATE" in hay ->
                DiagnosticCategory.SIGNATURE_MISMATCH to DiagnosticSeverity.HIGH
            "INSTALL_FAILED_INSUFFICIENT_STORAGE" in hay || "INSUFFICIENT_STORAGE" in hay || "NO SPACE LEFT" in hay ->
                DiagnosticCategory.INSUFFICIENT_STORAGE to DiagnosticSeverity.HIGH
            "INSTALL_FAILED_VERSION_DOWNGRADE" in hay || "VERSION_DOWNGRADE" in hay ->
                DiagnosticCategory.VERSION_CONFLICT to DiagnosticSeverity.MEDIUM
            "INSTALL_FAILED_OLDER_SDK" in hay || "DEPRECATED_SDK" in hay || "MINSDK" in hay || "INCOMPATIBLE_ANDROID_VERSION" in hay ->
                DiagnosticCategory.INCOMPATIBLE_ANDROID_VERSION to DiagnosticSeverity.HIGH
            "INSTALL_FAILED_INVALID_APK" in hay || "INSTALL_PARSE_FAILED" in hay || "NO_MATCHING_ABIS" in hay || "MISSING_SPLIT" in hay ->
                DiagnosticCategory.INVALID_PACKAGE to DiagnosticSeverity.HIGH
            "CHECKSUM" in hay || "SHA-256" in hay || "SHA256" in hay || "DIGEST MISMATCH" in hay ->
                DiagnosticCategory.CHECKSUM_MISMATCH to DiagnosticSeverity.HIGH
            "CONTRACT" in hay && "PLUGIN" in hay ->
                DiagnosticCategory.CONTRACT_MISMATCH to DiagnosticSeverity.HIGH
            "COMPANION" in hay && ("MISSING" in hay || "NOT INSTALLED" in hay) ->
                DiagnosticCategory.MISSING_COMPANION_APP to DiagnosticSeverity.MEDIUM
            "SHIZUKU" in hay && ("NOT RUNNING" in hay || "UNAVAILABLE" in hay || "DEAD" in hay) ->
                DiagnosticCategory.SHIZUKU_UNAVAILABLE to DiagnosticSeverity.HIGH
            "BINDER" in hay ->
                DiagnosticCategory.BINDER_FAILURE to DiagnosticSeverity.HIGH
            "MOCK" in hay && "LOCATION" in hay ->
                DiagnosticCategory.MOCK_LOCATION_ERROR to DiagnosticSeverity.MEDIUM
            "IMS" in hay || "VOLTE" in hay ->
                DiagnosticCategory.IMS_VOLTE_ERROR to DiagnosticSeverity.MEDIUM
            "AUDIOEFFECT" in hay || "DSP" in hay || module == DiagnosticModule.SOUND_MASTER ->
                DiagnosticCategory.AUDIO_DSP_ERROR to DiagnosticSeverity.MEDIUM
            "OEM" in hay || "AUTOSWITCH" in hay || "MIUI" in hay || "COLOROS" in hay || "ONEUI" in hay ->
                DiagnosticCategory.OEM_RESTRICTION to DiagnosticSeverity.MEDIUM
            "PERMISSION" in hay || "SECURITYEXCEPTION" in hay || "DENIED" in hay ->
                DiagnosticCategory.PERMISSION_DENIED to DiagnosticSeverity.HIGH
            "DOWNLOAD" in hay || module == DiagnosticModule.DOWNLOAD_MANAGER ->
                DiagnosticCategory.DOWNLOAD_FAILURE to DiagnosticSeverity.MEDIUM
            "JSON" in hay || "SERIALIZATION" in hay ->
                DiagnosticCategory.JSON_PARSE_ERROR to DiagnosticSeverity.MEDIUM
            "SQLITE" in hay || "ROOM" in hay || "DATABASE" in hay ->
                DiagnosticCategory.DATABASE_ERROR to DiagnosticSeverity.HIGH
            throwable is IOException || "FILE" in hay && "ERROR" in hay ->
                DiagnosticCategory.FILE_IO_ERROR to DiagnosticSeverity.MEDIUM
            "SHELL" in hay || "EXIT CODE" in hay || "ADB" in hay ->
                DiagnosticCategory.SHELL_EXECUTION_FAILURE to DiagnosticSeverity.MEDIUM
            module == DiagnosticModule.AX_PLUGIN ->
                DiagnosticCategory.PLUGIN_INCOMPATIBLE to DiagnosticSeverity.MEDIUM
            else -> DiagnosticCategory.UNKNOWN to DiagnosticSeverity.MEDIUM
        }
    }
}
