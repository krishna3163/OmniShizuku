// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.appmonitor

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.labs.common.LabsShellHelper
import moe.shizuku.manager.utils.ShizukuStateMachine

data class MonitoredAppEntry(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val isSystem: Boolean,
    val uid: Int,
    val isRunning: Boolean,
    val isForeground: Boolean,
    val pids: List<Int>,
    val processCount: Int,
    val pssKb: Int?,
    val rssKb: Int?,
    val privateDirtyKb: Int?,
    val sharedDirtyKb: Int?,
    val importanceLabel: String,
    val installSource: String?,
    val dataSource: String
)

object ActiveAppMonitorEngine {
    suspend fun loadApps(context: Context): Pair<List<MonitoredAppEntry>, Boolean> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val shizukuReady = ShizukuStateMachine.isRunning()

        // 1. Collect what standard ActivityManager exposes
        val runningByPkg = mutableMapOf<String, MutableList<ActivityManager.RunningAppProcessInfo>>()
        runCatching {
            am?.runningAppProcesses.orEmpty().forEach { proc ->
                proc.pkgList.orEmpty().forEach { pkg ->
                    runningByPkg.getOrPut(pkg) { mutableListOf() }.add(proc)
                }
            }
        }

        // 2. If Shizuku is running, enrich real PID / RSS via `ps` (never fabricated)
        val psMap = mutableMapOf<String, MutableList<Pair<Int, Int>>>() // pkg -> (pid, rssKb)
        if (shizukuReady) {
            runCatching {
                val res = LabsShellHelper.execShell("ps -A -o PID,RSS,NAME 2>/dev/null || ps -o pid,rss,args 2>/dev/null")
                if (res.success && res.stdout.isNotBlank()) {
                    res.stdout.lineSequence().drop(1).forEach { line ->
                        val parts = line.trim().split(Regex("\\s+"), limit = 3)
                        if (parts.size == 3) {
                            val pid = parts[0].toIntOrNull() ?: return@forEach
                            val rssKb = parts[1].toIntOrNull() ?: return@forEach
                            val name = parts[2].substringBefore(':').substringBefore(' ')
                            if (name.contains('.')) {
                                psMap.getOrPut(name) { mutableListOf() }.add(pid to rssKb)
                            }
                        }
                    }
                }
            }
        }

        val installed = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(0)
            }
        }.getOrDefault(emptyList())

        val entries = installed.mapNotNull { pi ->
            val ai = pi.applicationInfo ?: return@mapNotNull null
            val pkg = pi.packageName
            val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(pkg)
            val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val amProcs = runningByPkg[pkg].orEmpty()
            val psProcs = psMap[pkg].orEmpty()

            val pids = (amProcs.map { it.pid } + psProcs.map { it.first }).distinct().filter { it > 0 }
            val isRunning = pids.isNotEmpty()
            val isForeground = amProcs.any {
                it.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE
            }
            val importanceLabel = amProcs.minByOrNull { it.importance }?.let { importanceName(it.importance) }
                ?: if (isRunning) "Running (Shizuku)" else "Stopped"

            // Memory: Debug.MemoryInfo only for accessible PIDs
            var pssKb: Int? = null
            var privateDirtyKb: Int? = null
            var sharedDirtyKb: Int? = null
            if (am != null && amProcs.isNotEmpty()) {
                runCatching {
                    val infos = am.getProcessMemoryInfo(amProcs.map { it.pid }.toIntArray())
                    if (infos.isNotEmpty()) {
                        pssKb = infos.sumOf { it.totalPss }.takeIf { it > 0 }
                        privateDirtyKb = infos.sumOf { it.totalPrivateDirty }.takeIf { it >= 0 }
                        sharedDirtyKb = infos.sumOf { it.totalSharedDirty }.takeIf { it >= 0 }
                    }
                }
            }
            val rssKb = if (psProcs.isNotEmpty()) psProcs.sumOf { it.second }.takeIf { it > 0 } else null
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode else {
                @Suppress("DEPRECATION")
                pi.versionCode.toLong()
            }
            val source = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    pm.getInstallSourceInfo(pkg).installingPackageName
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstallerPackageName(pkg)
                }
            }.getOrNull()

            MonitoredAppEntry(
                packageName = pkg,
                appName = label,
                versionName = pi.versionName ?: "—",
                versionCode = vCode,
                isSystem = isSystem,
                uid = ai.uid,
                isRunning = isRunning,
                isForeground = isForeground,
                pids = pids,
                processCount = pids.size,
                pssKb = pssKb,
                rssKb = rssKb,
                privateDirtyKb = privateDirtyKb,
                sharedDirtyKb = sharedDirtyKb,
                importanceLabel = importanceLabel,
                installSource = source,
                dataSource = when {
                    psProcs.isNotEmpty() && amProcs.isNotEmpty() -> "Shizuku + ActivityManager"
                    psProcs.isNotEmpty() -> "Shizuku (ps)"
                    amProcs.isNotEmpty() -> "ActivityManager"
                    else -> "PackageManager"
                }
            )
        }.sortedWith(compareByDescending<MonitoredAppEntry> { it.isRunning }.thenByDescending { it.rssKb ?: it.pssKb ?: 0 }.thenBy { it.appName.lowercase() })

        entries to shizukuReady
    }

    suspend fun forceStop(packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!ShizukuStateMachine.isRunning()) return@withContext false
        if (!Regex("^[A-Za-z0-9._]+$").matches(packageName)) return@withContext false
        LabsShellHelper.execShell("am force-stop $packageName").success
    }

    fun openApp(context: Context, packageName: String): Boolean {
        return runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(context: Context, packageName: String) {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private fun importanceName(importance: Int): String = when (importance) {
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND -> "Foreground"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE -> "Foreground Service"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE -> "Visible"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_PERCEPTIBLE -> "Perceptible"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE -> "Background Service"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED -> "Cached"
        else -> "Background ($importance)"
    }
}
