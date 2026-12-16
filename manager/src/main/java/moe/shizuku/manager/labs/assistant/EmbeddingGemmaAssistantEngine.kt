package moe.shizuku.manager.labs.assistant

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.LogSeverity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Engine B — Downloadable EmbeddingGemma 270M powered by LiteRT-LM.
 * Handles explicit download, SHA-256 verification, local vector index caching,
 * semantic cosine-similarity search, and clean lifecycle/memory management.
 */
class EmbeddingGemmaAssistantEngine(
    private val context: Context,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    companion object {
        const val MODEL_ID = "embeddinggemma-2-text-270m"
        const val MODEL_FILE_NAME = "embeddinggemma-2-text-270m.litertlm"
        const val MODEL_URL =
            "https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm/resolve/" +
                "9be6e8b90982095dc05c2bd162e4b954ee4dbac7/embeddinggemma-2-text-270m.litertlm"
        const val MODEL_SIZE_BYTES = 164_626_432L
        const val MODEL_SHA256 = "2d079ee2f6f066b1f368e8d7c819f55214eaef1d0513b312321901f30ab286fb"

        private const val INDEX_FILE_NAME = "assistant_settings_vectors_v1.bin"
        private const val INDEX_VERSION = 1
        private const val RESERVE_FREE_BYTES = 80L * 1024L * 1024L
        private const val DOCUMENT_PREFIX = "title: "
        private const val DOCUMENT_SEPARATOR = " | text: "
        private const val QUERY_PREFIX = "task: search result | query: "
        private const val MIN_SEMANTIC_SCORE = 0.58f
        private const val BATCH_SIZE = 24

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        internal fun formatDocumentText(entry: AssistantSettingEntry): String {
            val detail = buildString {
                append(entry.description)
                append(". Category: ").append(entry.category.displayName)
                if (entry.keywords.isNotEmpty()) {
                    append(". Keywords: ").append(entry.keywords.joinToString(", "))
                }
                if (entry.aliases.isNotEmpty()) {
                    append(". Examples: ").append(entry.aliases.joinToString("; "))
                }
            }
            return "$DOCUMENT_PREFIX${entry.title}$DOCUMENT_SEPARATOR$detail"
        }

        internal fun dotProduct(a: FloatArray, b: FloatArray): Float {
            if (a.size != b.size || a.isEmpty()) return 0f
            var sum = 0f
            for (i in a.indices) {
                sum += a[i] * b[i]
            }
            return sum
        }
    }

    private val engineExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "assistant-embedding-engine").apply { isDaemon = true }
    }
    private val downloadMutex = Mutex()
    private val engineMutex = Mutex()

    private val _status = MutableStateFlow(EmbeddingModelStatus.NOT_INSTALLED)
    val status: StateFlow<EmbeddingModelStatus> = _status

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    @Volatile
    private var engine: EmbeddingEngine? = null

    @Volatile
    private var cachedVectors: Map<String, FloatArray> = emptyMap()

    @Volatile
    private var downloadJob: Job? = null

    private fun modelsDir(): File = File(context.noBackupFilesDir, "assistant_models").apply { mkdirs() }
    fun modelFile(): File = File(modelsDir(), MODEL_FILE_NAME)
    private fun partialFile(): File = File(modelsDir(), "$MODEL_FILE_NAME.part")
    fun indexFile(): File = File(modelsDir(), INDEX_FILE_NAME)

    fun isSupportedDevice(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null && am.isLowRamDevice) return false
        return true
    }

    fun isModelInstalled(): Boolean {
        val file = modelFile()
        return file.isFile && file.length() == MODEL_SIZE_BYTES
    }

    fun storageUsedBytes(): Long {
        var total = 0L
        val m = modelFile()
        if (m.isFile) total += m.length()
        val idx = indexFile()
        if (idx.isFile) total += idx.length()
        return total
    }

    suspend fun initialize(entries: List<AssistantSettingEntry>): Boolean = withContext(Dispatchers.IO) {
        if (!isSupportedDevice()) {
            _status.value = EmbeddingModelStatus.UNSUPPORTED
            return@withContext false
        }
        if (!isModelInstalled()) {
            if (_status.value != EmbeddingModelStatus.DOWNLOADING &&
                _status.value != EmbeddingModelStatus.VERIFYING
            ) {
                _status.value = EmbeddingModelStatus.NOT_INSTALLED
            }
            return@withContext false
        }

        engineMutex.withLock {
            try {
                if (cachedVectors.size >= entries.size && engine != null) {
                    _status.value = EmbeddingModelStatus.READY
                    _progress.value = 1f
                    return@withContext true
                }
                _status.value = EmbeddingModelStatus.INDEXING
                ensureEngineAndIndex(entries)
                _status.value = EmbeddingModelStatus.READY
                _progress.value = 1f
                _error.value = null
                true
            } catch (t: Throwable) {
                _status.value = EmbeddingModelStatus.FAILED
                _error.value = t.message ?: "Failed to initialize EmbeddingGemma"
                false
            }
        }
    }

    /**
     * Explicitly downloads EmbeddingGemma 270M, verifies SHA-256, and indexes all settings.
     * Never called silently without user action.
     */
    suspend fun downloadAndInstall(entries: List<AssistantSettingEntry>): Boolean = withContext(Dispatchers.IO) {
        if (!isSupportedDevice()) {
            _status.value = EmbeddingModelStatus.UNSUPPORTED
            _error.value = "EmbeddingGemma 270M is not supported on low-RAM or pre-Android 8 devices."
            return@withContext false
        }

        downloadMutex.withLock {
            if (isModelInstalled()) {
                return@withContext initialize(entries)
            }

            val availableBytes = runCatching { StatFs(modelsDir().absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
            if (availableBytes < MODEL_SIZE_BYTES + RESERVE_FREE_BYTES) {
                _status.value = EmbeddingModelStatus.FAILED
                _error.value = "Insufficient storage space. Free at least 240 MB and retry."
                return@withContext false
            }

            downloadJob = currentCoroutineContext()[Job]
            _error.value = null
            _status.value = EmbeddingModelStatus.DOWNLOADING
            _progress.value = 0f

            val part = partialFile()
            try {
                val request = Request.Builder().url(MODEL_URL).build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Server returned HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IOException("Empty response body")
                    val totalBytes = body.contentLength().takeIf { it > 0L } ?: MODEL_SIZE_BYTES

                    BufferedInputStream(body.byteStream()).use { input ->
                        FileOutputStream(part).use { output ->
                            val buffer = ByteArray(128 * 1024)
                            var downloaded = 0L
                            while (true) {
                                ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                _progress.value = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.99f)
                            }
                            output.flush()
                        }
                    }
                }

                ensureActive()
                _status.value = EmbeddingModelStatus.VERIFYING
                _progress.value = 0.99f

                val actualSha = sha256Hex(part)
                if (!actualSha.equals(MODEL_SHA256, ignoreCase = true)) {
                    part.delete()
                    throw IOException("SHA-256 verification failed. The downloaded file may be corrupted.")
                }

                val target = modelFile()
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    throw IOException("Failed to finalize model file")
                }

                _status.value = EmbeddingModelStatus.INDEXING
                engineMutex.withLock {
                    ensureEngineAndIndex(entries)
                }
                _progress.value = 1f
                _status.value = EmbeddingModelStatus.READY
                _error.value = null
                true
            } catch (_: CancellationException) {
                part.delete()
                _progress.value = 0f
                _status.value = EmbeddingModelStatus.NOT_INSTALLED
                _error.value = null
                false
            } catch (t: Throwable) {
                part.delete()
                _progress.value = 0f
                _status.value = EmbeddingModelStatus.FAILED
                _error.value = t.message ?: "Network or storage error during download"
                false
            } finally {
                downloadJob = null
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        partialFile().delete()
        if (!isModelInstalled()) {
            _progress.value = 0f
            _status.value = EmbeddingModelStatus.NOT_INSTALLED
        }
    }

    fun deleteModel(): Boolean {
        cancelDownload()
        closeEngine()
        cachedVectors = emptyMap()
        val deletedModel = modelFile().delete()
        partialFile().delete()
        indexFile().delete()
        _progress.value = 0f
        _error.value = null
        _status.value = if (isSupportedDevice()) {
            EmbeddingModelStatus.NOT_INSTALLED
        } else {
            EmbeddingModelStatus.UNSUPPORTED
        }
        return deletedModel
    }

    suspend fun search(
        query: String,
        entries: List<AssistantSettingEntry>,
        maxResults: Int = 12
    ): List<AssistantSearchResult> = withContext(Dispatchers.IO) {
        if (query.isBlank() || entries.isEmpty() || _status.value != EmbeddingModelStatus.READY) {
            return@withContext emptyList()
        }

        val queryVec = engineMutex.withLock {
            val activeEngine = engine ?: return@withLock null
            runCatching {
                val future = engineExecutor.submit<FloatArray> {
                    activeEngine.computeEmbedding(
                        listOf(InputData.Text("$QUERY_PREFIX$query")),
                        EmbeddingOptions(true)
                    ).embedding
                }
                future.get(10, TimeUnit.SECONDS)
            }.getOrNull()
        } ?: return@withContext emptyList()

        val vectors = cachedVectors
        if (vectors.isEmpty()) return@withContext emptyList()

        val hits = ArrayList<AssistantSearchResult>()
        for (entry in entries) {
            val vec = vectors[entry.id] ?: continue
            val sim = dotProduct(queryVec, vec)
            if (sim >= MIN_SEMANTIC_SCORE) {
                val normalized = ((sim - MIN_SEMANTIC_SCORE) / (1.0f - MIN_SEMANTIC_SCORE)).coerceIn(0.1f, 1.0f)
                hits.add(
                    AssistantSearchResult(
                        entry = entry,
                        score = normalized,
                        engine = ActiveSearchEngine.EMBEDDING_GEMMA,
                        matchedReason = "Semantic similarity (${(sim * 100).toInt()}%)"
                    )
                )
            }
        }

        hits.sortedByDescending { it.score }.take(maxResults)
    }

    private fun ensureEngineAndIndex(entries: List<AssistantSettingEntry>) {
        val activeEngine = getOrCreateEngine()
        val existing = readIndexFile(indexFile()).toMutableMap()
        val missing = entries.filter { !existing.containsKey(it.id) }

        if (missing.isNotEmpty()) {
            for (start in missing.indices step BATCH_SIZE) {
                val end = minOf(start + BATCH_SIZE, missing.size)
                val slice = missing.subList(start, end)
                val batch = slice.map { listOf<InputData>(InputData.Text(formatDocumentText(it))) }
                val responses = engineExecutor.submit<List<FloatArray>> {
                    activeEngine.computeEmbeddingBatch(batch, EmbeddingOptions(true))
                        .map { it.embedding }
                }.get(60, TimeUnit.SECONDS)
                for (i in slice.indices) {
                    existing[slice[i].id] = responses[i]
                }
            }
            writeIndexFile(indexFile(), existing)
        }
        cachedVectors = existing
    }

    private fun getOrCreateEngine(): EmbeddingEngine {
        engine?.let { return it }
        return engineExecutor.submit<EmbeddingEngine> {
            Engine.setNativeMinLogSeverity(LogSeverity.ERROR)
            val created = EmbeddingEngine(
                EmbeddingEngineConfig(
                    modelFile().absolutePath,
                    Backend.CPU(),
                    null,
                    null,
                    context.cacheDir.absolutePath
                )
            )
            created.initialize()
            engine = created
            created
        }.get(30, TimeUnit.SECONDS)
    }

    fun closeEngine() {
        val closing = engine
        engine = null
        if (closing != null) {
            runCatching {
                engineExecutor.submit { runCatching { closing.close() } }
            }
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        BufferedInputStream(FileInputStream(file)).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n == -1) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun readIndexFile(file: File): Map<String, FloatArray> {
        if (!file.isFile) return emptyMap()
        return runCatching {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                val version = input.readInt()
                val modelId = input.readUTF()
                if (version != INDEX_VERSION || modelId != MODEL_ID) {
                    return emptyMap()
                }
                val count = input.readInt()
                val map = HashMap<String, FloatArray>(count)
                repeat(count) {
                    val key = input.readUTF()
                    val len = input.readInt()
                    val vec = FloatArray(len)
                    for (j in 0 until len) {
                        vec[j] = input.readFloat()
                    }
                    map[key] = vec
                }
                map
            }
        }.getOrDefault(emptyMap())
    }

    private fun writeIndexFile(file: File, vectors: Map<String, FloatArray>) {
        val part = File(file.parentFile, "${file.name}.part")
        DataOutputStream(BufferedOutputStream(FileOutputStream(part))).use { out ->
            out.writeInt(INDEX_VERSION)
            out.writeUTF(MODEL_ID)
            out.writeInt(vectors.size)
            for ((key, vec) in vectors) {
                out.writeUTF(key)
                out.writeInt(vec.size)
                for (v in vec) {
                    out.writeFloat(v)
                }
            }
        }
        if (file.exists()) file.delete()
        part.renameTo(file)
    }
}
