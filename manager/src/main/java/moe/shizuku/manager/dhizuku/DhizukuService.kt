package moe.shizuku.manager.dhizuku

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Binder
import android.os.Build
import android.os.Process
import android.os.SystemProperties
import android.provider.Settings
import android.util.Log
import moe.shizuku.manager.utils.EnvironmentUtils

class DhizukuService(private val context: Context) : IDhizukuService.Stub() {

    companion object {
        private const val TAG = "DhizukuService"
        private const val COMMAND_TIMEOUT_SECONDS = 15L
        private val ALLOWED_COMMAND_PREFIXES = listOf("pm ", "am ", "settings ", "cmd ", "dpm ", "svc ")
        private val FORBIDDEN_SHELL_TOKENS = Regex("[;&|`\n\r><]|\\$\\(")
    }

    private fun enforceCallerAuthorized() {
        val callingUid = Binder.getCallingUid()
        val appUid = context.applicationInfo.uid
        if (callingUid != Process.myUid() &&
            callingUid != appUid &&
            !DhizukuAuthManager.isGranted(context, callingUid)
        ) {
            throw SecurityException("Unauthorized caller UID $callingUid")
        }
    }

    override fun runCommand(command: String?) {
        enforceCallerAuthorized()
        val cmd = command?.trim()?.takeIf { it.isNotEmpty() && '\u0000' !in it } ?: return
        if (ALLOWED_COMMAND_PREFIXES.none { cmd.startsWith(it) } || FORBIDDEN_SHELL_TOKENS.containsMatchIn(cmd)) {
            Log.w(TAG, "Rejected disallowed Dhizuku command (length=${cmd.length})")
            throw SecurityException("Disallowed Dhizuku command")
        }
        try {
            Log.d(TAG, "Executing privileged Dhizuku command (length=${cmd.length})")
            execShellAndDrain(cmd, joinTimeoutMs = 5000L)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to execute command", e)
        }
    }

    private fun execShellAndDrain(cmd: String, joinTimeoutMs: Long): Int {
        val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", cmd))
        try {
            runCatching { process.outputStream.close() }
            val stdoutThread = Thread { drainStream(process.inputStream) }.apply { isDaemon = true }
            val stderrThread = Thread { drainStream(process.errorStream) }.apply { isDaemon = true }
            stdoutThread.start()
            stderrThread.start()
            val finished = process.waitFor(COMMAND_TIMEOUT_SECONDS, java.util.concurrent.TimeUnit.SECONDS)
            if (!finished) {
                Log.w(TAG, "Command timed out after ${COMMAND_TIMEOUT_SECONDS}s")
                process.destroyForcibly()
                return -1
            }
            stdoutThread.join(joinTimeoutMs)
            stderrThread.join(joinTimeoutMs)
            return process.exitValue()
        } finally {
            if (process.isAlive) {
                runCatching { process.destroyForcibly() }
            }
        }
    }

    private fun drainStream(stream: java.io.InputStream) {
        runCatching {
            stream.use { input ->
                val buffer = ByteArray(4096)
                while (input.read(buffer) != -1) {
                    // discard output without allocating full byte arrays
                }
            }
        }
    }

    override fun enableAdb(): Boolean {
        enforceCallerAuthorized()
        return try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admins = dpm.activeAdmins
            if (admins.isNullOrEmpty()) {
                Log.e(TAG, "No active device admins found")
                return false
            }

            // Find the owner admin component (Device Owner or Profile Owner)
            val ownerAdmin = admins.firstOrNull { admin ->
                try {
                    dpm.isDeviceOwnerApp(admin.packageName) || dpm.isProfileOwnerApp(admin.packageName)
                } catch (e: Exception) {
                    false
                }
            }

            if (ownerAdmin == null) {
                Log.e(TAG, "No device/profile owner admin found among active admins: ${admins.map { it.flattenToString() }}")
                return false
            }

            Log.d(TAG, "Device owner admin: ${ownerAdmin.flattenToString()}")

            // Enable ADB
            dpm.setGlobalSetting(ownerAdmin, Settings.Global.ADB_ENABLED, "1")
            Log.d(TAG, "ADB enabled via DPM")

            // On Android 11+, enable wireless debugging
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    dpm.setGlobalSetting(ownerAdmin, "adb_wifi_enabled", "1")
                    Log.d(TAG, "Wireless ADB enabled via DPM")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to enable wireless ADB: ${e.message}")
                }
            }

            true
        } catch (e: Exception) {
            Log.e(TAG, "enableAdb failed", e)
            false
        }
    }

    override fun getAdbPort(): Int {
        enforceCallerAuthorized()
        return try {
            var port = SystemProperties.getInt("service.adb.tcp.port", -1)
            if (port == -1) port = SystemProperties.getInt("persist.adb.tcp.port", -1)
            // Also check wireless debugging port on Android 11+
            if (port == -1 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    val wifiPort = Settings.Global.getInt(context.contentResolver, "adb_wifi_port", -1)
                    if (wifiPort > 0) port = wifiPort
                } catch (e: Exception) {
                    Log.d(TAG, "adb_wifi_port lookup failed", e)
                }
            }
            port
        } catch (e: Exception) {
            Log.e(TAG, "getAdbPort failed", e)
            -1
        }
    }

    override fun bindAdbTcp(port: Int): Boolean {
        enforceCallerAuthorized()
        return try {
            val targetPort = if (port in 1024..65535) port else 5555
            Log.d(TAG, "Binding ADB TCP on port $targetPort")
            val exitCode = runAdbTcpBindCommand(targetPort)
            val live = waitForAdbTcpPort(targetPort)
            Log.d(TAG, "ADB TCP bind command finished, exit code: $exitCode, live: $live")
            exitCode == 0 && live
        } catch (e: Exception) {
            Log.e(TAG, "bindAdbTcp failed", e)
            false
        }
    }

    private fun runAdbTcpBindCommand(port: Int): Int {
        val cmd = "setprop service.adb.tcp.port $port; setprop ctl.restart adbd || (stop adbd; start adbd)"
        return execShellAndDrain(cmd, joinTimeoutMs = 2000L)
    }

    private fun waitForAdbTcpPort(port: Int): Boolean {
        repeat(10) {
            if (EnvironmentUtils.isAdbPortLive(port)) return true
            try {
                Thread.sleep(500)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            }
        }
        return false
    }
}
