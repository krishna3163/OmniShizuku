package moe.shizuku.manager.labs.soundmaster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundMasterBassConfigTest {

    @Test
    fun effectiveShelfDbMatchesStrengthAndDrive() {
        val cfg = BassBoostConfig(enabled = true, strengthPercent = 50, driveDb = 10f)
        assertEquals(5.0f, cfg.effectiveShelfDb, 0.001f)
    }

    @Test
    fun recommendedHeadroomIsZeroWhenDisabled() {
        val cfg = BassBoostConfig(enabled = false, strengthPercent = 100, driveDb = 12f, subBassBoostDb = 8f)
        assertEquals(0f, cfg.recommendedHeadroomDb, 0.001f)
    }

    @Test
    fun recommendedHeadroomIsNegativeWhenEnabledWithAutoHeadroom() {
        val cfg = BassBoostConfig(
            enabled = true,
            strengthPercent = 80,
            driveDb = 10f,
            subBassBoostDb = 5f,
            autoHeadroom = true
        )
        assertTrue(cfg.recommendedHeadroomDb < 0f)
        assertTrue(cfg.recommendedHeadroomDb >= -9f)
    }

    @Test
    fun allBassProfilesHavePositiveBoostValues() {
        BassProfile.entries.forEach { profile ->
            assertTrue("${profile.name} subBassDb", profile.subBassDb > 0f)
            assertTrue("${profile.name} punchDb", profile.punchDb > 0f)
            assertTrue("${profile.name} driveDb", profile.driveDb > 0f)
        }
    }

    @Test
    fun volumeBoosterCapsOnSpeakerWhenSafeGuardEnabled() {
        val cfg = VolumeBoosterConfig(
            enabled = true,
            boostPercent = 100,
            maxGainDb = 12f,
            safeLimiterGuard = true,
            speakerProtectionCapPercent = 60
        )
        assertEquals(7.2f, cfg.effectiveGainDb(OutputProfileType.SPEAKER), 0.001f)
        assertEquals(12.0f, cfg.effectiveGainDb(OutputProfileType.WIRED_HEADPHONES), 0.001f)
        assertEquals(1200, cfg.effectiveGainMillibels(OutputProfileType.BLUETOOTH))
    }

    @Test
    fun volumeBoosterReturnsZeroWhenDisabled() {
        val cfg = VolumeBoosterConfig(enabled = false, boostPercent = 100, maxGainDb = 15f)
        assertEquals(0f, cfg.effectiveGainDb(OutputProfileType.WIRED_HEADPHONES), 0.001f)
        assertEquals(0, cfg.effectiveGainMillibels(OutputProfileType.SPEAKER))
    }
}
