package moe.shizuku.manager.ai.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import moe.shizuku.manager.ai.diagnostics.DiagnosticPrivacyFilter
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

object AIErrorHandler {
    fun fromHttpStatus(code: Int, rawBody: String, providerName: String): AIException {
        val safeDetail = DiagnosticPrivacyFilter.redact(
            rawBody.replace('\n', ' ').replace('\r', ' ').trim().take(200),
        )
        return when (code) {
            401 -> AIException(
                AIErrorCode.INVALID_API_KEY,
                "$providerName rejected the API key (HTTP 401). Please verify your credentials.",
                httpStatus = code,
            )
            403 -> AIException(
                AIErrorCode.PERMISSION_DENIED,
                "$providerName denied access (HTTP 403). Check API key permissions or billing.",
                httpStatus = code,
            )
            404 -> AIException(
                AIErrorCode.MODEL_NOT_FOUND,
                "$providerName could not find the requested endpoint or model (HTTP 404). $safeDetail".trim(),
                httpStatus = code,
            )
            429 -> AIException(
                AIErrorCode.RATE_LIMITED,
                "$providerName rate limit reached (HTTP 429). Wait briefly and try again.",
                httpStatus = code,
                retryable = true,
            )
            in 500..599 -> AIException(
                AIErrorCode.SERVER_ERROR,
                "$providerName server error (HTTP $code). Try again later.",
                httpStatus = code,
                retryable = true,
            )
            else -> AIException(
                AIErrorCode.UNKNOWN,
                "$providerName returned HTTP $code${if (safeDetail.isNotBlank()) ": $safeDetail" else ""}",
                httpStatus = code,
            )
        }
    }

    fun normalize(t: Throwable, providerName: String): AIException = when (t) {
        is AIException -> t
        is CancellationException -> AIException(AIErrorCode.CANCELLED, "Request cancelled.", cause = t)
        is SocketTimeoutException -> AIException(
            AIErrorCode.TIMEOUT,
            "$providerName request timed out. Check network stability or increase timeout.",
            retryable = true,
            cause = t,
        )
        is UnknownHostException -> AIException(
            AIErrorCode.NETWORK_UNAVAILABLE,
            "No internet connection or cannot resolve $providerName host.",
            retryable = true,
            cause = t,
        )
        is IOException -> AIException(
            AIErrorCode.NETWORK_UNAVAILABLE,
            "Network error while contacting $providerName: ${DiagnosticPrivacyFilter.redact(t.message.orEmpty())}",
            retryable = true,
            cause = t,
        )
        is org.json.JSONException -> AIException(
            AIErrorCode.MALFORMED_RESPONSE,
            "$providerName returned an invalid JSON response.",
            cause = t,
        )
        else -> AIException(
            AIErrorCode.UNKNOWN,
            DiagnosticPrivacyFilter.redact(t.message ?: "Unexpected error calling $providerName."),
            cause = t,
        )
    }
}

object AIProviderFactory {
    fun create(config: AIProviderConfig): AIProvider = when (config.requestFormat) {
        AIRequestFormat.GEMINI_NATIVE -> GeminiNativeProviderAdapter(config)
        AIRequestFormat.ANTHROPIC_MESSAGES -> AnthropicClaudeProviderAdapter(config)
        AIRequestFormat.COHERE_V2 -> CohereProviderAdapter(config)
        AIRequestFormat.OPENAI_COMPATIBLE -> OpenAICompatibleProviderAdapter(config)
    }
}

object AIProviderRegistry {
    private val customFactories = ConcurrentHashMap<AIProviderType, (AIProviderConfig) -> AIProvider>()

    fun registerFactory(type: AIProviderType, factory: (AIProviderConfig) -> AIProvider) {
        customFactories[type] = factory
    }

    fun unregisterFactory(type: AIProviderType) {
        customFactories.remove(type)
    }

    fun resolve(config: AIProviderConfig): AIProvider {
        return customFactories[config.type]?.invoke(config) ?: AIProviderFactory.create(config)
    }

    fun allBuiltInTypes(): List<AIProviderType> = AIProviderType.entries
}

