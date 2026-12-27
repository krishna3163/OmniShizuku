package moe.shizuku.manager.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import moe.shizuku.manager.ai.provider.AIErrorCode
import moe.shizuku.manager.ai.provider.AIErrorHandler
import moe.shizuku.manager.ai.provider.AIException
import moe.shizuku.manager.ai.provider.AIMessage
import moe.shizuku.manager.ai.provider.AIModel
import moe.shizuku.manager.ai.provider.AIProvider
import moe.shizuku.manager.ai.provider.AIProviderCapabilities
import moe.shizuku.manager.ai.provider.AIProviderConfig
import moe.shizuku.manager.ai.provider.AIProviderRegistry
import moe.shizuku.manager.ai.provider.AIProviderType
import moe.shizuku.manager.ai.provider.AIRequest
import moe.shizuku.manager.ai.provider.AIResponse
import moe.shizuku.manager.ai.provider.AIRole
import moe.shizuku.manager.ai.provider.AIStreamEvent
import moe.shizuku.manager.ai.provider.AIUsage
import moe.shizuku.manager.ai.provider.AIUsageTracker
import moe.shizuku.manager.ai.provider.AIConnectionResult
import moe.shizuku.manager.ai.provider.AISecureKeyStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class OmniAiProviderTest {

    private class FakeProvider(
        override val config: AIProviderConfig,
        private val reply: Result<AIResponse>,
    ) : AIProvider {
        override val capabilities = AIProviderCapabilities()
        override suspend fun generate(request: AIRequest, apiKey: String) = reply
        override fun stream(request: AIRequest, apiKey: String): Flow<AIStreamEvent> =
            flowOf(AIStreamEvent.Delta("hi"), AIStreamEvent.Completed(reply.getOrThrow()))
        override suspend fun listModels(apiKey: String) = Result.success(listOf(AIModel("test-model")))
        override suspend fun testConnection(apiKey: String) = AIConnectionResult(true, "ok", 1, 5)
    }

    @Test
    fun registry_listsAllBuiltInProviderTypes() {
        val types = AIProviderRegistry.allBuiltInTypes()
        assertTrue(types.contains(AIProviderType.OPENAI))
        assertTrue(types.contains(AIProviderType.GEMINI))
        assertTrue(types.contains(AIProviderType.ANTHROPIC))
        assertTrue(types.contains(AIProviderType.GROQ))
        assertTrue(types.contains(AIProviderType.OPENROUTER))
        assertTrue(types.contains(AIProviderType.DEEPSEEK))
        assertTrue(types.contains(AIProviderType.MISTRAL))
        assertTrue(types.contains(AIProviderType.XAI))
        assertTrue(types.contains(AIProviderType.COHERE))
        assertTrue(types.contains(AIProviderType.OLLAMA))
        assertTrue(types.contains(AIProviderType.LM_STUDIO))
        assertTrue(types.contains(AIProviderType.OPENAI_COMPATIBLE))
        assertTrue(types.contains(AIProviderType.CUSTOM))
    }

    @Test
    fun registry_supportsCustomFactoryAndUnregister() = runTest {
        val cfg = AIProviderConfig(id = "p1", type = AIProviderType.CUSTOM, displayName = "Custom", baseUrl = "https://example.com")
        val fakeResp = AIResponse("hello", "m1", "p1", AIProviderType.CUSTOM)
        AIProviderRegistry.registerFactory(AIProviderType.CUSTOM) { FakeProvider(it, Result.success(fakeResp)) }
        try {
            val resolved = AIProviderRegistry.resolve(cfg)
            val result = resolved.generate(AIRequest(listOf(AIMessage(AIRole.USER, "hi"))), "key")
            assertEquals("hello", result.getOrNull()?.text)
        } finally {
            AIProviderRegistry.unregisterFactory(AIProviderType.CUSTOM)
        }
    }

    @Test
    fun errorHandler_mapsHttpStatusCodes() {
        assertEquals(AIErrorCode.INVALID_API_KEY, AIErrorHandler.fromHttpStatus(401, "", "OpenAI").code)
        assertEquals(AIErrorCode.PERMISSION_DENIED, AIErrorHandler.fromHttpStatus(403, "", "OpenAI").code)
        assertEquals(AIErrorCode.MODEL_NOT_FOUND, AIErrorHandler.fromHttpStatus(404, "model missing", "OpenAI").code)
        val rateLimit = AIErrorHandler.fromHttpStatus(429, "", "OpenAI")
        assertEquals(AIErrorCode.RATE_LIMITED, rateLimit.code)
        assertTrue(rateLimit.retryable)
        assertEquals(AIErrorCode.SERVER_ERROR, AIErrorHandler.fromHttpStatus(503, "", "OpenAI").code)
    }

    @Test
    fun errorHandler_mapsNetworkTimeoutAndCancellation() {
        assertEquals(AIErrorCode.TIMEOUT, AIErrorHandler.normalize(SocketTimeoutException(), "Test").code)
        assertEquals(AIErrorCode.NETWORK_UNAVAILABLE, AIErrorHandler.normalize(UnknownHostException(), "Test").code)
        assertEquals(AIErrorCode.CANCELLED, AIErrorHandler.normalize(CancellationException("stop"), "Test").code)
        val existing = AIException(AIErrorCode.MALFORMED_RESPONSE, "bad json")
        assertEquals(AIErrorCode.MALFORMED_RESPONSE, AIErrorHandler.normalize(existing, "Test").code)
    }

    @Test
    fun maskKey_neverExposesMiddleCharacters() {
        val masked = AISecureKeyStore.maskKey("sk-1234567890abcdef")
        assertFalse(masked.contains("567890"))
        assertTrue(masked.startsWith("sk-1"))
        assertTrue(masked.endsWith("cdef"))
    }

    @Test
    fun usageTracker_accumulatesTokenCounts() {
        AIUsageTracker.reset()
        AIUsageTracker.record("prov-1", AIProviderType.OPENAI, AIUsage(10, 20, 30))
        AIUsageTracker.record("prov-1", AIProviderType.OPENAI, AIUsage(5, 15, 20))
        val stats = AIUsageTracker.statsFor("prov-1")
        assertEquals(2, stats.requests)
        assertEquals(15L, stats.promptTokens)
        assertEquals(35L, stats.completionTokens)
    }
}
