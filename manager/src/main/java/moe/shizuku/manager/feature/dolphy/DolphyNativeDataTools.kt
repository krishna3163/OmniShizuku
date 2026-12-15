package moe.shizuku.manager.feature.dolphy

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class DolphyNfcCard(
    val id: String,
    val name: String,
    val category: String,
    val standard: String = "",
    val freq: String = "",
    val memory: String = "",
    val security: String = "",
    val atqa: String = "",
    val sak: String = "",
    val aid: String = "",
    val notes: String = ""
)

@Serializable
private data class DolphyNfcCardFile(
    val version: Int = 1,
    val note: String = "",
    val cards: List<DolphyNfcCard> = emptyList()
)

object DolphyNfcCardCatalog {
    private const val ASSET_PATH = "dolphy/nfc/cards.json"
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cache: List<DolphyNfcCard>? = null

    fun all(context: Context): List<DolphyNfcCard> {
        cache?.let { return it }
        val loaded = runCatching {
            context.assets.open(ASSET_PATH).bufferedReader().use {
                json.decodeFromString<DolphyNfcCardFile>(it.readText()).cards
            }
        }.getOrDefault(emptyList())
        cache = loaded
        return loaded
    }

    fun categories(context: Context): List<String> =
        all(context).map { it.category }.distinct().sorted()

    fun search(context: Context, query: String, category: String? = null): List<DolphyNfcCard> {
        val q = query.trim().lowercase()
        return all(context).filter { card ->
            val catMatch = category == null || card.category == category
            catMatch && (q.isEmpty() || listOf(
                card.name, card.category, card.standard, card.security,
                card.notes, card.atqa, card.sak, card.aid, card.memory
            ).any { it.lowercase().contains(q) })
        }
    }
}

object DolphyOuiLookup {
    private const val ASSET_PATH = "dolphy/oui/manufacturers.json"

    @Volatile
    private var mapCache: Map<String, String>? = null

    fun lookup(context: Context, macOrOui: String): String? {
        val normalized = macOrOui.uppercase().replace("-", ":").take(8)
        if (normalized.length < 8) return null
        val map = mapCache ?: load(context).also { mapCache = it }
        return map[normalized]
    }

    private fun load(context: Context): Map<String, String> = runCatching {
        val raw = context.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
        val obj = org.json.JSONObject(raw)
        buildMap {
            obj.keys().forEach { k -> put(k.uppercase(), obj.optString(k)) }
        }
    }.getOrDefault(emptyMap())
}

data class DolphyWordlistInfo(
    val id: String,
    val name: String,
    val isBundledAsset: Boolean,
    val pathOrAsset: String,
    val sizeBytes: Long,
    val sha256: String? = null
)

data class WordlistPageResult(
    val lines: List<String>,
    val totalScanned: Int,
    val hasMore: Boolean
)

object DolphyWordlistManager {
    private const val BUNDLED_DIR = "dolphy/wordlists"

    fun userWordlistsDir(context: Context): File =
        File(context.filesDir, "dolphy/wordlists").apply { mkdirs() }

    fun listWordlists(context: Context): List<DolphyWordlistInfo> {
        val bundled = listOf("common.txt", "router_defaults.txt").mapNotNull { file ->
            runCatching {
                val bytes = context.assets.open("$BUNDLED_DIR/$file").use { it.readBytes() }
                DolphyWordlistInfo(
                    id = "bundled_$file",
                    name = file,
                    isBundledAsset = true,
                    pathOrAsset = "$BUNDLED_DIR/$file",
                    sizeBytes = bytes.size.toLong(),
                    sha256 = DolphyPluginManifestParser.computeSha256(bytes)
                )
            }.getOrNull()
        }
        val custom = userWordlistsDir(context).listFiles()
            ?.filter { it.isFile }
            ?.sortedBy { it.name }
            ?.map { f ->
                DolphyWordlistInfo(
                    id = "custom_${f.name}",
                    name = f.name,
                    isBundledAsset = false,
                    pathOrAsset = f.absolutePath,
                    sizeBytes = f.length()
                )
            } ?: emptyList()
        return bundled + custom
    }

