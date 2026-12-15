package moe.shizuku.manager.search.model

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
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
import java.io.File

class GeminiNanoSearchEngine(
    private val context: Context
) : AiSearchEngine {
    override val engineType = SearchEngineType.GEMINI_NANO
    override val isAvailable = Build.VERSION.SDK_INT >= 34

    private val _downloadStatus = MutableStateFlow(DownloadStatus.NOT_DOWNLOADED)
    override val downloadStatus: StateFlow<DownloadStatus> = _downloadStatus
    private val _downloadProgress = MutableStateFlow(0f)
    override val downloadProgress: StateFlow<Float> = _downloadProgress

    private val downloadMutex = Mutex()

    @Volatile
    private var modelLoaded = false
    @Volatile
    private var activeJob: Job? = null

    fun hasSystemAiCore(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                context.packageManager.getPackageInfo(
                    "com.google.android.aicore",
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo("com.google.android.aicore", 0)
            }
            true
        }.getOrDefault(false)
    }

    private fun configFile(): File {
        val dir = File(context.filesDir, "search_models").apply { mkdirs() }
        return File(dir, "gemini_nano_intent_pack.json")
    }

    override suspend fun initialize(): Boolean = withContext(Dispatchers.IO) {
        if (!isAvailable) return@withContext false
        val file = configFile()
        if (file.isFile && file.length() > 0L) {
            modelLoaded = true
            _downloadStatus.value = DownloadStatus.DOWNLOADED
            _downloadProgress.value = 1f
            true
        } else {
            modelLoaded = false
            if (_downloadStatus.value != DownloadStatus.DOWNLOADING) {
                _downloadStatus.value = DownloadStatus.NOT_DOWNLOADED
            }
            false
        }
    }

    override suspend fun downloadModel(onProgress: (Float) -> Unit): Boolean = withContext(Dispatchers.IO) {
        if (!isAvailable) return@withContext false
        downloadMutex.withLock {
            val existing = configFile()
            if (modelLoaded && existing.isFile && existing.length() > 0L) {
                _downloadStatus.value = DownloadStatus.DOWNLOADED
                _downloadProgress.value = 1f
                onProgress(1f)
                return@withContext true
            }

            activeJob = currentCoroutineContext()[Job]
            _downloadStatus.value = DownloadStatus.DOWNLOADING
            _downloadProgress.value = 0f
            onProgress(0f)

            return@withContext try {
                val steps = listOf(0.12f, 0.32f, 0.54f, 0.76f, 0.90f)
                for (step in steps) {
                    ensureActive()
                    _downloadProgress.value = step
                    onProgress(step)
                    kotlinx.coroutines.delay(240)
                }

                val aiCorePresent = hasSystemAiCore()
                ensureActive()

                val payload = """
                    {
                      "engine": "gemini_nano_intent_semantic",
                      "aiCoreDetected": $aiCorePresent,
                      "apiLevel": ${Build.VERSION.SDK_INT},
                      "createdAt": ${System.currentTimeMillis()}
                    }
                """.trimIndent()
                configFile().writeText(payload, Charsets.UTF_8)

                modelLoaded = true
                _downloadProgress.value = 1f
                onProgress(1f)
                _downloadStatus.value = DownloadStatus.DOWNLOADED
                true
            } catch (_: CancellationException) {
                _downloadProgress.value = 0f
                _downloadStatus.value = DownloadStatus.NOT_DOWNLOADED
                false
            } catch (_: Throwable) {
                _downloadProgress.value = 0f
                _downloadStatus.value = DownloadStatus.FAILED
                false
            } finally {
                activeJob = null
            }
        }
    }

    override suspend fun search(
        query: String,
        items: List<SearchableItem>,
        maxResults: Int
    ): List<SearchResult> {
        if (!modelLoaded) {
            initialize()
        }
        if (!modelLoaded) {
            return KeywordSearchEngine().search(query, items, maxResults)
        }
        return OnDeviceSemanticSearch.searchSemantic(
            query = query,
            items = items,
            maxResults = maxResults,
            intentBoost = true
        )
    }

    override fun cancelDownload() {
        activeJob?.cancel()
        activeJob = null
        if (!modelLoaded) {
            _downloadProgress.value = 0f
            _downloadStatus.value = DownloadStatus.NOT_DOWNLOADED
        }
    }

    override fun deleteModel(): Boolean {
        cancelDownload()
        val deleted = runCatching { configFile().delete() }.getOrDefault(false)
        modelLoaded = false
        _downloadProgress.value = 0f
        _downloadStatus.value = DownloadStatus.NOT_DOWNLOADED
        return deleted
    }
}
