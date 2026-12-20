package moe.shizuku.manager.module

/**
 * Runtime execution status reported for an AXPlugin / ADB module action or service script.
 */
enum class AxPluginExecutionStatus {
    SUCCESS,
    PARTIAL_SUCCESS,
    SKIPPED,
    FAILED,
    CANCELLED,
    TIMEOUT;

    companion object {
        fun fromExitCode(
            exitCode: Int,
            timedOut: Boolean = false,
            cancelled: Boolean = false
        ): AxPluginExecutionStatus = when {
            cancelled -> CANCELLED
            timedOut || exitCode == AxBridgeProtocol.EXIT_TIMEOUT -> TIMEOUT
            exitCode == 0 -> SUCCESS
            else -> FAILED
        }
    }
}

/**
 * Per-operation result classification for DeviceConfig and optional platform commands.
 */
enum class DeviceConfigResult {
    SUCCESS,
    SKIPPED_UNSUPPORTED,
    SKIPPED_PERMISSION,
    FAILED
}

/**
 * Specific failure or skip categories detected during AXPlugin execution on Android 14–17.
 */
enum class AxPluginIssueCategory {
    DEVICE_CONFIG_ALLOWLIST,
    DEVICE_CONFIG_PERMISSION,
    DEVICE_CONFIG_UNSUPPORTED,
    EMPTY_PROCESS_NAME,
    MISSING_PROCESS,
    MISSING_SERVICE,
    INVALID_TARGET_SDK,
    MISSING_PACKAGE_METADATA,
    SDK_SANDBOX_IMMUTABLE,
    TIMEOUT,
    CANCELLED,
    COMMAND_FAILED
}

data class AxPluginIssue(
    val category: AxPluginIssueCategory,
    val target: String,
    val reason: String,
    val deviceConfigResult: DeviceConfigResult? = null
)

data class AxPluginExecutionSummary(
    val status: AxPluginExecutionStatus,
    val succeededCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val issues: List<AxPluginIssue> = emptyList(),
    val androidApiLevel: Int? = null
) {
    fun formatReport(): String = buildString {
        append("Status: ").append(status.name)
        append(" | succeeded=").append(succeededCount)
        append(" | skipped=").append(skippedCount)
        append(" | failed=").append(failedCount)
        if (androidApiLevel != null) {
            append(" | api=").append(androidApiLevel)
        }
        if (issues.isNotEmpty()) {
            val preview = issues.take(MAX_REPORTED_ISSUES)
            append("\nIssues (").append(issues.size).append("):")
            for (issue in preview) {
                val tag = issue.deviceConfigResult?.name ?: issue.category.name
                append("\n- [").append(tag).append("] ")
                if (issue.target.isNotBlank()) {
                    append(issue.target).append(": ")
                }
                append(AxPluginReliability.redactSensitiveLog(issue.reason))
            }
            val remaining = issues.size - preview.size
            if (remaining > 0) {
                append("\n- ... and ").append(remaining).append(" more")
            }
        }
    }

    companion object {
        private const val MAX_REPORTED_ISSUES = 12
    }
}

sealed class ProcessValidationResult {
    data class Valid(val target: String) : ProcessValidationResult()
    data class Invalid(val reason: String) : ProcessValidationResult()
}

sealed class TargetSdkValidationResult {
    data class Valid(val apiLevel: Int) : TargetSdkValidationResult()
    data class Invalid(val reason: String) : TargetSdkValidationResult()
}

/**
 * Compatibility, validation, redaction, and structured status classification helpers for
 * AXPlugin script execution across Android 14 (API 34) through Android 17 (API 37).
 *
 * This helper strictly respects Android security boundaries: it never bypasses permissions,
 * modifies SELinux, or forces unauthorized DeviceConfig writes.
 */
object AxPluginReliability {

    const val MIN_VALID_TARGET_SDK = 1
    const val MAX_VALID_TARGET_SDK = 99

