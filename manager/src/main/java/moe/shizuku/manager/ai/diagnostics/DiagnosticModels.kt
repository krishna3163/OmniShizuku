package moe.shizuku.manager.ai.diagnostics

import kotlinx.serialization.Serializable

@Serializable
enum class DiagnosticModule(val displayName: String) {
    SHIZUKU_ADB("Shizuku & ADB"),
    APP_INSTALLER("App Installer"),
    MODULE_STORE("Module Store"),
    AX_PLUGIN("AxPlugin System"),
    DOWNLOAD_MANAGER("Downloads"),
    BATTERY_CENTER("Battery Center"),
    SOUND_MASTER("SoundMaster & Audio Labs"),
    GHOST_NETWORK("Ghost Network Controller"),
    LOCATION_SIMULATION("GPS & Location Simulation"),
    LABS_GENERIC("OmniShizuku Labs"),
    NETWORK_HTTP("Network & API"),
    STORAGE_DATABASE("Storage & Database"),
    BACKGROUND_WORKER("Background Worker"),
    SYSTEM_COMPATIBILITY("Device Compatibility"),
    UNKNOWN("Application"),
}

@Serializable
enum class DiagnosticSeverity(val label: String) {
    INFO("Info"),
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    CRITICAL("Critical"),
}

@Serializable
enum class DiagnosticCategory(val label: String) {
    SIGNATURE_MISMATCH("Signature Mismatch"),
    INSUFFICIENT_STORAGE("Insufficient Storage"),
    VERSION_CONFLICT("Version Conflict"),
    INCOMPATIBLE_ANDROID_VERSION("Incompatible Android Version"),
    INVALID_PACKAGE("Invalid Package"),
    PERMISSION_DENIED("Permission Denied"),
    SHIZUKU_UNAVAILABLE("Shizuku Unavailable"),
    BINDER_FAILURE("Binder Connection Failure"),
    SHELL_EXECUTION_FAILURE("Shell Execution Failure"),
    PROCESS_TIMEOUT("Process Timeout"),
    OPERATION_CANCELLED("Operation Cancelled"),
    DOWNLOAD_FAILURE("Download Failure"),
    HTTP_ERROR("HTTP Error"),
    CHECKSUM_MISMATCH("Checksum Mismatch"),
    PLUGIN_INCOMPATIBLE("Plugin Incompatible"),
    MISSING_COMPANION_APP("Missing Companion App"),
    CONTRACT_MISMATCH("Plugin Contract Mismatch"),
    OEM_RESTRICTION("OEM Restriction"),
    AUDIO_DSP_ERROR("Audio / DSP Error"),
    IMS_VOLTE_ERROR("IMS / VoLTE Access Error"),
    MOCK_LOCATION_ERROR("Mock Location Error"),
    NETWORK_UNAVAILABLE("Network Unavailable"),
    JSON_PARSE_ERROR("JSON Parse Error"),
    DATABASE_ERROR("Database Error"),
    FILE_IO_ERROR("File Operation Error"),
    UNKNOWN("Unknown Error"),
}

@Serializable
enum class FixSafetyLevel(val label: String) {
    INFORMATIONAL("Informational"),
    SAFE_MANUAL_ACTION("Safe Manual Action"),
    PERMISSION_ACTION("Permission-Related Action"),
    RETRY_OPERATION("Retry Operation"),
    ADVANCED_TECHNICAL("Advanced Technical Action"),
    POTENTIALLY_DESTRUCTIVE("Potentially Destructive Action"),
}

@Serializable
enum class DiagnosticConfidence(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
}

@Serializable
enum class DiagnosticResolutionStatus(val label: String) {
    OPEN("Open"),
    ANALYZED("Analyzed"),
    RESOLVED("Resolved"),
    IGNORED("Ignored"),
}

@Serializable
data class FixRecommendation(
    val title: String,
    val description: String,
    val safetyLevel: FixSafetyLevel,
    val potentialImpact: String = "",
    val requiresConfirmation: Boolean = safetyLevel != FixSafetyLevel.INFORMATIONAL,
    val actionHint: String = "",
)

@Serializable
data class DeviceDiagnosticContext(
    val manufacturer: String = "",
    val model: String = "",
    val androidVersion: String = "",
    val apiLevel: Int = 0,
    val appVersion: String = "",
    val moduleVersion: String = "",
    val pluginVersion: String = "",
    val oemHint: String = "",
    val permissionState: Map<String, String> = emptyMap(),
)

@Serializable
data class StructuredError(
    val id: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val module: DiagnosticModule,
    val operation: String,
    val errorCode: String = "",
    val title: String,
    val rawMessage: String,
    val sanitizedMessage: String,
    val sanitizedLogs: String = "",
    val exceptionClass: String = "",
    val httpStatus: Int? = null,
    val targetPackage: String = "",
    val category: DiagnosticCategory = DiagnosticCategory.UNKNOWN,
    val severity: DiagnosticSeverity = DiagnosticSeverity.MEDIUM,
    val deviceContext: DeviceDiagnosticContext = DeviceDiagnosticContext(),
)

@Serializable
data class DiagnosticExplanation(
    val source: String, // "local" or provider display name
    val simpleExplanation: String,
    val whyItHappened: String,
    val recommendations: List<FixRecommendation>,
    val confidence: DiagnosticConfidence,
    val generatedAtMs: Long = System.currentTimeMillis(),
    val isAiGenerated: Boolean = false,
)

@Serializable
data class DiagnosticReport(
    val error: StructuredError,
    val localDiagnosis: DiagnosticExplanation,
    val aiDiagnosis: DiagnosticExplanation? = null,
    val status: DiagnosticResolutionStatus = DiagnosticResolutionStatus.OPEN,
    val occurrenceCount: Int = 1,
)
