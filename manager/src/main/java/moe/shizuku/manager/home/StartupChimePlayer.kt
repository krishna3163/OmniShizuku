package moe.shizuku.manager.home

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.sin

/**
 * Lightweight PCM synthesizer reproducing the two-oscillator Startup Studio chime
 * (warm sine bass sweep 110 Hz -> 164.81 Hz layered with a triangle fifth 523.25 Hz -> 783.99 Hz)
 * without bundling any external audio files into the APK.
 */
object StartupChimePlayer {
    private const val SAMPLE_RATE = 22050
    private const val DURATION_SEC = 1.0f

    suspend fun play(): Unit = withContext(Dispatchers.Default) {
        runCatching {
            val count = (SAMPLE_RATE * DURATION_SEC).toInt()
            val samples = ShortArray(count)
            var phase1 = 0.0
            var phase2 = 0.0

            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE

                // Voice 1: 110 -> 164.81 Hz sine over 0.35s, exponential envelope decaying to 0.9s
                val f1 = if (t < 0.35) 110.0 + (164.81 - 110.0) * (t / 0.35) else 164.81
                phase1 += 2.0 * PI * f1 / SAMPLE_RATE
                val env1 = when {
                    t < 0.12 -> t / 0.12
                    t < 0.90 -> 1.0 - ((t - 0.12) / 0.78)
                    else -> 0.0
                }.coerceIn(0.0, 1.0)
                val v1 = sin(phase1) * 0.16 * env1 * env1

                // Voice 2: starts at 0.25s, 523.25 -> 783.99 Hz triangle wave
                val v2 = if (t >= 0.25) {
                    val lt = t - 0.25
                    val f2 = if (lt < 0.23) 523.25 + (783.99 - 523.25) * (lt / 0.23) else 783.99
                    phase2 += 2.0 * PI * f2 / SAMPLE_RATE
                    val env2 = when {
                        lt < 0.07 -> lt / 0.07
                        lt < 0.70 -> 1.0 - ((lt - 0.07) / 0.63)
                        else -> 0.0
                    }.coerceIn(0.0, 1.0)
                    val triangle = (2.0 / PI) * asin(sin(phase2))
                    triangle * 0.10 * env2 * env2
                } else {
                    0.0
                }

                samples[i] = ((v1 + v2).coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
            }

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()

            try {
                track.write(samples, 0, samples.size)
                track.play()
                kotlinx.coroutines.delay((DURATION_SEC * 1000L).toLong())
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }
}
