package moe.shizuku.manager.labs.common

import android.content.Context
import android.util.Log
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.shizuku.manager.utils.LogRedactor
import moe.shizuku.manager.ai.diagnostics.DiagnosticModule
import moe.shizuku.manager.ai.diagnostics.OmniErrorCollector
import moe.shizuku.manager.utils.PackageNameValidator
import moe.shizuku.manager.utils.ShellResult
import moe.shizuku.manager.utils.runShellResult
import rikka.shizuku.Shizuku
import java.util.UUID

private const val TAG = "LabOperationEngine"
private const val DEFAULT_TIMEOUT_MS = 15_000L
private const val HISTORY_PREFS = "omnishizuku_labs_history"
private const val KEY_HISTORY_JSON = "operation_history_v1"
private const val MAX_HISTORY_ENTRIES = 200

sealed interface LabOperationResult<out T> {
    data class Success<T>(
        val data: T,
        val message: String,
        val mode: ExecutionMode
    ) : LabOperationResult<T>

    data class Failure(
        val status: PermissionStatus,
        val message: String,
        val recoverable: Boolean = true
    ) : LabOperationResult<Nothing>
}

@Serializable
data class LabOperationLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long = System.currentTimeMillis(),
    val toolId: LabToolId,
    val action: String,
    val target: String,
    val mode: ExecutionMode,
    val success: Boolean,
    val summary: String
)

object LabOperationHistoryStore {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val listSerializer = ListSerializer(LabOperationLogEntry.serializer())

    private val _entries = MutableStateFlow<List<LabOperationLogEntry>>(emptyList())
    val entries: StateFlow<List<LabOperationLogEntry>> = _entries.asStateFlow()

    @Volatile
    private var loaded = false

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (loaded) return
        val prefs = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_HISTORY_JSON, null)
        val parsed = raw?.let {
            runCatching { json.decodeFromString(listSerializer, it) }.getOrNull()
        } ?: emptyList()
        _entries.value = parsed.take(MAX_HISTORY_ENTRIES)
        loaded = true
    }

    @Synchronized
    fun record(context: Context, entry: LabOperationLogEntry) {
        ensureLoaded(context)
        val sanitized = entry.copy(
            action = LogRedactor.redact(entry.action),
            target = LogRedactor.redact(entry.target),
            summary = LogRedactor.redact(entry.summary)
        )
        val updated = (listOf(sanitized) + _entries.value).take(MAX_HISTORY_ENTRIES)
        _entries.value = updated
        context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HISTORY_JSON, json.encodeToString(listSerializer, updated))
            .apply()
    }

    @Synchronized
    fun clear(context: Context, toolId: LabToolId? = null) {
        ensureLoaded(context)
        val updated = if (toolId == null) emptyList() else _entries.value.filterNot { it.toolId == toolId }
        _entries.value = updated
        context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HISTORY_JSON, json.encodeToString(listSerializer, updated))
            .apply()
    }
}

/**
 * Unified, safe execution engine for all OmniShizuku Labs modules.
 *
 * Enforces:
 * - Preflight capability & permission checks
 * - Package name validation & strict shell-argument hygiene
 * - Bounded timeouts & proper coroutine cancellation propagation
 * - Automatic sensitive-data redaction via [LogRedactor]
 * - Operation history auditing via [LabOperationHistoryStore]
 */
object LabOperationEngine {

    private val SAFE_SHELL_TOKEN = Regex("^[A-Za-z0-9_.:/+-]{1,128}$")

    fun validatePackageName(packageName: String): Boolean =
        packageName.contains('.') && PackageNameValidator.isValid(packageName)

    fun isSafeShellToken(token: String): Boolean =
        SAFE_SHELL_TOKEN.matches(token)

