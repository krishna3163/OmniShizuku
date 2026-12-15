package moe.shizuku.manager.feature.dolphy

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.shizuku.manager.utils.LogRedactor

object DolphyPermissionManager {
    private const val PREFS = "dolphy_plugin_permissions"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun normalizePermission(raw: String): String = when (val low = raw.trim().lowercase()) {
        "android.permission.access_fine_location", "android.permission.access_coarse_location" -> "location"
        "android.permission.bluetooth_scan", "android.permission.bluetooth_connect", "bt", "ble" -> "bluetooth"
        "ir", "ir_blaster" -> "infrared"
        "network", "internet" -> "network"
        else -> low
    }

    fun getGrantedPermissions(context: Context, pluginId: String): Set<String> =
        prefs(context).getStringSet("grants_$pluginId", emptySet())?.toSet() ?: emptySet()

    fun setGrantedPermissions(context: Context, pluginId: String, permissions: Set<String>) {
        prefs(context).edit()
            .putStringSet("grants_$pluginId", permissions.map(::normalizePermission).toSet())
            .apply()
    }

    fun isGranted(context: Context, pluginId: String, permission: String): Boolean {
        val norm = normalizePermission(permission)
        return norm in getGrantedPermissions(context, pluginId)
    }

    fun revokeAll(context: Context, pluginId: String) {
        prefs(context).edit().remove("grants_$pluginId").apply()
    }
}

object DolphySafeModeManager {
    private const val PREFS = "dolphy_safe_mode_prefs"
    private const val KEY_SAFE_MODE = "safe_mode_enabled"
    const val CRASH_QUARANTINE_THRESHOLD = 3

    private val _safeMode = MutableStateFlow(false)
    val safeMode: StateFlow<Boolean> = _safeMode.asStateFlow()

    fun init(context: Context) {
        _safeMode.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_SAFE_MODE, false)
    }

    fun setSafeMode(context: Context, enabled: Boolean) {
        _safeMode.value = enabled
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SAFE_MODE, enabled)
            .apply()
        DolphyAuditLogStore.log(
            context,
            pluginId = "system",
            action = if (enabled) "SAFE_MODE_ON" else "SAFE_MODE_OFF",
            detail = if (enabled) "Third-party Dolphy plugins disabled via Safe Mode." else "Safe Mode disabled."
        )
    }
}

object DolphyAuditLogStore {
    private const val PREFS = "dolphy_audit_log_prefs"
    private const val KEY_LOGS = "audit_logs_json"
    private const val MAX_LOGS = 100

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(DolphyAuditLogEntry.serializer())

    private val _logs = MutableStateFlow<List<DolphyAuditLogEntry>>(emptyList())
    val logs: StateFlow<List<DolphyAuditLogEntry>> = _logs.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LOGS, null)
        _logs.value = raw?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() } ?: emptyList()
        loaded = true
    }

    fun log(context: Context, pluginId: String, action: String, detail: String, isError: Boolean = false) {
        ensureLoaded(context)
        val entry = DolphyAuditLogEntry(
            timestampMs = System.currentTimeMillis(),
            pluginId = pluginId,
            action = action,
            detail = LogRedactor.redact(detail),
            isError = isError
        )
        val updated = (listOf(entry) + _logs.value).take(MAX_LOGS)
        _logs.value = updated
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOGS, json.encodeToString(serializer, updated))
            .apply()
    }

    fun clear(context: Context) {
        _logs.value = emptyList()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_LOGS).apply()
    }
}
