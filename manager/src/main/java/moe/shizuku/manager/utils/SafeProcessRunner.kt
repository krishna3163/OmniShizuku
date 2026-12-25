// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.utils

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class SafeProcessResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val timedOut: Boolean,
    val truncated: Boolean
) {
    val isSuccess: Boolean get() = !timedOut && exitCode == 0
}

/**
 * Centralized, hardened subprocess runner replacing ad-hoc Runtime.exec / ProcessBuilder wrappers.
 * - Executes argument arrays directly (never implicitly wraps in `sh -c`).
 * - Drains stdout and stderr concurrently on daemon threads to prevent pipe deadlocks.
 * - Caps captured output per stream to [maxOutputBytes] to avoid OOM.
 * - Enforces a strict wall-clock timeout and only calls `destroyForcibly()` if still alive.
 */
object SafeProcessRunner {
    const val DEFAULT_TIMEOUT_MS = 15_000L
    const val DEFAULT_MAX_OUTPUT_BYTES = 128 * 1024

    fun run(
        command: List<String>,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        maxOutputBytes: Int = DEFAULT_MAX_OUTPUT_BYTES
    ): SafeProcessResult {
        require(command.isNotEmpty()) { "Command must not be empty" }
        require(timeoutMs > 0L) { "Timeout must be positive" }
        require(maxOutputBytes > 0) { "maxOutputBytes must be positive" }

        val process = ProcessBuilder(command).start()
        val truncatedFlag = AtomicBoolean(false)
        val stdoutBuf = ByteArrayOutputStream()
        val stderrBuf = ByteArrayOutputStream()

        val stdoutThread = Thread {
            if (drainBounded(process.inputStream, stdoutBuf, maxOutputBytes)) {
                truncatedFlag.set(true)
            }
        }.apply {
            isDaemon = true
            name = "SafeProcessRunner-stdout"
            start()
        }

        val stderrThread = Thread {
            if (drainBounded(process.errorStream, stderrBuf, maxOutputBytes)) {
                truncatedFlag.set(true)
            }
        }.apply {
            isDaemon = true
            name = "SafeProcessRunner-stderr"
            start()
        }

        var timedOut = false
        try {
            runCatching { process.outputStream.close() }
            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                timedOut = true
                runCatching { process.destroyForcibly() }
            }
            stdoutThread.join(2_000L)
            stderrThread.join(2_000L)
            val exitCode = if (timedOut) -1 else process.exitValue()
            return SafeProcessResult(
                exitCode = exitCode,
                stdout = stdoutBuf.toString(Charsets.UTF_8.name()),
                stderr = stderrBuf.toString(Charsets.UTF_8.name()),
                timedOut = timedOut,
                truncated = truncatedFlag.get()
            )
        } finally {
            if (process.isAlive) {
                runCatching { process.destroyForcibly() }
            }
        }
    }

    private fun drainBounded(
        stream: InputStream,
        target: ByteArrayOutputStream,
        maxBytes: Int
    ): Boolean {
        var truncated = false
        val chunk = ByteArray(4096)
        runCatching {
            stream.use { input ->
                while (true) {
                    val read = input.read(chunk)
                    if (read == -1) break
                    val remaining = maxBytes - target.size()
                    if (remaining > 0) {
                        target.write(chunk, 0, minOf(read, remaining))
                    }
                    if (read > remaining) {
                        truncated = true
                    }
                }
            }
        }
        return truncated
    }
}
