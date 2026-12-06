package moe.shizuku.plugin.enforcedoze

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.plugin.core.ShizukuShell

object DozeManager {
    private const val PREFS_NAME = "enforce_doze_prefs"
    private const val KEY_AGGRESSIVE_DOZE = "aggressive_doze_enabled"
    private const val KEY_MOTION_KILL = "motion_kill_enabled"

    private fun getPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isAggressiveDozeEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_AGGRESSIVE_DOZE, false)

    fun setAggressiveDozeEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_AGGRESSIVE_DOZE, enabled).apply()
    }

    fun isMotionKillEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_MOTION_KILL, false)

    fun setMotionKillEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_MOTION_KILL, enabled).apply()
    }

    suspend fun getDeepDozeState(): String = withContext(Dispatchers.IO) {
        ShizukuShell.run("dumpsys deviceidle get deep")?.trim() ?: "UNKNOWN"
    }

    suspend fun getLightDozeState(): String = withContext(Dispatchers.IO) {
        ShizukuShell.run("dumpsys deviceidle get light")?.trim() ?: "UNKNOWN"
    }

    suspend fun forceDeepIdle(): String = withContext(Dispatchers.IO) {
        requestAndVerifyIdle(
            command = "dumpsys deviceidle force-idle deep",
            stateCommand = "dumpsys deviceidle get deep",
            label = "deep idle"
        )
    }

    suspend fun forceLightIdle(): String = withContext(Dispatchers.IO) {
        requestAndVerifyIdle(
            command = "dumpsys deviceidle force-idle light",
            stateCommand = "dumpsys deviceidle get light",
            label = "light idle"
        )
    }

    suspend fun stepIdle(): String = withContext(Dispatchers.IO) {
        ShizukuShell.run("dumpsys deviceidle step") ?: "Stepped"
    }

    suspend fun unforceIdle(): String = withContext(Dispatchers.IO) {
        val result = ShizukuShell.run("dumpsys deviceidle unforce")
            ?: return@withContext "Reset command unavailable; check Shizuku."
        val deep = ShizukuShell.run("dumpsys deviceidle get deep")?.trim() ?: "unavailable"
        val light = ShizukuShell.run("dumpsys deviceidle get light")?.trim() ?: "unavailable"
        "Reset command sent; actual deep/light states: $deep / $light. $result".trim()
    }

    suspend fun disableMotion(): String = withContext(Dispatchers.IO) {
        ShizukuShell.run("dumpsys deviceidle disable motion") ?: "Motion disabled"
    }

    suspend fun enableMotion(): String = withContext(Dispatchers.IO) {
        ShizukuShell.run("dumpsys deviceidle enable motion") ?: "Motion enabled"
    }

    suspend fun getDozeSettingsRaw(): String = withContext(Dispatchers.IO) {
        val out = ShizukuShell.run("dumpsys deviceidle") ?: return@withContext "Unavailable"
        val lines = out.lines()
        val startIndex = lines.indexOfFirst { it.trim().startsWith("Settings:") }
        if (startIndex != -1) {
            lines.subList(startIndex, minOf(lines.size, startIndex + 30)).joinToString("\n")
        } else {
            out.take(500)
        }
    }

    fun isDeviceIdleMode(context: Context): Boolean =
        (context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)
            ?.isDeviceIdleMode == true

    private fun requestAndVerifyIdle(
        command: String,
        stateCommand: String,
        label: String
    ): String {
        val result = ShizukuShell.run(command)
            ?: return "$label command unavailable; check Shizuku."
        val state = ShizukuShell.run(stateCommand)?.trim()
            ?: return "$label command sent, but actual state could not be verified."
        return "$label command sent; actual state: $state. $result".trim()
    }
}
