// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * Copyright (C) 2026 OmniShizuku Contributors
 */

package moe.shizuku.manager.labs.freezer

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.common.PermissionStatus

/**
 * Production [FreezerPackageGateway] adapter backed directly by the existing
 * [FreezerRepository], [LabOperationEngine], and Android [PackageManager].
 *
 * Keeps privileged execution inside the established App Freezer repository without
 * introducing a duplicate shell/Binder command runner.
 *
 * Callers should pass an explicit [applyFreezeCommand] delegate wired to
 * `FreezerRepository`'s existing freeze/unfreeze method when integrating inside
 * `FreezerScreen.kt`. Unfreeze/recovery defaults to [FreezerRepository.restorePreviousState].
 */
class FreezerRepositoryPackageGateway(
    private val context: Context,
    private val applyFreezeCommand: suspend (packageName: String, frozen: Boolean) -> LabOperationResult<Unit> =
        { pkg, frozen ->
            if (!frozen) {
                FreezerRepository.restorePreviousState(context.applicationContext, pkg)
            } else {
                LabOperationResult.Failure(
                    PermissionStatus.UNSUPPORTED_ANDROID_VERSION,
                    "Bind applyFreezeCommand to FreezerRepository's existing freeze method."
                )
            }
        }
) : FreezerPackageGateway {

    private val appContext = context.applicationContext

    override suspend fun hasPermission(): Boolean = withContext(Dispatchers.IO) {
        val capability = FreezerRepository.checkCapability(appContext)
        capability.status == PermissionStatus.AVAILABLE
    }

    override suspend fun currentExecutionModeLabel(): String = withContext(Dispatchers.IO) {
        val capability = FreezerRepository.checkCapability(appContext)
        capability.activeMode?.name ?: "UNAVAILABLE"
    }

    /**
     * Queries the authoritative Android package state for a single package without
     * reloading every installed application on the device.
     *
     * Returns `null` if the package is no longer installed.
     */
    override suspend fun queryPackageFrozenState(packageName: String): Boolean? =
        withContext(Dispatchers.IO) {
            if (!LabOperationEngine.validatePackageName(packageName)) {
                return@withContext null
            }
            val pm = appContext.packageManager
            val info = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(packageName, 0)
                }
            } catch (_: PackageManager.NameNotFoundException) {
                return@withContext null
            }

            val isSuspended = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                (info.flags and ApplicationInfo.FLAG_SUSPENDED) != 0
            } else {
                false
            }
            !info.enabled || isSuspended
        }

    override suspend fun setPackageFrozen(
        packageName: String,
        frozen: Boolean
    ): FreezerGatewayOutcome = withContext(Dispatchers.IO) {
        if (!LabOperationEngine.validatePackageName(packageName)) {
            return@withContext FreezerGatewayOutcome(
                commandSucceeded = false,
                executionModeLabel = currentExecutionModeLabel(),
                errorMessage = "Invalid package name."
            )
        }

        val modeLabel = currentExecutionModeLabel()
        when (val result = applyFreezeCommand(packageName, frozen)) {
            is LabOperationResult.Success -> FreezerGatewayOutcome(
                commandSucceeded = true,
                executionModeLabel = modeLabel
            )
            is LabOperationResult.Failure -> FreezerGatewayOutcome(
                commandSucceeded = false,
                executionModeLabel = modeLabel,
                errorMessage = result.message
            )
        }
    }
}

/**
 * Maps an existing repository [FreezableApp] into the immutable [FreezerAppSnapshot]
 * consumed by Phase 4A/4B reusable Compose panels.
 */
fun FreezableApp.toSnapshot(
    userProtectedPackages: Set<String>,
    favoritePackages: Set<String>,
    recentManagedTimestamps: Map<String, Long>
): FreezerAppSnapshot {
    return FreezerAppSnapshot(
        packageName = packageName,
        label = appName,
        isFrozen = isFrozen,
        isSystemApp = isSystemApp(),
        isUserProtected = packageName in userProtectedPackages,
        isSystemProtected = isProtectedCritical,
        isFavorite = packageName in favoritePackages,
        versionName = versionName.takeIf { it.isNotBlank() },
        installerPackageName = installerPackage,
        lastManagedTimestampMs = recentManagedTimestamps[packageName]
    )
}

/**
 * Loads authoritative installed app snapshots using [FreezerRepository.loadInstalledApps]
 * combined with persisted Phase 4B preferences from [FreezerUpgradeStore].
 */
suspend fun loadUpgradedFreezerSnapshots(context: Context): List<FreezerAppSnapshot> =
    withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val installed = FreezerRepository.loadInstalledApps(appContext)
        val stateStore = FreezerRepository.loadState(appContext)
        val userProtected = FreezerUpgradeStore.loadUserProtectedPackages(appContext)
        val favorites = FreezerUpgradeStore.loadFavoritePackages(appContext)

        installed.map { app ->
            app.toSnapshot(
                userProtectedPackages = userProtected,
                favoritePackages = favorites,
                recentManagedTimestamps = stateStore.recentFrozenTimestamps
            )
        }
    }

private fun FreezableApp.isSystemApp(): Boolean {
    return category.name == "SYSTEM"
}
