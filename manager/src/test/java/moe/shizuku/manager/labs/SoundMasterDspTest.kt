package moe.shizuku.manager.labs

import moe.shizuku.manager.labs.soundmaster.AutoEqRepository
import moe.shizuku.manager.labs.soundmaster.BassBoostConfig
import moe.shizuku.manager.labs.soundmaster.BiquadFilter
import moe.shizuku.manager.labs.soundmaster.BiquadFilterType
import moe.shizuku.manager.labs.soundmaster.BrickwallLimiter
import moe.shizuku.manager.labs.soundmaster.CompressorConfig
import moe.shizuku.manager.labs.soundmaster.DspConfig
import moe.shizuku.manager.labs.soundmaster.DynamicRangeCompressor
import moe.shizuku.manager.labs.soundmaster.EqBandMode
import moe.shizuku.manager.labs.soundmaster.FftAnalyzer
import moe.shizuku.manager.labs.soundmaster.LimiterConfig
import moe.shizuku.manager.labs.soundmaster.OutputProfileType
import moe.shizuku.manager.labs.soundmaster.SoundMasterEngine
import moe.shizuku.manager.labs.soundmaster.SoundMasterPresets
import moe.shizuku.manager.labs.soundmaster.WavConvolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

class SoundMasterDspTest {

    @Test
    fun presets_hasTwentyUniquePresets_andResamplesAllTopologies() {
        assertEquals(20, SoundMasterPresets.ALL_PRESETS.size)
        assertEquals(20, SoundMasterPresets.ALL_PRESETS.map { it.id }.toSet().size)

        val bassBoost = SoundMasterPresets.ALL_PRESETS.first { it.id == "bass_boost" }
        EqBandMode.entries.forEach { mode ->
            val bands = SoundMasterPresets.createBands(mode, bassBoost.gains10BandDb)
            assertEquals(mode.bandCount, bands.size)
            assertTrue(bands.all { it.gainDb in -15f..15f })
        }
    }

    @Test
    fun biquadFilter_peakGainMatchesTargetAtCenterFrequency() {
        val filter = BiquadFilter(
            type = BiquadFilterType.PEAK,
            frequencyHz = 1000f,
            gainDb = 6.0f,
            q = 1.41f,
            sampleRateHz = 48000
        )
        val respAtCenter = filter.frequencyResponseDb(1000f)
        assertEquals(6.0f, respAtCenter, 0.2f)
    }

    @Test
    fun compressorAndLimiter_clampOutputSafely() {
        val compressor = DynamicRangeCompressor(48000)
        val compCfg = CompressorConfig(enabled = true, thresholdDb = -12f, ratio = 4f, makeupGainDb = 0f)
        var out = 0f
        repeat(200) {
            out = compressor.process(0.8f, compCfg)
        }
        assertTrue(out < 0.8f)

        val limiter = BrickwallLimiter(48000)
        val limCfg = LimiterConfig(enabled = true, ceilingDb = -1.0f, releaseMs = 40f)
        val ceilingLinear = 10.0.pow(-1.0 / 20.0).toFloat()
        val limited = limiter.process(1.5f, limCfg)
        assertTrue(abs(limited) <= ceilingLinear + 1e-4f)
    }

    @Test
    fun fftAnalyzer_produces32NormalizedBins() {
        val samples = FloatArray(256) { i -> sin(2.0 * PI * 1000.0 * i / 48000.0).toFloat() }
        val bins = FftAnalyzer.computeSpectrum32(samples)
        assertEquals(32, bins.size)
        assertTrue(bins.all { it in 0f..1f })
        assertTrue(bins.maxOrNull()!! > 0.3f)
    }

