package moe.shizuku.manager.ai.diagnostics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.ai.provider.AIErrorCode
import moe.shizuku.manager.ai.provider.AIException
import moe.shizuku.manager.ai.provider.AIMessage
import moe.shizuku.manager.ai.provider.AIProviderManager
import moe.shizuku.manager.ai.provider.AIRequest
import moe.shizuku.manager.ai.provider.AIRole
import java.net.URI
import java.util.UUID

/**
 * Bounded local diagnostic history store with retention purging and deduplication.
 */
object DiagnosticHistoryRepository {
    private const val PREF_KEY = "omni_ai_diagnostic_history_v1"
    private const val MAX_REPORTS = 120
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _reports = MutableStateFlow<List<DiagnosticReport>>(emptyList())
    val reports: StateFlow<List<DiagnosticReport>> = _reports.asStateFlow()

    @Volatile
    private var loaded = false

    private fun prefs() = ShizukuSettings.getPreferences()

    @Synchronized
    fun ensureLoaded() {
        if (loaded) {
            val current = _reports.value
            val pruned = purgeExpired(current)
            if (pruned.size != current.size) {
                _reports.value = pruned
                persist(pruned)
            }
            return
        }
        val raw = prefs().getString(PREF_KEY, null)
        val parsed = raw?.let {
            runCatching { json.decodeFromString<List<DiagnosticReport>>(it) }.getOrNull()
        } ?: emptyList()
        val pruned = purgeExpired(parsed)
        _reports.value = pruned
        if (pruned.size != parsed.size) {
            persist(pruned)
        }
        loaded = true
    }

    @Synchronized
    fun record(report: DiagnosticReport): DiagnosticReport {
        ensureLoaded()
        val dedupKey = "${report.error.module.name}|${report.error.operation}|${report.error.category.name}|${report.error.errorCode}|${report.error.targetPackage}"
        val current = _reports.value.toMutableList()
        val existingIdx = current.indexOfFirst {
            "${it.error.module.name}|${it.error.operation}|${it.error.category.name}|${it.error.errorCode}|${it.error.targetPackage}" == dedupKey &&
                (report.error.timestampMs - it.error.timestampMs) < 5 * 60 * 1000L
        }
        val stored = if (existingIdx >= 0) {
            val prev = current.removeAt(existingIdx)
            val inputsMatch = prev.error.sanitizedMessage == report.error.sanitizedMessage &&
                prev.error.sanitizedLogs == report.error.sanitizedLogs &&
                prev.error.httpStatus == report.error.httpStatus
            val mergedAi = report.aiDiagnosis ?: prev.aiDiagnosis.takeIf { inputsMatch }
            prev.copy(
                error = report.error.copy(id = prev.error.id),
                localDiagnosis = report.localDiagnosis,
                aiDiagnosis = mergedAi,
                status = if (mergedAi != null) DiagnosticResolutionStatus.ANALYZED else DiagnosticResolutionStatus.OPEN,
                occurrenceCount = prev.occurrenceCount + 1,
            )
        } else {
            report
        }
        current.add(0, stored)
        val trimmed = purgeExpired(current).take(MAX_REPORTS)
        _reports.value = trimmed
        persist(trimmed)
        return stored
    }

    @Synchronized
    fun updateAiDiagnosis(errorId: String, explanation: DiagnosticExplanation) {
        ensureLoaded()
        val updated = _reports.value.map { r ->
            if (r.error.id == errorId) {
                r.copy(aiDiagnosis = explanation, status = DiagnosticResolutionStatus.ANALYZED)
            } else {
                r
            }
        }
        _reports.value = updated
        persist(updated)
    }

    @Synchronized
    fun delete(errorId: String) {
        ensureLoaded()
        val updated = _reports.value.filterNot { it.error.id == errorId }
        _reports.value = updated
        persist(updated)
    }

    @Synchronized
    fun clear() {
        _reports.value = emptyList()
        prefs().edit().remove(PREF_KEY).apply()
    }

