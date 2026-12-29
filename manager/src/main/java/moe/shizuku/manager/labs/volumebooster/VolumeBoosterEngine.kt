// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.volumebooster

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.shizuku.manager.labs.common.AudioEffectOwnershipCoordinator
import java.util.UUID

data class VolumeStreamState(
    val streamType: Int,
    val label: String,
    val current: Int,
    val min: Int,
    val max: Int
) {
    val percent: Int
        get() = if (max > min) ((current - min) * 100 / (max - min)).coerceIn(0, 100) else 0
}

@Serializable
data class VolumePreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val levelsByStream: Map<Int, Int>,
    val boostMb: Int = 0
)

@Serializable
data class VolumeBoosterStore(
    val boostEnabled: Boolean = false,
    val boostPercent: Int = 0,
    val presets: List<VolumePreset> = emptyList(),
    val history: List<String> = emptyList()
)

object VolumeBoosterEngine {
    private const val PREFS_NAME = "lab_volume_booster_prefs"
    private const val KEY_STORE = "store_json"
    private const val MAX_SAFE_GAIN_MB = 800 // +8 dB perceived DSP loudness cap
    private val json = Json { ignoreUnknownKeys = true }
    private var enhancer: LoudnessEnhancer? = null

    init {
        AudioEffectOwnershipCoordinator.registerReleaseCallback(
            AudioEffectOwnershipCoordinator.Owner.VOLUME_BOOSTER
        ) {
            releaseEnhancer()
        }
    }

    private val trackedStreams = listOf(
        AudioManager.STREAM_MUSIC to "Media",
        AudioManager.STREAM_RING to "Ring",
        AudioManager.STREAM_NOTIFICATION to "Notification",
        AudioManager.STREAM_ALARM to "Alarm",
        AudioManager.STREAM_SYSTEM to "System",
        AudioManager.STREAM_VOICE_CALL to "Voice Call"
    )

    fun readStreams(context: Context): List<VolumeStreamState> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptyList()
        return trackedStreams.map { (type, label) ->
            VolumeStreamState(
                streamType = type,
                label = label,
                current = am.getStreamVolume(type),
                min = runCatching { am.getStreamMinVolume(type) }.getOrDefault(0),
                max = am.getStreamMaxVolume(type).coerceAtLeast(1)
            )
        }
    }

    fun getOutputDevices(context: Context): List<String> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptyList()
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { dev ->
            val kind = when (dev.type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headphones"
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth Audio"
                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Audio"
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
                else -> "Output (${dev.type})"
            }
            val name = dev.productName?.toString()?.takeIf { it.isNotBlank() }
            if (name != null) "$kind · $name" else kind
        }.distinct()
    }

    fun setStreamVolume(context: Context, streamType: Int, value: Int, label: String = "Stream"): Result<Unit> = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: error("AudioManager unavailable")
        val max = am.getStreamMaxVolume(streamType)
        val clamped = value.coerceIn(0, max)
        am.setStreamVolume(streamType, clamped, 0)
        val store = loadStore(context)
        val entry = "$label set to ${(clamped * 100 / max.coerceAtLeast(1))}%"
        saveStore(context, store.copy(history = (listOf(entry) + store.history).take(20)))
    }

    fun applyBoost(context: Context, enabled: Boolean, boostPercent: Int): Result<String> = runCatching {
        val clampedPct = boostPercent.coerceIn(0, 100)
        val targetMb = (clampedPct * MAX_SAFE_GAIN_MB) / 100
        if (!enabled || targetMb == 0) {
            releaseEnhancer()
            val store = loadStore(context)
            saveStore(context, store.copy(boostEnabled = false, boostPercent = clampedPct))
            return@runCatching "DSP loudness boost disabled"
        }
        AudioEffectOwnershipCoordinator.acquire(AudioEffectOwnershipCoordinator.Owner.VOLUME_BOOSTER)
        val instance = enhancer ?: LoudnessEnhancer(0).also { enhancer = it }
        instance.setTargetGain(targetMb)
        instance.enabled = true
        val store = loadStore(context)
        saveStore(context, store.copy(boostEnabled = true, boostPercent = clampedPct))
        "DSP loudness boost active (+${"%.1f".format(targetMb / 100f)} dB, capped for safety)"
    }

    fun releaseEnhancer() {
        runCatching {
            enhancer?.enabled = false
            enhancer?.release()
        }
        enhancer = null
        AudioEffectOwnershipCoordinator.release(AudioEffectOwnershipCoordinator.Owner.VOLUME_BOOSTER)
    }

    fun loadStore(context: Context): VolumeBoosterStore {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_STORE, null) ?: return VolumeBoosterStore()
        return runCatching { json.decodeFromString<VolumeBoosterStore>(raw) }.getOrDefault(VolumeBoosterStore())
    }

    fun saveStore(context: Context, store: VolumeBoosterStore) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STORE, json.encodeToString(store))
            .apply()
    }
}
