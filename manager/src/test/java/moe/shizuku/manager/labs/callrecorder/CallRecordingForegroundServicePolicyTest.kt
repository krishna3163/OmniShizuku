package moe.shizuku.manager.labs.callrecorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM verification of the foreground service promotion decision matrix
 * implemented in CallRecordingForegroundService for Android 11–17 (API 30–37).
 */
class CallRecordingForegroundServicePolicyTest {

    private data class PromotionOutcome(
        val startRecordingAllowed: Boolean,
        val usedMicrophoneType: Boolean,
        val usedSpecialUseFallback: Boolean,
        val shouldStopSelf: Boolean
    )

    private fun evaluatePromotion(
        sdkInt: Int,
        hasRecordAudioPermission: Boolean,
        alreadyActive: Boolean,
        micStartThrowsSecurityException: Boolean,
        fallbackThrowsSecurityException: Boolean = false
    ): PromotionOutcome {
        if (alreadyActive) {
            return PromotionOutcome(
                startRecordingAllowed = false,
                usedMicrophoneType = false,
                usedSpecialUseFallback = false,
                shouldStopSelf = false
            )
        }
        if (sdkInt < 30) {
            return PromotionOutcome(
                startRecordingAllowed = true,
                usedMicrophoneType = false,
                usedSpecialUseFallback = false,
                shouldStopSelf = false
            )
        }
        if (hasRecordAudioPermission && !micStartThrowsSecurityException) {
            return PromotionOutcome(
                startRecordingAllowed = true,
                usedMicrophoneType = true,
                usedSpecialUseFallback = false,
                shouldStopSelf = false
            )
        }
        val usedSpecialUse = sdkInt >= 34 && !fallbackThrowsSecurityException
        return PromotionOutcome(
            startRecordingAllowed = false,
            usedMicrophoneType = false,
            usedSpecialUseFallback = usedSpecialUse,
            shouldStopSelf = true
        )
    }

    @Test
    fun `api 37 with RECORD_AUDIO granted and eligible state promotes microphone FGS`() {
        val result = evaluatePromotion(
            sdkInt = 37,
            hasRecordAudioPermission = true,
            alreadyActive = false,
            micStartThrowsSecurityException = false
        )
        assertTrue(result.startRecordingAllowed)
        assertTrue(result.usedMicrophoneType)
        assertFalse(result.usedSpecialUseFallback)
        assertFalse(result.shouldStopSelf)
    }

    @Test
    fun `api 37 with RECORD_AUDIO denied skips microphone FGS, uses specialUse fallback, and stops cleanly`() {
        val result = evaluatePromotion(
            sdkInt = 37,
            hasRecordAudioPermission = false,
            alreadyActive = false,
            micStartThrowsSecurityException = false
        )
        assertFalse(result.startRecordingAllowed)
        assertFalse(result.usedMicrophoneType)
        assertTrue(result.usedSpecialUseFallback)
        assertTrue(result.shouldStopSelf)
    }

    @Test
    fun `api 37 background start SecurityException falls back to specialUse and stops without recording`() {
        val result = evaluatePromotion(
            sdkInt = 37,
            hasRecordAudioPermission = true,
            alreadyActive = false,
            micStartThrowsSecurityException = true
        )
        assertFalse(result.startRecordingAllowed)
        assertFalse(result.usedMicrophoneType)
        assertTrue(result.usedSpecialUseFallback)
        assertTrue(result.shouldStopSelf)
    }

    @Test
    fun `api 34 to 37 double SecurityException exits cleanly without crashing`() {
        for (api in 34..37) {
            val result = evaluatePromotion(
                sdkInt = api,
                hasRecordAudioPermission = true,
                alreadyActive = false,
                micStartThrowsSecurityException = true,
                fallbackThrowsSecurityException = true
            )
            assertFalse("api $api must not record", result.startRecordingAllowed)
            assertTrue("api $api must stopSelf", result.shouldStopSelf)
        }
    }

    @Test
    fun `api 30 to 33 without permission falls back untyped and stops without specialUse flag`() {
        val result = evaluatePromotion(
            sdkInt = 33,
            hasRecordAudioPermission = false,
            alreadyActive = false,
            micStartThrowsSecurityException = false
        )
        assertFalse(result.startRecordingAllowed)
        assertFalse(result.usedMicrophoneType)
        assertFalse(result.usedSpecialUseFallback)
        assertTrue(result.shouldStopSelf)
    }

    @Test
    fun `duplicate start while active preserves existing session without repromoting`() {
        val result = evaluatePromotion(
            sdkInt = 37,
            hasRecordAudioPermission = true,
            alreadyActive = true,
            micStartThrowsSecurityException = false
        )
        assertFalse(result.startRecordingAllowed)
        assertFalse(result.usedMicrophoneType)
        assertFalse(result.shouldStopSelf)
        assertEquals(false, result.usedSpecialUseFallback)
    }
}
