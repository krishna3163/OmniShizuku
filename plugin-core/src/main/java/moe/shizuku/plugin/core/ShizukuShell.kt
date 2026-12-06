package moe.shizuku.plugin.core

import android.content.pm.PackageManager
import android.util.Log
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Shared privileged shell and Shizuku binder helpers for standalone OmniShizuku plugin APKs.
 */
object ShizukuShell {

    private const val TAG = "OmniPluginShell"
    private const val TIMEOUT_SECONDS = 15L
    private val outputExecutor = Executors.newCachedThreadPool { task ->
        Thread(task, "PluginShizukuShell").apply { isDaemon = true }
    }

    fun isReady(): Boolean {
        if (!Shizuku.pingBinder()) return false
        return runCatching {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    fun run(cmd: String): String? {
        val process = newProcess(cmd) ?: return null
        val future = outputExecutor.submit<String> {
            val out = process.inputStream.bufferedReader().use { it.readText() }
            val err = process.errorStream.bufferedReader().use { it.readText() }
            if (out.isNotEmpty()) out else err
        }

        return try {
            val res = future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            val exitCode = runCatching {
                process.waitFor(2, TimeUnit.SECONDS)
                process.exitValue()
            }.getOrDefault(0)
            if (exitCode == 0 && res.trim().isEmpty()) "" else res.trim().ifEmpty { if (exitCode == 0) "" else null }
        } catch (e: TimeoutException) {
            Log.w(TAG, "Timed out running command: $cmd")
            null
        } catch (e: Exception) {
            Log.w(TAG, "Command failed: $cmd", e)
            null
        } finally {
            future.cancel(true)
            process.destroy()
            process.destroyForcibly()
        }
    }

    fun newProcess(cmd: String): Process? {
        if (!Shizuku.pingBinder()) return null
        return runCatching {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }
            method.invoke(null, arrayOf("sh", "-c", cmd), null, null) as? Process
        }.getOrElse { err ->
            Log.w(TAG, "Could not spawn shell process: $cmd", err)
            null
        }
    }
}
