package moe.shizuku.manager.labs.common

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import moe.shizuku.manager.compat.DeviceCompatibilityHelper
import moe.shizuku.manager.compat.OemCompatibilityGuidance
import moe.shizuku.manager.compat.OemFamily
import moe.shizuku.manager.utils.EnvironmentUtils
import moe.shizuku.manager.utils.ShizukuStateMachine
import rikka.shizuku.Shizuku

/**
 * Supported privilege and execution backends across OmniShizuku Labs.
 */
@Serializable
enum class ExecutionMode(val displayName: String) {
    STANDARD_API("Standard Android API"),
    SHIZUKU("Shizuku"),
    ROOT("Root (su)"),
    ADB("ADB"),
    WIRELESS_ADB("Wireless Debugging")
}

/**
 * Explicit permission and capability status surfaced by every Labs tool.
 */
@Serializable
enum class PermissionStatus(val label: String, val isReady: Boolean) {
    AVAILABLE("Available", true),
    PERMISSION_REQUIRED("Permission required", false),
    SHIZUKU_DISCONNECTED("Shizuku disconnected", false),
    ROOT_UNAVAILABLE("Root unavailable", false),
    ADB_AUTH_REQUIRED("ADB authorization required", false),
    UNSUPPORTED_ANDROID_VERSION("Unsupported on this Android version", false),
    OEM_RESTRICTED("Restricted by OEM", false)
}

@Serializable
enum class LabToolId(val displayName: String, val shortCode: String) {
    FREEZER("App Freezer", "freezer"),
    SYSTEM_UI_TUNER("System UI Tuner", "systemuituner"),
    ENFORCE_DOZE("EnforceDoze", "enforcedoze"),
    CARRIER_TETHERING("Carrier Tethering Controller", "tethering"),
    MIXED_AUDIO("Mixed Audio & Focus", "audiofocus"),
    SOUND_MASTER("SoundMaster DSP", "soundmaster"),
    CALL_RECORDER("Call Recorder", "callrecorder"),
    QUICK_SETTINGS("Quick Settings Tiles", "quicksettings"),
    GHOST_NETWORK_CONTROLLER("Ghost Network Controller", "ghostnetwork"),
    LOCAL_VPN("Local VPN Lab", "localvpn"),
    LOCATION_SIMULATION("Location Simulation", "locationsim"),
    CUSTOM_HAPTIC("Custom Haptic", "haptics"),
    CUSTOM_SOUND("Custom Sound", "customsound"),
    VOLUME_BOOSTER("Volume Booster", "volumebooster"),
    BASS_BOOSTER("Bass Booster", "bassbooster"),
    ADVANCED_GESTURES("Advanced Gestures", "gestures"),
    ACTIVE_APP_MONITOR("Active App Monitor", "appmonitor")
}

data class EnvironmentSnapshot(
    val sdkInt: Int,
    val shizukuRunning: Boolean,
    val shizukuUid: Int,
    val shizukuPermissionGranted: Boolean,
    val rootAvailable: Boolean,
    val adbPort: Int,
    val wirelessAdbEnabled: Boolean,
    val oemGuidance: OemCompatibilityGuidance
) {
    val availableModes: Set<ExecutionMode>
        get() = buildSet {
            add(ExecutionMode.STANDARD_API)
            if (shizukuRunning && shizukuPermissionGranted) add(ExecutionMode.SHIZUKU)
            if (rootAvailable || (shizukuRunning && shizukuUid == 0)) add(ExecutionMode.ROOT)
            if (adbPort > 0) add(ExecutionMode.ADB)
            if (wirelessAdbEnabled && sdkInt >= Build.VERSION_CODES.R) add(ExecutionMode.WIRELESS_ADB)
        }
}

data class LabCapability(
    val toolId: LabToolId,
    val status: PermissionStatus,
    val activeMode: ExecutionMode?,
    val supportedModes: Set<ExecutionMode>,
    val missingAndroidPermissions: List<String> = emptyList(),
    val statusReason: String,
    val oemNote: String? = null
) {
    val isAvailable: Boolean get() = status.isReady
}

object LabCapabilityDetector {

    suspend fun snapshot(context: Context): EnvironmentSnapshot = withContext(Dispatchers.IO) {
        val shizukuRunning = runCatching { ShizukuStateMachine.isRunning() || Shizuku.pingBinder() }.getOrDefault(false)
        val shizukuUid = if (shizukuRunning) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
        val shizukuPerm = if (shizukuRunning) {
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        } else {
            false
        }
        val rootAvailable = runCatching { Shell.getShell().isRoot }.getOrDefault(false)
        val adbPort = runCatching { EnvironmentUtils.getActiveAdbPort() }.getOrDefault(-1)
        val wirelessAdb = runCatching { EnvironmentUtils.isWirelessDebuggingEnabled() }.getOrDefault(false)

        EnvironmentSnapshot(
            sdkInt = Build.VERSION.SDK_INT,
            shizukuRunning = shizukuRunning,
            shizukuUid = shizukuUid,
            shizukuPermissionGranted = shizukuPerm,
            rootAvailable = rootAvailable,
            adbPort = adbPort,
            wirelessAdbEnabled = wirelessAdb,
            oemGuidance = DeviceCompatibilityHelper.inspectCurrentDevice()
        )
    }

