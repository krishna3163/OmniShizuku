package moe.shizuku.manager.labs.soundmaster

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

@Serializable
enum class SoundMasterMode(val label: String, val subtitle: String) {
    APP_AUDIO(
        "App Audio Mode",
        "Processes OmniShizuku's internal DSP audio engine & audition player"
    ),
    SYSTEM_AUDIO(
        "System Audio Mode",
        "Attaches DynamicsProcessing / AudioEffect to global output (session 0)"
    )
}

@Serializable
enum class EqBandMode(val label: String, val bandCount: Int) {
    BANDS_5("5-Band", 5),
    BANDS_10("10-Band", 10),
    BANDS_15("15-Band", 15),
    BANDS_31("31-Band", 31),
    PARAMETRIC("Parametric", 10)
}

@Serializable
enum class BiquadFilterType(val label: String) {
    PEAK("Peak"),
    LOW_SHELF("Low Shelf"),
    HIGH_SHELF("High Shelf"),
    LOW_PASS("Low Pass"),
    HIGH_PASS("High Pass"),
    BAND_PASS("Band Pass"),
    NOTCH("Notch")
}

@Serializable
data class EqBand(
    val index: Int,
    val frequencyHz: Float,
    val gainDb: Float = 0f,
    val q: Float = 1.41f,
    val filterType: BiquadFilterType = BiquadFilterType.PEAK,
    val enabled: Boolean = true
)

@Serializable
data class EqPreset(
    val id: String,
    val name: String,
    val category: String,
    val preampDb: Float,
    val gains10BandDb: List<Float>
)

@Serializable
enum class BassProfile(
    val label: String,
    val subBassDb: Float,
    val punchDb: Float,
    val cornerHz: Float,
    val driveDb: Float
) {
    NATURAL("Natural", 1.5f, 1.0f, 80f, 4.0f),
    BALANCED("Balanced", 3.0f, 2.5f, 85f, 7.0f),
    PUNCHY("Punchy", 2.5f, 5.5f, 95f, 9.0f),
    SUB_RUMBLE("Sub Rumble", 7.0f, 2.0f, 65f, 10.0f),
    HEADPHONE_MAX("Headphone Max", 8.5f, 6.5f, 90f, 12.0f)
}

@Serializable
data class BassBoostConfig(
    val enabled: Boolean = false,
    val strengthPercent: Int = 55,
    val frequencyHz: Float = 85f,
    val driveDb: Float = 8.0f,
    val subBassBoostDb: Float = 0f,
    val punchDb: Float = 0f,
    val subCutHz: Float = 20f,
    val bassProfile: BassProfile = BassProfile.BALANCED,
    val autoHeadroom: Boolean = true,
    val dualStageHardwareBoost: Boolean = true
) {
    val effectiveShelfDb: Float
        get() = ((strengthPercent.coerceIn(0, 100) / 100f) * driveDb.coerceIn(0f, 15f)).coerceIn(0f, 15f)

    val recommendedHeadroomDb: Float
        get() {
            if (!enabled || !autoHeadroom) return 0f
            val peakAdd = (effectiveShelfDb + maxOf(subBassBoostDb, punchDb) * 0.6f).coerceIn(0f, 18f)
            return -(peakAdd * 0.5f).coerceIn(0f, 9f)
        }
}

@Serializable
data class VolumeBoosterConfig(
    val enabled: Boolean = false,
    val boostPercent: Int = 0,
    val maxGainDb: Float = 12f,
    val safeLimiterGuard: Boolean = true,
    val speakerProtectionCapPercent: Int = 60
) {
    fun effectiveGainDb(profile: OutputProfileType = OutputProfileType.WIRED_HEADPHONES): Float {
        if (!enabled) return 0f
        val rawPercent = boostPercent.coerceIn(0, 100)
        val cappedPercent = if (safeLimiterGuard && profile == OutputProfileType.SPEAKER) {
            rawPercent.coerceAtMost(speakerProtectionCapPercent.coerceIn(10, 100))
        } else {
            rawPercent
        }
        return ((cappedPercent / 100f) * maxGainDb.coerceIn(0f, 15f)).coerceIn(0f, 15f)
    }

    fun effectiveGainMillibels(profile: OutputProfileType = OutputProfileType.WIRED_HEADPHONES): Int =
        (effectiveGainDb(profile) * 100f).toInt().coerceIn(0, 1500)
}

