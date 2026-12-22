package moe.shizuku.manager.labs.systemuituner

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.io.File

/**
 * Pure-logic + Shizuku-safe controller for the expanded SystemUI Tuner Suite.
 * All privileged writes check direct permissions first and fall back to Shizuku
 * only when the binder is alive and permission is granted.
 */
object SystemUiTunerSuiteEngine {

    private const val PREFS_NAME = "omnishizuku_systemui_suite_prefs"
    private const val KEY_PREV_WIN_ANIM = "prev_window_anim"
    private const val KEY_PREV_TRANS_ANIM = "prev_transition_anim"
    private const val KEY_PREV_ANIM_DUR = "prev_animator_duration"
    private const val KEY_HISTORY_JSON = "settings_change_history"
    private const val KEY_QS_BACKUPS_JSON = "qs_layout_backups"
    private const val MAX_HISTORY = 50

    // ---------- Pure icon_blacklist helpers ----------

    fun parseBlacklist(raw: String?): Set<String> =
        raw.orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    fun formatBlacklist(slots: Set<String>): String =
        slots.map { it.trim() }.filter { it.isNotEmpty() }.sorted().joinToString(",")

    fun toggleBlacklistSlot(raw: String?, slotKey: String, hide: Boolean): String {
        val current = parseBlacklist(raw).toMutableSet()
        if (hide) current.add(slotKey) else current.remove(slotKey)
        return formatBlacklist(current)
    }

    // ---------- Pure QS layout helpers ----------

    fun parseQsTiles(raw: String?): List<String> =
        raw.orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    fun serializeQsTiles(tiles: List<String>): String =
        tiles.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(",")

    // ---------- Pure Settings Editor validation ----------

    fun isDangerousKey(key: String): Boolean =
        key.trim().lowercase() in SystemUiTunerPresets.DANGEROUS_KEYS

    fun isValidSettingKey(key: String): Boolean {
        val trimmed = key.trim()
        return trimmed.isNotEmpty() && trimmed.matches(Regex("^[a-zA-Z0-9._-]+$"))
    }

    fun buildImmersivePolicy(rules: List<AppImmersiveRule>): String {
        val fragments = rules.mapNotNull { it.toPolicyFragment() }
        return if (fragments.isEmpty()) "null" else fragments.joinToString(":")
    }

    // ---------- Pure JSON backup round-trip ----------

    fun exportBackupJson(
        blacklist: Set<String>,
        qsTiles: List<String>,
        windowScale: Float,
        transitionScale: Float,
        animatorScale: Float,
        history: List<SettingChangeEntry>
    ): String {
        val root = JSONObject()
        root.put("schemaVersion", 1)
        root.put("blacklist", JSONArray(blacklist.sorted()))
        root.put("qsTiles", JSONArray(qsTiles))
        val anim = JSONObject().apply {
            put("window", windowScale.toDouble())
            put("transition", transitionScale.toDouble())
            put("animator", animatorScale.toDouble())
        }
        root.put("animations", anim)
        val histArr = JSONArray()
        history.forEach { e ->
            histArr.put(JSONObject().apply {
                put("table", e.table.cliName)
                put("key", e.key)
                put("previousValue", e.previousValue ?: JSONObject.NULL)
                put("newValue", e.newValue)
                put("timestampMs", e.timestampMs)
            })
        }
        root.put("history", histArr)
        return root.toString(2)
    }

    fun parseBackupBlacklist(json: String): Set<String> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("blacklist") ?: return emptySet()
        return buildSet {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }

