// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * Copyright (C) 2026 OmniShizuku Contributors
 */

package moe.shizuku.manager.labs.freezer

import android.content.Context
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persisted automation preferences for the upgraded App Freezer controls.
 * Kept in a dedicated preference key so existing `freezer_state_v1` data is never altered.
 */
@Immutable
data class FreezerUpgradeAutomationPrefs(
    val enabled: Boolean = false,
    val preserveWhileCharging: Boolean = true,
    val screenOffDelaySeconds: Float = FreezerLogic.SCREEN_OFF_DELAY_SPEC.clampedDefault,
    val batchCooldownMs: Float = FreezerLogic.BATCH_COOLDOWN_SPEC.clampedDefault
)

/**
 * Backward-compatible persistence store for Phase 4B App Freezer upgrade data:
 * - User-protected package IDs (always combined with [ProtectedSystemPackages])
 * - Favorite package IDs
 * - Versioned custom presets ([FreezerPreset]) with safe import/export validation
 * - Bounded, redacted operation history ([FreezerHistoryEntry])
 * - Opt-in automation preferences ([FreezerUpgradeAutomationPrefs])
 *
 * Uses Android's built-in `org.json` APIs (zero new Gradle dependencies) and a separate
 * preference file so existing [FreezerRepository] state (`omnishizuku_labs_freezer` /
 * `freezer_state_v1`) remains 100% untouched.
 */
object FreezerUpgradeStore {

    private const val PREFS_NAME = "omnishizuku_labs_freezer_upgrade"
    private const val KEY_PROTECTED_PACKAGES = "user_protected_packages_v1"
    private const val KEY_FAVORITE_PACKAGES = "favorite_packages_v1"
    private const val KEY_PRESETS_JSON = "presets_json_v1"
    private const val KEY_HISTORY_JSON = "history_json_v1"
    private const val KEY_AUTOMATION_JSON = "automation_json_v1"

    const val MAX_HISTORY_ENTRIES = 200
    private const val MAX_ERROR_LENGTH = 240

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // region Protected packages

    fun loadUserProtectedPackages(context: Context): Set<String> {
        return prefs(context).getStringSet(KEY_PROTECTED_PACKAGES, emptySet())
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()
    }

    fun setUserProtected(context: Context, packageName: String, protected: Boolean): Set<String> {
        val cleaned = packageName.trim()
        if (cleaned.isEmpty()) return loadUserProtectedPackages(context)
        val updated = loadUserProtectedPackages(context).toMutableSet()
        if (protected) updated.add(cleaned) else updated.remove(cleaned)
        prefs(context).edit().putStringSet(KEY_PROTECTED_PACKAGES, updated).apply()
        return updated
    }

    // endregion

    // region Favorites

    fun loadFavoritePackages(context: Context): Set<String> {
        return prefs(context).getStringSet(KEY_FAVORITE_PACKAGES, emptySet())
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()
    }

    fun setFavorite(context: Context, packageName: String, favorite: Boolean): Set<String> {
        val cleaned = packageName.trim()
        if (cleaned.isEmpty()) return loadFavoritePackages(context)
        val updated = loadFavoritePackages(context).toMutableSet()
        if (favorite) updated.add(cleaned) else updated.remove(cleaned)
        prefs(context).edit().putStringSet(KEY_FAVORITE_PACKAGES, updated).apply()
        return updated
    }

    // endregion

    // region Presets

    fun loadPresets(context: Context): List<FreezerPreset> {
        val raw = prefs(context).getString(KEY_PRESETS_JSON, null) ?: return emptyList()
        return decodePresetsJson(raw)
    }

    fun savePresets(context: Context, presets: List<FreezerPreset>) {
        prefs(context).edit().putString(KEY_PRESETS_JSON, encodePresetsJson(presets)).apply()
    }

    fun upsertPreset(
        context: Context,
        preset: FreezerPreset,
        protectedPackages: Set<String>
    ): List<FreezerPreset> {
        val sanitized = FreezerLogic.sanitizePreset(preset, protectedPackages)
        if (!FreezerLogic.validatePresetName(sanitized.name)) {
            return loadPresets(context)
        }
        val current = loadPresets(context).toMutableList()
        val index = current.indexOfFirst { it.id == sanitized.id }
        if (index >= 0) current[index] = sanitized else current.add(sanitized)
        savePresets(context, current)
        return current
    }

    fun deletePreset(context: Context, presetId: String): List<FreezerPreset> {
        val updated = loadPresets(context).filterNot { it.id == presetId }
        savePresets(context, updated)
        return updated
    }

    fun encodePresetsJson(presets: List<FreezerPreset>): String {
        val array = JSONArray()
        presets.forEach { preset ->
            val packages = JSONArray()
            preset.targetPackages.sorted().forEach { packages.put(it) }
            val obj = JSONObject()
                .put("schemaVersion", FreezerPreset.CURRENT_SCHEMA_VERSION)
                .put("id", preset.id)
                .put("name", preset.name)
                .put("type", preset.type.name)
                .put("description", preset.description)
                .put("targetPackages", packages)
                .put("createdAtMs", preset.createdAtMs)
                .put("updatedAtMs", preset.updatedAtMs)
            array.put(obj)
        }
        return array.toString()
    }