    /**
     * Pure capability evaluation helper (also used directly in unit tests).
     */
    fun evaluate(
        toolId: LabToolId,
        env: EnvironmentSnapshot,
        minSdk: Int = Build.VERSION_CODES.O,
        preferredModes: List<ExecutionMode>,
        missingPermissions: List<String> = emptyList(),
        oemRestrictedReason: String? = null
    ): LabCapability {
        if (env.sdkInt < minSdk) {
            return LabCapability(
                toolId = toolId,
                status = PermissionStatus.UNSUPPORTED_ANDROID_VERSION,
                activeMode = null,
                supportedModes = env.availableModes,
                missingAndroidPermissions = missingPermissions,
                statusReason = "Requires Android API $minSdk or higher (current API ${env.sdkInt})."
            )
        }

        if (oemRestrictedReason != null) {
            return LabCapability(
                toolId = toolId,
                status = PermissionStatus.OEM_RESTRICTED,
                activeMode = null,
                supportedModes = env.availableModes,
                missingAndroidPermissions = missingPermissions,
                statusReason = oemRestrictedReason,
                oemNote = env.oemGuidance.recommendations.firstOrNull()
            )
        }

        if (missingPermissions.isNotEmpty() && ExecutionMode.STANDARD_API in preferredModes) {
            return LabCapability(
                toolId = toolId,
                status = PermissionStatus.PERMISSION_REQUIRED,
                activeMode = null,
                supportedModes = env.availableModes,
                missingAndroidPermissions = missingPermissions,
                statusReason = "Missing Android permission(s): ${missingPermissions.joinToString()}"
            )
        }

        val available = env.availableModes
        val matchedMode = preferredModes.firstOrNull { it in available }
        if (matchedMode != null) {
            val oemTip = if (env.oemGuidance.oemFamily != OemFamily.GOOGLE_PIXEL) {
                env.oemGuidance.recommendations.firstOrNull()
            } else {
                null
            }
            return LabCapability(
                toolId = toolId,
                status = PermissionStatus.AVAILABLE,
                activeMode = matchedMode,
                supportedModes = available,
                missingAndroidPermissions = missingPermissions,
                statusReason = "Ready via ${matchedMode.displayName}.",
                oemNote = oemTip
            )
        }

        val missingStatus = when {
            ExecutionMode.SHIZUKU in preferredModes && !env.shizukuRunning ->
                PermissionStatus.SHIZUKU_DISCONNECTED to "Shizuku service is not running. Start Shizuku or grant Root."
            ExecutionMode.SHIZUKU in preferredModes && !env.shizukuPermissionGranted ->
                PermissionStatus.PERMISSION_REQUIRED to "Shizuku permission has not been granted to OmniShizuku."
            ExecutionMode.ROOT in preferredModes && !env.rootAvailable ->
                PermissionStatus.ROOT_UNAVAILABLE to "Root access (su) is required for this operation."
            ExecutionMode.ADB in preferredModes || ExecutionMode.WIRELESS_ADB in preferredModes ->
                PermissionStatus.ADB_AUTH_REQUIRED to "ADB authorization or Wireless Debugging is required."
            else ->
                PermissionStatus.PERMISSION_REQUIRED to "Required execution mode is unavailable."
        }

        return LabCapability(
            toolId = toolId,
            status = missingStatus.first,
            activeMode = null,
            supportedModes = available,
            missingAndroidPermissions = missingPermissions,
            statusReason = missingStatus.second,
            oemNote = env.oemGuidance.recommendations.firstOrNull()
        )
    }

    suspend fun checkTool(
        context: Context,
        toolId: LabToolId,
        minSdk: Int = Build.VERSION_CODES.O,
        preferredModes: List<ExecutionMode> = listOf(ExecutionMode.SHIZUKU, ExecutionMode.ROOT, ExecutionMode.STANDARD_API),
        requiredAndroidPermissions: List<String> = emptyList(),
        oemRestrictedReason: String? = null
    ): LabCapability {
        val env = snapshot(context)
        val missingPerms = requiredAndroidPermissions.filter { perm ->
            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }
        return evaluate(
            toolId = toolId,
            env = env,
            minSdk = minSdk,
            preferredModes = preferredModes,
            missingPermissions = missingPerms,
            oemRestrictedReason = oemRestrictedReason
        )
    }
}
