// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import moe.shizuku.manager.feature.registry.FeatureRegistry
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabOperationLogEntry
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.ui.Detail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GhostNetworkControllerTest {

    @Test
    fun registeredInLabToolIdDetailAndFeatureRegistry() {
        assertEquals("ghostnetwork", LabToolId.GHOST_NETWORK_CONTROLLER.shortCode)
        assertTrue(Detail.entries.contains(Detail.GHOST_NETWORK_CONTROLLER))
        assertTrue(FeatureRegistry.all.any { it.detail == Detail.GHOST_NETWORK_CONTROLLER })
    }

    @Test
    fun builtInCatalogContainsSevenProfilesAndValidatesCleanly() {
        assertEquals(7, GhostNetworkPresetCatalog.builtInPresets.size)
        for (preset in GhostNetworkPresetCatalog.builtInPresets) {
            assertNull(GhostNetworkPresetCatalog.validatePreset(preset))
        }
    }

    @Test
    fun rejectsUnsafePresetOperationsAndShellInjectionJson() {
        val unsafe = GhostNetworkPresetCatalog.builtInPresets.first().copy(
            applyOperations = listOf(
                GhostOperationSpec("bad", AllowedGhostOperationType.SET_CELLULAR_CALL_POLICY, targetValue = "off", touchesEmergencyPath = true)
            )
        )
        assertNotNull(GhostNetworkPresetCatalog.validatePreset(unsafe))
        assertNotNull(GhostNetworkPresetCatalog.rejectUnsafeImportJson("{\"command\":\"rm -rf /\"}"))
    }

    @Test
    fun classifiesOemsAndLegacyApiProperly() {
        assertEquals(GhostOemFamily.PIXEL_AOSP, GhostNetworkManager.classifyOem("Google", 35))
        assertEquals(GhostOemFamily.SAMSUNG_ONE_UI, GhostNetworkManager.classifyOem("Samsung", 34))
        assertEquals(GhostOemFamily.XIAOMI_HYPER_OS, GhostNetworkManager.classifyOem("Xiaomi", 35))
        assertEquals(GhostOemFamily.ONEPLUS_OXYGEN_OS, GhostNetworkManager.classifyOem("OnePlus", 34))
        assertEquals(GhostOemFamily.VIVO_IQOO, GhostNetworkManager.classifyOem("iQOO", 34))
        assertEquals(GhostOemFamily.LEGACY_ANDROID, GhostNetworkManager.classifyOem("Google", 29))
    }

    @Test
    fun snapshotSha256IntegrityDetectsTampering() {
        val hash = GhostNetworkManager.computeSnapshotIntegritySha256(
            "stock-pixel",
            listOf(0),
            mapOf("preferred_network_mode0" to "26")
        )
        val snap = GhostSnapshot(
            snapshotId = "s1",
            createdAtMs = 1000L,
            presetId = "stock-pixel",
            targetSlots = listOf(0),
            simFingerprints = mapOf(0 to "fp"),
            capturedValues = mapOf("preferred_network_mode0" to "26"),
            integritySha256 = hash,
            isCommittedActive = true
        )
        assertTrue(GhostNetworkManager.verifySnapshotIntegrity(snap))
        assertFalse(GhostNetworkManager.verifySnapshotIntegrity(snap.copy(capturedValues = mapOf("preferred_network_mode0" to "1"))))
    }

    @Test
    fun overnightScheduleEvaluatesEveningAndNextMorning() {
        val w = GhostScheduleWindow("night", "Night", 23, 0, 7, 30, setOf(1))
        assertTrue(GhostNetworkManager.isScheduleWindowActive(w, 1, 23, 15))
        assertTrue(GhostNetworkManager.isScheduleWindowActive(w, 2, 6, 45))
        assertFalse(GhostNetworkManager.isScheduleWindowActive(w, 2, 8, 0))
    }

    @Test
    fun countsOverlappingOvernightAndSameDayScheduleConflicts() {
        val vm = GhostNetworkViewModel()
        val night1 = GhostScheduleWindow("n1", "Night 1", 23, 0, 7, 30, setOf(1))
        val earlyMorningNextDay = GhostScheduleWindow("m1", "Morning", 6, 0, 9, 0, setOf(2))
        val afternoon = GhostScheduleWindow("a1", "Afternoon", 12, 0, 14, 0, setOf(2))
        assertEquals(1, vm.countScheduleConflicts(listOf(night1, earlyMorningNextDay)))
        assertEquals(0, vm.countScheduleConflicts(listOf(night1, afternoon)))
    }

    @Test
    fun filterHistoryByRetentionExcludesExpiredAndOtherTools() {
        val vm = GhostNetworkViewModel()
        val now = 100L * 86_400_000L
        val recent = LabOperationLogEntry(
            timestampMs = now - 2L * 86_400_000L,
            toolId = LabToolId.GHOST_NETWORK_CONTROLLER,
            action = "Recent",
            target = "stock-pixel",
            mode = ExecutionMode.SHIZUKU,
            success = true,
            summary = "ok"
        )
        val expired = recent.copy(timestampMs = now - 10L * 86_400_000L, action = "Expired")
        val otherTool = recent.copy(toolId = LabToolId.FREEZER, action = "Other")
        val filtered = vm.filterHistoryByRetention(listOf(recent, expired, otherTool), retentionDays = 7, nowMs = now)
        assertEquals(1, filtered.size)
        assertEquals("Recent", filtered.first().action)
    }

    @Test
    fun redactsSensitiveTelephonyIdentifiersFromLogs() {
        val raw = "imei=356938035643809 iccid=89910009001234567890 phone=+91 98765 43210"
        val cleaned = GhostNetworkManager.redactTelephonyLog(raw)
        assertFalse(cleaned.contains("356938035643809"))
        assertFalse(cleaned.contains("89910009001234567890"))
        assertFalse(cleaned.contains("98765 43210"))
    }

    @Test
    fun rejectsChainedCommandsInCustomPresetSaveValidation() {
        val vm = GhostNetworkViewModel()

        val onError = vm.validateCustomPresetCommands(
            onList = listOf("settings get global airplane_mode_on; id"),
            offList = emptyList()
        )
        assertNotNull(onError)

        val offError = vm.validateCustomPresetCommands(
            onList = listOf("settings get global airplane_mode_on"),
            offList = listOf("settings get global airplane_mode_on && whoami")
        )
        assertNotNull(offError)

        val ampError = vm.validateCustomPresetCommands(
            onList = listOf("settings get global airplane_mode_on & id"),
            offList = emptyList()
        )
        assertNotNull(ampError)

        val validError = vm.validateCustomPresetCommands(
            onList = listOf("settings get global airplane_mode_on"),
            offList = listOf("settings get global mobile_data")
        )
        assertNull(validError)
    }
}
