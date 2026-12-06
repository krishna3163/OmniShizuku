package com.droid.dolphy

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import java.util.Locale

/**
 * English-only locale handling for the integrated Dolphy module.
 *
 * The upstream Dolphy app defaulted to Russian ("ru") and shipped a values-ru locale.
 * That support is removed here: the module always resolves to English, no language
 * preference is read, and no Russian resources are bundled.
 */
object AppLocale {
    fun getString(context: Context, id: Int, vararg args: Any): String = context.getString(id, *args)

    fun wrap(context: Context): Context {
        val locale = Locale.forLanguageTag("en")
        Locale.setDefault(locale)

        val config = Configuration(context.resources.configuration)
        config.setLocales(android.os.LocaleList(locale))

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            context.createConfigurationContext(config)
        } else {
            @Suppress("DEPRECATION")
            context.resources.updateConfiguration(config, context.resources.displayMetrics)
            context
        }
    }
}
