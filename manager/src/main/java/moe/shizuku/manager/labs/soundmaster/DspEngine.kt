package moe.shizuku.manager.labs.soundmaster

import moe.shizuku.manager.ai.diagnostics.DiagnosticModule
import moe.shizuku.manager.ai.diagnostics.OmniErrorCollector

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import android.os.Process
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.shizuku.manager.labs.common.AudioDspForegroundService
import moe.shizuku.manager.labs.common.AudioEffectOwnershipCoordinator
import moe.shizuku.manager.labs.common.AudioSessionTracker
import moe.shizuku.manager.utils.LogRedactor
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * RBJ Audio EQ Cookbook second-order IIR biquad filter.
 * Safe for both real-time sample processing and unit-tested frequency response calculation.
 */
class BiquadFilter(
    val type: BiquadFilterType = BiquadFilterType.PEAK,
    val frequencyHz: Float = 1000f,
    val gainDb: Float = 0f,
    val q: Float = 1.41f,
    val sampleRateHz: Int = 48000
) {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    init {
        computeCoefficients()
    }

    private fun computeCoefficients() {
        val sr = sampleRateHz.coerceIn(8000, 192000).toDouble()
        val f0 = frequencyHz.coerceIn(10f, (sr * 0.45).toFloat()).toDouble()
        val qSafe = q.coerceIn(0.1f, 20f).toDouble()
        val aGain = 10.0.pow(gainDb.coerceIn(-24f, 24f) / 40.0)
        val w0 = 2.0 * PI * f0 / sr
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * qSafe)

        var a0 = 1.0
        when (type) {
            BiquadFilterType.PEAK -> {
                b0 = 1.0 + alpha * aGain
                b1 = -2.0 * cosW0
                b2 = 1.0 - alpha * aGain
                a0 = 1.0 + alpha / aGain
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha / aGain
            }
            BiquadFilterType.LOW_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(aGain) * alpha
                b0 = aGain * ((aGain + 1.0) - (aGain - 1.0) * cosW0 + twoSqrtAAlpha)
                b1 = 2.0 * aGain * ((aGain - 1.0) - (aGain + 1.0) * cosW0)
                b2 = aGain * ((aGain + 1.0) - (aGain - 1.0) * cosW0 - twoSqrtAAlpha)
                a0 = (aGain + 1.0) + (aGain - 1.0) * cosW0 + twoSqrtAAlpha
                a1 = -2.0 * ((aGain - 1.0) + (aGain + 1.0) * cosW0)
                a2 = (aGain + 1.0) + (aGain - 1.0) * cosW0 - twoSqrtAAlpha
            }
            BiquadFilterType.HIGH_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(aGain) * alpha
                b0 = aGain * ((aGain + 1.0) + (aGain - 1.0) * cosW0 + twoSqrtAAlpha)
                b1 = -2.0 * aGain * ((aGain - 1.0) + (aGain + 1.0) * cosW0)
                b2 = aGain * ((aGain + 1.0) + (aGain - 1.0) * cosW0 - twoSqrtAAlpha)
                a0 = (aGain + 1.0) - (aGain - 1.0) * cosW0 + twoSqrtAAlpha
                a1 = 2.0 * ((aGain - 1.0) - (aGain + 1.0) * cosW0)
                a2 = (aGain + 1.0) - (aGain - 1.0) * cosW0 - twoSqrtAAlpha
            }
            BiquadFilterType.LOW_PASS -> {
                b0 = (1.0 - cosW0) / 2.0
                b1 = 1.0 - cosW0
                b2 = (1.0 - cosW0) / 2.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }
            BiquadFilterType.HIGH_PASS -> {
                b0 = (1.0 + cosW0) / 2.0
                b1 = -(1.0 + cosW0)
                b2 = (1.0 + cosW0) / 2.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }
            BiquadFilterType.BAND_PASS -> {
                b0 = alpha
                b1 = 0.0
                b2 = -alpha
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }
            BiquadFilterType.NOTCH -> {
                b0 = 1.0
                b1 = -2.0 * cosW0
                b2 = 1.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }
        }
        if (abs(a0) < 1e-12) a0 = 1.0
        b0 /= a0
        b1 /= a0
        b2 /= a0
        a1 /= a0
        a2 /= a0
    }

    fun process(sample: Float): Float {
        val x0 = sample.toDouble()
        val y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1
        x1 = x0
        y2 = y1
        y1 = y0
        return y0.toFloat()
    }

    fun reset() {
        x1 = 0.0
        x2 = 0.0
        y1 = 0.0
        y2 = 0.0
    }

    fun frequencyResponseDb(freqHz: Float): Float {
        val w = 2.0 * PI * freqHz / sampleRateHz.coerceIn(8000, 192000)
        val cosW = cos(w)
        val sinW = sin(w)
        val cos2W = cos(2.0 * w)
        val sin2W = sin(2.0 * w)

        val numRe = b0 + b1 * cosW + b2 * cos2W
        val numIm = -(b1 * sinW + b2 * sin2W)
        val denRe = 1.0 + a1 * cosW + a2 * cos2W
        val denIm = -(a1 * sinW + a2 * sin2W)

        val numMag2 = numRe * numRe + numIm * numIm
        val denMag2 = max(1e-12, denRe * denRe + denIm * denIm)
        return (10.0 * log10(max(1e-12, numMag2 / denMag2))).toFloat()
    }
}

