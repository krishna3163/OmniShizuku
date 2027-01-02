package moe.shizuku.manager.ai.provider

import kotlinx.serialization.Serializable

/**
 * Supported AI provider types across cloud APIs, local runtimes, and custom endpoints.
 * Separate adapters handle provider-specific request, response, and streaming formats.
 */
@Serializable
enum class AIProviderType(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultAuthFormat: AIAuthFormat,
    val defaultRequestFormat: AIRequestFormat,
    val requiresApiKey: Boolean = true,
    val isLocal: Boolean = false,
    val setupHint: String = "",
) {
    OPENAI(
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultAuthFormat = AIAuthFormat.BEARER,
        defaultRequestFormat = AIRequestFormat.OPENAI_COMPATIBLE,
        setupHint = "Create an API key at platform.openai.com/api-keys.",
    ),
    GEMINI(
        displayName = "Google Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultAuthFormat = AIAuthFormat.GOOGLE_API_KEY_HEADER,
        defaultRequestFormat = AIRequestFormat.GEMINI_NATIVE,
        setupHint = "Generate a Gemini API key in Google AI Studio.",
    ),
    ANTHROPIC(
        displayName = "Anthropic Claude",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultAuthFormat = AIAuthFormat.X_API_KEY,
        defaultRequestFormat = AIRequestFormat.ANTHROPIC_MESSAGES,
        setupHint = "Create an API key in the Anthropic Console.",
    ),
    GROQ(
        displayName = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultAuthFormat = AIAuthFormat.BEARER,
        defaultRequestFormat = AIRequestFormat.OPENAI_COMPATIBLE,
        setupHint = "Create an API key at console.groq.com/keys.",
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultAuthFormat = AIAuthFormat.BEARER,
        defaultRequestFormat = AIRequestFormat.OPENAI_COMPATIBLE,
        setupHint = "Create an API key at openrouter.ai/keys.",
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultAuthFormat = AIAuthFormat.BEARER,
        defaultRequestFormat = AIRequestFormat.OPENAI_COMPATIBLE,
        setupHint = "Create an API key at platform.deepseek.com.",
    ),
    MISTRAL(
        displayName = "Mistral AI",
        defaultBaseUrl = "https://api.mistral.ai/v1",
        defaultAuthFormat = AIAuthFormat.BEARER,
        defaultRequestFormat = AIRequestFormat.OPENAI_COMPATIBLE,
        setupHint = "Create an API key in the Mistral Console.",
    ),
    XAI(
        displayName = "xAI",
        defaultBaseUrl = "https://api.x.ai/v1",
        defaultAuthFormat = AIAuthFormat.BEARER,
        defaultRequestFormat = AIRequestFormat.OPENAI_COMPATIBLE,
        setupHint = "Create an API key at console.x.ai.",
    ),
    COHERE(
        displayName = "Cohere",
        defaultBaseUrl = "https://api.cohere.com/v2",
        defaultAuthFormat = AIAuthFormat.BEARER,
        defaultRequestFormat = AIRequestFormat.COHERE_V2,
        setupHint = "Create an API key in the Cohere Dashboard.",
    ),
    AIAPI_NETWORK(
        displayName = "AI API (aiapi.network)",
        defaultBaseUrl = "https://api.aiapi.network/v1",
        defaultAuthFormat = AIAuthFormat.BEARER,
        defaultRequestFormat = AIRequestFormat.OPENAI_COMPATIBLE,
        setupHint = "Create an API key at aiapi.network/keys.",
    ),
    OLLAMA(
        displayName = "Ollama (Local)",
        defaultBaseUrl = "http://127.0.0.1:11434/v1",
        defaultAuthFormat = AIAuthFormat.NONE,
        defaultRequestFormat = AIRequestFormat.OPENAI_COMPATIBLE,
        requiresApiKey = false,
        isLocal = true,
        setupHint = "Run Ollama locally on your device or reachable LAN host.",
    ),
    LM_STUDIO(
        displayName = "LM Studio (Local)",
        defaultBaseUrl = "http://127.0.0.1:1234/v1",
        defaultAuthFormat = AIAuthFormat.NONE,
        defaultRequestFormat = AIRequestFormat.OPENAI_COMPATIBLE,
        requiresApiKey = false,
        isLocal = true,
        setupHint = "Start the LM Studio local server and enter its reachable URL.",
    ),
    OPENAI_COMPATIBLE(
        displayName = "OpenAI-Compatible",
        defaultBaseUrl = "",
        defaultAuthFormat = AIAuthFormat.BEARER,
        defaultRequestFormat = AIRequestFormat.OPENAI_COMPATIBLE,
        setupHint = "Use any endpoint supporting /chat/completions and optional /models.",
    ),
    CUSTOM(
        displayName = "Custom Provider",
        defaultBaseUrl = "",
        defaultAuthFormat = AIAuthFormat.BEARER,
        defaultRequestFormat = AIRequestFormat.OPENAI_COMPATIBLE,
        setupHint = "Configure base URL, auth header format, request format, and optional headers.",
    ),
}

