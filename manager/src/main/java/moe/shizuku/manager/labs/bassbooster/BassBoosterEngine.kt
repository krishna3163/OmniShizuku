// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.bassbooster

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.shizuku.manager.labs.common.AudioDspForegroundService
import moe.shizuku.manager.labs.common.AudioEffectOwnershipCoordinator
import moe.shizuku.manager.labs.common.AudioSessionTracker
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class BassPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val strengthPercent: Int,
    val bandOffsets: List<Int> = listOf(0, 0, 0, 0, 0),
    val isBuiltIn: Boolean = false
)

@Serializable
data class BassBoosterSettings(
    val enabled: Boolean = false,
    val strengthPercent: Int = 40,
    val activePresetName: String = "Balanced Bass",
    val bandOffsets: List<Int> = listOf(2, 2, 1, 0, 0),
    val customPresets: List<BassPreset> = emptyList()
)

object BassBoosterEngine {
    private const val PREFS_NAME = "lab_bass_booster_prefs"
    private const val KEY_SETTINGS = "settings_json"
    private const val MIN_BAND_OFFSET = -6
    private const val MAX_BAND_OFFSET = 6
    private const val DEFAULT_BAND_COUNT = 5
    private val json = Json { ignoreUnknownKeys = true }

    private data class SessionEffects(
        var bassBoost: BassBoost? = null,
        var equalizer: Equalizer? = null
    )

    private val sessionEffects = ConcurrentHashMap<Int, SessionEffects>()

    @Volatile
    private var activeSettings: BassBoosterSettings? = null
    @Volatile
    private var appContext: Context? = null

    val bandLabels = listOf("31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz")

    val builtInPresets = listOf(
        BassPreset("deep", "Deep Bass", 75, listOf(6, 5, 3, 1, 0), true),
        BassPreset("punchy", "Punchy Bass", 65, listOf(3, 5, 4, 2, 0), true),
        BassPreset("balanced", "Balanced Bass", 40, listOf(2, 2, 1, 0, 0), true),
        BassPreset("soft", "Soft Bass", 25, listOf(1, 2, 1, 0, 0), true),
        BassPreset("club", "Club Bass", 80, listOf(6, 6, 4, 2, 1), true),
        BassPreset("cinema", "Cinema Bass", 70, listOf(5, 4, 2, 1, 0), true)
    )

    init {
        AudioEffectOwnershipCoordinator.registerReleaseCallback(
            AudioEffectOwnershipCoordinator.Owner.BASS_BOOSTER
        ) {
            release()
        }
        AudioSessionTracker.registerListener { sessions ->
            val current = activeSettings
            if (current != null && current.enabled) {
                syncAllSessions(sessions, current)
            }
        }
    }

    fun normalizeBandOffsets(offsets: List<Int>, targetSize: Int = DEFAULT_BAND_COUNT): List<Int> {
        val safeSize = targetSize.coerceAtLeast(1)
        return List(safeSize) { idx ->
            offsets.getOrElse(idx) { 0 }.coerceIn(MIN_BAND_OFFSET, MAX_BAND_OFFSET)
        }
    }

    fun formatCenterFreq(millihertz: Int): String {
        val hz = millihertz / 1000f
        return if (hz >= 1000f) {
            val khz = hz / 1000f
            if (khz % 1f == 0f) "${khz.toInt()} kHz"
            else String.format(Locale.US, "%.1f kHz", khz)
        } else {
            "${hz.toInt()} Hz"
        }
    }

    @Synchronized
    fun getActiveBandLabels(): List<String> {
        val eq = sessionEffects[0]?.equalizer ?: sessionEffects.values.firstOrNull { it.equalizer != null }?.equalizer
            ?: return bandLabels
        return runCatching {
            val count = eq.numberOfBands.toInt().coerceIn(1, DEFAULT_BAND_COUNT)
            List(count) { idx -> formatCenterFreq(eq.getCenterFreq(idx.toShort())) }
        }.getOrDefault(bandLabels)
    }