    /**
     * Streams wordlist line-by-line so large files never load into RAM.
     */
    fun readPage(
        context: Context,
        info: DolphyWordlistInfo,
        offset: Int = 0,
        limit: Int = 100,
        query: String = ""
    ): WordlistPageResult {
        val q = query.trim().lowercase()
        val matched = mutableListOf<String>()
        var totalMatched = 0
        var hasMore = false

        val reader = if (info.isBundledAsset) {
            BufferedReader(InputStreamReader(context.assets.open(info.pathOrAsset)))
        } else {
            File(info.pathOrAsset).bufferedReader()
        }

        reader.use { br ->
            var line: String? = br.readLine()
            while (line != null) {
                val trimmed = line.trim()
                if (trimmed.isNotEmpty() && (q.isEmpty() || trimmed.lowercase().contains(q))) {
                    if (totalMatched >= offset && matched.size < limit) {
                        matched += trimmed
                    } else if (totalMatched >= offset + limit) {
                        hasMore = true
                        break
                    }
                    totalMatched++
                }
                line = br.readLine()
            }
        }
        return WordlistPageResult(lines = matched, totalScanned = totalMatched, hasMore = hasMore)
    }

    fun generateNumericPinList(context: Context, digits: Int = 4, fileName: String = "pins_${digits}d.txt"): File {
        val safeDigits = digits.coerceIn(2, 5)
        val maxVal = Math.pow(10.0, safeDigits.toDouble()).toInt().coerceAtMost(20000)
        val out = File(userWordlistsDir(context), fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
        out.bufferedWriter().use { bw ->
            val fmt = "%0${safeDigits}d"
            for (i in 0 until maxVal) {
                bw.write(fmt.format(i))
                bw.newLine()
            }
        }
        return out
    }
}

object DolphyAiModuleGenerator {
    private const val PREFS_NAME = "dolphy_ai_secure_prefs"
    private const val KEY_BASE_URL = "ai_base_url"
    private const val KEY_API_KEY = "ai_api_key"
    private const val KEY_MODEL = "ai_model"

    const val DEFAULT_BASE_URL = "https://openrouter.ai/api/v1"
    const val DEFAULT_MODEL = "meta-llama/llama-3.3-70b-instruct"

    data class AiConfig(
        val baseUrl: String = DEFAULT_BASE_URL,
        val apiKey: String = "",
        val model: String = DEFAULT_MODEL
    ) {
        val isConfigured: Boolean
            get() = baseUrl.isNotBlank() && model.isNotBlank() && (apiKey.isNotBlank() || baseUrl.contains("127.0.0.1") || baseUrl.contains("localhost"))
    }

    private fun securePrefs(context: Context): SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        context.getSharedPreferences(PREFS_NAME + "_fallback", Context.MODE_PRIVATE)
    }

    fun loadConfig(context: Context): AiConfig {
        val p = securePrefs(context)
        return AiConfig(
            baseUrl = p.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL,
            apiKey = p.getString(KEY_API_KEY, "") ?: "",
            model = p.getString(KEY_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL
        )
    }

    fun saveConfig(context: Context, config: AiConfig) {
        securePrefs(context).edit()
            .putString(KEY_BASE_URL, config.baseUrl.trim().trimEnd('/'))
            .putString(KEY_API_KEY, config.apiKey.trim())
            .putString(KEY_MODEL, config.model.trim())
            .apply()
    }

    suspend fun generatePlugin(context: Context, prompt: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = loadConfig(context)
            require(cfg.isConfigured) { "Configure an OpenAI-compatible or local Ollama endpoint first." }
            require(prompt.isNotBlank()) { "Prompt cannot be empty." }

            val json = Json { ignoreUnknownKeys = true }
            val body = buildJsonObject {
                put("model", cfg.model)
                put("temperature", 0.3)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "system")
                        put("content", SYSTEM_PROMPT)
                    })
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", prompt)
                    })
                })
            }.toString()

            val endpoint = cfg.baseUrl.trimEnd('/') + "/chat/completions"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 90_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (cfg.apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${cfg.apiKey}")
                }
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
                if (code !in 200..299) error("HTTP $code: ${raw.take(200)}")
                val root = json.parseToJsonElement(raw).jsonObject
                val content = root["choices"]?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content
                    ?: error("Provider returned empty choices")
                stripCodeFences(content)
            } finally {
                conn.disconnect()
            }
        }
    }

    internal fun stripCodeFences(raw: String): String {
        val trimmed = raw.trim()
        val fence = Regex("```(?:python|py)?\\s*\\n([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        return fence.find(trimmed)?.groupValues?.getOrNull(1)?.trim() ?: trimmed
    }

    private const val SYSTEM_PROMPT =
        "You generate safe OmniShizuku Dolphy .dolphyplugin Python modules. " +
            "Start with __id__, __name__, __version__, __author__, __icon__, __description__, and __permissions__ = [...]. " +
            "Define class CustomPlugin(BasePlugin): with on_plugin_load(self) and get_screen(self, screen_id='main'). " +
            "Output only raw Python code without markdown explanations."
}
