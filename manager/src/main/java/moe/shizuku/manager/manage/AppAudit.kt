package moe.shizuku.manager.manage

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Process
import moe.shizuku.manager.ui.component.appLabel

/**
 * A reading of what an app can reach, not a verdict about what it does.
 *
 * The score counts granted sensitive permissions and special access. It says nothing about
 * behaviour: an app with camera access may be a scanner or a spy, and a score of zero on a
 * banking app says its permissions are narrow, not that it is trustworthy.
 */
enum class RiskLevel(val label: String) {
    LOW("Low"),
    MEDIUM("Watch"),
    HIGH("High access")
}

data class SensitiveGrant(val permission: String, val label: String, val weight: Int)

data class AppAuditResult(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val score: Int,
    val level: RiskLevel,
    val grants: List<SensitiveGrant>
)

data class UnusedApp(val packageName: String, val label: String, val lastActiveMs: Long, val fromUsageStats: Boolean)

object AppAudit {

    /** Sensitive permissions, with the weight each one adds to the score. */
    private val WATCHED = listOf(
        SensitiveGrant("android.permission.CAMERA", "Camera", 14),
        SensitiveGrant("android.permission.RECORD_AUDIO", "Microphone", 16),
        SensitiveGrant("android.permission.ACCESS_FINE_LOCATION", "Precise location", 12),
        SensitiveGrant("android.permission.ACCESS_BACKGROUND_LOCATION", "Background location", 18),
        SensitiveGrant("android.permission.READ_CONTACTS", "Contacts", 10),
        SensitiveGrant("android.permission.READ_SMS", "Read SMS", 14),
        SensitiveGrant("android.permission.SEND_SMS", "Send SMS", 12),
        SensitiveGrant("android.permission.CALL_PHONE", "Place calls", 10),
        SensitiveGrant("android.permission.READ_CALL_LOG", "Call log", 12),
        SensitiveGrant("android.permission.MANAGE_EXTERNAL_STORAGE", "All files", 15),
        SensitiveGrant("android.permission.QUERY_ALL_PACKAGES", "See all apps", 5),
        SensitiveGrant("android.permission.PACKAGE_USAGE_STATS", "Usage access", 12),
        SensitiveGrant("android.permission.SYSTEM_ALERT_WINDOW", "Draw over apps", 14),
        SensitiveGrant("android.permission.REQUEST_INSTALL_PACKAGES", "Install apps", 12),
        SensitiveGrant("android.permission.BIND_ACCESSIBILITY_SERVICE", "Accessibility", 20),
        SensitiveGrant("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", "Read notifications", 14),
        SensitiveGrant("android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", "Battery exemption", 6),
        SensitiveGrant("android.permission.READ_PHONE_STATE", "Phone state", 4),
        SensitiveGrant("android.permission.BODY_SENSORS", "Body sensors", 8),
        SensitiveGrant("android.permission.NEARBY_WIFI_DEVICES", "Nearby Wi-Fi", 4)
    )

    private fun levelFor(score: Int): RiskLevel = when {
        score >= 45 -> RiskLevel.HIGH
        score >= 20 -> RiskLevel.MEDIUM
        else -> RiskLevel.LOW
    }

    /**
     * Scores every app from its requested permissions that are actually granted, plus the
     * special access that does not live in the permission table.
     *
     * Runs on a background thread; it is a handful of binder calls per app.
     */
    fun audit(context: Context, apps: List<PackageInfo>): List<AppAuditResult> {
        val pm = context.packageManager
        val ops = context.getSystemService(AppOpsManager::class.java)
        val listeners: Set<String> = runCatching {
            androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context)
        }.getOrDefault(emptySet())

        return apps.mapNotNull { info ->
            val app = info.applicationInfo ?: return@mapNotNull null
            val granted = WATCHED.filter { watched ->
                pm.checkPermission(watched.permission, info.packageName) == PackageManager.PERMISSION_GRANTED
            }.toMutableList()

            // Special access is tracked outside the permission table, so the permission check
            // alone answers "no" for apps that hold it.
            val overlay = runCatching {
                ops?.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                    app.uid,
                    info.packageName
                ) == AppOpsManager.MODE_ALLOWED
            }.getOrDefault(false)
            if (overlay && granted.none { it.permission.endsWith("SYSTEM_ALERT_WINDOW") }) {
                granted += SensitiveGrant("overlay", "Draw over apps", 14)
            }
            if (info.packageName in listeners &&
                granted.none { it.permission.endsWith("BIND_NOTIFICATION_LISTENER_SERVICE") }
            ) {
                granted += SensitiveGrant("listener", "Read notifications", 14)
            }

