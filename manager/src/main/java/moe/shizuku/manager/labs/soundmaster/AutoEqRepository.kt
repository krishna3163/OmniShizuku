package moe.shizuku.manager.labs.soundmaster

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class AutoEqIndexEntry(
    val id: String,
    val name: String,
    val source: String,
    val relativeDir: String
)

object AutoEqRepository {
    const val ATTRIBUTION_TEXT =
        "AutoEQ Preset Store powered by krishna3163/AutoEq (based on jaakkopasanen/AutoEq, MIT License)."
    const val REPO_RAW_BASE =
        "https://raw.githubusercontent.com/krishna3163/AutoEq/master/results"
    private const val INDEX_URL = "$REPO_RAW_BASE/INDEX.md"
    private val INDEX_LINE_REGEX = Regex("""^-\s+\[(.+?)\]\(\./([^)]+)\)\s+by\s+(.+)$""")

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val OFFLINE_PROFILES: List<AutoEqTarget> = listOf(
        profile("sony_wh1000xm5", "WH-1000XM5", "Sony", "oratory1990 Harman", -6.1f, listOf(
            band(0, 105f, -5.2f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 210f, -3.4f, 1.2f),
            band(2, 1300f, 2.8f, 1.8f),
            band(3, 3100f, 4.9f, 2.1f),
            band(4, 6200f, -2.5f, 3.0f),
            band(5, 10000f, 3.2f, 0.71f, BiquadFilterType.HIGH_SHELF)
        )),
        profile("sony_wh1000xm4", "WH-1000XM4", "Sony", "oratory1990 Harman", -6.4f, listOf(
            band(0, 105f, -5.8f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 240f, -3.1f, 1.4f),
            band(2, 1600f, 2.5f, 2.0f),
            band(3, 3400f, 5.2f, 2.4f),
            band(4, 8000f, 2.1f, 0.71f, BiquadFilterType.HIGH_SHELF)
        )),
        profile("sony_wf1000xm5", "WF-1000XM5", "Sony", "Crinacle Harman IE", -4.2f, listOf(
            band(0, 80f, -2.0f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 250f, -1.8f, 1.4f),
            band(2, 2800f, 3.6f, 1.9f),
            band(3, 6000f, 2.4f, 2.5f)
        )),
        profile("airpods_pro_2", "AirPods Pro 2", "Apple", "oratory1990 Harman IE", -3.8f, listOf(
            band(0, 60f, 1.5f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 220f, -1.4f, 1.5f),
            band(2, 2900f, 2.4f, 2.2f),
            band(3, 5600f, -2.2f, 3.4f),
            band(4, 9500f, 2.8f, 0.71f, BiquadFilterType.HIGH_SHELF)
        )),
        profile("airpods_max", "AirPods Max", "Apple", "oratory1990 Harman", -5.4f, listOf(
            band(0, 105f, -1.5f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 450f, -1.8f, 1.6f),
            band(2, 2800f, 4.8f, 2.0f),
            band(3, 6300f, -3.1f, 3.2f)
        )),
        profile("hd650", "HD 650", "Sennheiser", "oratory1990 Harman", -6.2f, listOf(
            band(0, 105f, 5.5f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 230f, -1.8f, 1.1f),
            band(2, 3400f, -1.5f, 2.4f),
            band(3, 5400f, 2.6f, 2.8f),
            band(4, 10000f, 2.0f, 0.71f, BiquadFilterType.HIGH_SHELF)
        )),
        profile("hd600", "HD 600", "Sennheiser", "oratory1990 Harman", -6.5f, listOf(
            band(0, 105f, 6.0f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 200f, -1.2f, 1.2f),
            band(2, 3300f, -2.1f, 2.6f),
            band(3, 10000f, 2.2f, 0.71f, BiquadFilterType.HIGH_SHELF)
        )),
        profile("hd560s", "HD 560S", "Sennheiser", "oratory1990 Harman", -4.8f, listOf(
            band(0, 105f, 4.2f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 1400f, 1.4f, 1.8f),
            band(2, 4600f, -3.1f, 3.0f),
            band(3, 8500f, -1.8f, 2.5f)
        )),
        profile("momentum_4", "Momentum 4 Wireless", "Sennheiser", "SoundGuys / AutoEQ", -5.5f, listOf(
            band(0, 95f, -4.5f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 230f, -2.5f, 1.3f),
            band(2, 2600f, 3.4f, 1.9f),
            band(3, 6200f, 2.2f, 2.2f)
        )),
        profile("buds2_pro", "Galaxy Buds2 Pro", "Samsung", "Crinacle Harman IE", -3.4f, listOf(
            band(0, 120f, -1.5f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 1800f, 1.4f, 1.6f),
            band(2, 5800f, -3.2f, 3.5f),
            band(3, 8200f, -2.4f, 3.0f)
        )),
        profile("buds3_pro", "Galaxy Buds3 Pro", "Samsung", "Harman IE Target", -3.6f, listOf(
            band(0, 105f, -2.1f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 320f, -1.2f, 1.4f),
            band(2, 2700f, 2.2f, 2.0f),
            band(3, 6500f, -2.5f, 3.2f)
        )),
        profile("moondrop_chu2", "Chu II", "Moondrop", "Crinacle Harman IE", -3.0f, listOf(
            band(0, 105f, -1.0f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 1200f, 1.6f, 1.8f),
            band(2, 4900f, -2.2f, 3.0f),
            band(3, 10000f, 1.8f, 0.71f, BiquadFilterType.HIGH_SHELF)
        )),
        profile("moondrop_blessing3", "Blessing 3", "Moondrop", "Crinacle Harman IE", -4.2f, listOf(
            band(0, 95f, 3.6f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 220f, -1.4f, 1.5f),
            band(2, 3200f, -1.8f, 2.4f),
            band(3, 6800f, -1.6f, 3.0f)
        )),
        profile("truthear_hexa", "HEXA", "Truthear", "Harman IE Target", -4.5f, listOf(
            band(0, 105f, 4.0f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 350f, -1.0f, 1.4f),
            band(2, 3000f, 1.2f, 2.0f),
            band(3, 7500f, -2.4f, 3.2f)
        )),
        profile("ath_m50x", "ATH-M50x", "Audio-Technica", "oratory1990 Harman", -5.2f, listOf(
            band(0, 105f, -2.8f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 310f, 2.4f, 1.5f),
            band(2, 1700f, -1.8f, 1.9f),
            band(3, 4600f, 3.8f, 2.5f),
            band(4, 9200f, -3.2f, 3.4f)
        )),
        profile("dt770_80", "DT 770 Pro (80 Ohm)", "Beyerdynamic", "oratory1990 Harman", -6.0f, listOf(
            band(0, 105f, 2.2f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 210f, -3.6f, 1.4f),
            band(2, 3800f, 4.2f, 2.2f),
            band(3, 8400f, -5.4f, 3.8f)
        )),
        profile("dt990_pro", "DT 990 Pro", "Beyerdynamic", "oratory1990 Harman", -6.8f, listOf(
            band(0, 105f, 5.0f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 180f, -3.2f, 1.2f),
            band(2, 3900f, 3.4f, 2.1f),
            band(3, 8600f, -6.5f, 3.6f)
        )),
        profile("bose_qc_ultra", "QuietComfort Ultra", "Bose", "AutoEQ Harman", -5.1f, listOf(
            band(0, 105f, -3.5f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 250f, -2.2f, 1.4f),
            band(2, 2900f, 3.9f, 2.0f),
            band(3, 6400f, -1.8f, 2.8f)
        )),
        profile("oneplus_buds_pro3", "Buds Pro 3", "OnePlus", "Harman IE Target", -4.0f, listOf(
            band(0, 100f, -2.8f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 260f, -1.5f, 1.5f),
            band(2, 2800f, 3.1f, 2.0f),
            band(3, 7000f, -2.0f, 3.0f)
        )),
        profile("nothing_ear_2024", "Ear (2024)", "Nothing", "Harman IE Target", -3.9f, listOf(
            band(0, 105f, -2.4f, 0.71f, BiquadFilterType.LOW_SHELF),
            band(1, 240f, -1.4f, 1.4f),
            band(2, 3100f, 2.8f, 2.1f),
            band(3, 6500f, -2.2f, 3.1f)
        ))
    )

