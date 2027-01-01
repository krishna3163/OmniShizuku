package moe.shizuku.manager.wallpaper.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.wallpaper.model.WallpaperEditorState
import moe.shizuku.manager.wallpaper.model.WallpaperFitMode
import moe.shizuku.manager.wallpaper.model.WallpaperPalette
import moe.shizuku.manager.wallpaper.model.WallpaperQuality
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object WallpaperImageProcessor {

    suspend fun decodeSampledBitmap(
        pathOrFile: File,
        maxDimension: Int = 2560
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!pathOrFile.exists()) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(pathOrFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
        var inSampleSize = 1
        while (bounds.outWidth / inSampleSize > maxDimension || bounds.outHeight / inSampleSize > maxDimension) {
            inSampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(pathOrFile.absolutePath, opts)
    }

    suspend fun applyEditor(
        source: Bitmap,
        state: WallpaperEditorState
    ): Bitmap = withContext(Dispatchers.Default) {
        // 1. Geometric transform (rotate & flip)
        val matrix = Matrix().apply {
            if (state.rotationDegrees != 0) {
                postRotate(state.rotationDegrees.toFloat())
            }
            val sx = if (state.flipHorizontal) -1f else 1f
            val sy = if (state.flipVertical) -1f else 1f
            if (sx != 1f || sy != 1f) {
                postScale(sx, sy)
            }
        }
        val transformed = if (!matrix.isIdentity) {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        // 2. Color matrix (brightness, contrast, saturation, hue, grayscale, sepia)
        val cm = buildColorMatrix(state)
        val result = Bitmap.createBitmap(transformed.width, transformed.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(transformed, 0f, 0f, paint)
        if (transformed !== source) {
            transformed.recycle()
        }

        // 3. Color / gradient overlay
        val overlayColor = state.overlayColorArgb
        if (overlayColor != null && state.overlayAlpha > 0.01f) {
            val overlayPaint = Paint().apply {
                color = overlayColor
                alpha = (state.overlayAlpha.coerceIn(0f, 0.85f) * 255).roundToInt()
            }
            canvas.drawRect(0f, 0f, result.width.toFloat(), result.height.toFloat(), overlayPaint)
        }

        // 4. Vignette
        if (state.vignette > 0.01f) {
            val cx = result.width / 2f
            val cy = result.height / 2f
            val radius = maxOf(cx, cy) * 1.15f
            val edgeAlpha = (state.vignette.coerceIn(0f, 1f) * 210).roundToInt()
            val gradient = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(android.graphics.Color.TRANSPARENT, android.graphics.Color.argb(edgeAlpha, 0, 0, 0)),
                floatArrayOf(0.42f, 1f),
                Shader.TileMode.CLAMP
            )
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = gradient }
            canvas.drawRect(0f, 0f, result.width.toFloat(), result.height.toFloat(), vignettePaint)
        }

        // 5. Optional blur (fast stack blur)
        val blur = state.blurRadius.roundToInt().coerceIn(0, 25)
        val blurred = if (blur > 0) {
            fastStackBlur(result, blur).also { if (it !== result) result.recycle() }
        } else {
            result
        }

        // 6. Optional sharpness (unsharp blend)
        if (state.sharpness > 0.05f) {
            applySharpen(blurred, state.sharpness).also { if (it !== blurred) blurred.recycle() }
        } else {
            blurred
        }
    }

    fun buildColorMatrix(state: WallpaperEditorState): ColorMatrix {
        val cm = ColorMatrix()

        // Contrast & Brightness
        val c = state.contrast.coerceIn(0.2f, 2.5f)
        val b = (state.brightness.coerceIn(-1f, 1f) * 128f) + (1f - c) * 127.5f
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, b,
                    0f, c, 0f, 0f, b,
                    0f, 0f, c, 0f, b,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )

        // Saturation
        val sat = if (state.grayscale) 0f else state.saturation.coerceIn(0f, 2.5f)
        val satMatrix = ColorMatrix().apply { setSaturation(sat) }
        cm.postConcat(satMatrix)

        // Hue rotation
        if (state.hue != 0f) {
            val rad = Math.toRadians(state.hue.toDouble())
            val cosVal = cos(rad).toFloat()
            val sinVal = sin(rad).toFloat()
            val lumR = 0.213f
            val lumG = 0.715f
            val lumB = 0.072f
            cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        lumR + cosVal * (1 - lumR) + sinVal * (-lumR),
                        lumG + cosVal * (-lumG) + sinVal * (-lumG),
                        lumB + cosVal * (-lumB) + sinVal * (1 - lumB),
                        0f, 0f,
                        lumR + cosVal * (-lumR) + sinVal * (0.143f),
                        lumG + cosVal * (1 - lumG) + sinVal * (0.140f),
                        lumB + cosVal * (-lumB) + sinVal * (-0.283f),
                        0f, 0f,
                        lumR + cosVal * (-lumR) + sinVal * (-(1 - lumR)),
                        lumG + cosVal * (-lumG) + sinVal * (lumG),
                        lumB + cosVal * (1 - lumB) + sinVal * (lumB),
                        0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        // Sepia
        if (state.sepia) {
            cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        return cm
    }

    fun cropAndScaleForScreen(
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        fitMode: WallpaperFitMode
    ): Bitmap {
        if (targetW <= 0 || targetH <= 0) return source
        return when (fitMode) {
            WallpaperFitMode.FILL, WallpaperFitMode.SCROLLABLE -> {
                val scale = maxOf(
                    targetW.toFloat() / source.width,
                    targetH.toFloat() / source.height
                )
                val scaledW = (source.width * scale).roundToInt().coerceAtLeast(targetW)
                val scaledH = (source.height * scale).roundToInt().coerceAtLeast(targetH)
                val scaled = Bitmap.createScaledBitmap(source, scaledW, scaledH, true)
                val x = ((scaledW - targetW) / 2).coerceAtLeast(0)
                val y = ((scaledH - targetH) / 2).coerceAtLeast(0)
                val cropped = Bitmap.createBitmap(scaled, x, y, targetW, targetH)
                if (scaled !== source && scaled !== cropped) scaled.recycle()
                cropped
            }
            WallpaperFitMode.FIT -> {
                val scale = min(
                    targetW.toFloat() / source.width,
                    targetH.toFloat() / source.height
                )
                val scaledW = (source.width * scale).roundToInt().coerceAtLeast(1)
                val scaledH = (source.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(source, scaledW, scaledH, true)
                val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(output)
                canvas.drawColor(android.graphics.Color.BLACK)
                canvas.drawBitmap(
                    scaled,
                    (targetW - scaledW) / 2f,
                    (targetH - scaledH) / 2f,
                    Paint(Paint.FILTER_BITMAP_FLAG)
                )
                if (scaled !== source) scaled.recycle()
                output
            }
        }
    }

    fun scaleForQuality(source: Bitmap, quality: WallpaperQuality): Bitmap {
        val maxW = quality.maxWidth ?: return source
        if (source.width <= maxW && source.height <= maxW) return source
        val ratio = maxW.toFloat() / maxOf(source.width, source.height)
        val w = (source.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (source.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    suspend fun extractPalette(bitmap: Bitmap): WallpaperPalette = withContext(Dispatchers.Default) {
        val palette = Palette.from(bitmap).generate()
        val dominant = palette.getDominantColor(0xFFEAB308.toInt())
        WallpaperPalette(
            dominant = Color(dominant),
            vibrant = palette.vibrantSwatch?.rgb?.let { Color(it) },
            muted = palette.mutedSwatch?.rgb?.let { Color(it) },
            darkVibrant = palette.darkVibrantSwatch?.rgb?.let { Color(it) },
            lightVibrant = palette.lightVibrantSwatch?.rgb?.let { Color(it) }
        )
    }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        displayName: String,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = if (format == Bitmap.CompressFormat.PNG) "png" else "jpg"
            val mime = if (format == Bitmap.CompressFormat.PNG) "image/png" else "image/jpeg"
            val fileName = "${displayName.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.$ext"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/OmniShizukuWallpapers"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Failed to create MediaStore entry")
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(format, 95, out)
                } ?: error("Failed to open output stream")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                    "OmniShizukuWallpapers"
                ).apply { mkdirs() }
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(format, 95, out)
                }
                Uri.fromFile(outFile)
            }
        }
    }

    /**
     * Lightweight box-approximated stack blur for off-main-thread previews and exports.
     */
    fun fastStackBlur(src: Bitmap, radius: Int): Bitmap {
        if (radius <= 0) return src
        val scale = if (src.width > 1080) 0.5f else 1f
        val work = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                src,
                (src.width * scale).roundToInt().coerceAtLeast(1),
                (src.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            src.copy(Bitmap.Config.ARGB_8888, true)
        }
        val w = work.width
        val h = work.height
        val pix = IntArray(w * h)
        work.getPixels(pix, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        val r = radius.coerceIn(1, 25)
        val div = r * 2 + 1

        // Horizontal pass
        for (y in 0 until h) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            val rowOffset = y * w
            for (i in -r..r) {
                val p = pix[rowOffset + i.coerceIn(0, w - 1)]
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (x in 0 until w) {
                tmp[rowOffset + x] = (0xFF shl 24) or
                    ((rSum / div) shl 16) or
                    ((gSum / div) shl 8) or
                    (bSum / div)
                val outIdx = (x - r).coerceIn(0, w - 1)
                val inIdx = (x + r + 1).coerceIn(0, w - 1)
                val pOut = pix[rowOffset + outIdx]
                val pIn = pix[rowOffset + inIdx]
                rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }

        // Vertical pass
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val p = tmp[i.coerceIn(0, h - 1) * w + x]
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (y in 0 until h) {
                pix[y * w + x] = (0xFF shl 24) or
                    ((rSum / div) shl 16) or
                    ((gSum / div) shl 8) or
                    (bSum / div)
                val outIdx = (y - r).coerceIn(0, h - 1)
                val inIdx = (y + r + 1).coerceIn(0, h - 1)
                val pOut = tmp[outIdx * w + x]
                val pIn = tmp[inIdx * w + x]
                rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
        work.setPixels(pix, 0, w, 0, 0, w, h)
        return if (scale < 1f) {
            val upscaled = Bitmap.createScaledBitmap(work, src.width, src.height, true)
            work.recycle()
            upscaled
        } else {
            work
        }
    }

    private fun applySharpen(src: Bitmap, amount: Float): Bitmap {
        val w = src.width
        val h = src.height
        if (w < 3 || h < 3) return src
        val blurred = fastStackBlur(src, 1)
        val srcPix = IntArray(w * h)
        val blurPix = IntArray(w * h)
        src.getPixels(srcPix, 0, w, 0, 0, w, h)
        blurred.getPixels(blurPix, 0, w, 0, 0, w, h)
        if (blurred !== src) blurred.recycle()

        val k = amount.coerceIn(0f, 1f) * 1.4f
        for (i in srcPix.indices) {
            val sp = srcPix[i]
            val bp = blurPix[i]
            val r = (((sp ushr 16) and 0xFF) + k * (((sp ushr 16) and 0xFF) - ((bp ushr 16) and 0xFF))).roundToInt().coerceIn(0, 255)
            val g = (((sp ushr 8) and 0xFF) + k * (((sp ushr 8) and 0xFF) - ((bp ushr 8) and 0xFF))).roundToInt().coerceIn(0, 255)
            val b = ((sp and 0xFF) + k * ((sp and 0xFF) - (bp and 0xFF))).roundToInt().coerceIn(0, 255)
            srcPix[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(srcPix, w, h, Bitmap.Config.ARGB_8888)
    }
}
