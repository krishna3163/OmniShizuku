// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeProcessRunnerTest {

    @Test
    fun run_succeedsForSimpleCommand() {
        val result = SafeProcessRunner.run(listOf("echo", "omnishizuku"))
        assertTrue(result.isSuccess)
        assertFalse(result.timedOut)
        assertFalse(result.truncated)
        assertEquals("omnishizuku", result.stdout.trim())
    }

    @Test
    fun run_reportsNonZeroExitCode() {
        val result = SafeProcessRunner.run(listOf("sh", "-c", "exit 7"))
        assertFalse(result.isSuccess)
        assertFalse(result.timedOut)
        assertEquals(7, result.exitCode)
    }

    @Test
    fun run_timesOutAndDestroysProcess() {
        val result = SafeProcessRunner.run(listOf("sleep", "5"), timeoutMs = 150L)
        assertTrue(result.timedOut)
        assertFalse(result.isSuccess)
        assertEquals(-1, result.exitCode)
    }

    @Test
    fun run_truncatesOversizedOutput() {
        val result = SafeProcessRunner.run(
            command = listOf("sh", "-c", "printf '%0.sA' {1..2000} 2>/dev/null || yes A | head -n 500"),
            maxOutputBytes = 64
        )
        assertTrue(result.truncated)
        assertTrue(result.stdout.toByteArray(Charsets.UTF_8).size <= 64)
    }
}
