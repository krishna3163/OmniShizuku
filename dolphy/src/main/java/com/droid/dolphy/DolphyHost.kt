package com.droid.dolphy

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.droid.dolphy.nfc.NfcViewModel
import com.droid.dolphy.nfc.NfcViewModelFactory
import com.droid.dolphy.plugin.PluginDownloadPolicy
import com.droid.dolphy.plugin.PluginManager

/**
 * Process-wide setup for the integrated Dolphy module.
 *
 * Dolphy used to do this in its own `DolphyApplication`. OmniShizuku owns the single
 * Application of the installed app, so the same work is exposed here and called once
 * from OmniShizuku's Application (and defensively when the tab is opened).
 */
object DolphyModule {

    @Volatile
    private var initialized = false

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
        }
        val app = context.applicationContext

        runCatching { PluginDownloadPolicy.initialize(app) }
            .onFailure { android.util.Log.e("DolphyModule", "PluginDownloadPolicy init failed", it) }

        // Crash recovery: a plugin that took the process down must not keep doing it.
        runCatching {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                val log = buildString {
                    append("Thread: ")
                    append(thread.name)
                    append('\n')
                    append("Time: ")
                    append(java.time.Instant.now().toString())
                    append('\n')
                    append(android.util.Log.getStackTraceString(throwable))
                }
                runCatching { java.io.File(app.filesDir, "crash_stack.txt").writeText(log) }
                if (PluginManager.autoSafeModeOnCrash.value && PluginManager.hasRunningPlugins()) {
                    PluginManager.activateSafeModeFromCrash(app, log)
                }
                previous?.uncaughtException(thread, throwable)
            }
        }

        runCatching { PluginManager.initialize(app) }
            .onFailure { android.util.Log.e("DolphyModule", "Plugin init failed", it) }

        runCatching { DolphyRepository.initializeNewUser(app) }
    }
}

/**
 * The Dolphy UI, hosted inside one of OmniShizuku's tabs.
 *
 * This is the same composable tree Dolphy's own `MainActivity` sets as its content
 * (`DolphyTheme` + `MainScreen`, which owns Dolphy's navigation graph and its screens),
 * so every Dolphy screen, plugin runtime and hardware integration is the original one.
 */
@Composable
fun DolphyHost() {
    val context = LocalContext.current
    val application = context.applicationContext as Application

    DolphyModule.initialize(context)

    val spamViewModel: SpamViewModel = viewModel(factory = SpamViewModelFactory(application))
    val dolphyViewModel: DolphyViewModel = viewModel(factory = DolphyViewModelFactory(application))
    val nfcViewModel: NfcViewModel = viewModel(factory = NfcViewModelFactory(application))

    val pendingNavRoute = remember { mutableStateOf<String?>(null) }
    val pendingPluginUri = remember { mutableStateOf<String?>(null) }

    val isDarkTheme by spamViewModel.isDarkTheme.collectAsState()
    val accentColor by spamViewModel.accentColor.collectAsState()
    val isAdaptiveColor by spamViewModel.isAdaptiveColor.collectAsState()
    val flipperFontEnabled by spamViewModel.flipperFontEnabled.collectAsState()
    val flipperFontScale by spamViewModel.flipperFontScale.collectAsState()
    val animatedBackgroundEnabled by spamViewModel.animatedBackgroundEnabled.collectAsState()
    val expressiveEnabled by spamViewModel.expressiveEnabled.collectAsState()
    val uiScale by spamViewModel.uiScale.collectAsState()
    val performanceModeEnabled by spamViewModel.performanceModeEnabled.collectAsState()

    DolphyTheme(
        darkTheme = isDarkTheme,
        accentColor = accentColor,
        isAdaptiveColor = isAdaptiveColor,
        useFlipperFont = flipperFontEnabled,
        flipperFontScale = flipperFontScale,
        uiScale = uiScale,
        animatedBackgroundEnabled = animatedBackgroundEnabled && !performanceModeEnabled,
        expressiveEnabled = expressiveEnabled && !performanceModeEnabled,
    ) {
        MainScreen(
            spamViewModel = spamViewModel,
            dolphyViewModel = dolphyViewModel,
            nfcViewModel = nfcViewModel,
            pendingNavRoute = pendingNavRoute,
            pendingPluginUri = pendingPluginUri,
        )
    }
}
