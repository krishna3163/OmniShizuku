// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class HapticPulse(
    val durationMs: Long = 45L,
    val pauseAfterMs: Long = 60L,
    val amplitude: Int = 180
)

@Serializable
data class HapticPattern(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val pulses: List<HapticPulse>,
    val repeat: Boolean = false,
    val isBuiltIn: Boolean = false,
    val description: String = ""
)

data class HapticHardwareInfo(
    val hasVibrator: Boolean,
    val hasAmplitudeControl: Boolean,
    val sdkInt: Int,
    val vibratorCount: Int
)

@Serializable
data class CustomHapticSettings(
    val enabled: Boolean = true,
    val globalIntensity: Int = 200,
    val durationScale: Float = 1.0f,
    val respectSystemSettings: Boolean = true,
    val customPatterns: List<HapticPattern> = emptyList()
)

object CustomHapticEngine {
    private const val PREFS_NAME = "lab_custom_haptic_prefs"
    private const val KEY_SETTINGS = "settings_json"
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    val builtInPatterns: List<HapticPattern> = listOf(
        HapticPattern("single_tap", "Single Tap", listOf(HapticPulse(25, 0, 220)), false, true, "Crisp single click"),
        HapticPattern("double_tap", "Double Tap", listOf(HapticPulse(25, 70, 220), HapticPulse(25, 0, 220)), false, true, "Quick double pulse"),
        HapticPattern("triple_tap", "Triple Tap", listOf(HapticPulse(20, 60, 210), HapticPulse(20, 60, 210), HapticPulse(20, 0, 210)), false, true, "Three quick taps"),
        HapticPattern("short_buzz", "Short Vibration", listOf(HapticPulse(75, 0, 190)), false, true, "Brief feedback buzz"),
        HapticPattern("long_buzz", "Long Vibration", listOf(HapticPulse(350, 0, 200)), false, true, "Sustained alert pulse"),
        HapticPattern("pulse", "Pulse Vibration", listOf(HapticPulse(60, 80, 160), HapticPulse(100, 80, 230), HapticPulse(60, 0, 160)), false, true, "Rising and falling pulse"),
        HapticPattern("strong", "Strong Vibration", listOf(HapticPulse(180, 0, 255)), false, true, "Maximum safe amplitude"),
        HapticPattern("soft", "Soft Vibration", listOf(HapticPulse(45, 0, 80)), false, true, "Subtle gentle tap"),
        HapticPattern("rhythmic", "Rhythmic", listOf(HapticPulse(40, 60, 180), HapticPulse(40, 60, 180), HapticPulse(90, 120, 240), HapticPulse(40, 0, 180)), false, true, "Beat-like sequence"),
        HapticPattern("notification", "Notification", listOf(HapticPulse(80, 100, 210), HapticPulse(120, 0, 230)), false, true, "Standard alert feel"),
        HapticPattern("incoming_call", "Incoming Call", listOf(HapticPulse(400, 250, 230), HapticPulse(400, 500, 230)), true, true, "Repeating ring pattern"),
        HapticPattern("touch_feedback", "Touch Feedback", listOf(HapticPulse(15, 0, 150)), false, true, "Light keyboard/UI tick")
    )

    fun getHardwareInfo(context: Context): HapticHardwareInfo {
        val vibrator = getVibrator(context)
        val count = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val vm = context.getSystemService(VibratorManager::class.java)
                vm?.vibratorIds?.size ?: 0
            }.getOrDefault(0)
        } else {
            if (vibrator?.hasVibrator() == true) 1 else 0
        }
        return HapticHardwareInfo(
            hasVibrator = vibrator?.hasVibrator() == true,
            hasAmplitudeControl = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.hasAmplitudeControl() == true
            } else false,
            sdkInt = Build.VERSION.SDK_INT,
            vibratorCount = count
        )
    }

    fun getVibrator(context: Context): Vibrator? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    fun loadSettings(context: Context): CustomHapticSettings {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SETTINGS, null) ?: return CustomHapticSettings()
        return runCatching { json.decodeFromString<CustomHapticSettings>(raw) }
            .getOrDefault(CustomHapticSettings())
    }

    fun saveSettings(context: Context, settings: CustomHapticSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SETTINGS, json.encodeToString(settings))
            .apply()
    }

    fun playPattern(
        context: Context,
        pattern: HapticPattern,
        intensityOverride: Int? = null,
        durationScale: Float = 1.0f
    ): Result<Unit> = runCatching {
        val vibrator = getVibrator(context) ?: error("No vibrator hardware detected")
        if (!vibrator.hasVibrator()) error("Device has no vibrator motor")
        if (pattern.pulses.isEmpty()) error("Pattern has no pulses")

        val safeScale = durationScale.coerceIn(0.25f, 3.0f)
        val timings = mutableListOf(0L)
        val amplitudes = mutableListOf(0)

        pattern.pulses.forEachIndexed { idx, pulse ->
            val dur = (pulse.durationMs.coerceIn(5L, 2000L) * safeScale).toLong().coerceAtLeast(5L)
            val baseAmp = intensityOverride ?: pulse.amplitude
            val amp = baseAmp.coerceIn(1, 255)
            timings.add(dur)
            amplitudes.add(amp)
            if (idx < pattern.pulses.lastIndex || pattern.repeat) {
                val pause = (pulse.pauseAfterMs.coerceIn(0L, 3000L) * safeScale).toLong()
                    .let { if (pattern.repeat && idx == pattern.pulses.lastIndex) it.coerceAtLeast(80L) else it }
                if (pause > 0L) {
                    timings.add(pause)
                    amplitudes.add(0)
                }
            }
        }

        val repeatIndex = if (pattern.repeat) 0 else -1
        vibrator.cancel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings.toLongArray(), amplitudes.toIntArray(), repeatIndex)
            } else {
                VibrationEffect.createWaveform(timings.toLongArray(), repeatIndex)
            }
            vibrator.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(timings.toLongArray(), repeatIndex)
        }
    }

    fun stop(context: Context) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.cancel()
            }
            getVibrator(context)?.cancel()
        }
    }
}
