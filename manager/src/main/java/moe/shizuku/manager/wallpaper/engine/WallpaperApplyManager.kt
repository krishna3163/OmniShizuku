package moe.shizuku.manager.wallpaper.engine

import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.wallpaper.data.WallpaperApiRegistry
import moe.shizuku.manager.wallpaper.model.WallpaperCompatibilityInfo
import moe.shizuku.manager.wallpaper.model.WallpaperFitMode
import moe.shizuku.manager.wallpaper.model.WallpaperTargetScreen
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

object WallpaperApplyManager {

    private val httpClient: OkHttpClient
        get() = moe.shizuku.manager.utils.SharedHttpClient.instance

    fun queryCompatibility(context: Context): WallpaperCompatibilityInfo {
        val wm = WallpaperManager.getInstance(context)
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val hasRotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
            sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        val liveSupported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LIVE_WALLPAPER)

        return WallpaperCompatibilityInfo(
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            sdkInt = Build.VERSION.SDK_INT,
            wallpaperSupported = wm.isWallpaperSupported,
            setWallpaperAllowed = wm.isSetWallpaperAllowed,
            lockScreenSupported = true,
            dynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            renderEffectSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            liveWallpaperSupported = liveSupported,
            rotationSensorAvailable = hasRotationSensor,
            wallpaperApisArtifact = "${WallpaperApiRegistry.ARTIFACT_GROUP}:${WallpaperApiRegistry.ARTIFACT_ID}",
            wallpaperApisVersion = WallpaperApiRegistry.ARTIFACT_VERSION,
            wallpaperApisAvailable = WallpaperApiRegistry.isLibraryAvailable()
        )
    }

    suspend fun applyFromUrlOrFile(
        context: Context,
        urlOrPath: String,
        target: WallpaperTargetScreen,
        fitMode: WallpaperFitMode = WallpaperFitMode.FILL
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = loadBitmapFromUrlOrPath(urlOrPath)
                ?: error("Unable to decode wallpaper image")
            try {
                applyBitmapInternal(context, bitmap, target, fitMode)
            } finally {
                bitmap.recycle()
            }
        }
    }

    suspend fun applyBitmap(
        context: Context,
        bitmap: Bitmap,
        target: WallpaperTargetScreen,
        fitMode: WallpaperFitMode = WallpaperFitMode.FILL
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            applyBitmapInternal(context, bitmap, target, fitMode)
        }
    }

    private fun applyBitmapInternal(
        context: Context,
        bitmap: Bitmap,
        target: WallpaperTargetScreen,
        fitMode: WallpaperFitMode
    ): String {
        val wm = WallpaperManager.getInstance(context)
        if (!wm.isWallpaperSupported) {
            error("Wallpaper is not supported on this device profile")
        }
        if (!wm.isSetWallpaperAllowed) {
            error("Setting wallpaper is restricted by device policy")
        }

        // Best-effort backup of current wallpaper before overwriting
        backupCurrentWallpaper(context, wm)

        val metrics = context.resources.displayMetrics
        val screenW = metrics.widthPixels.coerceAtLeast(1)
        val screenH = metrics.heightPixels.coerceAtLeast(1)
        val (targetW, targetH) = if (fitMode == WallpaperFitMode.SCROLLABLE) {
            val scrollW = maxOf(wm.desiredMinimumWidth, screenW * 2)
            val scrollH = maxOf(wm.desiredMinimumHeight, screenH)
            runCatching { wm.suggestDesiredDimensions(scrollW, scrollH) }
            scrollW to scrollH
        } else {
            screenW to screenH
        }
        val prepared = WallpaperImageProcessor.cropAndScaleForScreen(
            source = bitmap,
            targetW = targetW,
            targetH = targetH,
            fitMode = fitMode
        )

        val flags = when (target) {
            WallpaperTargetScreen.HOME -> WallpaperManager.FLAG_SYSTEM
            WallpaperTargetScreen.LOCK -> WallpaperManager.FLAG_LOCK
            WallpaperTargetScreen.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
        }

        try {
            wm.setBitmap(prepared, null, true, flags)
        } finally {
            if (prepared !== bitmap) {
                prepared.recycle()
            }
        }
        return "Applied to ${target.label}"
    }

    fun hasPreviousBackup(context: Context): Boolean {
        val file = File(context.filesDir, "wallpapers/backup_previous.png")
        return file.exists() && file.length() > 0L
    }

    suspend fun restorePreviousWallpaper(
        context: Context,
        target: WallpaperTargetScreen = WallpaperTargetScreen.HOME
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(context.filesDir, "wallpapers/backup_previous.png")
            if (!file.exists()) {
                error("No previous wallpaper backup is available")
            }
            val bitmap = WallpaperImageProcessor.decodeSampledBitmap(file)
                ?: error("Previous wallpaper backup could not be decoded")
            try {
                val wm = WallpaperManager.getInstance(context)
                val flags = when (target) {
                    WallpaperTargetScreen.HOME -> WallpaperManager.FLAG_SYSTEM
                    WallpaperTargetScreen.LOCK -> WallpaperManager.FLAG_LOCK
                    WallpaperTargetScreen.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                }
                wm.setBitmap(bitmap, null, true, flags)
                "Previous wallpaper restored to ${target.label}"
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun backupCurrentWallpaper(context: Context, wm: WallpaperManager) {
        runCatching {
            val drawable = wm.peekFastDrawable() ?: wm.peekDrawable() ?: return
            val bmp = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                drawable.bitmap
            } else {
                val w = drawable.intrinsicWidth.coerceAtLeast(1)
                val h = drawable.intrinsicHeight.coerceAtLeast(1)
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
                    val canvas = Canvas(b)
                    drawable.setBounds(0, 0, w, h)
                    drawable.draw(canvas)
                }
            }
            val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
            val backupFile = File(dir, "backup_previous.png")
            FileOutputStream(backupFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
        }
    }

    private suspend fun loadBitmapFromUrlOrPath(urlOrPath: String): Bitmap? {
        val localFile = File(urlOrPath)
        if (localFile.exists()) {
            return WallpaperImageProcessor.decodeSampledBitmap(localFile)
        }
        val req = Request.Builder().url(urlOrPath).build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val tempFile = File.createTempFile("wp_dl_", ".tmp")
            return try {
                resp.body.byteStream().use { input ->
                    tempFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                WallpaperImageProcessor.decodeSampledBitmap(tempFile)
            } finally {
                runCatching { tempFile.delete() }
            }
        }
    }
}
