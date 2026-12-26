package moe.shizuku.manager.install.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.dhizuku.DhizukuAuthManager
import moe.shizuku.manager.ai.diagnostics.DiagnosticModule
import moe.shizuku.manager.ai.diagnostics.OmniErrorCollector
import moe.shizuku.manager.files.PrivilegedFiles
import moe.shizuku.manager.install.AppInstall
import moe.shizuku.manager.module.StoreHistoryStore
import moe.shizuku.manager.module.update.AppUpdateInstaller
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.runShellCommand
import java.io.File

data class BackendAvailability(
    val backend: InstallBackendMode,
    val available: Boolean,
    val reason: String
)

data class InstallExecutionResult(
    val success: Boolean,
    val reason: InstallFailureReason,
    val message: String,
    val logs: String,
    val backendUsed: InstallBackendMode,
    val durationMs: Long
)

data class AdbVerificationStatus(
    val supported: Boolean,
    val enabled: Boolean?,
    val capabilityNote: String
)

object InstallExecutionEngine {

    fun probeBackends(context: Context): List<BackendAvailability> {
        val shizukuOk = ShizukuStateMachine.isRunning()
        val rootOk = runCatching { Shell.getShell().isRoot }.getOrDefault(false)
        val dhizukuOk = runCatching {
            DhizukuAuthManager.isGranted(context, android.os.Process.myUid()) &&
                moe.shizuku.manager.deviceowner.DeviceOwnerManager.getDelegatedScopes(context, context.packageName).isNotEmpty()
        }.getOrDefault(false)
        val lsposedOk = detectLsposedBridge()
        val canRequestUnknown = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

        return listOf(
            BackendAvailability(
                InstallBackendMode.STANDARD,
                canRequestUnknown,
                if (canRequestUnknown) "Ready (PackageInstaller session)" else "Grant 'Install unknown apps' in Android Settings"
            ),
            BackendAvailability(
                InstallBackendMode.SHIZUKU,
                shizukuOk,
                if (shizukuOk) "Shizuku binder active" else "Start & authorize Shizuku first"
            ),
            BackendAvailability(
                InstallBackendMode.ROOT,
                rootOk,
                if (rootOk) "Root shell active" else "Root access not granted or device unrooted"
            ),
            BackendAvailability(
                InstallBackendMode.DHIZUKU,
                dhizukuOk,
                if (dhizukuOk) "Device Owner session available" else "Dhizuku/Device Owner authorization required"
            ),
            BackendAvailability(
                InstallBackendMode.LSPOSED,
                lsposedOk && (shizukuOk || rootOk),
                if (lsposedOk) "LSPosed framework detected" else "LSPosed extension bridge not detected on device"
            ),
            BackendAvailability(
                InstallBackendMode.CUSTOM,
                shizukuOk || rootOk,
                if (shizukuOk || rootOk) "Privileged shell ready for custom template" else "Requires Shizuku or Root"
            ),
            BackendAvailability(
                InstallBackendMode.NO_PRIVILEGE,
                true,
                "Always available; never requests elevated privileges"
            )
        )
    }

    private fun detectLsposedBridge(): Boolean =
        listOf("/data/adb/lspd", "/data/adb/modules/zygisk_lsposed", "/data/adb/modules/riru_lsposed")
            .any { File(it).exists() }

    suspend fun probeDeviceUsers(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val base = mutableListOf("current" to "Current User", "all" to "All Users")
        val raw = runShellCommand("pm list users") ?: return@withContext base
        val regex = Regex("UserInfo\\{(\\d+):([^:}]+):")
        regex.findAll(raw).forEach { match ->
            val id = match.groupValues[1]
            val name = match.groupValues[2].trim()
            if (base.none { it.first == id }) {
                base += id to "$name (User $id)"
            }
        }
        base
    }

