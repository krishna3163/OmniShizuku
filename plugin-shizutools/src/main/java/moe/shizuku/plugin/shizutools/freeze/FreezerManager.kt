package moe.shizuku.plugin.shizutools.freeze

import android.content.Context
import android.content.Intent
import android.app.admin.DevicePolicyManager
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.telecom.TelecomManager
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.common.util.PackageNameValidator

import org.json.JSONArray
import org.json.JSONObject

data class FreezableApp(
    val packageName: String,
    val label: String,
    val isFrozen: Boolean,
    val isFrozenByUs: Boolean,
    val isSystem: Boolean,
    val isExcluded: Boolean,
    val canFreeze: Boolean,
    val frozenAt: Long?,
    val tags: Set<String>
)

object FreezerManager {

    private const val PREFS_NAME = "omnishizuku_freezer"
    private const val KEY_TAGS = "app_tags"
    private const val KEY_AUTO_FREEZE = "auto_freeze_on_screen_off"
    private const val KEY_AUTO_UNFREEZE = "auto_unfreeze_on_screen_on"
    private const val KEY_EXCLUDED = "excluded_packages"
    private const val KEY_OWNED_FROZEN = "owned_frozen_packages"
    private const val KEY_SCREEN_OFF_FROZEN = "screen_off_frozen_packages"
    private const val KEY_FROZEN_AT = "frozen_at"

    val DEFAULT_TAGS = listOf("Social", "Games", "Work", "Media", "Tools")

