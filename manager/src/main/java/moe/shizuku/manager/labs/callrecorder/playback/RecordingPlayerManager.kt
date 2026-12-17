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
 * Self-contained MediaPlayer wrapper with seek, pause/resume, progress updates,
 * and automatic cleanup on completion or error.
 */
class RecordingPlayerManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun togglePlay(entry: CallRecordEntry) {
        val current = _state.value
        val active = mediaPlayer
        if (current.activeRecordingId == entry.id && active != null) {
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
        runCatching {
            player.setDataSource(file.absolutePath)
            player.setOnCompletionListener {
                progressJob?.cancel()
                _state.value = _state.value.copy(
                    isPlaying = false,
                    positionMs = 0L
                )
                runCatching { player.seekTo(0) }
            }
            player.setOnErrorListener { _, _, _ ->
                stop()
                _state.value = PlaybackState(
                    activeRecordingId = entry.id,
                    errorMessage = "Playback failed. File format may be unsupported or corrupted."
                )
                true
            }
            player.prepare()
            player.start()
            mediaPlayer = player
            _state.value = PlaybackState(
                activeRecordingId = entry.id,
                isPlaying = true,
                positionMs = 0L,
                durationMs = player.duration.toLong().coerceAtLeast(entry.durationMs),
                errorMessage = null
            )
            startProgressUpdates()
        }.onFailure { t ->
            runCatching { player.release() }
            _state.value = PlaybackState(
                activeRecordingId = entry.id,
                errorMessage = "Could not play recording: ${t.message ?: "unknown error"}."
            )
        }
    }

    fun seekTo(positionMs: Long) {
        val active = mediaPlayer ?: return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        runCatching { active.seekTo(clamped.toInt()) }
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        val active = mediaPlayer
        mediaPlayer = null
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
                if (!active.isPlaying) break
                _state.value = _state.value.copy(
                    positionMs = active.currentPosition.toLong(),
                    durationMs = active.duration.toLong().coerceAtLeast(_state.value.durationMs)
                )
                delay(200L)
            }
        }
    }
}