    fun canInstallUnknownApps(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    suspend fun probeAdbVerification(context: Context): AdbVerificationStatus = withContext(Dispatchers.IO) {
        val raw = runCatching {
            Settings.Global.getInt(context.contentResolver, "verifier_verify_adb_installs", -1)
        }.getOrDefault(-1)
        val hasShellPriv = ShizukuStateMachine.isRunning() || runCatching { Shell.getShell().isRoot }.getOrDefault(false)
        val hasWriteSecure = context.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        AdbVerificationStatus(
            supported = hasShellPriv || hasWriteSecure,
            enabled = when (raw) {
                0 -> false
                1 -> true
                else -> null
            },
            capabilityNote = when {
                hasWriteSecure -> "Controllable via WRITE_SECURE_SETTINGS (separate from Play Protect / Unknown Sources)."
                hasShellPriv -> "Controllable via authorized Shizuku/Root shell (`verifier_verify_adb_installs` only; separate from Play Protect)."
                else -> "Unavailable without Shizuku, Root, or WRITE_SECURE_SETTINGS."
            }
        )
    }

    suspend fun setAdbVerification(context: Context, verifyAdbInstalls: Boolean): Result<Boolean> = withContext(Dispatchers.IO) {
        val target = if (verifyAdbInstalls) 1 else 0
        runCatching {
            if (context.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                Settings.Global.putInt(context.contentResolver, "verifier_verify_adb_installs", target)
            } else if (ShizukuStateMachine.isRunning()) {
                val res = runShellCommand("settings put global verifier_verify_adb_installs $target")
                check(res != null) { "Shizuku shell denied writing verifier_verify_adb_installs" }
            } else if (runCatching { Shell.getShell().isRoot }.getOrDefault(false)) {
                val out = Shell.cmd("settings put global verifier_verify_adb_installs $target").exec()
                check(out.isSuccess) { out.err.joinToString("\n").ifBlank { "Root shell failed" } }
            } else {
                error("Authorized backend (Shizuku, Root, or WRITE_SECURE_SETTINGS) required")
            }
            val verify = Settings.Global.getInt(context.contentResolver, "verifier_verify_adb_installs", -1)
            verify == target
        }
    }

    suspend fun execute(
        context: Context,
        stagedTarget: String,
        localFile: File?,
        packageName: String?,
        label: String,
        version: String,
        profile: InstallProfile,
        options: AppInstall.Options,
        validation: ApkValidationReport?,
        onProgressLog: (String) -> Unit
    ): InstallExecutionResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val logBuf = StringBuilder()
        fun appendLog(line: String) {
            logBuf.appendLine(line)
            onProgressLog(line)
        }

        // Pre-flight policy checks strictly enforce profile security rules.
        if (validation != null) {
            if (profile.blockSignatureMismatch && validation.signatureMismatch) {
                return@withContext recordAndFinish(
                    context = context,
                    started = started,
                    pkg = packageName,
                    label = label,
                    version = version,
                    backend = profile.backend,
                    reason = InstallFailureReason.SIGNATURE_MISMATCH,
                    message = "Blocked by policy: APK signature does not match the installed app.",
                    logs = logBuf.toString()
                )
            }
            if (profile.blockUnknownSignature && validation.unknownSignature) {
                return@withContext recordAndFinish(
                    context = context,
                    started = started,
                    pkg = packageName,
                    label = label,
                    version = version,
                    backend = profile.backend,
                    reason = InstallFailureReason.SIGNATURE_MISMATCH,
                    message = "Blocked by policy: APK lacks a verified signing certificate.",
                    logs = logBuf.toString()
                )
            }
            if (validation.minSdkUnsupported) {
                return@withContext recordAndFinish(
                    context = context,
                    started = started,
                    pkg = packageName,
                    label = label,
                    version = version,
                    backend = profile.backend,
                    reason = InstallFailureReason.UNSUPPORTED_PACKAGE,
                    message = "Package minSdk exceeds Android API ${Build.VERSION.SDK_INT}.",
                    logs = logBuf.toString()
                )
            }
            if (validation.isDowngrade && !options.downgrade) {
                return@withContext recordAndFinish(
                    context = context,
                    started = started,
                    pkg = packageName,
                    label = label,
                    version = version,
                    backend = profile.backend,
                    reason = InstallFailureReason.VERSION_DOWNGRADE_REJECTED,
                    message = "Version downgrade rejected. Enable 'Allow downgrade' in Install Options if intentional.",
                    logs = logBuf.toString()
                )
            }
        }

        val availability = probeBackends(context).firstOrNull { it.backend == profile.backend }
        if (profile.backend != InstallBackendMode.STANDARD &&
            profile.backend != InstallBackendMode.NO_PRIVILEGE &&
            availability?.available != true
        ) {
            return@withContext recordAndFinish(
                context = context,
                started = started,
                pkg = packageName,
                label = label,
                version = version,
                backend = profile.backend,
                reason = InstallFailureReason.BACKEND_UNAVAILABLE,
                message = availability?.reason ?: "${profile.backend.title} is unavailable.",
                logs = logBuf.toString()
            )
        }

        val result: InstallExecutionResult = when (profile.backend) {
            InstallBackendMode.NO_PRIVILEGE,
            InstallBackendMode.STANDARD -> {
                if (!canInstallUnknownApps(context)) {
                    InstallExecutionResult(
                        success = false,
                        reason = InstallFailureReason.PERMISSION_DENIED,
                        message = "Grant 'Install unknown apps' permission in Android Settings.",
                        logs = logBuf.toString(),
                        backendUsed = profile.backend,
                        durationMs = System.currentTimeMillis() - started
                    )
                } else if (localFile == null || !localFile.isFile || !localFile.extension.equals("apk", true)) {
                    InstallExecutionResult(
                        success = false,
                        reason = InstallFailureReason.UNSUPPORTED_PACKAGE,
                        message = "${profile.backend.title} requires a single local .apk; split bundles require Shizuku or Root.",
                        logs = logBuf.toString(),
                        backendUsed = profile.backend,
                        durationMs = System.currentTimeMillis() - started
                    )
                } else {
                    appendLog("Launching Android PackageInstaller session for ${localFile.name}...")
                    when (val outcome = AppUpdateInstaller.install(context, localFile)) {
                        is AppUpdateInstaller.Result.Success -> InstallExecutionResult(
                            success = true,
                            reason = InstallFailureReason.SUCCESS,
                            message = "Installed via ${profile.backend.title}",
                            logs = logBuf.toString(),
                            backendUsed = profile.backend,
                            durationMs = System.currentTimeMillis() - started
                        )
                        is AppUpdateInstaller.Result.UserActionRequired -> {
                            outcome.confirmIntent?.let { ci ->
                                ci.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { context.startActivity(ci) }
                            }
                            InstallExecutionResult(
                                success = true,
                                reason = InstallFailureReason.SUCCESS,
                                message = "System confirmation dialog launched",
                                logs = logBuf.toString(),
                                backendUsed = profile.backend,
                                durationMs = System.currentTimeMillis() - started
                            )
                        }
                        is AppUpdateInstaller.Result.Failed -> InstallExecutionResult(
                            success = false,
                            reason = classifyPmFailure(outcome.message),
                            message = outcome.message,
                            logs = logBuf.toString(),
                            backendUsed = profile.backend,
                            durationMs = System.currentTimeMillis() - started
                        )
                    }
                }
            }

            InstallBackendMode.ROOT -> {
                appendLog("Running root package install for $stagedTarget...")
                val cmd = buildPmCommand(stagedTarget, options)
                appendLog("$ $cmd")
                val exec = Shell.cmd(cmd).exec()
                val text = (exec.out + exec.err).joinToString("\n").trim()
                appendLog(text)
                val ok = exec.isSuccess && (text.contains("Success", true) || exec.code == 0)
                val reason = if (ok) InstallFailureReason.SUCCESS else classifyPmFailure(text)
                InstallExecutionResult(
                    success = ok,
                    reason = reason,
                    message = if (ok) "Installed via Root shell." else text.ifBlank { reason.label },
                    logs = logBuf.toString(),
                    backendUsed = InstallBackendMode.ROOT,
                    durationMs = System.currentTimeMillis() - started
                )
            }

            InstallBackendMode.CUSTOM -> {
                val safePkg = packageName?.takeIf { it.matches(Regex("[a-zA-Z0-9._-]+")) } ?: ""
                val safePath = stagedTarget.replace("'", "")
                val cmd = profile.customCommandTemplate
                    .replace("{apk}", "'$safePath'")
                    .replace("{pkg}", safePkg)
                appendLog("$ $cmd")
                val out = runShellCommand(cmd)
                appendLog(out.orEmpty())
                val ok = out != null && !out.contains("Failure", true) && !out.contains("Exception", true)
                InstallExecutionResult(
                    success = ok,
                    reason = if (ok) InstallFailureReason.SUCCESS else classifyPmFailure(out.orEmpty()),
                    message = if (ok) "Executed custom install template." else (out ?: "Custom backend failed"),
                    logs = logBuf.toString(),
                    backendUsed = InstallBackendMode.CUSTOM,
                    durationMs = System.currentTimeMillis() - started
                )
            }

            InstallBackendMode.SHIZUKU,
            InstallBackendMode.DHIZUKU,
            InstallBackendMode.LSPOSED -> {
                when (val outcome = AppInstall.install(stagedTarget, options) { appendLog(it) }) {
                    is AppInstall.Outcome.Done -> {
                        if (profile.manualDexOpt && !packageName.isNullOrBlank()) {
                            appendLog("Running manual DexOpt (${profile.dexoptFilter}) on $packageName...")
                            PrivilegedFiles.exec("cmd package compile -m ${profile.dexoptFilter} -f $packageName")
                        }
                        InstallExecutionResult(
                            success = true,
                            reason = InstallFailureReason.SUCCESS,
                            message = outcome.output.ifBlank { "Installed via ${profile.backend.title}" },
                            logs = logBuf.toString(),
                            backendUsed = profile.backend,
                            durationMs = System.currentTimeMillis() - started
                        )
                    }
                    is AppInstall.Outcome.Failed -> {
                        val reason = classifyPmFailure(outcome.message)
                        InstallExecutionResult(
                            success = false,
                            reason = reason,
                            message = outcome.message,
                            logs = logBuf.toString(),
                            backendUsed = profile.backend,
                            durationMs = System.currentTimeMillis() - started
                        )
                    }
                }
            }
        }

        if (result.success && profile.autoDeleteSource && localFile != null && localFile.isFile) {
            runCatching { localFile.delete() }
        }

        recordAndFinish(
            context = context,
            started = started,
            pkg = packageName,
            label = label,
            version = version,
            backend = result.backendUsed,
            reason = result.reason,
            message = result.message,
            logs = result.logs
        )
    }

