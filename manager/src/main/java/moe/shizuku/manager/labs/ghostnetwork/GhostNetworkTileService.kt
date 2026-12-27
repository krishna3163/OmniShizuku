// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick Settings tile to toggle Ghost Mode directly from the notification shade.
 */
class GhostNetworkTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val tile = qsTile ?: return
        tile.state = Tile.STATE_UNAVAILABLE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = "Switching..."
        }
        tile.updateTile()

        val appCtx = applicationContext
        scope.launch {
            if (GhostShellEngine.getIsOn(appCtx)) {
                GhostShellEngine.turnOff(appCtx)
                GhostBackgroundController.cancelAutoOff(appCtx)
            } else {
                val preset = GhostShellEngine.findPreset(appCtx, GhostShellEngine.getActivePresetId(appCtx))
                    ?: GhostBuiltInCommandPresets.ALL.first()
                GhostShellEngine.turnOn(appCtx, preset, GhostShellEngine.getSimMode(appCtx))
            }
            GhostBackgroundController.notifyStateChanged(appCtx)
            refreshTile()
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val isOn = GhostShellEngine.getIsOn(applicationContext)
        tile.label = "Ghost Mode"
        tile.state = if (isOn) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (isOn) "Unreachable" else "Reachable"
        }
        tile.updateTile()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
