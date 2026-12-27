// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.bassbooster

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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

    fun loadSettings(context: Context): BassBoosterSettings {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SETTINGS, null) ?: return BassBoosterSettings()
        return runCatching { json.decodeFromString<BassBoosterSettings>(raw) }.getOrDefault(BassBoosterSettings())
    }

    fun saveSettings(context: Context, settings: BassBoosterSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SETTINGS, json.encodeToString(settings))
            .apply()
    }

    fun apply(context: Context, settings: BassBoosterSettings): Result<String> = runCatching {
        saveSettings(context, settings)
        if (!settings.enabled) {
            release()
            return@runCatching "Bass Booster disabled"
        }
        val bb = bassBoost ?: BassBoost(0, 0).also { bassBoost = it }
        if (bb.strengthSupported) {
            val strength = (settings.strengthPercent.coerceIn(0, 100) * 10).toShort()
            bb.setStrength(strength)
        }
        bb.enabled = true

        runCatching {
            val eq = equalizer ?: Equalizer(0, 0).also { equalizer = it }
            val range = eq.bandLevelRange
            val min = range[0].toInt()
            val max = range[1].toInt()
            val bands = eq.numberOfBands.toInt()
            settings.bandOffsets.take(bands).forEachIndexed { idx, offset ->
                val level = (offset * 150).coerceIn(min, max).toShort()
                eq.setBandLevel(idx.toShort(), level)
            }
            eq.enabled = true
        }
        if (settings.strengthPercent > 80) "Bass Boost active (${settings.strengthPercent}% — clipping warning)"
        else "Bass Boost active (${settings.strengthPercent}%)"
    }

    fun release() {
        runCatching {
            bassBoost?.enabled = false
            bassBoost?.release()
        }
        bassBoost = null
        runCatching {
            equalizer?.enabled = false
            equalizer?.release()
        }
        equalizer = null
    }
}
