package moe.shizuku.manager.feature.plugin

import android.content.Context
import moe.shizuku.manager.ui.Detail

/**
 * Persists which built-in Labs features the user chose to remove/hide from the Labs catalog.
 *
 * Built-in features live inside the manager binary until extracted into separate plugin APKs,
 * so hiding them here gives users immediate install/uninstall-style control over their Labs tab
 * while always allowing one-tap restoration from Plugin Hub.
 */
object BuiltInLabVisibilityStore {

    private const val PREFS_NAME = "built_in_lab_visibility"
    private const val KEY_DISABLED_DETAILS = "disabled_details"

    fun loadDisabled(context: Context): Set<Detail> =
        parseDisabled(prefs(context).getStringSet(KEY_DISABLED_DETAILS, emptySet())?.toSet().orEmpty())

    fun isDisabled(context: Context, detail: Detail): Boolean =
        detail in loadDisabled(context)

    fun setDisabled(context: Context, detail: Detail, disabled: Boolean): Set<Detail> {
        val current = loadDisabled(context).toMutableSet()
        if (disabled) current.add(detail) else current.remove(detail)
        saveDisabled(context, current)
        return current
    }

    fun restoreAll(context: Context): Set<Detail> {
        saveDisabled(context, emptySet())
        return emptySet()
    }

    internal fun parseDisabled(rawNames: Set<String>): Set<Detail> =
        rawNames.mapNotNull { name ->
            runCatching { Detail.valueOf(name) }.getOrNull()
        }.toSet()

    private fun saveDisabled(context: Context, details: Set<Detail>) {
        prefs(context).edit()
            .putStringSet(KEY_DISABLED_DETAILS, details.map { it.name }.toSet())
            .apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
