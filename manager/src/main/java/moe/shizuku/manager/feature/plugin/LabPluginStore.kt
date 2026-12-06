package moe.shizuku.manager.feature.plugin

import android.content.Context
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.shizuku.manager.utils.PackageNameValidator
import java.util.UUID

/**
 * Stores user-added Labs plugin definitions and hidden curated plugin IDs.
 */
object LabPluginStore {

    private const val PREFS_NAME = "lab_plugins"
    private const val KEY_CUSTOM_PLUGINS = "custom_plugins"
    private const val KEY_HIDDEN_CURATED = "hidden_curated_ids"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val serializer = ListSerializer(LabPluginDefinition.serializer())
    private val gitHubRepoRegex = Regex("^(?:https?://(?:www\\.)?github\\.com/)?([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+?)(?:\\.git|/.*)?/?$")

    fun loadCustom(context: Context): List<LabPluginDefinition> {
        val raw = prefs(context).getString(KEY_CUSTOM_PLUGINS, null) ?: return emptyList()
        return decodeList(raw)
    }

    fun saveCustom(context: Context, plugins: List<LabPluginDefinition>) {
        prefs(context).edit()
            .putString(KEY_CUSTOM_PLUGINS, encodeList(plugins))
            .apply()
    }

    fun upsertCustom(context: Context, plugin: LabPluginDefinition): List<LabPluginDefinition> {
        val updated = mergeCustom(loadCustom(context), plugin)
        saveCustom(context, updated)
        return updated
    }

    fun removeCustom(context: Context, id: String): List<LabPluginDefinition> {
        val updated = loadCustom(context).filterNot { it.id == id }
        saveCustom(context, updated)
        return updated
    }

    fun loadHiddenCuratedIds(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_HIDDEN_CURATED, emptySet()).orEmpty().toSet()

    fun setCuratedHidden(context: Context, id: String, hidden: Boolean): Set<String> {
        val next = loadHiddenCuratedIds(context).toMutableSet()
        if (hidden) next.add(id) else next.remove(id)
        prefs(context).edit().putStringSet(KEY_HIDDEN_CURATED, next).apply()
        return next
    }

    fun newId(): String = "user.${UUID.randomUUID()}"

    /** Normalizes `"owner/repo"` or `"https://github.com/owner/repo/..."` into `"owner/repo"`. */
    fun normalizeGitHubRepo(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val match = gitHubRepoRegex.matchEntire(trimmed) ?: return null
        return match.groupValues[1]
    }

    fun isValidPackageName(packageName: String?): Boolean =
        !packageName.isNullOrBlank() && PackageNameValidator.isValid(packageName.trim())

    internal fun encodeList(plugins: List<LabPluginDefinition>): String =
        json.encodeToString(serializer, plugins)

    internal fun decodeList(raw: String): List<LabPluginDefinition> =
        runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())

    internal fun mergeCustom(
        existing: List<LabPluginDefinition>,
        plugin: LabPluginDefinition
    ): List<LabPluginDefinition> {
        val key = plugin.canonicalKey()
        return existing.filterNot { it.id == plugin.id || it.canonicalKey() == key } + plugin
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
