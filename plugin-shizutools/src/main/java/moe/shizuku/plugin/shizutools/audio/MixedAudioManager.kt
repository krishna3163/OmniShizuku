package moe.shizuku.plugin.shizutools.audio

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import moe.shizuku.plugin.shizutools.audio.lib.ShizukuRunner
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.suspendCoroutine

data class MixedAudioApp(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean,
    val category: Int,
    val playMode: String?,
    val focusMode: String?,
    val hasBackup: Boolean,
    val lastModifiedMillis: Long?
)

data class MixedAudioAppLoad(
    val apps: List<MixedAudioApp>,
    val statusError: String?
)

object MixedAudioManager {

    private const val PREFS_NAME = "mixed_audio_rules"
    private const val KEY_PREFIX = "mode:"
    private const val TIME_PREFIX = "modified:"
    private const val OP_PLAY_AUDIO = "PLAY_AUDIO"
    private const val OP_AUDIO_FOCUS = "TAKE_AUDIO_FOCUS"

    private val validModes = setOf("allow", "ignore", "deny", "default", "foreground", "errored")
    private val packageNamePattern = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

    suspend fun loadApps(context: Context): MixedAudioAppLoad {
        val packageManager = context.packageManager
        val installed = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
        val systemApps = installed.associateBy(
            keySelector = { it.packageName },
            valueTransform = { (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
        )
        val labels = installed.associate { info ->
            info.packageName to packageManager.getApplicationLabel(info).toString()
        }
        val categories = installed.associate { info ->
            info.packageName to if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                info.category
            } else {
                ApplicationInfo.CATEGORY_UNDEFINED
            }
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        pruneUninstalledBackups(context, systemApps.keys)
        val modifiedPackages = modifiedPackages(prefs)
        val lastModified = modifiedPackages.associateWith { prefs.getLong(TIME_PREFIX + it, 0L) }

        return try {
            val playDenied = queryPackages(OP_PLAY_AUDIO, "deny")
            val playIgnored = queryPackages(OP_PLAY_AUDIO, "ignore")
            val playAllowed = queryPackages(OP_PLAY_AUDIO, "allow")
            val focusIgnored = queryPackages(OP_AUDIO_FOCUS, "ignore")
            val focusDenied = queryPackages(OP_AUDIO_FOCUS, "deny")
            val focusAllowed = queryPackages(OP_AUDIO_FOCUS, "allow")
            val apps = labels.map { (packageName, label) ->
                MixedAudioApp(
                    packageName = packageName,
                    label = label,
                    isSystemApp = systemApps[packageName] == true,
                    category = categories[packageName] ?: ApplicationInfo.CATEGORY_UNDEFINED,
                    playMode = when {
                        packageName in playDenied -> "deny"
                        packageName in playIgnored -> "ignore"
                        packageName in playAllowed -> "allow"
                        else -> "default / no override detected"
                    },
                    focusMode = when {
                        packageName in focusIgnored -> "ignore"
                        packageName in focusDenied -> "deny"
                        packageName in focusAllowed -> "allow"
                        else -> "default / no override detected"
                    },
                    hasBackup = packageName in modifiedPackages,
                    lastModifiedMillis = lastModified[packageName]?.takeIf { it > 0L }
                )
            }.sortedBy { it.label.lowercase() }
            MixedAudioAppLoad(apps, null)
        } catch (error: Exception) {
            val apps = labels.map { (packageName, label) ->
                MixedAudioApp(
                    packageName = packageName,
                    label = label,
                    isSystemApp = systemApps[packageName] == true,
                    category = categories[packageName] ?: ApplicationInfo.CATEGORY_UNDEFINED,
                    playMode = null,
                    focusMode = null,
                    hasBackup = packageName in modifiedPackages,
                    lastModifiedMillis = lastModified[packageName]?.takeIf { it > 0L }
                )
            }.sortedBy { it.label.lowercase() }
            MixedAudioAppLoad(apps, error.message ?: "Could not read AppOps status")
        }
    }

    suspend fun setMuted(context: Context, packageName: String, muted: Boolean) {
        val mode = if (muted) "deny" else "allow"
        withOriginalModesBackedUp(context, packageName) {
            runCommand("appops set $packageName $OP_PLAY_AUDIO $mode")
        }
        touchBackup(context, packageName)
    }

    suspend fun enableMixedAudio(context: Context, packageName: String) {
        withOriginalModesBackedUp(context, packageName) {
            runCommand("appops set $packageName $OP_AUDIO_FOCUS ignore")
        }
        touchBackup(context, packageName)
    }

    suspend fun restoreOriginal(context: Context, packageName: String) {
        requireValidPackage(packageName)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val originalPlay = prefs.getString(modeKey(packageName, OP_PLAY_AUDIO), null)
        val originalFocus = prefs.getString(modeKey(packageName, OP_AUDIO_FOCUS), null)
        if (originalPlay == null || originalFocus == null) {
            throw IllegalStateException("No original AppOps backup exists for this app")
        }
        runCommand("appops set $packageName $OP_PLAY_AUDIO $originalPlay")
        runCommand("appops set $packageName $OP_AUDIO_FOCUS $originalFocus")
        clearBackup(context, packageName)
    }

    suspend fun restoreAllOriginal(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val packages = modifiedPackages(prefs)
        var restoredCount = 0
        for (packageName in packages) {
            restoreOriginal(context, packageName)
            restoredCount++
        }
        return restoredCount
    }

    fun modifiedPackages(context: Context): Set<String> =
        modifiedPackages(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    private suspend fun withOriginalModesBackedUp(
        context: Context,
        packageName: String,
        change: suspend () -> Unit
    ) {
        requireValidPackage(packageName)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val playKey = modeKey(packageName, OP_PLAY_AUDIO)
        val focusKey = modeKey(packageName, OP_AUDIO_FOCUS)
        if (!prefs.contains(playKey) || !prefs.contains(focusKey)) {
            val originalPlay = readAppOpMode(packageName, OP_PLAY_AUDIO)
            val originalFocus = readAppOpMode(packageName, OP_AUDIO_FOCUS)
            val editor = prefs.edit()
            if (!prefs.contains(playKey)) editor.putString(playKey, originalPlay)
            if (!prefs.contains(focusKey)) editor.putString(focusKey, originalFocus)
            editor.putLong(TIME_PREFIX + packageName, System.currentTimeMillis())
            if (!editor.commit()) {
                throw IllegalStateException("Could not save the original AppOps state")
            }
        }
        change()
    }

    private suspend fun readAppOpMode(packageName: String, operation: String): String {
        val output = runCommand("appops get $packageName $operation")
        if (output.trim().equals("No operations.", ignoreCase = true)) return "default"
        val operationLine = output.lineSequence()
            .firstOrNull { it.trimStart().startsWith("$operation:", ignoreCase = true) }
            ?: throw IllegalStateException("Could not determine the current $operation mode")
        val mode = operationLine.substringAfter(':').trim().substringBefore(';').trim().lowercase()
        if (mode !in validModes) {
            throw IllegalStateException("Unsupported $operation mode returned by Android: $mode")
        }
        return mode
    }

    private suspend fun queryPackages(operation: String, mode: String): Set<String> {
        val output = runCommand("appops query-op $operation $mode")
        return output.lineSequence()
            .map(String::trim)
            .filter { packageNamePattern.matches(it) }
            .toSet()
    }

    private suspend fun runCommand(command: String): String = suspendCoroutine { continuation ->
        val completed = AtomicBoolean(false)
        ShizukuRunner.command(command, object : ShizukuRunner.CommandResultListener {
            override fun onCommandResult(output: String, done: Boolean) {
                if (done && completed.compareAndSet(false, true)) {
                    continuation.resumeWith(Result.success(output.trim()))
                }
            }

            override fun onCommandError(error: String) {
                if (completed.compareAndSet(false, true)) {
                    continuation.resumeWith(Result.failure(IllegalStateException(error)))
                }
            }
        })
    }

    private fun pruneUninstalledBackups(context: Context, installedPackages: Set<String>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val removedPackages = modifiedPackages(prefs) - installedPackages
        if (removedPackages.isEmpty()) return
        val editor = prefs.edit()
        removedPackages.forEach { packageName ->
            editor.remove(TIME_PREFIX + packageName)
            editor.remove(modeKey(packageName, OP_PLAY_AUDIO))
            editor.remove(modeKey(packageName, OP_AUDIO_FOCUS))
        }
        editor.apply()
    }

    private fun modifiedPackages(prefs: android.content.SharedPreferences): Set<String> =
        prefs.all.keys
            .asSequence()
            .filter { it.startsWith("$KEY_PREFIX") && it.endsWith(":$OP_PLAY_AUDIO") }
            .map { it.removePrefix(KEY_PREFIX).removeSuffix(":$OP_PLAY_AUDIO") }
            .toSet()

    private fun touchBackup(context: Context, packageName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(TIME_PREFIX + packageName, System.currentTimeMillis())
            .apply()
    }

    private fun clearBackup(context: Context, packageName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(modeKey(packageName, OP_PLAY_AUDIO))
            .remove(modeKey(packageName, OP_AUDIO_FOCUS))
            .remove(TIME_PREFIX + packageName)
            .apply()
    }

    private fun modeKey(packageName: String, operation: String) =
        "$KEY_PREFIX$packageName:$operation"

    private fun requireValidPackage(packageName: String) {
        require(packageNamePattern.matches(packageName)) { "Invalid package name" }
    }
}
