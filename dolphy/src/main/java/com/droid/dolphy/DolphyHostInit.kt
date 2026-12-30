package com.droid.dolphy

import android.content.Context
import android.util.Log
import com.droid.dolphy.plugin.PluginDownloadPolicy
import com.droid.dolphy.plugin.PluginManager

/**
 * Replaces DolphyApplication.onCreate() when Dolphy is embedded as a library inside OmniShizuku,
 * so OmniShizuku keeps its own Application class.
 */
object DolphyHostInit {
    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appContext = context.applicationContext
            val policyOk = runCatching { PluginDownloadPolicy.initialize(appContext) }
                .onFailure { Log.e("DolphyHostInit", "PluginDownloadPolicy init failed", it) }
                .isSuccess
            val managerOk = runCatching { PluginManager.initialize(appContext) }
                .onFailure { Log.e("DolphyHostInit", "PluginManager init failed", it) }
                .isSuccess
            initialized = policyOk && managerOk
        }
    }
}
