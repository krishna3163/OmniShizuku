package moe.shizuku.manager.ai.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private const val MAX_RESPONSE_BYTES = 2_000_000

internal fun buildAiHttpClient(timeoutSeconds: Int): OkHttpClient {
    val bounded = timeoutSeconds.coerceIn(10, 180).toLong()
    return OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(bounded, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
}

private fun isLoopbackHost(url: String): Boolean = runCatching {
    val host = URI(url.trim()).host?.lowercase().orEmpty()
    host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "10.0.2.2"
}.getOrDefault(false)

internal fun readBoundedBody(body: ResponseBody?, maxBytes: Int = MAX_RESPONSE_BYTES): String {
    if (body == null) return ""
    val source = body.source()
    source.request((maxBytes + 1).toLong())
    val buffer = source.buffer
    val size = buffer.size
    if (size > maxBytes) {
        throw AIException(AIErrorCode.MALFORMED_RESPONSE, "Provider response exceeded $maxBytes byte safety limit.")
    }
    return buffer.clone().readString(Charsets.UTF_8)
}

internal fun Request.Builder.applyProviderAuth(
    config: AIProviderConfig,
    apiKey: String,
): Request.Builder {
    val key = apiKey.trim()
    when (config.authFormat) {
        AIAuthFormat.BEARER -> if (key.isNotEmpty()) header("Authorization", "Bearer $key")
        AIAuthFormat.X_API_KEY -> if (key.isNotEmpty()) header("x-api-key", key)
        AIAuthFormat.GOOGLE_API_KEY_HEADER -> if (key.isNotEmpty()) header("x-goog-api-key", key)
        AIAuthFormat.CUSTOM_HEADER -> {
            val h = config.customAuthHeaderName.trim()
            if (h.isNotEmpty() && key.isNotEmpty()) header(h, key)
        }
        AIAuthFormat.NONE -> Unit
    }
    if (config.organizationId.isNotBlank()) {
        header("OpenAI-Organization", config.organizationId.trim())
    }
    if (config.projectId.isNotBlank()) {
        header("OpenAI-Project", config.projectId.trim())
    }
    config.customHeaders.forEach { (k, v) ->
        if (k.isNotBlank() && v.isNotBlank()) header(k.trim(), v.trim())
    }
    return this
}

internal fun effectiveBaseUrl(config: AIProviderConfig): String =
    (if (config.useProxyBackend && config.proxyBaseUrl.isNotBlank()) config.proxyBaseUrl else config.baseUrl)
        .trim()
        .trimEnd('/')

internal fun validateRequestPreconditions(config: AIProviderConfig, apiKey: String, model: String) {
    if (!config.enabled) {
        throw AIException(AIErrorCode.PROVIDER_DISABLED, "${config.displayName} is disabled.")
    }
    val baseUrl = effectiveBaseUrl(config)
    if (baseUrl.isBlank()) {
        throw AIException(AIErrorCode.MISSING_CONFIGURATION, "API base URL is missing for ${config.displayName}.")
    }
    val scheme = runCatching { URI(baseUrl).scheme?.lowercase().orEmpty() }.getOrDefault("")
    if (scheme != "https" && !(scheme == "http" && isLoopbackHost(baseUrl))) {
        throw AIException(
            AIErrorCode.MISSING_CONFIGURATION,
            "HTTPS is required for remote AI endpoints (${config.displayName}). HTTP is only allowed for local loopback hosts.",
        )
    }
    if (config.type.requiresApiKey && config.authFormat != AIAuthFormat.NONE && apiKey.isBlank()) {
        throw AIException(AIErrorCode.INVALID_API_KEY, "API key is missing for ${config.displayName}.")
    }
    if (model.isBlank()) {
        throw AIException(AIErrorCode.MISSING_CONFIGURATION, "No model selected for ${config.displayName}.")
    }
}

/**
 * Adapter for OpenAI-compatible APIs:
 * OpenAI, Groq, OpenRouter, DeepSeek, Mistral, xAI, Ollama (/v1), LM Studio (/v1), and Generic/Custom.
 */
class OpenAICompatibleProviderAdapter(
    override val config: AIProviderConfig,
    private val client: OkHttpClient = buildAiHttpClient(config.timeoutSeconds),
) : AIProvider {

    override val capabilities: AIProviderCapabilities = AIProviderCapabilities(
        supportsTextGeneration = true,
        supportsStreaming = config.streamingEnabled,
        supportsSystemInstructions = true,
        supportsModelDiscovery = true,
        supportsTemperature = true,
        supportsMaxTokens = true,
        supportsUsageReporting = true,
        supportsConversationHistory = true,
    )

    override suspend fun generate(request: AIRequest, apiKey: String): Result<AIResponse> =
        withContext(Dispatchers.IO) {
            val started = System.currentTimeMillis()
            try {
                val model = request.model?.ifBlank { null } ?: config.selectedModel
                validateRequestPreconditions(config, apiKey, model)
                val payload = buildBody(request, model, stream = false)
                val url = "${effectiveBaseUrl(config)}/chat/completions"
                val httpReq = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .header("Content-Type", "application/json")
                    .applyProviderAuth(config, apiKey)
                    .apply {
                        if (url.contains("openrouter.ai")) {
                            header("HTTP-Referer", "https://github.com/krishna3163/OmniShizuku")
                            header("X-Title", "OmniShizuku")
                        }
                    }
                    .build()

                client.newCall(httpReq).execute().use { resp ->
                    val raw = readBoundedBody(resp.body)
                    if (!resp.isSuccessful) {
                        throw AIErrorHandler.fromHttpStatus(resp.code, raw, config.displayName)
                    }
                    val root = JSONObject(raw)
                    val choice = root.optJSONArray("choices")?.optJSONObject(0)
                        ?: throw AIException(AIErrorCode.MALFORMED_RESPONSE, "Provider returned no choices.")
                    val text = choice.optJSONObject("message")?.optString("content").orEmpty().trim()
                    if (text.isEmpty()) {
                        throw AIException(AIErrorCode.MALFORMED_RESPONSE, "Provider returned an empty response.")
                    }
                    val usageObj = root.optJSONObject("usage")
                    val usage = usageObj?.let {
                        AIUsage(
                            promptTokens = it.optInt("prompt_tokens", 0),
                            completionTokens = it.optInt("completion_tokens", 0),
                            totalTokens = it.optInt("total_tokens", 0),
                        )
                    }
                    val response = AIResponse(
                        text = text,
                        model = root.optString("model", model),
                        providerId = config.id,
                        providerType = config.type,
                        usage = usage,
                        finishReason = choice.optString("finish_reason").ifBlank { null },
                        latencyMs = System.currentTimeMillis() - started,
                    )
                    AIUsageTracker.record(config.id, config.type, usage)
                    Result.success(response)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(AIErrorHandler.normalize(t, config.displayName))
            }
        }

    override fun stream(request: AIRequest, apiKey: String): Flow<AIStreamEvent> = flow {
        val started = System.currentTimeMillis()
        val model = request.model?.ifBlank { null } ?: config.selectedModel
        try {
            validateRequestPreconditions(config, apiKey, model)
            if (!capabilities.supportsStreaming) {
                val res = generate(request, apiKey)
                res.onSuccess {
                    emit(AIStreamEvent.Delta(it.text))
                    emit(AIStreamEvent.Completed(it))
                }.onFailure {
                    emit(AIStreamEvent.Failed(AIErrorHandler.normalize(it, config.displayName)))
                }
                return@flow
            }
            val payload = buildBody(request, model, stream = true)
            val url = "${effectiveBaseUrl(config)}/chat/completions"
            val httpReq = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream")
                .applyProviderAuth(config, apiKey)
                .build()

            client.newCall(httpReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty().take(1024)
                    throw AIErrorHandler.fromHttpStatus(resp.code, body, config.displayName)
                }
                val stream = resp.body?.byteStream()
                    ?: throw AIException(AIErrorCode.MALFORMED_RESPONSE, "Empty streaming response body.")
                val full = StringBuilder()
                var finishReason: String? = null
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data == "[DONE]" || data.isEmpty()) break
                        val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        obj.optJSONObject("error")?.let { errObj ->
                            val msg = errObj.optString("message").ifBlank { errObj.toString() }
                            throw AIException(AIErrorCode.UNKNOWN_ERROR, "${config.displayName} stream error: $msg")
                        }
                        val choice = obj.optJSONArray("choices")?.optJSONObject(0) ?: continue
                        val delta = choice.optJSONObject("delta")?.optString("content").orEmpty()
                        if (delta.isNotEmpty()) {
                            full.append(delta)
                            emit(AIStreamEvent.Delta(delta))
                        }
                        val fr = choice.optString("finish_reason")
                        if (fr.isNotBlank() && fr != "null") finishReason = fr
                    }
                }
                val completed = AIResponse(
                    text = full.toString(),
                    model = model,
                    providerId = config.id,
                    providerType = config.type,
                    finishReason = finishReason,
                    latencyMs = System.currentTimeMillis() - started,
                )
                emit(AIStreamEvent.Completed(completed))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            emit(AIStreamEvent.Failed(AIErrorHandler.normalize(t, config.displayName)))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun listModels(apiKey: String): Result<List<AIModel>> =
        withContext(Dispatchers.IO) {
            try {
                val base = effectiveBaseUrl(config)
                if (base.isBlank()) {
                    throw AIException(AIErrorCode.MISSING_CONFIGURATION, "Base URL is required.")
                }
                val req = Request.Builder()
                    .url("$base/models")
                    .get()
                    .applyProviderAuth(config, apiKey)
                    .build()
                client.newCall(req).execute().use { resp ->
                    val raw = readBoundedBody(resp.body)
                    if (!resp.isSuccessful) {
                        throw AIErrorHandler.fromHttpStatus(resp.code, raw, config.displayName)
                    }
                    val arr = JSONObject(raw).optJSONArray("data") ?: JSONArray()
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val id = arr.optJSONObject(i)?.optString("id").orEmpty().trim()
                            if (id.isNotEmpty()) add(AIModel(id = id, displayName = id, providerType = config.type))
                        }
                    }.sortedBy { it.id }
                    Result.success(list)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(AIErrorHandler.normalize(t, config.displayName))
            }
        }

    override suspend fun testConnection(apiKey: String): AIConnectionResult {
        val started = System.currentTimeMillis()
        val modelsRes = listModels(apiKey)
        return modelsRes.fold(
            onSuccess = { models ->
                AIConnectionResult(
                    success = true,
                    message = "Connected (${models.size} models discovered)",
                    discoveredModelCount = models.size,
                    latencyMs = System.currentTimeMillis() - started,
                )
            },
            onFailure = { t ->
                val ex = AIErrorHandler.normalize(t, config.displayName)
                val fallbackAllowed = (ex.httpStatus == 404 || ex.httpStatus == 405 || ex.httpStatus == 501) &&
                    config.selectedModel.isNotBlank()
                if (fallbackAllowed) {
                    val genRes = generate(
                        AIRequest(
                            messages = listOf(AIMessage(AIRole.USER, "Reply with OK")),
                            model = config.selectedModel,
                            maxTokens = 8,
                        ),
                        apiKey,
                    )
                    genRes.fold(
                        onSuccess = {
                            AIConnectionResult(
                                success = true,
                                message = "Connected (${config.selectedModel})",
                                discoveredModelCount = 0,
                                latencyMs = System.currentTimeMillis() - started,
                            )
                        },
                        onFailure = { genErr ->
                            val norm = AIErrorHandler.normalize(genErr, config.displayName)
                            AIConnectionResult(
                                success = false,
                                message = norm.message,
                                latencyMs = System.currentTimeMillis() - started,
                                errorCode = norm.code,
                            )
                        },
                    )
                } else {
                    AIConnectionResult(
                        success = false,
                        message = ex.message,
                        latencyMs = System.currentTimeMillis() - started,
                        errorCode = ex.code,
                    )
                }
            },
        )
    }

    private fun buildBody(request: AIRequest, model: String, stream: Boolean): JSONObject {
        val messages = JSONArray()
        val system = request.systemInstruction?.trim()
        if (!system.isNullOrEmpty()) {
            messages.put(JSONObject().put("role", "system").put("content", system))
        }
        request.messages.forEach { msg ->
            messages.put(
                JSONObject()
                    .put("role", msg.role.name.lowercase())
                    .put("content", msg.content),
            )
        }
        return JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("stream", stream)
            val temp = request.temperature ?: config.temperature
            if (temp != null) put("temperature", temp.toDouble())
            val max = request.maxTokens ?: config.maxTokens
            if (max != null && max > 0) put("max_tokens", max)
        }
    }
}

