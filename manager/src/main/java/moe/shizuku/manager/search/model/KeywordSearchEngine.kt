package moe.shizuku.manager.search.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class KeywordSearchEngine : AiSearchEngine {
    override val engineType = SearchEngineType.KEYWORD
    override val isAvailable = true
    override val downloadStatus: StateFlow<DownloadStatus> = MutableStateFlow(DownloadStatus.DOWNLOADED)
    override val downloadProgress: StateFlow<Float> = MutableStateFlow(1f)

    override suspend fun initialize(): Boolean = true

    override suspend fun downloadModel(onProgress: (Float) -> Unit): Boolean = true

    override suspend fun search(
        query: String,
        items: List<SearchableItem>,
        maxResults: Int
    ): List<SearchResult> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            return items.take(maxResults).map { SearchResult(it, 1f, listOf()) }
        }

        return items.mapNotNull { item ->
            val matchedFields = mutableListOf<String>()
            var score = 0f
            
            // Title match (highest weight)
            if (item.title.lowercase().contains(q)) {
                score += 10f
                matchedFields.add("title")
            }
            
            // Description match
            if (item.description.lowercase().contains(q)) {
                score += 5f
                matchedFields.add("description")
            }
            
            // Keywords match
            item.keywords.forEach { kw ->
                if (kw.lowercase().contains(q)) {
                    score += 3f
                    matchedFields.add("keyword:$kw")
                }
            }
            
            // Natural language queries match
            item.naturalLanguageQueries.forEach { nlq ->
                if (nlq.lowercase().contains(q)) {
                    score += 2f
                    matchedFields.add("nlq:$nlq")
                }
            }
            
            // Category match
            if (item.category.name.lowercase().contains(q)) {
                score += 1f
                matchedFields.add("category")
            }
            
            if (score > 0f) {
                SearchResult(item, score, matchedFields.distinct())
            } else null
        }.sortedByDescending { it.score }.take(maxResults)
    }

    override fun cancelDownload() {}
}