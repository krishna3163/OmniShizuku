package moe.shizuku.manager.module

/**
 * Policy governing how OmniShizuku monitors module script execution instead of applying
 * a single blind 60-second kill to long-running compilations, interactive prompts, or daemons.
 */
data class ExecutionTimeoutPolicy(
    val idleTimeoutMillis: Long = DEFAULT_IDLE_TIMEOUT_MILLIS,
    val maxDurationMillis: Long = DEFAULT_MAX_DURATION_MILLIS,
    val volumePromptTimeoutMillis: Long = DEFAULT_VOLUME_PROMPT_TIMEOUT_MILLIS,
    val daemonStartupGraceMillis: Long = DEFAULT_DAEMON_STARTUP_GRACE_MILLIS
) {
    init {
        require(idleTimeoutMillis >= MIN_TIMEOUT_MILLIS) { "idleTimeoutMillis must be >= $MIN_TIMEOUT_MILLIS" }
        require(maxDurationMillis >= idleTimeoutMillis) { "maxDurationMillis must be >= idleTimeoutMillis" }
        require(maxDurationMillis <= HARD_MAX_DURATION_MILLIS) {
            "maxDurationMillis must be <= $HARD_MAX_DURATION_MILLIS"
        }
        require(volumePromptTimeoutMillis >= MIN_TIMEOUT_MILLIS) {
            "volumePromptTimeoutMillis must be >= $MIN_TIMEOUT_MILLIS"
        }
        require(daemonStartupGraceMillis in 500L..10_000L) {
            "daemonStartupGraceMillis must be between 500 and 10000"
        }
    }

    companion object {
        const val MIN_TIMEOUT_MILLIS = 1_000L
        const val DEFAULT_IDLE_TIMEOUT_MILLIS = 60_000L
        const val DEFAULT_MAX_DURATION_MILLIS = 600_000L
        const val HARD_MAX_DURATION_MILLIS = 600_000L
        const val DEFAULT_VOLUME_PROMPT_TIMEOUT_MILLIS = 120_000L
        const val DEFAULT_DAEMON_STARTUP_GRACE_MILLIS = 2_000L
    }
}

enum class TimeoutDecision {
    CONTINUE,
    WAITING_FOR_VOLUME_KEY,
    IDLE_TIMEOUT,
    MAX_DURATION_TIMEOUT
}

enum class VolumeKeySignal(val token: String) {
    UP("UP"),
    DOWN("DOWN")
}

/**
 * Pure-Kotlin controller helpers for:
 * 1. Idle (no-output) timeout + hard max duration cap for legitimately slow one-shot scripts
 *    (such as `DEX2OAT` / `cmd package compile -m speed -f`).
 * 2. Detached background daemon launch & safe stop commands for `service.sh` scripts that run
 *    an intentional `while true` loop (preventing false exit code 124 kills at 60s).
 * 3. Interactive Volume Up / Volume Down prompt detection, hardware key interception (so the
 *    phone's media/ring volume does not change while answering a prompt), and POSIX-sh `getevent`
 *    signal-file shim compatibility for non-root Shizuku (`uid 2000`).
 */
object AxScriptExecutionController {

    const val KEYCODE_VOLUME_UP = 24
    const val KEYCODE_VOLUME_DOWN = 25

    private val MODULE_ID_SAFE_REGEX = Regex("[^A-Za-z0-9._-]")
    private val VOLUME_PROMPT_REGEX = Regex(
        """(?i)(volume\s*up|volume\s*down|\[\+]\s*vol|\[-]\s*vol|key_volumeup|key_volumedown|getevent\s+-l)"""
    )

    /**
     * Evaluates whether a running one-shot script (`action.sh`) should continue, pause for
     * interactive volume key input, or stop due to idle stall / hard maximum duration.
     */
    fun evaluateTimeout(
        startTimeMillis: Long,
        lastOutputTimeMillis: Long,
        nowMillis: Long,
        waitingForVolumeKey: Boolean,
        policy: ExecutionTimeoutPolicy = ExecutionTimeoutPolicy()
    ): TimeoutDecision {
        val elapsedTotal = (nowMillis - startTimeMillis).coerceAtLeast(0L)
        val elapsedIdle = (nowMillis - lastOutputTimeMillis).coerceAtLeast(0L)

        if (waitingForVolumeKey) {
            return if (elapsedIdle >= policy.volumePromptTimeoutMillis) {
                TimeoutDecision.IDLE_TIMEOUT
            } else {
                TimeoutDecision.WAITING_FOR_VOLUME_KEY
            }
        }

        if (elapsedTotal >= policy.maxDurationMillis) {
            return TimeoutDecision.MAX_DURATION_TIMEOUT
        }

        if (elapsedIdle >= policy.idleTimeoutMillis) {
            return TimeoutDecision.IDLE_TIMEOUT
        }

        return TimeoutDecision.CONTINUE
    }

    /**
     * Returns true when recent script output appears to be waiting on a Volume Up / Volume Down prompt.
     */
    fun detectVolumeKeyPrompt(recentOutput: String): Boolean {
        if (recentOutput.isBlank()) return false
        return VOLUME_PROMPT_REGEX.containsMatchIn(recentOutput)
    }

