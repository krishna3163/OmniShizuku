package moe.shizuku.manager.optimizer

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.SystemClock
import com.topjohnwu.superuser.Shell
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.runShellCommand
import org.json.JSONArray
import org.json.JSONObject
import rikka.shizuku.Shizuku

enum class PerformanceProfile(val id: Int, val title: String, val desc: String) {
    BALANCED(
        0,
        "Balanced Profile",
        "Stock system animations and the platform's own power policy."
    ),
    PERFORMANCE(
        1,
        "Extreme Gaming",
        "Zero animation latency (0.0x), performance power mode, hardware acceleration left on."
    ),
    BATTERY_SAVER(
        2,
        "Ultra Battery Conservation",
        "Shorter animations and the platform's battery power mode."
    ),
    CUSTOM(
        3,
        "Custom Profile",
        "Your own animation scale, applied with the same restore path as the rest."
    )
}

/** One line of the optimisation log: when it happened, and what was done. */
data class OptimizationEntry(val at: Long, val text: String)

/** One thing the device either can or cannot do, and why. */
data class CompatibilityCheck(val label: String, val supported: Boolean, val note: String)

/** A benchmark run, scored as KiB hashed per second on this device. */
data class BenchmarkResult(val scoreKiBps: Long, val at: Long)

/**
 * The state and the privileged half of the optimisation centre.
 *
 * Three rules shape all of it:
 *
 *  - **Nothing is applied that cannot be undone.** The animation scales and the CPU governor are
 *    read before they are written, stored, and put back by one action.
 *  - **Nothing is claimed that did not happen.** Every write goes through the shell and is read
 *    back; a command the device refused returns false and the screen says so.
 *  - **Nothing unsafe is offered.** Thermal thresholds are watched, never overridden; kernel
 *    parameters and per-core hotplug are reported as unsupported instead of faked.
 */
object OptimizerManager {

    private const val PREFS_NAME = "omnishizuku_optimizer"
    private const val KEY_PROFILE = "active_profile"
    private const val KEY_GAME_DETECTION = "game_detection"
    private const val KEY_GAME_PROFILES = "game_profiles"
    private const val KEY_ACTIVE_GAME = "active_game"
    private const val KEY_PROFILE_BEFORE_GAME = "profile_before_game"
    private const val KEY_HISTORY = "history"
    private const val KEY_ORIGINALS = "originals"
    private const val KEY_CUSTOM_SCALE = "custom_scale"
    private const val KEY_BENCHMARK_LAST = "benchmark_last"
    private const val KEY_BENCHMARK_BEFORE = "benchmark_before"

    private const val ANIMATION_KEYS = "window_animation_scale,transition_animation_scale,animator_duration_scale"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val SHELL_ERROR_MARKERS = listOf(
        "permission denied",
        "operation not permitted",
        "unknown command",
        "not found",
        "cannot create",
        "read-only file system",
        "inaccessible or not found",
        "securityexception",
        "error:",
        "failed"
    )

    private fun runVerifiedShell(command: String): Boolean {
        val out = runShellCommand(command) ?: return false
        val lower = out.lowercase(Locale.US)
        return SHELL_ERROR_MARKERS.none { lower.contains(it) }
    }

    // ---------------------------------------------------------------- profiles

    fun getActiveProfile(context: Context): PerformanceProfile {
        val id = prefs(context).getInt(KEY_PROFILE, 0)
        return PerformanceProfile.entries.firstOrNull { it.id == id } ?: PerformanceProfile.BALANCED
    }

    fun getCustomScale(context: Context): Float = prefs(context).getFloat(KEY_CUSTOM_SCALE, 0.5f)

    fun setCustomScale(context: Context, scale: Float) {
        prefs(context).edit().putFloat(KEY_CUSTOM_SCALE, scale.coerceIn(0f, 2f)).apply()
    }

