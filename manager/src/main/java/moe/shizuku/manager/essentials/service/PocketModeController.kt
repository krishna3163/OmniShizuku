package moe.shizuku.manager.essentials.service

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Pocket Mode touch blocker (sameerasw/essentials PocketModeHandler parity).
 * Blocks accidental touches when proximity (and optional ambient light) is covered,
 * supports double-tap bypass, optional auto-lock, and tears down cleanly on screen-off/destroy.
 */
class PocketModeController(
    private val context: Context,
    private val useAccessibilityOverlay: () -> Boolean,
    private val onAutoLockScreen: () -> Unit,
) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val handler = Handler(Looper.getMainLooper())
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private val proximitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

    private var proximityRegistered = false
    private var lightRegistered = false

    private var active = false
    private var proximityCovered = false
    private var dark = false
    private var bypassed = false
    private var overlayView: View? = null

    private val showOverlayRunnable = Runnable { maybeShowOverlay() }

    private val autoLockRunnable = Runnable {
        if (isCoveredNow() && overlayView != null) onAutoLockScreen()
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!active) return
            when (event.sensor.type) {
                Sensor.TYPE_PROXIMITY -> {
                    if (event.values.isEmpty()) return
                    val max = event.sensor.maximumRange
                    val covered = if (max > 0f) event.values[0] < max else event.values[0] <= 0f
                    if (covered != proximityCovered) {
                        proximityCovered = covered
                        if (!covered) bypassed = false
                        evaluate()
                    }
                }
                Sensor.TYPE_LIGHT -> {
                    if (event.values.isEmpty()) return
                    val isDark = event.values[0] <= DARK_LUX
                    if (isDark != dark) {
                        dark = isDark
                        evaluate()
                    }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun start() {
        if (!isEnabled()) {
            teardown()
            return
        }
        active = true
        registerSensors()
        evaluate()
    }

    fun reload() = start()

    fun onScreenOn() = start()

    fun onScreenOff() = teardown()

    fun destroy() = teardown()

    private fun teardown() {
        active = false
        handler.removeCallbacksAndMessages(null)
        unregisterSensors()
        hideOverlay()
        bypassed = false
        proximityCovered = false
        dark = false
    }

    private fun evaluate() {
        if (!active) return
        handler.removeCallbacks(showOverlayRunnable)

        if (!isEnabled() || !isCoveredNow() || bypassed) {
            handler.removeCallbacks(autoLockRunnable)
            if (!isEnabled() || !isCoveredNow()) bypassed = false
            hideOverlay()
            return
        }

        handler.postDelayed(showOverlayRunnable, delayMs())
    }

    private fun maybeShowOverlay() {
        if (!active || !isEnabled() || bypassed || !isCoveredNow()) return
        if (!isInteractive()) return
        if (overlayView != null) return

        if (attachOverlay() && autoLock()) {
            handler.removeCallbacks(autoLockRunnable)
            handler.postDelayed(autoLockRunnable, AUTO_LOCK_DELAY_MS)
        }
    }

    private fun attachOverlay(): Boolean {
        val wm = windowManager ?: return false
        if (overlayView != null) return true

        val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onDoubleTap(e: MotionEvent): Boolean {
                bypass()
                return true
            }
        })

        val labelColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val title = TextView(context).apply {
                text = "Pocket Mode Active"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                gravity = Gravity.CENTER
            }
            val hint = TextView(context).apply {
                text = "Cover cleared or double-tap anywhere to dismiss"
                setTextColor(0xFFB0B0B0.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                setPadding(32, 16, 32, 0)
            }
            addView(title)
            addView(hint)
        }

        val view = FrameLayout(context).apply {
            setBackgroundColor(0xF2000000.toInt())
            isClickable = true
            isFocusable = false
            addView(
                labelColumn,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                )
            )
            setOnTouchListener { _, event ->
                detector.onTouchEvent(event)
                true
            }
        }

        val type = if (useAccessibilityOverlay()) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "PocketModeBlocker"
        }

        return try {
            wm.addView(view, params)
            overlayView = view
            true
        } catch (_: Throwable) {
            overlayView = null
            false
        }
    }

    private fun bypass() {
        bypassed = true
        handler.removeCallbacks(showOverlayRunnable)
        handler.removeCallbacks(autoLockRunnable)
        hideOverlay()
    }

    private fun hideOverlay() {
        handler.removeCallbacks(autoLockRunnable)
        val view = overlayView ?: return
        overlayView = null
        try {
            windowManager?.removeViewImmediate(view)
        } catch (_: Throwable) {
        }
    }

    private fun registerSensors() {
        val sm = sensorManager ?: return
        val proximity = proximitySensor
        if (proximity != null && !proximityRegistered) {
            runCatching {
                sm.registerListener(sensorListener, proximity, SensorManager.SENSOR_DELAY_NORMAL)
                proximityRegistered = true
            }
        }
        if (useLight()) {
            val light = lightSensor
            if (light != null && !lightRegistered) {
                runCatching {
                    sm.registerListener(sensorListener, light, SensorManager.SENSOR_DELAY_NORMAL)
                    lightRegistered = true
                }
            }
        } else if (lightRegistered) {
            runCatching { sm.unregisterListener(sensorListener, lightSensor) }
            lightRegistered = false
            dark = false
        }
    }

    private fun unregisterSensors() {
        val sm = sensorManager
        if (sm != null && (proximityRegistered || lightRegistered)) {
            runCatching { sm.unregisterListener(sensorListener) }
        }
        proximityRegistered = false
        lightRegistered = false
    }

    private fun isCoveredNow(): Boolean {
        if (!proximityCovered) return false
        return if (useLight() && lightSensor != null) dark else true
    }

    private fun isInteractive(): Boolean = powerManager?.isInteractive ?: true

    private fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    private fun useLight(): Boolean = prefs.getBoolean(KEY_USE_LIGHT, true)

    private fun autoLock(): Boolean = prefs.getBoolean(KEY_LOCK_ONLY, false)

    private fun delayMs(): Long {
        val sec = runCatching { prefs.getFloat(KEY_TRIGGER_DELAY, 1f) }.getOrDefault(1f)
        return (sec * 1000L).toLong().coerceIn(0L, MAX_DELAY_MS)
    }

    companion object {
        const val PREFS_NAME = "essentials_pocket_mode"
        const val KEY_ENABLED = "pocket_mode_enabled"
        const val KEY_USE_LIGHT = "pocket_mode_use_light_sensor"
        const val KEY_TRIGGER_DELAY = "pocket_mode_trigger_delay"
        const val KEY_LOCK_ONLY = "pocket_mode_lock_only"

        private const val MAX_DELAY_MS = 60_000L
        private const val AUTO_LOCK_DELAY_MS = 5000L
        private const val DARK_LUX = 5f
    }
}
