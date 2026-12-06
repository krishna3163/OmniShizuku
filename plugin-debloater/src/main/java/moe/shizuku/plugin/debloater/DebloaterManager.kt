package moe.shizuku.plugin.debloater

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.plugin.core.ShizukuShell
import moe.shizuku.common.util.PackageNameValidator
import af.shizuku.common.util.UserHandleCompat

object DebloaterManager {
    private const val TAG = "DebloaterManager"

    suspend fun getInstalledApps(context: Context): List<DebloatApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val uadDb = UadRepository.getDatabase(context)

        val uninstalledPackages = getUninstalledForCurrentUser()

        val flags = PackageManager.GET_META_DATA or
                PackageManager.MATCH_UNINSTALLED_PACKAGES or
                PackageManager.MATCH_DISABLED_COMPONENTS

        val installedList = try {
            pm.getInstalledPackages(flags)
        } catch (e: Exception) {
            pm.getInstalledPackages(0)
        }

        val result = mutableListOf<DebloatApp>()
        val seenPackages = HashSet<String>()

        for (packageInfo in installedList) {
            val appInfo = packageInfo.applicationInfo ?: continue
            val pkg = appInfo.packageName
            seenPackages.add(pkg)

            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

            val state = when {
                uninstalledPackages.contains(pkg) -> AppState.UNINSTALLED
                !appInfo.enabled ||
                    (appInfo.flags and ApplicationInfo.FLAG_SUSPENDED) != 0 -> AppState.DISABLED
                else -> AppState.ACTIVE
            }

            val label = try {
                appInfo.loadLabel(pm).toString()
            } catch (e: Exception) {
                pkg
            }

            val icon = try {
                appInfo.loadIcon(pm)
            } catch (e: Exception) {
                null
            }

            val uadEntry = uadDb[pkg]
            val sourceFiles = buildList {
                appInfo.sourceDir?.let(::add)
                appInfo.splitSourceDirs?.forEach(::add)
            }
            val apkSizeBytes = sourceFiles.sumOf { path ->
                runCatching { File(path).length() }.getOrDefault(0L)
            }
            val installerPackage = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    pm.getInstallSourceInfo(pkg).installingPackageName
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstallerPackageName(pkg)
                }
            }.getOrNull()

            result.add(
                DebloatApp(
                    packageName = pkg,
                    label = label,
                    isSystem = isSystem,
                    state = state,
                    uadEntry = uadEntry,
                    icon = icon,
                    versionName = packageInfo.versionName,
                    installerPackage = installerPackage,
                    apkSizeBytes = apkSizeBytes,
                    firstInstallTime = packageInfo.firstInstallTime
                )
            )
        }

        // Add packages removed for this user that the package manager did not return.
        for (pkg in uninstalledPackages) {
            if (!seenPackages.contains(pkg)) {
                val uadEntry = uadDb[pkg]
                result.add(
                    DebloatApp(
                        packageName = pkg,
                        label = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                        isSystem = true,
                        state = AppState.UNINSTALLED,
                        uadEntry = uadEntry,
                        icon = null
                    )
                )
            }
        }

        result.sortedWith(
            compareBy<DebloatApp> {
                when (it.uadEntry?.removal) {
                    UadRemoval.RECOMMENDED -> 0
                    UadRemoval.ADVANCED -> 1
                    UadRemoval.EXPERT -> 2
                    UadRemoval.UNSAFE -> 3
                    UadRemoval.SYSTEM -> 4
                    UadRemoval.UNKNOWN, null -> 5
                }
            }.thenBy { it.label.lowercase() }
        )
    }

    private fun getUninstalledForCurrentUser(): Set<String> {
        val userId = UserHandleCompat.myUserId()
        val output = ShizukuShell.run("pm list packages --user $userId -u") ?: return emptySet()
        val allPkgs = output.lines()
            .mapNotNull { line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("package:")) trimmed.removePrefix("package:") else null
            }
            .toSet()

        val activeOutput = ShizukuShell.run("pm list packages --user $userId") ?: return emptySet()
        val activePkgs = activeOutput.lines()
            .mapNotNull { line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("package:")) trimmed.removePrefix("package:") else null
            }
            .toSet()

        return allPkgs - activePkgs
    }

    suspend fun uninstallForCurrentUser(packageName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(PackageNameValidator.isValid(packageName)) { "Invalid package name" }
            val userId = UserHandleCompat.myUserId()
            val output = ShizukuShell.run("pm uninstall -k --user $userId $packageName")
                ?: throw IllegalStateException("Uninstall command returned no output")
            if (output.contains("Success", ignoreCase = true)) return@runCatching output
            throw IllegalStateException(output)
        }
    }

    suspend fun restoreForCurrentUser(packageName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(PackageNameValidator.isValid(packageName)) { "Invalid package name" }
            val userId = UserHandleCompat.myUserId()
            val output = ShizukuShell.run("pm install-existing --user $userId $packageName")
                ?: throw IllegalStateException("Restore command returned no output")
            if (output.contains("Error", ignoreCase = true) ||
                output.contains("Exception", ignoreCase = true) ||
                (!output.contains("installed", ignoreCase = true) &&
                    !output.contains("Success", ignoreCase = true))
            ) {
                throw IllegalStateException(output)
            }

            ShizukuShell.run("pm enable --user $userId $packageName")
            ShizukuShell.run("pm unsuspend --user $userId $packageName")
            output
        }
    }

    suspend fun disablePackage(packageName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(PackageNameValidator.isValid(packageName)) { "Invalid package name" }
            val userId = UserHandleCompat.myUserId()
            val cmd = "pm disable-user --user $userId $packageName"
            val output = ShizukuShell.run(cmd)
            if (output != null && (output.contains("new state", ignoreCase = true) || output.contains("disabled", ignoreCase = true))) {
                return@runCatching output
            }
            throw IllegalStateException(output ?: "Disable command returned no output")
        }
    }

    suspend fun enablePackage(packageName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(PackageNameValidator.isValid(packageName)) { "Invalid package name" }
            // Try unsuspend first if it was suspended
            val userId = UserHandleCompat.myUserId()
            ShizukuShell.run("pm unsuspend --user $userId $packageName")

            val cmd = "pm enable --user $userId $packageName"
            val output = ShizukuShell.run(cmd)
            if (output != null && (output.contains("new state", ignoreCase = true) || output.contains("enabled", ignoreCase = true))) {
                return@runCatching output
            }

            throw IllegalStateException(output ?: "Enable command returned no output")
        }
    }

    suspend fun clearData(packageName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(PackageNameValidator.isValid(packageName)) { "Invalid package name" }
            val cmd = "pm clear --user ${UserHandleCompat.myUserId()} $packageName"
            val output = ShizukuShell.run(cmd) ?: throw IllegalStateException("Failed to run shell command")
            if (output.contains("Success", ignoreCase = true)) {
                output
            } else {
                throw IllegalStateException(output)
            }
        }
    }

    suspend fun forceStopForCurrentUser(packageName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(PackageNameValidator.isValid(packageName)) { "Invalid package name" }
            val userId = UserHandleCompat.myUserId()
            val output = ShizukuShell.run(
                "am force-stop --user $userId $packageName && echo UAD_FORCE_STOP_OK"
            ) ?: throw IllegalStateException("Force-stop command returned no output")
            if (!output.contains("UAD_FORCE_STOP_OK")) {
                throw IllegalStateException(output)
            }
            output
        }
    }
}
