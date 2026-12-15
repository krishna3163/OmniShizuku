package moe.shizuku.manager.labs.assistant

import java.util.Locale
import kotlin.math.min

/**
 * Engine C — Offline keyword and typo-tolerant search engine.
 * Always available without AI models or internet access.
 */
class KeywordAssistantEngine {

    private val stopWords = setOf(
        "the", "and", "for", "with", "how", "can", "do", "i", "to", "a", "an",
        "is", "are", "in", "on", "of", "my", "me", "where", "what", "which",
        "find", "show", "open", "get", "set", "make", "want", "need", "please",
        "setting", "settings", "option", "options", "app", "omnishizuku"
    )

    private val conceptGroups: List<List<String>> = listOf(
        listOf("dark", "night", "amoled", "oled", "black"),
        listOf("theme", "color", "colour", "palette", "accent", "material", "appearance", "style"),
        listOf("shizuku", "service", "binder", "connection", "starter"),
        listOf("adb", "wireless", "tcp", "5555", "debugging", "debug", "pairing", "usb"),
        listOf("root", "magisk", "kernelsu", "ksu", "su", "superuser", "dfroot"),
        listOf("plugin", "plugins", "extension", "extensions", "addon", "dolphy"),
        listOf("module", "modules", "zip", "script", "scripts"),
        listOf("store", "catalog", "market", "download", "install"),
        listOf("update", "updates", "automatic", "auto", "upgrade", "channel", "beta"),
        listOf("notification", "notifications", "alert", "alerts", "watchdog", "dnd"),
        listOf("battery", "optimization", "optimize", "doze", "power", "charging", "charge"),
        listOf("backup", "restore", "export", "import", "save", "migrate"),
        listOf("storage", "file", "files", "folder", "data", "obb"),
        listOf("developer", "dev", "hidden", "api", "experimental", "stealth"),
        listOf("log", "logs", "logcat", "diagnostic", "diagnostics", "crash", "bug"),
        listOf("firewall", "shizuwall", "network", "internet", "dns", "vpn"),
        listOf("hide", "hiding", "mask", "bypass", "privacy", "conceal")
    )

    private val conceptLookup: Map<String, List<String>> by lazy {
        buildMap {
            for (group in conceptGroups) {
                for (term in group) {
                    put(term, group)
                }
            }
        }
    }

