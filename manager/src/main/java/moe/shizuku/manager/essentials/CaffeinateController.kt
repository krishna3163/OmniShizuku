/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Domain Layer Models & Registries
 * File: CaffeinateController.kt
 * Description: Domain model and business logic entry for CaffeinateController.kt.
 */

package moe.shizuku.manager.essentials

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.service.quicksettings.TileService
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.shizuku.manager.tile.CaffeinateTileService

object CaffeinateController {

    val coordinator = CaffeinateCoordinator()
    val snapshot: CaffeinateSnapshot get() = coordinator.snapshot

    // Compose state properties preserved for UI/Tile observation
    val isActive = mutableStateOf(false)
    val isStarting = mutableStateOf(false)
    val startingTimeLeft = androidx.compose.runtime.mutableIntStateOf(0)
    val selectedTimeout = mutableStateOf(5)
    val endTime = androidx.compose.runtime.mutableLongStateOf(0L)
    val durationMillis = androidx.compose.runtime.mutableLongStateOf(0L)

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var startingJob: Job? = null
    private var screenOffReceiver: BroadcastReceiver? = null

    val timeoutPresets = listOf(5, 10, 30, 60, -1)
    private const val ACTIVE_TIMEOUT_KEY = "active_timeout"

    init {
        coordinator.addListener { _, new, _ ->
            isActive.value = new.isActive
            isStarting.value = new.isStarting
            startingTimeLeft.value = new.selectionSecondsRemaining
            selectedTimeout.value = new.selectedTimeoutMinutes
            durationMillis.value = new.totalActiveDurationMillis
            endTime.value = new.deadlineMonotonicMs
        }
    }

    fun check(context: Context) {
        val serviceRunning = isWakeLockServiceRunning(context)
        if (serviceRunning && !coordinator.isRunning) {
            val prefs = context.getSharedPreferences("caffeinate_prefs", Context.MODE_PRIVATE)
            val timeout = prefs.getInt(ACTIVE_TIMEOUT_KEY, prefs.getInt("default_timeout", -1))
            coordinator.transition(
                CaffeinateEvent.StartSelection(
                    generation = coordinator.nextGeneration(),
                    timeoutMinutes = timeout,
                    skipCountdown = true,
                    abortOnScreenOff = getAbortOnScreenOff(context),
                    currentTimeMs = SystemClock.elapsedRealtime()
                )
            )
        }
        isActive.value = coordinator.isActive || serviceRunning
    }

    fun toggle(context: Context) {
        if (coordinator.isRunning || isActive.value || isStarting.value) {
            cancelAll(context)
        } else {
            startSelection(context)
        }
        refreshTile(context)
    }

    /**
     * Cycles tile state: Off -> 5m -> 10m -> 30m -> 1h (60m) -> Infinite (-1) -> Off.
     */
    fun cycleOrStart(context: Context) {
        if (!coordinator.isRunning && !isActive.value && !isStarting.value) {
            startFor(context, getEnabledPresets(context).firstOrNull() ?: timeoutPresets.first())
            refreshTile(context)
            return
        }
        cycleTimeout(context)
        refreshTile(context)
    }

    fun start(context: Context) {
        startingJob?.cancel()
        val gen = coordinator.nextGeneration()
        coordinator.transition(
            CaffeinateEvent.StartSelection(
                generation = gen,
                timeoutMinutes = -1,
                skipCountdown = true,
                currentTimeMs = SystemClock.elapsedRealtime()
            )
        )
        startService(context)
    }

    fun startFor(context: Context, timeoutMinutes: Int) {
        require(timeoutMinutes == -1 || timeoutMinutes > 0)
        startingJob?.cancel()

        val skip = isSkipCountdownEnabled(context)
        val gen = coordinator.nextGeneration()
        val abortScreenOff = getAbortOnScreenOff(context)
        val updateActiveSession = coordinator.isActive || (isActive.value && isWakeLockServiceRunning(context))

        coordinator.transition(
            CaffeinateEvent.StartSelection(
                generation = gen,
                timeoutMinutes = timeoutMinutes,
                countdownSeconds = 5,
                skipCountdown = skip || updateActiveSession,
                abortOnScreenOff = abortScreenOff,
                currentTimeMs = SystemClock.elapsedRealtime()
            )
        )

        registerScreenOffReceiver(context)

        if (skip || updateActiveSession) {
            startService(context)
            return
        }
        resetSelectionTimer(context, gen)
    }

    private fun refreshTile(context: Context) {
        TileService.requestListeningState(
            context,
            ComponentName(context, CaffeinateTileService::class.java),
        )
    }

