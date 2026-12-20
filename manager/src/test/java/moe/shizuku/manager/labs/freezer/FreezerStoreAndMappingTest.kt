// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * Copyright (C) 2026 OmniShizuku Contributors
 */

package moe.shizuku.manager.labs.freezer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FreezerStoreAndMappingTest {

    @Test
    fun presetsJson_roundTripsAndRejectsFutureSchema() {
        val preset = FreezerPreset(
            id = "battery-1",
            name = "Battery Saver",
            type = FreezerPresetType.BATTERY_SAVER,
            targetPackages = setOf("com.example.a", "com.example.b"),
            createdAtMs = 100L,
            updatedAtMs = 200L
        )
        val encoded = FreezerUpgradeStore.encodePresetsJson(listOf(preset))
        val decoded = FreezerUpgradeStore.decodePresetsJson(encoded)

        assertEquals(1, decoded.size)
        assertEquals("battery-1", decoded[0].id)
        assertEquals(setOf("com.example.a", "com.example.b"), decoded[0].targetPackages)

        val futureJson = """[{"schemaVersion":99,"id":"x","name":"Future","type":"CUSTOM","targetPackages":["com.example.c"]}]"""
        assertTrue(FreezerUpgradeStore.decodePresetsJson(futureJson).isEmpty())
        assertTrue(FreezerUpgradeStore.decodePresetsJson("{corrupt").isEmpty())
    }

    @Test
    fun historyJson_roundTripsAndSanitizesControlChars() {
        val entry = FreezerHistoryEntry(
            id = "h1",
            packageName = "com.example.app",
            appLabel = "Example",
            action = FreezerOperationAction.FREEZE,
            timestampMs = 500L,
            executionMode = "SHIZUKU",
            succeeded = false,
            isAutomated = false,
            errorSummary = "Line 1\nLine 2\tTab"
        )
        val encoded = FreezerUpgradeStore.encodeHistoryJson(listOf(entry))
        val decoded = FreezerUpgradeStore.decodeHistoryJson(encoded)

        assertEquals(1, decoded.size)
        assertEquals("Line 1 Line 2 Tab", decoded[0].errorSummary)
        assertTrue(FreezerUpgradeStore.decodeHistoryJson("not-json").isEmpty())
    }
}
