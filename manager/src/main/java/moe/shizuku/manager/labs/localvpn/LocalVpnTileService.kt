package moe.shizuku.manager.labs.localvpn

import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import moe.shizuku.manager.R

@RequiresApi(Build.VERSION_CODES.N)
class LocalVpnTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val active = LocalVpnStateHolder.state.value.tunnelState.isActive
        if (active) {
            LocalVpnService.stop(this)
        } else {
            val prepareIntent = VpnService.prepare(this)
            if (prepareIntent != null) {
                prepareIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(prepareIntent)
            } else {
                LocalVpnService.start(this)
            }
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val state = LocalVpnStateHolder.state.value
        tile.label = getString(R.string.tile_local_vpn)
        tile.state = if (state.tunnelState.isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = state.tunnelState.label
        }
        tile.updateTile()
    }
}
