package moe.shizuku.manager.security.safety

import moe.shizuku.manager.receiver.AppUpdateRestartController
import moe.shizuku.manager.receiver.ServerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit4 tests for:
 *  - [AppSafetyChecker.parseVirusTotalResponse]
 *  - [AppSafetyChecker.parsePithusResponse]
 *  - [AppUpdateRestartController.needsRestart] / [AppUpdateRestartController.restartIfNeeded]
 *
 * These tests are placed in `:manager` so the `internal` declarations
 * (`AppSafetyChecker.parse*`, `AppUpdateRestartController`, `ServerStatus`) are visible.
 *
 * ---------------------------------------------------------------------------------------
 * Required `:manager` build config (so no Robolectric is needed):
 *
 *   android {
 *       testOptions {
 *           // Lets android.util.Log.* no-op instead of throwing "not mocked".
 *           unitTests.isReturnDefaultValues = true
 *       }
 *   }
 *
 *   dependencies {
 *       // Real JSONObject; otherwise org.json in unit tests is a stub that throws.
 *       testImplementation("org.json:json:20240303")
 *   }
 *
 * If `:manager` already ships Robolectric, drop the two lines above and instead annotate
 * this class with `@RunWith(RobolectricTestRunner::class)`.
 * ---------------------------------------------------------------------------------------
 */
class AppSafetyCheckerAndRestartTest {

    // A deterministic 64-char SHA-256 hex string; first 16 chars are "0123456789abcdef".
    private val sha256 =
        "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    private val sha16 = "0123456789abcdef"

    // ---------------------------------------------------------------- VirusTotal: HTTP 200

    @Test
    fun virusTotal_200_cleanStats_isPositive() {
        val body = """
            {"data":{"attributes":{"last_analysis_stats":{
              "malicious":0,"suspicious":0,"harmless":60,"undetected":10}}}}
        """.trimIndent()

        val done = AppSafetyChecker.parseVirusTotalResponse(200, body).asDone()

        assertEquals("Clean (0/70 detections)", done.headline)
        assertEquals("Malicious: 0 · Suspicious: 0", done.supporting)
        assertTrue("0 detections must be positive", done.positive)
    }

    @Test
    fun virusTotal_200_maliciousDetections_isNegative() {
        val body = """
            {"data":{"attributes":{"last_analysis_stats":{
              "malicious":5,"suspicious":2,"harmless":50,"undetected":13}}}}
        """.trimIndent()

        val done = AppSafetyChecker.parseVirusTotalResponse(200, body).asDone()

        // flagged = 5 + 2 = 7, total = 5 + 2 + 50 + 13 = 70
        assertEquals("7/70 detections", done.headline)
        assertEquals("Malicious: 5 · Suspicious: 2", done.supporting)
        assertFalse("detections must be negative", done.positive)
    }

    @Test
    fun virusTotal_200_suspiciousOnly_isNegative() {
        val body = """
            {"data":{"attributes":{"last_analysis_stats":{
              "malicious":0,"suspicious":1,"harmless":69,"undetected":0}}}}
        """.trimIndent()

        val done = AppSafetyChecker.parseVirusTotalResponse(200, body).asDone()

        assertEquals("1/70 detections", done.headline)
        assertFalse(done.positive)
    }

    @Test
    fun virusTotal_200_missingStats_fallsBackToReportFound() {
        val done = AppSafetyChecker.parseVirusTotalResponse(200, """{"data":{"attributes":{}}}""")
            .asDone()

        assertEquals("Report found", done.headline)
        assertTrue(done.positive)
    }

    @Test
    fun virusTotal_200_malformedJson_fallsBackToReportFound() {
        val done = AppSafetyChecker.parseVirusTotalResponse(200, "not-json-at-all").asDone()

        assertEquals("Report found", done.headline)
        assertTrue(done.positive)
    }

    // ------------------------------------------------------- VirusTotal: error / edge codes

    @Test
    fun virusTotal_401_invalidKey() {
        assertEquals(
            SafetyCheckStatus.Failed("Invalid VirusTotal API key (HTTP 401)"),
            AppSafetyChecker.parseVirusTotalResponse(401, ""),
        )
    }