    private fun recordAndFinish(
        context: Context,
        started: Long,
        pkg: String?,
        label: String,
        version: String,
        backend: InstallBackendMode,
        reason: InstallFailureReason,
        message: String,
        logs: String
    ): InstallExecutionResult {
        val duration = System.currentTimeMillis() - started
        val resolvedPkg = pkg ?: label
        InstallHistoryStore.record(
            InstallHistoryEntry(
                id = "${System.currentTimeMillis()}_${resolvedPkg.hashCode()}",
                packageName = resolvedPkg,
                label = label,
                version = version,
                backend = backend.title,
                reason = reason,
                diagnostic = message,
                logs = logs,
                durationMs = duration,
                timestampMs = System.currentTimeMillis()
            ),
            context = context
        )
        StoreHistoryStore.record(
            context = context,
            title = label,
            targetId = resolvedPkg,
            storeName = "Installer Lab",
            version = version,
            status = reason.label,
            backend = backend.title
        )
        if (reason != InstallFailureReason.SUCCESS && reason != InstallFailureReason.USER_CANCELLED) {
            runCatching {
                OmniErrorCollector.capture(
                    module = DiagnosticModule.APP_INSTALLER,
                    operation = "install_${backend.name.lowercase()}",
                    message = message,
                    errorCode = reason.name,
                    logs = logs,
                    targetPackage = resolvedPkg,
                )
            }
        }
        return InstallExecutionResult(
            success = reason == InstallFailureReason.SUCCESS,
            reason = reason,
            message = message,
            logs = logs,
            backendUsed = backend,
            durationMs = duration
        )
    }

