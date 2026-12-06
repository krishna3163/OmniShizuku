package moe.shizuku.plugin.shizutools.audio

import android.content.Context
import android.content.pm.PackageManager
import android.app.AppOpsManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.Manifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.common.util.PackageNameValidator
import moe.shizuku.plugin.core.ShizukuShell

data class AudioStreamInfo(
    val streamType: Int,
    val name: String,
    val currentVolume: Int,
    val maxVolume: Int,
    val minVolume: Int,
    val isMuted: Boolean,
    val supported: Boolean = true
)

data class AudioOutputDevice(
    val id: Int,
    val name: String,
    val typeName: String,
    val isSink: Boolean,
    val sampleRates: List<Int>,
    val channelCounts: List<Int>
)

data class AudioDiagnostics(
    val audioServiceAvailable: Boolean,
    val volumeFixed: Boolean,
    val audioMode: Int,
    val ringerMode: Int,
    val musicActive: Boolean,
    val microphonePermissionGranted: Boolean,
    val outputSampleRate: String?
)

data class RecordingPermissionStatus(
    val recordAudioGranted: Boolean,
    val phoneStateGranted: Boolean,
    val recordAudioAppOpMode: Int?,
    val phoneStateAppOpMode: Int?
)

object AudioMasterManager {

    val STREAMS = listOf(
        AudioManager.STREAM_MUSIC to "Media & Music",
        AudioManager.STREAM_RING to "Ring Tone",
        AudioManager.STREAM_NOTIFICATION to "Notifications",
        AudioManager.STREAM_ALARM to "Alarm",
        AudioManager.STREAM_VOICE_CALL to "Voice Call",
        AudioManager.STREAM_SYSTEM to "System Sounds",
        AudioManager.STREAM_DTMF to "DTMF"
    )

    fun getStreamVolumes(context: Context): List<AudioStreamInfo> {
        val am = context.getSystemService(AudioManager::class.java) ?: return emptyList()
        val streams = buildList {
            addAll(STREAMS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(AudioManager.STREAM_ASSISTANT to "Assistant")
                add(AudioManager.STREAM_ACCESSIBILITY to "Accessibility")
            }
        }
        return streams.map { (stream, name) ->
            try {
                val max = am.getStreamMaxVolume(stream)
                val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    am.getStreamMinVolume(stream)
                } else {
                    0
                }
                AudioStreamInfo(
                    streamType = stream,
                    name = name,
                    currentVolume = am.getStreamVolume(stream),
                    maxVolume = max,
                    minVolume = min,
                    isMuted = am.isStreamMute(stream)
                )
            } catch (_: IllegalArgumentException) {
                AudioStreamInfo(stream, name, 0, 0, 0, true, supported = false)
            }
        }
    }

    suspend fun setStreamVolume(context: Context, stream: Int, volume: Int): Boolean = withContext(Dispatchers.IO) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val success = runCatching {
            am.setStreamVolume(stream, volume, 0)
            true
        }.getOrDefault(false)

        if (!success) {
            val cmd = ShizukuShell.run("cmd media_session volume --stream $stream --set $volume")
            cmd != null
        } else {
            true
        }
    }

    fun getOutputDevices(context: Context): List<AudioOutputDevice> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return devices.map { d ->
            val typeStr = when (d.type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
                AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Headphones"
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth Audio"
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth Call"
                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Audio"
                AudioDeviceInfo.TYPE_HDMI -> "HDMI"
                AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER -> "BLE Audio"
                else -> "Audio Device (${d.type})"
            }
            val name = d.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeStr
            AudioOutputDevice(
                id = d.id,
                name = name,
                typeName = typeStr,
                isSink = d.isSink,
                sampleRates = d.sampleRates.toList(),
                channelCounts = d.channelCounts.toList()
            )
        }
    }

    fun getDiagnostics(context: Context): AudioDiagnostics {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return AudioDiagnostics(false, false, 0, 0, false, false, null)
        val sampleRate = audio.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
            ?.toIntOrNull()
            ?.takeIf { it > 0 }
            ?.let { "$it Hz" }
        return AudioDiagnostics(
            audioServiceAvailable = true,
            volumeFixed = audio.isVolumeFixed,
            audioMode = audio.mode,
            ringerMode = audio.ringerMode,
            musicActive = audio.isMusicActive,
            microphonePermissionGranted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
            outputSampleRate = sampleRate
        )
    }

    fun inspectRecordingPermissions(context: Context, packageName: String): RecordingPermissionStatus? {
        if (!PackageNameValidator.isValid(packageName)) return null
        val applicationInfo = try {
            context.packageManager.getApplicationInfo(packageName, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            return null
        }
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return null
        val recordAudioMode = try {
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_RECORD_AUDIO, applicationInfo.uid, packageName)
        } catch (_: SecurityException) {
            null
        }
        val phoneStateMode = try {
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_READ_PHONE_STATE, applicationInfo.uid, packageName)
        } catch (_: SecurityException) {
            null
        }
        return RecordingPermissionStatus(
            recordAudioGranted = context.packageManager.checkPermission(
                Manifest.permission.RECORD_AUDIO,
                packageName
            ) == PackageManager.PERMISSION_GRANTED,
            phoneStateGranted = context.packageManager.checkPermission(
                Manifest.permission.READ_PHONE_STATE,
                packageName
            ) == PackageManager.PERMISSION_GRANTED,
            recordAudioAppOpMode = recordAudioMode,
            phoneStateAppOpMode = phoneStateMode
        )
    }

    fun playTestTone(): Boolean {
        val generator = try {
            ToneGenerator(AudioManager.STREAM_MUSIC, 75)
        } catch (_: IllegalArgumentException) {
            return false
        } catch (_: RuntimeException) {
            return false
        }
        val started = generator.startTone(ToneGenerator.TONE_PROP_BEEP, 500)
        if (!started) {
            generator.release()
            return false
        }
        Handler(Looper.getMainLooper()).postDelayed({ generator.release() }, 650L)
        return true
    }
}
