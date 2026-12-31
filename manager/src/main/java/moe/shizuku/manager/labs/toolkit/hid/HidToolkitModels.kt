// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.hid

import androidx.compose.runtime.Immutable

/**
 * Benign categories for local HID / hardware key testing.
 */
enum class HidKeyCategory(val label: String) {
    NAVIGATION("Navigation"),
    MEDIA("Media"),
    EDITING("Editing"),
}

/**
 * Allowlisted benign Android key preset (no scripted sequences or offensive payloads).
 */
@Immutable
data class HidKeyPreset(
    val keyCode: Int,
    val label: String,
    val keyName: String,
    val category: HidKeyCategory,
)

/**
 * Immutable record of a single locally observed or simulated key event.
 */
@Immutable
data class HidKeyEventLog(
    val id: Long,
    val timestampMs: Long,
    val action: String,
    val keyName: String,
    val keyCode: Int,
    val scanCode: Int,
    val sourceLabel: String,
    val allowlisted: Boolean,
)

/**
 * Static catalog of benign navigation, media, and editing keys using standard Android KeyEvent codes.
 */
object HidKeyPresets {
    val all: List<HidKeyPreset> = listOf(
        HidKeyPreset(19, "Up", "KEYCODE_DPAD_UP", HidKeyCategory.NAVIGATION),
        HidKeyPreset(20, "Down", "KEYCODE_DPAD_DOWN", HidKeyCategory.NAVIGATION),
        HidKeyPreset(21, "Left", "KEYCODE_DPAD_LEFT", HidKeyCategory.NAVIGATION),
        HidKeyPreset(22, "Right", "KEYCODE_DPAD_RIGHT", HidKeyCategory.NAVIGATION),
        HidKeyPreset(23, "Center", "KEYCODE_DPAD_CENTER", HidKeyCategory.NAVIGATION),
        HidKeyPreset(4, "Back", "KEYCODE_BACK", HidKeyCategory.NAVIGATION),
        HidKeyPreset(3, "Home", "KEYCODE_HOME", HidKeyCategory.NAVIGATION),
        HidKeyPreset(24, "Vol +", "KEYCODE_VOLUME_UP", HidKeyCategory.MEDIA),
        HidKeyPreset(25, "Vol -", "KEYCODE_VOLUME_DOWN", HidKeyCategory.MEDIA),
        HidKeyPreset(164, "Mute", "KEYCODE_VOLUME_MUTE", HidKeyCategory.MEDIA),
        HidKeyPreset(85, "Play/Pause", "KEYCODE_MEDIA_PLAY_PAUSE", HidKeyCategory.MEDIA),
        HidKeyPreset(66, "Enter", "KEYCODE_ENTER", HidKeyCategory.EDITING),
        HidKeyPreset(62, "Space", "KEYCODE_SPACE", HidKeyCategory.EDITING),
        HidKeyPreset(61, "Tab", "KEYCODE_TAB", HidKeyCategory.EDITING),
        HidKeyPreset(67, "Backspace", "KEYCODE_DEL", HidKeyCategory.EDITING),
    )
}
