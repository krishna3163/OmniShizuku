package moe.shizuku.manager.labs.soundmaster

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.os.Build
import androidx.core.content.ContextCompat
import rikka.shizuku.Shizuku
import java.io.File

enum class AudioFeatureSupport(val label: String) {
    SUPPORTED("Supported"),
    SUPPORTED_WITH_SHIZUKU("Supported with Shizuku"),
    SUPPORTED_WITH_ROOT("Supported with Root"),
    PARTIALLY_SUPPORTED("Partially Supported"),
    EXPERIMENTAL("Experimental"),
    UNSUPPORTED("Unsupported")
}

data class AudioCompatibilityReport(
    val androidVersion: String,
    val apiLevel: Int,
    val manufacturer: String,
    val model: String,
    val availableEffects: Set<String>,
    val outputDevices: List<String>,
    val shizukuRunning: Boolean,
    val shizukuPermissionGranted: Boolean,
    val hasVolumeKeyLongPressPermission: Boolean,
    val rootBinaryPresent: Boolean,
    val perSessionEqSupport: AudioFeatureSupport,
    val dynamicsProcessingSupport: AudioFeatureSupport,
    val globalEqSupport: AudioFeatureSupport,
    val volumeKeyLongPressSupport: AudioFeatureSupport
)

/**
 * Honest device-capability & Shizuku permission checker for SoundMaster DSP.
 * Never reports a green/supported state for blocked OEM or platform capabilities.
 */
object AudioCompatibilityManager {

    const val PERM_VOLUME_KEY_LONG_PRESS = "android.permission.SET_VOLUME_KEY_LONG_PRESS_LISTENER"

    fun buildVolumeKeyAdbCommand(packageName: String): String =
        "adb shell pm grant $packageName $PERM_VOLUME_KEY_LONG_PRESS"

    fun isShizukuAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasShizukuPermission(): Boolean = runCatching {
        Shizuku.pingBinder() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun hasVolumeKeyLongPressPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, PERM_VOLUME_KEY_LONG_PRESS) == PackageManager.PERMISSION_GRANTED

    /**
     * Attempts to grant SET_VOLUME_KEY_LONG_PRESS_LISTENER via Shizuku and verifies
     * the actual permission state afterwards — never fakes success.
     */
    fun grantVolumeKeyLongPressViaShizuku(context: Context): Boolean {
        if (!hasShizukuPermission()) return false
        val cmd = "pm grant ${context.packageName} $PERM_VOLUME_KEY_LONG_PRESS"
        runCatching {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val process = method.invoke(null, arrayOf("sh", "-c", cmd), null, null) as? Process
            process?.waitFor()
        }
        return hasVolumeKeyLongPressPermission(context)
    }

    fun inspect(context: Context): AudioCompatibilityReport {
        val effects = runCatching {
            AudioEffect.queryEffects()?.mapNotNull { it.name }?.toSet().orEmpty()
        }.getOrDefault(emptySet())

        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val outputs = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && am != null) {
                am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { device ->
                    val name = device.productName?.toString().orEmpty()
                    if (name.isNotBlank()) name else "Output type ${device.type}"
                }.distinct()
            } else {
                emptyList()
            }
        }.getOrDefault(emptyList())

        val shizukuAlive = isShizukuAlive()
        val shizukuGranted = hasShizukuPermission()
        val hasVolKeyPerm = hasVolumeKeyLongPressPermission(context)
        val rootPresent = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su").any { File(it).exists() }

        val perSessionEq = if (effects.any { it.contains("Equalizer", ignoreCase = true) }) {
            AudioFeatureSupport.SUPPORTED
        } else {
            AudioFeatureSupport.PARTIALLY_SUPPORTED
        }

        val dynamicsSupport = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            AudioFeatureSupport.SUPPORTED
        } else {
            AudioFeatureSupport.UNSUPPORTED
        }

        val globalEq = when {
            rootPresent -> AudioFeatureSupport.SUPPORTED_WITH_ROOT
            else -> AudioFeatureSupport.EXPERIMENTAL
        }

        val volKeySupport = when {
            hasVolKeyPerm -> AudioFeatureSupport.SUPPORTED
            shizukuGranted -> AudioFeatureSupport.SUPPORTED_WITH_SHIZUKU
            else -> AudioFeatureSupport.PARTIALLY_SUPPORTED
        }

        return AudioCompatibilityReport(
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            apiLevel = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER ?: "Unknown",
            model = Build.MODEL ?: "Unknown",
            availableEffects = effects,
            outputDevices = outputs,
            shizukuRunning = shizukuAlive,
            shizukuPermissionGranted = shizukuGranted,
            hasVolumeKeyLongPressPermission = hasVolKeyPerm,
            rootBinaryPresent = rootPresent,
            perSessionEqSupport = perSessionEq,
            dynamicsProcessingSupport = dynamicsSupport,
            globalEqSupport = globalEq,
            volumeKeyLongPressSupport = volKeySupport
        )
    }
}
