package moe.shizuku.manager.labs.assistant

/**
 * Pure coordination & fallback logic for the 3-engine AI Settings Assistant.
 * Separated from Android UI/ViewModel so fallback priority and ranking can be unit-tested directly.
 */
class AssistantSearchCoordinator(
    private val keywordEngine: KeywordAssistantEngine = KeywordAssistantEngine(),
    private val geminiSearcher: suspend (String, List<AssistantSettingEntry>, Int) -> List<AssistantSearchResult> = { _, _, _ -> emptyList() },
    private val embeddingSearcher: suspend (String, List<AssistantSettingEntry>, Int) -> List<AssistantSearchResult> = { _, _, _ -> emptyList() }
) {
    data class ExecutionReport(
        val results: List<AssistantSearchResult>,
        val activeEngine: ActiveSearchEngine,
        val fallbackNote: String? = null
    )

    fun resolveEffectiveEngine(
        preference: EnginePreference,
        geminiAvailable: Boolean,
        embeddingReady: Boolean
    ): ActiveSearchEngine = when (preference) {
        EnginePreference.KEYWORD_ONLY -> ActiveSearchEngine.KEYWORD
        EnginePreference.GEMINI_NANO -> when {
            geminiAvailable -> ActiveSearchEngine.GEMINI_NANO
            embeddingReady -> ActiveSearchEngine.EMBEDDING_GEMMA
            else -> ActiveSearchEngine.KEYWORD
        }
        EnginePreference.EMBEDDING_GEMMA -> when {
            embeddingReady -> ActiveSearchEngine.EMBEDDING_GEMMA
            else -> ActiveSearchEngine.KEYWORD
        }
        EnginePreference.AUTO -> when {
            geminiAvailable -> ActiveSearchEngine.GEMINI_NANO
            embeddingReady -> ActiveSearchEngine.EMBEDDING_GEMMA
            else -> ActiveSearchEngine.KEYWORD
        }
    }

    suspend fun search(
        query: String,
        entries: List<AssistantSettingEntry>,
        preference: EnginePreference,
        geminiAvailable: Boolean,
        embeddingReady: Boolean,
        maxResults: Int = 16
    ): ExecutionReport {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || entries.isEmpty()) {
            return ExecutionReport(
                results = emptyList(),
                activeEngine = resolveEffectiveEngine(preference, geminiAvailable, embeddingReady)
            )
        }

        // 1. Try Gemini Nano when allowed and available
        if ((preference == EnginePreference.AUTO || preference == EnginePreference.GEMINI_NANO) && geminiAvailable) {
            val geminiHits = runCatching { geminiSearcher(trimmed, entries, maxResults) }.getOrDefault(emptyList())
            if (geminiHits.isNotEmpty()) {
                val keywordSupplement = keywordEngine.search(trimmed, entries, maxResults)
                val merged = mergeUnique(geminiHits, keywordSupplement, maxResults)
                return ExecutionReport(
                    results = merged,
                    activeEngine = ActiveSearchEngine.GEMINI_NANO
                )
            }
        }

        // 2. Try EmbeddingGemma 270M when allowed and ready
        val allowsEmbedding = preference == EnginePreference.AUTO ||
            preference == EnginePreference.EMBEDDING_GEMMA ||
            preference == EnginePreference.GEMINI_NANO
        if (allowsEmbedding && embeddingReady) {
            val embeddingHits = runCatching { embeddingSearcher(trimmed, entries, maxResults) }.getOrDefault(emptyList())
            if (embeddingHits.isNotEmpty()) {
                val keywordHits = keywordEngine.search(trimmed, entries, maxResults)
                val merged = mergeUnique(embeddingHits, keywordHits, maxResults)
                val note = if (preference == EnginePreference.GEMINI_NANO && !geminiAvailable) {
                    "Gemini Nano unavailable on this device; using EmbeddingGemma 270M."
                } else null
                return ExecutionReport(
                    results = merged,
                    activeEngine = ActiveSearchEngine.EMBEDDING_GEMMA,
                    fallbackNote = note
                )
            }
        }

        // 3. Always fall back to Keyword Search
        val keywordHits = keywordEngine.search(trimmed, entries, maxResults)
        val note = when {
            preference == EnginePreference.GEMINI_NANO && !geminiAvailable ->
                "Gemini Nano unavailable; using offline Keyword Search."
            preference == EnginePreference.GEMINI_NANO ->
                "Gemini Nano fell back to offline Keyword Search."
            preference == EnginePreference.EMBEDDING_GEMMA && !embeddingReady ->
                "EmbeddingGemma not installed; using offline Keyword Search."
            preference == EnginePreference.EMBEDDING_GEMMA ->
                "EmbeddingGemma fell back to offline Keyword Search."
            else -> null
        }
        return ExecutionReport(
            results = keywordHits,
            activeEngine = ActiveSearchEngine.KEYWORD,
            fallbackNote = note
        )
    }

    private fun mergeUnique(
        primary: List<AssistantSearchResult>,
        secondary: List<AssistantSearchResult>,
        maxResults: Int
    ): List<AssistantSearchResult> {
        val seen = HashSet<String>(primary.size)
        val combined = ArrayList<AssistantSearchResult>(maxResults)
        for (item in primary) {
            if (seen.add(item.entry.id)) {
                combined.add(item)
                if (combined.size >= maxResults) return combined
            }
        }
        for (item in secondary) {
            if (seen.add(item.entry.id)) {
                combined.add(item)
                if (combined.size >= maxResults) return combined
            }
        }
        return combined
    }
}
