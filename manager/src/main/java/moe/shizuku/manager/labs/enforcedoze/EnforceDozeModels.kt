package moe.shizuku.manager.labs.enforcedoze

import kotlinx.serialization.Serializable

@Serializable
data class EnforceDozeConfig(
    val enabled: Boolean = false,
    val triggerOnScreenOff: Boolean = true,
    val screenOffDelaySeconds: Int = 30,
    val ignoreWhileCharging: Boolean = true,
    val preserveNotifications: Boolean = true,
    val preserveMusicPlayback: Boolean = true,
    val preserveHotspot: Boolean = true,
    val disableMotionSensorsInDoze: Boolean = false,
    val disableWifiInDoze: Boolean = false,
    val disableMobileDataInDozeRootOnly: Boolean = false,
    val scheduledEnabled: Boolean = false,
    val scheduleStartHour: Int = 23,
    val scheduleEndHour: Int = 7,
    val originalWhitelistSnapshot: Set<String> = emptySet(),
    val lastActivationTimestampMs: Long? = null
)

data class BatterySnapshot(
    val levelPercent: Int,
    val temperatureCelsius: Float?,
    val isCharging: Boolean,
    val chargeSource: String,
    val isBatterySaverOn: Boolean,
    val isDeviceIdleMode: Boolean,
    val isLightDeviceIdleMode: Boolean
)

data class DozeSystemStatus(
    val deepState: String,
    val lightState: String,
    val deepEnabled: Boolean,
    val lightEnabled: Boolean,
    val nextMaintenanceWindow: String?,
    val whitelistedPackages: Set<String>
)

data class MotionSensorInfo(
    val name: String,
    val vendor: String,
    val type: Int,
    val isWakeUp: Boolean
)