class DynamicRangeCompressor(
    private val sampleRateHz: Int = 48000
) {
    private var envLinear = 0.0

    fun process(sample: Float, config: CompressorConfig): Float {
        if (!config.enabled) return sample
        val absIn = max(1e-7, abs(sample.toDouble()))

        val attackCoeff = exp(-1.0 / (max(0.5f, config.attackMs) * 0.001 * sampleRateHz))
        val releaseCoeff = exp(-1.0 / (max(5f, config.releaseMs) * 0.001 * sampleRateHz))

        envLinear = if (absIn > envLinear) {
            attackCoeff * envLinear + (1.0 - attackCoeff) * absIn
        } else {
            releaseCoeff * envLinear + (1.0 - releaseCoeff) * absIn
        }
        val envDb = 20.0 * log10(max(1e-7, envLinear))

        val threshold = config.thresholdDb.toDouble()
        val ratio = max(1.0, config.ratio.toDouble())
        val knee = max(0.0, config.kneeDb.toDouble())

        val over = envDb - threshold
        val gainReductionDb = when {
            2.0 * over < -knee -> 0.0
            2.0 * abs(over) <= knee -> {
                val x = over + knee / 2.0
                (1.0 / ratio - 1.0) * (x * x) / (2.0 * max(0.1, knee))
            }
            else -> (1.0 / ratio - 1.0) * over
        }

        val totalGainDb = gainReductionDb + config.makeupGainDb
        val linearGain = 10.0.pow(totalGainDb / 20.0)
        return (sample * linearGain).toFloat()
    }
}

class BrickwallLimiter(
    private val sampleRateHz: Int = 48000
) {
    private var env = 1.0

    fun process(sample: Float, config: LimiterConfig): Float {
        if (!config.enabled) return sample.coerceIn(-1f, 1f)
        val ceilingLinear = 10.0.pow(config.ceilingDb.coerceIn(-12f, 0f) / 20.0)
        val absSample = abs(sample.toDouble())
        val targetGain = if (absSample > ceilingLinear) ceilingLinear / absSample else 1.0
        val releaseCoeff = exp(-1.0 / (max(5f, config.releaseMs) * 0.001 * sampleRateHz))
        env = if (targetGain < env) targetGain else releaseCoeff * env + (1.0 - releaseCoeff) * targetGain
        return (sample * env).toFloat().coerceIn(-ceilingLinear.toFloat(), ceilingLinear.toFloat())
    }
}

data class WavImpulseResponse(
    val name: String,
    val sampleRateHz: Int,
    val taps: FloatArray
)

object WavConvolver {
    private const val MAX_FILE_BYTES = 2 * 1024 * 1024
    private const val MAX_TAPS = 65536

    fun parseWav(bytes: ByteArray, name: String): Result<WavImpulseResponse> {
        if (bytes.size < 44) return Result.failure(IllegalArgumentException("WAV file too small"))
        if (bytes.size > MAX_FILE_BYTES) return Result.failure(IllegalArgumentException("WAV IR exceeds 2 MB limit"))
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val riff = ByteArray(4).apply { bb.get(this) }.decodeToString()
        bb.int // chunk size
        val wave = ByteArray(4).apply { bb.get(this) }.decodeToString()
        if (riff != "RIFF" || wave != "WAVE") {
            return Result.failure(IllegalArgumentException("Invalid RIFF/WAVE header"))
        }

        var audioFormat = 1
        var channels = 1
        var sampleRate = 48000
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0

        while (bb.remaining() >= 8) {
            val chunkId = ByteArray(4).apply { bb.get(this) }.decodeToString()
            val chunkSize = bb.int
            if (chunkSize < 0 || chunkSize > bb.remaining()) break
            when (chunkId) {
                "fmt " -> {
                    val start = bb.position()
                    audioFormat = bb.short.toInt() and 0xFFFF
                    channels = bb.short.toInt() and 0xFFFF
                    sampleRate = bb.int
                    bb.int // byte rate
                    bb.short // block align
                    bitsPerSample = bb.short.toInt() and 0xFFFF
                    bb.position(start + chunkSize)
                }
                "data" -> {
                    dataOffset = bb.position()
                    dataSize = chunkSize
                    break
                }
                else -> bb.position(bb.position() + chunkSize)
            }
        }

        if (dataOffset < 0 || dataSize <= 0) {
            return Result.failure(IllegalArgumentException("WAV data chunk missing"))
        }
        if (audioFormat !in listOf(1, 3)) {
            return Result.failure(IllegalArgumentException("Unsupported WAV encoding ($audioFormat); use PCM or IEEE Float"))
        }

        val bytesPerSample = bitsPerSample / 8
        if (bytesPerSample !in listOf(2, 3, 4)) {
            return Result.failure(IllegalArgumentException("Unsupported bit depth: $bitsPerSample"))
        }

        val frameSize = bytesPerSample * max(1, channels)
        val totalFrames = min(MAX_TAPS, dataSize / frameSize)
        val taps = FloatArray(totalFrames)
        bb.position(dataOffset)

        for (i in 0 until totalFrames) {
            var mono = 0f
            for (ch in 0 until channels) {
                val sample = when {
                    audioFormat == 3 && bitsPerSample == 32 -> bb.float
                    bitsPerSample == 16 -> bb.short / 32768f
                    bitsPerSample == 24 -> {
                        val b0 = bb.get().toInt() and 0xFF
                        val b1 = bb.get().toInt() and 0xFF
                        val b2 = bb.get().toInt()
                        ((b2 shl 16) or (b1 shl 8) or b0) / 8388608f
                    }
                    else -> bb.int / 2147483648f
                }
                mono += sample
            }
            taps[i] = mono / max(1, channels)
        }

        return Result.success(WavImpulseResponse(name = name, sampleRateHz = sampleRate, taps = taps))
    }

