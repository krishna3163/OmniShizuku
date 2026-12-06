package moe.shizuku.plugin.shizutools.audio

import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundProfileManagerTest {

    @Test
    fun profileKindsExposeExpectedRingerModes() {
        val profiles = SoundProfileKind.entries
        assertTrue(profiles.contains(SoundProfileKind.NORMAL))
        assertTrue(profiles.contains(SoundProfileKind.CUSTOM))
        assertTrue(profiles.contains(SoundProfileKind.SILENT))
        assertTrue(profiles.contains(SoundProfileKind.VIBRATE))
    }

    @Test
    fun volumeMapCanRepresentIndependentStreams() {
        val profile = SoundProfile(
            name = "Meeting",
            kind = SoundProfileKind.MEETING,
            volumes = mapOf(AudioManager.STREAM_MUSIC to 2, AudioManager.STREAM_RING to 0)
        )
        assertEquals(2, profile.volumes[AudioManager.STREAM_MUSIC])
        assertEquals(0, profile.volumes[AudioManager.STREAM_RING])
    }

    @Test
    fun customProfileReplacesMatchingNameWithoutChangingKind() {
        val original = SoundProfile(
            name = "Reading",
            kind = SoundProfileKind.CUSTOM,
            volumes = mapOf(AudioManager.STREAM_MUSIC to 3)
        )
        val replacement = original.copy(volumes = mapOf(AudioManager.STREAM_MUSIC to 1))

        assertEquals(original.name, replacement.name)
        assertEquals(SoundProfileKind.CUSTOM, replacement.kind)
        assertEquals(1, replacement.volumes[AudioManager.STREAM_MUSIC])
    }

    @Test
    fun restoreResultReportsPartialStreamApplication() {
        val result = SoundProfileResult(
            applied = false,
            ringerModeApplied = false,
            restoredStreams = 2
        )

        assertEquals(2, result.restoredStreams)
        assertTrue(!result.applied)
    }

    @Test
    fun smartPresetsKeepAlarmAudibleAndAdjustIndependentStreams() {
        val current = mapOf(
            AudioManager.STREAM_MUSIC to 4,
            AudioManager.STREAM_NOTIFICATION to 6,
            AudioManager.STREAM_RING to 5,
            AudioManager.STREAM_VOICE_CALL to 3,
            AudioManager.STREAM_ALARM to 7,
            AudioManager.STREAM_SYSTEM to 4
        )
        val maxima = current.keys.associateWith { 10 }
        val profiles = SoundProfileManager.builtInProfiles(current, maxima).associateBy { it.kind }

        assertEquals(10, profiles.getValue(SoundProfileKind.GAMING).volumes[AudioManager.STREAM_MUSIC])
        assertEquals(2, profiles.getValue(SoundProfileKind.GAMING).volumes[AudioManager.STREAM_NOTIFICATION])
        assertEquals(7, profiles.getValue(SoundProfileKind.SLEEP).volumes[AudioManager.STREAM_ALARM])
        assertEquals(1, profiles.getValue(SoundProfileKind.SLEEP).volumes[AudioManager.STREAM_RING])
    }
}