    fun loadSettings(context: Context): BassBoosterSettings {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SETTINGS, null) ?: return BassBoosterSettings()
        val decoded = runCatching { json.decodeFromString<BassBoosterSettings>(raw) }
            .getOrDefault(BassBoosterSettings())
        return sanitizeSettings(decoded)
    }

    fun saveSettings(context: Context, settings: BassBoosterSettings) {
        val sanitized = sanitizeSettings(settings)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SETTINGS, json.encodeToString(sanitized))
            .apply()
    }

    private fun sanitizeSettings(settings: BassBoosterSettings): BassBoosterSettings {
        return settings.copy(
            strengthPercent = settings.strengthPercent.coerceIn(0, 100),
            bandOffsets = normalizeBandOffsets(settings.bandOffsets)
        )
    }

    @Synchronized
    fun apply(
        context: Context,
        settings: BassBoosterSettings,
        persist: Boolean = true
    ): Result<String> = runCatching {
        appContext = context.applicationContext
        AudioSessionTracker.ensureStarted(context)
        val sanitized = sanitizeSettings(settings)
        if (!sanitized.enabled) {
            release()
            if (persist) saveSettings(context, sanitized)
            return@runCatching "Bass Booster disabled"
        }

        AudioEffectOwnershipCoordinator.acquire(AudioEffectOwnershipCoordinator.Owner.BASS_BOOSTER)
        activeSettings = sanitized

        val targetSessions = buildSet {
            add(0)
            addAll(AudioSessionTracker.currentSessions())
        }
        val (bbOk, eqOk, strengthSupported, lastError) = syncAllSessions(targetSessions, sanitized)

        if (!bbOk && !eqOk) {
            release()
            if (persist) saveSettings(context, sanitized.copy(enabled = false))
            throw lastError ?: IllegalStateException("BassBoost and Equalizer effects are unavailable on this device")
        }

        if (persist) saveSettings(context, sanitized)
        AudioDspForegroundService.sync(context, true, "Bass Booster active (${sanitized.strengthPercent}%)")

        val appCount = (sessionEffects.keys - 0).size
        val sessionSuffix = if (appCount > 0) " + $appCount app session(s)" else ""
        val clipSuffix = if (sanitized.strengthPercent > 80) " — clipping warning" else ""
        when {
            bbOk && eqOk && strengthSupported ->
                "Bass Boost active (${sanitized.strengthPercent}%$sessionSuffix$clipSuffix)"
            bbOk && eqOk ->
                "Bass Boost active (fixed hardware strength; EQ active$sessionSuffix$clipSuffix)"
            !bbOk && eqOk ->
                "Bass Boost active in Equalizer fallback (${sanitized.strengthPercent}%$sessionSuffix$clipSuffix)"
            else ->
                "Bass Boost active (${sanitized.strengthPercent}%, EQ unavailable$sessionSuffix$clipSuffix)"
        }
    }

    private data class SyncSummary(
        val bbOk: Boolean,
        val eqOk: Boolean,
        val strengthSupported: Boolean,
        val lastError: Throwable?
    )

    @Synchronized
    private fun syncAllSessions(sessions: Set<Int>, sanitized: BassBoosterSettings): SyncSummary {
        val wanted = buildSet {
            add(0)
            addAll(sessions)
        }
        sessionEffects.keys.toList().forEach { sid ->
            if (sid !in wanted) {
                sessionEffects.remove(sid)?.let { releaseHolder(it) }
            }
        }
        var anyBbOk = false
        var anyEqOk = false
        var anyStrengthSupported = false
        var lastError: Throwable? = null

        wanted.forEach { sid ->
            val holder = sessionEffects.getOrPut(sid) { SessionEffects() }
            val bbRes = tryApplyBassBoost(sid, holder, sanitized.strengthPercent) { supported ->
                if (supported) anyStrengthSupported = true
            }
            if (bbRes.isSuccess) anyBbOk = true else if (sid == 0 || lastError == null) lastError = bbRes.exceptionOrNull()

            val eqRes = tryApplyEqualizer(sid, holder, sanitized.bandOffsets)
            if (eqRes.isSuccess) anyEqOk = true else if (sid == 0 && lastError == null) lastError = eqRes.exceptionOrNull()
        }
        return SyncSummary(anyBbOk, anyEqOk, anyStrengthSupported, lastError)
    }

    private fun tryApplyBassBoost(
        sessionId: Int,
        holder: SessionEffects,
        strengthPercent: Int,
        onStrengthSupport: (Boolean) -> Unit
    ): Result<Unit> {
        repeat(2) { attempt ->
            val result = runCatching {
                val bb = holder.bassBoost ?: BassBoost(0, sessionId).also { holder.bassBoost = it }
                val supported = bb.strengthSupported
                onStrengthSupport(supported)
                if (supported) {
                    val strength = (strengthPercent.coerceIn(0, 100) * 10).toShort()
                    bb.setStrength(strength)
                }
                bb.enabled = true
            }
            if (result.isSuccess) return result
            releaseBassBoost(holder)
            if (attempt == 1) return result
        }
        return Result.failure(IllegalStateException("BassBoost initialization failed"))
    }

    private fun tryApplyEqualizer(
        sessionId: Int,
        holder: SessionEffects,
        bandOffsets: List<Int>
    ): Result<Unit> {
        repeat(2) { attempt ->
            val result = runCatching {
                val eq = holder.equalizer ?: Equalizer(0, sessionId).also { holder.equalizer = it }
                val range = eq.bandLevelRange
                val min = range[0].toInt()
                val max = range[1].toInt()
                val bands = eq.numberOfBands.toInt()
                val normalized = normalizeBandOffsets(bandOffsets, bands)
                for (idx in 0 until bands) {
                    val level = (normalized[idx] * 150).coerceIn(min, max).toShort()
                    eq.setBandLevel(idx.toShort(), level)
                }
                eq.enabled = true
            }
            if (result.isSuccess) return result
            releaseEqualizer(holder)
            if (attempt == 1) return result
        }
        return Result.failure(IllegalStateException("Equalizer initialization failed"))
    }

    @Synchronized
    fun release() {
        activeSettings = null
        sessionEffects.values.forEach { releaseHolder(it) }
        sessionEffects.clear()
        AudioEffectOwnershipCoordinator.release(AudioEffectOwnershipCoordinator.Owner.BASS_BOOSTER)
        appContext?.let { AudioDspForegroundService.sync(it, false) }
    }

    private fun releaseHolder(holder: SessionEffects) {
        releaseBassBoost(holder)
        releaseEqualizer(holder)
    }

    private fun releaseBassBoost(holder: SessionEffects) {
        runCatching {
            holder.bassBoost?.enabled = false
            holder.bassBoost?.release()
        }
        holder.bassBoost = null
    }

    private fun releaseEqualizer(holder: SessionEffects) {
        runCatching {
            holder.equalizer?.enabled = false
            holder.equalizer?.release()
        }
        holder.equalizer = null
    }
}
