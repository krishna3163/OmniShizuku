package com.droid.dolphy

import android.content.Context
import android.util.Log
import com.droid.dolphy.plugin.PluginDownloadPolicy
import com.droid.dolphy.plugin.PluginManager
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Replaces DolphyApplication.onCreate() when Dolphy is embedded as a library inside OmniShizuku,
 * so OmniShizuku keeps its own Application class.
 */
object DolphyHostInit {
    private val initialized = AtomicBoolean(false)

    fun ensureInitialized(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        runCatching { PluginDownloadPolicy.initialize(appContext) }
            .onFailure { Log.e("DolphyHostInit", "PluginDownloadPolicy init failed", it) }
        runCatching { PluginManager.initialize(appContext) }
            .onFailure { Log.e("DolphyHostInit", "PluginManager init failed", it) }
    }
}
