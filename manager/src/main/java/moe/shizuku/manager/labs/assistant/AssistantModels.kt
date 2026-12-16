package moe.shizuku.manager.labs.assistant

import moe.shizuku.manager.settings.SettingsSection
import moe.shizuku.manager.ui.Detail

enum class AssistantCategory(val displayName: String) {
    GENERAL("General Settings"),
    APPEARANCE("Appearance & Themes"),
    SHIZUKU("Shizuku"),
    ADB("ADB"),
    KERNELSU("KernelSU"),
    MAGISK("Magisk"),
    MODULES("Modules"),
    PLUGIN_STORE("Plugin Store"),
    INSTALLED_PLUGINS("Installed Plugins"),
    NOTIFICATIONS("Notifications"),
    STORAGE("Storage"),
    BACKUP_RESTORE("Backup & Restore"),
    DEVELOPER_OPTIONS("Developer Options"),
    LABS("Labs"),
    ABOUT_DIAGNOSTICS("About & Diagnostics")
}

sealed interface AssistantDestination {
    data class OpenTab(val tabIndex: Int) : AssistantDestination
    data class OpenSettingsSection(val section: SettingsSection) : AssistantDestination
    data class OpenDetail(val detail: Detail) : AssistantDestination
    data object OpenAbout : AssistantDestination
    data object OpenAccessibilityManager : AssistantDestination
    data object OpenAppManagement : AssistantDestination
    data object OpenStarter : AssistantDestination
}

data class AssistantSettingEntry(
    val id: String,
    val title: String,
    val description: String,
    val category: AssistantCategory,
    val keywords: List<String>,
    val aliases: List<String> = emptyList(),
    val destination: AssistantDestination,
    val requiredPermissions: List<String> = emptyList(),
    val availabilityCondition: String? = null,
    val troubleshooting: String? = null
)

enum class ActiveSearchEngine(val displayName: String, val shortLabel: String) {
    GEMINI_NANO("Gemini Nano (On-Device)", "Gemini Nano"),
    EMBEDDING_GEMMA("EmbeddingGemma 270M (Local)", "EmbeddingGemma"),
    KEYWORD("Keyword Search (Offline)", "Keyword")
}

enum class EnginePreference(val displayName: String, val description: String) {
    AUTO(
        "Automatic (Best Available)",
        "Uses Gemini Nano if supported, otherwise EmbeddingGemma 270M if downloaded, or offline Keyword Search."
    ),
    GEMINI_NANO(
        "Gemini Nano",
        "Uses Android ML Kit GenAI on supported devices; falls back to EmbeddingGemma or Keyword Search if unavailable."
    ),
    EMBEDDING_GEMMA(
        "EmbeddingGemma 270M",
        "Uses locally downloaded LiteRT-LM semantic embeddings; falls back to Keyword Search if not installed."
    ),
    KEYWORD_ONLY(
        "Keyword Search Only",
        "Fast, zero-storage offline keyword and typo-tolerant matching."
    )
}

enum class GeminiNanoStatus(val label: String) {
    CHECKING("Checking device support…"),
    AVAILABLE("Ready on device"),
    DOWNLOADABLE("Downloadable via AICore"),
    DOWNLOADING("Downloading via AICore…"),
    UNAVAILABLE("Unsupported on this device")
}

enum class EmbeddingModelStatus(val label: String) {
    NOT_INSTALLED("Not downloaded"),
    DOWNLOADING("Downloading…"),
    VERIFYING("Verifying SHA-256…"),
    INDEXING("Indexing settings…"),
    READY("Installed & ready"),
    FAILED("Download failed"),
    UNSUPPORTED("Unsupported on this device")
}

data class AssistantSearchResult(
    val entry: AssistantSettingEntry,
    val score: Float,
    val engine: ActiveSearchEngine,
    val matchedReason: String? = null
)

data class ModelManagerState(
    val preference: EnginePreference = EnginePreference.AUTO,
    val activeEngine: ActiveSearchEngine = ActiveSearchEngine.KEYWORD,
    val geminiNanoStatus: GeminiNanoStatus = GeminiNanoStatus.CHECKING,
    val geminiNanoDetail: String? = null,
    val embeddingStatus: EmbeddingModelStatus = EmbeddingModelStatus.NOT_INSTALLED,
    val embeddingProgress: Float = 0f,
    val embeddingSizeBytes: Long = 164_626_432L,
    val storageUsedBytes: Long = 0L,
    val embeddingError: String? = null,
    val isOffline: Boolean = false
)
