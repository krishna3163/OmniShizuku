package moe.shizuku.manager.labs.callrecorder.playback

import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.shizuku.manager.labs.callrecorder.domain.model.CallRecordEntry
import moe.shizuku.manager.labs.callrecorder.domain.model.PlaybackState
import java.io.File

/**
 * Self-contained MediaPlayer wrapper with asynchronous preparation, seek,
 * pause/resume, progress updates, and stale-callback protection on stop/replace.
 */
class RecordingPlayerManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var prepared = false

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun togglePlay(entry: CallRecordEntry) {
        val current = _state.value
        val active = mediaPlayer
        if (current.activeRecordingId == entry.id && active != null && prepared) {
            if (active.isPlaying) {
                active.pause()
                progressJob?.cancel()
                _state.value = current.copy(isPlaying = false, positionMs = active.currentPosition.toLong())
            } else {
                active.start()
                _state.value = current.copy(isPlaying = true, errorMessage = null)
                startProgressUpdates()
            }
            return
        }
        startNew(entry)
    }

    private fun startNew(entry: CallRecordEntry) {
        stop()
        val file = File(entry.filePath)
        if (!file.exists() || !file.isFile || file.length() == 0L) {
            _state.value = PlaybackState(
                activeRecordingId = entry.id,
                errorMessage = "Recording file is missing or corrupted."
            )
            return
        }

        val player = MediaPlayer()
        mediaPlayer = player
        prepared = false
        _state.value = PlaybackState(
            activeRecordingId = entry.id,
            isPlaying = false,
            positionMs = 0L,
            durationMs = entry.durationMs,
            errorMessage = null
        )

        runCatching {
            player.setDataSource(file.absolutePath)
            player.setOnPreparedListener { ready ->
                if (mediaPlayer !== player) {
                    runCatching { ready.release() }
                    return@setOnPreparedListener
                }
                prepared = true
                ready.start()
                _state.value = PlaybackState(
                    activeRecordingId = entry.id,
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = ready.duration.toLong().coerceAtLeast(entry.durationMs),
                    errorMessage = null
                )
                startProgressUpdates()
            }
            player.setOnCompletionListener {
                if (mediaPlayer !== player) return@setOnCompletionListener
                progressJob?.cancel()
                _state.value = _state.value.copy(
                    isPlaying = false,
                    positionMs = 0L
                )
                runCatching { player.seekTo(0) }
            }
            player.setOnErrorListener { _, _, _ ->
                if (mediaPlayer !== player) return@setOnErrorListener true
                stop()
                _state.value = PlaybackState(
                    activeRecordingId = entry.id,
                    errorMessage = "Playback failed. File format may be unsupported or corrupted."
                )
                true
            }
            player.prepareAsync()
        }.onFailure { t ->
            if (mediaPlayer === player) {
                mediaPlayer = null
                prepared = false
            }
            runCatching { player.release() }
            _state.value = PlaybackState(
                activeRecordingId = entry.id,
                errorMessage = "Could not play recording: ${t.message ?: "unknown error"}."
            )
        }
    }

    fun seekTo(positionMs: Long) {
        val active = mediaPlayer ?: return
        if (!prepared) return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        runCatching { active.seekTo(clamped.toInt()) }
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        val active = mediaPlayer
        mediaPlayer = null
        prepared = false
        if (active != null) {
            runCatching { if (active.isPlaying) active.stop() }
            runCatching { active.release() }
        }
        _state.value = PlaybackState()
    }

    fun release() {
        stop()
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val active = mediaPlayer ?: break
                if (!prepared || !active.isPlaying) break
                _state.value = _state.value.copy(
                    positionMs = active.currentPosition.toLong(),
                    durationMs = active.duration.toLong().coerceAtLeast(_state.value.durationMs)
                )
                delay(200L)
            }
        }
    }
}
