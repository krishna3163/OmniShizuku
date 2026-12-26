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
}
