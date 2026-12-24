package moe.shizuku.manager.debloater

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.ApplicationInfo
import android.content.pm.IPackageInstaller
import android.content.pm.IPackageManager
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.Parcel
import android.util.Log
import moe.shizuku.manager.utils.PackageNameValidator
import moe.shizuku.manager.utils.UserHandleCompat
import moe.shizuku.manager.utils.runShellResult
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Canta-style package uninstall / reinstall engine backed by privileged [IPackageInstaller]
 * calls through [ShizukuBinderWrapper], with structured fallback to `pm` shell commands.
 *
 * Why this replaces raw `pm uninstall`:
 * - On updated system apps, a single `pm uninstall --user` only removes the update and leaves
 *   the factory APK installed. Using `DELETE_SYSTEM_APP` twice removes the update first and
 *   then uninstalls the factory version for the current user.
 * - Direct `IPackageInstaller` IPC returns exact [PackageInstaller] status codes and messages
 *   without spawning a shell or discarding stderr.
 */
object CantaPackageOperations {

    private const val TAG = "CantaPackageOps"

    private const val DELETE_SYSTEM_APP = 0x00000004
    private const val INSTALL_ALL_WHITELIST_RESTRICTED_PERMISSIONS = 0x00400000
    private const val RESULT_TIMEOUT_MS = 30_000L
    private const val STATUS_NO_RESULT = -100
    private const val INSTALLER_PACKAGE = "com.android.shell"

    data class OpResult(
        val packageName: String,
        val success: Boolean,
        val status: Int = STATUS_NO_RESULT,
        val message: String = ""
    )

    /**
     * In-process [IntentSender] that receives `PackageInstaller` callbacks without registering
     * a `BroadcastReceiver`.
     */
    private class LocalIntentSender : Binder() {
        private companion object {
            const val DESCRIPTOR = "android.content.IIntentSender"
        }

        private val result = CompletableFuture<Intent>()

        val intentSender: IntentSender by lazy {
            val stubClass = Class.forName("$DESCRIPTOR\$Stub")
            val target = stubClass.getMethod("asInterface", IBinder::class.java).invoke(null, this)
            IntentSender::class.java
                .getConstructor(Class.forName(DESCRIPTOR))
                .newInstance(target)
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code != FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
            data.enforceInterface(DESCRIPTOR)
            data.readInt() // result code, unused by PackageInstaller
            if (data.readInt() != 0) {
                result.complete(Intent.CREATOR.createFromParcel(data))
            }
            return true
        }

        fun await(timeoutMs: Long): Intent? = try {
            result.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            null
        }
    }

    private fun privilegedPackageManager(): IPackageManager {
        val rawBinder = SystemServiceHelper.getSystemService("package")
        return IPackageManager.Stub.asInterface(ShizukuBinderWrapper(rawBinder))
    }

    private fun privilegedInstaller(): IPackageInstaller {
        val rawInstaller = privilegedPackageManager().packageInstaller.asBinder()
        return IPackageInstaller.Stub.asInterface(ShizukuBinderWrapper(rawInstaller))
    }

    private fun createPackageInstaller(userId: Int): PackageInstaller {
        val installer = privilegedInstaller()
        return if (Build.VERSION.SDK_INT > Build.VERSION_CODES.R) {
            PackageInstaller::class.java
                .getConstructor(
                    IPackageInstaller::class.java,
                    String::class.java,
                    String::class.java,
                    Int::class.javaPrimitiveType
                )
                .newInstance(installer, INSTALLER_PACKAGE, null, userId)
        } else {
            PackageInstaller::class.java
                .getConstructor(
                    IPackageInstaller::class.java,
                    String::class.java,
                    Int::class.javaPrimitiveType
                )
                .newInstance(installer, INSTALLER_PACKAGE, userId)
        }
    }

