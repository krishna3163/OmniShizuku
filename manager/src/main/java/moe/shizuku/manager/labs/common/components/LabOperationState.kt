// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * Copyright (C) 2026 OmniShizuku Contributors
 */

package moe.shizuku.manager.labs.common.components

import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round

/**
 * Structured lifecycle states for privileged and asynchronous Labs operations.
 */
enum class LabOperationState {
    IDLE,
    CHECKING_CAPABILITY,
    WAITING_FOR_PERMISSION,
    RUNNING,
    SUCCESS,
    FAILED,
    CANCELLED,
    ROLLING_BACK;

    val isBusy: Boolean
        get() = this == CHECKING_CAPABILITY ||
            this == WAITING_FOR_PERMISSION ||
            this == RUNNING ||
            this == ROLLING_BACK

    val isTerminal: Boolean
        get() = this == SUCCESS || this == FAILED || this == CANCELLED
}

/**
 * Semantic display status for Labs cards, controls, and feature badges.
 */
enum class LabCardStatus(val defaultLabel: String) {
    READY("Ready"),
    ACTIVE("Active"),
    WARNING("Warning"),
    UNSUPPORTED("Unsupported"),
    PERMISSION_REQUIRED("Permission required"),
    ERROR("Failed"),
    PAUSED("Paused")
}

/**
 * Immutable specification describing a validated platform-backed slider control.
 *
 * Keeps range clamping, step snapping, numeric parsing, and formatting pure Kotlin
 * so business logic can be unit-tested without an Android runtime.
 */
@Immutable
data class LabSliderSpec(
    val min: Float,
    val max: Float,
    val step: Float,
    val defaultValue: Float,
    val unit: String = "",
    val decimals: Int = 0
) {
    init {
        require(max > min) { "max ($max) must be greater than min ($min)" }
        require(step >= 0f) { "step ($step) must be non-negative" }
        require(decimals in 0..4) { "decimals ($decimals) must be in 0..4" }
    }

    val clampedDefault: Float
        get() = normalize(defaultValue)

    /**
     * Number of discrete intermediate stops for Compose [androidx.compose.material3.Slider].
     * Returns 0 for continuous sliders or when the step count would be excessive.
     */
    val sliderSteps: Int
        get() {
            if (step <= 0f) return 0
            val intervals = ((max - min) / step)
            val roundedIntervals = round(intervals).toInt()
            if (roundedIntervals <= 1 || roundedIntervals > 200) return 0
            return roundedIntervals - 1
        }

    /**
     * Clamps [raw] to [min]..[max] and snaps to the nearest [step] (when [step] > 0).
     */
    fun normalize(raw: Float): Float {
        if (raw.isNaN() || raw.isInfinite()) {
            return defaultValue.coerceIn(min, max)
        }
        val clamped = raw.coerceIn(min, max)
        val snapped = if (step > 0f) {
            val stepsFromMin = round((clamped - min) / step)
            (min + stepsFromMin * step).coerceIn(min, max)
        } else {
            clamped
        }
        val factor = 10.0.pow(decimals.toDouble())
        val rounded = (round(snapped.toDouble() * factor) / factor).toFloat()
        return if (abs(rounded) == 0f) 0f else rounded.coerceIn(min, max)
    }

    /**
     * Parses user-entered text into a normalized value, or returns null if invalid.
     */
    fun parseInput(text: String): Float? {
        val cleaned = text.trim()
            .let { if (unit.isNotBlank()) it.removeSuffix(unit).trim() else it }
            .replace(',', '.')
        val parsed = cleaned.toFloatOrNull() ?: return null
        if (parsed.isNaN() || parsed.isInfinite()) return null
        return normalize(parsed)
    }

    /**
     * Formats [value] consistently using [decimals] and [unit].
     */
    fun format(value: Float): String {
        val normalized = normalize(value)
        val numberText = if (decimals == 0) {
            round(normalized).toInt().toString()
        } else {
            String.format(Locale.US, "%.${decimals}f", normalized)
        }
        return if (unit.isBlank()) {
            numberText
        } else if (unit == "%" || unit == "x" || unit == "×") {
            "$numberText$unit"
        } else {
            "$numberText $unit"
        }
    }

    fun isDefault(value: Float): Boolean {
        val tolerance = if (decimals == 0) 0.5f else 0.5f * 10f.pow(-decimals)
        return abs(normalize(value) - clampedDefault) <= tolerance
    }
}

/**
 * Reusable preset descriptor for segmented selectors and preset pickers.
 */
@Immutable
data class LabProfilePreset<T>(
    val id: String,
    val label: String,
    val description: String = "",
    val payload: T
)