    private fun purgeExpired(list: List<DiagnosticReport>): List<DiagnosticReport> {
        val retentionDays = runCatching { AIProviderManager.getPreferences().diagnosticRetentionDays }
            .getOrDefault(14)
        val cutoff = System.currentTimeMillis() - retentionDays.toLong() * 24L * 60L * 60L * 1000L
        return list.filter { it.error.timestampMs >= cutoff }
    }

    private fun persist(list: List<DiagnosticReport>) {
        runCatching {
            prefs().edit().putString(PREF_KEY, json.encodeToString(list)).apply()
        }
    }
}

object DiagnosticNotificationManager {
    private val _latestReport = MutableStateFlow<DiagnosticReport?>(null)
    val latestReport: StateFlow<DiagnosticReport?> = _latestReport.asStateFlow()

    fun notify(report: DiagnosticReport) {
        _latestReport.value = report
    }

    fun dismiss() {
        _latestReport.value = null
    }
}

object OmniErrorCollector {
    fun capture(
        module: DiagnosticModule,
        operation: String,
        message: String,
        errorCode: String = "",
        logs: String = "",
        throwable: Throwable? = null,
        httpStatus: Int? = null,
        targetPackage: String = "",
        deviceContext: DeviceDiagnosticContext = DeviceContextProvider.capture(),
    ): DiagnosticReport {
        val safeMsg = DiagnosticPrivacyFilter.sanitizeMessage(message.ifBlank { throwable?.message.orEmpty() })
        val safeLogs = DiagnosticPrivacyFilter.sanitizeLogs(logs)
        val (category, severity) = ErrorClassifier.classify(module, errorCode, safeMsg, throwable, httpStatus)
        val error = StructuredError(
            id = UUID.randomUUID().toString(),
            module = module,
            operation = operation.trim().ifBlank { "operation" },
            errorCode = errorCode.trim(),
            title = "${module.displayName}: ${category.label}",
            rawMessage = safeMsg,
            sanitizedMessage = safeMsg,
            sanitizedLogs = safeLogs,
            exceptionClass = throwable?.javaClass?.simpleName.orEmpty(),
            httpStatus = httpStatus,
            targetPackage = targetPackage.trim(),
            category = category,
            severity = severity,
            deviceContext = deviceContext,
        )
        val local = LocalDiagnosticEngine.diagnose(error)
        val report = DiagnosticReport(error = error, localDiagnosis = local)
        val saved = runCatching { DiagnosticHistoryRepository.record(report) }.getOrDefault(report)
        DiagnosticNotificationManager.notify(saved)
        return saved
    }
}

object OmniDiagnosticManager {
    private const val SYSTEM_PROMPT =
        "You are Omni AI Diagnostics inside OmniShizuku (Android utility for Shizuku/ADB/Labs). " +
            "Explain the sanitized error clearly in plain language for beginners and power users. " +
            "Never suggest automatic destructive commands, never bypass Android/Shizuku security, and " +
            "do not invent device capabilities. Reply concisely with three sections:\n" +
            "WHAT_HAPPENED: <1-2 sentences>\n" +
            "WHY_IT_HAPPENED: <1-2 sentences>\n" +
            "HOW_TO_FIX: <numbered concise safe steps>"

