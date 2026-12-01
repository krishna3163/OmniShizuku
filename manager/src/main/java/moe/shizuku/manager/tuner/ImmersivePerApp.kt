package moe.shizuku.manager.tuner

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.runShellCommand

/**
 * Immersive mode for chosen apps, and only chosen apps.
 *
 * `policy_control` takes one rule at a time, so the rule is rewritten when a listed app comes to
 * the front and the previous policy is put back when it leaves. The policy that was in force
 * before the first rule is stored when the feature is switched on, which is what makes leaving an
 * app restore the global setting rather than clearing it.
 *
 * The accessibility service reports the foreground app; nothing here polls, and with the feature
 * off this is one preference read.
 */
object ImmersivePerApp {

    enum class Mode(val label: String, val prefix: String) {
        FULL("Hide both bars", "immersive.full"),
        STATUS("Hide the status bar", "immersive.status"),
        NAVIGATION("Hide the navigation bar", "immersive.navigation")
    }

    private const val PREFS = "systemui_tuner_per_app"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_MODE = "mode"
    private const val KEY_PACKAGES = "packages"
    private const val KEY_BASE_POLICY = "base_policy"
    private const val KEY_APPLIED = "applied"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    /** Switches the feature on, recording the policy that is in force so it can be put back. */
    suspend fun setEnabled(context: Context, enabled: Boolean) = withContext(Dispatchers.IO) {
        val store = prefs(context)
        if (enabled) {
            val base = SystemSettingsManager.getSetting(
                SystemSettingsManager.Table.GLOBAL,
                "policy_control"
            ).orEmpty()
            store.edit().putBoolean(KEY_ENABLED, true).putString(KEY_BASE_POLICY, base).apply()
        } else {
            store.edit().putBoolean(KEY_ENABLED, false).apply()
            restoreBase(context)
        }
    }

    fun getMode(context: Context): Mode =
        Mode.entries.getOrElse(prefs(context).getInt(KEY_MODE, 0)) { Mode.FULL }

    fun setMode(context: Context, mode: Mode) {
        prefs(context).edit().putInt(KEY_MODE, mode.ordinal).apply()
    }

    fun getPackages(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_PACKAGES, emptySet()) ?: emptySet()

    fun toggleApp(context: Context, packageName: String) {
        val current = getPackages(context).toMutableSet()
        if (!current.remove(packageName)) current.add(packageName)
        prefs(context).edit().putStringSet(KEY_PACKAGES, current).apply()
    }

    fun clearApps(context: Context) {
        prefs(context).edit().remove(KEY_PACKAGES).apply()
    }

    /**
     * The foreground hook. True when a rule was written or taken back, false when nothing changed -
     * the caller is on the accessibility service's IO scope and this must stay cheap.
     */
    suspend fun onForegroundPackage(context: Context, packageName: String): Boolean =
        withContext(Dispatchers.IO) {
            val store = prefs(context)
            if (!store.getBoolean(KEY_ENABLED, false)) return@withContext false

            val applied = store.getString(KEY_APPLIED, null)
            if (packageName == context.packageName) return@withContext false

            if (packageName in getPackages(context)) {
                if (applied == packageName) return@withContext false
                val rule = "${getMode(context).prefix}=$packageName"
                val written = SystemSettingsManager.putSetting(
                    SystemSettingsManager.Table.GLOBAL,
                    "policy_control",
                    rule
                )
                if (written) store.edit().putString(KEY_APPLIED, packageName).apply()
                return@withContext written
            }

            if (applied != null) {
                restoreBase(context)
                store.edit().remove(KEY_APPLIED).apply()
                return@withContext true
            }
            false
        }

    /** Puts back the policy that was in force before per-app rules started. */
    private suspend fun restoreBase(context: Context) {
        val base = prefs(context).getString(KEY_BASE_POLICY, "").orEmpty()
        if (base.isBlank()) {
            runShellCommand("settings delete global policy_control")
        } else {
            SystemSettingsManager.putSetting(
                SystemSettingsManager.Table.GLOBAL,
                "policy_control",
                base
            )
        }
        prefs(context).edit().remove(KEY_APPLIED).apply()
    }
}
