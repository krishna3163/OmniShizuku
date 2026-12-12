package moe.shizuku.manager.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CrashAndLogReportingTest {

    @Before
    fun setUp() {
        FirebaseTelemetry.resetRateLimiterForTests()
    }

    @Test
    fun diagnosticSummaryIncludesAppDeviceAndPendingCrash() {
        val summary = buildDiagnosticSummary(
            appName = "OmniShizuku",
            packageName = "com.krishna.omnishizuku",
            versionName = "v2.0.0",
            versionCode = 2000,
            manufacturer = "Google",
            model = "Pixel 9",
            androidRelease = "16",
            sdkInt = 36,
            shizukuRunning = true,
            localCrashCaptureEnabled = true,
            extraDetails = "Bug report from Labs",
            pendingCrash = "NullPointerException: sample stack",
        )

        assertTrue(summary.contains("com.krishna.omnishizuku (v2.0.0 / 2000)"))
        assertTrue(summary.contains("Google Pixel 9"))
        assertTrue(summary.contains("SDK 36"))
        assertTrue(summary.contains("Shizuku running: true"))
        assertTrue(summary.contains("Local crash capture enabled: true"))
        assertTrue(summary.contains("Bug report from Labs"))
        assertTrue(summary.contains("NullPointerException: sample stack"))
        assertEquals("kk3163019@gmail.com", BUG_REPORT_EMAIL)
    }

    @Test
    fun nonFatalLimiterDeduplicatesAndRespectsCooldown() {
        val t0 = 1_000_000L
        assertTrue(FirebaseTelemetry.shouldRecordNonFatal("AdbStart", "Port discovery failed", nowMs = t0))
        // Same error within 5 minutes is suppressed
        assertFalse(FirebaseTelemetry.shouldRecordNonFatal("AdbStart", "Port discovery failed", nowMs = t0 + 60_000L))
        // Different error is allowed immediately
        assertTrue(FirebaseTelemetry.shouldRecordNonFatal("Watchdog", "Binder died", nowMs = t0 + 60_000L))
        // Same error after cooldown is allowed again
        assertTrue(FirebaseTelemetry.shouldRecordNonFatal("AdbStart", "Port discovery failed", nowMs = t0 + 6 * 60_000L))
    }

    @Test
    fun nonFatalLimiterCapsSessionVolume() {
        val t0 = 2_000_000L
        var accepted = 0
        for (i in 1..40) {
            if (FirebaseTelemetry.shouldRecordNonFatal("Tag$i", "Error $i", nowMs = t0)) {
                accepted++
            }
        }
        assertEquals(25, accepted)
    }
}