    fun convolveDirect(input: FloatArray, ir: FloatArray, wetMix: Float): FloatArray {
        if (ir.isEmpty() || wetMix <= 0f) return input
        val out = FloatArray(input.size)
        val taps = min(ir.size, 256)
        val dry = 1f - wetMix.coerceIn(0f, 1f)
        val wet = wetMix.coerceIn(0f, 1f)
        for (n in input.indices) {
            var acc = 0f
            val kMax = min(n + 1, taps)
            for (k in 0 until kMax) {
                acc += input[n - k] * ir[k]
            }
            out[n] = input[n] * dry + acc * wet
        }
        return out
    }
}

object FftAnalyzer {
    fun computeSpectrum32(samples: FloatArray): FloatArray {
        val n = 256
        val real = DoubleArray(n)
        val imag = DoubleArray(n)
        val copyLen = min(samples.size, n)
        for (i in 0 until copyLen) {
            val hann = 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
            real[i] = samples[i] * hann
        }

        // Bit-reversal permutation
        var j = 0
        for (i in 0 until n) {
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
            var m = n shr 1
            while (m >= 1 && j >= m) {
                j -= m
                m = m shr 1
            }
            j += m
        }

        // Iterative Cooley-Tukey FFT
        var size = 2
        while (size <= n) {
            val half = size shr 1
            val angleStep = -2.0 * PI / size
            for (start in 0 until n step size) {
                for (k in 0 until half) {
                    val angle = k * angleStep
                    val wr = cos(angle)
                    val wi = sin(angle)
                    val even = start + k
                    val odd = even + half
                    val tr = wr * real[odd] - wi * imag[odd]
                    val ti = wr * imag[odd] + wi * real[odd]
                    real[odd] = real[even] - tr
                    imag[odd] = imag[even] - ti
                    real[even] += tr
                    imag[even] += ti
                }
            }
            size = size shl 1
        }

        val bins = FloatArray(32)
        val usableBins = n / 2
        for (b in 0 until 32) {
            val lo = (b * usableBins) / 32
            val hi = max(lo + 1, ((b + 1) * usableBins) / 32)
            var sum = 0.0
            for (k in lo until hi) {
                sum += sqrt(real[k] * real[k] + imag[k] * imag[k])
            }
            val mag = (sum / (hi - lo)) / (n / 4.0)
            val db = 20.0 * log10(max(1e-5, mag))
            bins[b] = ((db + 72.0) / 72.0).toFloat().coerceIn(0f, 1f)
        }
        return bins
    }
}

object SoundMasterEngine {
    private const val PREFS_NAME = "omnishizuku_soundmaster_prefs"
    private const val KEY_CONFIG = "dsp_config_json"
    private const val KEY_PROFILE_PREFIX = "output_profile_"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _config = MutableStateFlow(DspConfig())
    val config: StateFlow<DspConfig> = _config.asStateFlow()

    private val _spectrum = MutableStateFlow(SpectrumFrame())
    val spectrum: StateFlow<SpectrumFrame> = _spectrum.asStateFlow()

    private val _systemStatus = MutableStateFlow(SystemAudioAttachmentStatus())
    val systemStatus: StateFlow<SystemAudioAttachmentStatus> = _systemStatus.asStateFlow()

    private val _engineLogs = MutableStateFlow<List<String>>(emptyList())
    val engineLogs: StateFlow<List<String>> = _engineLogs.asStateFlow()

    private val _isAuditionPlaying = MutableStateFlow(false)
    val isAuditionPlaying: StateFlow<Boolean> = _isAuditionPlaying.asStateFlow()

    private var initialized = false
    private var auditionThread: Thread? = null
    @Volatile private var auditionRunning = false

    private data class SystemSessionHolder(
        var dynamicsProcessing: DynamicsProcessing? = null,
        var fallbackEqualizer: Equalizer? = null,
        var bassBoost: BassBoost? = null
    )

