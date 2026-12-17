package moe.shizuku.manager.module

import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Manages shell-accessible per-plugin runtime staging under [AxBridgeProtocol.RUNTIME_STAGING_ROOT].
 *
 * Shizuku's remote shell runs as `uid 2000` (`com.android.shell`) and cannot `chdir()` into or
 * reliably execute files inside `/data/user/0/<app>/files/adb_modules/<id>` (`error=13`).
 * Staging copies approved plugin files into `/data/local/tmp/omnishizuku_ax_runtime/<id>`
 * with strict ID checks, minimal permissions, atomic swap, and scoped cleanup.
 */
object AxPluginRuntimeStaging {

    fun stagedDirFor(pluginId: String): String {
        require(AxBridgeProtocol.isValidAxPluginId(pluginId)) {
            "Invalid plugin id for staging: $pluginId"
        }
        return "${AxBridgeProtocol.RUNTIME_STAGING_ROOT}/$pluginId"
    }

    /**
     * Stages a plugin directory into a shell-accessible runtime path if Shizuku is running.
     * Returns the staged path on success, or null if Shizuku is unavailable or staging failed.
     */
    fun stagePluginIfPossible(module: AdbModule): String? {
        if (!AxBridgeProtocol.isValidAxPluginId(module.id)) return null
        val binder = Shizuku.getBinder() ?: return null
        if (!Shizuku.pingBinder()) return null

        val sourceDir = module.directory.canonicalFile
        if (!sourceDir.isDirectory) return null

        val targetPath = stagedDirFor(module.id)
        val tmpPath = "${AxBridgeProtocol.RUNTIME_STAGING_ROOT}/.${module.id}.staging"
        val backupPath = "${AxBridgeProtocol.RUNTIME_STAGING_ROOT}/.${module.id}.bak"

        val script = buildString {
            appendLine("set -e")
            appendLine("ROOT=${AxBridgeProtocol.shellQuote(AxBridgeProtocol.RUNTIME_STAGING_ROOT)}")
            appendLine("SRC=${AxBridgeProtocol.shellQuote(sourceDir.absolutePath)}")
            appendLine("TMP=${AxBridgeProtocol.shellQuote(tmpPath)}")
            appendLine("DST=${AxBridgeProtocol.shellQuote(targetPath)}")
            appendLine("BAK=${AxBridgeProtocol.shellQuote(backupPath)}")
            appendLine("mkdir -p \"\$ROOT\"")
            appendLine("chmod 0755 \"\$ROOT\"")
            appendLine("rm -rf \"\$TMP\"")
            appendLine("cp -a \"\$SRC\" \"\$TMP\"")
            // Minimal permissions: dirs 0755, files 0644, scripts and bin/ executables 0755
            appendLine("find \"\$TMP\" -type d -exec chmod 0755 {} + 2>/dev/null || true")
            appendLine("find \"\$TMP\" -type f -exec chmod 0644 {} + 2>/dev/null || true")
            appendLine("find \"\$TMP\" -type f -name '*.sh' -exec chmod 0755 {} + 2>/dev/null || true")
            appendLine("[ -d \"\$TMP/system/bin\" ] && find \"\$TMP/system/bin\" -type f -exec chmod 0755 {} + 2>/dev/null || true")
            appendLine("[ -d \"\$TMP/bin\" ] && find \"\$TMP/bin\" -type f -exec chmod 0755 {} + 2>/dev/null || true")
            // Atomic swap with rollback
            appendLine("rm -rf \"\$BAK\"")
            appendLine("if [ -d \"\$DST\" ]; then mv \"\$DST\" \"\$BAK\"; fi")
            appendLine("if mv \"\$TMP\" \"\$DST\"; then")
            appendLine("  rm -rf \"\$BAK\"")
            appendLine("else")
            appendLine("  [ -d \"\$BAK\" ] && mv \"\$BAK\" \"\$DST\" || true")
            appendLine("  rm -rf \"\$TMP\"")
            appendLine("  exit 1")
            appendLine("fi")
        }

        val exitCode = runShellCommand(binder, script, 20L)
        return if (exitCode == 0) targetPath else null
    }

    /**
     * Stops any live processes carrying `AXERON_PLUGIN=<pluginId>` in `/proc/<pid>/environ`.
     * Uses SIGTERM first, waits briefly, then SIGKILL for remaining processes.
     */
    fun stopPluginProcesses(pluginId: String): Int {
        if (!AxBridgeProtocol.isValidAxPluginId(pluginId)) return -1
        val binder = Shizuku.getBinder() ?: return -1
        if (!Shizuku.pingBinder()) return -1

        val marker = "AXERON_PLUGIN=$pluginId"
        val script = buildString {
            appendLine("MARKER=${AxBridgeProtocol.shellQuote(marker)}")
            appendLine("MYPID=\$\$")
            appendLine("PIDS=\"\"")
            appendLine("for p in /proc/[0-9]*; do")
            appendLine("  pid=\"\${p#/proc/}\"")
            appendLine("  [ \"\$pid\" = \"\$MYPID\" ] && continue")
            appendLine("  if tr '\\0' '\\n' < \"\$p/environ\" 2>/dev/null | grep -Fxq \"\$MARKER\"; then")
            appendLine("    PIDS=\"\$PIDS \$pid\"")
            appendLine("  fi")
            appendLine("done")
            appendLine("if [ -n \"\$PIDS\" ]; then")
            appendLine("  kill -TERM \$PIDS 2>/dev/null || true")
            appendLine("  sleep 2")
            appendLine("  for pid in \$PIDS; do")
            appendLine("    kill -0 \"\$pid\" 2>/dev/null && kill -KILL \"\$pid\" 2>/dev/null || true")
            appendLine("  done")
            appendLine("fi")
        }
        return runShellCommand(binder, script, 10L)
    }

    /**
     * Removes only the specified plugin's staged runtime directory and stale temp directories.
     */
    fun cleanupPluginStaging(pluginId: String) {
        if (!AxBridgeProtocol.isValidAxPluginId(pluginId)) return
        val binder = Shizuku.getBinder() ?: return
        if (!Shizuku.pingBinder()) return

        val dst = stagedDirFor(pluginId)
        val tmp = "${AxBridgeProtocol.RUNTIME_STAGING_ROOT}/.$pluginId.staging"
        val bak = "${AxBridgeProtocol.RUNTIME_STAGING_ROOT}/.$pluginId.bak"
        val script = "rm -rf ${AxBridgeProtocol.shellQuote(dst)} ${AxBridgeProtocol.shellQuote(tmp)} ${AxBridgeProtocol.shellQuote(bak)}"
        runShellCommand(binder, script, 10L)
    }

    private fun runShellCommand(binder: android.os.IBinder, script: String, timeoutSeconds: Long): Int {
        return runCatching {
            val service = IShizukuService.Stub.asInterface(binder)
            val remote = service.newProcess(
                arrayOf("sh", "-c", script),
                null,
                AxBridgeProtocol.SAFE_PROCESS_CWD
            )
            runCatching { android.os.ParcelFileDescriptor.AutoCloseOutputStream(remote.outputStream).close() }
            runCatching { remote.inputStream.close() }
            runCatching { remote.errorStream.close() }
            val finished = remote.waitForTimeout(timeoutSeconds, TimeUnit.SECONDS.name)
            if (!finished) {
                runCatching { remote.destroy() }
                AxBridgeProtocol.EXIT_TIMEOUT
            } else {
                runCatching { remote.exitValue() }.getOrDefault(-1)
            }
        }.getOrDefault(-1)
    }
}
