package moe.shizuku.manager.essentials.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.SweepGradient
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import moe.shizuku.manager.essentials.EdgeLightingEngine

/**
 * Renders live Notification Edge Lighting overlays (Pulse, Neon Glow, Sweep, Indicator, Ripple)
 * with #1899 screen-off wake window support, per-edge toggles, and guaranteed teardown (#61).
 */
class EdgeLightingOverlayController(
    private val context: Context,
    private val useAccessibilityOverlay: () -> Boolean,
) {
    private data class Playback(
        val pkg: String,
        val style: String,
        val thickness: Float,
        val color: Int,
        val radius: Float,
        val duration: Long,
        val sides: Set<String>,
    )

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("essentials_edge_lighting", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val wm: WindowManager? = context.getSystemService(WindowManager::class.java)
    private val powerManager: PowerManager? = context.getSystemService(PowerManager::class.java)
    private val queue = ArrayDeque<Playback>()
    private val queued = HashSet<String>()
    private var current: Playback? = null
    private var view: EdgeView? = null
    private var animator: ValueAnimator? = null

    fun onNotificationPosted(
        pkg: String,
        isSilent: Boolean,
        isOngoingOrMedia: Boolean,
        accentColor: Int? = null,
    ) {
        if (!EdgeLightingEngine.isAppAllowed(context, pkg)) return
        if (!prefs.getBoolean("lighting_enabled", false)) return
        if (prefs.getBoolean("lighting_skip_silent", true) && isSilent) return
        if (prefs.getBoolean("lighting_skip_ongoing", true) && isOngoingOrMedia) return
        if (prefs.getBoolean("lighting_only_screen_off", false)) {
            val interactive = powerManager?.isInteractive ?: true
            if (!EssentialsHealth.isScreenOffOrWithinWakeWindow(interactive)) return
        }
        enqueue(pkg, accentColor)
    }

    fun triggerPreview() = handler.post {
        stopAll()
        enqueue("__preview__", null)
    }

    fun onScreenOn() {
        if (prefs.getBoolean("lighting_only_screen_off", false) && current?.pkg != "__preview__") {
            handler.post { stopAll() }
        }
    }

    fun destroy() {
        handler.post { stopAll() }
        handler.removeCallbacksAndMessages(null)
    }

    private fun enqueue(pkg: String, accentColor: Int?) {
        if (queued.contains(pkg) || current?.pkg == pkg) return
        val accent = accentColor?.takeIf { Color.alpha(it) != 0 }
        val p = Playback(
            pkg = pkg,
            style = prefs.getString("lighting_style", "Pulse") ?: "Pulse",
            thickness = prefs.getFloat("lighting_thickness", 6f).coerceIn(1f, 64f),
            color = accent ?: prefs.getLong("lighting_color", 0xFF00E5FF).toInt(),
            radius = prefs.getFloat("lighting_corner_radius", 28f).coerceIn(0f, 200f),
            duration = prefs.getLong("lighting_duration_ms", 3000L).coerceIn(300L, 15_000L),
            sides = (prefs.getStringSet("lighting_sides", DEFAULT_SIDES) ?: DEFAULT_SIDES)
                .map { it.uppercase() }.toSet(),
        )
        queued.add(pkg)
        queue.addLast(p)
        handler.post { pump() }
    }

    private fun pump() {
        if (current != null || queue.isEmpty()) return
        val p = queue.removeFirst()
        queued.remove(p.pkg)
        val manager = wm ?: return
        current = p
        val v = EdgeView(p)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (useAccessibilityOverlay()) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "OmniEdgeLighting"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        try {
            manager.addView(v, lp)
        } catch (_: Throwable) {
            current = null
            handler.post { pump() }
            return
        }
        view = v
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = p.duration
            addUpdateListener {
                v.progress = it.animatedValue as Float
                v.invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = finish()
                override fun onAnimationCancel(animation: Animator) = finish()
            })
        }.also { it.start() }
    }

    private fun finish() {
        val v = view
        val a = animator
        view = null
        animator = null
        current = null
        if (a != null) runCatching { a.cancel() }
        if (v != null) runCatching { wm?.removeViewImmediate(v) }
        handler.post { pump() }
    }

    private fun stopAll() {
        queue.clear()
        queued.clear()
        finish()
    }

    private inner class EdgeView(private val cfg: Playback) : View(context) {
        var progress = 0f

        override fun onDraw(canvas: Canvas) {
            if (width == 0 || height == 0) return
            val t = progress.coerceIn(0f, 1f)
            val density = resources.displayMetrics.density
            val base = cfg.thickness * density
            val inset = base / 2f + 1f
            val rect = RectF(inset, inset, width - inset, height - inset)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = cfg.color
            }
            canvas.save()
            canvas.clipPath(Path().apply {
                addRoundRect(rect, cfg.radius * density, cfg.radius * density, Path.Direction.CW)
            })
            try {
                when (cfg.style) {
                    "Neon Glow" -> glow(canvas, paint, t, rect, base)
                    "Sweep" -> sweep(canvas, paint, t, rect, base)
                    "Indicator" -> indicator(canvas, paint, t, rect, base)
                    "Ripple" -> ripple(canvas, paint, t, rect, base)
                    else -> pulse(canvas, paint, t, rect, base)
                }
            } finally {
                canvas.restore()
            }
        }

        private fun edges(canvas: Canvas, paint: Paint, r: RectF, w: Float) {
            paint.strokeWidth = w
            if (cfg.sides.contains("LEFT")) canvas.drawLine(r.left, r.top, r.left, r.bottom, paint)
            if (cfg.sides.contains("RIGHT")) canvas.drawLine(r.right, r.top, r.right, r.bottom, paint)
            if (cfg.sides.contains("TOP")) canvas.drawLine(r.left, r.top, r.right, r.top, paint)
            if (cfg.sides.contains("BOTTOM")) canvas.drawLine(r.left, r.bottom, r.right, r.bottom, paint)
        }

        private fun pulse(canvas: Canvas, paint: Paint, t: Float, r: RectF, base: Float) {
            paint.color = cfg.color
            paint.alpha = (255 * (1f - t * t)).toInt().coerceIn(0, 255)
            edges(canvas, paint, r, base)
        }

        private fun glow(canvas: Canvas, paint: Paint, t: Float, r: RectF, base: Float) {
            val a = (210 * (1f - t)).toInt().coerceIn(0, 255)
            for (i in 3 downTo 0) {
                paint.color = cfg.color
                paint.alpha = a / (i + 1)
                edges(canvas, paint, r, base * (1f + i * 0.8f))
            }
        }

        private fun sweep(canvas: Canvas, paint: Paint, t: Float, r: RectF, base: Float) {
            val cx = width / 2f
            val cy = height / 2f
            val matrix = Matrix().apply { postRotate(t * 360f, cx, cy) }
            val shader = SweepGradient(
                cx, cy,
                intArrayOf(Color.TRANSPARENT, cfg.color, Color.TRANSPARENT, cfg.color, Color.TRANSPARENT),
                floatArrayOf(0f, 0.18f, 0.42f, 0.66f, 1f),
            )
            shader.setLocalMatrix(matrix)
            paint.shader = shader
            paint.alpha = 255
            edges(canvas, paint, r, base)
            paint.shader = null
        }

        private fun indicator(canvas: Canvas, paint: Paint, t: Float, r: RectF, base: Float) {
            paint.color = cfg.color
            paint.alpha = 56
            edges(canvas, paint, r, base)
            paint.style = Paint.Style.FILL
            paint.alpha = (255 * (1f - t)).toInt().coerceIn(0, 255)
            val dot = base * 1.8f
            if (cfg.sides.contains("TOP")) canvas.drawCircle(r.left + r.width() * t, r.top, dot, paint)
            if (cfg.sides.contains("BOTTOM")) canvas.drawCircle(r.right - r.width() * t, r.bottom, dot, paint)
            if (cfg.sides.contains("LEFT")) canvas.drawCircle(r.left, r.bottom - r.height() * t, dot, paint)
            if (cfg.sides.contains("RIGHT")) canvas.drawCircle(r.right, r.top + r.height() * t, dot, paint)
            paint.style = Paint.Style.STROKE
        }

        private fun ripple(canvas: Canvas, paint: Paint, t: Float, r: RectF, base: Float) {
            val grow = t * base * 8f
            for (i in 0..2) {
                val g = grow * (i + 1) / 3f
                paint.color = cfg.color
                paint.alpha = ((190 * (1f - t)) / (i + 1)).toInt().coerceIn(0, 255)
                edges(canvas, paint, RectF(r.left + g, r.top + g, r.right - g, r.bottom - g), base * (1f - 0.25f * i))
            }
        }
    }

    private companion object {
        val DEFAULT_SIDES = setOf("LEFT", "RIGHT", "TOP", "BOTTOM")
    }
}
