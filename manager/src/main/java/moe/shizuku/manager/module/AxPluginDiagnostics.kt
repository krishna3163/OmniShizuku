package moe.shizuku.manager.module

import android.util.Log
import moe.shizuku.manager.ai.diagnostics.DiagnosticModule
import moe.shizuku.manager.ai.diagnostics.OmniErrorCollector
import java.io.PrintWriter
import java.io.StringWriter
import java.util.ArrayDeque
import java.util.concurrent.Executors

enum class AxPluginErrorCategory {
    SHIZUKU_UNAVAILABLE,
    SHIZUKU_PERMISSION_DENIED,
    BINDER_CONNECTION_FAILURE,
    PLUGIN_INIT_FAILURE,
    UNSUPPORTED_PLUGIN_API,
    MISSING_PLUGIN_COMPONENT,
    PLUGIN_PROCESS_CRASH,
    WEBUI_BRIDGE_UNAVAILABLE,
    SERVICE_TIMEOUT,
    INCOMPATIBLE_ANDROID_VERSION
}

enum class AxPluginConnectionState {
    CONNECTED,
    CONNECTING,
    DISCONNECTED,
    SHIZUKU_UNAVAILABLE,
    PERMISSION_DENIED,
    BRIDGE_DISABLED,
    ERROR
}

data class AxPluginDiagnosticEvent(
    val timestampMs: Long,
    val pluginId: String,
    val operation: String,
    val category: AxPluginErrorCategory,
    val message: String,
    val stackTrace: String? = null
)

object AxPluginDiagnostics {

    private const val TAG = "AxPluginRuntime"
    private const val MAX_EVENTS = 100
    private const val MAX_STACK_CHARS = 2048

    private val lock = Any()
    private val events = ArrayDeque<AxPluginDiagnosticEvent>(MAX_EVENTS)
    private val diagnosticExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "AxPluginDiagnostics").apply { isDaemon = true }
    }

    fun record(
        pluginId: String,
        operation: String,
        category: AxPluginErrorCategory,
        message: String,
        throwable: Throwable? = null
    ): AxPluginDiagnosticEvent {
        val safePluginId = sanitizeIdentifier(pluginId)
        val safeOp = sanitizeIdentifier(operation)
        val safeMsg = sanitizeMessage(message)
        val stack = throwable?.let(::formatStackTrace)

        val event = AxPluginDiagnosticEvent(
            timestampMs = System.currentTimeMillis(),
            pluginId = safePluginId,
            operation = safeOp,
            category = category,
            message = safeMsg,
            stackTrace = stack
        )

        synchronized(lock) {
            if (events.size >= MAX_EVENTS) {
                events.removeFirst()
            }
            events.addLast(event)
        }

        // Forward raw message asynchronously so OmniErrorCollector applies full privacy redaction off the caller thread.
        runCatching {
            diagnosticExecutor.execute {
                runCatching {
                    OmniErrorCollector.capture(
                        module = DiagnosticModule.AX_PLUGIN,
                        operation = safeOp,
                        message = message,
                        errorCode = category.name,
                        logs = stack.orEmpty(),
                        throwable = throwable,
                        targetPackage = safePluginId,
                    )
                }
            }
        }

        logSafely(event, throwable)
        return event
    }

    fun recentEvents(pluginId: String? = null, limit: Int = 25): List<AxPluginDiagnosticEvent> {
        synchronized(lock) {
            val filtered = if (pluginId.isNullOrBlank()) {
                events.toList()
            } else {
                events.filter { it.pluginId == pluginId }
            }
            return filtered.takeLast(limit.coerceAtLeast(1))
        }
    }

    fun clear() {
        synchronized(lock) {
            events.clear()
        }
    }

    internal fun sanitizeMessage(raw: String): String {
        return raw
            .replace(Regex("""(?i)(token|password|secret|authorization|bearer)\s*[:=]\s*\S+"""), "$1=[REDACTED]")
            .replace('\n', ' ')
            .replace('\r', ' ')
            .trim()
            .take(512)
    }

    private fun sanitizeIdentifier(raw: String): String {
        return raw.trim().ifBlank { "unknown" }.take(96)
    }

    private fun formatStackTrace(t: Throwable): String {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        return sw.toString().take(MAX_STACK_CHARS)
    }

    private fun logSafely(event: AxPluginDiagnosticEvent, throwable: Throwable?) {
        val line = "[pkg=${event.pluginId}][op=${event.operation}][cat=${event.category.name}] ${event.message}"
        runCatching {
            if (throwable != null) {
                Log.w(TAG, line, throwable)
            } else {
                Log.w(TAG, line)
            }
        }
    }
}
