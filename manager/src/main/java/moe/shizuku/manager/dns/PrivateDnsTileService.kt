package moe.shizuku.manager.dns

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import moe.shizuku.manager.R

@RequiresApi(Build.VERSION_CODES.N)
class PrivateDnsTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            val (ok, label) = PrivateDnsManager.cycleNextDns(this@PrivateDnsTileService)
            if (ok) {
                updateTileState(label)
            } else {
                android.widget.Toast.makeText(
                    this@PrivateDnsTileService,
                    label,
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                updateTileState()
            }
        }
    }

    private fun updateTileState(forcedSubtitle: String? = null) {
        val tile = qsTile ?: return
        scope.launch {
            val mode = PrivateDnsManager.getCurrentMode()
            val host = PrivateDnsManager.getCurrentHostname()

            val subtitle = forcedSubtitle ?: when (mode) {
                PrivateDnsManager.DnsMode.OFF -> "Off"
                PrivateDnsManager.DnsMode.AUTOMATIC -> "Automatic"
                PrivateDnsManager.DnsMode.CUSTOM -> host?.substringBefore('.') ?: "Custom"
            }

            val iconRes = when (mode) {
                PrivateDnsManager.DnsMode.OFF -> R.drawable.ic_dns_off
                PrivateDnsManager.DnsMode.AUTOMATIC -> R.drawable.ic_dns_auto
                PrivateDnsManager.DnsMode.CUSTOM -> R.drawable.ic_dns_on
            }

            tile.state = if (mode == PrivateDnsManager.DnsMode.OFF) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            tile.label = "Private DNS"
            tile.icon = Icon.createWithResource(this@PrivateDnsTileService, iconRes)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = subtitle
            }
            tile.updateTile()
        }
    }
}
