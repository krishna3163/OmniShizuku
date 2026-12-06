package moe.shizuku.plugin.shizutools.audio.mixer

import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pure Kotlin audio gain, dB conversion, and power-sum volume mixing utilities
 * used by Audio Master, Mixed Audio, and Sound Master.
 */
object VolumeMixer {

    fun mixVolumes(volumes: List<Float>, weights: List<Float>? = null): Float {
        if (volumes.isEmpty()) return 0f
        if (weights != null && weights.size == volumes.size) {
            val weightSum = weights.sum().takeIf { it > 0f } ?: 1f
            return volumes.indices.sumOf { i ->
                (volumes[i] * (weights[i] / weightSum)).toDouble()
            }.toFloat()
        }
        val powerSum = volumes.sumOf { (it * it).toDouble() }
        return sqrt(powerSum).toFloat()
    }

    fun volumeToDb(volumePercent: Float): Float {
        if (volumePercent <= 0f) return -60f
        return (20.0 * log10((volumePercent / 100f).toDouble())).toFloat().coerceAtLeast(-60f)
    }

    fun dbToLinear(db: Float): Float {
        if (db <= -60f) return 0f
        return 10.0.pow(db / 20.0).toFloat()
    }

    fun linearToDb(linear: Float): Float {
        if (linear <= 0f) return -60f
        return (20.0 * log10(linear.toDouble())).toFloat().coerceAtLeast(-60f)
    }

    fun applyGain(volumePercent: Float, gainDb: Float): Float {
        return volumePercent * dbToLinear(gainDb)
    }

    fun calculateHeadroom(volumes: List<Float>): Float {
        val peak = mixVolumes(volumes)
        if (peak <= 0f) return 60f
        return (-volumeToDb(peak)).coerceAtLeast(0f)
    }

    fun autoGain(volumes: List<Float>, targetDb: Float = -6f): Float {
        val currentDb = volumeToDb(mixVolumes(volumes))
        return (targetDb - currentDb).coerceIn(-59f, 11f)
    }
}
