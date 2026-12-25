package af.shizuku.manager.database

import java.io.OutputStream
import rikka.shizuku.Shizuku
import timber.log.Timber

/** Result of a privileged command run through [ShizukuProcessUtils.runPrivilegedCapture]. */
data class ShizukuCaptureResult(val exitCode: Int, val stdout: String, val stderr: String)

/**
 * Shared helper for running commands through `Shizuku.newProcess` and capturing their output.
 * Extracted from the copy-pasted drain logic that used to live separately in
 * `RootCompatHelper` (executePrivileged/streamToPrivilegedFile/runPrivilegedCapture) and
 * `ScriptSnippetManager.run`.
 */
object ShizukuProcessUtils {

    private const val MAX_CAPTURE_BYTES = 1024 * 1024 // 1 MiB cap per stream

    private fun readBounded(stream: java.io.InputStream, target: StringBuffer) {
        val buf = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var captured = 0
        var truncated = false
        stream.use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                val remaining = MAX_CAPTURE_BYTES - captured
                if (remaining > 0) {
                    val toWrite = minOf(read, remaining)
                    out.write(buf, 0, toWrite)
                    captured += toWrite
                    if (toWrite < read) truncated = true
                } else {
                    truncated = true
                }
            }
        }
        target.append(out.toString(Charsets.UTF_8.name()))
        if (truncated) target.append("\n[output truncated]")
    }

    /**
     * Runs [cmd] via Shizuku's privileged process API, draining stdout/stderr on background
     * threads so a full pipe buffer can't hang the child. If [writeStdin] is given it's invoked
     * with the process's stdin before waiting (the lambda must close it, e.g. via `.use { }`, so
     * the child sees EOF); otherwise stdin is closed immediately. [joinTimeoutMs] bounds how long
     * we wait for the drain threads once the process exits.
     */
    fun runPrivilegedCapture(
        cmd: Array<String>,
        joinTimeoutMs: Long = 1500,
        writeStdin: ((OutputStream) -> Unit)? = null
    ): ShizukuCaptureResult {
        if (!Shizuku.pingBinder()) {
            return ShizukuCaptureResult(-1, "", "Shizuku binder not available")
        }
        return try {
            val process = Shizuku.newProcess(cmd, null, null)
            // StringBuffer (not StringBuilder) on purpose: the drain threads append() while the
            // caller thread may read toString() on the join-timeout path below. StringBuffer's
            // per-method synchronization makes that concurrent access safe (a torn read of a
            // StringBuilder can throw AIOOBE / return corrupt text); worst case here is a partial
            // but well-formed snapshot, which the "may be truncated" warning already covers.
            val out = StringBuffer()
            val err = StringBuffer()
            val outT = Thread {
                try {
                    readBounded(process.inputStream, out)
                } catch (e: Exception) {
                    Timber.v(e, "runPrivilegedCapture: stdout drain failed")
                }
            }.also { it.isDaemon = true }
            val errT = Thread {
                try {
                    readBounded(process.errorStream, err)
                } catch (e: Exception) {
                    Timber.v(e, "runPrivilegedCapture: stderr drain failed")
                }
            }.also { it.isDaemon = true }
            outT.start(); errT.start()
            if (writeStdin != null) {
                writeStdin(process.outputStream)
            } else {
                try { process.outputStream.close() } catch (_: Exception) {}
            }
            val exitCode = process.waitFor()
            outT.join(joinTimeoutMs); errT.join(joinTimeoutMs)
            if (outT.isAlive || errT.isAlive) {
                Timber.w("runPrivilegedCapture: drain thread still running after ${joinTimeoutMs}ms join timeout; output may be truncated")
            }
            ShizukuCaptureResult(exitCode, out.toString(), err.toString())
        } catch (e: Exception) {
            Timber.w(e, "runPrivilegedCapture failed")
            ShizukuCaptureResult(-1, "", e.message ?: e.javaClass.simpleName)
        }
    }
}
