package moe.shizuku.manager.labs.toolkit

import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Explicit lifecycle state so callers can verify readiness instead of assuming success.
 */
sealed interface ToolkitInitState {
    data object Uninitialized : ToolkitInitState
    data object Initializing : ToolkitInitState
    data class Ready(val registeredToolCount: Int) : ToolkitInitState
    data class Failed(val reason: String) : ToolkitInitState
}

/**
 * Thread-safe, idempotent initializer for the clean-room Labs Toolkit host shell.
 * Supports retry after failure and exposes a read-only [StateFlow] of readiness.
 */
object ToolkitHostInitializer {

    private val _state = MutableStateFlow<ToolkitInitState>(ToolkitInitState.Uninitialized)
    val state: StateFlow<ToolkitInitState> = _state.asStateFlow()

    private val activeAttempt = AtomicReference<Boolean>(false)

    fun ensureInitialized(
        loadCatalogCount: () -> Int = { ToolkitCatalog.entries.size }
    ): ToolkitInitState {
        val current = _state.value
        if (current is ToolkitInitState.Ready) {
            return current
        }
        if (!activeAttempt.compareAndSet(false, true)) {
            return _state.value
        }

        _state.value = ToolkitInitState.Initializing
        return try {
            val count = loadCatalogCount()
            val ready = ToolkitInitState.Ready(registeredToolCount = count)
            _state.value = ready
            ready
        } catch (t: Throwable) {
            val failed = ToolkitInitState.Failed(
                reason = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
            )
            _state.value = failed
            failed
        } finally {
            activeAttempt.set(false)
        }
    }

    internal fun resetForTesting() {
        activeAttempt.set(false)
        _state.value = ToolkitInitState.Uninitialized
    }
}
