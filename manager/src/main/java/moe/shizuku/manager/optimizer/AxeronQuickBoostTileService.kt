package moe.shizuku.manager.optimizer

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

/**
 * Quick Settings Tile for one-tap RAM compaction, cache trimming, and temp cleanup
 * using the Axeron Gaming Optimizer engine via Shizuku.
 */
class AxeronQuickBoostTileService : TileService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        updateTile(Tile.STATE_INACTIVE, "Quick Boost", "Tap to optimize")
    }

    override fun onClick() {
        super.onClick()
        val shizukuReady = runCatching {
            Shizuku.pingBinder() &&
                Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        if (!shizukuReady) {
            updateTile(Tile.STATE_UNAVAILABLE, "Quick Boost", "Start Shizuku first")
            return
        }

        updateTile(Tile.STATE_ACTIVE, "Boosting...", "Cleaning memory")
        serviceScope.launch {
            val outcome = AxeronRyTuneEngine.runQuickBoost()
            if (outcome.ok) {
                updateTile(Tile.STATE_ACTIVE, "Boosted", "Memory trimmed")
            } else {
                updateTile(Tile.STATE_INACTIVE, "Boost Failed", "Retry")
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun updateTile(state: Int, label: String, subtitle: String) {
        val tile = qsTile ?: return
        tile.state = state
        tile.label = label
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitle
        }
        tile.updateTile()
    }
}