    internal fun buildPmCommand(stagedPath: String, options: AppInstall.Options): String {
        val parts = mutableListOf("pm", "install")
        if (options.replace) parts += "-r"
        if (options.downgrade) parts += "-d"
        if (options.grantAll) parts += "-g"
        if (options.allowTest) parts += "-t"
        if (options.skipVerification) parts += "-S"
        if (Build.VERSION.SDK_INT >= 34 && options.bypassLowTargetSdk) {
            parts += "--bypass-low-target-sdk-block"
        }
        if (Build.VERSION.SDK_INT >= 34 && options.requestUpdateOwnership) {
            parts += "--request-update-ownership"
        }
        options.installReason?.let { r ->
            if (Build.VERSION.SDK_INT >= 26 && r in 0..4) {
                parts += listOf("--install-reason", r.toString())
            }
        }
        options.packageSource?.let { s ->
            if (Build.VERSION.SDK_INT >= 33 && s in 0..4) {
                parts += listOf("--package-source", s.toString())
            }
        }
        if (options.user.isNotBlank() && options.user != "current") {
            parts += listOf("--user", options.user)
        }
        options.installerPackage?.takeIf { it.isNotBlank() }?.let { pkg ->
            parts += listOf("-i", pkg.replace(" ", ""))
        }
        parts += "'${stagedPath.replace("'", "")}'"
        return parts.joinToString(" ")
    }

    internal fun classifyPmFailure(raw: String): InstallFailureReason {
        val upper = raw.uppercase()
        return when {
            "CANCEL" in upper || "ABORT" in upper -> InstallFailureReason.USER_CANCELLED
            "UPDATE_INCOMPATIBLE" in upper || "SIGNATURE" in upper || "CERTIFICATES" in upper ->
                InstallFailureReason.SIGNATURE_MISMATCH
            "VERSION_DOWNGRADE" in upper || "DOWNGRADE" in upper ->
                InstallFailureReason.VERSION_DOWNGRADE_REJECTED
            "INSUFFICIENT_STORAGE" in upper || "NO SPACE" in upper ->
                InstallFailureReason.INSUFFICIENT_STORAGE
            "PERMISSION" in upper || "DENIED" in upper || "SECURITYEXCEPTION" in upper ->
                InstallFailureReason.PERMISSION_DENIED
            "INVALID_APK" in upper || "MISSING_SPLIT" in upper || "NO_MATCHING_ABIS" in upper ||
                "OLDER_SDK" in upper || "DEPRECATED_SDK" in upper ->
                InstallFailureReason.UNSUPPORTED_PACKAGE
            "BINDER" in upper || "NOT RUNNING" in upper -> InstallFailureReason.BACKEND_UNAVAILABLE
            else -> InstallFailureReason.UNKNOWN_FAILURE
        }
    }
}
