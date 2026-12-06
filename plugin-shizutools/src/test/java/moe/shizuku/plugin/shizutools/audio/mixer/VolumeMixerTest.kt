package moe.shizuku.plugin.shizutools.audio.mixer

import org.junit.Assert
import org.junit.Test

class VolumeMixerTest {

    @Test
    fun testMixVolumesSingle() {
        val result = VolumeMixer.mixVolumes(listOf(100f))
        Assert.assertEquals(100f, result, 0.1f)
    }

    @Test
    fun testMixVolumesEmpty() {
        val result = VolumeMixer.mixVolumes(emptyList())
        Assert.assertEquals(0f, result, 0.1f)
    }

    @Test
    fun testMixVolumesEqual() {
        val result = VolumeMixer.mixVolumes(listOf(100f, 100f))
        // Two equal signals should result in ~3dB increase = ~141%
        Assert.assertTrue(result > 100f && result < 150f)
    }

    @Test
    fun testMixVolumesWithWeights() {
        val result = VolumeMixer.mixVolumes(listOf(100f, 50f), listOf(0.8f, 0.2f))
        // Weighted mix: 80% of 100 + 20% of 50
        Assert.assertTrue(result > 80f && result < 100f)
    }

    @Test
    fun testVolumeToDb() {
        Assert.assertEquals(-60f, VolumeMixer.volumeToDb(0f), 1f)
        Assert.assertEquals(0f, VolumeMixer.volumeToDb(100f), 1f)
        Assert.assertEquals(6f, VolumeMixer.volumeToDb(200f), 1f)
    }

    @Test
    fun testDbToLinear() {
        Assert.assertEquals(1f, VolumeMixer.dbToLinear(0f), 0.01f)
        Assert.assertEquals(0.5f, VolumeMixer.dbToLinear(-6f), 0.01f)
        Assert.assertEquals(2f, VolumeMixer.dbToLinear(6f), 0.01f)
    }

    @Test
    fun testLinearToDb() {
        Assert.assertEquals(-60f, VolumeMixer.linearToDb(0f), 1f)
        Assert.assertEquals(0f, VolumeMixer.linearToDb(1f), 1f)
        Assert.assertEquals(6f, VolumeMixer.linearToDb(2f), 1f)
    }

    @Test
    fun testApplyGain() {
        val result = VolumeMixer.applyGain(100f, 6f)
        Assert.assertEquals(200f, result, 5f)
    }

    @Test
    fun testCalculateHeadroom() {
        val headroom = VolumeMixer.calculateHeadroom(listOf(100f, 100f))
        Assert.assertTrue(headroom >= 0f)
    }

    @Test
    fun testAutoGain() {
        val gain = VolumeMixer.autoGain(listOf(50f, 50f), -6f)
        Assert.assertTrue(gain > -60f && gain < 12f)
    }
}