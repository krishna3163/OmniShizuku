// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import java.util.concurrent.TimeUnit

/**
 * Distinct execution outcome states for Ghost Network shell commands.
 * Prevents masking unknown process completion or binder errors as exit code 0 (success).
 */
enum class GhostExecutionStatus {
    SUCCESS,
    COMMAND_FAILED,
    TIMEOUT,
    PROCESS_STATE_UNKNOWN,
    SHIZUKU_DISCONNECTED,
    PERMISSION_DENIED,
    PROCESS_START_FAILED
}

/**
 * Robust, Shizuku-safe process collector that drains stdout and stderr concurrently and polls
 * [Process.exitValue] against a monotonic [System.nanoTime] deadline rather than relying on
 * timed [Process.waitFor] implementations that can return early before remote exit status settles.
 */
object GhostProcessCollector {
    const val DEFAULT_TIMEOUT_MS = 12_000L
    const val DEFAULT_POLL_INTERVAL_MS = 25L
    const val STREAM_JOIN_MS = 1_000L

    fun collect(
        proc: Process,
        command: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
        nowNanos: () -> Long = System::nanoTime,
        sleepFn: (Long) -> Unit = Thread::sleep
    ): GhostShellResult {
        val outBuf = StringBuilder()
        val errBuf = StringBuilder()

        val outThread = Thread({
            runCatching { proc.inputStream.bufferedReader().use { outBuf.append(it.readText()) } }
        }, "ghost-stdout").apply { isDaemon = true; start() }

        val errThread = Thread({
            runCatching { proc.errorStream.bufferedReader().use { errBuf.append(it.readText()) } }
        }, "ghost-stderr").apply { isDaemon = true; start() }

        val deadlineNanos = nowNanos() + TimeUnit.MILLISECONDS.toNanos(timeoutMs.coerceAtLeast(1L))
        var exitCode: Int? = null
        var timedOut = false

        while (true) {
            var shouldPollSleep = false
            try {
                exitCode = proc.exitValue()
                break
            } catch (_: IllegalThreadStateException) {
                if (nowNanos() >= deadlineNanos) {
                    timedOut = true
                    break
                }
                shouldPollSleep = true
            } catch (e: RuntimeException) {
                // Android Binder cannot serialize IllegalThreadStateException across IPC
                // (it subclasses IllegalArgumentException), so ShizukuRemoteProcess.exitValue()
                // may throw IllegalArgumentException, IllegalStateException, or RuntimeException
                // with "process hasn't exited" while the remote process is still running.
                if (!isProcessNotExitedError(e)) {
                    runCatching { proc.destroyForcibly() }
                    throw e
                }
                if (nowNanos() >= deadlineNanos) {
                    timedOut = true
                    break
                }
                shouldPollSleep = true
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                runCatching { proc.destroyForcibly() }
                joinQuietly(outThread, STREAM_JOIN_MS)
                joinQuietly(errThread, STREAM_JOIN_MS)
                return GhostShellResult(
                    command = command,
                    stdout = outBuf.toString().trim(),
                    stderr = errBuf.toString().trim().ifBlank { "Command interrupted" },
                    exitCode = -1,
                    status = GhostExecutionStatus.PROCESS_STATE_UNKNOWN
                )
            }

            if (shouldPollSleep) {
                try {
                    sleepFn(pollIntervalMs.coerceAtLeast(1L))
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    runCatching { proc.destroyForcibly() }
                    joinQuietly(outThread, STREAM_JOIN_MS)
                    joinQuietly(errThread, STREAM_JOIN_MS)
                    return GhostShellResult(
                        command = command,
                        stdout = outBuf.toString().trim(),
                        stderr = errBuf.toString().trim().ifBlank { "Command interrupted" },
                        exitCode = -1,
                        status = GhostExecutionStatus.PROCESS_STATE_UNKNOWN
                    )
                }
            }
        }

        if (timedOut) {
            runCatching { proc.destroyForcibly() }
            joinQuietly(outThread, STREAM_JOIN_MS)
            joinQuietly(errThread, STREAM_JOIN_MS)
            // One final non-blocking check after destroyForcibly; never fabricate exit code 0.
            return GhostShellResult(
                command = command,
                stdout = outBuf.toString().trim(),
                stderr = errBuf.toString().trim().ifBlank { "Command timed out after ${timeoutMs}ms" },
                exitCode = -1,
                status = GhostExecutionStatus.TIMEOUT
            )
        }

        joinQuietly(outThread, STREAM_JOIN_MS)
        joinQuietly(errThread, STREAM_JOIN_MS)

        val finalExit = exitCode
            ?: return GhostShellResult(
                command = command,
                stdout = outBuf.toString().trim(),
                stderr = errBuf.toString().trim().ifBlank { "Process exited with unknown status" },
                exitCode = -1,
                status = GhostExecutionStatus.PROCESS_STATE_UNKNOWN
            )

        val stderr = errBuf.toString().trim()
        val status = when {
            finalExit == 0 -> GhostExecutionStatus.SUCCESS
            stderr.contains("permission denied", ignoreCase = true) ||
                stderr.contains("SecurityException", ignoreCase = true) -> GhostExecutionStatus.PERMISSION_DENIED
            else -> GhostExecutionStatus.COMMAND_FAILED
        }
        return GhostShellResult(
            command = command,
            stdout = outBuf.toString().trim(),
            stderr = stderr,
            exitCode = finalExit,
            status = status
        )
    }

    /**
     * Evaluates a shell `grep` pipeline exit code:
     * exit 0 = matches found, exit 1 = no matches (benign empty result, NOT a failure).
     */
    fun isBenignGrepNoMatch(command: String, result: GhostShellResult): Boolean =
        command.contains("| grep") && result.exitCode == 1 && result.status == GhostExecutionStatus.COMMAND_FAILED &&
            result.stderr.isBlank()

    private fun isProcessNotExitedError(e: Throwable): Boolean {
        val msg = "${e.message.orEmpty()} ${e.cause?.message.orEmpty()}"
        return msg.contains("hasn't exited", ignoreCase = true) ||
            msg.contains("not exited", ignoreCase = true) ||
            msg.contains("still running", ignoreCase = true)
    }

    private fun joinQuietly(thread: Thread, timeoutMs: Long) {
        try {
            thread.join(timeoutMs)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }
}
