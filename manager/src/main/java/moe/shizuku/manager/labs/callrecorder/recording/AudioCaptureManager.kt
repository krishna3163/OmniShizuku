package moe.shizuku.manager.labs.callrecorder.recording

import android.content.Context
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import moe.shizuku.manager.labs.callrecorder.domain.model.AudioQualityPreset
import moe.shizuku.manager.labs.callrecorder.domain.model.AudioSourceOption
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingFormat
import java.io.File

/**
 * Low-level wrapper around official Android [MediaRecorder].
 * Handles API-level constructor differences (API 31+), codec fallback,
 * amplitude sampling, pause/resume, and guaranteed release on error.
 */
class AudioCaptureManager(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null
    private var activeConfig: StartConfig? = null
    private var actualSource: AudioSourceOption = AudioSourceOption.VOICE_RECOGNITION
    private var actualFormat: RecordingFormat = RecordingFormat.AAC_M4A
    private val triedSources = mutableSetOf<AudioSourceOption>()

    data class StartConfig(
        val outputFile: File,
        val format: RecordingFormat,
        val quality: AudioQualityPreset,
        val audioSource: AudioSourceOption
    )

    data class StartOutcome(
        val file: File,
        val usedSource: AudioSourceOption,
        val usedFormat: RecordingFormat,
        val fallbackNote: String? = null
    )

    @Synchronized
    fun start(config: StartConfig): Result<StartOutcome> {
        releaseInternal()
        triedSources.clear()
        activeConfig = config

        val resolvedFormat = config.format.resolveSupported(Build.VERSION.SDK_INT)
        val audioMode = (context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.mode
        val inCellularCall = audioMode == AudioManager.MODE_IN_CALL
        val sourceCandidates = buildList {
            if (inCellularCall && config.audioSource == AudioSourceOption.VOICE_COMMUNICATION) {
                // Android's Telephony HAL silences VOICE_COMMUNICATION during cellular MODE_IN_CALL.
                add(AudioSourceOption.VOICE_RECOGNITION)
                add(AudioSourceOption.MIC)
            }
            add(config.audioSource)
            if (AudioSourceOption.VOICE_RECOGNITION !in this) {
                add(AudioSourceOption.VOICE_RECOGNITION)
            }
            if (AudioSourceOption.MIC !in this) {
                add(AudioSourceOption.MIC)
            }
            if (AudioSourceOption.VOICE_COMMUNICATION !in this) {
                add(AudioSourceOption.VOICE_COMMUNICATION)
            }
        }

        var lastError: Throwable? = null
        for ((index, candidate) in sourceCandidates.withIndex()) {
            triedSources.add(candidate)
            val attempt = tryStartWith(config.outputFile, resolvedFormat, config.quality, candidate)
            if (attempt.isSuccess) {
                val note = if (index > 0) {
                    if (inCellularCall && config.audioSource == AudioSourceOption.VOICE_COMMUNICATION) {
                        "Cellular call active: switched from Voice Communication to ${candidate.displayName} to avoid call-audio muting."
                    } else {
                        "${config.audioSource.displayName} was unavailable on this device; fell back to ${candidate.displayName}."
                    }
                } else if (resolvedFormat != config.format) {
                    "${config.format.displayName} requires Android 10+; using ${resolvedFormat.displayName}."
                } else {
                    null
                }
                return Result.success(
                    StartOutcome(
                        file = config.outputFile,
                        usedSource = candidate,
                        usedFormat = resolvedFormat,
                        fallbackNote = note
                    )
                )
            }
            lastError = attempt.exceptionOrNull()
        }

        safeDelete(config.outputFile)
        return Result.failure(lastError ?: IllegalStateException("Unable to initialize MediaRecorder."))
    }

    /**
     * Hot-swaps to an untried fallback audio source when the current source produces pure silence.
     */
    @Synchronized
    fun failoverNextSource(): Result<StartOutcome>? {
        val config = activeConfig ?: return null
        val file = activeFile ?: return null
        val candidates = listOf(
            AudioSourceOption.VOICE_RECOGNITION,
            AudioSourceOption.MIC,
            AudioSourceOption.VOICE_COMMUNICATION
        ).filter { it !in triedSources }
        if (candidates.isEmpty()) return null

        val prevSource = actualSource
        val resolvedFormat = config.format.resolveSupported(Build.VERSION.SDK_INT)
        releaseInternal()

        var lastError: Throwable? = null
        for (candidate in candidates) {
            triedSources.add(candidate)
            val attempt = tryStartWith(file, resolvedFormat, config.quality, candidate)
            if (attempt.isSuccess) {
                return Result.success(
                    StartOutcome(
                        file = file,
                        usedSource = candidate,
                        usedFormat = resolvedFormat,
                        fallbackNote = "No audio detected on ${prevSource.displayName}; switched to ${candidate.displayName}."
                    )
                )
            }
            lastError = attempt.exceptionOrNull()
        }
        return Result.failure(lastError ?: IllegalStateException("All fallback audio sources failed."))
    }

    private fun tryStartWith(
        outputFile: File,
        format: RecordingFormat,
        quality: AudioQualityPreset,
        source: AudioSourceOption
    ): Result<Unit> = runCatching {
        outputFile.parentFile?.mkdirs()
        val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context.applicationContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        try {
            instance.setAudioSource(source.sourceConstant)
            instance.setOutputFormat(format.outputFormat)
            instance.setAudioEncoder(format.audioEncoder)
            instance.setAudioChannels(1)
            instance.setAudioSamplingRate(
                if (format == RecordingFormat.AMR_WB_3GP) 16_000 else quality.sampleRateHz
            )
            instance.setAudioEncodingBitRate(
                if (format == RecordingFormat.AMR_WB_3GP) 23_850 else quality.bitRateBps
            )
            instance.setOutputFile(outputFile.absolutePath)
            instance.prepare()
            instance.start()
            recorder = instance
            activeFile = outputFile
            actualSource = source
            actualFormat = format
        } catch (t: Throwable) {
            runCatching { instance.reset() }
            runCatching { instance.release() }
            safeDelete(outputFile)
            throw t
        }
    }

    @Synchronized
    fun pause(): Result<Unit> = runCatching {
        val active = recorder ?: error("No active recorder to pause.")
        active.pause()
    }

    @Synchronized
    fun resume(): Result<Unit> = runCatching {
        val active = recorder ?: error("No active recorder to resume.")
        active.resume()
    }

    @Synchronized
    fun stop(): Result<File?> = runCatching {
        val file = activeFile
        val active = recorder
        recorder = null
        activeFile = null
        if (active != null) {
            try {
                active.stop()
            } finally {
                runCatching { active.reset() }
                runCatching { active.release() }
            }
        }
        if (file != null && (!file.exists() || file.length() == 0L)) {
            safeDelete(file)
            null
        } else {
            file
        }
    }

    @Synchronized
    fun sampleNormalizedAmplitude(): Float {
        val active = recorder ?: return 0f
        return runCatching {
            (active.maxAmplitude / 32767f).coerceIn(0f, 1f)
        }.getOrDefault(0f)
    }

    @Synchronized
    fun abort() {
        val file = activeFile
        releaseInternal()
        safeDelete(file)
    }

    private fun releaseInternal() {
        val active = recorder
        recorder = null
        activeFile = null
        if (active != null) {
            runCatching { active.stop() }
            runCatching { active.reset() }
            runCatching { active.release() }
        }
    }

    private fun safeDelete(file: File?) {
        if (file != null && file.exists()) {
            runCatching { file.delete() }
        }
    }
}