            val score = granted.sumOf { it.weight }.coerceAtMost(100)
            AppAuditResult(
                packageName = info.packageName,
                label = appLabel(pm, info),
                isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                score = score,
                level = levelFor(score),
                grants = granted
            )
        }.sortedWith(compareByDescending<AppAuditResult> { it.score }.thenBy { it.label.lowercase() })
    }

    /** Whether this app may read usage stats, which is what makes "last used" real. */
    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = runCatching {
            ops.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }.getOrDefault(AppOpsManager.MODE_ERRORED)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Apps that have not been opened for [days]. With usage access this is the platform's own
     * last-use time. Without it the last update time is the only date available, and the caller
     * is told so instead of being shown a guess dressed as a fact.
     */
    fun unused(context: Context, apps: List<PackageInfo>, days: Int = 60): List<UnusedApp> {
        val pm = context.packageManager
        val cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        val usageAccess = hasUsageAccess(context)

        val lastUsed: Map<String, Long> = if (usageAccess) {
            val manager = context.getSystemService(UsageStatsManager::class.java)
            runCatching {
                manager.queryUsageStats(
                    UsageStatsManager.INTERVAL_YEARLY,
                    0L,
                    System.currentTimeMillis()
                ).orEmpty()
                    .groupBy { it.packageName }
                    .mapValues { (_, entries) -> entries.maxOf { it.lastTimeUsed } }
            }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        return apps.mapNotNull { info ->
            val app = info.applicationInfo ?: return@mapNotNull null
            if ((app.flags and ApplicationInfo.FLAG_SYSTEM) != 0) return@mapNotNull null
            val last = lastUsed[info.packageName] ?: info.lastUpdateTime
            if (last > cutoff) return@mapNotNull null
            UnusedApp(
                packageName = info.packageName,
                label = appLabel(pm, info),
                lastActiveMs = last,
                fromUsageStats = usageAccess && lastUsed.containsKey(info.packageName)
            )
        }.sortedBy { it.lastActiveMs }
    }

    // ---------------------------------------------------------------- packages

    /** Apps whose code sits in /system/priv-app, which is what privileged means here. */
    fun privileged(apps: List<PackageInfo>): Set<String> = apps.filter {
        it.applicationInfo?.sourceDir?.contains("/priv-app/") == true
    }.map { it.packageName }.toSet()

    /** Apps holding special access that is not a runtime permission. */
    fun specialAccess(context: Context, apps: List<PackageInfo>): Set<String> {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val listeners: Set<String> = runCatching {
            androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context)
        }.getOrDefault(emptySet())
        val accessibility = runCatching {
            context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
                .getEnabledAccessibilityServiceList(0)
                .mapNotNull { it.resolveInfo?.serviceInfo?.packageName }
                .toSet()
        }.getOrDefault(emptySet())

        return apps.filter { info ->
            val app = info.applicationInfo ?: return@filter false
            if (info.packageName in listeners || info.packageName in accessibility) return@filter true
            runCatching {
                ops?.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                    app.uid,
                    info.packageName
                ) == AppOpsManager.MODE_ALLOWED
            }.getOrDefault(false)
        }.map { it.packageName }.toSet()
    }

    // ------------------------------------------------------------------ report

    fun toJson(results: List<AppAuditResult>, unused: List<UnusedApp>): String {
        fun esc(value: String) = value.replace("\\", "\\\\").replace("\"", "\\\"")
        val apps = results.joinToString(",\n") { result ->
            val grants = result.grants.joinToString(", ") { "\"${esc(it.label)}\"" }
            """    {"package": "${esc(result.packageName)}", "label": "${esc(result.label)}", """ +
                """"system": ${result.isSystem}, "score": ${result.score}, """ +
                """"level": "${result.level.name}", "grants": [$grants]}"""
        }
        val stale = unused.joinToString(",\n") { app ->
            """    {"package": "${esc(app.packageName)}", "label": "${esc(app.label)}", """ +
                """"last_active": ${app.lastActiveMs}, "from_usage_stats": ${app.fromUsageStats}}"""
        }
        return """{
  "generated": ${System.currentTimeMillis()},
  "note": "Scores count granted sensitive permissions; they are not a malware verdict.",
  "apps": [
$apps
  ],
  "unused": [
$stale
  ]
}"""
    }

    fun toCsv(results: List<AppAuditResult>): String {
        fun cell(value: String) = "\"" + value.replace("\"", "\"\"") + "\""
        val header = "package,label,system,score,level,grants"
        val rows = results.joinToString("\n") { result ->
            listOf(
                cell(result.packageName),
                cell(result.label),
                result.isSystem.toString(),
                result.score.toString(),
                result.level.name,
                cell(result.grants.joinToString("; ") { it.label })
            ).joinToString(",")
        }
        return "$header\n$rows\n"
    }
}