    private val DEVICE_CONFIG_FLAG_REGEX = Regex(
        """flag\s+'([^']+)'""",
        RegexOption.IGNORE_CASE
    )
    private val MISSING_SERVICE_REGEX = Regex(
        """Can't find service:\s*([A-Za-z0-9._-]+)""",
        RegexOption.IGNORE_CASE
    )
    private val UNKNOWN_PROCESS_REGEX = Regex(
        """(?:Unknown process|could not find process):\s*([^\r\n]*)""",
        RegexOption.IGNORE_CASE
    )
    private val AX_RESULT_LINE_REGEX = Regex(
        """^\[AX_RESULT]\s+(SUCCESS|SKIPPED_UNSUPPORTED|SKIPPED_PERMISSION|SKIPPED|FAILED)\s+([^|]+)\|(.*)$"""
    )
    private val SENSITIVE_KV_REGEX = Regex(
        """(?i)\b(token|password|passwd|secret|api[_-]?key|authorization|cookie|set-cookie)\s*([=:])\s*([^\s,;]+)""",
    )
    private val BEARER_TOKEN_REGEX = Regex(
        """(?i)\bBearer\s+[A-Za-z0-9._~+/=-]+"""
    )
    private val NUMERIC_PID_REGEX = Regex("""^\d+$""")

    /**
     * Validates a process name or numeric PID before passing it to `am`/`cmd activity` commands.
     */
    fun validateProcessTarget(rawTarget: String?): ProcessValidationResult {
        if (rawTarget == null) {
            return ProcessValidationResult.Invalid("Process name or PID is null.")
        }
        val trimmed = rawTarget.trim()
        if (trimmed.isEmpty()) {
            return ProcessValidationResult.Invalid("Process name or PID is empty or whitespace-only.")
        }
        if (trimmed.any { it.isWhitespace() }) {
            return ProcessValidationResult.Invalid(
                "Process target contains whitespace or multiple PIDs: '$trimmed'."
            )
        }
        return ProcessValidationResult.Valid(trimmed)
    }

    /**
     * Validates a `targetSdkVersion` value before executing `cmd activity compat` operations.
     * Never substitutes an arbitrary fallback SDK value.
     */
    fun validateTargetSdkVersion(rawSdk: String?): TargetSdkValidationResult {
        if (rawSdk == null) {
            return TargetSdkValidationResult.Invalid("targetSdkVersion is null.")
        }
        val trimmed = rawSdk.trim()
        if (trimmed.isEmpty()) {
            return TargetSdkValidationResult.Invalid("targetSdkVersion is empty.")
        }
        val parsed = trimmed.toIntOrNull()
            ?: return TargetSdkValidationResult.Invalid("Malformed targetSdkVersion: '$trimmed'.")
        if (parsed !in MIN_VALID_TARGET_SDK..MAX_VALID_TARGET_SDK) {
            return TargetSdkValidationResult.Invalid(
                "targetSdkVersion $parsed is out of valid range ($MIN_VALID_TARGET_SDK..$MAX_VALID_TARGET_SDK)."
            )
        }
        return TargetSdkValidationResult.Valid(parsed)
    }

    fun isServiceUnavailableOutput(output: String): Boolean {
        return MISSING_SERVICE_REGEX.containsMatchIn(output) ||
            output.contains("service not found", ignoreCase = true)
    }

    fun isSdkSandboxImmutableOutput(output: String): Boolean {
        return output.contains("permanently disabled", ignoreCase = true) ||
            output.contains("state cannot be changed", ignoreCase = true)
    }

    /**
     * Classifies the outcome of a `device_config put` or `device_config delete` invocation.
     */
    fun classifyDeviceConfigOutput(exitCode: Int, output: String): DeviceConfigResult {
        val text = output.trim()
        if (text.contains("must add flag to the allowlist", ignoreCase = true) ||
            text.contains("Permission denial", ignoreCase = true) ||
            text.contains("SecurityException", ignoreCase = true) ||
            text.contains("requires android.permission.", ignoreCase = true)
        ) {
            return DeviceConfigResult.SKIPPED_PERMISSION
        }
        if (text.contains("Unknown namespace", ignoreCase = true) ||
            text.contains("Invalid namespace", ignoreCase = true) ||
            text.contains("not supported", ignoreCase = true) ||
            text.contains("unsupported", ignoreCase = true) ||
            isServiceUnavailableOutput(text)
        ) {
            return DeviceConfigResult.SKIPPED_UNSUPPORTED
        }
        if (exitCode == 0 && !text.contains("Exception occurred", ignoreCase = true)) {
            return DeviceConfigResult.SUCCESS
        }
        return DeviceConfigResult.FAILED
    }

