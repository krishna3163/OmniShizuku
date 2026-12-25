package moe.shizuku.manager.labs.soundmaster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class SoundMasterDspTest {

    @Test
    fun dynamicBassBoost_increasesLowFrequencyGainInCurve() {
        val flatBands = SoundMasterPresets.createBands(EqBandMode.GRAPHIC_10)
        val noBass = SoundMasterEngine.computeCombinedCurve(
            bands = flatBands,
            bassBoost = BassBoostConfig(enabled = false),
            preampDb = 0f
        )
        val withBass = SoundMasterEngine.computeCombinedCurve(
            bands = flatBands,
            bassBoost = BassBoostConfig(enabled = true, strengthPercent = 80, frequencyHz = 90f, driveDb = 6.0f),
            preampDb = 0f
        )
        val subBassNoBoost = noBass.first { it.first >= 40f }.second
        val subBassBoosted = withBass.first { it.first >= 40f }.second
        assertTrue("Expected sub-bass boost > 2 dB, got $subBassBoosted", subBassBoosted - subBassNoBoost > 2.0f)
    }

    @Test
    fun dynamics_compressorAndLimiterBoundLoudSignals() {
        val compressor = DynamicRangeCompressor(sampleRate = 48000)
        val limiter = BrickwallLimiter(sampleRate = 48000)
        val cfg = CompressorConfig(enabled = true, thresholdDb = -18f, ratio = 4.0f, makeupGainDb = 6f)
        val limCfg = LimiterConfig(enabled = true, ceilingDb = -0.5f, releaseMs = 40f)

        var maxOut = 0f
        for (i in 0 until 2000) {
            val cOut = compressor.process(0.95f, cfg)
            val lOut = limiter.process(cOut, limCfg)
            maxOut = maxOf(maxOut, abs(lOut))
        }
        assertTrue("Limiter ceiling should keep peak <= 1.0, got $maxOut", maxOut <= 1.0f)
    }

    @Test
    fun equalizer_reflectsBandGainsAndPreamp() {
        val bands = SoundMasterPresets.createBands(EqBandMode.GRAPHIC_10).map {
            if (it.index == 4) it.copy(gainDb = 6.0f) else it
        }
        val curve = SoundMasterEngine.computeCombinedCurve(
            bands = bands,
            bassBoost = BassBoostConfig(enabled = false),
            preampDb = -2.0f
        )
        val midPoint = curve.minByOrNull { abs(it.first - 500f) }!!
        assertTrue("Expected positive gain near 500Hz after +6dB band & -2dB preamp, got ${midPoint.second}", midPoint.second > 2.0f)
    }

    @Test
    fun spatialAndIr_wavConvolverParsesPcm16MonoWav() {
        val sampleCount = 128
        val dataSize = sampleCount * 2
        val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataSize)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1) // PCM
        buf.putShort(1) // Mono
        buf.putInt(48000)
        buf.putInt(48000 * 2)
        buf.putShort(2)
        buf.putShort(16)
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataSize)
        buf.putShort(Short.MAX_VALUE)
        for (i in 1 until sampleCount) buf.putShort(0)

        val parsed = WavConvolver.parseWav(buf.array(), "test_ir.wav")
        assertTrue(parsed.isSuccess)
        val ir = parsed.getOrThrow()
        assertEquals(48000, ir.sampleRateHz)
        assertEquals(sampleCount, ir.taps.size)
        assertTrue(ir.taps[0] > 0.9f)
    }

    @Test
    fun autoEq_parsesIndexAndParametricEqText() {
        val md = """
            - [Sony WH-1000XM5](./oratory1990/harman_over-ear_2018/Sony%20WH-1000XM5) by oratory1990
            - [Moondrop Chu II](./crinacle/harman_in-ear_2019v2/Moondrop%20Chu%20II) by crinacle
        """.trimIndent()
        val index = AutoEqRepository.parseIndexMarkdown(md)
        assertEquals(2, index.size)
        assertEquals("Sony WH-1000XM5", index[0].name)
        assertEquals("oratory1990", index[0].source)

        val eqText = """
            Preamp: -6.1 dB
            Filter 1: ON LSC Fc 105 Hz Gain -5.2 dB Q 0.71
            Filter 2: ON PK Fc 1300 Hz Gain 2.8 dB Q 1.80
        """.trimIndent()
        val parsed = AutoEqRepository.parseParametricEqText(eqText, "WH-1000XM5", "Sony", "oratory1990")
        assertTrue(parsed.isSuccess)
        val target = parsed.getOrThrow()
        assertEquals(-6.1f, target.preampDb, 0.01f)
        assertEquals(2, target.filters.size)
        assertFalse(AutoEqRepository.OFFLINE_PROFILES.isEmpty())
    }

    @Test
    fun profiles_presetsAndOutputProfilesAreValid() {
        assertTrue(SoundMasterPresets.PRESETS.isNotEmpty())
        assertTrue(OutputProfileType.entries.size >= 3)
        SoundMasterPresets.PRESETS.forEach { preset ->
            assertEquals(10, preset.gains10BandDb.size)
        }
    }
}
