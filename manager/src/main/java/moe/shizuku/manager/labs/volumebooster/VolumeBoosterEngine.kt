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
import moe.shizuku.manager.labs.common.AudioDspForegroundService
import moe.shizuku.manager.labs.common.AudioEffectOwnershipCoordinator
import moe.shizuku.manager.labs.common.AudioSessionTracker
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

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
    private const val DEFAULT_ON_PERCENT = 25
    private val json = Json { ignoreUnknownKeys = true }
    private val enhancers = ConcurrentHashMap<Int, LoudnessEnhancer>()

    @Volatile
    private var activeBoostEnabled = false
    @Volatile
    private var activeGainMb = 0
    @Volatile
    private var appContext: Context? = null

    init {
        AudioEffectOwnershipCoordinator.registerReleaseCallback(
            AudioEffectOwnershipCoordinator.Owner.VOLUME_BOOSTER
        ) {
            releaseEnhancer()
        }
        AudioSessionTracker.registerListener { sessions ->
            if (activeBoostEnabled && activeGainMb > 0) {
                syncSessions(sessions, activeGainMb)
            }
        }
    }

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

    @Synchronized
    fun applyBoost(context: Context, enabled: Boolean, boostPercent: Int): Result<String> = runCatching {
        appContext = context.applicationContext
        AudioSessionTracker.ensureStarted(context)
        val rawPct = boostPercent.coerceIn(0, 100)
        val effectivePct = if (enabled && rawPct == 0) DEFAULT_ON_PERCENT else rawPct
        val targetMb = (effectivePct * MAX_SAFE_GAIN_MB) / 100
        if (!enabled || targetMb == 0) {
            releaseEnhancer()
            val store = loadStore(context)
            saveStore(context, store.copy(boostEnabled = false, boostPercent = rawPct))
            return@runCatching "DSP loudness boost disabled"
        }
        AudioEffectOwnershipCoordinator.acquire(AudioEffectOwnershipCoordinator.Owner.VOLUME_BOOSTER)
        activeBoostEnabled = true
        activeGainMb = targetMb

        val targetSessions = buildSet {
            add(0)
            addAll(AudioSessionTracker.currentSessions())
        }
        syncSessions(targetSessions, targetMb)
        if (enhancers.isEmpty()) {
            releaseEnhancer()
            error("LoudnessEnhancer unavailable on this device")
        }

        val store = loadStore(context)
        saveStore(context, store.copy(boostEnabled = true, boostPercent = effectivePct))
        AudioDspForegroundService.sync(context, true, "Volume Booster active (+${"%.1f".format(targetMb / 100f)} dB)")
        val appCount = (enhancers.keys - 0).size
        val sessionSuffix = if (appCount > 0) " + $appCount app session(s)" else ""
        "DSP loudness boost active (+${"%.1f".format(targetMb / 100f)} dB$sessionSuffix, capped for safety)"
    }

    @Synchronized
    private fun syncSessions(sessions: Set<Int>, targetMb: Int) {
        val wanted = buildSet {
            add(0)
            addAll(sessions)
        }
        enhancers.keys.toList().forEach { sid ->
            if (sid !in wanted) {
                enhancers.remove(sid)?.let { inst ->
                    runCatching {
                        inst.enabled = false
                        inst.release()
                    }
                }
            }
        }
        wanted.forEach { sid ->
            runCatching {
                val inst = enhancers[sid] ?: LoudnessEnhancer(sid).also { enhancers[sid] = it }
                inst.setTargetGain(targetMb)
                inst.enabled = true
            }.onFailure {
                enhancers.remove(sid)?.let { old -> runCatching { old.release() } }
            }
        }
    }

    @Synchronized
    fun releaseEnhancer() {
        activeBoostEnabled = false
        activeGainMb = 0
        enhancers.values.forEach { inst ->
            runCatching {
                inst.enabled = false
                inst.release()
            }
        }
        enhancers.clear()
        AudioEffectOwnershipCoordinator.release(AudioEffectOwnershipCoordinator.Owner.VOLUME_BOOSTER)
        appContext?.let { AudioDspForegroundService.sync(it, false) }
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
