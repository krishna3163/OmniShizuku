package moe.shizuku.manager.pip

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.manage.InstalledPackages
import moe.shizuku.manager.utils.runShellCommand

data class PipAppState(
    val packageName: String,
    val label: String,
    val allowed: Boolean?,
    val uid: Int = 0
)

/** Per-package PiP app-op controls. Apps still need to declare PiP support in their manifest. */
object UniversalPipManager {
    private const val OP = "PICTURE_IN_PICTURE"

    suspend fun list(context: Context): List<PipAppState> = withContext(Dispatchers.IO) {
        val deniedOutput = runShellCommand("appops query-op $OP ignore")
        val denied = deniedOutput
            .orEmpty()
            .lineSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .toSet()
        val pm = context.packageManager
        InstalledPackages.all(context, 0)
            .filter { (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM == 0 }
            .map { info ->
                val label = runCatching {
                    val appInfo = info.applicationInfo ?: pm.getApplicationInfo(info.packageName, 0)
                    pm.getApplicationLabel(appInfo).toString()
                }.getOrDefault(info.packageName)
                PipAppState(info.packageName, label, deniedOutput?.let { info.packageName !in denied }, info.applicationInfo?.uid ?: 0)
            }
            .sortedBy { it.label.lowercase() }
    }

    suspend fun setAllowed(packageName: String, allowed: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (!packageName.matches(Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+"))) return@withContext false
        runShellCommand("appops set $packageName $OP ${if (allowed) "allow" else "ignore"}") != null
    }
}
