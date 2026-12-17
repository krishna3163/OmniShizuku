// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import moe.shizuku.manager.feature.registry.FeatureRegistry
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
    fun redactsSensitiveTelephonyIdentifiersFromLogs() {
        val raw = "imei=356938035643809 iccid=89910009001234567890 phone=+91 98765 43210"
        val cleaned = GhostNetworkManager.redactTelephonyLog(raw)
        assertFalse(cleaned.contains("356938035643809"))
        assertFalse(cleaned.contains("89910009001234567890"))
        assertFalse(cleaned.contains("98765 43210"))
    }
}