    fun parseBackupQsTiles(json: String): List<String> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("qsTiles") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }

    // ---------- Shizuku & Diagnostics ----------

    fun isShizukuAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasShizukuPermission(): Boolean = runCatching {
        Shizuku.pingBinder() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun collectDiagnostics(context: Context): SystemUiDiagnosticsReport {
        val pm = context.packageManager
        val sysUiInstalled = runCatching {
            pm.getPackageInfo("com.android.systemui", 0)
            true
        }.getOrDefault(false)
        val hasWriteSecure = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
        val hasDump = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.DUMP
        ) == PackageManager.PERMISSION_GRANTED
        val hasWriteSettings = runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
        val rootPresent = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su").any { File(it).exists() }

        return SystemUiDiagnosticsReport(
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            apiLevel = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER ?: "Unknown",
            model = Build.MODEL ?: "Unknown",
            systemUiInstalled = sysUiInstalled,
            hasWriteSecureSettings = hasWriteSecure,
            hasDumpPermission = hasDump,
            hasWriteSettings = hasWriteSettings,
            shizukuRunning = isShizukuAlive(),
            shizukuPermissionGranted = hasShizukuPermission(),
            rootBinaryPresent = rootPresent
        )
    }

    // ---------- Settings I/O with History ----------

    fun readSetting(context: Context, table: SettingsTable, key: String): String? = runCatching {
        val cr = context.contentResolver
        when (table) {
            SettingsTable.SYSTEM -> Settings.System.getString(cr, key)
            SettingsTable.SECURE -> Settings.Secure.getString(cr, key)
            SettingsTable.GLOBAL -> Settings.Global.getString(cr, key)
        }
    }.getOrNull()

    fun writeSetting(context: Context, table: SettingsTable, key: String, value: String): Boolean {
        if (!isValidSettingKey(key)) return false
        SystemUiTunerManager.ensureOriginalSnapshotSavedSync(context)
        val previous = readSetting(context, table, key)
        val cr = context.contentResolver
        val directOk = runCatching {
            when (table) {
                SettingsTable.SYSTEM -> Settings.System.putString(cr, key, value)
                SettingsTable.SECURE -> Settings.Secure.putString(cr, key, value)
                SettingsTable.GLOBAL -> Settings.Global.putString(cr, key, value)
            }
        }.getOrDefault(false)

        val ok = if (directOk) true else runShizukuShell("settings put ${table.cliName} $key '$value'")
        if (ok) {
            recordHistory(context, SettingChangeEntry(table, key, previous, value, System.currentTimeMillis()))
        }
        return ok
    }

    fun applyAnimationPreset(context: Context, preset: AnimationPreset): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (preset == AnimationPreset.DISABLED) {
            prefs.edit()
                .putString(KEY_PREV_WIN_ANIM, readSetting(context, SettingsTable.GLOBAL, Settings.Global.WINDOW_ANIMATION_SCALE) ?: "1.0")
                .putString(KEY_PREV_TRANS_ANIM, readSetting(context, SettingsTable.GLOBAL, Settings.Global.TRANSITION_ANIMATION_SCALE) ?: "1.0")
                .putString(KEY_PREV_ANIM_DUR, readSetting(context, SettingsTable.GLOBAL, Settings.Global.ANIMATOR_DURATION_SCALE) ?: "1.0")
                .apply()
        }
        val s = preset.scale.toString()
        return writeSetting(context, SettingsTable.GLOBAL, Settings.Global.WINDOW_ANIMATION_SCALE, s) &&
            writeSetting(context, SettingsTable.GLOBAL, Settings.Global.TRANSITION_ANIMATION_SCALE, s) &&
            writeSetting(context, SettingsTable.GLOBAL, Settings.Global.ANIMATOR_DURATION_SCALE, s)
    }

    fun restorePreviousAnimations(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val w = prefs.getString(KEY_PREV_WIN_ANIM, "1.0") ?: "1.0"
        val t = prefs.getString(KEY_PREV_TRANS_ANIM, "1.0") ?: "1.0"
        val a = prefs.getString(KEY_PREV_ANIM_DUR, "1.0") ?: "1.0"
        return writeSetting(context, SettingsTable.GLOBAL, Settings.Global.WINDOW_ANIMATION_SCALE, w) &&
            writeSetting(context, SettingsTable.GLOBAL, Settings.Global.TRANSITION_ANIMATION_SCALE, t) &&
            writeSetting(context, SettingsTable.GLOBAL, Settings.Global.ANIMATOR_DURATION_SCALE, a)
    }

    fun applyDemoMode(context: Context, config: DemoModeConfig): Boolean {
        if (!writeSetting(context, SettingsTable.GLOBAL, "sysui_demo_allowed", "1")) return false
        return config.buildCommands().all { runShizukuShell(it) }
    }

    fun exitDemoMode(): Boolean = runShizukuShell(DemoModeConfig.EXIT_COMMAND)

    fun saveQsLayoutBackup(context: Context, name: String): QsLayoutBackup? {
        val tiles = parseQsTiles(readSetting(context, SettingsTable.SECURE, "sysui_qs_tiles"))
        if (tiles.isEmpty()) return null
        val backup = QsLayoutBackup(
            id = "qs_${System.currentTimeMillis()}",
            name = name.ifBlank { "QS Backup" },
            tiles = tiles,
            createdAtMs = System.currentTimeMillis()
        )
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val arr = runCatching { JSONArray(prefs.getString(KEY_QS_BACKUPS_JSON, "[]")) }.getOrDefault(JSONArray())
        arr.put(JSONObject().apply {
            put("id", backup.id)
            put("name", backup.name)
            put("tiles", JSONArray(backup.tiles))
            put("createdAtMs", backup.createdAtMs)
        })
        prefs.edit().putString(KEY_QS_BACKUPS_JSON, arr.toString()).apply()
        return backup
    }

    fun restoreQsLayoutBackup(context: Context, backup: QsLayoutBackup): Boolean =
        writeSetting(context, SettingsTable.SECURE, "sysui_qs_tiles", serializeQsTiles(backup.tiles))

    fun loadQsLayoutBackups(context: Context): List<QsLayoutBackup> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_QS_BACKUPS_JSON, "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val tilesArr = obj.optJSONArray("tiles") ?: continue
                val tiles = buildList {
                    for (j in 0 until tilesArr.length()) {
                        val t = tilesArr.optString(j).trim()
                        if (t.isNotEmpty()) add(t)
                    }
                }
                add(QsLayoutBackup(obj.optString("id"), obj.optString("name"), tiles, obj.optLong("createdAtMs")))
            }
        }
    }

    fun loadHistory(context: Context): List<SettingChangeEntry> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_HISTORY_JSON, "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val table = SettingsTable.entries.firstOrNull { it.cliName == obj.optString("table") } ?: continue
                val prev = if (obj.isNull("previousValue")) null else obj.optString("previousValue")
                add(SettingChangeEntry(table, obj.optString("key"), prev, obj.optString("newValue"), obj.optLong("timestampMs")))
            }
        }
    }

    private fun recordHistory(context: Context, entry: SettingChangeEntry) {
        val current = loadHistory(context).toMutableList()
        current.add(0, entry)
        val trimmed = current.take(MAX_HISTORY)
        val arr = JSONArray()
        trimmed.forEach { e ->
            arr.put(JSONObject().apply {
                put("table", e.table.cliName)
                put("key", e.key)
                put("previousValue", e.previousValue ?: JSONObject.NULL)
                put("newValue", e.newValue)
                put("timestampMs", e.timestampMs)
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HISTORY_JSON, arr.toString())
            .apply()
    }

    private fun runShizukuShell(command: String): Boolean {
        if (!hasShizukuPermission()) return false
        return runCatching {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val process = method.invoke(null, arrayOf("sh", "-c", command), null, null) as? Process
                ?: return false
            process.waitFor() == 0
        }.getOrDefault(false)
    }
}
