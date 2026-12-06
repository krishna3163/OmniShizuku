package moe.shizuku.manager.essentials.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import moe.shizuku.manager.essentials.EdgeLightingEngine

class FlashlightPulseController(context: Context) {
    private val appContext = context.applicationContext
    private val cameraManager = appContext.getSystemService(CameraManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val torchStates = mutableMapOf<String, Boolean>()
    private var active = false
    private var pulsesRemaining = 0
    private var selectedCameraId: String? = null
    private var torchWasRequestedOn = false
    private var torchCallbackRegistered = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            torchStates[cameraId] = enabled
        }
    }

    fun onNotificationPosted(packageName: String) {
        if (!EdgeLightingEngine.isFlashlightPulseEnabled(appContext) ||
            !EdgeLightingEngine.isAppAllowed(appContext, packageName) ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        ) return

        handler.post {
            if (active) return@post
            startPulse(packageName, attemptsRemaining = 3)
        }
    }

    fun destroy() {
        handler.removeCallbacksAndMessages(null)
        if (torchWasRequestedOn) {
            runCatching { selectedCameraId?.let { cameraManager?.setTorchMode(it, false) } }
        }
        active = false
        torchWasRequestedOn = false
        if (torchCallbackRegistered) {
            runCatching { cameraManager?.unregisterTorchCallback(torchCallback) }
            torchCallbackRegistered = false
        }
    }

    private fun startPulse(packageName: String, attemptsRemaining: Int) {
        if (!EdgeLightingEngine.isFlashlightPulseEnabled(appContext) ||
            !EdgeLightingEngine.isAppAllowed(appContext, packageName)
        ) return

        val manager = cameraManager ?: return
        if (!torchCallbackRegistered) {
            runCatching {
                manager.registerTorchCallback(torchCallback, handler)
                torchCallbackRegistered = true
            }.onFailure { return }
        }

        val cameraId = selectedCameraId ?: findFlashCamera(manager) ?: return
        selectedCameraId = cameraId
        val torchOn = torchStates[cameraId]
        if (torchOn == true) return
        if (torchOn == null) {
            if (attemptsRemaining > 0) {
                handler.postDelayed({ startPulse(packageName, attemptsRemaining - 1) }, 150L)
            }
            return
        }

        active = true
        pulsesRemaining = 2
        turnTorchOn()
    }

    private fun findFlashCamera(manager: CameraManager): String? = runCatching {
        manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()

    private fun turnTorchOn() {
        val manager = cameraManager ?: return stopPulse()
        val cameraId = selectedCameraId ?: return stopPulse()
        runCatching {
            manager.setTorchMode(cameraId, true)
            torchWasRequestedOn = true
            handler.postDelayed({ turnTorchOff() }, 140L)
        }.onFailure { stopPulse() }
    }

    private fun turnTorchOff() {
        val manager = cameraManager ?: return stopPulse()
        val cameraId = selectedCameraId ?: return stopPulse()
        runCatching {
            manager.setTorchMode(cameraId, false)
            torchWasRequestedOn = false
            pulsesRemaining--
            if (pulsesRemaining > 0) {
                handler.postDelayed({ turnTorchOn() }, 220L)
            } else {
                active = false
            }
        }.onFailure { stopPulse() }
    }

    private fun stopPulse() {
        if (torchWasRequestedOn) {
            runCatching { selectedCameraId?.let { cameraManager?.setTorchMode(it, false) } }
            torchWasRequestedOn = false
        }
        active = false
        pulsesRemaining = 0
    }
}