@Serializable
data class CompressorConfig(
    val enabled: Boolean = false,
    val thresholdDb: Float = -18f,
    val ratio: Float = 3.0f,
    val attackMs: Float = 12f,
    val releaseMs: Float = 120f,
    val kneeDb: Float = 6f,
    val makeupGainDb: Float = 2f
)

@Serializable
data class LimiterConfig(
    val enabled: Boolean = true,
    val ceilingDb: Float = -0.3f,
    val releaseMs: Float = 40f
)

@Serializable
data class ConvolverConfig(
    val enabled: Boolean = false,
    val irName: String = "None selected",
    val irPath: String? = null,
    val wetMixPercent: Int = 35,
    val sampleRateHz: Int = 48000,
    val tapCount: Int = 0
)

@Serializable
data class SpatialConfig(
    val enabled: Boolean = false,
    val stereoWidthPercent: Int = 100,
    val crossfeedEnabled: Boolean = false,
    val crossfeedStrength: Float = 0.35f,
    val reverbRoomSize: Float = 0.25f,
    val reverbDamping: Float = 0.5f,
    val reverbWetPercent: Int = 12,
    val analogWarmthPercent: Int = 0
)

@Serializable
enum class OutputProfileType(val label: String) {
    SPEAKER("Phone Speaker"),
    WIRED_HEADPHONES("Wired Headphones"),
    BLUETOOTH("Bluetooth Audio"),
    USB_DAC("USB DAC")
}

@Serializable
data class AutoEqTarget(
    val id: String,
    val model: String,
    val brand: String,
    val source: String,
    val preampDb: Float,
    val filters: List<EqBand>,
    val isOfflineBuiltIn: Boolean = true
)

data class SpectrumFrame(
    val magnitudes: FloatArray = FloatArray(32),
    val peakDb: Float = -96f,
    val rmsDb: Float = -96f,
    val sampleRateHz: Int = 48000,
    val isActive: Boolean = false
)

data class SystemAudioAttachmentStatus(
    val supported: Boolean = false,
    val attached: Boolean = false,
    val driverName: String = "Not initialized",
    val detail: String = "System audio session 0 not attached"
)

@Serializable
data class DspConfig(
    val masterEnabled: Boolean = true,
    val mode: SoundMasterMode = SoundMasterMode.APP_AUDIO,
    val eqBandMode: EqBandMode = EqBandMode.BANDS_10,
    val activePresetId: String = "flat",
    val preampDb: Float = 0f,
    val channelBalance: Float = 0f,
    val bands: List<EqBand> = SoundMasterPresets.createBands(EqBandMode.BANDS_10, SoundMasterPresets.FLAT.gains10BandDb),
    val bassBoost: BassBoostConfig = BassBoostConfig(),
    val volumeBooster: VolumeBoosterConfig = VolumeBoosterConfig(),
    val compressor: CompressorConfig = CompressorConfig(),
    val limiter: LimiterConfig = LimiterConfig(),
    val convolver: ConvolverConfig = ConvolverConfig(),
    val spatial: SpatialConfig = SpatialConfig(),
    val activeOutputProfile: OutputProfileType = OutputProfileType.SPEAKER,
    val autoSwitchByOutput: Boolean = false,
    val activeAutoEqName: String? = null
)

object SoundMasterPresets {
    val FREQUENCIES_5 = listOf(60f, 230f, 910f, 3600f, 14000f)
    val FREQUENCIES_10 = listOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    val FREQUENCIES_15 = listOf(
        25f, 40f, 63f, 100f, 160f, 250f, 400f, 630f,
        1000f, 1600f, 2500f, 4000f, 6300f, 10000f, 16000f
    )
    val FREQUENCIES_31 = listOf(
        20f, 25f, 31.5f, 40f, 50f, 63f, 80f, 100f, 125f, 160f,
        200f, 250f, 315f, 400f, 500f, 630f, 800f, 1000f, 1250f, 1600f,
        2000f, 2500f, 3150f, 4000f, 5000f, 6300f, 8000f, 10000f, 12500f, 16000f, 20000f
    )

    val FLAT = EqPreset("flat", "Flat", "Reference", 0f, List(10) { 0f })

