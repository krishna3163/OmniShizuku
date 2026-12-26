package moe.shizuku.manager.ai.provider

import kotlinx.coroutines.flow.Flow

/**
 * Provider-independent interface implemented by every AI adapter.
 */
interface AIProvider {
    val config: AIProviderConfig
    val type: AIProviderType get() = config.type
    val capabilities: AIProviderCapabilities

    suspend fun generate(request: AIRequest, apiKey: String): Result<AIResponse>

    fun stream(request: AIRequest, apiKey: String): Flow<AIStreamEvent>

    suspend fun listModels(apiKey: String): Result<List<AIModel>>

    suspend fun testConnection(apiKey: String): AIConnectionResult
}
