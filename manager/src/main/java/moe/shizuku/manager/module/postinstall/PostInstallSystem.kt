package moe.shizuku.manager.module.postinstall

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.io.File

/**
 * Type of package managed by OmniShizuku stores.
 * Never assume every downloadable ZIP or asset is a launchable Android APK.
 */
enum class StorePackageType {
    ANDROID_APK,
    AX_PLUGIN_INTERNAL,
    MAGISK_MODULE,
    ROOT_MODULE,
}

/**
 * Normalized post-installation state shared across all five OmniShizuku stores:
 * Shizuku Store, AxPlugin Store (Plugins & Modules), Magisk Module Store, and RootApp Store.
 */
sealed interface StoreInstallationState {
    data object NotInstalled : StoreInstallationState

    data class Installing(
        val stage: String = "Installing...",
        val progress: Float? = null,
    ) : StoreInstallationState

    data class InstalledLaunchable(
        val packageName: String,
        val versionName: String? = null,
    ) : StoreInstallationState

    data class InstalledNonLaunchable(
        val packageName: String,
        val versionName: String? = null,
    ) : StoreInstallationState

    data class InstalledModule(
        val moduleId: String,
        val packageType: StorePackageType,
        val versionName: String? = null,
        val enabled: Boolean = true,
        val requiresReboot: Boolean = false,
    ) : StoreInstallationState

    data class Failed(
        val message: String,
    ) : StoreInstallationState
}

enum class PostInstallActionType {
    INSTALL,
    INSTALLING,
    OPEN,
    APP_INFO,
    MANAGE,
    REBOOT_REQUIRED,
    RETRY,
}

data class PostInstallAction(
    val type: PostInstallActionType,
    val label: String,
    val enabled: Boolean = true,
    val targetPackage: String? = null,
    val targetModuleId: String? = null,
)

sealed interface InstallationResult {
    data class ApkInstalled(val packageName: String, val versionName: String? = null) : InstallationResult
    data class ModuleInstalled(
        val moduleId: String,
        val packageType: StorePackageType,
        val versionName: String? = null,
        val requiresReboot: Boolean = false,
    ) : InstallationResult
    data class Failed(val message: String) : InstallationResult
    data object Cancelled : InstallationResult
}

/**
 * Pure state-to-button resolver ensuring consistent Play Store-like actions
 * across every OmniShizuku store.
 */
object PostInstallActionResolver {
    fun resolve(state: StoreInstallationState): PostInstallAction = when (state) {
        is StoreInstallationState.NotInstalled ->
            PostInstallAction(PostInstallActionType.INSTALL, "Install", enabled = true)
        is StoreInstallationState.Installing -> {
            val pct = state.progress?.let { " ${(it.coerceIn(0f, 1f) * 100).toInt()}%" }.orEmpty()
            PostInstallAction(PostInstallActionType.INSTALLING, "${state.stage}$pct", enabled = false)
        }
        is StoreInstallationState.InstalledLaunchable ->
            PostInstallAction(
                type = PostInstallActionType.OPEN,
                label = "Open",
                enabled = true,
                targetPackage = state.packageName,
            )
        is StoreInstallationState.InstalledNonLaunchable ->
            PostInstallAction(
                type = PostInstallActionType.APP_INFO,
                label = "App Info",
                enabled = true,
                targetPackage = state.packageName,
            )
        is StoreInstallationState.InstalledModule ->
            if (state.requiresReboot) {
                PostInstallAction(
                    type = PostInstallActionType.REBOOT_REQUIRED,
                    label = "Reboot Required",
                    enabled = true,
                    targetModuleId = state.moduleId,
                )
            } else {
                PostInstallAction(
                    type = PostInstallActionType.MANAGE,
                    label = if (state.packageType == StorePackageType.AX_PLUGIN_INTERNAL) "Manage" else "Installed",
                    enabled = true,
                    targetModuleId = state.moduleId,
                )
            }
        is StoreInstallationState.Failed ->
            PostInstallAction(PostInstallActionType.RETRY, "Retry", enabled = true)
    }
}

/**
 * Verifies real installed package state via PackageManager rather than guessing
 * package names from repo names or relying on download completion alone.
 */
object InstalledPackageDetector {

    fun extractPackageNameFromApk(context: Context, apkFile: File): String? {
        if (!apkFile.exists() || !apkFile.isFile) return null
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            info?.packageName?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun getInstalledPackageInfo(context: Context, packageName: String): PackageInfo? {
        if (packageName.isBlank()) return null
        return runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
        }.getOrNull()
    }

    fun resolveApkState(context: Context, packageName: String?): StoreInstallationState {
        if (packageName.isNullOrBlank()) return StoreInstallationState.NotInstalled
        val info = getInstalledPackageInfo(context, packageName)
            ?: return StoreInstallationState.NotInstalled
        val launchable = runCatching {
            context.packageManager.getLaunchIntentForPackage(packageName) != null
        }.getOrDefault(false)
        return if (launchable) {
            StoreInstallationState.InstalledLaunchable(packageName, info.versionName)
        } else {
            StoreInstallationState.InstalledNonLaunchable(packageName, info.versionName)
        }
    }
}

/**
 * Safely launches an installed Android application or opens its App Info screen
 * when no launcher activity exists.
 */
object AppLaunchManager {
    fun launchApp(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return runCatching {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
