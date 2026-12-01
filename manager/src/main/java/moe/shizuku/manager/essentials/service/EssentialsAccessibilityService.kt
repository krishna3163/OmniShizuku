package moe.shizuku.manager.essentials.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import moe.shizuku.manager.agy.AgyCliEngine
import moe.shizuku.manager.dnd.AutoDndManager
import moe.shizuku.manager.essentials.IslandService
import rikka.shizuku.Shizuku

/**
 * Unified Accessibility coordinator for OmniShizuku Essentials modules (#1895/#1899/#1861/#1740 parity).
 * Hosts Pocket Mode, Smart Pixels, Notification Edge Lighting, Volume Button Remap, and Dynamic Island
 * using TYPE_ACCESSIBILITY_OVERLAY where active, tearing everything down cleanly on screen-off/unbind.
 */
class EssentialsAccessibilityService : AccessibilityService() {

    private var pocketMode: PocketModeController? = null
    private var smartPixels: SmartPixelsController? = null
    private var edgeLighting: EdgeLightingOverlayController? = null
    private var flashlightPulse: FlashlightPulseController? = null
    private var buttonRemap: ButtonRemapController? = null
    private var islandOverlay: IslandOverlayController? = null

    @Volatile
    private var torchEnabled = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoDndScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    EssentialsHealth.recordScreenOff()
                    pocketMode?.onScreenOff()
                    islandOverlay?.onScreenOff()
                }
                Intent.ACTION_SCREEN_ON -> {
                    EssentialsHealth.recordScreenOn()
                    edgeLighting?.onScreenOn()
                    pocketMode?.onScreenOn()
                    islandOverlay?.onScreenOn()
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val pct = if (level >= 0) (level * 100) / scale else -1
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL ||
                        plugged != 0
                    if (pct in 0..100) {
                        IslandStateStore.updateBattery(pct, charging, plugged)
                    }
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        val useAccOverlay = { true }
        pocketMode = PocketModeController(
            context = this,
            useAccessibilityOverlay = useAccOverlay,
            onAutoLockScreen = { performLockAction() },
        )
        smartPixels = SmartPixelsController(this, useAccOverlay)
        edgeLighting = EdgeLightingOverlayController(this, useAccOverlay)
        flashlightPulse = FlashlightPulseController(this)
        buttonRemap = ButtonRemapController(this) { toggleTorchSafe() }
        islandOverlay = IslandOverlayController(this, useAccOverlay)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        reloadAllControllers()
        Log.i(TAG, "EssentialsAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            buttonRemap?.isVolumeDialogVisible =
                pkg == "com.android.systemui" &&
                event.className?.toString()?.contains("VolumeDialog", ignoreCase = true) == true

            // Auto DND app rules: the manager returns immediately unless rules are enabled and
            // the foreground package actually changed.
            if (pkg.isNotEmpty() && pkg != "com.android.systemui") {
                autoDndScope.launch {
                    runCatching { AutoDndManager.onForegroundPackage(this@EssentialsAccessibilityService, pkg) }
                }
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val controller = buttonRemap ?: return super.onKeyEvent(event)
        if (controller.onKeyEvent(event)) return true
        return super.onKeyEvent(event)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        if (instance === this) instance = null
        mainHandler.removeCallbacksAndMessages(null)
        autoDndScope.cancel()
        runCatching { unregisterReceiver(screenReceiver) }
        pocketMode?.destroy()
        pocketMode = null
        smartPixels?.destroy()
        smartPixels = null
        edgeLighting?.destroy()
        edgeLighting = null
        flashlightPulse?.destroy()
        flashlightPulse = null
        buttonRemap?.destroy()
        buttonRemap = null
        islandOverlay?.destroy()
        islandOverlay = null
    }

    fun reloadAllControllers() {
        mainHandler.post {
            pocketMode?.reload()
            smartPixels?.refreshFromPrefs()
            islandOverlay?.refreshFromPrefs()
        }
    }

    fun performLockAction(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)) return true
        }
        return false
    }

    private fun toggleTorchSafe() {
        runCatching {
            val cm = getSystemService(CameraManager::class.java) ?: return
            for (id in cm.cameraIdList) {
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    val next = !torchEnabled
                    cm.setTorchMode(id, next)
                    torchEnabled = next
                    return
                }
            }
        }
    }

    companion object {
        private const val TAG = "EssentialsAccService"

        @Volatile
        private var instance: EssentialsAccessibilityService? = null

        fun isConnected(): Boolean = instance != null

        fun requestRefresh(context: Context? = null) {
            instance?.reloadAllControllers()
            context?.let {
                val islandEnabled = it.applicationContext
                    .getSharedPreferences("essentials_island", Context.MODE_PRIVATE)
                    .getBoolean("island_enabled", false)
                if (instance == null) {
                    if (islandEnabled && EssentialsHealth.canDrawOverlays(it)) {
                        runCatching { IslandService.start(it) }
                    } else if (!islandEnabled) {
                        runCatching { IslandService.stop(it) }
                    }
                }
            }
        }

        fun notifyNotificationPosted(
            packageName: String,
            isSilent: Boolean,
            isOngoingOrMedia: Boolean,
            accentColor: Int? = null
        ) {
            instance?.let { service ->
                service.edgeLighting?.onNotificationPosted(packageName, isSilent, isOngoingOrMedia, accentColor)
                service.flashlightPulse?.onNotificationPosted(packageName)
            }
        }

        fun triggerEdgePreview() {
            instance?.edgeLighting?.triggerPreview()
        }

        fun triggerIslandDemo() {
            instance?.islandOverlay?.triggerDemoPeek()
        }

        fun setScreenCaptureActive(active: Boolean) {
            instance?.smartPixels?.setScreenCaptureActive(active)
        }

        fun lockScreenNow(): Boolean {
            if (instance?.performLockAction() == true) return true
            if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                Thread {
                    runCatching { AgyCliEngine.executePrivilegedShell("input keyevent 26") }
                }.apply { isDaemon = true }.start()
                return true
            }
            return false
        }
    }
}
