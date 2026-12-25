package moe.shizuku.manager.labs.assistant

import android.content.Context
import android.os.Build
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.java.GenerativeModelFutures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Engine A — On-device Gemini Nano via Android ML Kit GenAI Prompt API.
 * Checks device & AICore availability before initialization and handles unsupported devices gracefully.
 */
class GeminiNanoAssistantEngine(
    private val context: Context
) {
    private val mutex = Mutex()

    @Volatile
    private var generativeModel: GenerativeModel? = null

    @Volatile
    private var modelFutures: GenerativeModelFutures? = null

    @Volatile
    var lastStatus: GeminiNanoStatus = GeminiNanoStatus.CHECKING
        private set

    @Volatile
    var lastDetail: String? = null
        private set

    fun isDevicePotentiallySupported(): Boolean = Build.VERSION.SDK_INT >= 34

    suspend fun checkAvailability(): GeminiNanoStatus = withContext(Dispatchers.IO) {
        if (!isDevicePotentiallySupported()) {
            lastStatus = GeminiNanoStatus.UNAVAILABLE
            lastDetail = "Requires Android 14+ (API 34) with Google AICore"
            return@withContext lastStatus
        }

        mutex.withLock {
            try {
                val futures = ensureClientLocked()
                val status = withTimeoutOrNull(8_000L) {
                    futures.checkStatus().await()
                }
                lastStatus = when (status) {
                    FeatureStatus.AVAILABLE -> {
                        lastDetail = "Gemini Nano ready on device"
                        GeminiNanoStatus.AVAILABLE
                    }
                    FeatureStatus.DOWNLOADABLE -> {
                        lastDetail = "Available via Android AICore system service"
                        GeminiNanoStatus.DOWNLOADABLE
                    }
                    FeatureStatus.DOWNLOADING -> {
                        lastDetail = "AICore is downloading Gemini Nano"
                        GeminiNanoStatus.DOWNLOADING
                    }
                    else -> {
                        lastDetail = "Gemini Nano is not supported on this device"
                        GeminiNanoStatus.UNAVAILABLE
                    }
                }
            } catch (t: Throwable) {
                lastStatus = GeminiNanoStatus.UNAVAILABLE
                lastDetail = t.message?.take(120) ?: "AICore unavailable on this device"
            }
            lastStatus
        }
    }

    /**
     * Ranks settings using on-device Gemini Nano.
     * Returns an empty list if Gemini Nano is unavailable, fails, or returns no valid catalog IDs,
     * allowing the coordinator to fall back cleanly to EmbeddingGemma or Keyword Search.
     */
    suspend fun search(
        query: String,
        entries: List<AssistantSettingEntry>,
        maxResults: Int = 8
    ): List<AssistantSearchResult> = withContext(Dispatchers.IO) {
        if (query.isBlank() || entries.isEmpty()) return@withContext emptyList()
        if (lastStatus != GeminiNanoStatus.AVAILABLE) {
            if (checkAvailability() != GeminiNanoStatus.AVAILABLE) {
                return@withContext emptyList()
            }
        }

        val entryById = entries.associateBy { it.id }
        val prompt = buildRankingPrompt(query, entries, maxResults)

        val responseText = mutex.withLock {
            try {
                val futures = ensureClientLocked()
                val request = GenerateContentRequest.builder(TextPart(prompt)).apply {
                    temperature = 0.2f
                    maxOutputTokens = 192
                }.build()

                val response = withTimeoutOrNull(15_000L) {
                    futures.generateContent(request).await()
                } ?: return@withLock null

                response.candidates.firstOrNull()?.text?.trim()
            } catch (_: Throwable) {
                null
            }
        } ?: return@withContext emptyList()

        parseRankedIds(responseText, entryById, maxResults)
    }

    private fun ensureClientLocked(): GenerativeModelFutures {
        val existing = modelFutures
        if (existing != null) return existing
        runCatching {
            com.google.mlkit.common.sdkinternal.MlKitContext.initializeIfNeeded(context.applicationContext)
        }
        val model = Generation.getClient()
        generativeModel = model
        return GenerativeModelFutures.from(model).also { modelFutures = it }
    }

    private fun buildRankingPrompt(
        query: String,
        entries: List<AssistantSettingEntry>,
        maxResults: Int
    ): String {
        val catalogLines = entries.joinToString("\n") { entry ->
            val kw = entry.keywords.take(5).joinToString(",")
            "${entry.id}|${entry.title}|${entry.category.displayName}|$kw"
        }
        return """
You are the OmniShizuku Settings Assistant.
Given the user query, pick up to $maxResults matching setting IDs from the catalog below, ordered from best match to weakest match.
Reply ONLY with matching IDs, one per line, using exact IDs from the catalog. If nothing matches, reply NONE.

Query: $query

Catalog (id|title|category|keywords):
$catalogLines
        """.trimIndent()
    }

    internal fun parseRankedIds(
        reply: String,
        entryById: Map<String, AssistantSettingEntry>,
        maxResults: Int
    ): List<AssistantSearchResult> {
        if (reply.isBlank() || reply.equals("NONE", ignoreCase = true)) {
            return emptyList()
        }
        val seen = LinkedHashSet<String>()
        val results = ArrayList<AssistantSearchResult>()
        val lines = reply.lines()

        for (rawLine in lines) {
            val cleaned = rawLine
                .trim()
                .removePrefix("-")
                .removePrefix("*")
                .replace(Regex("^\\d+[.)]\\s*"), "")
                .substringBefore("|")
                .substringBefore(" ")
                .trim('`', '"', '\'', ' ')
            if (cleaned.isEmpty() || !seen.add(cleaned)) continue
            val entry = entryById[cleaned] ?: continue
            val rankScore = (1.0f - (results.size * 0.08f)).coerceAtLeast(0.35f)
            results.add(
                AssistantSearchResult(
                    entry = entry,
                    score = rankScore,
                    engine = ActiveSearchEngine.GEMINI_NANO,
                    matchedReason = "Gemini Nano intent match"
                )
            )
            if (results.size >= maxResults) break
        }
        return results
    }

    fun close() {
        runCatching { generativeModel?.close() }
        generativeModel = null
        modelFutures = null
    }
}