object AIConnectionTester {
    suspend fun test(config: AIProviderConfig, apiKey: String): AIConnectionResult {
        val provider = AIProviderRegistry.resolve(config)
        return provider.testConnection(apiKey)
    }
}

object AIUsageTracker {
    data class Stats(
        val requests: Int,
        val promptTokens: Long,
        val completionTokens: Long,
    )

    private val requestsByProvider = ConcurrentHashMap<String, AtomicInteger>()
    private val promptByProvider = ConcurrentHashMap<String, AtomicLong>()
    private val completionByProvider = ConcurrentHashMap<String, AtomicLong>()

    fun record(providerId: String, type: AIProviderType, usage: AIUsage?) {
        requestsByProvider.getOrPut(providerId) { AtomicInteger(0) }.incrementAndGet()
        if (usage != null) {
            promptByProvider.getOrPut(providerId) { AtomicLong(0) }.addAndGet(usage.promptTokens.toLong())
            completionByProvider.getOrPut(providerId) { AtomicLong(0) }.addAndGet(usage.completionTokens.toLong())
        }
    }

    fun statsFor(providerId: String): Stats = Stats(
        requests = requestsByProvider[providerId]?.get() ?: 0,
        promptTokens = promptByProvider[providerId]?.get() ?: 0L,
        completionTokens = completionByProvider[providerId]?.get() ?: 0L,
    )

    fun reset() {
        requestsByProvider.clear()
        promptByProvider.clear()
        completionByProvider.clear()
    }
}

object AIStreamingManager {
    private val activeJobs = ConcurrentHashMap<String, Job>()

    fun track(requestId: String, job: Job) {
        activeJobs[requestId]?.cancel()
        activeJobs[requestId] = job
        job.invokeOnCompletion { activeJobs.remove(requestId, job) }
    }

    fun cancel(requestId: String) {
        activeJobs.remove(requestId)?.cancel()
    }

    fun cancelAll() {
        val snapshot = activeJobs.values.toList()
        activeJobs.clear()
        snapshot.forEach { it.cancel() }
    }
}

/**
 * Facade coordinating configured providers, default selection, Keystore keys,
 * and global Omni AI preferences.
 */
object AIProviderManager {
    fun getPreferences(): OmniAIPreferences = AIPreferencesStore.loadPreferences()

    fun updatePreferences(prefs: OmniAIPreferences) {
        AIPreferencesStore.savePreferences(prefs)
    }

    fun listConfigs(): List<AIProviderConfig> = AIPreferencesStore.loadConfigs()

    fun getDefaultConfig(): AIProviderConfig? {
        val configs = listConfigs()
        if (configs.isEmpty()) return null
        val prefId = getPreferences().defaultProviderId
        return configs.firstOrNull { it.id == prefId && it.enabled }
            ?: configs.firstOrNull { it.isDefault && it.enabled }
            ?: configs.firstOrNull { it.enabled }
    }

    fun saveConfig(config: AIProviderConfig, apiKey: String? = null): Result<AIProviderConfig> {
        val current = listConfigs().toMutableList()
        val normalized = if (current.isEmpty() || config.isDefault) {
            config.copy(isDefault = true)
        } else {
            config
        }
        if (apiKey != null && apiKey.isNotBlank()) {
            val saved = AISecureKeyStore.saveApiKey(normalized.id, apiKey)
            if (saved.isFailure) return Result.failure(saved.exceptionOrNull() ?: IllegalStateException("Failed to save API key"))
        }
        val mapped = current.map { existing ->
            when {
                existing.id == normalized.id -> normalized
                normalized.isDefault -> existing.copy(isDefault = false)
                else -> existing
            }
        }
        val updated = if (mapped.any { it.id == normalized.id }) mapped else mapped + normalized
        AIPreferencesStore.saveConfigs(updated)
        if (normalized.isDefault) {
            val prefs = getPreferences()
            updatePreferences(
                prefs.copy(
                    defaultProviderId = normalized.id,
                    defaultModel = normalized.selectedModel.ifBlank { prefs.defaultModel },
                ),
            )
        }
        return Result.success(normalized)
    }

