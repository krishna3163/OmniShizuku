// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * Copyright (C) 2026 OmniShizuku Contributors
 */

package moe.shizuku.manager.labs.freezer

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreezerIntegrationTest {

    private class FakeGateway(
        var permission: Boolean = true,
        var modeLabel: String = "Shizuku",
        val states: MutableMap<String, Boolean?> = mutableMapOf(),
        val failPackages: Set<String> = emptySet(),
        val mismatchPackages: Set<String> = emptySet()
    ) : FreezerPackageGateway {
        override suspend fun hasPermission(): Boolean = permission
        override suspend fun currentExecutionModeLabel(): String = modeLabel
        override suspend fun queryPackageFrozenState(packageName: String): Boolean? = states[packageName]
        override suspend fun setPackageFrozen(packageName: String, frozen: Boolean): FreezerGatewayOutcome {
            if (packageName in failPackages) {
                return FreezerGatewayOutcome(false, modeLabel, "Command rejected")
            }
            if (packageName !in mismatchPackages) {
                states[packageName] = frozen
            }
            return FreezerGatewayOutcome(true, modeLabel)
        }
    }

    private val systemApp = FreezerAppSnapshot("com.android.systemui", "System UI", false, isSystemApp = true, isSystemProtected = true)
    private val userProtected = FreezerAppSnapshot("com.example.auth", "Auth", false, isSystemApp = false, isUserProtected = true)
    private val appA = FreezerAppSnapshot("com.example.a", "App A", false, isSystemApp = false)
    private val appB = FreezerAppSnapshot("com.example.b", "App B", false, isSystemApp = false)
    private val appC = FreezerAppSnapshot("com.example.c", "App C", true, isSystemApp = false)

    @Test
    fun executeSingle_succeedsOnlyWhenStateVerified() = runBlocking {
        val gateway = FakeGateway(states = mutableMapOf("com.example.a" to false))
        val executor = FreezerBatchExecutor(gateway, clockMs = { 100L }, idGenerator = { "id-1" })

        val result = executor.executeSingle(appA, targetFrozen = true)
        assertTrue(result.succeeded)
        assertEquals(true, result.verifiedFrozenState)
        assertEquals("Shizuku", result.executionModeLabel)
        assertTrue(result.historyEntry?.succeeded == true)
    }

    @Test
    fun executeSingle_failsOnVerificationMismatch() = runBlocking {
        val gateway = FakeGateway(
            states = mutableMapOf("com.example.a" to false),
            mismatchPackages = setOf("com.example.a")
        )
        val executor = FreezerBatchExecutor(gateway, clockMs = { 100L }, idGenerator = { "id-2" })

        val result = executor.executeSingle(appA, targetFrozen = true)
        assertFalse(result.succeeded)
        assertEquals(false, result.verifiedFrozenState)
        assertTrue(result.errorSummary?.contains("verification mismatch") == true)
    }

    @Test
    fun executeSingle_blocksProtectedAndMissingPermission() = runBlocking {
        val noPermGateway = FakeGateway(permission = false, states = mutableMapOf("com.example.a" to false))
        val executor = FreezerBatchExecutor(noPermGateway)

        assertFalse(executor.executeSingle(systemApp, targetFrozen = true).succeeded)
        assertFalse(executor.executeSingle(userProtected, targetFrozen = true).succeeded)
        assertFalse(executor.executeSingle(appA, targetFrozen = true).succeeded)
    }

    @Test
    fun executeBatch_handlesPartialFailuresAndSkipsProtected() = runBlocking {
        val gateway = FakeGateway(
            states = mutableMapOf(
                "com.example.a" to false,
                "com.example.b" to false,
                "com.example.c" to true
            ),
            failPackages = setOf("com.example.b")
        )
        val executor = FreezerBatchExecutor(gateway)
        val (result, history) = executor.executeBatch(
            apps = listOf(systemApp, userProtected, appA, appB, appC),
            selectedPackages = setOf(systemApp.packageName, userProtected.packageName, appA.packageName, appB.packageName, appC.packageName),
            targetFrozen = true,
            cooldownMs = 0L
        )

        assertEquals(listOf("com.example.a"), result.completedPackages)
        assertEquals(1, result.failedCount)
        assertTrue("com.example.b" in result.failedPackages)
        assertEquals(3, result.skippedCount)
        assertFalse(result.cancelled)
        assertEquals(2, history.size)
    }

    @Test
    fun executeBatch_stopsCleanlyWhenCancelled() = runBlocking {
        val gateway = FakeGateway(states = mutableMapOf("com.example.a" to false, "com.example.b" to false))
        val executor = FreezerBatchExecutor(gateway)
        var calls = 0
        val (result, _) = executor.executeBatch(
            apps = listOf(appA, appB),
            selectedPackages = setOf("com.example.a", "com.example.b"),
            targetFrozen = true,
            cooldownMs = 0L,
            isCancelled = { calls++ >= 1 }
        )

        assertTrue(result.cancelled)
        assertEquals(1, result.completedCount)
    }

    @Test
    fun emergencyRestore_andReconciliation_respectSystemProtectionAndDeviceAuthority() {
        val frozenSystem = systemApp.copy(isFrozen = true)
        val eligible = FreezerBatchExecutor.planEmergencyRestore(
            apps = listOf(frozenSystem, appA, appC),
            managedFrozenPackages = setOf(frozenSystem.packageName, appC.packageName)
        )
        assertEquals(setOf("com.example.c"), eligible)

        val discrepancies = FreezerBatchExecutor.reconcileWithDevice(
            apps = listOf(appA, appC),
            managedFrozenPackages = setOf("com.example.a")
        )
        assertEquals(2, discrepancies.size)
    }
}
