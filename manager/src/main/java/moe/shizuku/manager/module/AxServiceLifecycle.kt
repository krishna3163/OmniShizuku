package moe.shizuku.manager.module

/**
 * Execution categories separating short foreground commands from persistent background daemons.
 */
enum class ExecutionCategory {
    INSTALL_SCRIPT,
    ONE_SHOT_ACTION,
    FOREGROUND_COMMAND,
    PERSISTENT_SERVICE,
    WEB_UI_CONFIG
}

/**
 * Explicit lifecycle states for an AXPlugin persistent background service (`service.sh`).
 */
enum class ServiceLifecycleState {
    NOT_INSTALLED,
    INSTALLED,
    STARTING,
    RUNNING,
    STOPPING,
    STOPPED,
    FAILED,
    UNKNOWN
}

data class ServiceExecutionPolicy(
    val installTimeoutMillis: Long = 15_000L,
    val oneShotIdleTimeoutMillis: Long = 60_000L,
    val oneShotMaxDurationMillis: Long = 600_000L,
    val foregroundCommandTimeoutMillis: Long = 30_000L,
    val configCommandTimeoutMillis: Long = 15_000L,
    val serviceStartupGraceMillis: Long = 2_000L,
    val serviceHealthCheckTimeoutMillis: Long = 5_000L
)

data class ServiceRecord(
    val moduleId: String,
    val pid: Long? = null,
    val ownerToken: String? = null,
    val state: ServiceLifecycleState = ServiceLifecycleState.INSTALLED,
    val startedAtMillis: Long = 0L,
    val lastError: String? = null
)

/**
 * Lifecycle transition rules and owner-verified stop commands for persistent `service.sh`
 * daemons so OmniShizuku never kills healthy loops at 60s or terminates unrelated PIDs.
 */
object AxServiceLifecycle {

    private val ALLOWED_TRANSITIONS: Map<ServiceLifecycleState, Set<ServiceLifecycleState>> = mapOf(
        ServiceLifecycleState.NOT_INSTALLED to setOf(ServiceLifecycleState.INSTALLED),
        ServiceLifecycleState.INSTALLED to setOf(
            ServiceLifecycleState.STARTING,
            ServiceLifecycleState.NOT_INSTALLED,
            ServiceLifecycleState.UNKNOWN
        ),
        ServiceLifecycleState.STARTING to setOf(
            ServiceLifecycleState.RUNNING,
            ServiceLifecycleState.FAILED,
            ServiceLifecycleState.STOPPED,
            ServiceLifecycleState.UNKNOWN
        ),
        ServiceLifecycleState.RUNNING to setOf(
            ServiceLifecycleState.STOPPING,
            ServiceLifecycleState.STOPPED,
            ServiceLifecycleState.FAILED,
            ServiceLifecycleState.UNKNOWN
        ),
        ServiceLifecycleState.STOPPING to setOf(
            ServiceLifecycleState.STOPPED,
            ServiceLifecycleState.FAILED,
            ServiceLifecycleState.UNKNOWN
        ),
        ServiceLifecycleState.STOPPED to setOf(
            ServiceLifecycleState.STARTING,
            ServiceLifecycleState.NOT_INSTALLED,
            ServiceLifecycleState.UNKNOWN
        ),
        ServiceLifecycleState.FAILED to setOf(
            ServiceLifecycleState.STARTING,
            ServiceLifecycleState.STOPPED,
            ServiceLifecycleState.NOT_INSTALLED,
            ServiceLifecycleState.UNKNOWN
        ),
        ServiceLifecycleState.UNKNOWN to setOf(
            ServiceLifecycleState.RUNNING,
            ServiceLifecycleState.STOPPED,
            ServiceLifecycleState.FAILED,
            ServiceLifecycleState.STARTING,
            ServiceLifecycleState.NOT_INSTALLED
        )
    )

    fun canTransition(from: ServiceLifecycleState, to: ServiceLifecycleState): Boolean {
        if (from == to) return true
        return to in ALLOWED_TRANSITIONS[from].orEmpty()
    }

    /**
     * Generates a safe owner-verified stop command: validates that the recorded PID is numeric
     * AND that `/proc/<pid>/environ` or `/proc/<pid>/cmdline` still contains [ownerToken]
     * before sending SIGTERM/SIGKILL. Never runs broad `pkill` by name.
     */
    fun buildOwnerVerifiedStopCommand(pidFile: String, ownerToken: String): String {
        val qPid = AxBridgeProtocol.shellQuote(pidFile)
        val qToken = AxBridgeProtocol.shellQuote(ownerToken)
        return buildString {
            append("if [ ! -f ").append(qPid).append(" ]; then echo \"NOT_RUNNING\"; exit 0; fi; ")
            append("pid=\"$(cat ").append(qPid).append(" 2>/dev/null | tr -d '\\r\\n ')\"; ")
            append("case \"\$pid\" in ''|*[!0-9]*) rm -f ").append(qPid).append("; echo \"STALE_PID\"; exit 0;; esac; ")
            append("if ! kill -0 \"\$pid\" 2>/dev/null; then rm -f ").append(qPid).append("; echo \"STALE_PID\"; exit 0; fi; ")
            append("if tr '\\0' ' ' < \"/proc/\$pid/environ\" 2>/dev/null | grep -Fq ").append(qToken)
            append(" || tr '\\0' ' ' < \"/proc/\$pid/cmdline\" 2>/dev/null | grep -Fq ").append(qToken).append("; then ")
            append("kill -TERM \"\$pid\" 2>/dev/null || true; sleep 0.2; ")
            append("kill -0 \"\$pid\" 2>/dev/null && kill -KILL \"\$pid\" 2>/dev/null || true; ")
            append("rm -f ").append(qPid).append("; echo \"STOPPED:\$pid\"; ")
            append("else rm -f ").append(qPid).append("; echo \"OWNER_MISMATCH:\$pid\"; fi")
        }
    }

    /**
     * Starts a persistent service detached with an embedded owner token environment variable.
     */
    fun buildOwnerTaggedStartCommand(
        scriptPath: String,
        pidFile: String,
        logFile: String,
        ownerToken: String
    ): String {
        val qScript = AxBridgeProtocol.shellQuote(scriptPath)
        val qPid = AxBridgeProtocol.shellQuote(pidFile)
        val qLog = AxBridgeProtocol.shellQuote(logFile)
        val qToken = AxBridgeProtocol.shellQuote(ownerToken)
        return buildString {
            append("if [ -f ").append(qPid).append(" ]; then ")
            append("old_pid=\"$(cat ").append(qPid).append(" 2>/dev/null | tr -d '\\r\\n ')\"; ")
            append("if [ -n \"\$old_pid\" ] && kill -0 \"\$old_pid\" 2>/dev/null; then ")
            append("echo \"ALREADY_RUNNING:\$old_pid\"; exit 0; fi; fi; ")
            append("OMNISHIZUKU_SERVICE_OWNER=").append(qToken).append(" ")
            append("nohup sh ").append(qScript).append(" </dev/null >>").append(qLog).append(" 2>&1 & ")
            append("new_pid=\$!; ")
            append("echo \"\$new_pid\" > ").append(qPid).append("; ")
            append("echo \"STARTED:\$new_pid\"")
        }
    }
}