    val ALL_PRESETS: List<EqPreset> = listOf(
        FLAT,
        EqPreset("bass_boost", "Bass Boost", "Bass", -2.0f, listOf(5.5f, 4.8f, 3.5f, 1.5f, 0.0f, 0.0f, 0.0f, 0.5f, 1.0f, 1.0f)),
        EqPreset("deep_bass", "Deep Bass", "Bass", -3.0f, listOf(7.0f, 6.0f, 4.0f, 1.0f, -0.5f, -0.5f, 0.0f, 0.5f, 1.0f, 1.5f)),
        EqPreset("extra_bass", "Extra Bass", "Bass", -4.0f, listOf(8.5f, 7.5f, 5.5f, 2.5f, 0.0f, -1.0f, 0.0f, 1.0f, 1.5f, 2.0f)),
        EqPreset("vocal", "Vocal", "Voice", -1.5f, listOf(-2.0f, -1.5f, -0.5f, 1.0f, 3.0f, 4.5f, 4.0f, 2.5f, 1.0f, 0.0f)),
        EqPreset("clear_voice", "Clear Voice", "Voice", -1.5f, listOf(-3.5f, -2.5f, -1.0f, 0.5f, 2.5f, 4.0f, 5.0f, 4.0f, 2.0f, 0.5f)),
        EqPreset("treble_boost", "Treble Boost", "Clarity", -2.0f, listOf(0.0f, 0.0f, 0.0f, 0.0f, 0.5f, 1.5f, 3.0f, 4.5f, 6.0f, 6.5f)),
        EqPreset("classical", "Classical", "Genre", -1.5f, listOf(3.0f, 2.5f, 1.5f, 0.5f, -0.5f, -0.5f, 0.5f, 2.0f, 3.0f, 3.5f)),
        EqPreset("acoustic", "Acoustic", "Genre", -1.5f, listOf(2.5f, 2.0f, 1.5f, 1.0f, 2.0f, 1.5f, 2.5f, 3.0f, 2.5f, 1.5f)),
        EqPreset("rock", "Rock", "Genre", -2.5f, listOf(4.5f, 3.5f, 2.0f, -0.5f, -1.5f, -0.5f, 2.0f, 3.5f, 4.5f, 4.0f)),
        EqPreset("pop", "Pop", "Genre", -2.0f, listOf(-1.0f, 1.5f, 3.5f, 4.0f, 2.0f, -0.5f, -1.0f, 1.5f, 2.5f, 2.5f)),
        EqPreset("jazz", "Jazz", "Genre", -1.5f, listOf(3.0f, 2.0f, 1.0f, 1.5f, -1.0f, -1.0f, 0.5f, 1.5f, 2.5f, 3.0f)),
        EqPreset("electronic", "Electronic", "Genre", -3.0f, listOf(5.5f, 4.5f, 2.0f, 0.0f, -1.5f, 1.0f, 1.5f, 3.0f, 4.5f, 5.0f)),
        EqPreset("hip_hop", "Hip-Hop", "Genre", -3.0f, listOf(6.0f, 5.0f, 2.5f, 1.5f, -1.0f, -0.5f, 1.0f, 2.0f, 3.0f, 2.5f)),
        EqPreset("bollywood", "Bollywood", "Regional", -2.5f, listOf(4.5f, 4.0f, 2.0f, 0.5f, 1.5f, 2.5f, 3.0f, 2.5f, 3.5f, 3.0f)),
        EqPreset("punjabi", "Punjabi", "Regional", -3.0f, listOf(6.5f, 5.5f, 3.5f, 1.0f, 0.5f, 1.5f, 2.5f, 3.0f, 4.0f, 3.5f)),
        EqPreset("gaming", "Gaming", "Media", -2.0f, listOf(3.5f, 2.5f, 0.5f, -1.0f, -1.0f, 1.0f, 3.5f, 5.0f, 4.5f, 3.0f)),
        EqPreset("movie", "Movie", "Media", -2.5f, listOf(5.0f, 4.0f, 2.0f, 0.5f, 1.5f, 2.5f, 2.0f, 2.5f, 3.5f, 3.0f)),
        EqPreset("podcast", "Podcast", "Voice", -1.5f, listOf(-4.5f, -3.5f, -1.5f, 0.5f, 2.5f, 4.0f, 4.0f, 2.5f, 0.5f, -1.0f)),
        EqPreset("custom", "Custom", "User", 0f, List(10) { 0f })
    )

