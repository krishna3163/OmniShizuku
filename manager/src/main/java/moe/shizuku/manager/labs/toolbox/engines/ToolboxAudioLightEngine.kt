package moe.shizuku.manager.labs.toolbox.engines

import android.content.Context
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time native audio, torch, and haptic engine for Sound & Light Labs:
 * Noise (White/Pink/Brown/Rain/Sea/Wind/Fan), Tone maker (+ 165Hz water eject),
 * Metronome, Flashlight (Steady/Blink/SOS), Morse code emitter, and Sleep timer.
 */
object ToolboxAudioLightEngine {
    private const val SAMPLE_RATE = 44_100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var noiseJob: Job? = null
    private var toneJob: Job? = null
    private var metronomeJob: Job? = null
    private var torchJob: Job? = null
    private var morseJob: Job? = null
    private var sleepJob: Job? = null

    enum class NoiseColor { WHITE, PINK, BROWN, RAIN, SEA, WIND, FAN }

    fun startNoise(color: NoiseColor, volume: Float = 0.6f) {
        stopNoise()
        noiseJob = scope.launch {
            val bufSize = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            val track = createTrack(bufSize)
            val buf = ShortArray(bufSize / 2)
            var brown = 0.0
            var pink0 = 0.0; var pink1 = 0.0; var pink2 = 0.0
            var seaPhase = 0.0
            track.play()
            try {
                while (isActive) {
                    for (i in buf.indices) {
                        val w = Random.nextDouble(-1.0, 1.0)
                        val sample = when (color) {
                            NoiseColor.WHITE -> w
                            NoiseColor.BROWN, NoiseColor.RAIN -> {
                                brown = (brown + 0.02 * w) / 1.02
                                brown * 3.5
                            }
                            NoiseColor.PINK, NoiseColor.FAN -> {
                                pink0 = 0.997 * pink0 + w * 0.029
                                pink1 = 0.985 * pink1 + w * 0.032
                                pink2 = 0.950 * pink2 + w * 0.048
                                (pink0 + pink1 + pink2 + w * 0.1) * 0.8
                            }
                            NoiseColor.SEA, NoiseColor.WIND -> {
                                seaPhase += 0.00018
                                brown = (brown + 0.015 * w) / 1.015
                                val env = 0.5 + 0.5 * sin(seaPhase)
                                brown * 4.0 * env
                            }
                        }
                        buf[i] = (sample * volume.coerceIn(0f, 1f) * 32_767).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }
                    track.write(buf, 0, buf.size)
                }
            } finally {
                runCatching { track.stop(); track.release() }
            }
        }
    }

    fun stopNoise() {
        noiseJob?.cancel()
        noiseJob = null
    }

    fun startTone(hz: Float, volume: Float = 0.4f, square: Boolean = false) {
        stopTone()
        val freq = hz.coerceIn(20f, 18_000f)
        toneJob = scope.launch {
            val bufSize = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            val track = createTrack(bufSize)
            val buf = ShortArray(bufSize / 2)
            var phase = 0.0
            val phaseInc = 2.0 * PI * freq / SAMPLE_RATE
            track.play()
            try {
                while (isActive) {
                    for (i in buf.indices) {
                        val s = sin(phase)
                        val wave = if (square) (if (s >= 0) 0.7 else -0.7) else s
                        buf[i] = (wave * volume.coerceIn(0f, 1f) * 32_767).toInt().toShort()
                        phase += phaseInc
                        if (phase > 2.0 * PI) phase -= 2.0 * PI
                    }
                    track.write(buf, 0, buf.size)
                }
            } finally {
                runCatching { track.stop(); track.release() }
            }
        }
    }

    fun stopTone() {
        toneJob?.cancel()
        toneJob = null
    }

    fun startMetronome(bpm: Int, beatsPerBar: Int = 4, onTick: (Int) -> Unit = {}) {
        stopMetronome()
        val intervalMs = (60_000L / bpm.coerceIn(30, 240))
        metronomeJob = scope.launch {
            var beat = 0
            while (isActive) {
                val accent = beat % beatsPerBar.coerceAtLeast(1) == 0
                playClick(if (accent) 1200f else 800f)
                onTick(beat % beatsPerBar.coerceAtLeast(1))
                beat++
                delay(intervalMs)
            }
        }
    }

