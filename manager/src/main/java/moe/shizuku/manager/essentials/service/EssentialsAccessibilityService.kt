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
import moe.shizuku.manager.adb.AdbPairingHandler
import moe.shizuku.manager.adb.TrustedSettingsPackages
import moe.shizuku.manager.adb.WirelessAdbPinHandler
import moe.shizuku.manager.agy.AgyCliEngine
import moe.shizuku.manager.dnd.AutoDndManager
import moe.shizuku.manager.optimizer.OptimizerManager
import moe.shizuku.manager.tuner.ImmersivePerApp
import moe.shizuku.manager.tuner.RotationPerApp
import moe.shizuku.manager.essentials.IslandService
import moe.shizuku.manager.essentials.ShutUpController
import moe.shizuku.manager.launchercontext.LauncherContextBar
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

    // The one accessibility service of OmniShizuku also hosts these. Each only acts on the events
    // it needs: the pairing handlers on settings windows, the launcher bar on the default launcher.
    private var launcherBar: LauncherContextBar? = null
    private var pairingHandler: AdbPairingHandler? = null
    private var pinHandler: WirelessAdbPinHandler? = null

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
                Intent.ACTION_HEADSET_PLUG -> {
                    autoDndScope.launch {
                        runCatching {
                            ShutUpController.refresh(this@EssentialsAccessibilityService)
                        }
                    }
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
            // A headset or speaker coming and going changes which volume rules apply, and the
            // foreground app does not have to change for that to be worth re-checking.
            addAction(Intent.ACTION_HEADSET_PLUG)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        launcherBar = LauncherContextBar(this)
        pairingHandler = AdbPairingHandler(this).also { it.onConnected() }
        pinHandler = WirelessAdbPinHandler(this)
        reloadAllControllers()
        Log.i(TAG, "EssentialsAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_LONG_CLICKED -> {
                runCatching { launcherBar?.onEvent(event) }
                return
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                // Only the pairing handlers use these, and only for a settings app.
                if (TrustedSettingsPackages.isTrusted(pkg)) {
                    runCatching { pairingHandler?.onEvent(event) }
                    runCatching { pinHandler?.onEvent(event) }
                }
                return
            }
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            TrustedSettingsPackages.isTrusted(pkg)
        ) {
            runCatching { pairingHandler?.onEvent(event) }
            runCatching { pinHandler?.onEvent(event) }
        }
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
                // Shut Up!: same foreground signal, its own rules, and equally cheap when off.
                autoDndScope.launch {
                    runCatching { ShutUpController.onForegroundPackage(this@EssentialsAccessibilityService, pkg) }
                }
                // Axeron game detection: applies a game's profile on entering and restores the
                // previous one on leaving. One preference read when the feature is off.
                autoDndScope.launch {
                    runCatching { OptimizerManager.onForegroundPackage(this@EssentialsAccessibilityService, pkg) }
                }
                // SystemUI Tuner per-app immersive: one policy write per app change at most.
                autoDndScope.launch {
                    runCatching { ImmersivePerApp.onForegroundPackage(this@EssentialsAccessibilityService, pkg) }
                }
                // Per-app screen rotation: cheap pref read when disabled, restores on leave.
                autoDndScope.launch {
                    runCatching { RotationPerApp.onForegroundPackage(this@EssentialsAccessibilityService, pkg) }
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
        runCatching { launcherBar?.destroy() }
        runCatching { pairingHandler?.release() }
        runCatching { pinHandler?.release() }
        launcherBar = null
        pairingHandler = null
        pinHandler = null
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

        private val lockExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

        fun lockScreenNow(): Boolean {
            if (instance?.performLockAction() == true) return true
            if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                lockExecutor.execute {
                    runCatching { AgyCliEngine.executePrivilegedShell("input keyevent 26") }
                }
                return true
            }
            return false
        }
    }
}