    private fun startSelection(context: Context) {
        val enabledPresets = getEnabledPresets(context)
        if (enabledPresets.isEmpty()) return

        val sortedPresets = timeoutPresets.filter { enabledPresets.contains(it) }
        val targetTimeout = sortedPresets.firstOrNull() ?: timeoutPresets.first()

        startFor(context, targetTimeout)
    }

    private fun registerScreenOffReceiver(context: Context) {
        if (screenOffReceiver != null) return
        val appContext = context.applicationContext
        if (!getAbortOnScreenOff(appContext)) return

        screenOffReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    coordinator.onScreenOff(SystemClock.elapsedRealtime())
                    cancelAll(appContext)
                }
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            appContext,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED
        )
    }

    private fun unregisterScreenOffReceiver(context: Context) {
        val appContext = context.applicationContext
        screenOffReceiver?.let {
            runCatching { appContext.unregisterReceiver(it) }
        }
        screenOffReceiver = null
    }

    fun cycleTimeout(context: Context) {
        if (!coordinator.isStarting && !coordinator.isActive && !isStarting.value && !isActive.value) return

        val wasActive = coordinator.isActive || isActive.value
        val enabledPresets = getEnabledPresets(context).ifEmpty { timeoutPresets }
        val currentTimeout = if (wasActive) coordinator.snapshot.selectedTimeoutMinutes else selectedTimeout.value
        if (currentTimeout in enabledPresets && currentTimeout == enabledPresets.last()) {
            cancelAll(context)
            return
        }
        coordinator.transition(
            CaffeinateEvent.CycleTimeout(
                availablePresets = enabledPresets,
                resetCountdownSeconds = 5,
                currentTimeMs = SystemClock.elapsedRealtime()
            )
        )

        if (wasActive) {
            startService(context)
        } else {
            resetSelectionTimer(context, coordinator.generation)
        }

        refreshTile(context)
    }

    private fun resetSelectionTimer(context: Context, generation: Long) {
        startingJob?.cancel()
        startingJob = scope.launch {
            for (sec in 4 downTo 0) {
                delay(1000L)
                if (coordinator.generation != generation) return@launch
                coordinator.transition(CaffeinateEvent.SelectionTick(sec))
                refreshTile(context)
            }
            if (coordinator.generation == generation) {
                coordinator.transition(CaffeinateEvent.SelectionConfirmed(SystemClock.elapsedRealtime()))
                startService(context)
            }
        }
    }

    private fun startService(context: Context) {
        unregisterScreenOffReceiver(context)
        val timeout = coordinator.snapshot.selectedTimeoutMinutes
        context.getSharedPreferences("caffeinate_prefs", Context.MODE_PRIVATE)
            .edit()
            .putInt(ACTIVE_TIMEOUT_KEY, timeout)
            .apply()
        val intent = Intent(context, CaffeinateWakeLockService::class.java).apply {
            putExtra("timeout_minutes", timeout)
            putExtra("generation", coordinator.generation)
        }
        ContextCompat.startForegroundService(context, intent)
        refreshTile(context)
    }

    fun cancelAll(context: Context) {
        unregisterScreenOffReceiver(context)
        startingJob?.cancel()
        coordinator.stop("User requested cancel")
        context.getSharedPreferences("caffeinate_prefs", Context.MODE_PRIVATE)
            .edit()
            .remove(ACTIVE_TIMEOUT_KEY)
            .apply()
        context.stopService(Intent(context, CaffeinateWakeLockService::class.java))
        refreshTile(context)
    }

    fun getEnabledPresets(context: Context): List<Int> {
        val prefs = context.getSharedPreferences("caffeinate_prefs", Context.MODE_PRIVATE)
        val savedPresets = prefs.getStringSet("enabled_presets", timeoutPresets.map { it.toString() }.toSet())
        val enabled = savedPresets.orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
        return timeoutPresets.filter { it in enabled }
    }

    fun setEnabledPresets(context: Context, presets: Set<Int>) {
        val supported = presets.intersect(timeoutPresets.toSet())
        require(supported.isNotEmpty())
        context.getSharedPreferences("caffeinate_prefs", Context.MODE_PRIVATE)
            .edit()
            .putStringSet("enabled_presets", supported.map { it.toString() }.toSet())
            .apply()
    }

    private fun isSkipCountdownEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences("caffeinate_prefs", Context.MODE_PRIVATE)
        return prefs.getBoolean("skip_countdown", false)
    }

    private fun getAbortOnScreenOff(context: Context): Boolean {
        val prefs = context.getSharedPreferences("caffeinate_prefs", Context.MODE_PRIVATE)
        return prefs.getBoolean("abort_screen_off", true)
    }

    @Suppress("DEPRECATION")
    private fun isWakeLockServiceRunning(context: Context): Boolean {
        return try {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
            for (service in manager.getRunningServices(100)) {
                if (CaffeinateWakeLockService::class.java.name == service.service.className) {
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }
}
