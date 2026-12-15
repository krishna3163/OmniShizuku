package moe.shizuku.manager.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * Computes a power-of-two `inSampleSize` so an image of [outWidth] x [outHeight]
 * fits comfortably inside [maxWidth] x [maxHeight] without exceeding Canvas limits.
 */
fun computeBitmapSampleSize(
    outWidth: Int,
    outHeight: Int,
    maxWidth: Int,
    maxHeight: Int
): Int {
    if (outWidth <= 0 || outHeight <= 0 || maxWidth <= 0 || maxHeight <= 0) return 1
    var sample = 1
    while (
        (outWidth / sample > maxWidth || outHeight / sample > maxHeight) &&
        sample < (1 shl 20)
    ) {
        sample *= 2
    }
    return sample
}

/**
 * Decodes an image file downsampled to fit within [maxWidth] x [maxHeight] so Compose Canvas
 * never receives a giant (>100 MB) uncompressed hardware/software bitmap.
 */
fun decodeSampledBitmapFromFile(
    file: File,
    maxWidth: Int,
    maxHeight: Int
): Bitmap? {
    if (!file.isFile || maxWidth <= 0 || maxHeight <= 0) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sample = computeBitmapSampleSize(bounds.outWidth, bounds.outHeight, maxWidth, maxHeight)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
        }
        BitmapFactory.decodeFile(file.absolutePath, options)
    } catch (_: Throwable) {
        null
    }
}
