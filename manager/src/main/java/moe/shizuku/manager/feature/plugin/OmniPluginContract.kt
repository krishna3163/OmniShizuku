package moe.shizuku.manager.feature.plugin

/**
 * Open Intent and Manifest metadata contract for standalone OmniShizuku Labs plugin APKs.
 *
 * Any external Android app can declare an exported Activity with [ACTION_LAB_PLUGIN] and
 * the metadata keys below to integrate into the Labs screen automatically without bundling its
 * source code inside OmniShizuku. Unmodified third-party apps (such as WallYou or
 * ShizuCallRecorder) are also supported via curated or user-added package adapters.
 */
object OmniPluginContract {

    const val ACTION_LAB_PLUGIN = "moe.shizuku.plugin.ACTION_LAB_PLUGIN"

    const val META_PLUGIN_ID = "moe.shizuku.plugin.id"
    const val META_PLUGIN_NAME = "moe.shizuku.plugin.name"
    const val META_PLUGIN_DESCRIPTION = "moe.shizuku.plugin.description"
    const val META_PLUGIN_CATEGORY = "moe.shizuku.plugin.category"
    const val META_PLUGIN_VERSION = "moe.shizuku.plugin.version"
    const val META_PLUGIN_REQUIRES_SHIZUKU = "moe.shizuku.plugin.requires_shizuku"

    const val EXTRA_CALLER_PACKAGE = "moe.shizuku.plugin.extra.CALLER_PACKAGE"
    const val EXTRA_SHIZUKU_READY = "moe.shizuku.plugin.extra.SHIZUKU_READY"

    // Cross-APK diagnostic reporting contract (reserved; receiver/transport not yet wired)
    const val ACTION_REPORT_DIAGNOSTIC = "moe.shizuku.plugin.ACTION_REPORT_DIAGNOSTIC"
    const val EXTRA_DIAG_OPERATION = "moe.shizuku.plugin.extra.DIAG_OPERATION"
    const val EXTRA_DIAG_ERROR_CODE = "moe.shizuku.plugin.extra.DIAG_ERROR_CODE"
    const val EXTRA_DIAG_MESSAGE = "moe.shizuku.plugin.extra.DIAG_MESSAGE"
    const val EXTRA_DIAG_PLUGIN_VERSION = "moe.shizuku.plugin.extra.DIAG_PLUGIN_VERSION"
}
