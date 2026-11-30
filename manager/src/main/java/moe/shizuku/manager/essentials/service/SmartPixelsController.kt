package moe.shizuku.manager.essentials.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import java.util.function.Consumer
import kotlin.random.Random

/**
 * Draws an AMOLED black-pixel checkerboard over the display to reduce panel power draw.
 * Pauses automatically on external/presentation displays and during screen recording/casting.
 */
class SmartPixelsController(
    private val context: Context,
    private val useAccessibilityOverlay: () -> Boolean,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val displayManager = context.getSystemService(DisplayManager::class.java)
    private val windowManager = context.getSystemService(WindowManager::class.java)

    private var view: PixelView? = null
    private var attached = false
    private var captureActive = false
    private var recordingCallback: Consumer<Int>? = null

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshVisibility()
        override fun onDisplayRemoved(displayId: Int) = refreshVisibility()
        override fun onDisplayChanged(displayId: Int) = refreshVisibility()
    }

    private val shiftRunnable = object : Runnable {
        override fun run() {
            view?.shift()
            handler.postDelayed(this, SHIFT_INTERVAL_MS)
        }
    }

    init {
        displayManager?.registerDisplayListener(displayListener, handler)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && windowManager != null) {
            runCatching {
                val callback = Consumer<Int> { state -> setScreenCaptureActive(state != 0) }
                recordingCallback = callback
                windowManager.addScreenRecordingCallback(context.mainExecutor, callback)
            }
        }
        refreshFromPrefs()
    }

    fun refreshFromPrefs() = runOnMain {
        if (!prefs.getBoolean(KEY_ENABLED, false)) {
            detach()
            return@runOnMain
        }
        val pixelView = view ?: PixelView(context).also { view = it }
        pixelView.updateIntensity(prefs.getFloat(KEY_INTENSITY, DEFAULT_INTENSITY))
        refreshVisibility()
    }

    fun setScreenCaptureActive(active: Boolean) = runOnMain {
        captureActive = active
        refreshVisibility()
    }

    fun destroy() = runOnMain {
        detach()
        runCatching { displayManager?.unregisterDisplayListener(displayListener) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            recordingCallback?.let { runCatching { windowManager?.removeScreenRecordingCallback(it) } }
            recordingCallback = null
        }
        handler.removeCallbacksAndMessages(null)
        view?.release()
        view = null
    }

    private fun refreshVisibility() {
        val blocked = captureActive && prefs.getBoolean(KEY_DISABLE_ON_CAST, true)
        val visible = prefs.getBoolean(KEY_ENABLED, false) && !blocked && !hasBlockingDisplay()
        if (visible) attach() else detach()
    }

    private fun hasBlockingDisplay(): Boolean {
        val blocking = Display.FLAG_PRESENTATION or Display.FLAG_PRIVATE
        return displayManager?.displays.orEmpty().any { display ->
            display.displayId != Display.DEFAULT_DISPLAY && (display.flags and blocking) != 0
        }
    }

    private fun attach() {
        if (attached) return
        val pixelView = view ?: PixelView(context).also { view = it }
        try {
            windowManager?.addView(pixelView, buildLayoutParams())
            attached = true
            handler.removeCallbacks(shiftRunnable)
            handler.postDelayed(shiftRunnable, SHIFT_INTERVAL_MS)
        } catch (_: RuntimeException) {
            attached = false
        }
    }

    private fun detach() {
        handler.removeCallbacks(shiftRunnable)
        if (!attached) return
        attached = false
        runCatching { windowManager?.removeViewImmediate(view) }
    }

    private fun buildLayoutParams(): WindowManager.LayoutParams {
        val type = if (useAccessibilityOverlay()) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "SmartPixels"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else handler.post(block)
    }

    private class PixelView(context: Context) : View(context) {
        private val paint = Paint().apply {
            isAntiAlias = false
            isFilterBitmap = false
        }
        private val matrix = Matrix()
        private var bitmap: Bitmap? = null
        private var intensity = Float.NaN

        fun updateIntensity(value: Float) {
            if (value == intensity) return
            intensity = value
            rebuild()
        }

        fun shift() {
            val size = bitmap?.width ?: return
            matrix.setTranslate(Random.nextInt(size).toFloat(), Random.nextInt(size).toFloat())
            paint.shader?.setLocalMatrix(matrix)
            invalidate()
        }

        fun release() {
            bitmap?.recycle()
            bitmap = null
            paint.shader = null
        }

        private fun rebuild() {
            bitmap?.recycle()
            val tile = if (intensity == 62.5f) 4 else 2
            val bmp = Bitmap.createBitmap(tile, tile, Bitmap.Config.ARGB_8888)
            for (y in 0 until tile) {
                for (x in 0 until tile) {
                    bmp.setPixel(x, y, if (isBlack(x, y, intensity)) Color.BLACK else Color.TRANSPARENT)
                }
            }
            bitmap = bmp
            paint.shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            shift()
        }

        override fun onDraw(canvas: Canvas) {
            if (paint.shader == null) return
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }

        private fun isBlack(x: Int, y: Int, intensity: Float): Boolean {
            val even = (x + y) % 2 == 0
            return when {
                intensity <= 25f -> x == 0 && y == 0
                intensity <= 50f -> even
                intensity <= 62.5f -> even || x == 0
                else -> !(x == 0 && y == 0)
            }
        }
    }

    companion object {
        const val PREFS_NAME = "essentials_smart_pixels"
        const val KEY_ENABLED = "smart_pixels_enabled"
        const val KEY_INTENSITY = "smart_pixels_intensity"
        const val KEY_DISABLE_ON_CAST = "disable_on_cast"
        private const val DEFAULT_INTENSITY = 50f
        private const val SHIFT_INTERVAL_MS = 30L * 60L * 1000L
    }
}
