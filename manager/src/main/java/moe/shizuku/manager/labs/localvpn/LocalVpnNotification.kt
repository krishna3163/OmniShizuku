package moe.shizuku.manager.labs.localvpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import moe.shizuku.manager.R

object LocalVpnNotification {
    const val CHANNEL_ID = "local_vpn_lab_channel"
    const val NOTIFICATION_ID = 41602

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(CHANNEL_ID, "Local VPN Lab", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Ongoing status and emergency Stop control for OmniShizuku Local VPN Lab."
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun build(context: Context, state: LocalVpnRuntimeState): Notification {
        ensureChannel(context)
        val stopIntent = Intent(context, LocalVpnService::class.java).apply { action = LocalVpnService.ACTION_STOP }
        val stopPending = PendingIntent.getService(context, 101, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val isPaused = state.tunnelState == TunnelState.PAUSED
        val toggleAction = if (isPaused) LocalVpnService.ACTION_RESUME else LocalVpnService.ACTION_PAUSE
        val toggleLabel = if (isPaused) "Resume" else "Pause"
        val toggleIntent = Intent(context, LocalVpnService::class.java).apply { action = toggleAction }
        val togglePending = PendingIntent.getService(context, 102, toggleIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val dnsStatus = when {
            state.fallbackActive -> "Fallback DNS"
            state.encryptedDnsVerified -> "${state.activeDnsLabel} · TLS verified"
            else -> state.activeDnsLabel
        }
        val title = "Local VPN · ${state.tunnelState.label}"
        val text = "${state.engineCapability.label} · $dnsStatus · ${state.counters.dnsQueriesBlocked} blocked"

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ghost_lab)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, toggleLabel, togglePending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    fun update(context: Context, state: LocalVpnRuntimeState) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.notify(NOTIFICATION_ID, build(context, state)) }
    }
}