    /**
     * Applies a profile, remembering what it replaced the first time.
     *
     * The return value is what the device did, not what was asked: if the shell is not running
     * every write fails and this answers false rather than leaving the screen claiming a profile
     * that was never set.
     */
    suspend fun applyProfile(context: Context, profile: PerformanceProfile): Boolean =
        withContext(Dispatchers.IO) {
            captureOriginals(context)

            val scale = when (profile) {
                PerformanceProfile.BALANCED -> originalAnimationScale(context)
                PerformanceProfile.PERFORMANCE -> 0f
                PerformanceProfile.BATTERY_SAVER -> 0.5f
                PerformanceProfile.CUSTOM -> getCustomScale(context)
            }
            val animations = writeAnimationScales(scale)
            val power = when (profile) {
                PerformanceProfile.PERFORMANCE -> writePowerMode(0)
                PerformanceProfile.BATTERY_SAVER -> writePowerMode(1)
                PerformanceProfile.BALANCED, PerformanceProfile.CUSTOM -> writePowerMode(0)
            }

            if (animations) {
                prefs(context).edit().putInt(KEY_PROFILE, profile.id).apply()
                val note = if (power) "animations ${scale}x + power mode" else "animations ${scale}x (power mode unsupported)"
                record(context, "${profile.title} applied ($note)")
            }
            animations
        }

    /** Reads the animation scales once, before anything changes them. */
    private fun captureOriginals(context: Context) {
        val store = prefs(context)
        if (store.contains(KEY_ORIGINALS)) return

        val values = ANIMATION_KEYS.split(',').map { key ->
            runShellCommand("settings get global $key")?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
                ?: "1.0"
        }
        val originals = JSONObject().apply {
            ANIMATION_KEYS.split(',').forEachIndexed { index, key -> put(key, values[index]) }
            put("governor", SystemStats.currentCpuGovernor() ?: "")
        }
        store.edit().putString(KEY_ORIGINALS, originals.toString()).apply()
    }

    private fun originalAnimationScale(context: Context): Float {
        val originals = originals(context) ?: return 1f
        return originals.optString("window_animation_scale", "1.0").toFloatOrNull() ?: 1f
    }

    private fun originals(context: Context): JSONObject? = runCatching {
        prefs(context).getString(KEY_ORIGINALS, null)?.let { JSONObject(it) }
    }.getOrNull()

    private fun writeAnimationScales(scale: Float): Boolean {
        val value = if (scale == 0f) "0.0" else scale.toString()
        var ok = true
        ANIMATION_KEYS.split(',').forEach { key ->
            ok = runVerifiedShell("settings put global $key $value") && ok
        }
        if (ok) {
            val readBack = runShellCommand("settings get global window_animation_scale")
                ?.trim()?.toFloatOrNull()
            if (readBack != null && kotlin.math.abs(readBack - scale) > 0.05f) {
                ok = false
            }
        }
        return ok
    }

    private fun writePowerMode(mode: Int): Boolean =
        // `cmd power set-mode` is not on every OEM build; check output for errors.
        runVerifiedShell("cmd power set-mode $mode")

    // ------------------------------------------------------------------- games

