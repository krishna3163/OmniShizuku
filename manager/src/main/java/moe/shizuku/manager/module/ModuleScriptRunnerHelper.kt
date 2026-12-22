package moe.shizuku.manager.module

/**
 * Diagnostics and timeout helpers for OmniShizuku Module Runner (`AdbModuleManager`).
 * Captures common Android 14–17 / non-root Shizuku module script pitfalls surfaced
 * while running modules such as G-Play-Service-Optimizer (GMSO).
 */
data class ScriptDiagnosticHint(
    val code: String,
    val summary: String,
    val suggestion: String
)

object ModuleScriptRunnerHelper {
    const val DEFAULT_SCRIPT_TIMEOUT_SECONDS = 60L
    const val HEAVY_SERVICE_TIMEOUT_SECONDS = 180L
    const val EXIT_CODE_TIMEOUT = 124

    /**
     * Recommends an execution timeout based on script name.
     * `service.sh` scripts often iterate over packages and may need more than 60s.
     */
    fun recommendedTimeoutSeconds(scriptName: String): Long {
        val normalized = scriptName.trim().lowercase()
        return if (normalized == "service.sh" || normalized == "post-fs-data.sh") {
            HEAVY_SERVICE_TIMEOUT_SECONDS
        } else {
            DEFAULT_SCRIPT_TIMEOUT_SECONDS
        }
    }

    /**
     * Returns true when a package name looks like a static resource overlay
     * that modules should skip before running heavy `cmd`/`am`/`pm` loops.
     */
    fun isOverlayPackage(packageName: String): Boolean {
        val lower = packageName.trim().lowercase()
        return lower.contains(".overlay.") || lower.contains("auto_generated")
    }

    /**
     * Scans module script output for well-known Android shell failure patterns
     * and returns concise, actionable hints for the Module Runner log view.
     */
    fun diagnoseOutput(output: String, exitCode: Int): List<ScriptDiagnosticHint> {
        val hints = mutableListOf<ScriptDiagnosticHint>()

        if (output.contains("Unknown process:")) {
            hints.add(
                ScriptDiagnosticHint(
                    code = "EMPTY_PID_TRIM_MEMORY",
                    summary = "send-trim-memory received an empty process/PID.",
                    suggestion = "Check `[ -n \"\$pids\" ]` after `pidof` before calling `am/cmd activity send-trim-memory` or `freeze`."
                )
            )
        }

        if (output.contains("Can't find service: ufw") || output.contains("Can't find service: tare")) {
            hints.add(
                ScriptDiagnosticHint(
                    code = "MISSING_SYSTEM_SERVICE",
                    summary = "Script invoked an optional Android service (ufw/tare) absent on this ROM.",
                    suggestion = "Guard calls with `service check <name> | grep -q ': found$'` before running `cmd <name>`."
                )
            )
        }

        if (output.contains("SDK sandbox state cannot be changed")) {
            hints.add(
                ScriptDiagnosticHint(
                    code = "SDK_SANDBOX_LOCKED",
                    summary = "SDK sandbox is permanently disabled on this device.",
                    suggestion = "Skip `cmd sdk_sandbox set-state` or ignore its error when disabled by the ROM."
                )
            )
        }

        if (exitCode == EXIT_CODE_TIMEOUT || output.contains("Process timed out")) {
            hints.add(
                ScriptDiagnosticHint(
                    code = "SCRIPT_TIMEOUT",
                    summary = "Script exceeded the execution timeout (exit code 124).",
                    suggestion = "Skip overlay packages, avoid `pm compile --reset -f` inside loops, and remove slow per-3rd-party-app scans."
                )
            )
        }

        return hints
    }
}