    suspend fun analyzeWithAi(report: DiagnosticReport): Result<DiagnosticExplanation> {
        val prefs = AIProviderManager.getPreferences()
        if (!prefs.aiEnabled) {
            return Result.failure(AIException(AIErrorCode.PROVIDER_DISABLED, "Omni AI is disabled."))
        }
        val activeConfig = AIProviderManager.getDefaultConfig()
            ?: return Result.failure(AIException(AIErrorCode.MISSING_CONFIGURATION, "No AI provider configured."))
        val effectiveUrl = if (activeConfig.useProxyBackend && activeConfig.proxyBaseUrl.isNotBlank()) {
            activeConfig.proxyBaseUrl
        } else {
            activeConfig.baseUrl
        }
        if (!isLoopbackDestination(effectiveUrl) && !prefs.cloudAiPrivacyConsent) {
            return Result.failure(
                AIException(
                    AIErrorCode.PERMISSION_DENIED,
                    "Enable Cloud AI privacy consent in Settings → Omni AI before sending sanitized diagnostics.",
                ),
            )
        }
        val payload = DiagnosticPrivacyFilter.buildSafeAiPayload(report.error)
        val res = AIProviderManager.generate(
            AIRequest(
                messages = listOf(AIMessage(AIRole.USER, payload)),
                systemInstruction = SYSTEM_PROMPT,
                temperature = 0.2f,
                maxTokens = 600,
            ),
            providerId = activeConfig.id,
        )
        return res.map { ai ->
            val parsed = parseStructuredReply(ai.text, activeConfig.displayName)
            runCatching { DiagnosticHistoryRepository.updateAiDiagnosis(report.error.id, parsed) }
            parsed
        }
    }

    private fun isLoopbackDestination(url: String): Boolean = runCatching {
        val host = URI(url.trim()).host?.lowercase().orEmpty()
        host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "10.0.2.2"
    }.getOrDefault(false)

    private fun parseStructuredReply(text: String, source: String): DiagnosticExplanation {
        val what = text.substringAfter("WHAT_HAPPENED:", "").substringBefore("WHY_IT_HAPPENED:").trim()
            .ifBlank { text.lineSequence().firstOrNull()?.trim().orEmpty() }
        val destructiveTerms = listOf("uninstall", "delete", "remove", "reset", "wipe", "clear data", "factory", "format", "rm -", "pm clear")
        fun classifyRecommendationSafety(line: String): FixSafetyLevel {
            val lower = line.lowercase()
            return if (destructiveTerms.any { lower.contains(it) }) {
                FixSafetyLevel.POTENTIALLY_DESTRUCTIVE
            } else {
                FixSafetyLevel.INFORMATIONAL
            }
        }
        val why = text.substringAfter("WHY_IT_HAPPENED:", "").substringBefore("HOW_TO_FIX:").trim()
            .ifBlank { "See technical details for context." }
        val fixBlock = text.substringAfter("HOW_TO_FIX:", "").trim()
        val fixes = fixBlock.lines()
            .map { it.trim().removePrefix("-").removePrefix("*").replace(Regex("^\\d+[.)]\\s*"), "").trim() }
            .filter { it.isNotBlank() }
            .take(5)
            .mapIndexed { idx, line ->
                FixRecommendation(
                    title = "Step ${idx + 1}",
                    description = line,
                    safetyLevel = classifyRecommendationSafety(line),
                )
            }
            .ifEmpty {
                listOf(FixRecommendation("Review output", fixBlock.ifBlank { text }, FixSafetyLevel.INFORMATIONAL))
            }
        return DiagnosticExplanation(
            source = source,
            simpleExplanation = what,
            whyItHappened = why,
            recommendations = fixes,
            confidence = DiagnosticConfidence.MEDIUM,
            isAiGenerated = true,
        )
    }
}

object OmniDiagnosticEngine {
    fun reportError(
        module: DiagnosticModule,
        operation: String,
        message: String,
        errorCode: String = "",
        logs: String = "",
        throwable: Throwable? = null,
        httpStatus: Int? = null,
        targetPackage: String = "",
    ): DiagnosticReport = OmniErrorCollector.capture(
        module = module,
        operation = operation,
        message = message,
        errorCode = errorCode,
        logs = logs,
        throwable = throwable,
        httpStatus = httpStatus,
        targetPackage = targetPackage,
    )

    suspend fun enrichWithAi(report: DiagnosticReport): Result<DiagnosticExplanation> =
        OmniDiagnosticManager.analyzeWithAi(report)
}
