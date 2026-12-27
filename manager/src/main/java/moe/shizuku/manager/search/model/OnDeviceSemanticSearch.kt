package moe.shizuku.manager.search.model

import java.util.Locale
import kotlin.math.sqrt

/**
 * 100% offline semantic search ranker using domain synonym concepts, morphological normalization,
 * intent extraction, and sparse vector cosine similarity. Everything runs locally on-device so
 * queries never leave the phone.
 */
object OnDeviceSemanticSearch {

    private val STOP_WORDS = setOf(
        "a", "an", "and", "are", "as", "at", "be", "but", "by", "can", "do", "does",
        "for", "from", "get", "how", "i", "if", "in", "into", "is", "it", "make", "me",
        "my", "of", "on", "or", "please", "show", "some", "that", "the", "this", "to",
        "want", "what", "where", "which", "with", "would", "you"
    )

    private val CONCEPT_GROUPS: List<Set<String>> = listOf(
        setOf("hide", "dismiss", "suppress", "remove", "disable", "off", "block", "conceal", "invisible"),
        setOf("show", "open", "enable", "view", "launch", "display", "browse", "find", "turn"),
        setOf("upgrade", "update", "version", "changelog", "banner", "release", "new"),
        setOf("plugin", "plugins", "module", "modules", "addon", "extension", "extensions", "store", "companion", "labs", "magisk", "zygisk"),
        setOf("dark", "night", "amoled", "black", "theme", "material", "wallpaper", "color", "dynamic", "palette"),
        setOf("wireless", "wifi", "tcp", "pair", "pairing", "adb", "debugging", "port", "connect"),
        setOf("start", "boot", "autostart", "startup", "splash", "animation", "chime", "launch", "watchdog"),
        setOf("battery", "doze", "enforcedoze", "sleep", "power", "optimize", "optimizer", "caffeinate"),
        setOf("firewall", "network", "internet", "shizuwall", "vpn", "dns", "private"),
        setOf("log", "logs", "logcat", "crash", "bug", "export", "report", "debug", "compute"),
        setOf("dolphy", "bluetooth", "ble", "nfc", "rfid", "ir", "infrared", "remote", "flipper", "qr", "lan"),
        setOf("apk", "install", "installer", "analyzer", "manifest", "dex", "permissions", "inspect", "debloat", "debloater"),
        setOf("nav", "navigation", "bar", "bottom", "tab", "tabs", "swipe", "blur", "customize"),
        setOf("search", "ai", "gemini", "gemma", "keyword", "voice", "semantic"),
        setOf("hidden", "api", "reflection", "explorer", "bypass", "device", "owner", "dhizuku")
    )

    private val WORD_TO_CONCEPT: Map<String, Int> = buildMap {
        CONCEPT_GROUPS.forEachIndexed { idx, words ->
            words.forEach { w -> put(w, idx) }
        }
    }

    private val nonAlnumRegex by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("[^a-z0-9]") }
    private val nonAlnumSplitRegex by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("[^a-z0-9]+") }

    fun normalizeWord(raw: String): String {
        var w = raw.lowercase(Locale.ROOT).replace(nonAlnumRegex, "")
        if (w.length > 4 && w.endsWith("ing")) w = w.dropLast(3)
        else if (w.length > 4 && w.endsWith("ed")) w = w.dropLast(2)
        else if (w.length > 4 && w.endsWith("es")) w = w.dropLast(2)
        else if (w.length > 3 && w.endsWith("s") && !w.endsWith("ss")) w = w.dropLast(1)
        return w
    }

    fun tokenize(text: String, dropStopWords: Boolean = true): List<String> {
        return text.lowercase(Locale.ROOT)
            .split(nonAlnumSplitRegex)
            .map { normalizeWord(it) }
            .filter { it.isNotEmpty() && (!dropStopWords || it !in STOP_WORDS) }
    }

    fun buildSemanticVector(text: String): Map<String, Float> {
        val tokens = tokenize(text, dropStopWords = true)
        if (tokens.isEmpty()) return emptyMap()
        val vec = HashMap<String, Float>()
        for (tok in tokens) {
            vec[tok] = (vec[tok] ?: 0f) + 1.0f
            val conceptIdx = WORD_TO_CONCEPT[tok]
            if (conceptIdx != null) {
                val cKey = "__concept_$conceptIdx"
                vec[cKey] = (vec[cKey] ?: 0f) + 1.4f
            }
            if (tok.length >= 4) {
                for (i in 0..(tok.length - 3)) {
                    val tri = "__tri_${tok.substring(i, i + 3)}"
                    vec[tri] = (vec[tri] ?: 0f) + 0.35f
                }
            }
        }
        return vec
    }

    fun cosineSimilarity(a: Map<String, Float>, b: Map<String, Float>): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        var dot = 0f
        var normA = 0f
        var normB = 0f
        for ((k, va) in a) {
            normA += va * va
            b[k]?.let { vb -> dot += va * vb }
        }
        for (vb in b.values) {
            normB += vb * vb
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-6f) (dot / denom) else 0f
    }

    fun searchSemantic(
        query: String,
        items: List<SearchableItem>,
        maxResults: Int,
        intentBoost: Boolean = false
    ): List<SearchResult> {
        val trimmed = query.trim().lowercase(Locale.ROOT)
        if (trimmed.isEmpty()) {
            return items.take(maxResults).map { SearchResult(it, 1f, emptyList()) }
        }
        val queryVec = buildSemanticVector(trimmed)
        val queryTokens = tokenize(trimmed, dropStopWords = true)
        val hasHideIntent = queryTokens.any {
            it in setOf("hide", "dismiss", "dismis", "suppress", "suppres", "remove", "remov", "disable", "disabl", "off")
        }
        val hasOpenIntent = queryTokens.any {
            it in setOf("open", "show", "enable", "enabl", "view", "launch", "find", "plugin")
        }

        return items.mapNotNull { item ->
            val combinedDoc = buildString {
                append(item.title).append(' ')
                append(item.title).append(' ')
                append(item.description).append(' ')
                append(item.keywords.joinToString(" ")).append(' ')
                append(item.naturalLanguageQueries.joinToString(" ")).append(' ')
                append(item.naturalLanguageQueries.joinToString(" ")).append(' ')
                append(item.category.name)
            }
            val itemVec = buildSemanticVector(combinedDoc)
            val cos = cosineSimilarity(queryVec, itemVec)

            var score = cos * 12f
            val matched = mutableListOf<String>()

            if (item.title.lowercase(Locale.ROOT).contains(trimmed)) {
                score += 8f
                matched.add("title")
            }
            if (item.description.lowercase(Locale.ROOT).contains(trimmed)) {
                score += 4f
                matched.add("description")
            }
            for (nlq in item.naturalLanguageQueries) {
                val nlqLower = nlq.lowercase(Locale.ROOT)
                if (nlqLower.contains(trimmed) || (nlqLower.length >= 3 && trimmed.contains(nlqLower))) {
                    score += 6f
                    matched.add("intent:$nlq")
                }
            }
            if (intentBoost) {
                if (hasHideIntent && item.action is SearchAction.ToggleSetting) {
                    score += 3.5f
                    matched.add("intent:toggle")
                }
                if (hasOpenIntent && (item.action is SearchAction.OpenScreen || item.action is SearchAction.OpenTab)) {
                    score += 1.5f
                }
            }
            if (cos >= 0.18f && matched.isEmpty()) {
                matched.add("semantic")
            }

            if (score >= 1.8f) {
                SearchResult(item, score, matched.distinct())
            } else {
                null
            }
        }.sortedByDescending { it.score }.take(maxResults)
    }
}