    suspend fun runPrivilegedShell(
        context: Context,
        toolId: LabToolId,
        action: String,
        target: String,
        command: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        preferRoot: Boolean = false,
        recordHistory: Boolean = true
    ): LabOperationResult<ShellResult> = withContext(Dispatchers.IO) {
        if (command.contains('\u0000') || command.contains('\n') || command.contains('\r')) {
            return@withContext LabOperationResult.Failure(
                status = PermissionStatus.PERMISSION_REQUIRED,
                message = "Rejected malformed command input."
            )
        }

        val env = LabCapabilityDetector.snapshot(context)
        val chosenMode = when {
            preferRoot && env.rootAvailable -> ExecutionMode.ROOT
            env.shizukuRunning && env.shizukuPermissionGranted -> ExecutionMode.SHIZUKU
            env.rootAvailable -> ExecutionMode.ROOT
            else -> null
        }

        if (chosenMode == null) {
            val status = if (!env.shizukuRunning) {
                PermissionStatus.SHIZUKU_DISCONNECTED
            } else {
                PermissionStatus.PERMISSION_REQUIRED
            }
            val msg = if (status == PermissionStatus.SHIZUKU_DISCONNECTED) {
                "Shizuku is disconnected and Root is unavailable."
            } else {
                "Grant Shizuku permission or Root access to run $action."
            }
            if (recordHistory) {
                LabOperationHistoryStore.record(
                    context,
                    LabOperationLogEntry(
                        toolId = toolId,
                        action = action,
                        target = target,
                        mode = ExecutionMode.SHIZUKU,
                        success = false,
                        summary = msg
                    )
                )
            }
            return@withContext LabOperationResult.Failure(status, msg)
        }

        try {
            val result = withTimeout(timeoutMs) {
                if (chosenMode == ExecutionMode.ROOT && !(env.shizukuRunning && env.shizukuUid == 0)) {
                    val rootRes = Shell.cmd(command).exec()
                    ShellResult(
                        exitCode = rootRes.code,
                        stdout = rootRes.out.joinToString("\n").trim(),
                        stderr = rootRes.err.joinToString("\n").trim()
                    )
                } else {
                    runShellResult(command) ?: ShellResult(
                        exitCode = -1,
                        stdout = "",
                        stderr = "Shizuku shell returned null or timed out."
                    )
                }
            }

            val redactedOut = LogRedactor.redact(result.combinedOutput)
            val outcomeMsg = if (result.isSuccess) {
                redactedOut.ifBlank { "$action completed." }
            } else {
                redactedOut.ifBlank { "$action failed (exit ${result.exitCode})." }
            }

            if (recordHistory) {
                LabOperationHistoryStore.record(
                    context,
                    LabOperationLogEntry(
                        toolId = toolId,
                        action = action,
                        target = target,
                        mode = chosenMode,
                        success = result.isSuccess,
                        summary = outcomeMsg
                    )
                )
            }

            if (result.isSuccess) {
                LabOperationResult.Success(result, outcomeMsg, chosenMode)
            } else {
                runCatching {
                    OmniErrorCollector.capture(
                        module = if (toolId.name.contains("BATTERY", true)) DiagnosticModule.BATTERY_CENTER else DiagnosticModule.LABS_GENERIC,
                        operation = action,
                        message = outcomeMsg,
                        errorCode = "EXIT_${result.exitCode}",
                        targetPackage = target
                    )
                }
                LabOperationResult.Failure(PermissionStatus.OEM_RESTRICTED, outcomeMsg)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val safeError = LogRedactor.redact(t.message ?: t.javaClass.simpleName)
            Log.w(TAG, "Operation $action failed for $toolId: $safeError")
            if (recordHistory) {
                LabOperationHistoryStore.record(
                    context,
                    LabOperationLogEntry(
                        toolId = toolId,
                        action = action,
                        target = target,
                        mode = chosenMode,
                        success = false,
                        summary = safeError
                    )
                )
            }
            runCatching {
                OmniErrorCollector.capture(
                    module = if (toolId.name.contains("BATTERY", true)) DiagnosticModule.BATTERY_CENTER else DiagnosticModule.LABS_GENERIC,
                    operation = action,
                    message = safeError,
                    throwable = t,
                    targetPackage = target
                )
            }
            LabOperationResult.Failure(PermissionStatus.OEM_RESTRICTED, safeError)
        }
    }

    fun requestShizukuPermissionIfNeeded(): Boolean {
        return try {
            if (!Shizuku.pingBinder()) return false
            if (Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                true
            } else {
                Shizuku.requestPermission(1001)
                false
            }
        } catch (_: Throwable) {
            false
        }
    }
}
