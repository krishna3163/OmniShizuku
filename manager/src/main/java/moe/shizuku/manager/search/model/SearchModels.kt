package moe.shizuku.manager.search.model

import androidx.compose.ui.graphics.vector.ImageVector

enum class SearchEngineType(
    val displayName: String,
    val description: String,
    val minApiLevel: Int,
    val estimatedSizeMb: Int,
    val requiresDownload: Boolean
) {
    KEYWORD(
        "Non-AI Search",
        "Fast local word matching (offline, zero extra storage)",
        26,
        0,
        false
    ),
    GEMMA_EMBEDDINGS(
        "Gemma Embeddings",
        "On-device semantic embeddings (~100–200 MB class, runs privately offline)",
        29,
        100,
        true
    ),
    GEMINI_NANO(
        "Gemini Nano",
        "On-device AICore / intent search (~200 MB, Android 14+)",
        34,
        200,
        true
    )
}

enum class SearchCategory {
    LABS,
    SETTINGS,
    MODULES,
    DOLPHY,
    CONSOLE,
    HOME
}

enum class DownloadStatus {
    NOT_DOWNLOADED,
    DOWNLOADING,
    DOWNLOADED,
    FAILED
}

data class SearchableItem(
    val id: String,
    val title: String,
    val description: String,
    val category: SearchCategory,
    val keywords: List<String>,
    val naturalLanguageQueries: List<String>,
    val icon: ImageVector,
    val action: SearchAction,
    val screenRoute: String? = null,
    val settingsKey: String? = null,
    val shellCommand: String? = null,
    val dolphySection: String? = null
)

sealed class SearchAction {
    object OpenScreen : SearchAction()
    data class OpenTab(val tabIndex: Int) : SearchAction()
    data class ToggleSetting(val key: String) : SearchAction()
    data class RunCommand(val command: String) : SearchAction()
    data class OpenDolphySection(val section: String) : SearchAction()
}

data class SearchResult(
    val item: SearchableItem,
    val score: Float,
    val matchedFields: List<String>
)

data class SearchIndex(
    val items: List<SearchableItem>,
    val version: Int,
    val lastUpdated: Long
)

data class SearchEngineInfo(
    val type: SearchEngineType,
    val isAvailable: Boolean,
    val downloadStatus: DownloadStatus,
    val downloadProgress: Float = 0f
)
