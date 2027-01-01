package moe.shizuku.manager.labs.toolbox.engines

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * Foreground overlay engine powering all visual screen-overlay Labs:
 * Red lamp, Extra dim, Color lens, Textures, Cover up, Grid lines,
 * Crosshair, Reading line, Palm guard, Fingerprint spot, Little meter, Floating button.
 */
class ToolboxOverlayService : Service() {

    enum class OverlayKind {
        RED_LAMP, EXTRA_DIM, COLOR_LENS, PIXEL_DOTS,
        TEXTURE_SCANLINES, TEXTURE_PAPER, TEXTURE_CRT, TEXTURE_VIGNETTE, TEXTURE_FABRIC, TEXTURE_GRAIN,
        COVER_UP, GRID_THIRDS, GRID_GOLDEN, CROSSHAIR, READING_LINE,
        PALM_GUARD, FINGERPRINT_SPOT,
    }

    private var windowManager: WindowManager? = null
    private val activeViews = mutableMapOf<OverlayKind, View>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY
        val kindName = intent.getStringExtra(EXTRA_KIND)
        val kind = kindName?.let { runCatching { OverlayKind.valueOf(it) }.getOrNull() }

        when (action) {
            ACTION_SHOW -> {
                if (kind != null && Settings.canDrawOverlays(this)) {
                    startForegroundCompat("Screen overlay active")
                    val alpha = intent.getFloatExtra(EXTRA_ALPHA, 0.45f).coerceIn(0.05f, 0.95f)
                    val colorInt = intent.getIntExtra(EXTRA_COLOR, Color.RED)
                    val sizeDp = intent.getFloatExtra(EXTRA_SIZE_DP, 90f)
                    showOverlay(kind, colorInt, alpha, sizeDp)
                }
            }
            ACTION_HIDE -> {
                if (kind != null) removeOverlay(kind)
                if (activeViews.isEmpty()) stopSelf()
            }
            ACTION_STOP_ALL -> {
                clearAll()
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun showOverlay(kind: OverlayKind, colorInt: Int, alpha: Float, sizeDp: Float) {
        removeOverlay(kind)
        val view = OverlayCanvasView(this, kind, colorInt, alpha, sizeDp)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val lpFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            lpFlags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching {
            windowManager?.addView(view, params)
            activeViews[kind] = view
        }
    }

    private fun removeOverlay(kind: OverlayKind) {
        activeViews.remove(kind)?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
    }

    private fun clearAll() {
        activeViews.values.toList().forEach { v ->
            runCatching { windowManager?.removeView(v) }
        }
        activeViews.clear()
    }

    override fun onDestroy() {
        clearAll()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(CHANNEL_ID, "Toolbox Overlays", NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(ch)
        }
    }

    private fun startForegroundCompat(text: String) {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notif = builder
            .setContentTitle("OmniShizuku Toolbox")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notif)
    }

    private class OverlayCanvasView(
        context: Context,
        private val kind: OverlayKind,
        private val colorInt: Int,
        private val alphaFrac: Float,
        private val sizeDp: Float,
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val density = context.resources.displayMetrics.density

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val a = (alphaFrac * 255).toInt().coerceIn(10, 245)

            when (kind) {
                OverlayKind.RED_LAMP -> {
                    canvas.drawColor(Color.argb(a, 180, 0, 0))
                }
                OverlayKind.EXTRA_DIM -> {
                    canvas.drawColor(Color.argb(a, 0, 0, 0))
                }
                OverlayKind.COLOR_LENS -> {
                    canvas.drawColor(Color.argb(a, Color.red(colorInt), Color.green(colorInt), Color.blue(colorInt)))
                }
                OverlayKind.PIXEL_DOTS -> {
                    val patternId = colorInt.coerceIn(1, 9)
                    val block = sizeDp.toInt().coerceIn(1, 3)
                    val bmp = android.graphics.Bitmap.createBitmap(4 * block, 4 * block, android.graphics.Bitmap.Config.ARGB_8888)
                    for (py in 0 until 4 * block) for (px in 0 until 4 * block) {
                        val cx = px / block
                        val cy = py / block
                        val on = when (patternId) {
                            1 -> cx % 2 == 0 && cy % 2 == 0 // Quarter 25%
                            2 -> (cx + cy) % 2 == 0 // Half 50%
                            3 -> cy % 2 == 0 // Rows 50%
                            4 -> !(cx % 2 == 0 && cy % 2 == 0) // Heavy 75%
                            5 -> cx % 2 == 0 // Columns 50%
                            6 -> (cx + cy) % 4 == 0 // Diagonal 25%
                            7 -> (cx + cy) % 4 < 2 // Wide diagonal 50%
                            8 -> (cx / 2 + cy / 2) % 2 == 0 // Bricks 50%
                            else -> (cx % 4 == 0 && cy % 4 == 0) || (cx % 4 == 2 && cy % 4 == 2) // Rare 12%
                        }
                        if (on) bmp.setPixel(px, py, Color.argb(255, 0, 0, 0))
                    }
                    val shaderPaint = Paint().apply {
                        isFilterBitmap = false
                        shader = android.graphics.BitmapShader(
                            bmp,
                            android.graphics.Shader.TileMode.REPEAT,
                            android.graphics.Shader.TileMode.REPEAT,
                        )
                    }
                    canvas.drawPaint(shaderPaint)
                }
                OverlayKind.TEXTURE_SCANLINES -> {
                    paint.color = Color.argb((a * 0.55f).toInt(), 0, 0, 0)
                    var y = 0f
                    val step = 4f * density
                    while (y < h) {
                        canvas.drawRect(0f, y, w, y + 1.5f * density, paint)
                        y += step
                    }
                }
                OverlayKind.TEXTURE_PAPER -> {
                    canvas.drawColor(Color.argb((a * 0.35f).toInt(), 230, 218, 195))
                    val r = java.util.Random(7)
                    val grainPaint = Paint()
                    val tile = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
                    for (py in 0 until 64) for (px in 0 until 64) {
                        val delta = r.nextInt(48) - 24
                        val alphaPx = (kotlin.math.abs(delta) * a / 180f).toInt().coerceIn(0, 120)
                        tile.setPixel(px, py, if (delta < 0) Color.argb(alphaPx, 40, 30, 16) else Color.argb(alphaPx, 255, 248, 232))
                    }
                    grainPaint.shader = android.graphics.BitmapShader(tile, android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT)
                    canvas.drawPaint(grainPaint)
                }
                OverlayKind.TEXTURE_CRT -> {
                    paint.color = Color.argb((a * 0.55f).toInt(), 0, 0, 0)
                    var y = 0f
                    while (y < h) {
                        canvas.drawRect(0f, y, w, y + 2f * density, paint)
                        y += 5f * density
                    }
                    val vig = Paint().apply {
                        shader = android.graphics.RadialGradient(
                            w / 2f, h / 2f, kotlin.math.hypot(w, h) * 0.56f,
                            intArrayOf(Color.TRANSPARENT, Color.argb((a * 0.7f).toInt(), 0, 0, 0)),
                            floatArrayOf(0.55f, 1f),
                            android.graphics.Shader.TileMode.CLAMP,
                        )
                    }
                    canvas.drawRect(0f, 0f, w, h, vig)
                }
                OverlayKind.TEXTURE_VIGNETTE -> {
                    val vig = Paint().apply {
                        shader = android.graphics.RadialGradient(
                            w / 2f, h / 2f, kotlin.math.hypot(w, h) * 0.54f,
                            intArrayOf(Color.TRANSPARENT, Color.argb((a * 0.85f).toInt(), 0, 0, 0)),
                            floatArrayOf(0.45f, 1f),
                            android.graphics.Shader.TileMode.CLAMP,
                        )
                    }
                    canvas.drawRect(0f, 0f, w, h, vig)
                }
                OverlayKind.TEXTURE_FABRIC -> {
                    val tile = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
                    val threadAlpha = (a * 0.45f).toInt().coerceIn(8, 120)
                    for (py in 0 until 16) for (px in 0 until 16) {
                        if (px % 4 == 0 || py % 4 == 0) tile.setPixel(px, py, Color.argb(threadAlpha, 28, 24, 18))
                    }
                    val weavePaint = Paint().apply {
                        shader = android.graphics.BitmapShader(tile, android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT)
                    }
                    canvas.drawPaint(weavePaint)
                }
                OverlayKind.TEXTURE_GRAIN -> {
                    val r = java.util.Random(19)
                    val tile = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
                    for (i in 0 until 140) {
                        val rx = r.nextInt(96)
                        val ry = r.nextInt(96)
                        tile.setPixel(rx, ry, Color.argb((a * 0.65f).toInt().coerceIn(10, 180), 235, 230, 220))
                    }
                    val dustPaint = Paint().apply {
                        shader = android.graphics.BitmapShader(tile, android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT)
                    }
                    canvas.drawPaint(dustPaint)
                }
                OverlayKind.COVER_UP -> {
                    paint.color = Color.BLACK
                    val barH = h * (sizeDp / 100f).coerceIn(0.05f, 0.4f)
                    canvas.drawRect(0f, h - barH, w, h, paint)
                }
                OverlayKind.GRID_THIRDS -> {
                    paint.color = Color.argb(180, 255, 255, 255)
                    paint.strokeWidth = 1.5f * density
                    canvas.drawLine(w / 3f, 0f, w / 3f, h, paint)
                    canvas.drawLine(w * 2f / 3f, 0f, w * 2f / 3f, h, paint)
                    canvas.drawLine(0f, h / 3f, w, h / 3f, paint)
                    canvas.drawLine(0f, h * 2f / 3f, w, h * 2f / 3f, paint)
                }
                OverlayKind.GRID_GOLDEN -> {
                    paint.color = Color.argb(180, 250, 204, 21)
                    paint.strokeWidth = 1.5f * density
                    val g = 0.382f
                    canvas.drawLine(w * g, 0f, w * g, h, paint)
                    canvas.drawLine(w * (1f - g), 0f, w * (1f - g), h, paint)
                    canvas.drawLine(0f, h * g, w, h * g, paint)
                    canvas.drawLine(0f, h * (1f - g), w, h * (1f - g), paint)
                }
                OverlayKind.CROSSHAIR -> {
                    val cx = w / 2f
                    val cy = h / 2f
                    val arm = (sizeDp * 0.25f) * density
                    paint.color = Color.argb(230, Color.red(colorInt), Color.green(colorInt), Color.blue(colorInt))
                    paint.strokeWidth = 2.5f * density
                    canvas.drawLine(cx - arm, cy, cx + arm, cy, paint)
                    canvas.drawLine(cx, cy - arm, cx, cy + arm, paint)
                }
                OverlayKind.READING_LINE -> {
                    val bandH = sizeDp * density
                    val top = (h - bandH) / 2f
                    paint.color = Color.argb(a, 0, 0, 0)
                    canvas.drawRect(0f, 0f, w, top, paint)
                    canvas.drawRect(0f, top + bandH, w, h, paint)
                }
                OverlayKind.PALM_GUARD -> {
                    val stripW = sizeDp * density
                    paint.color = Color.argb(80, 234, 179, 8)
                    canvas.drawRect(0f, 0f, stripW, h, paint)
                    canvas.drawRect(w - stripW, 0f, w, h, paint)
                }
                OverlayKind.FINGERPRINT_SPOT -> {
                    paint.color = Color.argb(140, 255, 255, 255)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 2f * density
                    canvas.drawCircle(w / 2f, h * 0.84f, 34f * density, paint)
                    paint.style = Paint.Style.FILL
                }
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "toolbox_overlay_channel"
        private const val NOTIFICATION_ID = 7301
        const val ACTION_SHOW = "moe.shizuku.manager.toolbox.OVERLAY_SHOW"
        const val ACTION_HIDE = "moe.shizuku.manager.toolbox.OVERLAY_HIDE"
        const val ACTION_STOP_ALL = "moe.shizuku.manager.toolbox.OVERLAY_STOP_ALL"
        const val EXTRA_KIND = "extra_kind"
        const val EXTRA_ALPHA = "extra_alpha"
        const val EXTRA_COLOR = "extra_color"
        const val EXTRA_SIZE_DP = "extra_size_dp"

        fun show(context: Context, kind: OverlayKind, colorInt: Int = Color.RED, alpha: Float = 0.45f, sizeDp: Float = 90f) {
            val intent = Intent(context, ToolboxOverlayService::class.java).apply {
                action = ACTION_SHOW
                putExtra(EXTRA_KIND, kind.name)
                putExtra(EXTRA_COLOR, colorInt)
                putExtra(EXTRA_ALPHA, alpha)
                putExtra(EXTRA_SIZE_DP, sizeDp)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun hide(context: Context, kind: OverlayKind) {
            context.startService(
                Intent(context, ToolboxOverlayService::class.java).apply {
                    action = ACTION_HIDE
                    putExtra(EXTRA_KIND, kind.name)
                }
            )
        }

        fun stopAll(context: Context) {
            context.startService(Intent(context, ToolboxOverlayService::class.java).apply { action = ACTION_STOP_ALL })
        }
    }
}
