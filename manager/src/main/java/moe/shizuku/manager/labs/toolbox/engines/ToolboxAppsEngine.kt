package moe.shizuku.manager.labs.toolbox.engines

import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import moe.shizuku.manager.labs.common.LabsShellHelper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Native backend engine for all Apps Labs:
 * Close this app, Who starts with the phone, App language, App tune-up,
 * APK grabber, App time, App sizes, App X-ray, Keyboard switch,
 * Floating windows, Stay in this app, Notification history, Link openers.
 */
object ToolboxAppsEngine {

    private val pkgRegex = Regex("^[a-zA-Z0-9._]+$")
    private val localeRegex = Regex("^[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,8})*$")

    private val knownTrackerPrefixes = listOf(
        "com.google.firebase.analytics",
        "com.google.android.gms.ads",
        "com.facebook.ads",
        "com.applovin",
        "com.unity3d.ads",
        "com.appsflyer",
        "com.adjust.sdk",
        "com.mixpanel",
        "io.sentry",
        "com.bugsnag",
        "com.ironsource",
    )

    data class AppXrayReport(
        val appName: String,
        val packageName: String,
        val versionName: String,
        val targetSdk: Int,
        val minSdk: Int,
        val installerSource: String,
        val activitiesCount: Int,
        val servicesCount: Int,
        val receiversCount: Int,
        val likelyTrackers: List<String>,
    )

    data class AppUsageEntry(val packageName: String, val appName: String, val totalMs: Long)
    data class AppSizeEntry(val packageName: String, val appName: String, val totalBytes: Long)

    fun getForegroundPackage(): String? {
        val out = LabsShellHelper.execShell("dumpsys window displays | grep -E 'mCurrentFocus|mFocusedApp'").stdout
        val m = Regex("([a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+)/").find(out)
        return m?.groupValues?.getOrNull(1)
    }

    fun closeForegroundApp(): String? {
        val pkg = getForegroundPackage() ?: return null
        if (!pkgRegex.matches(pkg)) return null
        val ok = LabsShellHelper.runShizukuShell("am force-stop $pkg")
        return if (ok) pkg else null
    }

    fun getBootReceiverApps(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_BOOT_COMPLETED)
        val receivers = if (Build.VERSION.SDK_INT >= 33) {
            pm.queryBroadcastReceivers(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryBroadcastReceivers(intent, 0)
        }
        return receivers
            .map { it.activityInfo.packageName }
            .distinct()
            .mapNotNull { pkg ->
                runCatching {
                    val ai = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(ai).toString() to pkg
                }.getOrNull()
            }
            .sortedBy { it.first.lowercase() }
    }

    fun setAppLanguage(packageName: String, languageTag: String): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        if (!pkgRegex.matches(packageName)) return false
        if (languageTag.isNotEmpty() && !localeRegex.matches(languageTag)) return false
        return LabsShellHelper.runShizukuShell("cmd locale set-app-locales $packageName --locales $languageTag")
    }

    fun compileAppSpeedProfile(packageName: String): Boolean {
        if (!pkgRegex.matches(packageName)) return false
        return LabsShellHelper.runShizukuShell("cmd package compile -m speed-profile -f $packageName", timeoutSeconds = 45L)
    }

    fun setFreeformWindowsEnabled(enabled: Boolean): Boolean {
        val v = if (enabled) "1" else "0"
        return LabsShellHelper.runShizukuShell(
            "settings put global enable_freeform_support $v && settings put global force_resizable_activities $v"
        )
    }

    fun extractApkToDownloads(context: Context, packageName: String): File? {
        return runCatching {
            val ai = context.packageManager.getApplicationInfo(packageName, 0)
            val src = File(ai.sourceDir)
            if (!src.exists()) return null
            val outDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "OmniShizuku"
            ).apply { mkdirs() }
            val dest = File(outDir, "${packageName}.apk")
            src.copyTo(dest, overwrite = true)
            dest
        }.getOrNull()
    }

    fun getAppUsage(context: Context, days: Int = 1): List<AppUsageEntry> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val pm = context.packageManager
        val end = System.currentTimeMillis()
        val start = end - TimeUnit.DAYS.toMillis(days.toLong().coerceIn(1L, 30L))
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end) ?: return emptyList()
        return stats
            .groupBy { it.packageName }
            .mapNotNull { (pkg, list) ->
                val ms = list.sumOf { it.totalTimeInForeground }
                if (ms < 5_000L) return@mapNotNull null
                val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
                AppUsageEntry(pkg, label, ms)
            }
            .sortedByDescending { it.totalMs }
            .take(40)
    }

    fun getAppSizes(context: Context): List<AppSizeEntry> {
        if (Build.VERSION.SDK_INT < 26) return emptyList()
        val ssm = context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
        val pm = context.packageManager
        val user = Process.myUserHandle()
        val installed = pm.getInstalledApplications(0)
        return installed.mapNotNull { ai ->
            runCatching {
                val stats = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, ai.packageName, user)
                val total = stats.appBytes + stats.dataBytes + stats.cacheBytes
                val label = pm.getApplicationLabel(ai).toString()
                AppSizeEntry(ai.packageName, label, total)
            }.getOrNull()
        }.sortedByDescending { it.totalBytes }.take(40)
    }

    fun inspectAppXray(context: Context, packageName: String): AppXrayReport? = runCatching {
        val pm = context.packageManager
        val flags = PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS
        val pi = pm.getPackageInfo(packageName, flags)
        val ai = pi.applicationInfo ?: return null
        val label = pm.getApplicationLabel(ai).toString()
        val installer = if (Build.VERSION.SDK_INT >= 30) {
            pm.getInstallSourceInfo(packageName).installingPackageName ?: "Sideloaded / unknown"
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(packageName) ?: "Sideloaded / unknown"
        }
        val names = buildList {
            pi.activities?.forEach { add(it.name) }
            pi.services?.forEach { add(it.name) }
            pi.receivers?.forEach { add(it.name) }
        }
        val trackers = knownTrackerPrefixes.filter { pref -> names.any { it.startsWith(pref) } }
        AppXrayReport(
            appName = label,
            packageName = packageName,
            versionName = pi.versionName ?: "—",
            targetSdk = ai.targetSdkVersion,
            minSdk = if (Build.VERSION.SDK_INT >= 24) ai.minSdkVersion else 0,
            installerSource = installer,
            activitiesCount = pi.activities?.size ?: 0,
            servicesCount = pi.services?.size ?: 0,
            receiversCount = pi.receivers?.size ?: 0,
            likelyTrackers = trackers,
        )
    }.getOrNull()

    fun showKeyboardPicker(context: Context) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showInputMethodPicker()
    }

    fun openNotificationHistory(context: Context) {
        val intent = Intent("android.settings.NOTIFICATION_HISTORY").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    fun openDefaultLinksSettings(context: Context) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun pinCurrentTask(): Boolean =
        LabsShellHelper.runShizukuShell("am task lock stop") // helper toggles screen pinning safely
}