    /**
     * Parses presets defensively. Rejects unsupported future schema versions and
     * ignores malformed entries so corrupt data never crashes the app.
     */
    fun decodePresetsJson(raw: String): List<FreezerPreset> {
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val schema = obj.optInt("schemaVersion", 1)
                    if (schema > FreezerPreset.CURRENT_SCHEMA_VERSION) continue

                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    if (id.isEmpty() || !FreezerLogic.validatePresetName(name)) continue

                    val typeName = obj.optString("type", FreezerPresetType.CUSTOM.name)
                    val type = FreezerPresetType.entries.firstOrNull { it.name == typeName }
                        ?: FreezerPresetType.CUSTOM

                    val pkgArray = obj.optJSONArray("targetPackages")
                    val packages = buildSet {
                        if (pkgArray != null) {
                            for (j in 0 until pkgArray.length()) {
                                val pkg = pkgArray.optString(j).trim()
                                if (pkg.isNotEmpty()) add(pkg)
                            }
                        }
                    }

                    add(
                        FreezerPreset(
                            schemaVersion = FreezerPreset.CURRENT_SCHEMA_VERSION,
                            id = id,
                            name = name,
                            type = type,
                            description = obj.optString("description", type.description),
                            targetPackages = packages,
                            createdAtMs = obj.optLong("createdAtMs", 0L),
                            updatedAtMs = obj.optLong("updatedAtMs", 0L)
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    // endregion

    // region Operation History

    fun loadHistory(context: Context): List<FreezerHistoryEntry> {
        val raw = prefs(context).getString(KEY_HISTORY_JSON, null) ?: return emptyList()
        return decodeHistoryJson(raw)
    }

    fun appendHistory(context: Context, entry: FreezerHistoryEntry): List<FreezerHistoryEntry> {
        val sanitized = entry.copy(
            errorSummary = entry.errorSummary?.let { sanitizeErrorSummary(it) }
        )
        val updated = (listOf(sanitized) + loadHistory(context)).take(MAX_HISTORY_ENTRIES)
        prefs(context).edit().putString(KEY_HISTORY_JSON, encodeHistoryJson(updated)).apply()
        return updated
    }

    fun clearHistory(context: Context) {
        prefs(context).edit().remove(KEY_HISTORY_JSON).apply()
    }

    fun encodeHistoryJson(entries: List<FreezerHistoryEntry>): String {
        val array = JSONArray()
        entries.take(MAX_HISTORY_ENTRIES).forEach { entry ->
            val obj = JSONObject()
                .put("id", entry.id)
                .put("packageName", entry.packageName)
                .put("appLabel", entry.appLabel)
                .put("action", entry.action.name)
                .put("timestampMs", entry.timestampMs)
                .put("executionMode", entry.executionMode)
                .put("succeeded", entry.succeeded)
                .put("isAutomated", entry.isAutomated)
            if (entry.errorSummary != null) {
                obj.put("errorSummary", sanitizeErrorSummary(entry.errorSummary))
            }
            array.put(obj)
        }
        return array.toString()
    }

    fun decodeHistoryJson(raw: String): List<FreezerHistoryEntry> {
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val pkg = obj.optString("packageName").trim()
                    if (id.isEmpty() || pkg.isEmpty()) continue
                    val actionName = obj.optString("action", FreezerOperationAction.FREEZE.name)
                    val action = FreezerOperationAction.entries.firstOrNull { it.name == actionName }
                        ?: continue
                    add(
                        FreezerHistoryEntry(
                            id = id,
                            packageName = pkg,
                            appLabel = obj.optString("appLabel", pkg),
                            action = action,
                            timestampMs = obj.optLong("timestampMs", 0L),
                            executionMode = obj.optString("executionMode", "Unknown"),
                            succeeded = obj.optBoolean("succeeded", false),
                            isAutomated = obj.optBoolean("isAutomated", false),
                            errorSummary = obj.optString("errorSummary").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    /**
     * Bounds and strips control characters from error summaries before persisting.
     */
    fun sanitizeErrorSummary(raw: String): String {
        return raw.replace(Regex("[\\r\\n\\t]+"), " ").trim().take(MAX_ERROR_LENGTH)
    }

    // endregion

    // region Automation prefs

    fun loadAutomationPrefs(context: Context): FreezerUpgradeAutomationPrefs {
        val raw = prefs(context).getString(KEY_AUTOMATION_JSON, null)
            ?: return FreezerUpgradeAutomationPrefs()
        return runCatching {
            val obj = JSONObject(raw)
            FreezerUpgradeAutomationPrefs(
                enabled = obj.optBoolean("enabled", false),
                preserveWhileCharging = obj.optBoolean("preserveWhileCharging", true),
                screenOffDelaySeconds = FreezerLogic.SCREEN_OFF_DELAY_SPEC.normalize(
                    obj.optDouble(
                        "screenOffDelaySeconds",
                        FreezerLogic.SCREEN_OFF_DELAY_SPEC.clampedDefault.toDouble()
                    ).toFloat()
                ),
                batchCooldownMs = FreezerLogic.BATCH_COOLDOWN_SPEC.normalize(
                    obj.optDouble(
                        "batchCooldownMs",
                        FreezerLogic.BATCH_COOLDOWN_SPEC.clampedDefault.toDouble()
                    ).toFloat()
                )
            )
        }.getOrElse { FreezerUpgradeAutomationPrefs() }
    }

    fun saveAutomationPrefs(context: Context, automation: FreezerUpgradeAutomationPrefs) {
        val normalized = automation.copy(
            screenOffDelaySeconds = FreezerLogic.SCREEN_OFF_DELAY_SPEC.normalize(automation.screenOffDelaySeconds),
            batchCooldownMs = FreezerLogic.BATCH_COOLDOWN_SPEC.normalize(automation.batchCooldownMs)
        )
        val obj = JSONObject()
            .put("enabled", normalized.enabled)
            .put("preserveWhileCharging", normalized.preserveWhileCharging)
            .put("screenOffDelaySeconds", normalized.screenOffDelaySeconds.toDouble())
            .put("batchCooldownMs", normalized.batchCooldownMs.toDouble())
        prefs(context).edit().putString(KEY_AUTOMATION_JSON, obj.toString()).apply()
    }

    // endregion
}
