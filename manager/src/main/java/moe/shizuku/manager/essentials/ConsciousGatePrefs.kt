package moe.shizuku.manager.essentials

import android.content.Context

object ConsciousGatePrefs {
    const val PREFS_NAME = "conscious_gate"

    const val KEY_ENABLED = "enabled"
    const val KEY_GATED_APPS = "gated_apps"
    const val KEY_PAUSE_DELAY_SECONDS = "pause_delay_seconds"
    const val KEY_REAPPEAR_AFTER_USAGE = "reappear_after_usage"
    const val KEY_FEEL_EVERY_WASTED_SECOND = "feel_every_wasted_second"
    const val KEY_TITLE = "title"
    const val KEY_MESSAGE = "message"

    fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