    fun frequenciesFor(mode: EqBandMode): List<Float> = when (mode) {
        EqBandMode.BANDS_5 -> FREQUENCIES_5
        EqBandMode.BANDS_10, EqBandMode.PARAMETRIC -> FREQUENCIES_10
        EqBandMode.BANDS_15 -> FREQUENCIES_15
        EqBandMode.BANDS_31 -> FREQUENCIES_31
    }

    fun createBands(mode: EqBandMode, source10BandGains: List<Float>): List<EqBand> {
        val targetFreqs = frequenciesFor(mode)
        val normalized10 = if (source10BandGains.size == 10) source10BandGains else List(10) { 0f }
        return targetFreqs.mapIndexed { idx, freq ->
            val gain = interpolateLog(freq, FREQUENCIES_10, normalized10)
            val filterType = when {
                mode == EqBandMode.PARAMETRIC && idx == 0 -> BiquadFilterType.LOW_SHELF
                mode == EqBandMode.PARAMETRIC && idx == targetFreqs.lastIndex -> BiquadFilterType.HIGH_SHELF
                else -> BiquadFilterType.PEAK
            }
            val q = when (mode) {
                EqBandMode.BANDS_5 -> 0.9f
                EqBandMode.BANDS_10, EqBandMode.PARAMETRIC -> 1.41f
                EqBandMode.BANDS_15 -> 2.1f
                EqBandMode.BANDS_31 -> 4.3f
            }
            EqBand(
                index = idx,
                frequencyHz = freq,
                gainDb = (gain * 10f).toInt() / 10f,
                q = q,
                filterType = filterType
            )
        }
    }

    fun resampleBands(existing: List<EqBand>, newMode: EqBandMode): List<EqBand> {
        if (existing.isEmpty()) return createBands(newMode, FLAT.gains10BandDb)
        val sorted = existing.sortedBy { it.frequencyHz }
        val srcFreqs = sorted.map { it.frequencyHz }
        val srcGains = sorted.map { it.gainDb }
        val targetFreqs = frequenciesFor(newMode)
        return targetFreqs.mapIndexed { idx, freq ->
            val gain = interpolateLog(freq, srcFreqs, srcGains)
            EqBand(
                index = idx,
                frequencyHz = freq,
                gainDb = ((gain * 10f).toInt() / 10f).coerceIn(-15f, 15f),
                q = when (newMode) {
                    EqBandMode.BANDS_5 -> 0.9f
                    EqBandMode.BANDS_10, EqBandMode.PARAMETRIC -> 1.41f
                    EqBandMode.BANDS_15 -> 2.1f
                    EqBandMode.BANDS_31 -> 4.3f
                },
                filterType = if (newMode == EqBandMode.PARAMETRIC && idx == 0) BiquadFilterType.LOW_SHELF
                else if (newMode == EqBandMode.PARAMETRIC && idx == targetFreqs.lastIndex) BiquadFilterType.HIGH_SHELF
                else BiquadFilterType.PEAK
            )
        }
    }

    private fun interpolateLog(freq: Float, xs: List<Float>, ys: List<Float>): Float {
        if (xs.isEmpty() || ys.isEmpty()) return 0f
        if (freq <= xs.first()) return ys.first()
        if (freq >= xs.last()) return ys.last()
        val logF = ln(freq.toDouble())
        for (i in 0 until xs.size - 1) {
            val x0 = xs[i]
            val x1 = xs[i + 1]
            if (freq in x0..x1) {
                val l0 = ln(x0.toDouble())
                val l1 = ln(x1.toDouble())
                val t = if (abs(l1 - l0) < 1e-6) 0.0 else (logF - l0) / (l1 - l0)
                return (ys[i] + t * (ys[i + 1] - ys[i])).toFloat()
            }
        }
        return 0f
    }

    fun formatFreq(hz: Float): String {
        return if (hz >= 1000f) {
            val k = hz / 1000f
            if (k % 1f == 0f) "${k.toInt()}k" else "${"%.1f".format(k)}k"
        } else {
            hz.toInt().toString()
        }
    }
}
