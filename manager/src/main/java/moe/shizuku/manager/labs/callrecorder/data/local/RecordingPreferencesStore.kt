package moe.shizuku.manager.labs.callrecorder.data.local

import android.content.Context
import kotlinx.serialization.json.Json
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingSettings

private const val PREFS_NAME = "omnishizuku_call_recorder_prefs"
private const val KEY_SETTINGS_JSON = "settings_v1"
private const val KEY_ACTIVE_SESSION_FILE = "active_session_file"
private const val KEY_PERM_REQUESTED_PREFIX = "perm_requested_"

class RecordingPreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadSettings(): RecordingSettings {
        val raw = prefs.getString(KEY_SETTINGS_JSON, null) ?: return RecordingSettings()
        return runCatching {
            json.decodeFromString(RecordingSettings.serializer(), raw)
        }.getOrDefault(RecordingSettings())
    }

    fun saveSettings(settings: RecordingSettings) {
        prefs.edit()
            .putString(KEY_SETTINGS_JSON, json.encodeToString(RecordingSettings.serializer(), settings))
            .apply()
    }

    fun setActiveSessionFile(filePath: String?) {
        if (filePath == null) {
            prefs.edit().remove(KEY_ACTIVE_SESSION_FILE).apply()
        } else {
            prefs.edit().putString(KEY_ACTIVE_SESSION_FILE, filePath).apply()
        }
    }

    fun getActiveSessionFile(): String? = prefs.getString(KEY_ACTIVE_SESSION_FILE, null)

    fun markPermissionRequested(permission: String) {
        prefs.edit().putBoolean(KEY_PERM_REQUESTED_PREFIX + permission, true).apply()
    }

    fun wasPermissionRequested(permission: String): Boolean =
        prefs.getBoolean(KEY_PERM_REQUESTED_PREFIX + permission, false)
}