    fun stopMetronome() {
        metronomeJob?.cancel()
        metronomeJob = null
    }

    private fun playClick(hz: Float) {
        val len = SAMPLE_RATE / 40
        val track = createTrack(len * 2)
        val buf = ShortArray(len)
        for (i in buf.indices) {
            val env = 1.0 - (i.toDouble() / len)
            buf[i] = (sin(2.0 * PI * hz * i / SAMPLE_RATE) * env * 20_000).toInt().toShort()
        }
        runCatching {
            track.play()
            track.write(buf, 0, buf.size)
            track.stop()
            track.release()
        }
    }

    fun startFlashlightPattern(context: Context, mode: String, blinkMs: Long = 300L) {
        stopFlashlight(context)
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val camId = cm.cameraIdList.firstOrNull() ?: return
        when (mode) {
            "steady" -> runCatching { cm.setTorchMode(camId, true) }
            "blink" -> torchJob = scope.launch {
                while (isActive) {
                    runCatching { cm.setTorchMode(camId, true) }
                    delay(blinkMs.coerceIn(60L, 2000L))
                    runCatching { cm.setTorchMode(camId, false) }
                    delay(blinkMs.coerceIn(60L, 2000L))
                }
            }
            "sos" -> torchJob = scope.launch {
                val pattern = listOf(180L, 180L, 180L, 500L, 500L, 500L, 180L, 180L, 180L)
                while (isActive) {
                    pattern.forEach { dur ->
                        runCatching { cm.setTorchMode(camId, true) }
                        delay(dur)
                        runCatching { cm.setTorchMode(camId, false) }
                        delay(180L)
                    }
                    delay(900L)
                }
            }
        }
    }

    fun stopFlashlight(context: Context) {
        torchJob?.cancel()
        torchJob = null
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        cm.cameraIdList.firstOrNull()?.let { id -> runCatching { cm.setTorchMode(id, false) } }
    }

    private val morseMap = mapOf(
        'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".",
        'F' to "..-.", 'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---",
        'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---",
        'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-",
        'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--",
        'Z' to "--..", '0' to "-----", '1' to ".----", '2' to "..---",
        '3' to "...--", '4' to "....-", '5' to ".....", '6' to "-....",
        '7' to "--...", '8' to "---..", '9' to "----.", ' ' to "/",
    )

    fun toMorse(text: String): String =
        text.uppercase().mapNotNull { morseMap[it] }.joinToString(" ")

    fun sendMorse(context: Context, text: String, unitMs: Long = 160L, useLight: Boolean = true, useVibe: Boolean = true) {
        morseJob?.cancel()
        val encoded = toMorse(text)
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val camId = cm.cameraIdList.firstOrNull()
        @Suppress("DEPRECATION")
        val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        morseJob = scope.launch {
            encoded.forEach { ch ->
                when (ch) {
                    '.', '-' -> {
                        val dur = if (ch == '.') unitMs else unitMs * 3
                        if (useLight && camId != null) runCatching { cm.setTorchMode(camId, true) }
                        if (useVibe) vibrateCompat(vib, dur)
                        delay(dur)
                        if (useLight && camId != null) runCatching { cm.setTorchMode(camId, false) }
                        delay(unitMs)
                    }
                    ' ' -> delay(unitMs * 2)
                    '/' -> delay(unitMs * 4)
                }
            }
        }
    }

    fun startSleepTimer(context: Context, minutes: Int, fadeSound: Boolean = true, stopNoiseToo: Boolean = true) {
        sleepJob?.cancel()
        val totalMs = minutes.coerceAtLeast(1) * 60_000L
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        sleepJob = scope.launch {
            val fadeMs = if (fadeSound) 20_000L.coerceAtMost(totalMs) else 0L
            delay(totalMs - fadeMs)
            if (fadeSound) {
                val orig = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                val steps = 10
                repeat(steps) { idx ->
                    val next = ((orig * (steps - idx - 1)) / steps).coerceAtLeast(0)
                    runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0) }
                    delay(fadeMs / steps)
                }
            }
            if (stopNoiseToo) stopNoise()
        }
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
    }

    private fun vibrateCompat(vib: Vibrator, ms: Long) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(ms)
            }
        }
    }

    private fun createTrack(bufferSizeBytes: Int): AudioTrack =
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSizeBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
}
