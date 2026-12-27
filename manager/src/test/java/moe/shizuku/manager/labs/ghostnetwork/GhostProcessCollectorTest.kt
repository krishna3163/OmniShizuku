// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class GhostProcessCollectorTest {

    private class FakeProcess(
        stdout: String = "",
        stderr: String = "",
        private val exitSequence: () -> Int
    ) : Process() {
        val destroyed = AtomicBoolean(false)
        private val outStream = ByteArrayInputStream(stdout.toByteArray(Charsets.UTF_8))
        private val errStream = ByteArrayInputStream(stderr.toByteArray(Charsets.UTF_8))
        private val inStream = ByteArrayOutputStream()

        override fun getOutputStream(): OutputStream = inStream
        override fun getInputStream(): InputStream = outStream
        override fun getErrorStream(): InputStream = errStream
        override fun waitFor(): Int = throw UnsupportedOperationException("waitFor must not be relied upon")
        override fun exitValue(): Int = exitSequence()
        override fun destroy() { destroyed.set(true) }
        override fun destroyForcibly(): Process {
            destroyed.set(true)
            return this
        }
    }

    @Test
    fun completesAfterIllegalThreadStateExceptionsWithoutDestroyingProcess() {
        val calls = AtomicInteger(0)
        val proc = FakeProcess(stdout = "ok-output", stderr = "") {
            if (calls.incrementAndGet() < 4) throw IllegalThreadStateException("process hasn't exited")
            0
        }
        val res = GhostProcessCollector.collect(
            proc = proc,
            command = "cmd phone get-allowed-network-types-for-users -s 0",
            timeoutMs = 2000,
            pollIntervalMs = 1
        )
        assertTrue(res.isSuccess)
        assertEquals(GhostExecutionStatus.SUCCESS, res.status)
        assertEquals(0, res.exitCode)
        assertEquals("ok-output", res.stdout)
        assertFalse("Completed process must not be destroyed", proc.destroyed.get())
    }

    @Test
    fun completesAfterBinderIllegalStateExceptionWithoutDestroyingProcess() {
        val calls = AtomicInteger(0)
        val proc = FakeProcess(stdout = "0000111111101111111", stderr = "") {
            if (calls.incrementAndGet() < 4) throw IllegalStateException("process hasn't exited")
            0
        }
        val res = GhostProcessCollector.collect(
            proc = proc,
            command = "cmd phone get-allowed-network-types-for-users -s 0",
            timeoutMs = 2000,
            pollIntervalMs = 1
        )
        assertTrue(res.isSuccess)
        assertEquals(GhostExecutionStatus.SUCCESS, res.status)
        assertEquals(0, res.exitCode)
        assertEquals("0000111111101111111", res.stdout)
        assertFalse("Completed process must not be destroyed", proc.destroyed.get())
    }

    @Test
    fun completesAfterBinderIllegalArgumentAndRuntimeExceptionsWithoutDestroyingProcess() {
        val argCalls = AtomicInteger(0)
        val argProc = FakeProcess(stdout = "arg-ok", stderr = "") {
            if (argCalls.incrementAndGet() < 3) throw IllegalArgumentException("process hasn't exited")
            0
        }
        val argRes = GhostProcessCollector.collect(argProc, "cmd phone get-allowed-network-types-for-users -s 0", timeoutMs = 2000, pollIntervalMs = 1)
        assertTrue(argRes.isSuccess)
        assertEquals("arg-ok", argRes.stdout)
        assertFalse(argProc.destroyed.get())

        val rtCalls = AtomicInteger(0)
        val rtProc = FakeProcess(stdout = "rt-ok", stderr = "") {
            if (rtCalls.incrementAndGet() < 3) throw RuntimeException("process hasn't exited")
            0
        }
        val rtRes = GhostProcessCollector.collect(rtProc, "cmd phone get-allowed-network-types-for-users -s 0", timeoutMs = 2000, pollIntervalMs = 1)
        assertTrue(rtRes.isSuccess)
        assertEquals("rt-ok", rtRes.stdout)
        assertFalse(rtProc.destroyed.get())
    }

    @Test(expected = IllegalStateException::class)
    fun rethrowsUnrelatedIllegalStateException() {
        val proc = FakeProcess {
            throw IllegalStateException("binder already closed")
        }
        GhostProcessCollector.collect(proc, "cmd phone get-allowed-network-types-for-users -s 0", sleepFn = {})
    }

    @Test
    fun destroysProcessWhenUnexpectedRuntimeExceptionEscapes() {
        val expected = RuntimeException("binder died unexpectedly")
        val proc = FakeProcess {
            throw expected
        }
        val thrown = assertThrows(RuntimeException::class.java) {
            GhostProcessCollector.collect(proc, "dumpsys phone", sleepFn = {})
        }
        assertSame(expected, thrown)
        assertTrue("Process must be destroyed on unexpected runtime error", proc.destroyed.get())
    }

    @Test
    fun timesOutAndDestroysHungProcessWithoutReturningZero() {
        var fakeNow = 0L
        val proc = FakeProcess(stdout = "partial", stderr = "") {
            throw IllegalThreadStateException("still running")
        }
        val res = GhostProcessCollector.collect(
            proc = proc,
            command = "dumpsys phone",
            timeoutMs = 100,
            pollIntervalMs = 10,
            nowNanos = {
                fakeNow += 40_000_000L
                fakeNow
            },
            sleepFn = {}
        )
        assertFalse(res.isSuccess)
        assertEquals(GhostExecutionStatus.TIMEOUT, res.status)
        assertEquals(-1, res.exitCode)
        assertTrue("Timed-out process must be destroyed", proc.destroyed.get())
    }

    @Test
    fun classifiesPermissionDeniedAndCommandFailedDistinctly() {
        val deniedProc = FakeProcess(stderr = "Permission denied: requires shell") { 1 }
        val deniedRes = GhostProcessCollector.collect(deniedProc, "cmd phone ims disable -s 0", sleepFn = {})
        assertFalse(deniedRes.isSuccess)
        assertEquals(GhostExecutionStatus.PERMISSION_DENIED, deniedRes.status)

        val failProc = FakeProcess(stderr = "Unknown command") { 127 }
        val failRes = GhostProcessCollector.collect(failProc, "cmd phone ims disable -s 0", sleepFn = {})
        assertFalse(failRes.isSuccess)
        assertEquals(GhostExecutionStatus.COMMAND_FAILED, failRes.status)
        assertEquals(127, failRes.exitCode)
    }

    @Test
    fun drainsBothStdoutAndStderrConcurrently() {
        val largeOut = "A".repeat(40_000)
        val largeErr = "B".repeat(20_000)
        val proc = FakeProcess(stdout = largeOut, stderr = largeErr) { 0 }
        val res = GhostProcessCollector.collect(proc, "settings list global", sleepFn = {})
        assertTrue(res.isSuccess)
        assertEquals(largeOut, res.stdout)
        assertEquals(largeErr, res.stderr)
    }

    @Test
    fun recognizesBenignGrepNoMatchExitCodeOne() {
        val noMatch = GhostShellResult(
            command = "dumpsys -l | grep -i ims",
            stdout = "",
            stderr = "",
            exitCode = 1,
            status = GhostExecutionStatus.COMMAND_FAILED
        )
        assertTrue(GhostProcessCollector.isBenignGrepNoMatch(noMatch.command, noMatch))

        val realError = noMatch.copy(stderr = "dumpsys failed")
        assertFalse(GhostProcessCollector.isBenignGrepNoMatch(realError.command, realError))
    }

    @Test
    fun singleFlightExecutionLockPreventsDuplicateConcurrentCalls() {
        GhostNetworkManager.releaseExecutionLock()
        assertTrue(GhostNetworkManager.tryAcquireExecutionLock())
        assertFalse(GhostNetworkManager.tryAcquireExecutionLock())
        GhostNetworkManager.releaseExecutionLock()
        assertTrue(GhostNetworkManager.tryAcquireExecutionLock())
        GhostNetworkManager.releaseExecutionLock()
    }
}
