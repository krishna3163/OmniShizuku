// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeProcessRunnerTest {

    private val isWindows = System.getProperty("os.name")?.contains("Windows", ignoreCase = true) == true

    private fun shellCommand(posixScript: String, windowsScript: String): List<String> {
        return if (isWindows) {
            listOf("cmd", "/c", windowsScript)
        } else {
            listOf("sh", "-c", posixScript)
        }
    }

    @Test
    fun run_succeedsForSimpleCommand() {
        val result = SafeProcessRunner.run(shellCommand("echo omnishizuku", "echo omnishizuku"))
        assertTrue(result.isSuccess)
        assertFalse(result.timedOut)
        assertFalse(result.truncated)
        assertEquals("omnishizuku", result.stdout.trim())
    }

    @Test
    fun run_reportsNonZeroExitCode() {
        val result = SafeProcessRunner.run(shellCommand("exit 7", "exit /b 7"))
        assertFalse(result.isSuccess)
        assertFalse(result.timedOut)
        assertEquals(7, result.exitCode)
    }

    @Test
    fun run_timesOutAndDestroysProcess() {
        val cmd = if (isWindows) {
            listOf("powershell", "-NoProfile", "-Command", "Start-Sleep -Seconds 5")
        } else {
            listOf("sleep", "5")
        }
        val result = SafeProcessRunner.run(cmd, timeoutMs = 150L)
        assertTrue(result.timedOut)
        assertFalse(result.isSuccess)
        assertEquals(-1, result.exitCode)
    }

    @Test
    fun run_truncatesOversizedOutput() {
        val result = SafeProcessRunner.run(
            command = shellCommand(
                posixScript = "printf '%2000s' ''",
                windowsScript = "powershell -NoProfile -Command \"Write-Output ('x' * 2000)\""
            ),
            maxOutputBytes = 64
        )
        assertTrue(result.truncated)
        assertTrue(result.stdout.toByteArray(Charsets.UTF_8).size <= 64)
    }
}