/**
 * Adapter for Google Gemini native REST API (`v1beta/models/{model}:generateContent`).
 */
class GeminiNativeProviderAdapter(
    override val config: AIProviderConfig,
    private val client: OkHttpClient = buildAiHttpClient(config.timeoutSeconds),
) : AIProvider {

    override val capabilities: AIProviderCapabilities = AIProviderCapabilities(
        supportsTextGeneration = true,
        supportsStreaming = config.streamingEnabled,
        supportsSystemInstructions = true,
        supportsModelDiscovery = true,
        supportsTemperature = true,
        supportsMaxTokens = true,
        supportsUsageReporting = true,
        supportsConversationHistory = true,
    )

    override suspend fun generate(request: AIRequest, apiKey: String): Result<AIResponse> =
        withContext(Dispatchers.IO) {
            val started = System.currentTimeMillis()
            try {
                val model = (request.model?.ifBlank { null } ?: config.selectedModel).removePrefix("models/")
                validateRequestPreconditions(config, apiKey, model)
                val url = "${effectiveBaseUrl(config)}/models/$model:generateContent"
                val httpReq = Request.Builder()
                    .url(url)
                    .post(buildBody(request).toString().toRequestBody(JSON_MEDIA_TYPE))
                    .header("Content-Type", "application/json")
                    .applyProviderAuth(config, apiKey)
                    .build()
                client.newCall(httpReq).execute().use { resp ->
                    val raw = readBoundedBody(resp.body)
                    if (!resp.isSuccessful) {
                        throw AIErrorHandler.fromHttpStatus(resp.code, raw, config.displayName)
                    }
                    val root = JSONObject(raw)
                    val candidate = root.optJSONArray("candidates")?.optJSONObject(0)
                        ?: throw AIException(AIErrorCode.MALFORMED_RESPONSE, "Gemini returned no candidates.")
                    val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
                    val text = buildString {
                        for (i in 0 until parts.length()) {
                            append(parts.optJSONObject(i)?.optString("text").orEmpty())
                        }
                    }.trim()
                    if (text.isEmpty()) {
                        throw AIException(AIErrorCode.MALFORMED_RESPONSE, "Gemini returned an empty response.")
                    }
                    val meta = root.optJSONObject("usageMetadata")
                    val usage = meta?.let {
                        AIUsage(
                            promptTokens = it.optInt("promptTokenCount", 0),
                            completionTokens = it.optInt("candidatesTokenCount", 0),
                            totalTokens = it.optInt("totalTokenCount", 0),
                        )
                    }
                    AIUsageTracker.record(config.id, config.type, usage)
                    Result.success(
                        AIResponse(
                            text = text,
                            model = model,
                            providerId = config.id,
                            providerType = config.type,
                            usage = usage,
                            finishReason = candidate.optString("finishReason").ifBlank { null },
                            latencyMs = System.currentTimeMillis() - started,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(AIErrorHandler.normalize(t, config.displayName))
            }
        }

    override fun stream(request: AIRequest, apiKey: String): Flow<AIStreamEvent> = flow {
        val started = System.currentTimeMillis()
        val model = (request.model?.ifBlank { null } ?: config.selectedModel).removePrefix("models/")
        try {
            validateRequestPreconditions(config, apiKey, model)
            val url = "${effectiveBaseUrl(config)}/models/$model:streamGenerateContent?alt=sse"
            val httpReq = Request.Builder()
                .url(url)
                .post(buildBody(request).toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream")
                .applyProviderAuth(config, apiKey)
                .build()
            client.newCall(httpReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw AIErrorHandler.fromHttpStatus(resp.code, resp.body?.string().orEmpty(), config.displayName)
                }
                val full = StringBuilder()
                val stream = resp.body?.byteStream()
                    ?: throw AIException(AIErrorCode.MALFORMED_RESPONSE, "Empty Gemini stream.")
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty()) continue
                        val root = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        root.optJSONObject("error")?.let { errObj ->
                            val msg = errObj.optString("message").ifBlank { errObj.toString() }
                            throw AIException(AIErrorCode.UNKNOWN_ERROR, "${config.displayName} stream error: $msg")
                        }
                        val parts = root.optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")?.optJSONArray("parts") ?: continue
                        for (i in 0 until parts.length()) {
                            val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                            if (t.isNotEmpty()) {
                                full.append(t)
                                emit(AIStreamEvent.Delta(t))
                            }
                        }
                    }
                }
                emit(
                    AIStreamEvent.Completed(
                        AIResponse(
                            text = full.toString(),
                            model = model,
                            providerId = config.id,
                            providerType = config.type,
                            latencyMs = System.currentTimeMillis() - started,
                        ),
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            emit(AIStreamEvent.Failed(AIErrorHandler.normalize(t, config.displayName)))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun listModels(apiKey: String): Result<List<AIModel>> =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("${effectiveBaseUrl(config)}/models")
                    .get()
                    .applyProviderAuth(config, apiKey)
                    .build()
                client.newCall(req).execute().use { resp ->
                    val raw = readBoundedBody(resp.body)
                    if (!resp.isSuccessful) {
                        throw AIErrorHandler.fromHttpStatus(resp.code, raw, config.displayName)
                    }
                    val arr = JSONObject(raw).optJSONArray("models") ?: JSONArray()
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val methods = o.optJSONArray("supportedGenerationMethods")
                            val supportsGenerate = if (methods != null && methods.length() > 0) {
                                (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                            } else {
                                true
                            }
                            if (!supportsGenerate) continue
                            val name = o.optString("name").removePrefix("models/").trim()
                            val display = o.optString("displayName", name)
                            if (name.isNotEmpty()) {
                                add(AIModel(id = name, displayName = display, providerType = config.type))
                            }
                        }
                    }.sortedBy { it.id }
                    Result.success(list)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(AIErrorHandler.normalize(t, config.displayName))
            }
        }

    override suspend fun testConnection(apiKey: String): AIConnectionResult {
        val started = System.currentTimeMillis()
        return listModels(apiKey).fold(
            onSuccess = { AIConnectionResult(true, "Connected (${it.size} models discovered)", it.size, System.currentTimeMillis() - started) },
            onFailure = {
                val ex = AIErrorHandler.normalize(it, config.displayName)
                AIConnectionResult(false, ex.message, 0, System.currentTimeMillis() - started, ex.code)
            },
        )
    }

    private fun buildBody(request: AIRequest): JSONObject = JSONObject().apply {
        val system = request.systemInstruction?.trim()
        if (!system.isNullOrEmpty()) {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        }
        val contents = JSONArray()
        request.messages.filter { it.role != AIRole.SYSTEM }.forEach { msg ->
            contents.put(
                JSONObject()
                    .put("role", if (msg.role == AIRole.ASSISTANT) "model" else "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", msg.content))),
            )
        }
        put("contents", contents)
        val genCfg = JSONObject()
        val temp = request.temperature ?: config.temperature
        if (temp != null) genCfg.put("temperature", temp.toDouble())
        val max = request.maxTokens ?: config.maxTokens
        if (max != null && max > 0) genCfg.put("maxOutputTokens", max)
        if (genCfg.length() > 0) put("generationConfig", genCfg)
    }
}

/**
 * Adapter for Anthropic Claude Messages API (`/v1/messages`).
 */
class AnthropicClaudeProviderAdapter(
    override val config: AIProviderConfig,
    private val client: OkHttpClient = buildAiHttpClient(config.timeoutSeconds),
) : AIProvider {

    override val capabilities: AIProviderCapabilities = AIProviderCapabilities(
        supportsTextGeneration = true,
        supportsStreaming = config.streamingEnabled,
        supportsSystemInstructions = true,
        supportsModelDiscovery = false,
        supportsTemperature = true,
        supportsMaxTokens = true,
        supportsUsageReporting = true,
        supportsConversationHistory = true,
    )

    override suspend fun generate(request: AIRequest, apiKey: String): Result<AIResponse> =
        withContext(Dispatchers.IO) {
            val started = System.currentTimeMillis()
            try {
                val model = request.model?.ifBlank { null } ?: config.selectedModel
                validateRequestPreconditions(config, apiKey, model)
                val url = "${effectiveBaseUrl(config)}/messages"
                val httpReq = Request.Builder()
                    .url(url)
                    .post(buildBody(request, model, stream = false).toString().toRequestBody(JSON_MEDIA_TYPE))
                    .header("Content-Type", "application/json")
                    .header("anthropic-version", "2023-06-01")
                    .applyProviderAuth(config, apiKey)
                    .build()
                client.newCall(httpReq).execute().use { resp ->
                    val raw = readBoundedBody(resp.body)
                    if (!resp.isSuccessful) {
                        throw AIErrorHandler.fromHttpStatus(resp.code, raw, config.displayName)
                    }
                    val root = JSONObject(raw)
                    val content = root.optJSONArray("content") ?: JSONArray()
                    val text = buildString {
                        for (i in 0 until content.length()) {
                            val block = content.optJSONObject(i) ?: continue
                            if (block.optString("type") == "text") append(block.optString("text"))
                        }
                    }.trim()
                    if (text.isEmpty()) {
                        throw AIException(AIErrorCode.MALFORMED_RESPONSE, "Anthropic returned an empty response.")
                    }
                    val usageObj = root.optJSONObject("usage")
                    val usage = usageObj?.let {
                        val inp = it.optInt("input_tokens", 0)
                        val out = it.optInt("output_tokens", 0)
                        AIUsage(inp, out, inp + out)
                    }
                    AIUsageTracker.record(config.id, config.type, usage)
                    Result.success(
                        AIResponse(
                            text = text,
                            model = root.optString("model", model),
                            providerId = config.id,
                            providerType = config.type,
                            usage = usage,
                            finishReason = root.optString("stop_reason").ifBlank { null },
                            latencyMs = System.currentTimeMillis() - started,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(AIErrorHandler.normalize(t, config.displayName))
            }
        }

    override fun stream(request: AIRequest, apiKey: String): Flow<AIStreamEvent> = flow {
        val started = System.currentTimeMillis()
        val model = request.model?.ifBlank { null } ?: config.selectedModel
        try {
            validateRequestPreconditions(config, apiKey, model)
            val url = "${effectiveBaseUrl(config)}/messages"
            val httpReq = Request.Builder()
                .url(url)
                .post(buildBody(request, model, stream = true).toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
                .header("anthropic-version", "2023-06-01")
                .header("Accept", "text/event-stream")
                .applyProviderAuth(config, apiKey)
                .build()
            client.newCall(httpReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw AIErrorHandler.fromHttpStatus(resp.code, resp.body?.string().orEmpty(), config.displayName)
                }
                val full = StringBuilder()
                val stream = resp.body?.byteStream()
                    ?: throw AIException(AIErrorCode.MALFORMED_RESPONSE, "Empty Anthropic stream.")
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        if (obj.optString("type") == "error") {
                            val errObj = obj.optJSONObject("error")
                            val msg = errObj?.optString("message")?.ifBlank { null } ?: obj.toString()
                            throw AIException(AIErrorCode.UNKNOWN_ERROR, "${config.displayName} stream error: $msg")
                        }
                        if (obj.optString("type") == "content_block_delta") {
                            val delta = obj.optJSONObject("delta")?.optString("text").orEmpty()
                            if (delta.isNotEmpty()) {
                                full.append(delta)
                                emit(AIStreamEvent.Delta(delta))
                            }
                        }
                    }
                }
                emit(
                    AIStreamEvent.Completed(
                        AIResponse(
                            text = full.toString(),
                            model = model,
                            providerId = config.id,
                            providerType = config.type,
                            latencyMs = System.currentTimeMillis() - started,
                        ),
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            emit(AIStreamEvent.Failed(AIErrorHandler.normalize(t, config.displayName)))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun listModels(apiKey: String): Result<List<AIModel>> =
        Result.success(
            listOf(
                AIModel("claude-sonnet-4-20250514", "Claude Sonnet 4", config.type),
                AIModel("claude-3-7-sonnet-latest", "Claude 3.7 Sonnet", config.type),
                AIModel("claude-3-5-haiku-latest", "Claude 3.5 Haiku", config.type),
            ),
        )

    override suspend fun testConnection(apiKey: String): AIConnectionResult {
        val started = System.currentTimeMillis()
        val testModel = config.selectedModel.ifBlank { "claude-3-5-haiku-latest" }
        val res = generate(
            AIRequest(
                messages = listOf(AIMessage(AIRole.USER, "Reply with OK")),
                model = testModel,
                maxTokens = 8,
            ),
            apiKey,
        )
        return res.fold(
            onSuccess = { AIConnectionResult(true, "Connected to Anthropic ($testModel)", 3, System.currentTimeMillis() - started) },
            onFailure = {
                val ex = AIErrorHandler.normalize(it, config.displayName)
                AIConnectionResult(false, ex.message, 0, System.currentTimeMillis() - started, ex.code)
            },
        )
    }

    private fun buildBody(request: AIRequest, model: String, stream: Boolean): JSONObject =
        JSONObject().apply {
            put("model", model)
            put("max_tokens", (request.maxTokens ?: config.maxTokens ?: 1024).coerceAtLeast(1))
            put("stream", stream)
            val system = request.systemInstruction?.trim()
            if (!system.isNullOrEmpty()) put("system", system)
            val temp = request.temperature ?: config.temperature
            if (temp != null) put("temperature", temp.toDouble())
            val msgs = JSONArray()
            request.messages.filter { it.role != AIRole.SYSTEM }.forEach {
                msgs.put(JSONObject().put("role", it.role.name.lowercase()).put("content", it.content))
            }
            put("messages", msgs)
        }
}

/**
 * Adapter for Cohere v2 Chat API (`/v2/chat`).
 */
class CohereProviderAdapter(
    override val config: AIProviderConfig,
    private val client: OkHttpClient = buildAiHttpClient(config.timeoutSeconds),
) : AIProvider {

    override val capabilities: AIProviderCapabilities = AIProviderCapabilities(
        supportsTextGeneration = true,
        supportsStreaming = false,
        supportsSystemInstructions = true,
        supportsModelDiscovery = false,
        supportsTemperature = true,
        supportsMaxTokens = true,
        supportsUsageReporting = true,
        supportsConversationHistory = true,
    )

    override suspend fun generate(request: AIRequest, apiKey: String): Result<AIResponse> =
        withContext(Dispatchers.IO) {
            val started = System.currentTimeMillis()
            try {
                val model = request.model?.ifBlank { null } ?: config.selectedModel
                validateRequestPreconditions(config, apiKey, model)
                val body = JSONObject().apply {
                    put("model", model)
                    val msgs = JSONArray()
                    val system = request.systemInstruction?.trim()
                    if (!system.isNullOrEmpty()) {
                        msgs.put(JSONObject().put("role", "system").put("content", system))
                    }
                    request.messages.forEach {
                        msgs.put(JSONObject().put("role", it.role.name.lowercase()).put("content", it.content))
                    }
                    put("messages", msgs)
                    val temp = request.temperature ?: config.temperature
                    if (temp != null) put("temperature", temp.toDouble())
                    val max = request.maxTokens ?: config.maxTokens
                    if (max != null && max > 0) put("max_tokens", max)
                }
                val httpReq = Request.Builder()
                    .url("${effectiveBaseUrl(config)}/chat")
                    .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .header("Content-Type", "application/json")
                    .applyProviderAuth(config, apiKey)
                    .build()
                client.newCall(httpReq).execute().use { resp ->
                    val raw = readBoundedBody(resp.body)
                    if (!resp.isSuccessful) {
                        throw AIErrorHandler.fromHttpStatus(resp.code, raw, config.displayName)
                    }
                    val root = JSONObject(raw)
                    val content = root.optJSONObject("message")?.optJSONArray("content") ?: JSONArray()
                    val text = buildString {
                        for (i in 0 until content.length()) {
                            append(content.optJSONObject(i)?.optString("text").orEmpty())
                        }
                    }.trim()
                    if (text.isEmpty()) {
                        throw AIException(AIErrorCode.MALFORMED_RESPONSE, "Cohere returned an empty response.")
                    }
                    Result.success(
                        AIResponse(
                            text = text,
                            model = model,
                            providerId = config.id,
                            providerType = config.type,
                            finishReason = root.optString("finish_reason").ifBlank { null },
                            latencyMs = System.currentTimeMillis() - started,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(AIErrorHandler.normalize(t, config.displayName))
            }
        }

    override fun stream(request: AIRequest, apiKey: String): Flow<AIStreamEvent> = flow {
        generate(request, apiKey).fold(
            onSuccess = {
                emit(AIStreamEvent.Delta(it.text))
                emit(AIStreamEvent.Completed(it))
            },
            onFailure = { emit(AIStreamEvent.Failed(AIErrorHandler.normalize(it, config.displayName))) },
        )
    }.flowOn(Dispatchers.IO)

    override suspend fun listModels(apiKey: String): Result<List<AIModel>> =
        Result.success(
            listOf(
                AIModel("command-a-03-2025", "Command A", config.type),
                AIModel("command-r-plus-08-2024", "Command R+", config.type),
                AIModel("command-r-08-2024", "Command R", config.type),
            ),
        )

    override suspend fun testConnection(apiKey: String): AIConnectionResult {
        val started = System.currentTimeMillis()
        val testModel = config.selectedModel.ifBlank { "command-r-08-2024" }
        return generate(
            AIRequest(listOf(AIMessage(AIRole.USER, "Reply with OK")), model = testModel, maxTokens = 8),
            apiKey,
        ).fold(
            onSuccess = { AIConnectionResult(true, "Connected to Cohere ($testModel)", 3, System.currentTimeMillis() - started) },
            onFailure = {
                val ex = AIErrorHandler.normalize(it, config.displayName)
                AIConnectionResult(false, ex.message, 0, System.currentTimeMillis() - started, ex.code)
            },
        )
    }
}
