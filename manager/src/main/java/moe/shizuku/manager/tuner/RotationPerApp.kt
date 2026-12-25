package moe.shizuku.manager.tuner

import android.content.Context
import android.provider.Settings
import android.view.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.runShellCommand
import org.json.JSONObject

/**
 * Per-app screen rotation rules, driven by the accessibility service's foreground package hook.
 *
 * Mirrors [ImmersivePerApp]: when a configured app comes to the front, the current system
 * `accelerometer_rotation` and `user_rotation` values are saved (if not already holding an
 * override), the app's rotation mode is applied, and leaving to an unconfigured app restores the
 * previous system settings.
 *
 * Writes go directly through [Settings.System] when `WRITE_SETTINGS` is granted, falling back to
 * privileged shell (`settings put system ...`) via Shizuku / root otherwise.
 */
object RotationPerApp {

    enum class Mode(
        val label: String,
        val shortLabel: String,
        val description: String,
        val autoRotate: Boolean,
        val userRotation: Int?
    ) {
        AUTO(
            label = "Auto",
            shortLabel = "Auto",
            description = "Follows the system rotation sensor",
            autoRotate = true,
            userRotation = null
        ),
        PORTRAIT(
            label = "Portrait",
            shortLabel = "Portrait",
            description = "Holds the display upright while open",
            autoRotate = false,
            userRotation = Surface.ROTATION_0
        ),
        LANDSCAPE(
            label = "Landscape",
            shortLabel = "Landscape",
            description = "Holds the display in landscape while open",
            autoRotate = false,
            userRotation = Surface.ROTATION_90
        ),
        REVERSE_PORTRAIT(
            label = "Reverse Portrait",
            shortLabel = "Rev. Portrait",
            description = "Holds the display upside down while open",
            autoRotate = false,
            userRotation = Surface.ROTATION_180
        ),
        REVERSE_LANDSCAPE(
            label = "Reverse Landscape",
            shortLabel = "Rev. Landscape",
            description = "Holds the display in reverse landscape",
            autoRotate = false,
            userRotation = Surface.ROTATION_270
        );

        companion object {
            fun fromName(name: String?): Mode? =
                if (name.isNullOrBlank()) null else entries.firstOrNull { it.name == name }
        }
    }

    private const val PREFS = "rotation_per_app"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_RULES = "rules"
    private const val KEY_BASE_AUTO = "base_auto_rotation"
    private const val KEY_BASE_USER = "base_user_rotation"
    private const val KEY_APPLIED = "applied_package"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, false)

    suspend fun setEnabled(context: Context, enabled: Boolean) = withContext(Dispatchers.IO) {
        val store = prefs(context)
        if (enabled) {
            store.edit().putBoolean(KEY_ENABLED, true).apply()
            snapshotBase(context)
        } else {
            store.edit().putBoolean(KEY_ENABLED, false).apply()
            if (store.getString(KEY_APPLIED, null) != null) {
                restoreBase(context)
                store.edit().remove(KEY_APPLIED).apply()
            }
        }
    }

    fun getRules(context: Context): Map<String, Mode> {
        val raw = prefs(context).getString(KEY_RULES, null) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { pkg ->
                    Mode.fromName(json.optString(pkg, null))?.let { mode ->
                        put(pkg, mode)
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun getModeForApp(context: Context, packageName: String): Mode? =
        getRules(context)[packageName]

    fun getConfiguredCount(context: Context): Int = getRules(context).size

    fun setAppMode(context: Context, packageName: String, mode: Mode?) {
        val updated = getRules(context).toMutableMap()
        if (mode == null) {
            updated.remove(packageName)
        } else {
            updated[packageName] = mode
        }
        val json = JSONObject()
        updated.forEach { (pkg, m) -> json.put(pkg, m.name) }
        prefs(context).edit().putString(KEY_RULES, json.toString()).apply()
    }

    suspend fun clearAllRules(context: Context) = withContext(Dispatchers.IO) {
        val store = prefs(context)
        val wasApplied = store.getString(KEY_APPLIED, null) != null
        store.edit().remove(KEY_RULES).apply()
        if (wasApplied) {
            restoreBase(context)
            store.edit().remove(KEY_APPLIED).apply()
        }
    }

    fun canWriteSystemSettings(context: Context): Boolean =
        Settings.System.canWrite(context)

    /**
     * Foreground hook called by `EssentialsAccessibilityService` on `TYPE_WINDOW_STATE_CHANGED`.
     * Cheap single preference read when disabled.
     */
    suspend fun onForegroundPackage(context: Context, packageName: String): Boolean =
        withContext(Dispatchers.IO) {
            val store = prefs(context)
            if (!store.getBoolean(KEY_ENABLED, false)) return@withContext false
            if (packageName == context.packageName) return@withContext false

            val applied = store.getString(KEY_APPLIED, null)
            val rule = getRules(context)[packageName]

            if (rule != null) {
                if (applied == packageName) return@withContext false
                if (applied == null) {
                    snapshotBase(context)
                }
                val ok = applyMode(context, rule)
                if (ok) {
                    store.edit().putString(KEY_APPLIED, packageName).apply()
                }
                return@withContext ok
            }

            if (applied != null) {
                val restored = restoreBase(context)
                store.edit().remove(KEY_APPLIED).apply()
                return@withContext restored
            }
            false
        }

    private fun snapshotBase(context: Context) {
        val auto = readSystemInt(context, Settings.System.ACCELEROMETER_ROTATION, 0)
        val user = readSystemInt(context, Settings.System.USER_ROTATION, Surface.ROTATION_0)
        prefs(context).edit()
            .putInt(KEY_BASE_AUTO, auto)
            .putInt(KEY_BASE_USER, user)
            .apply()
    }

    private fun applyMode(context: Context, mode: Mode): Boolean {
        val autoOk = writeSystemInt(
            context,
            Settings.System.ACCELEROMETER_ROTATION,
            if (mode.autoRotate) 1 else 0
        )
        val rot = mode.userRotation
        return if (rot != null) {
            val userOk = writeSystemInt(context, Settings.System.USER_ROTATION, rot)
            autoOk && userOk
        } else {
            autoOk
        }
    }

    private fun restoreBase(context: Context): Boolean {
        val store = prefs(context)
        val baseAuto = store.getInt(KEY_BASE_AUTO, 0)
        val baseUser = store.getInt(KEY_BASE_USER, Surface.ROTATION_0)
        val autoOk = writeSystemInt(context, Settings.System.ACCELEROMETER_ROTATION, baseAuto)
        val userOk = writeSystemInt(context, Settings.System.USER_ROTATION, baseUser)
        return autoOk && userOk
    }

    private fun readSystemInt(context: Context, key: String, fallback: Int): Int {
        runCatching {
            return Settings.System.getInt(context.contentResolver, key, fallback)
        }
        val out = runShellCommand("settings get system $key")?.trim()
        return out?.toIntOrNull() ?: fallback
    }

    private fun writeSystemInt(context: Context, key: String, value: Int): Boolean {
        if (Settings.System.canWrite(context)) {
            val ok = runCatching {
                Settings.System.putInt(context.contentResolver, key, value)
            }.getOrDefault(false)
            if (ok) return true
        }
        return runShellCommand("settings put system $key $value") != null
    }
}
