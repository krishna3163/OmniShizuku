package moe.shizuku.manager.search.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

class KeywordSearchEngine : AiSearchEngine {
    override val engineType = SearchEngineType.KEYWORD
    override val isAvailable = true
    override val downloadStatus: StateFlow<DownloadStatus> = MutableStateFlow(DownloadStatus.DOWNLOADED)
    override val downloadProgress: StateFlow<Float> = MutableStateFlow(1f)
    private val whitespaceRegex by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("\\s+") }

    override suspend fun initialize(): Boolean = true

    override suspend fun downloadModel(onProgress: (Float) -> Unit): Boolean = true

    override suspend fun search(
        query: String,
        items: List<SearchableItem>,
        maxResults: Int
    ): List<SearchResult> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            return items.take(maxResults).map { SearchResult(it, 1f, emptyList()) }
        }
        val words = q.split(whitespaceRegex).filter { it.length >= 2 }.ifEmpty { if (q.isNotEmpty()) listOf(q) else emptyList() }

        return items.mapNotNull { item ->
            val matchedFields = mutableListOf<String>()
            var score = 0f

            val titleLower = item.title.lowercase(Locale.ROOT)
            val descLower = item.description.lowercase(Locale.ROOT)

            if (titleLower.contains(q)) {
                score += 10f
                matchedFields.add("title")
            }
            if (descLower.contains(q)) {
                score += 5f
                matchedFields.add("description")
            }
            item.keywords.forEach { kw ->
                val kwLower = kw.lowercase(Locale.ROOT)
                if (kwLower.contains(q) || words.any { it == kwLower }) {
                    score += 3f
                    matchedFields.add("keyword:$kw")
                }
            }
            item.naturalLanguageQueries.forEach { nlq ->
                if (nlq.lowercase(Locale.ROOT).contains(q)) {
                    score += 2f
                    matchedFields.add("nlq:$nlq")
                }
            }
            val exactPhraseMatched = titleLower.contains(q) || descLower.contains(q)
            if (words.isNotEmpty() && !exactPhraseMatched) {
                val wordHits = words.count { w ->
                    titleLower.contains(w) || descLower.contains(w) || item.keywords.any { it.lowercase(Locale.ROOT).contains(w) }
                }
                if (wordHits > 0) {
                    score += wordHits * 1.5f
                }
            }
            if (item.category.name.lowercase(Locale.ROOT).contains(q)) {
                score += 1f
                matchedFields.add("category")
            }

            if (score > 0f) {
                SearchResult(item, score, matchedFields.distinct())
            } else {
                null
            }
        }.sortedByDescending { it.score }.take(maxResults)
    }

    override fun cancelDownload() {}
}