    fun parseParametricEqText(
        rawText: String,
        modelName: String,
        brand: String = "Imported",
        source: String = "ParametricEQ"
    ): Result<AutoEqTarget> {
        var preamp = 0f
        val bands = mutableListOf<EqBand>()
        val preampRegex = Regex("""Preamp:\s*([-+]?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
        val filterRegex = Regex(
            """Filter\s+\d+:\s*(ON|OFF)\s+(PK|LSC|HSC|LP|HP)\s+Fc\s+(\d+(?:\.\d+)?)\s*Hz\s+Gain\s+([-+]?\d+(?:\.\d+)?)\s*dB\s+Q\s+(\d+(?:\.\d+)?)""",
            RegexOption.IGNORE_CASE
        )

        for (line in rawText.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            preampRegex.find(trimmed)?.let { m ->
                preamp = m.groupValues[1].toFloatOrNull() ?: 0f
                continue
            }
            filterRegex.find(trimmed)?.let { m ->
                val enabled = m.groupValues[1].equals("ON", ignoreCase = true)
                val type = when (m.groupValues[2].uppercase()) {
                    "LSC" -> BiquadFilterType.LOW_SHELF
                    "HSC" -> BiquadFilterType.HIGH_SHELF
                    "LP" -> BiquadFilterType.LOW_PASS
                    "HP" -> BiquadFilterType.HIGH_PASS
                    else -> BiquadFilterType.PEAK
                }
                val freq = m.groupValues[3].toFloatOrNull() ?: 1000f
                val gain = m.groupValues[4].toFloatOrNull() ?: 0f
                val q = m.groupValues[5].toFloatOrNull() ?: 1.41f
                bands += EqBand(
                    index = bands.size,
                    frequencyHz = freq.coerceIn(20f, 20000f),
                    gainDb = gain.coerceIn(-15f, 15f),
                    q = q.coerceIn(0.2f, 12f),
                    filterType = type,
                    enabled = enabled
                )
            }
        }

        if (bands.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid ParametricEQ filter lines found"))
        }
        return Result.success(
            AutoEqTarget(
                id = "custom_${modelName.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                model = modelName.ifBlank { "Custom AutoEQ" },
                brand = brand,
                source = source,
                preampDb = preamp,
                filters = bands,
                isOfflineBuiltIn = false
            )
        )
    }

    /**
     * Explicit user-triggered fetch from jaakkopasanen/AutoEq GitHub repository.
     * Never called automatically in the background.
     */
    suspend fun fetchFromGitHubAutoEq(
        context: Context,
        relativePath: String,
        modelName: String
    ): Result<AutoEqTarget> = withContext(Dispatchers.IO) {
        val cleanPath = relativePath.trim().trimStart('/')
        if (cleanPath.isBlank() || cleanPath.contains("..")) {
            return@withContext Result.failure(IllegalArgumentException("Invalid AutoEQ path"))
        }
        val cacheDir = File(context.filesDir, "autoeq_cache").apply { mkdirs() }
        val cacheKey = cleanPath.replace('/', '_').replace(' ', '_')
        val cacheFile = File(cacheDir, cacheKey)

        if (cacheFile.exists() && cacheFile.length() > 0) {
            val cached = runCatching { cacheFile.readText() }.getOrNull()
            if (!cached.isNullOrBlank()) {
                return@withContext parseParametricEqText(cached, modelName, "AutoEQ", "krishna3163/AutoEq (cached)")
            }
        }

        val encodedPath = cleanPath.split('/').joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }
        val url = "$REPO_RAW_BASE/$encodedPath"
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "OmniShizuku-SoundMaster")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code} from AutoEQ repository")
                }
                val body = resp.body?.string().orEmpty()
                val parsed = parseParametricEqText(body, modelName, "AutoEQ", "krishna3163/AutoEq")
                if (parsed.isSuccess) {
                    cacheFile.writeText(body)
                }
                parsed.getOrThrow()
            }
        }
    }

    fun parseIndexMarkdown(raw: String): List<AutoEqIndexEntry> {
        val entries = ArrayList<AutoEqIndexEntry>(6500)
        val seen = HashSet<String>(6500)
        for (rawLine in raw.lineSequence()) {
            val line = rawLine.trim()
            val match = INDEX_LINE_REGEX.matchEntire(line) ?: continue
            val name = match.groupValues[1].trim()
            val encodedDir = match.groupValues[2].trim().trimEnd('/')
            val source = match.groupValues[3].trim()
            val decodedDir = runCatching {
                URLDecoder.decode(encodedDir.replace("+", "%2B"), "UTF-8")
            }.getOrDefault(encodedDir)
            if (name.isBlank() || decodedDir.isBlank() || decodedDir.contains("..")) continue
            if (!seen.add(decodedDir)) continue
            entries.add(
                AutoEqIndexEntry(
                    id = "idx_${decodedDir.hashCode()}",
                    name = name,
                    source = source,
                    relativeDir = decodedDir
                )
            )
        }
        return entries
    }

    fun hasCachedIndex(context: Context): Boolean {
        val file = File(context.filesDir, "autoeq_cache/INDEX.md")
        return file.isFile && file.length() > 0L
    }

    suspend fun loadOrFetchIndex(
        context: Context,
        forceRefresh: Boolean = false
    ): Result<List<AutoEqIndexEntry>> = withContext(Dispatchers.IO) {
        val cacheDir = File(context.filesDir, "autoeq_cache").apply { mkdirs() }
        val cacheFile = File(cacheDir, "INDEX.md")

        if (!forceRefresh && cacheFile.isFile && cacheFile.length() > 0L) {
            val cached = runCatching { cacheFile.readText() }.getOrNull()
            if (!cached.isNullOrBlank()) {
                val parsed = parseIndexMarkdown(cached)
                if (parsed.isNotEmpty()) return@withContext Result.success(parsed)
            }
        }

        runCatching {
            val req = Request.Builder()
                .url(INDEX_URL)
                .header("User-Agent", "OmniShizuku-SoundMaster")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} fetching AutoEQ catalog")
                val body = resp.body?.string().orEmpty()
                val parsed = parseIndexMarkdown(body)
                require(parsed.isNotEmpty()) { "Empty AutoEQ catalog" }
                cacheFile.writeText(body)
                parsed
            }
        }
    }

    suspend fun fetchIndexEntry(
        context: Context,
        entry: AutoEqIndexEntry
    ): Result<AutoEqTarget> {
        val folderName = entry.relativeDir.substringAfterLast('/')
        val parametricPath = "${entry.relativeDir}/$folderName ParametricEQ.txt"
        val primary = fetchFromGitHubAutoEq(context, parametricPath, entry.name)
        if (primary.isSuccess) return primary
        val fixedPath = "${entry.relativeDir}/$folderName FixedBandEQ.txt"
        return fetchFromGitHubAutoEq(context, fixedPath, entry.name)
    }

    private fun profile(
        id: String,
        model: String,
        brand: String,
        source: String,
        preamp: Float,
        filters: List<EqBand>
    ) = AutoEqTarget(id, model, brand, source, preamp, filters, isOfflineBuiltIn = true)

    private fun band(
        idx: Int,
        freq: Float,
        gain: Float,
        q: Float,
        type: BiquadFilterType = BiquadFilterType.PEAK
    ) = EqBand(idx, freq, gain, q, type, enabled = true)
}
