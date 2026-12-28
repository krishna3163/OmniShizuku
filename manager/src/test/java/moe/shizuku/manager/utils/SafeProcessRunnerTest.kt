// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeProcessRunnerTest {

    private val isWindows = System.getProperty("os.name").lowercase().contains("win")

    @Test
    fun run_succeedsForSimpleCommand() {
        val cmd = if (isWindows) listOf("cmd", "/c", "echo", "omnishizuku") else listOf("echo", "omnishizuku")
        val result = SafeProcessRunner.run(cmd)
        assertTrue(result.isSuccess)
        assertFalse(result.timedOut)
        assertFalse(result.truncated)
        assertEquals("omnishizuku", result.stdout.trim())
    }

    @Test
    fun run_reportsNonZeroExitCode() {
        val cmd = if (isWindows) listOf("cmd", "/c", "exit", "7") else listOf("sh", "-c", "exit 7")
        val result = SafeProcessRunner.run(cmd)
        assertFalse(result.isSuccess)
        assertFalse(result.timedOut)
        assertEquals(7, result.exitCode)
    }

    @Test
    fun run_timesOutAndDestroysProcess() {
        val cmd = if (isWindows) listOf("powershell", "-NoProfile", "-Command", "Start-Sleep -Seconds 5") else listOf("sleep", "5")
        val result = SafeProcessRunner.run(cmd, timeoutMs = 150L)
        assertTrue(result.timedOut)
        assertFalse(result.isSuccess)
        assertEquals(-1, result.exitCode)
    }

    @Test
    fun run_truncatesOversizedOutput() {
        val cmd = if (isWindows) {
            listOf("cmd", "/c", "for /L %i in (1,1,200) do @echo omnishizuku")
        } else {
            listOf("sh", "-c", "printf '%2000s' ''")
        }
        val result = SafeProcessRunner.run(
            command = cmd,
            maxOutputBytes = 64
        )
        assertTrue(result.truncated)
        assertTrue(result.stdout.toByteArray(Charsets.UTF_8).size <= 64)
    }
}
