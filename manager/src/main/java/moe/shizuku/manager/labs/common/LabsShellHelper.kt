package moe.shizuku.manager.labs.common

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit

/**
 * Shared bounded Shizuku shell runner for Labs modules.
 */
object LabsShellHelper {
    private const val DEFAULT_TIMEOUT_SECONDS = 10L

    data class ShellResult(val success: Boolean, val stdout: String)

    fun execShell(command: String, timeoutSeconds: Long = DEFAULT_TIMEOUT_SECONDS): ShellResult {
        if (!hasShizukuPermission()) return ShellResult(false, "")
        var process: Process? = null
        return runCatching {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            process = method.invoke(null, arrayOf("sh", "-c", command), null, null) as? Process
                ?: return ShellResult(false, "")
            val proc = process ?: return ShellResult(false, "")
            val stdout = proc.inputStream.bufferedReader().use { it.readText() }
            Thread { runCatching { proc.errorStream.use { it.copyTo(java.io.OutputStream.nullOutputStream()) } } }
                .apply { isDaemon = true; start() }
            val finished = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                ShellResult(false, stdout)
            } else {
                ShellResult(proc.exitValue() == 0, stdout)
            }
        }.getOrElse {
            process?.destroyForcibly()
            ShellResult(false, "")
        }
    }

    fun isShizukuAlive(): Boolean =
        runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasShizukuPermission(): Boolean = runCatching {
        Shizuku.pingBinder() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun runShizukuShell(command: String, timeoutSeconds: Long = DEFAULT_TIMEOUT_SECONDS): Boolean {
        if (!hasShizukuPermission()) return false
        var process: Process? = null
        return runCatching {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            process = method.invoke(null, arrayOf("sh", "-c", command), null, null) as? Process
                ?: return false
            val proc = process ?: return false
            // Drain streams on daemon threads so output never blocks the child process.
            Thread { runCatching { proc.inputStream.use { it.copyTo(java.io.OutputStream.nullOutputStream()) } } }
                .apply { isDaemon = true; start() }
            Thread { runCatching { proc.errorStream.use { it.copyTo(java.io.OutputStream.nullOutputStream()) } } }
                .apply { isDaemon = true; start() }
            val finished = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                false
            } else {
                proc.exitValue() == 0
            }
        }.getOrDefault(false).also {
            runCatching { process?.destroyForcibly() }
        }
    }
}
