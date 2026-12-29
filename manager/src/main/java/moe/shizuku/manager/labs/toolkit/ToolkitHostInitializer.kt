package moe.shizuku.manager.labs.toolkit

import java.util.concurrent.locks.ReentrantLock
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

    private val attemptLock = ReentrantLock()

    fun ensureInitialized(
        loadCatalogCount: () -> Int = { ToolkitCatalog.entries.size }
    ): ToolkitInitState {
        val current = _state.value
        if (current is ToolkitInitState.Ready) {
            return current
        }
        if (!attemptLock.tryLock()) {
            return _state.value
        }

        return try {
            val acquiredState = _state.value
            if (acquiredState is ToolkitInitState.Ready) {
                return acquiredState
            }
            _state.value = ToolkitInitState.Initializing
            val count = loadCatalogCount()
            val ready = ToolkitInitState.Ready(registeredToolCount = count)
            _state.value = ready
            ready
        } catch (e: IllegalStateException) {
            val failed = ToolkitInitState.Failed(
                reason = e.message?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
            )
            _state.value = failed
            failed
        } catch (e: RuntimeException) {
            val failed = ToolkitInitState.Failed(
                reason = e.message?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
            )
            _state.value = failed
            failed
        } finally {
            attemptLock.unlock()
        }
    }

    internal fun resetForTesting() {
        attemptLock.lock()
        try {
            _state.value = ToolkitInitState.Uninitialized
        } finally {
            attemptLock.unlock()
        }
    }
}