    private val sessionEffects = ConcurrentHashMap<Int, SystemSessionHolder>()
    private var attachedBandCount: Int = 0
    @Volatile private var appContext: Context? = null
    @Volatile private var activeConvolverIr: WavImpulseResponse? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        AudioSessionTracker.ensureStarted(context)
        if (initialized) {
            if (_config.value.mode == SoundMasterMode.SYSTEM_AUDIO &&
                _config.value.masterEnabled &&
                sessionEffects.isEmpty() &&
                AudioEffectOwnershipCoordinator.activeOwner.value == AudioEffectOwnershipCoordinator.Owner.NONE
            ) {
                attachSystemAudio(context)
            }
            return
        }
        initialized = true
        AudioEffectOwnershipCoordinator.registerReleaseCallback(
            AudioEffectOwnershipCoordinator.Owner.SOUND_MASTER
        ) {
            detachSystemAudio()
        }
        AudioSessionTracker.registerListener { sessions ->
            val cfg = _config.value
            if (cfg.masterEnabled &&
                cfg.mode == SoundMasterMode.SYSTEM_AUDIO &&
                AudioEffectOwnershipCoordinator.activeOwner.value == AudioEffectOwnershipCoordinator.Owner.SOUND_MASTER
            ) {
                syncSystemSessions(sessions, cfg)
            }
        }
        val prefs = prefs(context)
        val raw = prefs.getString(KEY_CONFIG, null)
        if (!raw.isNullOrBlank()) {
            runCatching { json.decodeFromString<DspConfig>(raw) }
                .onSuccess { _config.value = it }
        }
        _config.value.convolver.irPath?.let { path ->
            val irFile = File(path)
            if (irFile.isFile) {
                runCatching { WavConvolver.parseWav(irFile.readBytes(), irFile.name) }
                    .getOrNull()?.onSuccess { activeConvolverIr = it }
            }
        }
        appendLog("SoundMaster DSP initialized (${_config.value.mode.label})")
        if (_config.value.masterEnabled && _config.value.mode == SoundMasterMode.SYSTEM_AUDIO) {
            attachSystemAudio(context)
        }
    }

    fun updateConfig(context: Context, transform: (DspConfig) -> DspConfig) {
        val updated = transform(_config.value)
        _config.value = updated
        prefs(context).edit().putString(KEY_CONFIG, json.encodeToString(updated)).apply()
        saveOutputProfileSnapshot(context, updated.activeOutputProfile, updated)
        if (updated.masterEnabled && updated.mode == SoundMasterMode.SYSTEM_AUDIO) {
            val desiredBands = updated.bands.size.coerceIn(5, 31)
            val hasDp = sessionEffects.values.any { it.dynamicsProcessing != null }
            val dpNeedsRecreate = hasDp && attachedBandCount != desiredBands
            if (sessionEffects.isEmpty() || dpNeedsRecreate) {
                attachSystemAudio(context)
            } else {
                applyToSystemAudio()
            }
        } else if (sessionEffects.isNotEmpty() || AudioEffectOwnershipCoordinator.activeOwner.value == AudioEffectOwnershipCoordinator.Owner.SOUND_MASTER) {
            detachSystemAudio()
        }
    }

    fun applyPreset(context: Context, preset: EqPreset) {
        updateConfig(context) { cfg ->
            cfg.copy(
                masterEnabled = true,
                activePresetId = preset.id,
                preampDb = preset.preampDb,
                activeAutoEqName = null,
                bands = SoundMasterPresets.createBands(cfg.eqBandMode, preset.gains10BandDb)
            )
        }
        appendLog("Applied preset: ${preset.name} (${cfgModeLabel()})")
    }

    fun setBandMode(context: Context, mode: EqBandMode) {
        updateConfig(context) { cfg ->
            cfg.copy(
                eqBandMode = mode,
                bands = SoundMasterPresets.resampleBands(cfg.bands, mode)
            )
        }
        appendLog("Switched EQ topology to ${mode.label}")
    }

    fun updateBand(context: Context, index: Int, gainDb: Float, frequencyHz: Float? = null, q: Float? = null, filterType: BiquadFilterType? = null) {
        updateConfig(context) { cfg ->
            val newBands = cfg.bands.map { band ->
                if (band.index == index) {
                    band.copy(
                        gainDb = gainDb.coerceIn(-15f, 15f),
                        frequencyHz = frequencyHz?.coerceIn(20f, 20000f) ?: band.frequencyHz,
                        q = q?.coerceIn(0.2f, 12f) ?: band.q,
                        filterType = filterType ?: band.filterType
                    )
                } else band
            }
            cfg.copy(
                activePresetId = "custom",
                bands = newBands
            )
        }
    }

    fun applyAutoEqTarget(context: Context, target: AutoEqTarget) {
        updateConfig(context) { cfg ->
            cfg.copy(
                masterEnabled = true,
                eqBandMode = EqBandMode.PARAMETRIC,
                activePresetId = "custom",
                preampDb = target.preampDb.coerceIn(-12f, 6f),
                activeAutoEqName = "${target.brand} ${target.model}".trim(),
                bands = target.filters.mapIndexed { i, b -> b.copy(index = i) }
            )
        }
        appendLog("Applied AutoEQ profile: ${target.brand} ${target.model} (${target.source})")
    }

    fun switchOutputProfile(context: Context, profile: OutputProfileType) {
        val raw = prefs(context).getString(KEY_PROFILE_PREFIX + profile.name, null)
        val restored = raw?.let { runCatching { json.decodeFromString<DspConfig>(it) }.getOrNull() }
        if (restored != null) {
            val next = restored.copy(activeOutputProfile = profile)
            _config.value = next
            prefs(context).edit().putString(KEY_CONFIG, json.encodeToString(next)).apply()
            if (next.mode == SoundMasterMode.SYSTEM_AUDIO) {
                val desiredBands = next.bands.size.coerceIn(5, 31)
                val hasDp = sessionEffects.values.any { it.dynamicsProcessing != null }
                val dpNeedsRecreate = hasDp && attachedBandCount != desiredBands
                if (sessionEffects.isEmpty() || dpNeedsRecreate) {
                    attachSystemAudio(context)
                } else {
                    applyToSystemAudio()
                }
            } else {
                detachSystemAudio()
            }
            appendLog("Loaded saved profile for ${profile.label}")
        } else {
            updateConfig(context) { it.copy(activeOutputProfile = profile) }
            appendLog("Created profile slot for ${profile.label}")
        }
    }

    private fun saveOutputProfileSnapshot(context: Context, profile: OutputProfileType, cfg: DspConfig) {
        prefs(context).edit().putString(KEY_PROFILE_PREFIX + profile.name, json.encodeToString(cfg)).apply()
    }

    fun loadConvolverWav(context: Context, file: File): Result<WavImpulseResponse> {
        val maxWavBytes = 2L * 1024L * 1024L
        if (file.length() > maxWavBytes) {
            return Result.failure(IllegalArgumentException("WAV IR exceeds 2 MB limit (${file.length()} bytes)"))
        }
        val bytes = runCatching { file.readBytes() }.getOrElse { return Result.failure(it) }
        val parsed = WavConvolver.parseWav(bytes, file.name)
        parsed.onSuccess { ir ->
            activeConvolverIr = ir
            updateConfig(context) { cfg ->
                cfg.copy(
                    convolver = cfg.convolver.copy(
                        enabled = true,
                        irName = ir.name,
                        irPath = file.absolutePath,
                        sampleRateHz = ir.sampleRateHz,
                        tapCount = ir.taps.size
                    )
                )
            }
            appendLog("Loaded Convolver IR: ${ir.name} (${ir.sampleRateHz} Hz, ${ir.taps.size} taps)")
        }
        return parsed
    }

    @Synchronized
    fun attachSystemAudio(context: Context) {
        appContext = context.applicationContext
        AudioSessionTracker.ensureStarted(context)
        AudioEffectOwnershipCoordinator.acquire(AudioEffectOwnershipCoordinator.Owner.SOUND_MASTER)
        val cfg = _config.value
        val bandCount = cfg.bands.size.coerceIn(5, 31)
        if (attachedBandCount != bandCount) {
            releaseAllSessionEffects()
            attachedBandCount = bandCount
        }

        val targetSessions = buildSet {
            add(0)
            addAll(AudioSessionTracker.currentSessions())
        }
        syncSystemSessions(targetSessions, cfg)

        if (sessionEffects.isNotEmpty()) {
            val appCount = (sessionEffects.keys - 0).size
            val hasDp = sessionEffects.values.any { it.dynamicsProcessing != null }
            val sessionLabel = if (appCount > 0) "session 0 + $appCount app session(s)" else "global session 0"
            _systemStatus.value = SystemAudioAttachmentStatus(
                supported = true,
                attached = true,
                driverName = if (hasDp) "Android DynamicsProcessing (API 28+)" else "Android Equalizer Effect",
                detail = "Attached to $sessionLabel ($bandCount bands)."
            )
            AudioDspForegroundService.sync(context, cfg.masterEnabled, "SoundMaster DSP active ($sessionLabel)")
            appendLog("System Audio Mode: attached to $sessionLabel")
        } else {
            _systemStatus.value = SystemAudioAttachmentStatus(
                supported = false,
                attached = false,
                driverName = "Restricted by Android / OEM Audio HAL",
                detail = "Global session 0 audio effects were blocked. Use App Audio Mode for full DSP."
            )
            AudioDspForegroundService.sync(context, false)
            appendLog("System Audio Mode unavailable on this device")
        }
    }

    @Synchronized
    private fun syncSystemSessions(sessions: Set<Int>, cfg: DspConfig) {
        val wanted = buildSet {
            add(0)
            addAll(sessions)
        }
        sessionEffects.keys.toList().forEach { sid ->
            if (sid !in wanted) {
                sessionEffects.remove(sid)?.let { releaseSessionHolder(it) }
            }
        }
        val bandCount = cfg.bands.size.coerceIn(5, 31)
        wanted.forEach { sid ->
            val holder = sessionEffects.getOrPut(sid) { SystemSessionHolder() }
            if (holder.dynamicsProcessing == null && holder.fallbackEqualizer == null) {
                attachSessionHolder(sid, holder, bandCount, cfg)
                if (holder.dynamicsProcessing == null && holder.fallbackEqualizer == null) {
                    sessionEffects.remove(sid)
                }
            }
            applyHolderConfig(holder, cfg)
        }
        attachedBandCount = bandCount
        appContext?.let { ctx ->
            if (sessionEffects.isNotEmpty()) {
                val appCount = (sessionEffects.keys - 0).size
                val hasDp = sessionEffects.values.any { it.dynamicsProcessing != null }
                val sessionLabel = if (appCount > 0) "session 0 + $appCount app session(s)" else "global session 0"
                _systemStatus.value = SystemAudioAttachmentStatus(
                    supported = true,
                    attached = true,
                    driverName = if (hasDp) "Android DynamicsProcessing (API 28+)" else "Android Equalizer Effect",
                    detail = "Attached to $sessionLabel ($bandCount bands)."
                )
                AudioDspForegroundService.sync(ctx, cfg.masterEnabled, "SoundMaster DSP active ($sessionLabel)")
            }
        }
    }

    private fun attachSessionHolder(
        sessionId: Int,
        holder: SystemSessionHolder,
        bandCount: Int,
        cfg: DspConfig
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val dpConfig = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    true, bandCount,
                    true, bandCount,
                    true, bandCount,
                    true
                ).build()
                val dp = DynamicsProcessing(0, sessionId, dpConfig)
                dp.enabled = cfg.masterEnabled
                holder.dynamicsProcessing = dp
                return
            }.onFailure { err ->
                if (sessionId == 0) {
                    val detail = err.message ?: err.javaClass.simpleName
                    appendLog("DynamicsProcessing session 0 rejected: $detail")
                    runCatching {
                        OmniErrorCollector.capture(
                            module = DiagnosticModule.SOUND_MASTER,
                            operation = "attach_dynamics_processing",
                            message = "DynamicsProcessing session 0 rejected: $detail",
                            errorCode = "AUDIO_DSP_ATTACH_FAILED",
                            throwable = err
                        )
                    }
                }
            }
        }

        runCatching {
            val eq = Equalizer(0, sessionId)
            eq.enabled = cfg.masterEnabled
            holder.fallbackEqualizer = eq
            holder.bassBoost = runCatching {
                BassBoost(0, sessionId).apply {
                    enabled = cfg.masterEnabled && cfg.bassBoost.enabled
                }
            }.getOrNull()
        }.onFailure { err ->
            if (sessionId == 0) {
                appendLog("Fallback Equalizer session 0 failed: ${err.message}")
            }
        }
    }

    private fun monotonicCutoffs(bands: List<EqBand>, count: Int): FloatArray {
        val out = FloatArray(count)
        if (count == 0) return out
        val sortedFreqs = bands.map { it.frequencyHz.coerceIn(20f, 20000f) }.sorted()
        val minLog = ln(30.0)
        val maxLog = ln(20000.0)
        var prev = 0f
        for (i in 0 until count) {
            val candidate = sortedFreqs.getOrNull(i)
                ?: exp(minLog + (maxLog - minLog) * i / max(1, count - 1)).toFloat()
            val safe = max(candidate, prev + 1f).coerceAtMost(22000f)
            out[i] = safe
            prev = safe
        }
        return out
    }

    @Synchronized
    private fun applyToSystemAudio() {
        val cfg = _config.value
        sessionEffects.values.forEach { holder -> applyHolderConfig(holder, cfg) }
        appContext?.let { ctx ->
            if (sessionEffects.isNotEmpty()) {
                val appCount = (sessionEffects.keys - 0).size
                val sessionLabel = if (appCount > 0) "session 0 + $appCount app session(s)" else "global session 0"
                AudioDspForegroundService.sync(ctx, cfg.masterEnabled, "SoundMaster DSP active ($sessionLabel)")
            }
        }
    }

    private fun applyHolderConfig(holder: SystemSessionHolder, cfg: DspConfig) {
        val dp = holder.dynamicsProcessing
        if (dp != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                dp.enabled = cfg.masterEnabled
                dp.setInputGainAllChannelsTo(cfg.preampDb.coerceIn(-15f, 15f))
            }.onFailure { err ->
                appendLog("DP master/preamp update failed: ${err.message}")
            }

            // Wire Dynamic Bass Boost into DynamicsProcessing Pre-EQ with strictly ascending cutoffs
            runCatching {
                val preEqCount = dp.getConfig().preEqBandCount
                val preCutoffs = monotonicCutoffs(cfg.bands, preEqCount)
                val bassGainMax = if (cfg.bassBoost.enabled) {
                    (cfg.bassBoost.strengthPercent / 100f) * cfg.bassBoost.driveDb
                } else 0f
                val cornerHz = cfg.bassBoost.frequencyHz.coerceIn(40f, 160f)
                for (idx in 0 until preEqCount) {
                    val freq = preCutoffs[idx]
                    val bassGain = if (cfg.bassBoost.enabled && freq <= cornerHz * 2.2f) {
                        val ratio = (freq / cornerHz).coerceAtLeast(0.25f)
                        val shelfWeight = if (ratio <= 1f) 1f else (1f / (ratio * ratio)).coerceIn(0f, 1f)
                        (bassGainMax * shelfWeight).coerceIn(0f, 15f)
                    } else 0f
                    dp.setPreEqBandAllChannelsTo(
                        idx,
                        DynamicsProcessing.EqBand(cfg.bassBoost.enabled && bassGain > 0.05f, freq, bassGain)
                    )
                }
            }.onFailure { err ->
                appendLog("DP Pre-EQ (Bass) update failed: ${err.message}")
            }

            // Wire Post-EQ (Graphic / Parametric / AutoEQ bands) with reset for leftover bands
            runCatching {
                val postEqCount = dp.getConfig().postEqBandCount
                val sortedBands = cfg.bands.sortedBy { it.frequencyHz }
                val postCutoffs = monotonicCutoffs(sortedBands, postEqCount)
                for (idx in 0 until postEqCount) {
                    val band = sortedBands.getOrNull(idx)
                    val dpBand = if (band != null) {
                        DynamicsProcessing.EqBand(band.enabled, postCutoffs[idx], band.gainDb.coerceIn(-15f, 15f))
                    } else {
                        DynamicsProcessing.EqBand(false, postCutoffs[idx], 0f)
                    }
                    dp.setPostEqBandAllChannelsTo(idx, dpBand)
                }
            }.onFailure { err ->
                appendLog("DP Post-EQ update failed: ${err.message}")
            }

            // Wire Multi-Band Compressor (Dynamics) independently so OEM HAL quirks never block EQ/Limiter
            runCatching {
                val mbcCount = dp.getConfig().mbcBandCount
                val mbcCutoffs = monotonicCutoffs(cfg.bands, mbcCount)
                for (idx in 0 until mbcCount) {
                    val mbcBand = DynamicsProcessing.MbcBand(
                        cfg.compressor.enabled,
                        mbcCutoffs[idx],
                        cfg.compressor.attackMs.coerceIn(1f, 200f),
                        cfg.compressor.releaseMs.coerceIn(10f, 1000f),
                        cfg.compressor.ratio.coerceIn(1f, 20f),
                        cfg.compressor.thresholdDb.coerceIn(-60f, 0f),
                        cfg.compressor.kneeDb.coerceIn(0f, 24f),
                        0f,
                        -90f,
                        1f,
                        cfg.compressor.makeupGainDb.coerceIn(0f, 18f)
                    )
                    dp.setMbcBandAllChannelsTo(idx, mbcBand)
                }
            }.onFailure { err ->
                appendLog("DP MBC (Dynamics) update failed: ${err.message}")
            }

            runCatching {
                val limiter = DynamicsProcessing.Limiter(
                    true,
                    cfg.limiter.enabled,
                    0,
                    2f,
                    cfg.limiter.releaseMs.coerceIn(10f, 250f),
                    10f,
                    cfg.limiter.ceilingDb.coerceIn(-12f, 0f),
                    0f
                )
                dp.setLimiterAllChannelsTo(limiter)
            }.onFailure { err ->
                appendLog("DP Limiter update failed: ${err.message}")
            }
            return
        }
        val eq = holder.fallbackEqualizer ?: return
        val useHardwareBassBoost = holder.bassBoost?.strengthSupported == true
        runCatching {
            eq.enabled = cfg.masterEnabled
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            val bassMax = if (cfg.bassBoost.enabled && !useHardwareBassBoost) {
                (cfg.bassBoost.strengthPercent / 100f) * cfg.bassBoost.driveDb
            } else 0f
            for (i in 0 until eq.numberOfBands) {
                val centerHz = eq.getCenterFreq(i.toShort()) / 1000f
                val nearest = cfg.bands.filter { it.enabled }.minByOrNull { abs(it.frequencyHz - centerHz) }
                val bassExtra = if (cfg.bassBoost.enabled && !useHardwareBassBoost && centerHz <= cfg.bassBoost.frequencyHz * 2f) bassMax else 0f
                val totalDb = cfg.preampDb + (nearest?.gainDb ?: 0f) + bassExtra
                val mb = (totalDb * 100f).toInt().coerceIn(minMb, maxMb)
                eq.setBandLevel(i.toShort(), mb.toShort())
            }
        }.onFailure { err ->
            appendLog("Fallback Equalizer update failed: ${err.message}")
        }
        runCatching {
            holder.bassBoost?.let { bb ->
                bb.enabled = cfg.masterEnabled && cfg.bassBoost.enabled
                if (bb.strengthSupported) {
                    val strength = (cfg.bassBoost.strengthPercent * 10).coerceIn(0, 1000).toShort()
                    bb.setStrength(strength)
                }
            }
        }.onFailure { err ->
            appendLog("Fallback BassBoost update failed: ${err.message}")
        }
    }

    private fun releaseSessionHolder(holder: SystemSessionHolder) {
        runCatching { holder.dynamicsProcessing?.release() }
        holder.dynamicsProcessing = null
        runCatching { holder.fallbackEqualizer?.release() }
        holder.fallbackEqualizer = null
        runCatching { holder.bassBoost?.release() }
        holder.bassBoost = null
    }

    private fun releaseAllSessionEffects() {
        sessionEffects.values.forEach { releaseSessionHolder(it) }
        sessionEffects.clear()
    }

    @Synchronized
    fun detachSystemAudio() {
        releaseAllSessionEffects()
        attachedBandCount = 0
        AudioEffectOwnershipCoordinator.release(AudioEffectOwnershipCoordinator.Owner.SOUND_MASTER)
        appContext?.let { AudioDspForegroundService.sync(it, false) }
        _systemStatus.value = SystemAudioAttachmentStatus(
            supported = _systemStatus.value.supported,
            attached = false,
            driverName = "App Audio Mode active",
            detail = "System session 0 detached"
        )
    }

    fun toggleAuditionPlayer() {
        if (auditionRunning) {
            stopAuditionPlayer()
        } else {
            startAuditionPlayer()
        }
    }

    private fun startAuditionPlayer() {
        if (auditionRunning) return
        auditionRunning = true
        _isAuditionPlaying.value = true
        appendLog("Started App Audio DSP audition thread (PRIORITY_AUDIO)")

        auditionThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val sampleRate = 48000
            val bufferFrames = 1024
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(bufferFrames * 2)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(minBuf)
                    .build()
            }.getOrNull()

            if (track == null) {
                auditionRunning = false
                _isAuditionPlaying.value = false
                appendLog("Failed to open AudioTrack for App Audio audition")
                return@Thread
            }

            val compressor = DynamicRangeCompressor(sampleRate)
            val limiter = BrickwallLimiter(sampleRate)
            val floatBuf = FloatArray(bufferFrames)
            val pcmBuf = ShortArray(bufferFrames)
            var phase1 = 0.0
            var phase2 = 0.0
            var phase3 = 0.0
            var lastConfigHash = 0
            var filters = emptyList<BiquadFilter>()

            runCatching {
                track.play()
                while (auditionRunning) {
                    val cfg = _config.value
                    val configHash = java.util.Objects.hash(cfg.eqBandMode, cfg.bands, cfg.bassBoost)
                    if (configHash != lastConfigHash) {
                        lastConfigHash = configHash
                        val eqFilters = cfg.bands.filter { it.enabled && abs(it.gainDb) > 0.05f }.map {
                            BiquadFilter(it.filterType, it.frequencyHz, it.gainDb, it.q, sampleRate)
                        }
                        val bassFilter = if (cfg.bassBoost.enabled) {
                            listOf(
                                BiquadFilter(
                                    BiquadFilterType.LOW_SHELF,
                                    cfg.bassBoost.frequencyHz,
                                    (cfg.bassBoost.strengthPercent / 100f) * cfg.bassBoost.driveDb,
                                    0.75f,
                                    sampleRate
                                )
                            )
                        } else emptyList()
                        filters = bassFilter + eqFilters
                    }

                    val preampLinear = 10.0.pow(cfg.preampDb / 20.0).toFloat()
                    var peak = 0f
                    var sumSq = 0.0
                    val reverbDelaySamples = (sampleRate * 0.029f).toInt().coerceAtLeast(1)
                    val reverbWet = if (cfg.spatial.enabled) (cfg.spatial.reverbWetPercent / 100f).coerceIn(0f, 0.6f) else 0f

                    for (i in 0 until bufferFrames) {
                        // Harmonic chord + sub-bass test signal for real-time EQ/Bass auditioning
                        val raw = (0.16 * sin(phase1) + 0.11 * sin(phase2) + 0.07 * sin(phase3)).toFloat()
                        phase1 += 2.0 * PI * 110.0 / sampleRate
                        phase2 += 2.0 * PI * 330.0 / sampleRate
                        phase3 += 2.0 * PI * 1320.0 / sampleRate
                        if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                        if (phase2 > 2.0 * PI) phase2 -= 2.0 * PI
                        if (phase3 > 2.0 * PI) phase3 -= 2.0 * PI

                        var s = raw
                        val skipSoftwareDsp =
                            cfg.mode == SoundMasterMode.SYSTEM_AUDIO && sessionEffects.isNotEmpty()
                        if (cfg.masterEnabled && !skipSoftwareDsp) {
                            s *= preampLinear
                            for (f in filters) {
                                s = f.process(s)
                            }
                            if (cfg.spatial.enabled) {
                                if (cfg.spatial.analogWarmthPercent > 0) {
                                    val drive = 1f + (cfg.spatial.analogWarmthPercent / 50f)
                                    s = tanh((s * drive).toDouble()).toFloat() / drive
                                }
                                if (reverbWet > 0.01f && i >= reverbDelaySamples / 8) {
                                    val delayed = floatBuf[(i - (reverbDelaySamples / 8)).coerceAtLeast(0)]
                                    s = s * (1f - reverbWet * 0.5f) + delayed * reverbWet
                                }
                            }
                            s = compressor.process(s, cfg.compressor)
                            s = limiter.process(s, cfg.limiter)
                        }
                        floatBuf[i] = s
                    }

                    val ir = activeConvolverIr
                    val processedBuf = if (cfg.masterEnabled && cfg.convolver.enabled && ir != null && ir.taps.isNotEmpty()) {
                        WavConvolver.convolveDirect(floatBuf, ir.taps, cfg.convolver.wetMixPercent / 100f)
                    } else {
                        floatBuf
                    }

                    for (i in 0 until bufferFrames) {
                        val s = processedBuf[i]
                        val a = abs(s)
                        if (a > peak) peak = a
                        sumSq += s * s
                        pcmBuf[i] = (s.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    }

                    val rms = sqrt(sumSq / bufferFrames).toFloat()
                    val peakDb = (20.0 * log10(max(1e-5f, peak).toDouble())).toFloat()
                    val rmsDb = (20.0 * log10(max(1e-5f, rms).toDouble())).toFloat()
                    _spectrum.value = SpectrumFrame(
                        magnitudes = FftAnalyzer.computeSpectrum32(processedBuf),
                        peakDb = peakDb,
                        rmsDb = rmsDb,
                        sampleRateHz = sampleRate,
                        isActive = true
                    )
                    track.write(pcmBuf, 0, bufferFrames)
                }
                track.stop()
            }.onFailure { err ->
                appendLog("Audition DSP error: ${err.message}")
            }
            runCatching { track.release() }
            _spectrum.value = SpectrumFrame(isActive = false)
            auditionRunning = false
            _isAuditionPlaying.value = false
        }, "SoundMaster-DSP-Audio").apply { start() }
    }

    fun stopAuditionPlayer() {
        auditionRunning = false
        _isAuditionPlaying.value = false
        auditionThread = null
        _spectrum.value = SpectrumFrame(isActive = false)
        appendLog("Stopped App Audio DSP audition thread")
    }

    fun computeCombinedCurve(bands: List<EqBand>, bassBoost: BassBoostConfig, preampDb: Float, sampleRateHz: Int = 48000): List<Pair<Float, Float>> {
        val activeFilters = buildList {
            if (bassBoost.enabled) {
                add(
                    BiquadFilter(
                        BiquadFilterType.LOW_SHELF,
                        bassBoost.frequencyHz,
                        (bassBoost.strengthPercent / 100f) * bassBoost.driveDb,
                        0.75f,
                        sampleRateHz
                    )
                )
            }
            bands.filter { it.enabled }.forEach { band ->
                add(BiquadFilter(band.filterType, band.frequencyHz, band.gainDb, band.q, sampleRateHz))
            }
        }
        val points = 64
        val minLog = ln(20.0)
        val maxLog = ln(20000.0)
        return List(points) { i ->
            val freq = exp(minLog + (maxLog - minLog) * i / (points - 1)).toFloat()
            var totalDb = preampDb
            for (f in activeFilters) {
                totalDb += f.frequencyResponseDb(freq)
            }
            freq to totalDb.coerceIn(-24f, 24f)
        }
    }

    private fun cfgModeLabel(): String = _config.value.eqBandMode.label

    private val logTimeFormat = ThreadLocal.withInitial {
        java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
    }

    private fun appendLog(msg: String) {
        val redacted = LogRedactor.redact(msg)
        val ts = logTimeFormat.get()?.format(java.util.Date()).orEmpty()
        val entry = "[$ts] $redacted"
        _engineLogs.value = (listOf(entry) + _engineLogs.value).take(50)
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
