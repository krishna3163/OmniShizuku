// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.hid

/**
 * Pure-Kotlin validator enforcing a strict allowlist of benign navigation, media, and editing keys.
 * Contains no DuckyScript, macro scripting, or shell-command generation logic.
 */
object HidKeyValidator {

    const val MAX_LOG_ENTRIES = 50
    const val MAX_LABEL_LENGTH = 64

    val ALLOWLISTED_KEYCODES: Set<Int> = HidKeyPresets.all.mapTo(linkedSetOf()) { it.keyCode }

    fun isAllowlistedKeyCode(keyCode: Int): Boolean = keyCode in ALLOWLISTED_KEYCODES

    fun validateAllowlistedKeyCode(keyCode: Int): Result<HidKeyPreset> {
        val preset = HidKeyPresets.all.firstOrNull { it.keyCode == keyCode }
            ?: return Result.failure(
                IllegalArgumentException("Key code $keyCode is not in the benign test allowlist.")
            )
        return Result.success(preset)
    }

    fun sanitizeLabel(input: String, maxLength: Int = MAX_LABEL_LENGTH): String {
        val cleaned = input.filter { ch ->
            ch.code in 0x20..0x7E
        }.trim()
        return if (cleaned.length > maxLength) cleaned.take(maxLength) else cleaned
    }

    fun formatEventSummary(event: HidKeyEventLog): String =
        "${event.action} ${event.keyName} (code=${event.keyCode}, scan=${event.scanCode}, src=${event.sourceLabel})"
}
