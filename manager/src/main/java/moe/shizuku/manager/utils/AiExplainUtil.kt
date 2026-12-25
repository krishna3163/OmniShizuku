package moe.shizuku.manager.utils

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.commandium.AiProviderRepository
import moe.shizuku.manager.module.ModuleSettings
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class LocalAiChatMessage(
    val role: String, // "user" or "assistant"
    val text: String,
    val command: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

object AiChatHistoryStore {
    private const val KEY_CHAT_HISTORY = "omni_ai_chat_history_v1"
    private const val MAX_MESSAGES = 30

    fun load(): List<LocalAiChatMessage> {
        val raw = runCatching { ShizukuSettings.getPreferences().getString(KEY_CHAT_HISTORY, null) }.getOrNull()
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val role = obj.optString("role", "")
                    val text = obj.optString("text", "")
                    if (role.isNotBlank() && text.isNotBlank()) {
                        add(
                            LocalAiChatMessage(
                                role = role,
                                text = text,
                                command = obj.optString("command", "").takeIf { it.isNotBlank() },
                                timestampMs = obj.optLong("timestampMs", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun append(message: LocalAiChatMessage): List<LocalAiChatMessage> {
        val updated = (load() + message).takeLast(MAX_MESSAGES)
        save(updated)
        return updated
    }

    fun clear() {
        runCatching {
            ShizukuSettings.getPreferences().edit().remove(KEY_CHAT_HISTORY).apply()
        }
    }

    fun recentContextSummary(maxTurns: Int = 6): String {
        val recent = load().takeLast(maxTurns)
        if (recent.isEmpty()) return ""
        return recent.joinToString("\n") { msg ->
            val label = if (msg.role == "user") "User" else "Assistant"
            "$label: ${msg.text.take(300)}"
        }
    }

    private fun save(messages: List<LocalAiChatMessage>) {
        val arr = JSONArray()
        messages.forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("role", msg.role)
                    put("text", msg.text)
                    if (!msg.command.isNullOrBlank()) put("command", msg.command)
                    put("timestampMs", msg.timestampMs)
                }
            )
        }
        runCatching {
            ShizukuSettings.getPreferences().edit().putString(KEY_CHAT_HISTORY, arr.toString()).apply()
        }
    }
}

object AiExplainUtil {

    const val CLOUDFLARE_AI_ENDPOINT = "https://omnishiziku-telegram-bot.krishna427549.workers.dev/ask"
    private const val GOOGLE_OPENAI_BASE = "https://generativelanguage.googleapis.com/v1beta/openai"
    private const val CURRENT_GOOGLE_MODEL = "gemini-3.8-flash"

    /** True for Google's OpenAI-compatible endpoint regardless of trailing slash. */
    private fun isGoogleBase(baseUrl: String): Boolean =
        baseUrl.trimEnd('/').startsWith(GOOGLE_OPENAI_BASE)

    internal fun resolveModel(baseUrl: String): String =
        if (isGoogleBase(baseUrl)) CURRENT_GOOGLE_MODEL else ""

    private fun currentGoogleModel(baseUrl: String, model: String): String {
        if (!isGoogleBase(baseUrl)) return model
        val slug = model.removePrefix("models/")
        return if (slug.startsWith("gemini-1.") || slug.startsWith("gemini-2.")) CURRENT_GOOGLE_MODEL else model
    }

    /**
     * Returns (baseUrl, model, apiKey) if the user explicitly configured a provider key,
     * or null when the built-in OmniShizuku Cloudflare AI should be used as default.
     */
    fun resolveUserProvider(fallbackApiKey: String = ""): Triple<String, String, String>? {
        val active = AiProviderRepository.getActive()
        val baseUrl = active?.baseUrl?.takeIf { it.isNotBlank() }
            ?: ModuleSettings.getComputAiBaseUrl()
        val model = active?.model?.takeIf { it.isNotBlank() }?.let { currentGoogleModel(baseUrl, it) }
            ?: resolveModel(baseUrl)
        val resolvedKey = active?.let { p -> AiProviderRepository.getKey(p.id).takeIf { it.isNotBlank() } }
            ?: fallbackApiKey.takeIf { it.isNotBlank() }
            ?: ""
        if (baseUrl.isBlank() || model.isBlank() || resolvedKey.isBlank()) return null
        return Triple(baseUrl, model, resolvedKey)
    }

    fun activeProviderLabel(): String {
        val active = AiProviderRepository.getActive()
        val hasKey = active?.let { AiProviderRepository.getKey(it.id).isNotBlank() } == true
        return if (active != null && hasKey && active.model.isNotBlank()) {
            "${active.name} (${active.model})"
        } else {
            "OmniShizuku Cloudflare AI (Default)"
        }
    }

    suspend fun queryCloudflareWorker(
        question: String,
        deviceInfo: String = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
    ): Result<Pair<String, String?>> = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        repeat(2) { attempt ->
            val attemptResult = runCatching {
                val conn = (URL(CLOUDFLARE_AI_ENDPOINT).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10_000
                    readTimeout = 25_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "OmniShizuku-Android")
                }
                try {
                    val payload = JSONObject().apply {
                        put("question", question)
                        put("prompt", question)
                        put("deviceInfo", deviceInfo)
                    }
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(payload.toString())
                    }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = if (stream != null) {
                        val decoder = Charsets.UTF_8.newDecoder()
                            .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
                            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE)
                        BufferedReader(InputStreamReader(stream, decoder)).use { it.readText() }
                    } else ""
                    val trimmed = body.trim()
                    if (!trimmed.startsWith("{")) {
                        throw IllegalStateException("Cloudflare AI returned HTTP $code")
                    }
                    val json = JSONObject(trimmed)
                    if (code !in 200..299 || !json.optBoolean("ok", false)) {
                        throw IllegalStateException(json.optString("error", "Request failed ($code)"))
                    }
                    val cmd = if (json.isNull("command")) null else json.optString("command").takeIf { it.isNotBlank() }
                    json.optString("reply", "") to cmd
                } finally {
                    runCatching { conn.disconnect() }
                }
            }
            if (attemptResult.isSuccess) return@withContext attemptResult
            lastError = attemptResult.exceptionOrNull()
            if (attempt == 0) {
                kotlinx.coroutines.delay(600)
            }
        }
        Result.failure(lastError ?: IllegalStateException("Cloudflare AI request failed"))
    }

    private fun offlineExplainFallback(
        contextStr: String,
        inputDetail: String,
        trimmedLog: String,
        errorMsg: String
    ): String {
        val lower = trimmedLog.lowercase()
        val isSuccessContext = "succeeded" in contextStr.lowercase() || "success" in contextStr.lowercase()
        val hints = if (isSuccessContext) {
            listOf("• **Operation completed successfully** — no error detected in the log.")
        } else {
            buildList {
                if ("permission denied" in lower || "securityexception" in lower || "requires android.permission" in lower) {
                    add("• **Permission / Security error**: Ensure Shizuku is running, authorized for OmniShizuku, and the required runtime/ADB permission is granted.")
                }
                if ("binder" in lower && ("dead" in lower || "null" in lower || "not running" in lower)) {
                    add("• **Shizuku Binder disconnected**: Restart Shizuku (Wireless ADB or Root) from the Home tab and retry.")
                }
                if ("install_failed" in lower || "failed to install" in lower) {
                    add("• **APK/Package install failure**: Check if an incompatible signature, lower versionCode (downgrade), or missing ABI is blocking installation.")
                }
                if ("delete_failed" in lower || ("uninstall" in lower && "fail" in lower)) {
                    add("• **Uninstall blocked**: Protected system/device-admin packages cannot be removed without disabling Device Admin or using Canta/System App mode.")
                }
                if (("module.prop" in lower && ("not found" in lower || "missing" in lower || "invalid" in lower || "error" in lower || "fail" in lower)) ||
                    ("zip" in lower && ("invalid" in lower || "corrupt" in lower || "not found" in lower))
                ) {
                    add("• **Module archive error**: Verify the ZIP contains a valid `module.prop` at its root and is not corrupted.")
                }
                if ("timeout" in lower || "timed out" in lower) {
                    add("• **Operation timed out**: The shell command or network call exceeded the timeout; check connectivity or retry.")
                }
                if ("unsatisfiedlinkerror" in lower || "classnotfoundexception" in lower || "nosuchmethoderror" in lower) {
                    add("• **Compatibility / API mismatch**: The binary or hidden API call is incompatible with this Android version or ABI.")
                }
            }
        }
        return buildString {
            appendLine("⚠️ **Cloudflare AI server returned an error** ($errorMsg).")
            appendLine("Here is an offline log diagnosis for **$contextStr** ($inputDetail):")
            appendLine()
            if (hints.isNotEmpty()) {
                hints.forEach { appendLine(it) }
            } else {
                val tailLines = trimmedLog.lines().filter { it.isNotBlank() }.takeLast(6)
                appendLine("• Last log lines:")
                tailLines.forEach { appendLine("  `$it`") }
            }
            appendLine()
            append("Tip: Add your own Gemini / OpenAI / OpenRouter API key in **Settings → AI Providers** for full cloud AI analysis while the Cloudflare worker is offline.")
        }
    }

    suspend fun explainFailure(
        contextStr: String,
        inputDetail: String,
        outputLog: String,
        apiKey: String = ""
    ): String = withContext(Dispatchers.IO) {
        val currentLocale = java.util.Locale.getDefault()
        val recentHistory = AiChatHistoryStore.recentContextSummary(maxTurns = 4)
        val trimmedLog = outputLog.trim().takeLast(6000)
        val prompt = buildString {
            appendLine("CRITICAL: Write the explanation in ${currentLocale.getDisplayName(java.util.Locale.ENGLISH)} (locale: ${currentLocale.toLanguageTag()}).")
            appendLine("Context: $contextStr")
            appendLine("Target / Action: $inputDetail")
            if (recentHistory.isNotBlank()) {
                appendLine("\nRecent local chat context:")
                appendLine(recentHistory)
            }
            appendLine("\nFull Console Log:")
            appendLine(trimmedLog.ifBlank { "(empty console log)" })
            appendLine("\nExplain clearly what happened or what the error is, why it happened, and how to fix it.")
        }

        val userProvider = resolveUserProvider(apiKey)
        val reply = if (userProvider != null) {
            val (baseUrl, model, resolvedKey) = userProvider
            AiClient.chatCompletion(
                baseUrl = baseUrl,
                apiKey = resolvedKey,
                model = model,
                systemPrompt = null,
                userPrompt = prompt
            ).getOrElse {
                queryCloudflareWorker(prompt).map { it.first }.getOrElse { cfErr ->
                    "Failed to reach AI provider: ${cfErr.message ?: "Connection error."}"
                }
            }
        } else {
            queryCloudflareWorker(prompt).map { (text, cmd) ->
                if (!cmd.isNullOrBlank()) "$text\n\nSuggested command:\n$cmd" else text
            }.getOrElse { e ->
                offlineExplainFallback(
                    contextStr = contextStr,
                    inputDetail = inputDetail,
                    trimmedLog = trimmedLog,
                    errorMsg = e.message ?: "Connection error."
                )
            }
        }

        AiChatHistoryStore.append(LocalAiChatMessage(role = "user", text = "Explain log ($inputDetail)"))
        AiChatHistoryStore.append(LocalAiChatMessage(role = "assistant", text = reply))
        reply
    }

    suspend fun generateCommand(
        prompt: String,
        apiKey: String = "",
    ): Result<String> = withContext(Dispatchers.IO) {
        val requestPrompt = "You are a shell command assistant for an Android device.\n" +
                "This shell is the device's privileged shell served by OmniShizuku; it runs Android's toybox " +
                "with commands such as pm, am, dumpsys, settings, cmd, service, getprop, toybox, run-as and standard " +
                "text utilities. Linux-host commands like apt, dpkg, systemctl, journalctl, ifconfig, iptables are " +
                "NOT available and must never be used.\n" +
                "Generate a single shell command that fulfills the user's request on this Android device. " +
                "If the request is about apps, prefer pm/am/dumpsys. If it is about device state, prefer " +
                "dumpsys/settings/getprop.\n" +
                "CRITICAL: Return ONLY the raw shell command, without any markdown formatting (do not wrap in ``` or `), " +
                "explanations, or trailing text. The output should be directly executable in a shell.\n\n" +
                "Prompt: $prompt"

        val userProvider = resolveUserProvider(apiKey)
        if (userProvider != null) {
            val (baseUrl, model, resolvedKey) = userProvider
            return@withContext AiClient.chatCompletion(
                baseUrl = baseUrl,
                apiKey = resolvedKey,
                model = model,
                systemPrompt = null,
                userPrompt = requestPrompt
            ).map { CommandSanitizer.sanitize(it) }
        }

        return@withContext queryCloudflareWorker(requestPrompt).map { (reply, cmd) ->
            CommandSanitizer.sanitize(cmd?.takeIf { it.isNotBlank() } ?: reply)
        }
    }
}
