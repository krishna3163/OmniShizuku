package moe.shizuku.manager.labs.callrecorder.detection

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDetectionState
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDirection

/**
 * Pure, thread-safe state machine translating standard Android telephony state
 * transitions into [CallDetectionState].
 *
 * Events:
 * - IDLE -> RINGING -> OFFHOOK  => Incoming call
 * - IDLE -> OFFHOOK             => Outgoing call
 * - RINGING -> IDLE             => Missed / unanswered call ended (wasActiveCall = false)
 * - OFFHOOK -> IDLE             => Active call ended (wasActiveCall = true)
 */
object CallDetectionManager {

    enum class RawTelephonyState {
        IDLE,
        RINGING,
        OFFHOOK
    }

    data class TransitionResult(
        val newState: CallDetectionState,
        val callStarted: CallDirection? = null,
        val callEnded: Boolean = false,
        val wasActiveCall: Boolean = false
    )

    private val lock = Any()
    private val _state = MutableStateFlow<CallDetectionState>(CallDetectionState.Idle)
    val state: StateFlow<CallDetectionState> = _state.asStateFlow()

    private var lastRawState: RawTelephonyState = RawTelephonyState.IDLE
    private var lastRingingLabel: String? = null
    private var activeCall: CallDetectionState.Active? = null

    fun onRawStateChanged(
        rawState: RawTelephonyState,
        label: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): TransitionResult = synchronized(lock) {
        val result = computeTransition(
            previousRaw = lastRawState,
            previousRingingLabel = lastRingingLabel,
            nextRaw = rawState,
            nextLabel = label,
            nowMs = nowMs,
            currentActive = activeCall
        )
        lastRawState = rawState
        lastRingingLabel = when (rawState) {
            RawTelephonyState.RINGING -> label ?: lastRingingLabel
            RawTelephonyState.IDLE -> null
            RawTelephonyState.OFFHOOK -> lastRingingLabel
        }
        activeCall = result.newState as? CallDetectionState.Active
        _state.value = result.newState
        result
    }

    fun markUnavailable() = synchronized(lock) {
        lastRawState = RawTelephonyState.IDLE
        lastRingingLabel = null
        activeCall = null
        _state.value = CallDetectionState.Unavailable
    }

    fun restoreIfIdle(persistedRaw: RawTelephonyState, persistedLabel: String?) = synchronized(lock) {
        if (lastRawState == RawTelephonyState.IDLE && activeCall == null && persistedRaw != RawTelephonyState.IDLE) {
            lastRawState = persistedRaw
            lastRingingLabel = persistedLabel
        }
    }

    fun reset() = synchronized(lock) {
        lastRawState = RawTelephonyState.IDLE
        lastRingingLabel = null
        activeCall = null
        _state.value = CallDetectionState.Idle
    }

    /**
     * Pure transition evaluator (directly unit-testable without Android framework).
     */
    fun computeTransition(
        previousRaw: RawTelephonyState,
        previousRingingLabel: String?,
        nextRaw: RawTelephonyState,
        nextLabel: String?,
        nowMs: Long,
        currentActive: CallDetectionState.Active? = null
    ): TransitionResult {
        if (previousRaw == nextRaw) {
            return TransitionResult(
                newState = when (nextRaw) {
                    RawTelephonyState.IDLE -> CallDetectionState.Idle
                    RawTelephonyState.RINGING -> CallDetectionState.Ringing(nextLabel ?: previousRingingLabel)
                    RawTelephonyState.OFFHOOK -> currentActive ?: CallDetectionState.Active(
                        direction = if (previousRingingLabel != null) CallDirection.INCOMING else CallDirection.OUTGOING,
                        label = nextLabel ?: previousRingingLabel,
                        startedAtMs = nowMs
                    )
                }
            )
        }

        return when (nextRaw) {
            RawTelephonyState.RINGING -> TransitionResult(
                newState = CallDetectionState.Ringing(nextLabel)
            )
            RawTelephonyState.OFFHOOK -> {
                val direction = if (previousRaw == RawTelephonyState.RINGING) {
                    CallDirection.INCOMING
                } else {
                    CallDirection.OUTGOING
                }
                TransitionResult(
                    newState = CallDetectionState.Active(
                        direction = direction,
                        label = nextLabel ?: previousRingingLabel,
                        startedAtMs = nowMs
                    ),
                    callStarted = direction
                )
            }
            RawTelephonyState.IDLE -> TransitionResult(
                newState = CallDetectionState.Idle,
                callEnded = previousRaw == RawTelephonyState.OFFHOOK || previousRaw == RawTelephonyState.RINGING,
                wasActiveCall = previousRaw == RawTelephonyState.OFFHOOK
            )
        }
    }
}