    /**
     * Returns true when the foreground console Activity / Composable should consume the key event
     * so Android's `AudioManager` does not raise or lower device volume during a plugin prompt.
     */
    fun shouldInterceptVolumeKey(
        isScriptRunning: Boolean,
        waitingForVolumeKey: Boolean,
        keyCode: Int
    ): Boolean {
        if (!isScriptRunning || !waitingForVolumeKey) return false
        return keyCode == KEYCODE_VOLUME_UP || keyCode == KEYCODE_VOLUME_DOWN
    }

    fun mapKeyCodeToSignal(keyCode: Int): VolumeKeySignal? = when (keyCode) {
        KEYCODE_VOLUME_UP -> VolumeKeySignal.UP
        KEYCODE_VOLUME_DOWN -> VolumeKeySignal.DOWN
        else -> null
    }

    fun buildVolumeKeySignalFile(moduleId: String): String {
        val safe = MODULE_ID_SAFE_REGEX.replace(moduleId.trim(), "_").ifBlank { "module" }.take(64)
        return "${AxBridgeProtocol.SAFE_PROCESS_CWD}/omnishizuku_vol_${safe}.sig"
    }

    /**
     * Builds a command that launches a daemon `service.sh` detached from the runner's timeout
     * while recording its PID so OmniShizuku can check liveness, prevent duplicates, and stop it.
     */
    fun buildDetachedServiceCommand(
        scriptPath: String,
        pidFile: String,
        logFile: String
    ): String {
        val qScript = AxBridgeProtocol.shellQuote(scriptPath)
        val qPid = AxBridgeProtocol.shellQuote(pidFile)
        val qLog = AxBridgeProtocol.shellQuote(logFile)
        return buildString {
            append("if [ -f ").append(qPid).append(" ]; then ")
            append("old_pid=\"$(cat ").append(qPid).append(" 2>/dev/null)\"; ")
            append("if [ -n \"\$old_pid\" ] && kill -0 \"\$old_pid\" 2>/dev/null; then ")
            append("echo \"ALREADY_RUNNING:\$old_pid\"; exit 0; fi; fi; ")
            append("nohup sh ").append(qScript).append(" </dev/null >>").append(qLog).append(" 2>&1 & ")
            append("new_pid=\$!; ")
            append("echo \"\$new_pid\" > ").append(qPid).append("; ")
            append("echo \"STARTED:\$new_pid\"")
        }
    }

    /**
     * Builds a safe command that stops a detached `service.sh` daemon and removes its PID file.
     */
    fun buildStopServiceCommand(pidFile: String): String {
        val qPid = AxBridgeProtocol.shellQuote(pidFile)
        return buildString {
            append("if [ ! -f ").append(qPid).append(" ]; then echo \"NOT_RUNNING\"; exit 0; fi; ")
            append("pid=\"$(cat ").append(qPid).append(" 2>/dev/null)\"; ")
            append("if [ -n \"\$pid\" ] && kill -0 \"\$pid\" 2>/dev/null; then ")
            append("kill \"\$pid\" 2>/dev/null || true; sleep 0.2; kill -9 \"\$pid\" 2>/dev/null || true; ")
            append("rm -f ").append(qPid).append("; echo \"STOPPED:\$pid\"; ")
            append("else rm -f ").append(qPid).append("; echo \"STALE_PID\"; fi")
        }
    }

    /**
     * POSIX-sh `getevent()` shim that consumes UP/DOWN signals written by OmniShizuku's
     * intercepted hardware Volume keys or on-screen buttons, with a bounded wait timeout.
     */
    fun buildVolumeKeyShimPrelude(
        signalFile: String,
        waitSeconds: Int = 120
    ): String {
        val boundedWaitTenths = (waitSeconds.coerceIn(1, 300)) * 10
        val qSig = AxBridgeProtocol.shellQuote(signalFile)
        return """
            export _AX_VOL_SIGNAL_FILE=$qSig
            ax_consume_volume_key() {
                [ -n "${'$'}_AX_VOL_SIGNAL_FILE" ] || return 1
                [ -s "${'$'}_AX_VOL_SIGNAL_FILE" ] || return 1
                local key
                key="${'$'}(head -n 1 "${'$'}_AX_VOL_SIGNAL_FILE" 2>/dev/null | tr -d '\r\n ')"
                : > "${'$'}_AX_VOL_SIGNAL_FILE" 2>/dev/null || true
                case "${'$'}key" in
                    UP|VOLUME_UP|KEY_VOLUMEUP)
                        echo "/dev/input/event0: EV_KEY KEY_VOLUMEUP DOWN"
                        return 0
                        ;;
                    DOWN|VOLUME_DOWN|KEY_VOLUMEDOWN)
                        echo "/dev/input/event0: EV_KEY KEY_VOLUMEDOWN DOWN"
                        return 0
                        ;;
                esac
                return 1
            }
            getevent() {
                if [ -n "${'$'}_AX_VOL_SIGNAL_FILE" ]; then
                    local waited=0
                    while [ "${'$'}waited" -lt $boundedWaitTenths ]; do
                        if ax_consume_volume_key; then
                            return 0
                        fi
                        sleep 0.1
                        waited=${'$'}((waited + 1))
                    done
                    return 124
                fi
                command getevent "${'$'}@"
            }
        """.trimIndent()
    }
}
