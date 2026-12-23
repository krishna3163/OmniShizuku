package moe.shizuku.manager.module

import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Manages shell-accessible per-plugin runtime staging under [AxBridgeProtocol.RUNTIME_STAGING_ROOT].
 *
 * Shizuku's remote shell runs as `uid 2000` (`com.android.shell`) and cannot read or `chdir()`
 * into private app storage (`/data/user/0/<app>/files/adb_modules/<id>`, `error=13`).
 * Staging streams a POSIX ustar tar archive from the app process directly into the remote
 * shell's stdin (`tar -xf - -C "$TMP"`), then applies minimal permissions and performs an
 * atomic directory swap into `/data/local/tmp/omnishizuku_ax_runtime/<id>`.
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
            appendLine("TMP=${AxBridgeProtocol.shellQuote(tmpPath)}")
            appendLine("DST=${AxBridgeProtocol.shellQuote(targetPath)}")
            appendLine("BAK=${AxBridgeProtocol.shellQuote(backupPath)}")
            appendLine("mkdir -p \"\$ROOT\"")
            appendLine("chmod 0755 \"\$ROOT\"")
            appendLine("rm -rf \"\$TMP\"")
            appendLine("mkdir -p \"\$TMP\"")
            appendLine("tar -xf - -C \"\$TMP\"")
            // Minimal permissions: dirs 0755, files 0644, scripts and bin/ executables 0755
            appendLine("find \"\$TMP\" -type d -exec chmod 0755 {} + 2>/dev/null || true")
            appendLine("find \"\$TMP\" -type f -exec chmod 0644 {} + 2>/dev/null || true")
            appendLine("find \"\$TMP\" -type f -name '*.sh' -exec chmod 0755 {} + 2>/dev/null || true")
            appendLine("[ -d \"\$TMP/system/bin\" ] && find \"\$TMP/system/bin\" -type f -exec chmod 0755 {} + 2>/dev/null || true")
            appendLine("[ -d \"\$TMP/system/xbin\" ] && find \"\$TMP/system/xbin\" -type f -exec chmod 0755 {} + 2>/dev/null || true")
            appendLine("[ -d \"\$TMP/bin\" ] && find \"\$TMP/bin\" -type f -exec chmod 0755 {} + 2>/dev/null || true")
            appendLine("[ -d \"\$TMP/xbin\" ] && find \"\$TMP/xbin\" -type f -exec chmod 0755 {} + 2>/dev/null || true")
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

        val exitCode = runShellCommandWithStdin(binder, script, 30L) { out ->
            writeDirectoryAsTar(sourceDir, out)
        }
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

    private fun runShellCommand(binder: android.os.IBinder, script: String, timeoutSeconds: Long): Int =
        runShellCommandWithStdin(binder, script, timeoutSeconds, stdinWriter = null)

    private fun runShellCommandWithStdin(
        binder: android.os.IBinder,
        script: String,
        timeoutSeconds: Long,
        stdinWriter: ((OutputStream) -> Unit)?
    ): Int {
        return runCatching {
            val service = IShizukuService.Stub.asInterface(binder)
            val remote = service.newProcess(
                arrayOf("sh", "-c", script),
                null,
                AxBridgeProtocol.SAFE_PROCESS_CWD
            )
            // Drain stdout/stderr with a fixed buffer so pipe buffers never deadlock or SIGPIPE the remote process.
            val drainPfd: (android.os.ParcelFileDescriptor) -> Unit = { pfd ->
                runCatching {
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                        val buf = ByteArray(4096)
                        while (input.read(buf) >= 0) { /* discard */ }
                    }
                }
            }
            val stdoutThread = Thread { drainPfd(remote.inputStream) }.apply { isDaemon = true; start() }
            val stderrThread = Thread { drainPfd(remote.errorStream) }.apply { isDaemon = true; start() }
            runCatching {
                android.os.ParcelFileDescriptor.AutoCloseOutputStream(remote.outputStream).use { rawOut ->
                    if (stdinWriter != null) {
                        BufferedOutputStream(rawOut, 16 * 1024).use { bufOut ->
                            stdinWriter(bufOut)
                            bufOut.flush()
                        }
                    }
                }
            }
            stdoutThread.join(1_000L)
            stderrThread.join(1_000L)
            val finished = remote.waitForTimeout(timeoutSeconds, TimeUnit.SECONDS.name)
            if (!finished) {
                runCatching { remote.destroy() }
                AxBridgeProtocol.EXIT_TIMEOUT
            } else {
                runCatching { remote.exitValue() }.getOrDefault(-1)
            }
        }.getOrDefault(-1)
    }

    /**
     * Writes regular files and directories under [rootDir] as a POSIX ustar tar stream,
     * avoiding cross-UID reads from `/data/user/0/...` by `com.android.shell`.
     */
    internal fun writeDirectoryAsTar(rootDir: File, output: OutputStream) {
        val canonicalRoot = rootDir.canonicalFile
        val rootPath = canonicalRoot.path
        val entries = mutableListOf<File>()

        fun collect(dir: File) {
            val children = dir.listFiles()?.sortedBy { it.name } ?: return
            for (child in children) {
                val canonicalChild = child.canonicalFile
                if (canonicalChild.path != rootPath && !canonicalChild.path.startsWith("$rootPath${File.separator}")) {
                    continue
                }
                if (canonicalChild.isDirectory) {
                    entries.add(canonicalChild)
                    collect(canonicalChild)
                } else if (canonicalChild.isFile) {
                    entries.add(canonicalChild)
                }
            }
        }

        collect(canonicalRoot)

        val copyBuf = ByteArray(16 * 1024)
        for (entry in entries) {
            val rel = entry.path.removePrefix(rootPath).removePrefix(File.separator).replace(File.separatorChar, '/')
            if (rel.isEmpty() || rel.contains("..")) continue
            val isDir = entry.isDirectory
            val tarName = if (isDir) "$rel/" else rel
            val size = if (isDir) 0L else entry.length()
            val mode = when {
                isDir -> 0b111_101_101 // 0755
                rel.endsWith(".sh") || rel.startsWith("bin/") || rel.startsWith("xbin/") || rel.startsWith("system/bin/") || rel.startsWith("system/xbin/") -> 0b111_101_101
                else -> 0b110_100_100 // 0644
            }
            val header = buildUstarHeader(tarName, size, mode, isDir, entry.lastModified() / 1000L)
            output.write(header)
            if (!isDir && size > 0L) {
                entry.inputStream().use { input ->
                    var remaining = size
                    while (remaining > 0L) {
                        val toRead = minOf(remaining, copyBuf.size.toLong()).toInt()
                        val read = input.read(copyBuf, 0, toRead)
                        if (read <= 0) break
                        output.write(copyBuf, 0, read)
                        remaining -= read
                    }
                }
                val padding = ((512L - (size % 512L)) % 512L).toInt()
                if (padding > 0) {
                    output.write(ByteArray(padding))
                }
            }
        }
        // Two 512-byte zero blocks terminate a tar archive.
        output.write(ByteArray(1024))
    }

    private fun buildUstarHeader(name: String, size: Long, mode: Int, isDir: Boolean, mtimeSec: Long): ByteArray {
        val header = ByteArray(512)
        val fullNameBytes = name.toByteArray(StandardCharsets.UTF_8)
        if (fullNameBytes.size <= 100) {
            System.arraycopy(fullNameBytes, 0, header, 0, fullNameBytes.size)
        } else {
            val splitAt = name.lastIndexOf('/')
            val prefixBytes = if (splitAt > 0) name.substring(0, splitAt).toByteArray(StandardCharsets.UTF_8) else ByteArray(0)
            val baseBytes = if (splitAt > 0) name.substring(splitAt + 1).toByteArray(StandardCharsets.UTF_8) else fullNameBytes
            System.arraycopy(baseBytes, 0, header, 0, minOf(baseBytes.size, 100))
            System.arraycopy(prefixBytes, 0, header, 345, minOf(prefixBytes.size, 155))
        }
        writeOctal(header, 100, 8, mode.toLong())
        writeOctal(header, 108, 8, 2000L) // uid (shell)
        writeOctal(header, 116, 8, 2000L) // gid (shell)
        writeOctal(header, 124, 12, size)
        writeOctal(header, 136, 12, mtimeSec.coerceAtLeast(0L))
        header.fill(' '.code.toByte(), 148, 156) // checksum placeholder
        header[156] = if (isDir) '5'.code.toByte() else '0'.code.toByte()
        System.arraycopy("ustar".toByteArray(StandardCharsets.US_ASCII), 0, header, 257, 5)
        header[262] = 0
        header[263] = '0'.code.toByte()
        header[264] = '0'.code.toByte()

        var sum = 0L
        for (b in header) sum += (b.toInt() and 0xFF)
        val checksum = "%06o".format(sum).toByteArray(StandardCharsets.US_ASCII)
        System.arraycopy(checksum, 0, header, 148, checksum.size)
        header[154] = 0
        header[155] = ' '.code.toByte()
        return header
    }

    private fun writeOctal(header: ByteArray, offset: Int, length: Int, value: Long) {
        val formatted = "%0${length - 1}o".format(value.coerceAtLeast(0L)).toByteArray(StandardCharsets.US_ASCII)
        System.arraycopy(formatted, 0, header, offset, minOf(formatted.size, length - 1))
        header[offset + length - 1] = 0
    }
}
