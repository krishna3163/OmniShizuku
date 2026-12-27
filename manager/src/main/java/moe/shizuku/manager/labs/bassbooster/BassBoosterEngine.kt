// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.bassbooster

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.shizuku.manager.labs.common.AudioEffectOwnershipCoordinator
import java.util.Locale
import java.util.UUID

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
    private var bassBoost: BassBoost? = null
    private var equalizer: Equalizer? = null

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
        val eq = equalizer ?: return bandLabels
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
        val sanitized = sanitizeSettings(settings)
        if (!sanitized.enabled) {
            release()
            if (persist) saveSettings(context, sanitized)
            return@runCatching "Bass Booster disabled"
        }

        AudioEffectOwnershipCoordinator.acquire(AudioEffectOwnershipCoordinator.Owner.BASS_BOOSTER)

        var lastError: Throwable? = null
        var strengthSupported = false
        val bbOk = tryApplyBassBoost(sanitized.strengthPercent) { supported ->
            strengthSupported = supported
        }.onFailure { lastError = it }.isSuccess

        val eqOk = tryApplyEqualizer(sanitized.bandOffsets)
            .onFailure { if (lastError == null) lastError = it }
            .isSuccess

        if (!bbOk && !eqOk) {
            release()
            if (persist) saveSettings(context, sanitized.copy(enabled = false))
            throw lastError ?: IllegalStateException("BassBoost and Equalizer effects are unavailable on this device")
        }

        if (persist) saveSettings(context, sanitized)

        val clipSuffix = if (sanitized.strengthPercent > 80) " — clipping warning" else ""
        when {
            bbOk && eqOk && strengthSupported ->
                "Bass Boost active (${sanitized.strengthPercent}%$clipSuffix)"
            bbOk && eqOk ->
                "Bass Boost active (fixed hardware strength; EQ active$clipSuffix)"
            !bbOk && eqOk ->
                "Bass Boost active in Equalizer fallback (${sanitized.strengthPercent}%$clipSuffix)"
            else ->
                "Bass Boost active (${sanitized.strengthPercent}%, EQ unavailable$clipSuffix)"
        }
    }

    private fun tryApplyBassBoost(
        strengthPercent: Int,
        onStrengthSupport: (Boolean) -> Unit
    ): Result<Unit> {
        repeat(2) { attempt ->
            val result = runCatching {
                val bb = bassBoost ?: BassBoost(0, 0).also { bassBoost = it }
                val supported = bb.strengthSupported
                onStrengthSupport(supported)
                if (supported) {
                    val strength = (strengthPercent.coerceIn(0, 100) * 10).toShort()
                    bb.setStrength(strength)
                }
                bb.enabled = true
            }
            if (result.isSuccess) return result
            releaseBassBoost()
            if (attempt == 1) return result
        }
        return Result.failure(IllegalStateException("BassBoost initialization failed"))
    }

    private fun tryApplyEqualizer(bandOffsets: List<Int>): Result<Unit> {
        repeat(2) { attempt ->
            val result = runCatching {
                val eq = equalizer ?: Equalizer(0, 0).also { equalizer = it }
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
            releaseEqualizer()
            if (attempt == 1) return result
        }
        return Result.failure(IllegalStateException("Equalizer initialization failed"))
    }

    @Synchronized
    fun release() {
        releaseBassBoost()
        releaseEqualizer()
        AudioEffectOwnershipCoordinator.release(AudioEffectOwnershipCoordinator.Owner.BASS_BOOSTER)
    }

    private fun releaseBassBoost() {
        runCatching {
            bassBoost?.enabled = false
            bassBoost?.release()
        }
        bassBoost = null
    }

    private fun releaseEqualizer() {
        runCatching {
            equalizer?.enabled = false
            equalizer?.release()
        }
        equalizer = null
    }
}
