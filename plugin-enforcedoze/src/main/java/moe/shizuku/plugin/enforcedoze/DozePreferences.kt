package moe.shizuku.plugin.enforcedoze

import android.content.Context
import android.content.SharedPreferences

internal object DozePreferences {
    private const val PREF_NAME = "enforcedoze_prefs"

    fun get(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
}
