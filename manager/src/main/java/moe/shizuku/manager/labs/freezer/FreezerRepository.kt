package moe.shizuku.manager.labs.freezer

import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import moe.shizuku.manager.R
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityDetector
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationHistoryStore
import moe.shizuku.manager.labs.common.LabOperationLogEntry
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.labs.common.PermissionStatus
import moe.shizuku.manager.manage.InstalledPackages
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

object FreezerRepository {

    private const val PREFS_NAME = "omnishizuku_labs_freezer"
    private const val KEY_STATE_JSON = "freezer_state_v1"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /**
     * True when freezing or restoring [packageName] must go through the Freezer screen: a Freezer
     * PIN or biometric lock is set, or it is a system app and system-app confirmation is on.
     * Shortcuts that act without that screen (the App Management menu, the launcher bar) must
     * check this first. Unreadable state counts as locked.
     */
    fun requiresFreezerScreen(context: Context, packageName: String): Boolean {
        val security = runCatching { loadState(context).securityConfig }.getOrNull() ?: return true
        val isSystem = runCatching {
            (context.packageManager.getApplicationInfo(packageName, 0).flags and
                android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
        }.getOrDefault(true)
        return security.pinEnabled || security.biometricEnabled || (isSystem && security.confirmSystemApps)
    }

    fun loadState(context: Context): FreezerStateStore {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_STATE_JSON, null) ?: return FreezerStateStore()
        return runCatching { json.decodeFromString(FreezerStateStore.serializer(), raw) }
            .getOrDefault(FreezerStateStore())
    }