    @Test
    fun virusTotal_403_invalidKey() {
        assertEquals(
            SafetyCheckStatus.Failed("Invalid VirusTotal API key (HTTP 403)"),
            AppSafetyChecker.parseVirusTotalResponse(403, ""),
        )
    }

    @Test
    fun virusTotal_404_unindexed_isPositiveDone() {
        val done = AppSafetyChecker.parseVirusTotalResponse(404, "").asDone()

        assertEquals("Hash not yet indexed on VirusTotal", done.headline)
        assertTrue("unindexed hash must not be treated as malicious", done.positive)
    }

    @Test
    fun virusTotal_429_rateLimit() {
        assertEquals(
            SafetyCheckStatus.Failed("VirusTotal rate limit reached"),
            AppSafetyChecker.parseVirusTotalResponse(429, ""),
        )
    }

    @Test
    fun virusTotal_500_genericHttpFailure() {
        assertEquals(
            SafetyCheckStatus.Failed("HTTP 500"),
            AppSafetyChecker.parseVirusTotalResponse(500, ""),
        )
    }

    // ---------------------------------------------------------------------- Pithus: HTTP 200

    @Test
    fun pithus_200_maliciousThreat_isNegative() {
        val body = """{"threat_level":"malicious","malware_score":80}"""

        val done = AppSafetyChecker.parsePithusResponse(200, body, sha256).asDone()

        assertEquals("Pithus: malicious", done.headline)
        assertEquals("SHA-256: $sha16…", done.supporting)
        assertFalse("malicious threat level must be negative", done.positive)
    }

    @Test
    fun pithus_200_suspiciousThreat_isNegative() {
        val body = """{"threat_level":"suspicious","malware_score":0}"""

        val done = AppSafetyChecker.parsePithusResponse(200, body, sha256).asDone()

        assertEquals("Pithus: suspicious", done.headline)
        assertFalse(done.positive)
    }

    @Test
    fun pithus_200_cleanZeroScore_isPositive() {
        val body = """{"threat_level":"clean","malware_score":0}"""

        val done = AppSafetyChecker.parsePithusResponse(200, body, sha256).asDone()

        assertEquals("Pithus: clean", done.headline)
        assertEquals("SHA-256: $sha16…", done.supporting)
        assertTrue("clean / zero score must be positive", done.positive)
    }

    @Test
    fun pithus_200_positiveScoreWithBlankThreat_isNegative() {
        val body = """{"malware_score":42}"""

        val done = AppSafetyChecker.parsePithusResponse(200, body, sha256).asDone()

        assertEquals("Pithus score: 42", done.headline)
        assertFalse("positive malware_score must be negative", done.positive)
    }

    @Test
    fun pithus_200_emptyReport_isPositive() {
        val done = AppSafetyChecker.parsePithusResponse(200, "{}", sha256).asDone()

        assertEquals("Pithus report available", done.headline)
        assertTrue(done.positive)
    }

    // ------------------------------------------------------------ Pithus: error / edge codes

    @Test
    fun pithus_401_invalidKey() {
        assertEquals(
            SafetyCheckStatus.Failed("Invalid Pithus API key (HTTP 401)"),
            AppSafetyChecker.parsePithusResponse(401, "", sha256),
        )
    }

    @Test
    fun pithus_403_invalidKey() {
        assertEquals(
            SafetyCheckStatus.Failed("Invalid Pithus API key (HTTP 403)"),
            AppSafetyChecker.parsePithusResponse(403, "", sha256),
        )
    }

    @Test
    fun pithus_404_unindexed_isPositiveDone() {
        val done = AppSafetyChecker.parsePithusResponse(404, "", sha256).asDone()

        assertEquals("Hash not indexed in Pithus", done.headline)
        assertTrue(done.positive)
    }

    @Test
    fun pithus_429_rateLimit() {
        assertEquals(
            SafetyCheckStatus.Failed("Pithus rate limit reached"),
            AppSafetyChecker.parsePithusResponse(429, "", sha256),
        )
    }

    // ----------------------------------------------------------------- needsRestart (pure)

    @Test
    fun needsRestart_serverDead_returnsTrue() {
        assertTrue(
            AppUpdateRestartController.needsRestart(
                ServerStatus(alive = false, version = null),
                appVersionCode = 10,
            ),
        )
    }