    private fun getPackageInfoSafe(pm: PackageManager, packageName: String): PackageInfo? = runCatching {
        @Suppress("DEPRECATION")
        val flags = PackageManager.MATCH_UNINSTALLED_PACKAGES
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(packageName, flags)
        }
    }.getOrNull()

    private fun isInstalledForUser(pm: PackageManager, packageName: String): Boolean {
        val ai = getPackageInfoSafe(pm, packageName)?.applicationInfo ?: return false
        return (ai.flags and ApplicationInfo.FLAG_INSTALLED) != 0
    }

    private fun isSystemApp(ai: ApplicationInfo): Boolean =
        (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0

    private fun canResetToFactory(ai: ApplicationInfo): Boolean =
        (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

    private fun invokeUninstall(
        installer: PackageInstaller,
        packageName: String,
        flags: Int,
        sender: IntentSender
    ) {
        PackageInstaller::class.java
            .getMethod(
                "uninstall",
                String::class.java,
                Int::class.javaPrimitiveType,
                IntentSender::class.java
            )
            .invoke(installer, packageName, flags, sender)
    }

    private fun awaitInstallerStatus(
        packageName: String,
        operation: (IntentSender) -> Unit
    ): OpResult? {
        val receiver = LocalIntentSender()
        operation(receiver.intentSender)
        val intent = receiver.await(RESULT_TIMEOUT_MS) ?: return null
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        if (status != PackageInstaller.STATUS_SUCCESS) {
            Log.w(TAG, "'$packageName': status=$status ($message)")
        }
        return OpResult(
            packageName = packageName,
            success = status == PackageInstaller.STATUS_SUCCESS,
            status = status,
            message = message
        )
    }

    /**
     * Uninstalls [packageName] for the current user using Canta's privileged `PackageInstaller`
     * pipeline, falling back to `pm uninstall` shell commands with captured output if IPC fails.
     */
    fun uninstall(
        context: Context,
        packageName: String,
        resetToFactory: Boolean = true
    ): OpResult {
        if (!PackageNameValidator.isValid(packageName)) {
            return OpResult(packageName, false, PackageInstaller.STATUS_FAILURE_INVALID, "Invalid package name")
        }
        if (!Shizuku.pingBinder()) {
            return OpResult(packageName, false, STATUS_NO_RESULT, "Shizuku is not running")
        }

        val pm = context.packageManager
        val userId = UserHandleCompat.myUserId()
        val appInfo = getPackageInfoSafe(pm, packageName)?.applicationInfo
        if (appInfo == null) {
            return uninstallViaShell(pm, packageName, userId, isSystem = true, resetToFactory = resetToFactory)
        }

        val systemApp = isSystemApp(appInfo) || canResetToFactory(appInfo)
        val flags = if (systemApp) DELETE_SYSTEM_APP else 0

        val ipcResult = try {
            val installer = createPackageInstaller(userId)
            Log.i(
                TAG,
                "Uninstalling '$packageName' via IPackageInstaller [system=$systemApp, updated=${canResetToFactory(appInfo)}, user=$userId]"
            )

            // Updated system apps need two calls: first removes update, second removes factory APK for user.
            if (resetToFactory && canResetToFactory(appInfo)) {
                val reset = awaitInstallerStatus(packageName) { sender ->
                    invokeUninstall(installer, packageName, flags, sender)
                }
                if (reset != null && !reset.success) {
                    Log.w(TAG, "Reset-to-factory for '$packageName' failed (${reset.message}); continuing")
                }
            }

            val callback = awaitInstallerStatus(packageName) { sender ->
                invokeUninstall(installer, packageName, flags, sender)
            }

            if (callback != null && !callback.success) {
                callback
            } else {
                val stillInstalled = isInstalledForUser(pm, packageName)
                if (!stillInstalled) {
                    OpResult(packageName, success = true, status = PackageInstaller.STATUS_SUCCESS)
                } else {
                    callback?.copy(
                        success = false,
                        status = PackageInstaller.STATUS_FAILURE,
                        message = callback.message.ifBlank {
                            "Installer reported success but package is still installed for user $userId"
                        }
                    ) ?: OpResult(packageName, false, STATUS_NO_RESULT, "No callback result")
                }
            }
        } catch (e: Exception) {
            val cause = (e as? InvocationTargetException)?.targetException ?: e
            Log.w(TAG, "IPackageInstaller uninstall failed for '$packageName', falling back to shell", cause)
            OpResult(packageName, false, STATUS_NO_RESULT, cause.message ?: cause.toString())
        }

        if (ipcResult.success) return ipcResult

        // Fallback to shell `pm uninstall` (with two-step reset for updated system apps)
        val shellResult = uninstallViaShell(pm, packageName, userId, systemApp, resetToFactory)
        return if (shellResult.success) {
            shellResult
        } else {
            // Preserve the more informative failure message
            val combined = shellResult.message.ifBlank { ipcResult.message }
            shellResult.copy(message = combined)
        }
    }

    private fun uninstallViaShell(
        pm: PackageManager,
        packageName: String,
        userId: Int,
        isSystem: Boolean,
        resetToFactory: Boolean
    ): OpResult {
        if (resetToFactory && isSystem) {
            // First pass may remove an updated system app's update
            runShellResult("pm uninstall --user $userId $packageName")
            if (!isInstalledForUser(pm, packageName)) {
                return OpResult(packageName, true, PackageInstaller.STATUS_SUCCESS, "Success")
            }
        }

        val commands = listOf(
            "pm uninstall --user $userId $packageName",
            "pm uninstall -k --user $userId $packageName"
        )
        var lastError = ""
        for (cmd in commands) {
            val res = runShellResult(cmd) ?: continue
            val output = res.combinedOutput
            if (res.isSuccess && output.contains("Success", ignoreCase = true)) {
                return OpResult(packageName, true, PackageInstaller.STATUS_SUCCESS, output)
            }
            if (!isInstalledForUser(pm, packageName)) {
                return OpResult(packageName, true, PackageInstaller.STATUS_SUCCESS, output)
            }
            if (output.isNotBlank()) lastError = output
        }

        return OpResult(
            packageName = packageName,
            success = false,
            status = PackageInstaller.STATUS_FAILURE,
            message = lastError.ifBlank { "pm uninstall failed for user $userId" }
        )
    }

    /**
     * Reinstalls/restores [packageName] for the current user using Canta's privileged
     * `IPackageInstaller.installExistingPackage` call, falling back to `pm install-existing`.
     */
    fun reinstall(context: Context, packageName: String): OpResult {
        if (!PackageNameValidator.isValid(packageName)) {
            return OpResult(packageName, false, PackageInstaller.STATUS_FAILURE_INVALID, "Invalid package name")
        }
        if (!Shizuku.pingBinder()) {
            return OpResult(packageName, false, STATUS_NO_RESULT, "Shizuku is not running")
        }

        val pm = context.packageManager
        val userId = UserHandleCompat.myUserId()

        val ipcResult = try {
            val installer = privilegedInstaller()
            val callback = awaitInstallerStatus(packageName) { sender ->
                IPackageInstaller::class.java
                    .getMethod(
                        "installExistingPackage",
                        String::class.java,
                        Int::class.javaPrimitiveType,
                        Int::class.javaPrimitiveType,
                        IntentSender::class.java,
                        Int::class.javaPrimitiveType,
                        List::class.java
                    )
                    .invoke(
                        installer,
                        packageName,
                        INSTALL_ALL_WHITELIST_RESTRICTED_PERMISSIONS,
                        PackageManager.INSTALL_REASON_UNKNOWN,
                        sender,
                        userId,
                        null
                    )
            }
            if (callback != null && callback.success) {
                callback
            } else if (isInstalledForUser(pm, packageName)) {
                OpResult(packageName, true, PackageInstaller.STATUS_SUCCESS, "Installed")
            } else {
                callback ?: OpResult(packageName, false, STATUS_NO_RESULT, "No callback result")
            }
        } catch (e: Exception) {
            val cause = (e as? InvocationTargetException)?.targetException ?: e
            Log.w(TAG, "IPackageInstaller reinstall failed for '$packageName', falling back to shell", cause)
            OpResult(packageName, false, STATUS_NO_RESULT, cause.message ?: cause.toString())
        }

        if (ipcResult.success) return ipcResult

        val shellRes = runShellResult("pm install-existing --user $userId $packageName")
        val output = shellRes?.combinedOutput.orEmpty()
        if ((shellRes?.isSuccess == true && output.contains("installed", ignoreCase = true)) ||
            isInstalledForUser(pm, packageName)
        ) {
            return OpResult(packageName, true, PackageInstaller.STATUS_SUCCESS, output)
        }

        return OpResult(
            packageName = packageName,
            success = false,
            status = PackageInstaller.STATUS_FAILURE,
            message = output.ifBlank { ipcResult.message.ifBlank { "pm install-existing failed" } }
        )
    }
}