    /**
     * Redacts common credentials, tokens, and authorization headers before persisting or displaying logs.
     */
    fun redactSensitiveLog(text: String): String {
        if (text.isEmpty()) return text
        var redacted = BEARER_TOKEN_REGEX.replace(text, "Bearer [REDACTED]")
        redacted = SENSITIVE_KV_REGEX.replace(redacted) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}[REDACTED]"
        }
        return redacted
    }

    /**
     * Analyzes script output and exit state to produce a structured summary distinguishing
     * SUCCESS, PARTIAL_SUCCESS, SKIPPED, FAILED, CANCELLED, and TIMEOUT.
     */
    fun analyzeOutput(
        exitCode: Int,
        stdout: String,
        stderr: String,
        timedOut: Boolean = false,
        cancelled: Boolean = false,
        androidApiLevel: Int? = null
    ): AxPluginExecutionSummary {
        var succeededCount = 0
        var skippedCount = 0
        var failedCount = 0
        val issues = mutableListOf<AxPluginIssue>()
        val seenKeys = mutableSetOf<String>()

        fun recordIssue(issue: AxPluginIssue) {
            val key = "${issue.category.name}|${issue.target}|${issue.reason}"
            if (seenKeys.add(key)) {
                issues.add(issue)
            }
        }

        val combined = buildString {
            if (stdout.isNotBlank()) appendLine(stdout)
            if (stderr.isNotBlank()) appendLine(stderr)
        }

        val lines = combined.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            val axMatch = AX_RESULT_LINE_REGEX.matchEntire(line)
            if (axMatch != null) {
                val resultTag = axMatch.groupValues[1]
                val target = axMatch.groupValues[2].trim()
                val reason = axMatch.groupValues[3].trim()
                when (resultTag) {
                    "SUCCESS" -> succeededCount++
                    "SKIPPED_PERMISSION" -> {
                        skippedCount++
                        recordIssue(
                            AxPluginIssue(
                                category = AxPluginIssueCategory.DEVICE_CONFIG_PERMISSION,
                                target = target,
                                reason = reason.ifBlank { "Permission or allowlist denied" },
                                deviceConfigResult = DeviceConfigResult.SKIPPED_PERMISSION
                            )
                        )
                    }
                    "SKIPPED_UNSUPPORTED", "SKIPPED" -> {
                        skippedCount++
                        val cat = when {
                            isSdkSandboxImmutableOutput(reason) -> AxPluginIssueCategory.SDK_SANDBOX_IMMUTABLE
                            reason.contains("service", ignoreCase = true) -> AxPluginIssueCategory.MISSING_SERVICE
                            reason.contains("targetSdk", ignoreCase = true) -> AxPluginIssueCategory.INVALID_TARGET_SDK
                            reason.contains("process", ignoreCase = true) || reason.contains("pid", ignoreCase = true) ->
                                AxPluginIssueCategory.MISSING_PROCESS
                            else -> AxPluginIssueCategory.DEVICE_CONFIG_UNSUPPORTED
                        }
                        val dcResult = if (resultTag == "SKIPPED_UNSUPPORTED") {
                            DeviceConfigResult.SKIPPED_UNSUPPORTED
                        } else {
                            null
                        }
                        recordIssue(
                            AxPluginIssue(
                                category = cat,
                                target = target,
                                reason = reason.ifBlank { "Operation unsupported or skipped" },
                                deviceConfigResult = dcResult
                            )
                        )
                    }
                    "FAILED" -> {
                        failedCount++
                        recordIssue(
                            AxPluginIssue(
                                category = AxPluginIssueCategory.COMMAND_FAILED,
                                target = target,
                                reason = reason.ifBlank { "Command failed" },
                                deviceConfigResult = DeviceConfigResult.FAILED
                            )
                        )
                    }
                }
                continue
            }

            if (line.contains("must add flag to the allowlist", ignoreCase = true)) {
                val flag = DEVICE_CONFIG_FLAG_REGEX.find(line)?.groupValues?.get(1) ?: "device_config"
                skippedCount++
                recordIssue(
                    AxPluginIssue(
                        category = AxPluginIssueCategory.DEVICE_CONFIG_ALLOWLIST,
                        target = flag,
                        reason = "Allowlist permission granted, but flag is not in the DeviceConfig allowlist",
                        deviceConfigResult = DeviceConfigResult.SKIPPED_PERMISSION
                    )
                )
            } else if (line.contains("Permission denial", ignoreCase = true) && line.contains("flag", ignoreCase = true)) {
                val flag = DEVICE_CONFIG_FLAG_REGEX.find(line)?.groupValues?.get(1) ?: "device_config"
                skippedCount++
                recordIssue(
                    AxPluginIssue(
                        category = AxPluginIssueCategory.DEVICE_CONFIG_PERMISSION,
                        target = flag,
                        reason = redactSensitiveLog(line),
                        deviceConfigResult = DeviceConfigResult.SKIPPED_PERMISSION
                    )
                )
            } else if (MISSING_SERVICE_REGEX.containsMatchIn(line)) {
                val service = MISSING_SERVICE_REGEX.find(line)?.groupValues?.get(1) ?: "unknown"
                skippedCount++
                recordIssue(
                    AxPluginIssue(
                        category = AxPluginIssueCategory.MISSING_SERVICE,
                        target = service,
                        reason = "Android service '$service' is unavailable on this device/OS version"
                    )
                )
            } else if (UNKNOWN_PROCESS_REGEX.containsMatchIn(line)) {
                val proc = UNKNOWN_PROCESS_REGEX.find(line)?.groupValues?.get(1)?.trim().orEmpty()
                val category = if (proc.isEmpty()) {
                    AxPluginIssueCategory.EMPTY_PROCESS_NAME
                } else {
                    AxPluginIssueCategory.MISSING_PROCESS
                }
                skippedCount++
                recordIssue(
                    AxPluginIssue(
                        category = category,
                        target = proc.ifEmpty { "<empty>" },
                        reason = if (proc.isEmpty()) {
                            "Empty process name or PID passed to command"
                        } else {
                            "Process '$proc' is not running or exited before command execution"
                        }
                    )
                )
            } else if (line.contains("Invalid targetSdkVersion", ignoreCase = true)) {
                failedCount++
                recordIssue(
                    AxPluginIssue(
                        category = AxPluginIssueCategory.INVALID_TARGET_SDK,
                        target = "targetSdkVersion",
                        reason = "Invalid or missing targetSdkVersion argument"
                    )
                )
            } else if (isSdkSandboxImmutableOutput(line)) {
                skippedCount++
                recordIssue(
                    AxPluginIssue(
                        category = AxPluginIssueCategory.SDK_SANDBOX_IMMUTABLE,
                        target = "sdk_sandbox",
                        reason = "SDK sandbox state is permanently disabled or immutable on this device"
                    )
                )
            }
        }

        if (timedOut || exitCode == AxBridgeProtocol.EXIT_TIMEOUT) {
            recordIssue(
                AxPluginIssue(
                    category = AxPluginIssueCategory.TIMEOUT,
                    target = "script",
                    reason = "Execution exceeded permitted timeout duration"
                )
            )
            return AxPluginExecutionSummary(
                status = AxPluginExecutionStatus.TIMEOUT,
                succeededCount = succeededCount,
                skippedCount = skippedCount,
                failedCount = failedCount + if (failedCount == 0) 1 else 0,
                issues = issues,
                androidApiLevel = androidApiLevel
            )
        }

        if (cancelled) {
            recordIssue(
                AxPluginIssue(
                    category = AxPluginIssueCategory.CANCELLED,
                    target = "script",
                    reason = "Execution cancelled by user"
                )
            )
            return AxPluginExecutionSummary(
                status = AxPluginExecutionStatus.CANCELLED,
                succeededCount = succeededCount,
                skippedCount = skippedCount,
                failedCount = failedCount,
                issues = issues,
                androidApiLevel = androidApiLevel
            )
        }

        val status = when {
            exitCode != 0 && succeededCount == 0 && skippedCount == 0 -> {
                if (failedCount == 0) failedCount = 1
                AxPluginExecutionStatus.FAILED
            }
            succeededCount > 0 && (skippedCount > 0 || failedCount > 0) -> {
                AxPluginExecutionStatus.PARTIAL_SUCCESS
            }
            succeededCount == 0 && skippedCount > 0 && failedCount == 0 -> {
                AxPluginExecutionStatus.SKIPPED
            }
            failedCount > 0 -> {
                if (succeededCount > 0) AxPluginExecutionStatus.PARTIAL_SUCCESS
                else AxPluginExecutionStatus.FAILED
            }
            skippedCount > 0 && exitCode == 0 -> {
                AxPluginExecutionStatus.PARTIAL_SUCCESS
            }
            exitCode == 0 -> {
                if (succeededCount == 0) succeededCount = 1
                AxPluginExecutionStatus.SUCCESS
            }
            else -> AxPluginExecutionStatus.FAILED
        }

        return AxPluginExecutionSummary(
            status = status,
            succeededCount = succeededCount,
            skippedCount = skippedCount,
            failedCount = failedCount,
            issues = issues,
            androidApiLevel = androidApiLevel
        )
    }

    /**
     * Checks whether a string looks like a single positive numeric PID.
     */
    fun isNumericPid(value: String?): Boolean {
        val trimmed = value?.trim().orEmpty()
        return NUMERIC_PID_REGEX.matches(trimmed) && trimmed.toLongOrNull()?.let { it > 0L } == true
    }

    /**
     * POSIX-sh compatible runtime capability helpers injected into module scripts.
     * Supports Android 14 (API 34) through Android 17 (API 37) without assuming uniform
     * services, flags, or DeviceConfig allowlist permissions.
     */
    val SHELL_COMPAT_HELPER_PRELUDE: String = """
        _AX_DC_DENIED=""
        _AX_RUN_TMPDIR=""

        ax_init_tmpdir() {
            if [ -z "${'$'}_AX_RUN_TMPDIR" ]; then
                _AX_RUN_TMPDIR="${'$'}{TMPDIR:-/data/local/tmp}/ax_run_${'$'}${'$'}"
                mkdir -p "${'$'}_AX_RUN_TMPDIR" 2>/dev/null || _AX_RUN_TMPDIR="/data/local/tmp"
            fi
        }

        ax_cleanup() {
            if [ -n "${'$'}_AX_RUN_TMPDIR" ] && [ "${'$'}_AX_RUN_TMPDIR" != "/data/local/tmp" ]; then
                rm -rf "${'$'}_AX_RUN_TMPDIR" 2>/dev/null || true
            fi
        }

        ax_api_level() {
            getprop ro.build.version.sdk 2>/dev/null || echo "0"
        }

        ax_has_service() {
            local svc="${'$'}1"
            [ -z "${'$'}svc" ] && return 1
            local out
            out="${'$'}(service check "${'$'}svc" 2>/dev/null)"
            case "${'$'}out" in
                *"not found"*) return 1 ;;
                *": found"*) return 0 ;;
                *) return 1 ;;
            esac
        }

        ax_safe_pidof() {
            local proc="${'$'}1"
            case "${'$'}proc" in
                ""|*[[:space:]]*) return 1 ;;
            esac
            local pids
            pids="${'$'}(pidof "${'$'}proc" 2>/dev/null)"
            [ -z "${'$'}pids" ] && return 1
            set -- ${'$'}pids
            case "${'$'}1" in
                ""|*[!0-9]*) return 1 ;;
                *) echo "${'$'}1"; return 0 ;;
            esac
        }

        ax_package_exists() {
            local pkg="${'$'}1"
            [ -z "${'$'}pkg" ] && return 1
            pm path "${'$'}pkg" >/dev/null 2>&1
        }

        ax_device_config_put() {
            local ns="${'$'}1"
            local key="${'$'}2"
            local val="${'$'}3"
            if [ -z "${'$'}ns" ] || [ -z "${'$'}key" ]; then
                echo "[AX_RESULT] SKIPPED_UNSUPPORTED ${'$'}{ns}/${'$'}{key}|Missing namespace or key"
                return 0
            fi
            local full="${'$'}{ns}/${'$'}{key}"
            case " ${'$'}_AX_DC_DENIED " in
                *" ${'$'}full "*|*" ${'$'}ns/* "*)
                    echo "[AX_RESULT] SKIPPED_PERMISSION ${'$'}full|Previously denied in this session"
                    return 0
                    ;;
            esac
            local out rc
            out="${'$'}(device_config put "${'$'}ns" "${'$'}key" "${'$'}val" 2>&1)"
            rc=${'$'}?
            if echo "${'$'}out" | grep -qiE "must add flag to the allowlist|Permission denial|SecurityException"; then
                _AX_DC_DENIED="${'$'}_AX_DC_DENIED ${'$'}full"
                echo "[AX_RESULT] SKIPPED_PERMISSION ${'$'}full|${'$'}out"
                return 0
            fi
            if echo "${'$'}out" | grep -qiE "Unknown namespace|Invalid namespace|not supported|unsupported"; then
                echo "[AX_RESULT] SKIPPED_UNSUPPORTED ${'$'}full|${'$'}out"
                return 0
            fi
            if [ "${'$'}rc" -eq 0 ]; then
                echo "[AX_RESULT] SUCCESS ${'$'}full|Applied"
                return 0
            fi
            echo "[AX_RESULT] FAILED ${'$'}full|${'$'}{out:-exit ${'$'}rc}"
            return "${'$'}rc"
        }

        ax_device_config_delete() {
            local ns="${'$'}1"
            local key="${'$'}2"
            if [ -z "${'$'}ns" ] || [ -z "${'$'}key" ]; then
                echo "[AX_RESULT] SKIPPED_UNSUPPORTED ${'$'}{ns}/${'$'}{key}|Missing namespace or key"
                return 0
            fi
            local full="${'$'}{ns}/${'$'}{key}"
            local out rc
            out="${'$'}(device_config delete "${'$'}ns" "${'$'}key" 2>&1)"
            rc=${'$'}?
            if echo "${'$'}out" | grep -qiE "must add flag to the allowlist|Permission denial|SecurityException"; then
                echo "[AX_RESULT] SKIPPED_PERMISSION ${'$'}full|${'$'}out"
                return 0
            fi
            if echo "${'$'}out" | grep -qiE "Unknown namespace|Invalid namespace|not supported|unsupported"; then
                echo "[AX_RESULT] SKIPPED_UNSUPPORTED ${'$'}full|${'$'}out"
                return 0
            fi
            if [ "${'$'}rc" -eq 0 ]; then
                echo "[AX_RESULT] SUCCESS ${'$'}full|Deleted"
                return 0
            fi
            echo "[AX_RESULT] FAILED ${'$'}full|${'$'}{out:-exit ${'$'}rc}"
            return "${'$'}rc"
        }

        ax_safe_trim_memory() {
            local target="${'$'}1"
            local level="${'$'}2"
            if [ -z "${'$'}target" ] || [ -z "${'$'}level" ]; then
                echo "[AX_RESULT] SKIPPED <empty>|Missing process target or trim level"
                return 0
            fi
            local resolved="${'$'}target"
            case "${'$'}target" in
                *[!0-9]*)
                    resolved="${'$'}(ax_safe_pidof "${'$'}target")"
                    if [ -z "${'$'}resolved" ]; then
                        echo "[AX_RESULT] SKIPPED ${'$'}target|Process not running"
                        return 0
                    fi
                    ;;
            esac
            local out rc
            out="${'$'}(cmd activity send-trim-memory "${'$'}resolved" "${'$'}level" 2>&1)"
            rc=${'$'}?
            if echo "${'$'}out" | grep -qiE "Unknown process|could not find process"; then
                echo "[AX_RESULT] SKIPPED ${'$'}target|Process exited before trim-memory"
                return 0
            fi
            if [ "${'$'}rc" -eq 0 ]; then
                echo "[AX_RESULT] SUCCESS ${'$'}target|Trim memory ${'$'}level sent"
                return 0
            fi
            echo "[AX_RESULT] FAILED ${'$'}target|${'$'}{out:-exit ${'$'}rc}"
            return 0
        }

        ax_safe_compat_disable_all() {
            local sdk="${'$'}1"
            local pkg="${'$'}2"
            case "${'$'}sdk" in
                ""|*[!0-9]*)
                    echo "[AX_RESULT] SKIPPED_UNSUPPORTED ${'$'}{pkg:-targetSdk}|Invalid or missing targetSdkVersion '${'$'}sdk'"
                    return 0
                    ;;
            esac
            if [ "${'$'}sdk" -lt 1 ] || [ "${'$'}sdk" -gt 99 ]; then
                echo "[AX_RESULT] SKIPPED_UNSUPPORTED ${'$'}{pkg:-targetSdk}|targetSdkVersion ${'$'}sdk out of range"
                return 0
            fi
            if ! ax_package_exists "${'$'}pkg"; then
                echo "[AX_RESULT] SKIPPED ${'$'}{pkg:-<empty>}|Package not installed"
                return 0
            fi
            local out rc
            out="${'$'}(cmd activity compat disable-all "${'$'}sdk" "${'$'}pkg" 2>&1)"
            rc=${'$'}?
            if [ "${'$'}rc" -eq 0 ]; then
                echo "[AX_RESULT] SUCCESS ${'$'}pkg|compat disable-all applied for SDK ${'$'}sdk"
            else
                echo "[AX_RESULT] FAILED ${'$'}pkg|${'$'}{out:-exit ${'$'}rc}"
            fi
            return 0
        }

        ax_safe_sdk_sandbox_reset() {
            local pkg="${'$'}1"
            if ! ax_package_exists "${'$'}pkg"; then
                echo "[AX_RESULT] SKIPPED ${'$'}{pkg:-<empty>}|Package not installed"
                return 0
            fi
            local out rc
            out="${'$'}(cmd sdk_sandbox set-state --reset "${'$'}pkg" 2>&1)"
            rc=${'$'}?
            if echo "${'$'}out" | grep -qiE "permanently disabled|state cannot be changed|Can't find service"; then
                echo "[AX_RESULT] SKIPPED_UNSUPPORTED ${'$'}pkg|SDK sandbox state is immutable or unavailable"
                return 0
            fi
            if [ "${'$'}rc" -eq 0 ]; then
                echo "[AX_RESULT] SUCCESS ${'$'}pkg|SDK sandbox state reset"
            else
                echo "[AX_RESULT] FAILED ${'$'}pkg|${'$'}{out:-exit ${'$'}rc}"
            fi
            return 0
        }

        ax_safe_cmd_service() {
            local svc="${'$'}1"
            shift
            if ! ax_has_service "${'$'}svc"; then
                echo "[AX_RESULT] SKIPPED_UNSUPPORTED ${'$'}svc|Service '${'$'}svc' unavailable on this device"
                return 0
            fi
            local out rc
            out="${'$'}(cmd "${'$'}svc" "${'$'}@" 2>&1)"
            rc=${'$'}?
            if [ "${'$'}rc" -eq 0 ]; then
                echo "[AX_RESULT] SUCCESS ${'$'}svc|Command completed"
            else
                echo "[AX_RESULT] FAILED ${'$'}svc|${'$'}{out:-exit ${'$'}rc}"
            fi
            return 0
        }

        trap ax_cleanup EXIT INT TERM
    """.trimIndent()
}