    @Test
    fun needsRestart_aliveButUnknownVersion_returnsTrue() {
        assertTrue(
            AppUpdateRestartController.needsRestart(
                ServerStatus(alive = true, version = null),
                appVersionCode = 10,
            ),
        )
    }

    @Test
    fun needsRestart_olderServerVersion_returnsTrue() {
        assertTrue(
            AppUpdateRestartController.needsRestart(
                ServerStatus(alive = true, version = 9),
                appVersionCode = 10,
            ),
        )
    }

    @Test
    fun needsRestart_sameVersion_returnsFalse() {
        assertFalse(
            AppUpdateRestartController.needsRestart(
                ServerStatus(alive = true, version = 10),
                appVersionCode = 10,
            ),
        )
    }

    @Test
    fun needsRestart_newerServerVersion_returnsFalse() {
        assertFalse(
            AppUpdateRestartController.needsRestart(
                ServerStatus(alive = true, version = 11),
                appVersionCode = 10,
            ),
        )
    }

    // ------------------------------------------------------------- restartIfNeeded (fakes)

    @Test
    fun restartIfNeeded_disabled_returnsFalseAndDoesNotStart() {
        val fixture = RestartFixture(
            enabled = false,
            server = ServerStatus(alive = false, version = null),
            appVersion = 10,
        )

        assertFalse(fixture.controller.restartIfNeeded())
        assertEquals(0, fixture.startCount)
    }

    @Test
    fun restartIfNeeded_noRestartNeeded_returnsFalseAndDoesNotStart() {
        val fixture = RestartFixture(
            enabled = true,
            server = ServerStatus(alive = true, version = 10),
            appVersion = 10,
        )

        assertFalse(fixture.controller.restartIfNeeded())
        assertEquals(0, fixture.startCount)
    }

    @Test
    fun restartIfNeeded_outdatedServer_returnsTrueAndStartsOnce() {
        val fixture = RestartFixture(
            enabled = true,
            server = ServerStatus(alive = true, version = 9),
            appVersion = 10,
        )

        assertTrue(fixture.controller.restartIfNeeded())
        assertEquals(1, fixture.startCount)
    }

    @Test
    fun restartIfNeeded_serverDead_returnsTrueAndStartsOnce() {
        val fixture = RestartFixture(
            enabled = true,
            server = ServerStatus(alive = false, version = null),
            appVersion = 10,
        )

        assertTrue(fixture.controller.restartIfNeeded())
        assertEquals(1, fixture.startCount)
    }

    @Test
    fun restartIfNeeded_lambdasReadLiveState() {
        // Fakes expose mutable state; the controller must re-evaluate on every call.
        val fixture = RestartFixture(
            enabled = false,
            server = ServerStatus(alive = true, version = 10),
            appVersion = 10,
        )

        assertFalse(fixture.controller.restartIfNeeded())
        assertEquals(0, fixture.startCount)

        fixture.enabled = true
        fixture.appVersion = 11 // now the running server (v10) is outdated

        assertTrue(fixture.controller.restartIfNeeded())
        assertEquals(1, fixture.startCount)
    }

    // -------------------------------------------------------------------------- helpers

    private fun SafetyCheckStatus.asDone(): SafetyCheckStatus.Done {
        assertTrue("Expected SafetyCheckStatus.Done but was $this", this is SafetyCheckStatus.Done)
        return this as SafetyCheckStatus.Done
    }

    /**
     * Lambda-based fake fixture. Each lambda reads the current property, so tests can
     * mutate [enabled]/[server]/[appVersion] between calls and verify the controller
     * re-evaluates rather than caching.
     */
    private class RestartFixture(
        enabled: Boolean = true,
        server: ServerStatus = ServerStatus(alive = true, version = 1),
        appVersion: Int = 1,
    ) {
        var enabled: Boolean = enabled
        var server: ServerStatus = server
        var appVersion: Int = appVersion
        var startCount: Int = 0

        val controller = AppUpdateRestartController(
            isEnabled = { this.enabled },
            serverStatus = { this.server },
            appVersionCode = { this.appVersion },
            start = { this.startCount++ },
            logInfo = {},
        )
    }
}