    fun setDefault(providerId: String) {
        val updated = listConfigs().map { it.copy(isDefault = it.id == providerId) }
        AIPreferencesStore.saveConfigs(updated)
        val picked = updated.firstOrNull { it.id == providerId }
        val prefs = getPreferences()
        updatePreferences(
            prefs.copy(
                defaultProviderId = providerId,
                defaultModel = picked?.selectedModel?.ifBlank { prefs.defaultModel } ?: prefs.defaultModel,
            ),
        )
    }

    fun setEnabled(providerId: String, enabled: Boolean) {
        val updated = listConfigs().map { if (it.id == providerId) it.copy(enabled = enabled) else it }
        AIPreferencesStore.saveConfigs(updated)
    }

    fun deleteConfig(providerId: String) {
        val remaining = listConfigs().filterNot { it.id == providerId }
        AISecureKeyStore.deleteApiKey(providerId)
        val fixed = if (remaining.isNotEmpty() && remaining.none { it.isDefault }) {
            remaining.mapIndexed { idx, c -> c.copy(isDefault = idx == 0) }
        } else {
            remaining
        }
        AIPreferencesStore.saveConfigs(fixed)
    }

    fun getApiKey(providerId: String): String = AISecureKeyStore.getApiKey(providerId)

    fun hasApiKey(providerId: String): Boolean = AISecureKeyStore.hasApiKey(providerId)

    suspend fun generate(request: AIRequest, providerId: String? = null): Result<AIResponse> {
        val prefs = getPreferences()
        if (!prefs.aiEnabled) {
            return Result.failure(AIException(AIErrorCode.PROVIDER_DISABLED, "Omni AI is disabled in Settings."))
        }
        val config = providerId?.let { id -> listConfigs().firstOrNull { it.id == id } }
            ?: getDefaultConfig()
            ?: return Result.failure(AIException(AIErrorCode.MISSING_CONFIGURATION, "No AI provider configured."))
        val provider = AIProviderRegistry.resolve(config)
        val apiKey = getApiKey(config.id)
        val enriched = request.copy(
            model = request.model?.ifBlank { null } ?: config.selectedModel.ifBlank { prefs.defaultModel },
            temperature = request.temperature ?: config.temperature ?: prefs.temperature,
            maxTokens = request.maxTokens ?: config.maxTokens ?: prefs.maxResponseTokens,
        )
        return provider.generate(enriched, apiKey)
    }

    fun stream(request: AIRequest, providerId: String? = null): Flow<AIStreamEvent> {
        val prefs = getPreferences()
        val config = providerId?.let { id -> listConfigs().firstOrNull { it.id == id } }
            ?: getDefaultConfig()
        if (!prefs.aiEnabled) {
            return kotlinx.coroutines.flow.flowOf(
                AIStreamEvent.Failed(AIException(AIErrorCode.PROVIDER_DISABLED, "Omni AI is disabled in Settings.")),
            )
        }
        if (config == null) {
            return kotlinx.coroutines.flow.flowOf(
                AIStreamEvent.Failed(AIException(AIErrorCode.MISSING_CONFIGURATION, "No AI provider configured.")),
            )
        }
        val provider = AIProviderRegistry.resolve(config)
        val apiKey = getApiKey(config.id)
        val useStream = request.stream && prefs.streamingEnabled && provider.capabilities.supportsStreaming
        val enriched = request.copy(
            model = request.model?.ifBlank { null } ?: config.selectedModel.ifBlank { prefs.defaultModel },
            temperature = request.temperature ?: config.temperature ?: prefs.temperature,
            maxTokens = request.maxTokens ?: config.maxTokens ?: prefs.maxResponseTokens,
            stream = useStream,
        )
        if (!useStream) {
            return kotlinx.coroutines.flow.flow {
                val res = provider.generate(enriched, apiKey)
                res.onSuccess {
                    emit(AIStreamEvent.Delta(it.text))
                    emit(AIStreamEvent.Completed(it))
                }.onFailure { err ->
                    emit(AIStreamEvent.Failed(AIErrorHandler.normalize(err, config.displayName)))
                }
            }
        }
        return provider.stream(enriched, apiKey)
    }
}