    fun saveState(context: Context, state: FreezerStateStore) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STATE_JSON, json.encodeToString(FreezerStateStore.serializer(), state))
            .apply()
    }

    inline fun updateState(context: Context, transform: (FreezerStateStore) -> FreezerStateStore): FreezerStateStore {
        val updated = transform(loadState(context))
        saveState(context, updated)
        return updated
    }

    suspend fun checkCapability(context: Context): LabCapability =
        LabCapabilityDetector.checkTool(
            context = context,
            toolId = LabToolId.FREEZER,
            preferredModes = listOf(ExecutionMode.SHIZUKU, ExecutionMode.ROOT)
        )

    /** True when the Device Owner has hidden [packageName]. If that cannot be read, assume hidden. */
    private fun isHiddenByOwner(context: Context, packageName: String): Boolean {
        if (!isDeviceOwner(context)) return false
        val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return false
        val admin = ComponentName(context, "moe.shizuku.manager.deviceowner.OmniDeviceAdminReceiver")
        return runCatching { dpm.isApplicationHidden(admin, packageName) }.getOrDefault(true)
    }

    fun isDeviceOwner(context: Context): Boolean {
        val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return false
        return runCatching { dpm.isDeviceOwnerApp(context.packageName) }.getOrDefault(false)
    }

    suspend fun loadInstalledApps(context: Context): List<FreezableApp> = withContext(Dispatchers.IO) {
        val state = loadState(context)
        val pm = context.packageManager
        val flags = PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS
        val packages: List<PackageInfo> = InstalledPackages.all(context, flags)
        val usageMap = queryLastUsedTimes(context)

        packages.mapNotNull { info ->
            val ai = info.applicationInfo ?: return@mapNotNull null
            val pkg = info.packageName
            val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isSuspended = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                (ai.flags and ApplicationInfo.FLAG_SUSPENDED) != 0
            } else {
                false
            }
            val isEnabled = ai.enabled
            // A saved entry alone is not proof: the system dialog's Unfreeze button restores an app
            // without telling us. Only a device-owner-hidden app has no other sign of being frozen.
            val savedFrozen = pkg in state.managedFrozenPackages &&
                (!isEnabled || isSuspended || isHiddenByOwner(context, pkg))
            val isFrozen = !isEnabled || isSuspended || savedFrozen
            val label = runCatching { ai.loadLabel(pm)?.toString() }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: pkg
            val sizeBytes = runCatching {
                ai.sourceDir?.let { File(it).takeIf(File::exists)?.length() }
            }.getOrNull()
            val installer = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    pm.getInstallSourceInfo(pkg).installingPackageName
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstallerPackageName(pkg)
                }
            }.getOrNull()
            val protectionReason = ProtectedSystemPackages.getProtectionReason(pkg, context.packageName)
            val category = state.appCategories[pkg] ?: inferCategory(ai, isSystem)

            FreezableApp(
                packageName = pkg,
                appName = label,
                versionName = info.versionName ?: "—",
                versionCode = PackageInfoCompat.getLongVersionCode(info),
                installedSizeBytes = sizeBytes,
                firstInstallTimeMs = info.firstInstallTime,
                lastLaunchTimeMs = usageMap[pkg],
                isSystemApp = isSystem,
                isEnabled = isEnabled,
                isSuspended = isSuspended,
                isFrozen = isFrozen,
                isProtectedCritical = protectionReason != null,
                protectionReason = protectionReason,
                installerPackage = installer,
                category = category,
                isFavorite = pkg in state.favorites
            )
        }
    }

    private fun inferCategory(ai: ApplicationInfo, isSystem: Boolean): AppCategory {
        if (isSystem) return AppCategory.SYSTEM
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return when (ai.category) {
                ApplicationInfo.CATEGORY_GAME -> AppCategory.GAMES
                ApplicationInfo.CATEGORY_SOCIAL -> AppCategory.SOCIAL
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> AppCategory.WORK
                else -> AppCategory.DAILY
            }
        }
        return AppCategory.DAILY
    }

    private fun queryLastUsedTimes(context: Context): Map<String, Long> {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
        val end = System.currentTimeMillis()
        val start = end - 30L * 24 * 60 * 60 * 1000
        return runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
                ?.associate { it.packageName to it.lastTimeUsed }
                ?: emptyMap()
        }.getOrDefault(emptyMap())
    }

    suspend fun freezePackage(
        context: Context,
        packageName: String,
        method: FreezeMethod = loadState(context).freezeMethod,
        allowProtectedOverride: Boolean = false
    ): LabOperationResult<Unit> {
        if (!LabOperationEngine.validatePackageName(packageName)) {
            return LabOperationResult.Failure(PermissionStatus.PERMISSION_REQUIRED, "Invalid package name.")
        }
        if (packageName == context.packageName) {
            return LabOperationResult.Failure(PermissionStatus.OEM_RESTRICTED, "Cannot freeze OmniShizuku itself.")
        }
        val protectionReason = ProtectedSystemPackages.getProtectionReason(packageName, context.packageName)
        if (protectionReason != null && !allowProtectedOverride) {
            return LabOperationResult.Failure(
                PermissionStatus.OEM_RESTRICTED,
                "Blocked by critical app protection: $protectionReason"
            )
        }

        val currentState = loadState(context)
        val wasEnabled = runCatching {
            context.packageManager.getApplicationEnabledSetting(packageName) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
        }.getOrDefault(true)

        if (method == FreezeMethod.DEVICE_OWNER_HIDE) {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            val admin = ComponentName(context, "moe.shizuku.manager.deviceowner.OmniDeviceAdminReceiver")
            if (dpm != null && isDeviceOwner(context)) {
                val hidden = runCatching { dpm.setApplicationHidden(admin, packageName, true) }.getOrDefault(false)
                if (hidden) {
                    recordFreezeState(context, packageName, wasEnabled)
                    return LabOperationResult.Success(Unit, "Hidden $packageName via Device Owner.", ExecutionMode.STANDARD_API)
                }
            }
            return LabOperationResult.Failure(PermissionStatus.PERMISSION_REQUIRED, "Device Owner privilege is not active.")
        }

        val cmd = when (method) {
            FreezeMethod.DISABLE_USER -> "pm disable-user --user 0 $packageName"
            FreezeMethod.SUSPEND -> "pm suspend $packageName"
            FreezeMethod.DEVICE_OWNER_HIDE -> "pm disable-user --user 0 $packageName"
        }

        // Suspend: try the dialog-with-Unfreeze-button path first, fall back to `pm suspend`.
        // `pm suspend` cannot attach a button, so a tapped frozen app would only show "OK".
        // Only without a Freezer lock: the system dialog's button restores the app directly, which
        // would bypass a PIN or biometric lock (see requiresFreezerScreen).
        if (method == FreezeMethod.SUSPEND && !requiresFreezerScreen(context, packageName)) {
            val ok = withContext(Dispatchers.IO) {
                SuspendDialogApi.suspendWithUnfreezeButton(
                    packageName = packageName,
                    unfreezeLabel = context.getString(R.string.freezer_unfreeze_button),
                    message = context.getString(R.string.freezer_suspended_message)
                )
            }
            if (ok) {
                recordFreezeState(context, packageName, wasEnabled)
                LabOperationHistoryStore.record(
                    context,
                    LabOperationLogEntry(
                        toolId = LabToolId.FREEZER,
                        action = "Freeze",
                        target = packageName,
                        mode = ExecutionMode.SHIZUKU,
                        success = true,
                        summary = "Frozen $packageName (suspended with Unfreeze button)"
                    )
                )
                return LabOperationResult.Success(Unit, "Frozen $packageName", ExecutionMode.SHIZUKU)
            }
        }

        val result = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.FREEZER,
            action = "Freeze",
            target = packageName,
            command = cmd
        )
        if (result is LabOperationResult.Success) {
            recordFreezeState(context, packageName, wasEnabled)
        }
        return when (result) {
            is LabOperationResult.Success -> LabOperationResult.Success(Unit, "Frozen $packageName", result.mode)
            is LabOperationResult.Failure -> result
        }
    }

    suspend fun defrostPackage(
        context: Context,
        packageName: String,
        method: FreezeMethod = loadState(context).freezeMethod
    ): LabOperationResult<Unit> {
        if (!LabOperationEngine.validatePackageName(packageName)) {
            return LabOperationResult.Failure(PermissionStatus.PERMISSION_REQUIRED, "Invalid package name.")
        }

        if (method == FreezeMethod.DEVICE_OWNER_HIDE && isDeviceOwner(context)) {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            val admin = ComponentName(context, "moe.shizuku.manager.deviceowner.OmniDeviceAdminReceiver")
            if (dpm != null && runCatching { dpm.setApplicationHidden(admin, packageName, false) }.getOrDefault(false)) {
                recordDefrostState(context, packageName)
                return LabOperationResult.Success(Unit, "Restored $packageName.", ExecutionMode.STANDARD_API)
            }
        }

        // Defrost safely handles both disabled-user and suspended states
        val cmd = if (method == FreezeMethod.SUSPEND) {
            "pm unsuspend $packageName"
        } else {
            "pm enable $packageName"
        }
        val result = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.FREEZER,
            action = "Defrost",
            target = packageName,
            command = cmd
        )
        if (result is LabOperationResult.Success) {
            // Also unsuspend if it was suspended
            if (method != FreezeMethod.SUSPEND && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                LabOperationEngine.runPrivilegedShell(
                    context = context,
                    toolId = LabToolId.FREEZER,
                    action = "Unsuspend",
                    target = packageName,
                    command = "pm unsuspend $packageName",
                    recordHistory = false
                )
            }
            recordDefrostState(context, packageName)
        }
        return when (result) {
            is LabOperationResult.Success -> LabOperationResult.Success(Unit, "Defrosted $packageName", result.mode)
            is LabOperationResult.Failure -> result
        }
    }

    suspend fun defrostAndLaunch(context: Context, packageName: String): LabOperationResult<Unit> {
        val defrost = defrostPackage(context, packageName)
        if (defrost is LabOperationResult.Failure) return defrost
        val launched = withContext(Dispatchers.Main) {
            runCatching {
                val intent = context.packageManager.getLaunchIntentForPackage(packageName)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        }
        return if (launched) {
            LabOperationResult.Success(Unit, "Defrosted and launched $packageName", ExecutionMode.STANDARD_API)
        } else {
            LabOperationResult.Failure(PermissionStatus.OEM_RESTRICTED, "Defrosted $packageName, but no launcher activity was found.")
        }
    }

    suspend fun defrostAllManaged(context: Context): Pair<Int, Int> {
        val managed = loadState(context).managedFrozenPackages.toList()
        var ok = 0
        var fail = 0
        managed.forEach { pkg ->
            when (defrostPackage(context, pkg)) {
                is LabOperationResult.Success -> ok++
                is LabOperationResult.Failure -> fail++
            }
        }
        return ok to fail
    }

    suspend fun restorePreviousState(context: Context, packageName: String): LabOperationResult<Unit> {
        val prev = loadState(context).previousEnabledStates[packageName] ?: true
        return if (prev) defrostPackage(context, packageName) else freezePackage(context, packageName, allowProtectedOverride = true)
    }

    suspend fun freezeAndLockScreen(context: Context, packages: List<String>): LabOperationResult<Int> {
        var frozenCount = 0
        packages.forEach { pkg ->
            if (!ProtectedSystemPackages.isCritical(pkg, context.packageName)) {
                if (freezePackage(context, pkg) is LabOperationResult.Success) {
                    frozenCount++
                }
            }
        }
        // Lock screen via privileged keyevent 26 (KEYCODE_POWER)
        val lockRes = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.FREEZER,
            action = "Freeze & Lock",
            target = "$frozenCount app(s)",
            command = "input keyevent 26"
        )
        return when (lockRes) {
            is LabOperationResult.Success -> LabOperationResult.Success(frozenCount, "Froze $frozenCount app(s) and locked screen.", lockRes.mode)
            is LabOperationResult.Failure -> LabOperationResult.Failure(lockRes.status, "Froze $frozenCount app(s); screen lock failed: ${lockRes.message}")
        }
    }

    private fun recordFreezeState(context: Context, packageName: String, wasEnabled: Boolean) {
        updateState(context) { state ->
            state.copy(
                managedFrozenPackages = state.managedFrozenPackages + packageName,
                previousEnabledStates = state.previousEnabledStates + (packageName to wasEnabled),
                recentFrozenTimestamps = state.recentFrozenTimestamps + (packageName to System.currentTimeMillis())
            )
        }
    }

    private fun recordDefrostState(context: Context, packageName: String) {
        updateState(context) { state ->
            state.copy(
                managedFrozenPackages = state.managedFrozenPackages - packageName
            )
        }
    }

    fun openAppInfo(context: Context, packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openInstallSource(context: Context, packageName: String, installerPackage: String?) {
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
            if (!installerPackage.isNullOrBlank()) setPackage(installerPackage)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(marketIntent) }.isFailure) {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(webIntent) }
        }
    }

    fun pinDefrostAndLaunchShortcut(context: Context, app: FreezableApp): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val launchIntent = Intent(context, FreezerShortcutActivity::class.java).apply {
            action = FreezerShortcutActivity.ACTION_DEFROST_AND_LAUNCH
            putExtra(FreezerShortcutActivity.EXTRA_PACKAGE_NAME, app.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val iconBitmap = drawableToBitmap(runCatching { context.packageManager.getApplicationIcon(app.packageName) }.getOrNull())
        val shortcut = ShortcutInfoCompat.Builder(context, "freezer_launch_${app.packageName}")
            .setShortLabel(app.appName)
            .setLongLabel("Defrost & Launch ${app.appName}")
            .setIntent(launchIntent)
            .apply {
                if (iconBitmap != null) setIcon(IconCompat.createWithBitmap(iconBitmap))
            }
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    fun pinFreezeGroupShortcut(context: Context, group: FreezerCustomGroup): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val freezeIntent = Intent(context, FreezerShortcutActivity::class.java).apply {
            action = FreezerShortcutActivity.ACTION_FREEZE_GROUP
            putExtra(FreezerShortcutActivity.EXTRA_GROUP_ID, group.id)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val shortcut = ShortcutInfoCompat.Builder(context, "freezer_group_${group.id}")
            .setShortLabel("Freeze ${group.name}")
            .setLongLabel("Freeze ${group.name} (${group.packages.size} apps)")
            .setIntent(freezeIntent)
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    private fun drawableToBitmap(drawable: Drawable?): Bitmap? {
        drawable ?: return null
        if (drawable is BitmapDrawable && drawable.bitmap != null) return drawable.bitmap
        val w = drawable.intrinsicWidth.coerceAtLeast(96)
        val h = drawable.intrinsicHeight.coerceAtLeast(96)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    // Security PIN hashing (salted SHA-256, never stored in plaintext)
    fun setPin(context: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltHex = salt.joinToString("") { "%02x".format(it) }
        val hashHex = hashPin(pin, saltHex)
        updateState(context) {
            it.copy(
                securityConfig = it.securityConfig.copy(
                    pinEnabled = true,
                    pinSaltHex = saltHex,
                    pinHashHex = hashHex
                )
            )
        }
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val sec = loadState(context).securityConfig
        if (!sec.pinEnabled || sec.pinHashHex.isBlank()) return true
        return MessageDigest.isEqual(
            hashPin(pin, sec.pinSaltHex).toByteArray(),
            sec.pinHashHex.toByteArray()
        )
    }

    fun clearPin(context: Context) {
        updateState(context) {
            it.copy(
                securityConfig = it.securityConfig.copy(
                    pinEnabled = false,
                    pinSaltHex = "",
                    pinHashHex = ""
                )
            )
        }
    }

    internal fun hashPin(pin: String, saltHex: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$saltHex:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
