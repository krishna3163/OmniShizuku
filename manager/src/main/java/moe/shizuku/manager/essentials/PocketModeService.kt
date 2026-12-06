package moe.shizuku.manager.essentials

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import androidx.core.content.ContextCompat
import moe.shizuku.manager.essentials.service.EssentialsAccessibilityService
import moe.shizuku.manager.essentials.service.PocketModeController

/**
 * Fallback background host for [PocketModeController] when the user has not enabled
 * [EssentialsAccessibilityService]. Guarantees full cleanup in [onDestroy] and on [Intent.ACTION_SCREEN_OFF]
 * so the overlay can never remain stuck on screen.
 */
class PocketModeService : Service() {

    private var controller: PocketModeController? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> controller?.onScreenOff()
                Intent.ACTION_SCREEN_ON -> controller?.onScreenOn()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        controller = PocketModeController(
            context = this,
            useAccessibilityOverlay = { false },
            onAutoLockScreen = { EssentialsAccessibilityService.lockScreenNow() },
        )
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (EssentialsAccessibilityService.isConnected()) {
            // Accessibility service owns PocketModeController when active; avoid double overlays.
            stopSelf()
            return START_NOT_STICKY
        }
        controller?.reload()
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        controller?.destroy()
        controller = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(context: Context) {
            runCatching { context.startService(Intent(context, PocketModeService::class.java)) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, PocketModeService::class.java)) }
        }
    }
}
