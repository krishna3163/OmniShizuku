package com.droid.dolphy

import android.content.Context
import androidx.annotation.StringRes

/**
 * Provides localized string resolution for non-Composable Dolphy engines and ViewModels.
 */
object DolphyStrings {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun get(@StringRes resId: Int, vararg args: Any): String {
        val ctx = appContext ?: return ""
        return if (args.isEmpty()) ctx.getString(resId) else ctx.getString(resId, *args)
    }
}
