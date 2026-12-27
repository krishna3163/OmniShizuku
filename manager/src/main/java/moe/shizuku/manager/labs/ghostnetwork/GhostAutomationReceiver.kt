// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Handles external automation broadcasts (Tasker, Automate, MacroDroid, adb) as well as
 * internal actions for the status notification button, auto turn-off alarm, schedule
 * window alarms, and home screen widget toggle.
 */
class GhostAutomationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pkg = context.packageName
        val isExternalTurnOn = action == "$pkg.action.GHOST_TURN_ON"
        val isExternalTurnOff = action == "$pkg.action.GHOST_TURN_OFF"
        val isExternalToggle = action == "$pkg.action.GHOST_TOGGLE"
        val isExternal = isExternalTurnOn || isExternalTurnOff || isExternalToggle

        if (isExternal && !GhostShellEngine.isAutomationEnabled(context)) {
            return
        }

        val appCtx = context.applicationContext
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                when (action) {
                    "$pkg.action.GHOST_TURN_ON" -> {
                        val timerMs = resolveTimerTargetMs(intent)
                        turnOn(appCtx, timerMs)
                    }
                    "$pkg.action.GHOST_TURN_OFF",
                    GhostBackgroundController.ACTION_INTERNAL_TURN_OFF,
                    GhostBackgroundController.ACTION_AUTO_OFF_ALARM -> {
                        GhostShellEngine.turnOff(appCtx)
                        GhostBackgroundController.cancelAutoOff(appCtx)
                        GhostBackgroundController.notifyStateChanged(appCtx)
                    }
                    "$pkg.action.GHOST_TOGGLE",
                    GhostBackgroundController.ACTION_WIDGET_TOGGLE -> {
                        if (GhostShellEngine.getIsOn(appCtx)) {
                            GhostShellEngine.turnOff(appCtx)
                            GhostBackgroundController.cancelAutoOff(appCtx)
                        } else {
                            val timerMs = if (isExternalToggle) resolveTimerTargetMs(intent) else 0L
                            turnOn(appCtx, timerMs)
                        }
                        GhostBackgroundController.notifyStateChanged(appCtx)
                    }
                    GhostBackgroundController.ACTION_SCHEDULE_ALARM -> {
                        val activeWindow = GhostBackgroundController.findActiveScheduleWindow(appCtx)
                        val isOn = GhostShellEngine.getIsOn(appCtx)
                        if (activeWindow != null && !isOn) {
                            val preset = GhostShellEngine.findPreset(appCtx, activeWindow.presetId)
                                ?: GhostShellEngine.findPreset(appCtx, GhostShellEngine.getActivePresetId(appCtx))
                                ?: GhostBuiltInCommandPresets.ALL.first()
                            val simMode = when {
                                activeWindow.targetSlots.containsAll(listOf(0, 1)) -> GhostSimSlotMode.ALL
                                activeWindow.targetSlots == listOf(1) -> GhostSimSlotMode.SIM_2
                                else -> GhostSimSlotMode.SIM_1
                            }
                            GhostShellEngine.turnOn(appCtx, preset, simMode)
                        } else if (activeWindow == null && isOn) {
                            GhostShellEngine.turnOff(appCtx)
                            GhostBackgroundController.cancelAutoOff(appCtx)
                        }
                        GhostBackgroundController.scheduleNextWindowAlarm(appCtx)
                        GhostBackgroundController.notifyStateChanged(appCtx)
                    }
                }
            } finally {
                pendingResult.finish()
                scope.cancel()
            }
        }
    }

    private suspend fun turnOn(context: Context, autoOffAtMs: Long) {
        val preset = GhostShellEngine.findPreset(context, GhostShellEngine.getActivePresetId(context))
            ?: GhostBuiltInCommandPresets.ALL.first()
        val simMode = GhostShellEngine.getSimMode(context)
        val outcome = GhostShellEngine.turnOn(context, preset, simMode)
        if (outcome !is GhostTurnOutcome.Failure && autoOffAtMs > System.currentTimeMillis()) {
            GhostShellEngine.setAutoOffAtMs(context, autoOffAtMs)
            GhostBackgroundController.scheduleAutoOff(context, autoOffAtMs)
        }
        GhostBackgroundController.notifyStateChanged(context)
    }

    private fun resolveTimerTargetMs(intent: Intent): Long {
        val now = System.currentTimeMillis()
        val extras = intent.extras ?: return 0L
        if (extras.containsKey("until")) {
            val raw = extras.getLong("until", 0L).takeIf { it > 0L }
                ?: extras.getDouble("until", 0.0).toLong()
            if (raw <= 0L) return 0L
            return if (raw < 10_000_000_000L) raw * 1000L else raw
        }
        if (extras.containsKey("seconds")) {
            val sec = extras.getLong("seconds", 0L).takeIf { it > 0L }
                ?: extras.getInt("seconds", 0).toLong()
            return if (sec > 0L) now + sec * 1000L else 0L
        }
        if (extras.containsKey("minutes")) {
            val minDouble = when (val v = extras.get("minutes")) {
                is Number -> v.toDouble()
                is String -> v.toDoubleOrNull() ?: 0.0
                else -> 0.0
            }
            return if (minDouble > 0.0) now + (minDouble * 60_000.0).toLong() else 0L
        }
        return 0L
    }
}
