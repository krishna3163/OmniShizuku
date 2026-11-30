package moe.shizuku.manager.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.commandium.LocalDeviceAiAdvisor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object AiClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private fun httpError(code: Int, body: String): String {
        val detail = body.replace('\n', ' ').replace('\r', ' ').trim().take(160)
        val hint = when (code) {
            401 ->" (check API key)"
            403 ->" (check API key permissions)"
            429 ->" (rate limited)"
            in 500..599 ->" (provider server error)"
            else ->""
        }
        return if (detail.isBlank()) "HTTP $code$hint" else "HTTP $code$hint: $detail"
    }

    suspend fun chatCompletion(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String?,
        userPrompt: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val isLocal = LocalDeviceAiAdvisor.isLocalBaseUrl(baseUrl)
        if (!isLocal && apiKey.isBlank()) return@withContext Result.failure(IllegalStateException("empty_key"))
        if (model.isBlank()) return@withContext Result.failure(IllegalStateException("empty_model"))
        if (baseUrl.trim().equals(LocalDeviceAiAdvisor.LOCAL_BASE_URL, ignoreCase = true)) {
            val localCandidates = listOf("http://127.0.0.1:11434/v1", "http://127.0.0.1:8080/v1")
            for (candidate in localCandidates) {
                val res = executeOpenAiChat(candidate, apiKey, model, systemPrompt, userPrompt)
                if (res.isSuccess) return@withContext res
            }
            return@withContext Result.success(LocalDeviceAiAdvisor.offlineAssist(model, userPrompt))
        }
        executeOpenAiChat(baseUrl, apiKey, model, systemPrompt, userPrompt)
    }

    private fun executeOpenAiChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String?,
        userPrompt: String,
    ): Result<String> {
        return try {
            val messages = JSONArray()
            if (!systemPrompt.isNullOrBlank()) {
                messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
            }
            messages.put(JSONObject().put("role", "user").put("content", userPrompt))
            val body = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .toString()
                .toRequestBody("application/json".toMediaType())
            val url = baseUrl.trimEnd('/') + "/chat/completions"
            val reqBuilder = Request.Builder().url(url).post(body)
                .header("Content-Type", "application/json")
            if (apiKey.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $apiKey")
            }
            // OpenRouter / Requesty attribution (optional, harmless elsewhere)
            if (baseUrl.contains("openrouter.ai") || baseUrl.contains("requesty.ai")) {
                reqBuilder.header("HTTP-Referer", "https://github.com/krishna3163/OmniShizuku")
                    .header("X-Title", "OmniShizuku")
            }
            val resp = http.newCall(reqBuilder.build()).execute()
            resp.use {
                val text = it.body?.string().orEmpty()
                if (!it.isSuccessful) {
                    return Result.failure(RuntimeException(httpError(it.code, text)))
                }
                val content = JSONObject(text)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                Result.success(content.trim())
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listModels(baseUrl: String, apiKey: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            try {
                val url = baseUrl.trimEnd('/') + "/models"
                val req = Request.Builder().url(url)
                    .header("Authorization", "Bearer $apiKey")
                    .get()
                    .build()
                http.newCall(req).execute().use {
                    val text = it.body?.string().orEmpty()
                    if (!it.isSuccessful) {
                        return@withContext Result.failure(RuntimeException(httpError(it.code, text)))
                    }
                    val ids = mutableListOf<String>()
                    val data = JSONObject(text).optJSONArray("data") ?: JSONArray()
                    for (i in 0 until data.length()) {
                        data.optJSONObject(i)?.optString("id")?.takeIf { id -> id.isNotBlank() }?.let(ids::add)
                    }
                    Result.success(ids.sorted())
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