@Serializable
enum class AIAuthFormat(val label: String) {
    BEARER("Bearer Token"),
    X_API_KEY("x-api-key Header"),
    GOOGLE_API_KEY_HEADER("x-goog-api-key Header"),
    CUSTOM_HEADER("Custom Header"),
    NONE("No Authentication"),
}

@Serializable
enum class AIRequestFormat(val label: String) {
    OPENAI_COMPATIBLE("OpenAI Chat Completions"),
    GEMINI_NATIVE("Google Gemini Native"),
    ANTHROPIC_MESSAGES("Anthropic Messages API"),
    COHERE_V2("Cohere v2 Chat API"),
}

@Serializable
data class AIProviderCapabilities(
    val supportsTextGeneration: Boolean = true,
    val supportsStreaming: Boolean = true,
    val supportsSystemInstructions: Boolean = true,
    val supportsModelDiscovery: Boolean = true,
    val supportsTemperature: Boolean = true,
    val supportsMaxTokens: Boolean = true,
    val supportsUsageReporting: Boolean = true,
    val supportsConversationHistory: Boolean = true,
)

@Serializable
data class AIProviderConfig(
    val id: String,
    val type: AIProviderType = AIProviderType.OPENAI_COMPATIBLE,
    val displayName: String,
    val baseUrl: String,
    val selectedModel: String = "",
    val enabled: Boolean = true,
    val isDefault: Boolean = false,
    val authFormat: AIAuthFormat = type.defaultAuthFormat,
    val customAuthHeaderName: String = "",
    val requestFormat: AIRequestFormat = type.defaultRequestFormat,
    val organizationId: String = "",
    val projectId: String = "",
    val streamingEnabled: Boolean = true,
    val temperature: Float? = null,
    val maxTokens: Int? = null,
    val customHeaders: Map<String, String> = emptyMap(),
    val timeoutSeconds: Int = 60,
    val useProxyBackend: Boolean = false,
    val proxyBaseUrl: String = "",
    val lastTestedAtMs: Long = 0L,
    val lastTestStatus: String = "",
)

@Serializable
data class AIModel(
    val id: String,
    val displayName: String = id,
    val providerType: AIProviderType? = null,
    val contextLength: Int? = null,
)

@Serializable
enum class AIRole {
    SYSTEM,
    USER,
    ASSISTANT,
}

@Serializable
data class AIMessage(
    val role: AIRole,
    val content: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class AIRequest(
    val messages: List<AIMessage>,
    val model: String? = null,
    val systemInstruction: String? = null,
    val temperature: Float? = null,
    val maxTokens: Int? = null,
    val stream: Boolean = false,
    val requestId: String = java.util.UUID.randomUUID().toString(),
)

@Serializable
data class AIUsage(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = promptTokens + completionTokens,
)

data class AIResponse(
    val text: String,
    val model: String,
    val providerId: String,
    val providerType: AIProviderType,
    val usage: AIUsage? = null,
    val finishReason: String? = null,
    val latencyMs: Long = 0L,
)

sealed interface AIStreamEvent {
    data class Delta(val text: String) : AIStreamEvent
    data class Completed(val response: AIResponse) : AIStreamEvent
    data class Failed(val error: AIException) : AIStreamEvent
}

data class AIConnectionResult(
    val success: Boolean,
    val message: String,
    val discoveredModelCount: Int = 0,
    val latencyMs: Long = 0L,
    val errorCode: AIErrorCode? = null,
)

enum class AIErrorCode {
    INVALID_API_KEY,
    PERMISSION_DENIED,
    MODEL_NOT_FOUND,
    RATE_LIMITED,
    NETWORK_UNAVAILABLE,
    TIMEOUT,
    CANCELLED,
    SERVER_ERROR,
    MALFORMED_RESPONSE,
    MISSING_CONFIGURATION,
    PROVIDER_DISABLED,
    UNSUPPORTED_OPERATION,
    UNKNOWN,
}

class AIException(
    val code: AIErrorCode,
    override val message: String,
    val httpStatus: Int? = null,
    val retryable: Boolean = false,
    cause: Throwable? = null,
) : Exception(message, cause)