    fun isAutoFreezeEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_AUTO_FREEZE, false)
    }

    fun setAutoFreezeEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_AUTO_FREEZE, enabled).apply()
    }

    fun isAutoUnfreezeEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_UNFREEZE, true)

    fun setAutoUnfreezeEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_UNFREEZE, enabled)
            .apply()
    }

    fun getExcludedApps(context: Context): Set<String> =
        readPackages(context, KEY_EXCLUDED)

    fun setAppExcluded(context: Context, packageName: String, excluded: Boolean) {
        if (!PackageNameValidator.isValid(packageName)) return
        val packages = getExcludedApps(context).toMutableSet()
        if (excluded) packages.add(packageName) else packages.remove(packageName)
        writePackages(context, KEY_EXCLUDED, packages)
    }

    fun getOwnedFrozenApps(context: Context): Set<String> =
        readPackages(context, KEY_OWNED_FROZEN)

    fun getFrozenAt(context: Context, packageName: String): Long? =
        runCatching {
            val json = JSONObject(
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_FROZEN_AT, "{}") ?: "{}"
            )
            json.optLong(packageName).takeIf { it > 0L }
        }.getOrNull()

    fun getAllCustomTags(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val custom = prefs.getStringSet("custom_tags_list", emptySet()) ?: emptySet()
        return (DEFAULT_TAGS + custom).distinct()
    }

    fun addCustomTag(context: Context, tag: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val custom = (prefs.getStringSet("custom_tags_list", emptySet()) ?: emptySet()).toMutableSet()
        custom.add(tag)
        prefs.edit().putStringSet("custom_tags_list", custom).apply()
    }

    fun getAppTags(context: Context, packageName: String): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_TAGS, "{}") ?: "{}"
        return runCatching {
            val json = JSONObject(jsonStr)
            val arr = json.optJSONArray(packageName) ?: return emptySet()
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                set.add(arr.getString(i))
            }
            set
        }.getOrDefault(emptySet())
    }

    fun setAppTags(context: Context, packageName: String, tags: Set<String>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_TAGS, "{}") ?: "{}"
        runCatching {
            val json = JSONObject(jsonStr)
            val arr = JSONArray()
            tags.forEach { arr.put(it) }
            json.put(packageName, arr)
            prefs.edit().putString(KEY_TAGS, json.toString()).apply()
        }
    }

    suspend fun loadApps(context: Context): List<FreezableApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val installed = pm.getInstalledApplications(0)
        val ownedFrozen = getOwnedFrozenApps(context)
        val excluded = getExcludedApps(context)
        val protectedPackages = getProtectedPackages(context)
        installed.mapNotNull { app ->
            if (app.packageName == context.packageName) return@mapNotNull null
            val label = app.loadLabel(pm).toString()
            val isFrozen = isPackageSuspended(context, app.packageName)
            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isExcluded = app.packageName in excluded
            val isFrozenByUs = isFrozen && app.packageName in ownedFrozen
            val canFreeze = isFrozenByUs || (
                app.enabled && !isSystem &&
                    app.packageName !in protectedPackages &&
                    !isExcluded && !isFrozen
                )
            val tags = getAppTags(context, app.packageName)
            FreezableApp(
                packageName = app.packageName,
                label = label,
                isFrozen = isFrozen,
                isFrozenByUs = isFrozenByUs,
                isSystem = isSystem,
                isExcluded = isExcluded,
                canFreeze = canFreeze,
                frozenAt = if (isFrozenByUs) getFrozenAt(context, app.packageName) else null,
                tags = tags
            )
        }.sortedBy { it.label.lowercase() }
    }

    suspend fun freezeApp(context: Context, packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!PackageNameValidator.isValid(packageName)) return@withContext false
        if (packageName == context.packageName ||
            packageName in getExcludedApps(context) ||
            packageName in getProtectedPackages(context) ||
            isPackageSystemApp(context, packageName) ||
            !isPackageEnabled(context, packageName) ||
            isPackageSuspended(context, packageName)
        ) return@withContext false

        if (!(moe.shizuku.plugin.core.ShizukuShell.run("pm suspend --user ${af.shizuku.common.util.UserHandleCompat.myUserId()} $packageName") != null) ||
            !isPackageSuspended(context, packageName)
        ) return@withContext false

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        writePackages(context, KEY_OWNED_FROZEN, getOwnedFrozenApps(context) + packageName)
        val frozenAt = runCatching {
            JSONObject(prefs.getString(KEY_FROZEN_AT, "{}") ?: "{}")
                .put(packageName, System.currentTimeMillis())
                .toString()
        }.getOrElse { JSONObject().put(packageName, System.currentTimeMillis()).toString() }
        prefs.edit().putString(KEY_FROZEN_AT, frozenAt).apply()
        true
    }

    suspend fun unfreezeApp(context: Context, packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!PackageNameValidator.isValid(packageName)) return@withContext false
        val owned = getOwnedFrozenApps(context)
        if (packageName !in owned) return@withContext false
        if (isPackageSuspended(context, packageName) &&
            (!(moe.shizuku.plugin.core.ShizukuShell.run("pm unsuspend --user ${af.shizuku.common.util.UserHandleCompat.myUserId()} $packageName") != null) ||
                isPackageSuspended(context, packageName))
        ) return@withContext false

        writePackages(context, KEY_OWNED_FROZEN, owned - packageName)
        writePackages(
            context,
            KEY_SCREEN_OFF_FROZEN,
            readPackages(context, KEY_SCREEN_OFF_FROZEN) - packageName
        )
        removeFrozenAt(context, packageName)
        true
    }

    suspend fun freezeBatch(context: Context, packageNames: List<String>): Int = withContext(Dispatchers.IO) {
        var count = 0
        for (pkg in packageNames) {
            if (freezeApp(context, pkg)) count++
        }
        count
    }

    suspend fun unfreezeBatch(context: Context, packageNames: List<String>): Int = withContext(Dispatchers.IO) {
        var count = 0
        for (pkg in packageNames) {
            if (unfreezeApp(context, pkg)) count++
        }
        count
    }

    suspend fun freezeTaggedAppsOnScreenOff(context: Context): Int {
        if (!isAutoFreezeEnabled(context)) return 0
        val candidates = loadApps(context).filter {
            it.tags.isNotEmpty() && it.canFreeze && !it.isFrozen && !it.isExcluded
        }
        val frozenOnScreenOff = readPackages(context, KEY_SCREEN_OFF_FROZEN).toMutableSet()
        var count = 0
        for (app in candidates) {
            if (freezeApp(context, app.packageName)) {
                frozenOnScreenOff.add(app.packageName)
                count++
            }
        }
        writePackages(context, KEY_SCREEN_OFF_FROZEN, frozenOnScreenOff)
        return count
    }

    suspend fun unfreezeAppsFrozenOnScreenOff(context: Context): Int {
        val frozenOnScreenOff = readPackages(context, KEY_SCREEN_OFF_FROZEN)
        val remaining = frozenOnScreenOff.toMutableSet()
        var count = 0
        for (packageName in frozenOnScreenOff) {
            if (unfreezeApp(context, packageName)) {
                remaining.remove(packageName)
                count++
            }
        }
        writePackages(context, KEY_SCREEN_OFF_FROZEN, remaining)
        return count
    }

    suspend fun emergencyUnfreeze(context: Context): Int =
        unfreezeBatch(context, getOwnedFrozenApps(context).toList())

    suspend fun freezeTag(context: Context, tag: String): Int {
        val apps = loadApps(context).filter { tag in it.tags && it.canFreeze && !it.isFrozen }
        return freezeBatch(context, apps.map { it.packageName })
    }

    suspend fun unfreezeTag(context: Context, tag: String): Int {
        val apps = loadApps(context).filter { tag in it.tags && it.isFrozenByUs }
        return unfreezeBatch(context, apps.map { it.packageName })
    }

    private fun isPackageSuspended(context: Context, packageName: String): Boolean =
        runCatching { context.packageManager.isPackageSuspended(packageName) }.getOrDefault(false)

    private fun isPackageSystemApp(context: Context, packageName: String): Boolean =
        runCatching {
            context.packageManager.getApplicationInfo(packageName, 0)
                .let { (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
        }.getOrDefault(true)

    private fun isPackageEnabled(context: Context, packageName: String): Boolean =
        runCatching {
            context.packageManager.getApplicationInfo(packageName, 0).enabled
        }.getOrDefault(false)

    private fun getProtectedPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val protected = mutableSetOf(context.packageName)
        runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
        }.getOrNull()?.let(protected::add)
        runCatching {
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        }.getOrNull()?.let(protected::add)
        runCatching {
            Telephony.Sms.getDefaultSmsPackage(context)
        }.getOrNull()?.let(protected::add)
        runCatching {
            context.getSystemService(DevicePolicyManager::class.java)
                ?.activeAdmins
                .orEmpty()
                .mapTo(protected) { it.packageName }
        }
        return protected
    }

    private fun readPackages(context: Context, key: String): Set<String> =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(key, emptySet())
            ?.toSet()
            .orEmpty()

    private fun writePackages(context: Context, key: String, packages: Set<String>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(key, packages.toMutableSet())
            .apply()
    }

    private fun removeFrozenAt(context: Context, packageName: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = runCatching {
            JSONObject(prefs.getString(KEY_FROZEN_AT, "{}") ?: "{}")
        }.getOrElse { JSONObject() }
        json.remove(packageName)
        prefs.edit().putString(KEY_FROZEN_AT, json.toString()).apply()
    }
}