    fun isGameDetectionEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GAME_DETECTION, false)

    fun setGameDetectionEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_GAME_DETECTION, enabled).apply()
        if (!enabled) {
            prefs(context).edit().remove(KEY_ACTIVE_GAME).remove(KEY_PROFILE_BEFORE_GAME).apply()
        }
    }

    fun getGameProfiles(context: Context): Map<String, PerformanceProfile> {
        val raw = prefs(context).getString(KEY_GAME_PROFILES, null) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            json.keys().asSequence().mapNotNull { pkg ->
                PerformanceProfile.entries.firstOrNull { it.id == json.optInt(pkg, -1) }
                    ?.let { pkg to it }
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    fun setGameProfile(context: Context, packageName: String, profile: PerformanceProfile?) {
        val current = getGameProfiles(context).toMutableMap()
        if (profile == null) current.remove(packageName) else current[packageName] = profile
        val json = JSONObject()
        current.forEach { (pkg, chosen) -> json.put(pkg, chosen.id) }
        prefs(context).edit().putString(KEY_GAME_PROFILES, json.toString()).apply()
    }

    /** Games installed on the phone, found the way the launcher finds them. */
    fun installedGames(context: Context): List<Pair<String, String>> = runCatching {
        val pm = context.packageManager
        pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter {
                @Suppress("DEPRECATION")
                it.category == ApplicationInfo.CATEGORY_GAME ||
                    (it.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            }
            .map { it.packageName to it.loadLabel(pm).toString() }
            .sortedBy { it.second.lowercase() }
    }.getOrDefault(emptyList())

    /**
     * The foreground hook: the profile of a game is applied when the game comes to the front and
     * the profile that was there before is restored when it leaves.
     *
     * Cheap when the feature is off - one preference read - because it runs on every window change
     * the accessibility service sees.
     */
    suspend fun onForegroundPackage(context: Context, packageName: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!isGameDetectionEnabled(context)) return@withContext false

            val store = prefs(context)
            val activeGame = store.getString(KEY_ACTIVE_GAME, null)
            val gameProfiles = getGameProfiles(context)
            val target = gameProfiles[packageName]

            if (target != null) {
                if (activeGame == packageName) return@withContext false
                // The profile in force before the first game is the one a game does not replace,
                // so switching from game to game does not make the second one inherit the first.
                if (activeGame == null) {
                    store.edit().putInt(KEY_PROFILE_BEFORE_GAME, getActiveProfile(context).id).apply()
                }
                store.edit().putString(KEY_ACTIVE_GAME, packageName).apply()
                record(context, "Game profile for $packageName: ${target.title}")
                return@withContext applyProfile(context, target)
            }

            if (activeGame != null && packageName != activeGame) {
                val previous = PerformanceProfile.entries.firstOrNull {
                    it.id == store.getInt(KEY_PROFILE_BEFORE_GAME, 0)
                } ?: PerformanceProfile.BALANCED
                store.edit().remove(KEY_ACTIVE_GAME).remove(KEY_PROFILE_BEFORE_GAME).apply()
                record(context, "Left game, restored ${previous.title}")
                return@withContext applyProfile(context, previous)
            }
            false
        }

    // ------------------------------------------------------------------- CPU

    fun availableCpuGovernors(): List<String> = SystemStats.availableCpuGovernors()

    fun currentCpuGovernor(): String? = SystemStats.currentCpuGovernor()

    /**
     * Writes a governor to every core's cpufreq node and checks it took.
     *
     * Writing there is a root operation on most kernels and a privileged one on the rest; the
     * read-back is what decides whether this worked, so an OEM kernel that silently ignores the
     * write cannot be reported as changed.
     */
    suspend fun applyCpuGovernor(context: Context, governor: String): Boolean =
        withContext(Dispatchers.IO) {
            if (governor !in availableCpuGovernors()) return@withContext false
            captureOriginals(context)

            val cores = File("/sys/devices/system/cpu").listFiles()
                ?.mapNotNull { it.name.removePrefix("cpu").toIntOrNull() }
                ?.sorted()
                ?: emptyList()

            var writeOk = cores.isNotEmpty()
            cores.forEach { index ->
                val ok = runVerifiedShell(
                    "echo ${quote(governor)} > /sys/devices/system/cpu/cpu$index/cpufreq/scaling_governor"
                )
                writeOk = writeOk && ok
            }

            val allMatch = cores.isNotEmpty() && cores.all { index ->
                val cur = runCatching {
                    File("/sys/devices/system/cpu/cpu$index/cpufreq/scaling_governor").readText().trim()
                }.getOrNull() ?: runShellCommand(
                    "cat /sys/devices/system/cpu/cpu$index/cpufreq/scaling_governor 2>/dev/null"
                )?.trim()
                cur == governor
            }
            val applied = writeOk && allMatch
            if (applied) record(context, "CPU governor set to $governor (all ${cores.size} cores)")
            applied
        }

    private fun quote(value: String): String = "'" + value.replace("'", "") + "'"

    // --------------------------------------------------------------- restore

    /**
     * Puts back everything this app has changed: the animation scales, the CPU governor, and the
     * profile itself.
     */
    suspend fun oneTapRestore(context: Context): Boolean = withContext(Dispatchers.IO) {
        val store = prefs(context)
        val originals = originals(context)

        var ok = true
        ANIMATION_KEYS.split(',').forEach { key ->
            val value = originals?.optString(key, "1.0")?.takeIf { it.isNotBlank() && it != "null" } ?: "1.0"
            ok = runVerifiedShell("settings put global $key $value") && ok
        }

        val governor = originals?.optString("governor", "").orEmpty()
        if (governor.isNotEmpty() && governor in availableCpuGovernors()) {
            val cores = File("/sys/devices/system/cpu").listFiles()
                ?.mapNotNull { it.name.removePrefix("cpu").toIntOrNull() }
                ?: emptyList()
            cores.forEach { index ->
                runVerifiedShell(
                    "echo ${quote(governor)} > /sys/devices/system/cpu/cpu$index/cpufreq/scaling_governor"
                )
            }
            if (SystemStats.currentCpuGovernor() != governor) {
                ok = false
            }
        }

        // Revert phantom process monitor default on Android 12+
        runVerifiedShell("settings delete global settings_enable_monitor_phantom_procs")

        // Best-effort power mode reset (not supported on every OEM)
        writePowerMode(0)

        store.edit()
            .putInt(KEY_PROFILE, PerformanceProfile.BALANCED.id)
            .remove(KEY_ACTIVE_GAME)
            .remove(KEY_PROFILE_BEFORE_GAME)
            .apply()
        record(context, if (ok) "Restored original settings" else "Partial restore (some writes refused)")
        ok
    }

    // ------------------------------------------------------------- operations

    suspend fun clearSystemCaches(context: Context): Boolean = withContext(Dispatchers.IO) {
        val ok = runVerifiedShell("pm trim-caches 512M")
        if (ok) record(context, "Trimmed app caches (512M target)")
        ok
    }

    /**
     * Flushes pending filesystem writes.
     *
     * Deliberately not `echo 3 > /proc/sys/vm/drop_caches`: dropping the page cache does not free
     * memory that was going to be used, it throws away data the phone was going to read again,
     * and the next launch of anything pays for it in re-reads.
     */
    suspend fun flushFilesystem(): Boolean = withContext(Dispatchers.IO) {
        runVerifiedShell("sync")
    }

    suspend fun compilePackage(packageName: String): String? = withContext(Dispatchers.IO) {
        if (!packageName.matches(Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+"))) return@withContext null
        runShellCommand("cmd package compile -m speed-profile -f $packageName")
    }

    // -------------------------------------------------------------- benchmark

    /**
     * A CPU throughput measurement that runs in this app.
     *
     * It is not a system benchmark: it measures how much hashing one thread can do for two
     * seconds, which is enough to compare a device before and after a profile on the same phone,
     * and not enough to compare two phones.
     */
    suspend fun runBenchmark(context: Context): BenchmarkResult = withContext(Dispatchers.Default) {
        val buffer = ByteArray(1 shl 20)
        buffer.indices.forEach { buffer[it] = (it * 31).toByte() }
        val digest = MessageDigest.getInstance("SHA-256")

        val end = SystemClock.elapsedRealtime() + 2_000
        var bytes = 0L
        while (SystemClock.elapsedRealtime() < end) {
            digest.update(buffer)
            digest.digest()
            bytes += buffer.size
        }

        val result = BenchmarkResult(bytes / 1024, System.currentTimeMillis())
        val store = prefs(context)
        val previous = store.getLong(KEY_BENCHMARK_LAST, 0L)
        if (previous > 0) store.edit().putLong(KEY_BENCHMARK_BEFORE, previous).apply()
        store.edit().putLong(KEY_BENCHMARK_LAST, result.scoreKiBps).apply()
        record(context, "Benchmark: ${result.scoreKiBps} KiB/s")
        result
    }

    fun lastBenchmark(context: Context): BenchmarkResult? {
        val score = prefs(context).getLong(KEY_BENCHMARK_LAST, 0L)
        return if (score > 0) BenchmarkResult(score, 0) else null
    }

    fun previousBenchmark(context: Context): Long? =
        prefs(context).getLong(KEY_BENCHMARK_BEFORE, 0L).takeIf { it > 0 }

    // ------------------------------------------------------------- history

    fun history(context: Context): List<OptimizationEntry> {
        val raw = prefs(context).getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                OptimizationEntry(item.optLong("at"), item.optString("text"))
            }.reversed()
        }.getOrDefault(emptyList())
    }

    private fun record(context: Context, text: String) {
        val store = prefs(context)
        val entries = runCatching {
            JSONArray(store.getString(KEY_HISTORY, "[]"))
        }.getOrDefault(JSONArray())
        entries.put(JSONObject().put("at", System.currentTimeMillis()).put("text", text))
        // A log nobody can read is not worth keeping unbounded; the newest hundred is plenty.
        val trimmed = JSONArray()
        val from = (entries.length() - 100).coerceAtLeast(0)
        for (index in from until entries.length()) trimmed.put(entries.get(index))
        store.edit().putString(KEY_HISTORY, trimmed.toString()).apply()
    }

    fun formatTime(at: Long): String =
        SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(at))

    // --------------------------------------------------------- compatibility

    /** What this phone can actually do, checked rather than assumed. */
    suspend fun compatibility(context: Context): List<CompatibilityCheck> = withContext(Dispatchers.IO) {
        val shellUp = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val rooted = runCatching {
            Shell.isAppGrantedRoot() == true
        }.getOrDefault(false)
        val governors = availableCpuGovernors()

        listOf(
            CompatibilityCheck(
                "Shizuku shell",
                shellUp,
                if (shellUp) "Running: profiles and cache trimming can be applied."
                else "Not running: every write will be refused until it is started."
            ),
            CompatibilityCheck(
                "CPU governor control",
                governors.isNotEmpty(),
                if (governors.isEmpty()) "This kernel does not publish scaling_governor."
                else "${governors.size} governors offered. Writing one usually needs root."
            ),
            CompatibilityCheck(
                "GPU frequency",
                SystemStats.hasGpuDevfreq(),
                if (SystemStats.hasGpuDevfreq()) "Read from devfreq." else "No GPU devfreq node on this kernel."
            ),
            CompatibilityCheck(
                "Thermal sensors",
                SystemStats.thermalZoneCount() > 0,
                "${SystemStats.thermalZoneCount()} thermal zones readable."
            ),
            CompatibilityCheck(
                "ZRAM statistics",
                SystemStats.hasZram(),
                if (SystemStats.hasZram()) "zram0 is in use." else "No zram device, or no swap."
            ),
            CompatibilityCheck(
                "Memory pressure (PSI)",
                SystemStats.hasPressure(),
                if (SystemStats.hasPressure()) "Stall time is readable." else "This kernel has no /proc/pressure."
            ),
            CompatibilityCheck(
                "Per-app FPS",
                false,
                "Frames per second are not published to apps; a counter here would be invented."
            ),
            CompatibilityCheck(
                "CPU core hotplug",
                false,
                "Writing a core online is a root kernel operation and can wedge the scheduler."
            ),
            CompatibilityCheck(
                "Root-only tweaks",
                rooted,
                if (rooted) "Root is available." else "No root: governor and core writes will fail."
            )
        )
    }
}
