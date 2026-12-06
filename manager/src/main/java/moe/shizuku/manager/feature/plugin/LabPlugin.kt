package moe.shizuku.manager.feature.plugin

import kotlinx.serialization.Serializable
import moe.shizuku.manager.module.AdbModule

/** How a Labs plugin is packaged and executed on device. */
@Serializable
enum class PluginKind {
    /** Standalone APK (either implementing [OmniPluginContract] or an external companion app). */
    COMPANION_APK,

    /** Privileged ADB Module ZIP (`module.prop`, `webroot/index.html`, `action.sh`/`service.sh`). */
    ADB_MODULE,
}

/**
 * Declarative definition of an external or modular Labs plugin.
 *
 * Stored purely as metadata so OmniShizuku never has to bundle upstream source code for optional
 * or differently licensed tools (e.g., WallYou, ShizuCallRecorder).
 */
@Serializable
data class LabPluginDefinition(
    val id: String,
    val name: String,
    val description: String,
    val kind: PluginKind,
    val packageName: String? = null,
    val moduleId: String? = null,
    val githubRepo: String? = null,
    val apkUrl: String? = null,
    val zipUrl: String? = null,
    val releaseUrl: String? = null,
    val category: String = "Plugins",
    val requiresShizuku: Boolean = false,
    val curated: Boolean = false,
    val discoveredViaManifest: Boolean = false,
) {
    /** Canonical stable key for deduplicating plugin records across catalog/custom/discovered lists. */
    fun canonicalKey(): String = when (kind) {
        PluginKind.COMPANION_APK -> packageName?.lowercase()?.let { "apk:$it" } ?: "id:$id"
        PluginKind.ADB_MODULE -> moduleId?.lowercase()?.let { "mod:$it" } ?: "id:$id"
    }
}

/** Live device state resolved for a [LabPluginDefinition]. */
data class LabPlugin(
    val definition: LabPluginDefinition,
    val installed: Boolean,
    val enabled: Boolean = true,
    val installedVersion: String? = null,
    val adbModule: AdbModule? = null,
) {
    val id: String get() = definition.id
    val name: String get() = definition.name
    val description: String get() = definition.description
    val kind: PluginKind get() = definition.kind
}

/**
 * Built-in directory of popular external plugins that work alongside OmniShizuku without
 * incorporating their source code into this repository.
 */
object BuiltInPluginCatalog {

    val curated: List<LabPluginDefinition> = listOf(
        LabPluginDefinition(
            id = "plugin.wallyou",
            name = "WallYou Wallpapers",
            description = "External wallpaper browser & auto-changer plugin (you-apps/WallYou, GPL-3.0).",
            kind = PluginKind.COMPANION_APK,
            packageName = "com.bnyro.wallpaper",
            githubRepo = "you-apps/WallYou",
            releaseUrl = "https://github.com/you-apps/WallYou/releases",
            category = "Personalization",
            requiresShizuku = false,
            curated = true,
        ),
        LabPluginDefinition(
            id = "plugin.shizucallrecorder",
            name = "ShizuCallRecorder",
            description = "External call recorder plugin powered by Shizuku privileges (kitsumed/ShizuCallRecorder).",
            kind = PluginKind.COMPANION_APK,
            packageName = "com.kitsumed.shizucallrecorder",
            githubRepo = "kitsumed/ShizuCallRecorder",
            releaseUrl = "https://github.com/kitsumed/ShizuCallRecorder/releases",
            category = "Utilities",
            requiresShizuku = true,
            curated = true,
        ),
    )
}