    @Test
    fun wavConvolver_parsesValidPcm16AndRejectsCorrupt() {
        assertTrue(WavConvolver.parseWav(byteArrayOf(1, 2, 3), "bad.wav").isFailure)

        val bb = ByteBuffer.allocate(44 + 8).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray())
        bb.putInt(44)
        bb.put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray())
        bb.putInt(16)
        bb.putShort(1) // PCM
        bb.putShort(1) // mono
        bb.putInt(48000)
        bb.putInt(96000)
        bb.putShort(2)
        bb.putShort(16)
        bb.put("data".toByteArray())
        bb.putInt(8)
        bb.putShort(16384)
        bb.putShort(-8192)
        bb.putShort(0)
        bb.putShort(4096)

        val parsed = WavConvolver.parseWav(bb.array(), "test_ir.wav")
        assertTrue(parsed.isSuccess)
        val ir = parsed.getOrThrow()
        assertEquals(48000, ir.sampleRateHz)
        assertEquals(4, ir.taps.size)
    }

    @Test
    fun autoEqRepository_parsesParametricEqAndContains20OfflineProfiles() {
        assertEquals(20, AutoEqRepository.OFFLINE_PROFILES.size)
        val sample = """
            Preamp: -5.2 dB
            Filter 1: ON LSC Fc 105 Hz Gain 4.5 dB Q 0.71
            Filter 2: ON PK Fc 3200 Hz Gain -2.3 dB Q 2.10
        """.trimIndent()
        val res = AutoEqRepository.parseParametricEqText(sample, "Test IEM")
        assertTrue(res.isSuccess)
        val target = res.getOrThrow()
        assertEquals(-5.2f, target.preampDb, 0.01f)
        assertEquals(2, target.filters.size)
        assertEquals(BiquadFilterType.LOW_SHELF, target.filters[0].filterType)
        assertEquals(3200f, target.filters[1].frequencyHz, 0.01f)
    }

    @Test
    fun dynamicBassBoost_boostsSubBassAndCurveReflectsGain() {
        val flatBands = SoundMasterPresets.createBands(EqBandMode.BANDS_10, SoundMasterPresets.FLAT.gains10BandDb)
        val bassCfg = BassBoostConfig(enabled = true, strengthPercent = 100, frequencyHz = 90f, driveDb = 8.0f)
        val curve = SoundMasterEngine.computeCombinedCurve(flatBands, bassCfg, preampDb = 0f)
        val subBassDb = curve.first { it.first >= 40f }.second
        val trebleDb = curve.last { it.first <= 10000f }.second
        assertTrue("Expected sub-bass boost > 4 dB, got $subBassDb", subBassDb > 4.0f)
        assertTrue("Expected sub-bass > treble, got sub=$subBassDb treble=$trebleDb", subBassDb > trebleDb + 3.0f)
    }

    @Test
    fun wavConvolver_convolveDirectAppliesImpulseWetMix() {
        val input = floatArrayOf(1f, 0f, 0f, 0f)
        val ir = floatArrayOf(0.5f, 0.25f)
        val out = WavConvolver.convolveDirect(input, ir, wetMix = 1.0f)
        assertEquals(0.5f, out[0], 1e-4f)
        assertEquals(0.25f, out[1], 1e-4f)
    }

    @Test
    fun autoEqRepository_usesKrishnaRepoAndParsesIndexMarkdown() {
        assertTrue(AutoEqRepository.REPO_RAW_BASE.contains("krishna3163/AutoEq"))
        val md = """
            # Index
            - [1MORE Quad Driver](./oratory1990/in-ear/1MORE%20Quad%20Driver) by oratory1990
            - [Sony WH-1000XM5](./oratory1990/over-ear/Sony%20WH-1000XM5) by oratory1990
        """.trimIndent()
        val entries = AutoEqRepository.parseIndexMarkdown(md)
        assertEquals(2, entries.size)
        assertEquals("oratory1990/in-ear/1MORE Quad Driver", entries[0].relativeDir)
        assertEquals(4, OutputProfileType.entries.size)
    }

    @Test
    fun dspConfig_defaultsToMasterDisabled() {
        val defaultConfig = DspConfig()
        assertEquals(false, defaultConfig.masterEnabled)
    }
}
