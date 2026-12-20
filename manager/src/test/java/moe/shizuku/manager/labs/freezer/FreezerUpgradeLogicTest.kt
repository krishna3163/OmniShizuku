// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * Copyright (C) 2026 OmniShizuku Contributors
 */

package moe.shizuku.manager.labs.freezer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreezerUpgradeLogicTest {

    private val sampleApps = listOf(
        FreezerAppSnapshot(
            packageName = "com.android.systemui",
            label = "System UI",
            isFrozen = false,
            isSystemApp = true,
            isSystemProtected = true
        ),
        FreezerAppSnapshot(
            packageName = "com.example.auth",
            label = "Authenticator",
            isFrozen = false,
            isSystemApp = false,
            isUserProtected = true,
            isFavorite = true
        ),
        FreezerAppSnapshot(
            packageName = "com.example.social",
            label = "Social App",
            isFrozen = true,
            isSystemApp = false,
            isFavorite = true,
            versionName = "2.1.0",
            lastManagedTimestampMs = 200L
        ),
        FreezerAppSnapshot(
            packageName = "com.example.game",
            label = "Arcade Game",
            isFrozen = false,
            isSystemApp = false,
            versionName = "1.0.3",
            lastManagedTimestampMs = 100L
        )
    )

    @Test
    fun computeStats_reflectsActualSnapshotCounts() {
        val stats = FreezerLogic.computeStats(
            apps = sampleApps,
            selectedPackages = setOf("com.example.social", "com.example.missing")
        )

        assertEquals(4, stats.totalCount)
        assertEquals(1, stats.frozenCount)
        assertEquals(3, stats.unfrozenCount)
        assertEquals(2, stats.protectedCount)
        assertEquals(1, stats.selectedCount)
    }

    @Test
    fun filterAndSort_filtersByCategoryAndSearchQuery() {
        assertEquals(
            listOf("com.example.social"),
            FreezerLogic.filterAndSort(sampleApps, "", FreezerDashboardFilter.FROZEN, FreezerUpgradeSortOrder.NAME_ASC)
                .map { it.packageName }
        )
        assertEquals(
            listOf("com.example.auth", "com.android.systemui"),
            FreezerLogic.filterAndSort(sampleApps, "", FreezerDashboardFilter.PROTECTED, FreezerUpgradeSortOrder.NAME_ASC)
                .map { it.packageName }
        )
        assertEquals(
            listOf("com.example.social"),
            FreezerLogic.filterAndSort(sampleApps, "2.1.0", FreezerDashboardFilter.ALL, FreezerUpgradeSortOrder.NAME_ASC)
                .map { it.packageName }
        )
        assertEquals(
            listOf("com.example.game"),
            FreezerLogic.filterAndSort(sampleApps, "  arcade ", FreezerDashboardFilter.USER, FreezerUpgradeSortOrder.NAME_ASC)
                .map { it.packageName }
        )
    }

    @Test
    fun filterAndSort_ordersByRecentAndFrozenState() {
        val recent = FreezerLogic.filterAndSort(
            sampleApps,
            "",
            FreezerDashboardFilter.USER,
            FreezerUpgradeSortOrder.RECENTLY_MANAGED
        )
        assertEquals("com.example.social", recent.first().packageName)

        val frozenFirst = FreezerLogic.filterAndSort(
            sampleApps,
            "",
            FreezerDashboardFilter.ALL,
            FreezerUpgradeSortOrder.FROZEN_FIRST
        )
        assertEquals("com.example.social", frozenFirst.first().packageName)
    }

    @Test
    fun planBatchOperation_alwaysExcludesProtectedAppsFromBatchFreeze() {
        val plan = FreezerLogic.planBatchOperation(
            apps = sampleApps,
            selectedPackages = setOf(
                "com.android.systemui",
                "com.example.auth",
                "com.example.social",
                "com.example.game"
            ),
            targetFrozen = true
        )

        assertEquals(listOf("com.example.game"), plan.eligiblePackages)
        assertEquals(
            listOf("com.android.systemui", "com.example.auth"),
            plan.skippedProtectedPackages
        )
        assertEquals(listOf("com.example.social"), plan.skippedAlreadyInTargetState)
        assertEquals(3, plan.skippedCount)
    }

    @Test
    fun canTogglePackage_blocksInFlightAndProtectedFreezes() {
        val systemApp = sampleApps[0]
        val userProtected = sampleApps[1]
        val game = sampleApps[3]

        assertTrue(FreezerLogic.canTogglePackage(systemApp, true, emptySet()) is FreezerToggleGuardResult.Blocked)
        assertTrue(FreezerLogic.canTogglePackage(userProtected, true, emptySet()) is FreezerToggleGuardResult.Blocked)
        assertTrue(FreezerLogic.canTogglePackage(game, true, setOf(game.packageName)) is FreezerToggleGuardResult.Blocked)
        assertTrue(FreezerLogic.canTogglePackage(game, true, emptySet()) is FreezerToggleGuardResult.Allowed)
    }

    @Test
    fun sanitizePreset_stripsProtectedAndBlankPackages() {
        val raw = FreezerPreset(
            id = "gaming",
            name = "  Gaming Mode  ",
            type = FreezerPresetType.GAMING,
            targetPackages = setOf("com.example.game", "com.android.systemui", "  ", "com.example.auth")
        )
        val sanitized = FreezerLogic.sanitizePreset(
            preset = raw,
            protectedPackages = setOf("com.android.systemui", "com.example.auth")
        )

        assertEquals("Gaming Mode", sanitized.name)
        assertEquals(setOf("com.example.game"), sanitized.targetPackages)
        assertEquals(FreezerPreset.CURRENT_SCHEMA_VERSION, sanitized.schemaVersion)
        assertTrue(FreezerLogic.validatePresetName(sanitized.name))
        assertFalse(FreezerLogic.validatePresetName("   "))
    }

    @Test
    fun sliderSpecs_useExpectedRangesAndUnits() {
        assertEquals("30 s", FreezerLogic.SCREEN_OFF_DELAY_SPEC.format(30f))
        assertEquals("300 s", FreezerLogic.SCREEN_OFF_DELAY_SPEC.format(999f))
        assertEquals("150 ms", FreezerLogic.BATCH_COOLDOWN_SPEC.format(140f))
    }
}
