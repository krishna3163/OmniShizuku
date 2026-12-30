package moe.shizuku.manager.utils

import android.util.Log
import rikka.shizuku.Shizuku
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

private const val TAG = "ShizukuShell"
private const val SHELL_COMMAND_TIMEOUT_SECONDS = 15L
private val shellOutputExecutor = Executors.newCachedThreadPool { task ->
    Thread(task, "ShizukuShellOutput").apply { isDaemon = true }
}

data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) {
    val isSuccess: Boolean get() = exitCode == 0
    val combinedOutput: String get() = stdout.ifBlank { stderr }
}

/**
 * Runs [cmd] as shell through Shizuku and returns structured stdout/stderr/exitCode,
 * or null if Shizuku binder is down / timed out / refused.
 */
fun runShellResult(
    cmd: String,
    timeoutMs: Long = SHELL_COMMAND_TIMEOUT_SECONDS * 1000L
): ShellResult? {
    val process = newShellProcess(cmd) ?: return null
    val effectiveTimeoutMs = timeoutMs.coerceAtLeast(1L)
    val future = shellOutputExecutor.submit<Pair<String, String>> {
        val out = process.inputStream.bufferedReader().use { it.readText() }
        val err = process.errorStream.bufferedReader().use { it.readText() }
        out to err
    }

    return try {
        val (out, err) = future.get(effectiveTimeoutMs, TimeUnit.MILLISECONDS)
        val exitCode = try {
            if (process.waitFor(minOf(2000L, effectiveTimeoutMs), TimeUnit.MILLISECONDS)) process.exitValue() else -1
        } catch (_: Exception) { -1 }
        ShellResult(exitCode = exitCode, stdout = out.trim(), stderr = err.trim())
    } catch (e: TimeoutException) {
        Log.w(TAG, "Timed out waiting for shell command: $cmd")
        null
    } catch (e: ExecutionException) {
        Log.w(TAG, "Shell command via Shizuku failed: $cmd", e.cause ?: e)
        null
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt()
        Log.w(TAG, "Shell command via Shizuku failed: $cmd", e)
        null
    } finally {
        future.cancel(true)
        runCatching { process.destroy() }
        runCatching { process.destroyForcibly() }
    }
}

/**
 * Runs [cmd] as shell through Shizuku and returns stdout on exit code 0, or null when it
 * failed (non-zero exit, server down, permission denied, or timed out).
 */
fun runShellCommand(cmd: String): String? {
    val result = runShellResult(cmd) ?: return null
    return if (result.isSuccess) {
        result.stdout
    } else {
        Log.w(TAG, "Shell command exited ${result.exitCode}: $cmd -> ${result.stderr}")
        null
    }
}

/**
 * Starts [cmd] as shell through Shizuku and hands the process back without waiting for it.
 *
 * The other one reads the output to the end, which is what almost every command here wants and
 * is exactly wrong for `logcat`: it never ends. The caller reads the stream itself and kills the
 * process when it has seen enough.
 *
 * Null when there is nothing to start it with - no server, or the call refused - so a caller can
 * say so rather than sitting in front of a stream that will never produce anything.
 */
fun newShellProcess(cmd: String): Process? {
    if (!Shizuku.pingBinder()) return null

    return try {
        // Shizuku#newProcess is private, reach it through reflection.
        val newProcess = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        ).apply { isAccessible = true }

        newProcess.invoke(null, arrayOf("sh", "-c", cmd), null, null) as? Process
    } catch (e: Throwable) {
        Log.w(TAG, "Could not start a shell process via Shizuku: $cmd", e)
        null
    }
}
