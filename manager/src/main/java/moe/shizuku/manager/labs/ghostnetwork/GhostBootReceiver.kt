// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Restores Ghost Network alarms, ongoing notification, and active schedule windows
 * after device reboot, package update, or time/timezone change.
 */
class GhostBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }

        val appCtx = context.applicationContext
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                val now = System.currentTimeMillis()
                val isOn = GhostShellEngine.getIsOn(appCtx)
                val autoOffAtMs = GhostShellEngine.getAutoOffAtMs(appCtx)

                if (isOn && autoOffAtMs > 0L) {
                    if (now >= autoOffAtMs) {
                        GhostShellEngine.turnOff(appCtx)
                        GhostBackgroundController.cancelAutoOff(appCtx)
                    } else {
                        GhostBackgroundController.scheduleAutoOff(appCtx, autoOffAtMs)
                    }
                } else {
                    val activeWindow = GhostBackgroundController.findActiveScheduleWindow(appCtx, now)
                    if (activeWindow != null && !GhostShellEngine.getIsOn(appCtx)) {
                        val preset = GhostShellEngine.findPreset(appCtx, activeWindow.presetId)
                            ?: GhostShellEngine.findPreset(appCtx, GhostShellEngine.getActivePresetId(appCtx))
                            ?: GhostBuiltInCommandPresets.ALL.first()
                        val simMode = when {
                            activeWindow.targetSlots.containsAll(listOf(0, 1)) -> GhostSimSlotMode.ALL
                            activeWindow.targetSlots == listOf(1) -> GhostSimSlotMode.SIM_2
                            else -> GhostSimSlotMode.SIM_1
                        }
                        GhostShellEngine.turnOn(appCtx, preset, simMode)
                    }
                }

                GhostBackgroundController.scheduleNextWindowAlarm(appCtx, now)
                GhostBackgroundController.notifyStateChanged(appCtx)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
