package moe.shizuku.manager.labs.localvpn

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

class LocalVpnBlocklistRepository(
    private val context: Context,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val storageDir: File
        get() = File(context.filesDir, "local_vpn_blocklists").apply { mkdirs() }
    private val metadataFile: File
        get() = File(storageDir, "sources.json")

    fun loadSources(): List<BlocklistSource> {
        if (!metadataFile.exists()) return defaultSources()
        return runCatching {
            val saved = json.decodeFromString<List<BlocklistSource>>(metadataFile.readText())
            if (saved.isEmpty()) defaultSources() else saved
        }.getOrElse { defaultSources() }
    }

    fun saveSources(sources: List<BlocklistSource>) {
        runCatching { metadataFile.writeText(json.encodeToString(sources)) }
    }

    fun loadCategoryDomains(enabledCategories: Set<BlockCategory>): Map<BlockCategory, Set<String>> {
        val sources = loadSources().filter { it.enabled && it.category in enabledCategories }
        val result = mutableMapOf<BlockCategory, MutableSet<String>>()
        for (category in enabledCategories) {
            result[category] = starterDomainsFor(category).toMutableSet()
        }
        for (source in sources) {
            val file = listFile(source.id)
            if (file.exists()) {
                val parsed = runCatching { parseListContent(file.readText()) }.getOrDefault(emptySet())
                result.getOrPut(source.category) { mutableSetOf() }.addAll(parsed)
            }
        }
        return result
    }

    suspend fun updateSource(sourceId: String): Result<BlocklistSource> = withContext(Dispatchers.IO) {
        val sources = loadSources().toMutableList()
        val index = sources.indexOfFirst { it.id == sourceId }
        if (index < 0) return@withContext Result.failure(IllegalArgumentException("Unknown blocklist source: $sourceId"))
        val source = sources[index]

        if (!source.url.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("Only HTTPS blocklist URLs are permitted."))
        }

        val request = Request.Builder()
            .url(source.url)
            .header("User-Agent", "OmniShizuku-LocalVpn/1.0")
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code} downloading ${source.name}")
                val body = response.body ?: error("Empty response body")
                val bytes = body.byteStream().use { stream ->
                    val buffer = ByteArray(8192)
                    val out = java.io.ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_DOWNLOAD_BYTES) {
                            error("Blocklist exceeds ${MAX_DOWNLOAD_BYTES / (1024 * 1024)} MB safety limit.")
                        }
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray()
                }
                val domains = parseListContent(bytes.toString(Charsets.UTF_8))
                if (domains.isEmpty()) error("No valid domains found in ${source.name}.")

                val target = listFile(source.id)
                val backup = backupFile(source.id)
                val tmp = File(storageDir, "${source.id}.tmp")
                tmp.writeText(domains.joinToString("\n"))

                val hadBackup = if (target.exists()) {
                    target.copyTo(backup, overwrite = true)
                    true
                } else backup.exists()
                if (!tmp.renameTo(target)) {
                    target.writeText(tmp.readText())
                    tmp.delete()
                }

                val updated = source.copy(
                    domainCount = domains.size,
                    lastUpdatedMs = System.currentTimeMillis(),
                    hasRollback = hadBackup,
                    lastError = null
                )
                sources[index] = updated
                saveSources(sources)
                updated
            }
        }.onFailure { err ->
            sources[index] = source.copy(lastError = err.message ?: "Update failed")
            saveSources(sources)
        }
    }

    fun rollbackSource(sourceId: String): Result<BlocklistSource> {
        val sources = loadSources().toMutableList()
        val index = sources.indexOfFirst { it.id == sourceId }
        if (index < 0) return Result.failure(IllegalArgumentException("Unknown blocklist source: $sourceId"))
        val backup = backupFile(sourceId)
        if (!backup.exists()) return Result.failure(IllegalStateException("No rollback snapshot available for $sourceId."))
        val target = listFile(sourceId)
        backup.copyTo(target, overwrite = true)
        val count = runCatching { parseListContent(target.readText()).size }.getOrDefault(0)
        val updated = sources[index].copy(domainCount = count, lastError = null)
        sources[index] = updated
        saveSources(sources)
        return Result.success(updated)
    }

    fun exportRulesJson(rules: List<DomainRule>): String = json.encodeToString(rules)

    fun importRulesText(rawText: String, defaultType: DomainRuleType): List<DomainRule> {
        val domains = parseListContent(rawText, maxLines = MAX_IMPORT_LINES)
        val now = System.currentTimeMillis()
        return domains.map { domain ->
            DomainRule(
                id = "import_${defaultType.name.lowercase(Locale.ROOT)}_${domain.hashCode()}",
                pattern = domain,
                type = defaultType,
                source = "imported",
                createdAtMs = now
            )
        }
    }

    fun clearAllLists() {
        storageDir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    private fun listFile(id: String): File = File(storageDir, "${safeFileName(id)}.txt")
    private fun backupFile(id: String): File = File(storageDir, "${safeFileName(id)}.bak")
    private fun safeFileName(id: String): String = id.lowercase(Locale.ROOT).replace(SAFE_NAME_REGEX, "_")

    companion object {
        const val MAX_DOWNLOAD_BYTES = 5 * 1024 * 1024
        const val MAX_LINES = 200_000
        const val MAX_IMPORT_LINES = 5_000
        private val SAFE_NAME_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("[^a-z0-9_-]") }
        private val WHITESPACE_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("\\s+") }

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        fun parseListContent(content: String, maxLines: Int = MAX_LINES): Set<String> {
            val domains = LinkedHashSet<String>()
            var lineCount = 0
            for (rawLine in content.lineSequence()) {
                if (++lineCount > maxLines) break
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("!") || line.startsWith("[")) continue
                val stripped = line.substringBefore('#').trim()
                if (stripped.isEmpty()) continue
                val candidate = when {
                    stripped.startsWith("||") && stripped.contains('^') ->
                        stripped.removePrefix("||").substringBefore('^').substringBefore('$').trim()
                    stripped.startsWith("0.0.0.0") || stripped.startsWith("127.0.0.1") || stripped.startsWith("::1") -> {
                        val parts = stripped.split(WHITESPACE_REGEX)
                        if (parts.size >= 2) parts[1].trim() else ""
                    }
                    else -> stripped.split(WHITESPACE_REGEX).firstOrNull().orEmpty().trim()
                }
                if (candidate.isEmpty() || candidate.equals("localhost", ignoreCase = true) ||
                    candidate == "localhost.localdomain" || candidate == "local" ||
                    candidate == "broadcasthost" || candidate == "0.0.0.0" || candidate == "127.0.0.1"
                ) continue
                val normalized = LocalVpnPolicyEngine.normalizeDomain(candidate) ?: continue
                if (!normalized.contains('.')) continue
                domains.add(normalized)
            }
            return domains
        }

        fun defaultSources(): List<BlocklistSource> = listOf(
            BlocklistSource("stevenblack_ads_trackers", "StevenBlack Unified Hosts", BlockCategory.ADS, "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts", "StevenBlack/hosts community contributors", "MIT", true),
            BlocklistSource("oisd_small_trackers", "OISD Small (Trackers & Ads)", BlockCategory.TRACKERS, "https://small.oisd.nl/domainswild2", "sjhgvr / oisd.nl", "Public / Attribution (oisd.nl)", true),
            BlocklistSource("hagezi_analytics", "HaGeZi Multi Light", BlockCategory.ANALYTICS, "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/domains/light.txt", "HaGeZi DNS Blocklists", "GPL-3.0", false),
            BlocklistSource("urlhaus_malware", "URLhaus Malware Domains", BlockCategory.MALWARE, "https://urlhaus.abuse.ch/downloads/hostfile/", "abuse.ch URLhaus", "CC0-1.0", true)
        )

        fun starterDomainsFor(category: BlockCategory): Set<String> = when (category) {
            BlockCategory.ADS -> setOf("doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "ads.mopub.com", "adnxs.com")
            BlockCategory.TRACKERS -> setOf("app-measurement.com", "graph.facebook.com", "analytics.tiktok.com", "pixel.advertising.com", "scorecardresearch.com")
            BlockCategory.ANALYTICS -> setOf("google-analytics.com", "telemetry.sdk.inmobi.com", "log.byteoversea.com")
            BlockCategory.MALWARE -> emptySet()
        }
    }
}
