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
 * or differently licensed tools (e.g., ShizuCallRecorder).
 */
@Serializable
data class LabPluginDefinition(
    val id: String,
    val name: String,
    val description: String,
    val kind: PluginKind,
    val packageName: String? = null,
    /** Host-package Activity entry point for a build-time bundled feature. */
    val componentClassName: String? = null,
    val moduleId: String? = null,
    val githubRepo: String? = null,
    val apkUrl: String? = null,
    val zipUrl: String? = null,
    val releaseUrl: String? = null,
    val category: String = "Plugins",
    val requiresShizuku: Boolean = false,
    val curated: Boolean = false,
    val discoveredViaManifest: Boolean = false,
    val dependencies: List<String> = emptyList(),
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
 * Curated first-party bundled features and external companion plugins. Bundled entries use
 * componentClassName and are compiled into the host APK; external entries remain separate apps.
 */
object BuiltInPluginCatalog {

    val curated: List<LabPluginDefinition> = listOf(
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
        LabPluginDefinition(
            id = "plugin.debloater",
            name = "Universal Debloater (UAD)",
            description = "Bundled UAD-NG safety-ranked package debloater and restore feature.",
            kind = PluginKind.COMPANION_APK,
            packageName = null,
            componentClassName = "moe.shizuku.plugin.debloater.DebloaterActivity",
            githubRepo = "krishna3163/OmniShizuku",
            releaseUrl = "https://github.com/krishna3163/OmniShizuku/releases",
            category = "App Management",
            requiresShizuku = true,
            curated = true,
        ),
        LabPluginDefinition(
            id = "plugin.dolphy",
            name = "Dolphy Hardware Lab",
            description = "Bundled Dolphy Hardware Lab with IR, BLE, NFC/RFID and Flipper tools.",
            kind = PluginKind.COMPANION_APK,
            packageName = null,
            componentClassName = "com.droid.dolphy.MainActivity",
            githubRepo = "krishna3163/OmniShizuku",
            releaseUrl = "https://github.com/krishna3163/OmniShizuku/releases",
            category = "Utilities",
            requiresShizuku = false,
            curated = true,
        ),
        LabPluginDefinition(
            id = "module.systemui_tuner",
            name = "SystemUI Tuner",
            description = "Offline ADB Module WebUI plugin for status bar icons, clock seconds, immersive bars & animation scales.",
            kind = PluginKind.ADB_MODULE,
            moduleId = "omnishizuku_systemui_tuner",
            githubRepo = "krishna3163/OmniShizuku",
            zipUrl = "https://raw.githubusercontent.com/krishna3163/OmniShizuku-Labs/main/zips/omnishizuku-systemui-tuner.zip",
            releaseUrl = "https://github.com/krishna3163/OmniShizuku/releases",
            category = "System Controls",
            requiresShizuku = true,
            curated = true,
            dependencies = listOf("plugin.debloater"),
        ),
        LabPluginDefinition(
            id = "plugin.enforcedoze",
            name = "EnforceDoze (Deep Sleep)",
            description = "Bundled EnforceDoze feature with deep-idle controls and scheduled monitoring.",
            kind = PluginKind.COMPANION_APK,
            packageName = null,
            componentClassName = "moe.shizuku.plugin.enforcedoze.EnforceDozeActivity",
            githubRepo = "krishna3163/OmniShizuku",
            releaseUrl = "https://github.com/krishna3163/OmniShizuku/releases",
            category = "System Controls",
            requiresShizuku = true,
            curated = true,
        ),
        LabPluginDefinition(
            id = "plugin.shizutools",
            name = "ShizuTools Suite",
            description = "Bundled ShizuTools suite: AudioMaster, MixedAudio, SoundMaster, ThemePatcher, Freezer and LookBack.",
            kind = PluginKind.COMPANION_APK,
            packageName = null,
            componentClassName = "moe.shizuku.plugin.shizutools.ShizuToolsActivity",
            githubRepo = "krishna3163/OmniShizuku",
            releaseUrl = "https://github.com/krishna3163/OmniShizuku/releases",
            category = "System Controls",
            requiresShizuku = true,
            curated = true,
            dependencies = listOf("plugin.enforcedoze"),
        ),
    )
}
