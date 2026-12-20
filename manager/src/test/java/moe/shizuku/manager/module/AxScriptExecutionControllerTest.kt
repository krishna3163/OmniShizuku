package moe.shizuku.manager.module

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AxScriptExecutionControllerTest {

    private val policy = ExecutionTimeoutPolicy(
        idleTimeoutMillis = 60_000L,
        maxDurationMillis = 600_000L,
        volumePromptTimeoutMillis = 120_000L,
        daemonStartupGraceMillis = 2_000L
    )

    @Test
    fun idleTimeoutResetsWhenLongRunningTaskStreamsOutput() {
        // Simulates a 3-minute DEX2OAT compile emitting progress every 30 seconds.
        val decision = AxScriptExecutionController.evaluateTimeout(
            startTimeMillis = 0L,
            lastOutputTimeMillis = 150_000L,
            nowMillis = 180_000L,
            waitingForVolumeKey = false,
            policy = policy
        )
        assertEquals(TimeoutDecision.CONTINUE, decision)
    }

    @Test
    fun idleTimeoutFiresWhenOutputStallsPastIdleThreshold() {
        val decision = AxScriptExecutionController.evaluateTimeout(
            startTimeMillis = 0L,
            lastOutputTimeMillis = 10_000L,
            nowMillis = 70_000L,
            waitingForVolumeKey = false,
            policy = policy
        )
        assertEquals(TimeoutDecision.IDLE_TIMEOUT, decision)
    }

    @Test
    fun maxDurationCapStopsRunawayOutputtingScript() {
        val decision = AxScriptExecutionController.evaluateTimeout(
            startTimeMillis = 0L,
            lastOutputTimeMillis = 599_000L,
            nowMillis = 600_000L,
            waitingForVolumeKey = false,
            policy = policy
        )
        assertEquals(TimeoutDecision.MAX_DURATION_TIMEOUT, decision)
    }

    @Test
    fun volumePromptPausesStandardIdleTimeoutUntilVolumeWindowExpires() {
        val waiting = AxScriptExecutionController.evaluateTimeout(
            startTimeMillis = 0L,
            lastOutputTimeMillis = 0L,
            nowMillis = 90_000L,
            waitingForVolumeKey = true,
            policy = policy
        )
        assertEquals(TimeoutDecision.WAITING_FOR_VOLUME_KEY, waiting)

        val expired = AxScriptExecutionController.evaluateTimeout(
            startTimeMillis = 0L,
            lastOutputTimeMillis = 0L,
            nowMillis = 120_000L,
            waitingForVolumeKey = true,
            policy = policy
        )
        assertEquals(TimeoutDecision.IDLE_TIMEOUT, expired)
    }

    @Test
    fun detectVolumeKeyPromptMatchesExSimpleBannerAndIgnoresNormalLogs() {
        val banner = """
            [+] Volume Up     [Basic tweaks] : DEX2OAT // CACHE CLEANER // RESETUP // RENDER // CLEAN BG APP
            [-] Volume Down [Advance tweaks] : Device_config // GMS // appops
        """.trimIndent()
        assertTrue(AxScriptExecutionController.detectVolumeKeyPrompt(banner))
        assertFalse(AxScriptExecutionController.detectVolumeKeyPrompt("Complie: com.example.game"))
        assertFalse(AxScriptExecutionController.detectVolumeKeyPrompt(""))
    }

    @Test
    fun shouldInterceptVolumeKeyOnlyWhenRunningAndPromptActive() {
        assertTrue(
            AxScriptExecutionController.shouldInterceptVolumeKey(
                isScriptRunning = true,
                waitingForVolumeKey = true,
                keyCode = AxScriptExecutionController.KEYCODE_VOLUME_UP
            )
        )
        assertTrue(
            AxScriptExecutionController.shouldInterceptVolumeKey(
                isScriptRunning = true,
                waitingForVolumeKey = true,
                keyCode = AxScriptExecutionController.KEYCODE_VOLUME_DOWN
            )
        )
        assertFalse(
            AxScriptExecutionController.shouldInterceptVolumeKey(
                isScriptRunning = true,
                waitingForVolumeKey = false,
                keyCode = AxScriptExecutionController.KEYCODE_VOLUME_UP
            )
        )
        assertFalse(
            AxScriptExecutionController.shouldInterceptVolumeKey(
                isScriptRunning = false,
                waitingForVolumeKey = true,
                keyCode = AxScriptExecutionController.KEYCODE_VOLUME_DOWN
            )
        )
        assertFalse(
            AxScriptExecutionController.shouldInterceptVolumeKey(
                isScriptRunning = true,
                waitingForVolumeKey = true,
                keyCode = 4 // BACK
            )
        )

        assertEquals(VolumeKeySignal.UP, AxScriptExecutionController.mapKeyCodeToSignal(24))
        assertEquals(VolumeKeySignal.DOWN, AxScriptExecutionController.mapKeyCodeToSignal(25))
        assertNull(AxScriptExecutionController.mapKeyCodeToSignal(4))
    }

    @Test
    fun detachedServiceCommandsAndSignalFileSanitizeArguments() {
        val sig = AxScriptExecutionController.buildVolumeKeySignalFile("simple perf/1")
        assertEquals("/data/local/tmp/omnishizuku_vol_simple_perf_1.sig", sig)

        val startCmd = AxScriptExecutionController.buildDetachedServiceCommand(
            scriptPath = "/data/local/tmp/simple_perf/service.sh",
            pidFile = "/data/local/tmp/simple_perf/logs/service.pid",
            logFile = "/data/local/tmp/simple_perf/logs/service-last.log"
        )
        assertTrue(startCmd.contains("nohup sh"))
        assertTrue(startCmd.contains("ALREADY_RUNNING"))
        assertTrue(startCmd.contains("STARTED:"))

        val stopCmd = AxScriptExecutionController.buildStopServiceCommand(
            pidFile = "/data/local/tmp/simple_perf/logs/service.pid"
        )
        assertTrue(stopCmd.contains("STOPPED:"))
        assertTrue(stopCmd.contains("STALE_PID"))

        val shim = AxScriptExecutionController.buildVolumeKeyShimPrelude(sig, waitSeconds = 120)
        assertTrue(shim.contains("KEY_VOLUMEUP"))
        assertTrue(shim.contains("KEY_VOLUMEDOWN"))
        assertTrue(shim.contains("return 124"))
    }
}
