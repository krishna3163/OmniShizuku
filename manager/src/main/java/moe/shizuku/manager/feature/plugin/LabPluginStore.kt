package moe.shizuku.manager.feature.plugin

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Base64
import com.topjohnwu.superuser.Shell
import af.shizuku.manager.database.ShizukuProcessUtils
import rikka.shizuku.Shizuku
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.shizuku.manager.utils.PackageNameValidator
import moe.shizuku.manager.module.ModuleCatalog
import moe.shizuku.manager.module.ReleaseAsset
import java.io.File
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

    private fun isValidPackageName(value: String): Boolean {
        val parts = value.split('.')
        return parts.size >= 2 && parts.all { part ->
            part.isNotEmpty() && part.all { it.isLetterOrDigit() || it == '_' }
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

/**
 * Per-plugin settings store for device-specific preferences like force dark mode.
 */
object PluginSettingsStore {

    private const val PREFS_NAME = "plugin_settings"
    private const val KEY_FORCE_DARK_PREFIX = "force_dark_"
    private const val KEY_FORCE_DARK_PACKAGE_PREFIX = "force_dark_package_"

    fun isForceDarkModeEnabled(context: Context, pluginId: String): Boolean =
        prefs(context).getBoolean("$KEY_FORCE_DARK_PREFIX$pluginId", false)

    /**
     * Persists the user's choice and applies it immediately through Shizuku or root.
     * The preference is retained even when neither privilege provider is currently available.
     */
    fun setForceDarkMode(
        context: Context,
        pluginId: String,
        enabled: Boolean,
        packageName: String? = null,
    ): Boolean {
        val editor = prefs(context).edit().putBoolean("$KEY_FORCE_DARK_PREFIX$pluginId", enabled)
        if (!packageName.isNullOrBlank() && isValidPackageName(packageName)) {
            editor.putString("$KEY_FORCE_DARK_PACKAGE_PREFIX$pluginId", packageName)
        }
        editor.apply()
        return applyForceDarkModeSetting(context, pluginId, enabled, packageName)
    }

    /**
     * Applies the platform force-dark override using the hidden global setting.
     * Value: 0 = off, 1 = on, 2 = auto (system default).
     */
    fun applyForceDarkModeSetting(
        context: Context,
        pluginId: String,
        enabled: Boolean,
        packageNameOverride: String? = null,
    ): Boolean {
        val pluginDef = LabPluginStore.loadCustom(context).firstOrNull { it.id == pluginId }
            ?: BuiltInPluginCatalog.curated.firstOrNull { it.id == pluginId }
        val packageName = packageNameOverride
            ?: prefs(context).getString("$KEY_FORCE_DARK_PACKAGE_PREFIX$pluginId", null)
            ?: pluginDef?.packageName
        if (packageName.isNullOrBlank() || !packageNamePattern.matches(packageName)) return false

        val value = if (enabled) 1 else 0
        val command = "settings put global force_dark_mode_app $packageName $value"

        // Shizuku is preferred because it uses the shell UID without requiring device root.
        val throughShizuku = runCatching {
            Shizuku.pingBinder() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (throughShizuku) {
            val result = ShizukuProcessUtils.runPrivilegedCapture(arrayOf("sh", "-c", command))
            if (result.exitCode == 0) return true
        }

        // Root remains a supported fallback for devices without a running Shizuku service.
        return runCatching { Shell.cmd(command).exec().isSuccess }.getOrDefault(false)
    }

    /** Re-apply saved overrides after boot; the global setting itself may be reset by the ROM. */
    fun reapplySavedSettings(context: Context) {
        val enabledIds = prefs(context).all.keys
            .filter { it.startsWith(KEY_FORCE_DARK_PREFIX) && !it.startsWith(KEY_FORCE_DARK_PACKAGE_PREFIX) }
            .filter { prefs(context).getBoolean(it, false) }
            .map { it.removePrefix(KEY_FORCE_DARK_PREFIX) }
        enabledIds.forEach { pluginId ->
            runCatching { applyForceDarkModeSetting(context, pluginId, true) }
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

/**
 * Store for tracking plugin versions and update availability.
 */
object PluginUpdateStore {

    private const val PREFS_NAME = "plugin_updates"
    private const val KEY_LAST_CHECKED = "last_checked_version_"
    private const val KEY_UPDATE_AVAILABLE = "update_available_"
    private const val KEY_NOTIFIED_VERSION = "notified_version_"
    private const val KEY_LAST_CHECK_TIMESTAMP = "last_check_timestamp"

    private val json = Json { ignoreUnknownKeys = true }
    private val versionSerializer = MapSerializer(String.serializer(), String.serializer())

    fun getLastKnownVersion(context: Context, pluginId: String): String? {
        return prefs(context).getString("$KEY_LAST_CHECKED$pluginId", null)
    }

    fun setLastKnownVersion(context: Context, pluginId: String, version: String) {
        prefs(context).edit().putString("$KEY_LAST_CHECKED$pluginId", version).apply()
    }

    fun isUpdateAvailable(context: Context, pluginId: String): Boolean {
        return prefs(context).getBoolean("$KEY_UPDATE_AVAILABLE$pluginId", false)
    }

    fun setUpdateAvailable(context: Context, pluginId: String, available: Boolean) {
        prefs(context).edit().putBoolean("$KEY_UPDATE_AVAILABLE$pluginId", available).apply()
    }

    fun getNotifiedVersion(context: Context, pluginId: String): String? {
        return prefs(context).getString("$KEY_NOTIFIED_VERSION$pluginId", null)
    }

    fun setNotifiedVersion(context: Context, pluginId: String, version: String) {
        prefs(context).edit().putString("$KEY_NOTIFIED_VERSION$pluginId", version).apply()
    }

    fun getLastCheckTimestamp(context: Context): Long {
        return prefs(context).getLong(KEY_LAST_CHECK_TIMESTAMP, 0)
    }

    fun setLastCheckTimestamp(context: Context, timestamp: Long) {
        prefs(context).edit().putLong(KEY_LAST_CHECK_TIMESTAMP, timestamp).apply()
    }

    /**
     * Checks for updates for all installed plugins with GitHub repos.
     * Returns a map of pluginId -> available version (null if no update or error).
     */
    suspend fun checkForUpdates(context: Context, plugins: List<LabPlugin>): Map<String, String?> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<String, String?>()
        val installedWithRepo = plugins.filter { it.installed && it.definition.githubRepo?.isNotBlank() == true }

        for (plugin in installedWithRepo) {
            val repo = LabPluginStore.normalizeGitHubRepo(plugin.definition.githubRepo!!)
            val currentVersion = plugin.installedVersion?.removePrefix("v") ?: ""
            
            val latestVersion = try {
                ModuleCatalog.latestRelease(repo)?.tagName?.removePrefix("v")
            } catch (e: Exception) {
                null
            }

            val hasUpdate = latestVersion?.let { 
                !it.isNullOrBlank() && compareVersions(it, currentVersion) > 0 
            } ?: false

            if (hasUpdate) {
                result[plugin.id] = latestVersion
                setUpdateAvailable(context, plugin.id, true)
                setLastKnownVersion(context, plugin.id, latestVersion!!)
            } else {
                result[plugin.id] = null
                setUpdateAvailable(context, plugin.id, false)
            }
        }

        setLastCheckTimestamp(context, System.currentTimeMillis())
        result
    }

    /**
     * Compares two version strings. Returns positive if v1 > v2, negative if v1 < v2, 0 if equal.
     */
    private fun compareVersions(v1: String, v2: String): Int {
        val parts1 = v1.split('.').map { it.toIntOrNull() ?: 0 }
        val parts2 = v2.split('.').map { it.toIntOrNull() ?: 0 }
        val maxSize = maxOf(parts1.size, parts2.size)
        
        for (i in 0 until maxSize) {
            val p1 = parts1.getOrElse(i) { 0 }
            val p2 = parts2.getOrElse(i) { 0 }
            if (p1 != p2) return p1 - p2
        }
        return 0
    }

    fun getPluginsWithUpdates(context: Context, plugins: List<LabPlugin>): List<Pair<LabPlugin, String>> {
        return plugins.filter { it.installed && isUpdateAvailable(context, it.id) }.mapNotNull { plugin ->
            val version = getLastKnownVersion(context, plugin.id)
            version?.let { plugin to it }
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

/**
 * Store for plugin ratings and reviews.
 */

/**
 * Records the last successful user-initiated plugin launch for the Plugin Hub's Recent sort.
 * Timestamps are local to this device and are not uploaded.
 */
object PluginUsageStore {
    private const val PREFS_NAME = "plugin_usage"
    private const val KEY_LAST_USED_PREFIX = "last_used_"

    fun markUsed(context: Context, pluginId: String, at: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong("$KEY_LAST_USED_PREFIX$pluginId", at).apply()
    }

    fun getLastUsedAt(context: Context, pluginId: String): Long =
        prefs(context).getLong("$KEY_LAST_USED_PREFIX$pluginId", 0L)

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

object PluginRatingStore {

    private const val PREFS_NAME = "plugin_ratings"
    private const val KEY_RATINGS = "ratings_"
    private const val KEY_REVIEWS = "reviews_"

    @Serializable
    data class Rating(
        val pluginId: String,
        val stars: Int, // 1-5
        val review: String? = null,
        val timestamp: Long = System.currentTimeMillis()
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val ratingSerializer = Rating.serializer()
    private val ratingsSerializer = kotlinx.serialization.builtins.ListSerializer(ratingSerializer)

    fun getUserRating(context: Context, pluginId: String): Rating? {
        val raw = prefs(context).getString("$KEY_RATINGS$pluginId", null)
        return raw?.let { json.decodeFromString(ratingSerializer, it) }
    }

    fun setUserRating(context: Context, pluginId: String, stars: Int, review: String? = null) {
        val rating = Rating(pluginId, stars.coerceIn(1, 5), review?.takeIf { it.isNotBlank() })
        prefs(context).edit().putString("$KEY_RATINGS$pluginId", json.encodeToString(ratingSerializer, rating)).apply()
    }

    fun removeUserRating(context: Context, pluginId: String) {
        prefs(context).edit().remove("$KEY_RATINGS$pluginId").apply()
    }

    fun getAllRatings(context: Context): Map<String, Rating> {
        val allKeys = prefs(context).all.keys.filter { it.startsWith(KEY_RATINGS) }
        return allKeys.associateWith { key ->
            val raw = prefs(context).getString(key, null)
            json.decodeFromString(ratingSerializer, raw!!)
        }
    }

    fun getAverageRating(context: Context, pluginId: String): Float {
        // In a real app, this would aggregate from a server
        // For now, return the user's own rating or 0
        return getUserRating(context, pluginId)?.stars?.toFloat() ?: 0f
    }

    fun getRatingCount(context: Context, pluginId: String): Int {
        // In a real app, this would come from a server
        return if (getUserRating(context, pluginId) != null) 1 else 0
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

/**
 * Store for plugin backup and restore functionality.
 */
object PluginBackupStore {

    @Serializable
    data class BackupData(
        val version: Int = 1,
        val timestamp: Long = System.currentTimeMillis(),
        val customPlugins: List<LabPluginDefinition> = emptyList(),
        val hiddenCuratedIds: Set<String> = emptySet(),
        val pluginSettings: Map<String, Boolean> = emptyMap(), // force dark mode settings
        val pluginRatings: Map<String, PluginRatingStore.Rating> = emptyMap(),
    )

    private const val BACKUP_FILE_NAME = "omnishizuku_plugins_backup.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val backupSerializer = BackupData.serializer()

    /**
     * Creates a backup of all plugin data and saves it to a file.
     * Returns the file path if successful, null otherwise.
     */
    suspend fun createBackup(context: Context): String? = withContext(Dispatchers.IO) {
        val customPlugins = LabPluginStore.loadCustom(context)
        val hiddenCuratedIds = LabPluginStore.loadHiddenCuratedIds(context)
        
        // Collect force dark mode settings
        val pluginSettings = mutableMapOf<String, Boolean>()
        val allPluginIds = (customPlugins + BuiltInPluginCatalog.curated).map { it.id }.toSet()
        for (pluginId in allPluginIds) {
            val forceDark = PluginSettingsStore.isForceDarkModeEnabled(context, pluginId)
            if (forceDark) pluginSettings[pluginId] = true
        }
        
        // Collect ratings
        val pluginRatings = PluginRatingStore.getAllRatings(context)

        val backup = BackupData(
            customPlugins = customPlugins,
            hiddenCuratedIds = hiddenCuratedIds,
            pluginSettings = pluginSettings,
            pluginRatings = pluginRatings,
        )

        val jsonString = json.encodeToString(backupSerializer, backup)
        val file = File(context.filesDir, BACKUP_FILE_NAME)
        
        return@withContext try {
            file.writeText(jsonString)
            file.absolutePath
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Restores plugin data from a backup file.
     * Returns true if successful, false otherwise.
     */
    suspend fun restoreBackup(context: Context, file: File): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val jsonString = file.readText()
            val backup = json.decodeFromString(backupSerializer, jsonString)
            
            // Restore custom plugins
            if (backup.customPlugins.isNotEmpty()) {
                LabPluginStore.saveCustom(context, backup.customPlugins)
            }
            
            // Restore hidden curated IDs
            if (backup.hiddenCuratedIds.isNotEmpty()) {
                val prefs = context.getSharedPreferences("lab_plugins", Context.MODE_PRIVATE)
                prefs.edit().putStringSet("hidden_curated_ids", backup.hiddenCuratedIds).apply()
            }
            
            // Restore plugin settings (force dark mode)
            for ((pluginId, enabled) in backup.pluginSettings) {
                if (enabled) {
                    PluginSettingsStore.setForceDarkMode(context, pluginId, true)
                }
            }
            
            // Restore ratings
            for ((pluginId, rating) in backup.pluginRatings) {
                PluginRatingStore.setUserRating(context, pluginId, rating.stars, rating.review)
            }
            
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Gets the backup file if it exists.
     */
    fun getBackupFile(context: Context): File? {
        val file = File(context.filesDir, BACKUP_FILE_NAME)
        return if (file.exists()) file else null
    }

    /**
     * Deletes the backup file.
     */
    fun deleteBackup(context: Context) {
        val file = File(context.filesDir, BACKUP_FILE_NAME)
        file.delete()
    }

    /**
     * Exports backup as base64 string for sharing.
     */
    suspend fun exportBackupAsBase64(context: Context): String? = withContext(Dispatchers.IO) {
        val customPlugins = LabPluginStore.loadCustom(context)
        val hiddenCuratedIds = LabPluginStore.loadHiddenCuratedIds(context)
        
        val pluginSettings = mutableMapOf<String, Boolean>()
        val allPluginIds = (customPlugins + BuiltInPluginCatalog.curated).map { it.id }.toSet()
        for (pluginId in allPluginIds) {
            val forceDark = PluginSettingsStore.isForceDarkModeEnabled(context, pluginId)
            if (forceDark) pluginSettings[pluginId] = true
        }
        
        val pluginRatings = PluginRatingStore.getAllRatings(context)

        val backup = BackupData(
            customPlugins = customPlugins,
            hiddenCuratedIds = hiddenCuratedIds,
            pluginSettings = pluginSettings,
            pluginRatings = pluginRatings,
        )

        val jsonString = json.encodeToString(backupSerializer, backup)
        return Base64.encodeToString(jsonString.toByteArray(), Base64.NO_WRAP)
    }

    /**
     * Imports backup from base64 string.
     */
    suspend fun importBackupFromBase64(context: Context, base64: String): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val jsonString = String(Base64.decode(base64, Base64.NO_WRAP))
            val backup = json.decodeFromString(backupSerializer, jsonString)
            
            if (backup.customPlugins.isNotEmpty()) {
                LabPluginStore.saveCustom(context, backup.customPlugins)
            }
            
            if (backup.hiddenCuratedIds.isNotEmpty()) {
                val prefs = context.getSharedPreferences("lab_plugins", Context.MODE_PRIVATE)
                prefs.edit().putStringSet("hidden_curated_ids", backup.hiddenCuratedIds).apply()
            }
            
            for ((pluginId, enabled) in backup.pluginSettings) {
                if (enabled) {
                    PluginSettingsStore.setForceDarkMode(context, pluginId, true)
                }
            }
            
            for ((pluginId, rating) in backup.pluginRatings) {
                PluginRatingStore.setUserRating(context, pluginId, rating.stars, rating.review)
            }
            
            true
        } catch (e: Exception) {
            false
        }
    }
}
