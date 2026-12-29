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
import java.util.concurrent.ConcurrentHashMap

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
    private data class CachedPkgMeta(
        val appName: String,
        val versionName: String,
        val versionCode: Long,
        val isSystem: Boolean,
        val uid: Int,
        val installSource: String?
    )

    private data class OomProcInfo(
        val curState: String,
        val pssKb: Int?
    )

    private val pkgMetaCache = ConcurrentHashMap<String, CachedPkgMeta>()
    private val oomHeaderRegex = Regex("""\b\d+:([A-Za-z0-9._]+)(?::[^/\s]+)?/""")
    private val oomStateRegex = Regex("""state:\s+cur=([A-Z]+).*?lastPss=([0-9.]+)(KB|MB|GB|B)""")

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

        // 2. If Shizuku is running, enrich real PID / RSS via `ps` and procState/PSS via `dumpsys activity oom`
        val psMap = mutableMapOf<String, MutableList<Pair<Int, Int>>>() // pkg -> (pid, rssKb)
        val oomMap = mutableMapOf<String, MutableList<OomProcInfo>>()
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
            runCatching {
                val oomRes = LabsShellHelper.execShell("dumpsys activity oom 2>/dev/null", timeoutSeconds = 4L)
                if (oomRes.success && oomRes.stdout.isNotBlank()) {
                    var currentPkg: String? = null
                    for (line in oomRes.stdout.lineSequence()) {
                        val headerMatch = oomHeaderRegex.find(line)
                        if (headerMatch != null) {
                            currentPkg = headerMatch.groupValues[1]
                            continue
                        }
                        val pkg = currentPkg ?: continue
                        val stateMatch = oomStateRegex.find(line)
                        if (stateMatch != null) {
                            val cur = stateMatch.groupValues[1]
                            val num = stateMatch.groupValues[2].toDoubleOrNull()
                            val unit = stateMatch.groupValues[3]
                            val pssKb = num?.let {
                                when (unit) {
                                    "GB" -> (it * 1024 * 1024).toInt()
                                    "MB" -> (it * 1024).toInt()
                                    "KB" -> it.toInt()
                                    else -> (it / 1024).toInt()
                                }
                            }?.takeIf { it > 0 }
                            oomMap.getOrPut(pkg) { mutableListOf() }.add(OomProcInfo(cur, pssKb))
                            currentPkg = null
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
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode else {
                @Suppress("DEPRECATION")
                pi.versionCode.toLong()
            }
            val cacheKey = "$pkg:$vCode"
            val meta = pkgMetaCache.getOrPut(cacheKey) {
                val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(pkg)
                val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val source = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        pm.getInstallSourceInfo(pkg).installingPackageName
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getInstallerPackageName(pkg)
                    }
                }.getOrNull()
                CachedPkgMeta(
                    appName = label,
                    versionName = pi.versionName ?: "—",
                    versionCode = vCode,
                    isSystem = isSystem,
                    uid = ai.uid,
                    installSource = source
                )
            }

            val amProcs = runningByPkg[pkg].orEmpty()
            val psProcs = psMap[pkg].orEmpty()
            val oomProcs = oomMap[pkg].orEmpty()

            val pids = (amProcs.map { it.pid } + psProcs.map { it.first }).distinct().filter { it > 0 }
            val isRunning = pids.isNotEmpty() || oomProcs.isNotEmpty()
            val isForeground = amProcs.any {
                it.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE
            } || oomProcs.any { it.curState in FOREGROUND_OOM_STATES }

            val importanceLabel = amProcs.minByOrNull { it.importance }?.let { importanceName(it.importance) }
                ?: oomProcs.minByOrNull { oomPriority(it.curState) }?.let { oomStateName(it.curState) }
                ?: if (isRunning) "Running (Shizuku)" else "Stopped"

            // Memory: Debug.MemoryInfo for accessible PIDs, or OOM lastPss fallback from Shizuku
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
            if (pssKb == null && oomProcs.isNotEmpty()) {
                pssKb = oomProcs.mapNotNull { it.pssKb }.sum().takeIf { it > 0 }
            }
            val rssKb = if (psProcs.isNotEmpty()) psProcs.sumOf { it.second }.takeIf { it > 0 } else null

            MonitoredAppEntry(
                packageName = pkg,
                appName = meta.appName,
                versionName = meta.versionName,
                versionCode = meta.versionCode,
                isSystem = meta.isSystem,
                uid = meta.uid,
                isRunning = isRunning,
                isForeground = isForeground,
                pids = pids,
                processCount = pids.size,
                pssKb = pssKb,
                rssKb = rssKb,
                privateDirtyKb = privateDirtyKb,
                sharedDirtyKb = sharedDirtyKb,
                importanceLabel = importanceLabel,
                installSource = meta.installSource,
                dataSource = when {
                    psProcs.isNotEmpty() && oomProcs.isNotEmpty() -> "Shizuku (ps + oom)"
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

    private val FOREGROUND_OOM_STATES = setOf("TOP", "FG", "FGS", "BFGS", "PER", "VIS")

    private fun oomPriority(state: String): Int = when (state) {
        "TOP" -> 0
        "FG" -> 1
        "FGS", "BFGS" -> 2
        "PER" -> 3
        "VIS" -> 4
        "SVC" -> 5
        else -> 6
    }

    private fun oomStateName(state: String): String = when (state) {
        "TOP", "FG" -> "Foreground"
        "FGS", "BFGS" -> "Foreground Service"
        "PER" -> "Persistent"
        "VIS" -> "Visible"
        "SVC" -> "Background Service"
        "CAC", "CEM" -> "Cached"
        else -> "Running ($state)"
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