    fun search(
        query: String,
        entries: List<AssistantSettingEntry>,
        maxResults: Int = 20
    ): List<AssistantSearchResult> {
        val normalizedQuery = normalize(query)
        if (normalizedQuery.isBlank() || entries.isEmpty()) return emptyList()

        val rawTokens = tokenize(normalizedQuery)
        val meaningfulTokens = rawTokens.filter { it !in stopWords }.ifEmpty { rawTokens }
        if (meaningfulTokens.isEmpty()) return emptyList()

        val scored = ArrayList<AssistantSearchResult>()

        for (entry in entries) {
            val titleNorm = normalize(entry.title)
            val descNorm = normalize(entry.description)
            val catNorm = normalize(entry.category.displayName)
            val keywordsNorm = entry.keywords.map(::normalize)
            val aliasesNorm = entry.aliases.map(::normalize)
            val troubleNorm = entry.troubleshooting?.let(::normalize).orEmpty()

            var rawScore = 0f
            val reasons = LinkedHashSet<String>()

            // Full-query phrase boosts
            if (titleNorm == normalizedQuery) {
                rawScore += 120f
                reasons.add("Exact title")
            } else if (titleNorm.contains(normalizedQuery)) {
                rawScore += 65f
                reasons.add("Title match")
            }

            if (aliasesNorm.any { it == normalizedQuery }) {
                rawScore += 105f
                reasons.add("Exact phrase")
            } else if (aliasesNorm.any { it.contains(normalizedQuery) || normalizedQuery.contains(it) }) {
                rawScore += 55f
                reasons.add("Intent match")
            }

            if (descNorm.contains(normalizedQuery)) {
                rawScore += 30f
                reasons.add("Description")
            }

            // Token-level & concept-expanded matching
            var matchedTokenCount = 0
            val titleWords = tokenize(titleNorm)
            val keywordWords = keywordsNorm.flatMap(::tokenize)
            val aliasWords = aliasesNorm.flatMap(::tokenize)
            val descWords = tokenize(descNorm)
            val allEntryWords = (titleWords + keywordWords + aliasWords).distinct()

            for (token in meaningfulTokens) {
                var tokenBest = 0f
                val synonyms = findSynonyms(token)

                for (term in synonyms) {
                    val isDirect = term == token
                    val weightMultiplier = if (isDirect) 1.0f else 0.72f

                    when {
                        titleWords.any { it == term } -> {
                            tokenBest = maxOf(tokenBest, 36f * weightMultiplier)
                            reasons.add("Title")
                        }
                        titleWords.any { it.startsWith(term) } -> {
                            tokenBest = maxOf(tokenBest, 26f * weightMultiplier)
                            reasons.add("Title prefix")
                        }
                        keywordWords.any { it == term } -> {
                            tokenBest = maxOf(tokenBest, 30f * weightMultiplier)
                            reasons.add("Keyword")
                        }
                        keywordWords.any { it.contains(term) } -> {
                            tokenBest = maxOf(tokenBest, 20f * weightMultiplier)
                            reasons.add("Keyword")
                        }
                        aliasWords.any { it == term } -> {
                            tokenBest = maxOf(tokenBest, 26f * weightMultiplier)
                            reasons.add("Alias")
                        }
                        catNorm.contains(term) -> {
                            tokenBest = maxOf(tokenBest, 22f * weightMultiplier)
                            reasons.add("Category")
                        }
                        descWords.any { it == term || it.startsWith(term) } -> {
                            tokenBest = maxOf(tokenBest, 16f * weightMultiplier)
                            reasons.add("Description")
                        }
                        troubleNorm.contains(term) -> {
                            tokenBest = maxOf(tokenBest, 8f * weightMultiplier)
                        }
                    }
                }

                // Typo-tolerant fuzzy match if exact/prefix didn't hit
                if (tokenBest == 0f && token.length >= 4) {
                    val maxDist = if (token.length >= 7) 2 else 1
                    val fuzzyHit = allEntryWords.any { candidate ->
                        candidate.length >= 4 && damerauLevenshtein(token, candidate) <= maxDist
                    }
                    if (fuzzyHit) {
                        tokenBest = 14f
                        reasons.add("Fuzzy match")
                    }
                }

                if (tokenBest > 0f) {
                    matchedTokenCount++
                    rawScore += tokenBest
                }
            }

            if (rawScore <= 0f) continue

            // Multi-token coverage bonus so entries matching all query words rank highest
            val coverage = matchedTokenCount.toFloat() / meaningfulTokens.size.toFloat()
            rawScore *= (0.6f + 0.4f * coverage)

            // Normalize to 0.0..1.0 for UI relevance display
            val normalizedScore = (rawScore / (meaningfulTokens.size * 36f + 40f)).coerceIn(0.05f, 1.0f)

            scored.add(
                AssistantSearchResult(
                    entry = entry,
                    score = normalizedScore,
                    engine = ActiveSearchEngine.KEYWORD,
                    matchedReason = reasons.take(2).joinToString(" • ").ifBlank { null }
                )
            )
        }

        return scored
            .sortedWith(compareByDescending<AssistantSearchResult> { it.score }.thenBy { it.entry.title })
            .take(maxResults)
    }

    private fun findSynonyms(token: String): List<String> {
        val group = conceptLookup[token]
            ?: if (token.endsWith("s") && token.length > 3) conceptLookup[token.dropLast(1)] else null
        return if (group != null) {
            (listOf(token) + group).distinct()
        } else {
            listOf(token)
        }
    }

    internal fun normalize(text: String): String =
        text.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun tokenize(normalized: String): List<String> =
        normalized.split(' ').filter { it.isNotBlank() }

    /**
     * Damerau-Levenshtein distance supporting adjacent transpositions (e.g. "shizkuu" -> "shizuku").
     */
    internal fun damerauLevenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j

        for (i in 1..m) {
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, dp[i - 2][j - 2] + cost)
                }
                dp[i][j] = best
            }
        }
        return dp[m][n]
    }
}
