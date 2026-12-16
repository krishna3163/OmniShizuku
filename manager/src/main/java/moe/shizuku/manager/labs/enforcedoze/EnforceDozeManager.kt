package moe.shizuku.manager.labs.enforcedoze

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityDetector
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.labs.common.PermissionStatus
import moe.shizuku.manager.utils.runShellCommand

object EnforceDozeManager {

    private const val PREFS = "omnishizuku_labs_enforcedoze"
    private const val KEY_CONFIG = "enforcedoze_config_v1"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun loadConfig(context: Context): EnforceDozeConfig {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CONFIG, null) ?: return EnforceDozeConfig()
        return runCatching { json.decodeFromString(EnforceDozeConfig.serializer(), raw) }
            .getOrDefault(EnforceDozeConfig())
    }

    fun saveConfig(context: Context, config: EnforceDozeConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CONFIG, json.encodeToString(EnforceDozeConfig.serializer(), config))
            .apply()
    }

    inline fun updateConfig(context: Context, block: (EnforceDozeConfig) -> EnforceDozeConfig): EnforceDozeConfig {
        val next = block(loadConfig(context))
        saveConfig(context, next)
        return next
    }

    suspend fun checkCapability(context: Context): LabCapability =
        LabCapabilityDetector.checkTool(
            context = context,
            toolId = LabToolId.ENFORCE_DOZE,
            preferredModes = listOf(ExecutionMode.SHIZUKU, ExecutionMode.ROOT)
        )

    fun readBatterySnapshot(context: Context): BatterySnapshot {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else -1
        val tempRaw = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (tempRaw != Int.MIN_VALUE) tempRaw / 10f else null
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val source = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> if (charging) "Charging" else "Battery"
        }

        val pm = context.getSystemService(PowerManager::class.java)
        return BatterySnapshot(
            levelPercent = pct,
            temperatureCelsius = tempC,
            isCharging = charging,
            chargeSource = source,
            isBatterySaverOn = pm?.isPowerSaveMode ?: false,
            isDeviceIdleMode = pm?.isDeviceIdleMode ?: false,
            isLightDeviceIdleMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm?.isDeviceLightIdleMode ?: false
            } else {
                false
            }
        )
    }

    fun listMotionSensors(context: Context): List<MotionSensorInfo> {
        val sm = context.getSystemService(SensorManager::class.java) ?: return emptyList()
        val types = listOf(
            Sensor.TYPE_ACCELEROMETER,
            Sensor.TYPE_GYROSCOPE,
            Sensor.TYPE_SIGNIFICANT_MOTION,
            Sensor.TYPE_STEP_COUNTER,
            Sensor.TYPE_STEP_DETECTOR
        )
        return types.flatMap { sm.getSensorList(it) }.map { sensor ->
            MotionSensorInfo(
                name = sensor.name,
                vendor = sensor.vendor,
                type = sensor.type,
                isWakeUp = sensor.isWakeUpSensor
            )
        }
    }

    suspend fun readDozeSystemStatus(): DozeSystemStatus = withContext(Dispatchers.IO) {
        val dump = runShellCommand("dumpsys deviceidle") ?: ""
        parseDeviceIdleDump(dump)
    }

    internal fun parseDeviceIdleDump(dump: String): DozeSystemStatus {
        var deepState = "UNKNOWN"
        var lightState = "UNKNOWN"
        var deepEnabled = true
        var lightEnabled = true
        var nextWindow: String? = null
        val whitelist = mutableSetOf<String>()
        var inWhitelist = false

        dump.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.startsWith("mState=") -> deepState = line.substringAfter("mState=").substringBefore(" ")
                line.startsWith("mLightState=") -> lightState = line.substringAfter("mLightState=").substringBefore(" ")
                line.startsWith("mDeepEnabled=") -> deepEnabled = line.substringAfter("mDeepEnabled=").toBooleanStrictOrNull() ?: true
                line.startsWith("mLightEnabled=") -> lightEnabled = line.substringAfter("mLightEnabled=").toBooleanStrictOrNull() ?: true
                line.startsWith("mNextAlarmTime=") -> nextWindow = line.substringAfter("mNextAlarmTime=").trim()
                nextWindow == null && line.startsWith("mNextIdlePendingDelay=") -> nextWindow = line.substringAfter("mNextIdlePendingDelay=").trim()
                nextWindow == null && line.startsWith("mNextIdleDelay=") -> nextWindow = line.substringAfter("mNextIdleDelay=").trim()
                line.startsWith("Whitelist user apps:") || line.startsWith("Whitelist (except idle) system apps:") -> {
                    inWhitelist = true
                }
                inWhitelist && line.isBlank() -> inWhitelist = false
                inWhitelist && !line.contains(" ") && line.contains(".") -> whitelist.add(line)
            }
        }
        return DozeSystemStatus(
            deepState = deepState,
            lightState = lightState,
            deepEnabled = deepEnabled,
            lightEnabled = lightEnabled,
            nextMaintenanceWindow = nextWindow,
            whitelistedPackages = whitelist
        )
    }

    suspend fun forceIdleNow(context: Context): LabOperationResult<Unit> {
        val res = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.ENFORCE_DOZE,
            action = "Force Deep Idle",
            target = "deviceidle",
            command = "dumpsys deviceidle force-idle"
        )
        if (res is LabOperationResult.Success) {
            updateConfig(context) { it.copy(lastActivationTimestampMs = System.currentTimeMillis()) }
        }
        return when (res) {
            is LabOperationResult.Success -> LabOperationResult.Success(Unit, "Device forced into Deep Doze.", res.mode)
            is LabOperationResult.Failure -> res
        }
    }

    suspend fun unforceIdleSafely(context: Context): LabOperationResult<Unit> {
        val res = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.ENFORCE_DOZE,
            action = "Exit Forced Idle",
            target = "deviceidle",
            command = "dumpsys deviceidle unforce"
        )
        return when (res) {
            is LabOperationResult.Success -> LabOperationResult.Success(Unit, "Restored normal Doze state.", res.mode)
            is LabOperationResult.Failure -> res
        }
    }

    suspend fun addToWhitelist(context: Context, packageName: String): LabOperationResult<Unit> {
        if (!LabOperationEngine.validatePackageName(packageName)) {
            return LabOperationResult.Failure(PermissionStatus.PERMISSION_REQUIRED, "Invalid package name.")
        }
        snapshotOriginalWhitelistIfNeeded(context)
        val res = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.ENFORCE_DOZE,
            action = "Whitelist Add",
            target = packageName,
            command = "cmd deviceidle whitelist +$packageName"
        )
        return when (res) {
            is LabOperationResult.Success -> LabOperationResult.Success(Unit, "Whitelisted $packageName", res.mode)
            is LabOperationResult.Failure -> res
        }
    }

    suspend fun removeFromWhitelist(context: Context, packageName: String): LabOperationResult<Unit> {
        if (!LabOperationEngine.validatePackageName(packageName)) {
            return LabOperationResult.Failure(PermissionStatus.PERMISSION_REQUIRED, "Invalid package name.")
        }
        snapshotOriginalWhitelistIfNeeded(context)
        val res = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.ENFORCE_DOZE,
            action = "Whitelist Remove",
            target = packageName,
            command = "cmd deviceidle whitelist -$packageName"
        )
        return when (res) {
            is LabOperationResult.Success -> LabOperationResult.Success(Unit, "Removed $packageName from Doze whitelist", res.mode)
            is LabOperationResult.Failure -> res
        }
    }

    suspend fun restoreOriginalWhitelist(context: Context): LabOperationResult<Int> {
        val original = loadConfig(context).originalWhitelistSnapshot
        if (original.isEmpty()) {
            return LabOperationResult.Failure(PermissionStatus.OEM_RESTRICTED, "No original whitelist snapshot recorded yet.")
        }
        val current = readDozeSystemStatus().whitelistedPackages
        var changes = 0
        (original - current).forEach { pkg ->
            if (addToWhitelist(context, pkg) is LabOperationResult.Success) changes++
        }
        (current - original).forEach { pkg ->
            if (removeFromWhitelist(context, pkg) is LabOperationResult.Success) changes++
        }
        return LabOperationResult.Success(changes, "Restored original whitelist ($changes changes).", ExecutionMode.SHIZUKU)
    }

    private suspend fun snapshotOriginalWhitelistIfNeeded(context: Context) {
        val cfg = loadConfig(context)
        if (cfg.originalWhitelistSnapshot.isEmpty()) {
            val current = readDozeSystemStatus().whitelistedPackages
            if (current.isNotEmpty()) {
                saveConfig(context, cfg.copy(originalWhitelistSnapshot = current))
            }
        }
    }

    suspend fun setWifiEnabled(context: Context, enabled: Boolean): LabOperationResult<Unit> {
        val cmd = if (enabled) "svc wifi enable" else "svc wifi disable"
        val res = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.ENFORCE_DOZE,
            action = if (enabled) "Restore Wi-Fi" else "Disable Wi-Fi in Doze",
            target = "wifi",
            command = cmd
        )
        return when (res) {
            is LabOperationResult.Success -> LabOperationResult.Success(Unit, res.message, res.mode)
            is LabOperationResult.Failure -> res
        }
    }

    suspend fun setMobileDataEnabledRootOnly(context: Context, enabled: Boolean): LabOperationResult<Unit> {
        val env = LabCapabilityDetector.snapshot(context)
        if (!env.rootAvailable && !(env.shizukuRunning && env.shizukuUid == 0)) {
            return LabOperationResult.Failure(
                PermissionStatus.ROOT_UNAVAILABLE,
                "Mobile data control requires Root (su). Non-root devices restrict `svc data`."
            )
        }
        val cmd = if (enabled) "svc data enable" else "svc data disable"
        val res = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.ENFORCE_DOZE,
            action = if (enabled) "Restore Mobile Data" else "Disable Mobile Data in Doze",
            target = "mobile_data",
            command = cmd,
            preferRoot = true
        )
        return when (res) {
            is LabOperationResult.Success -> LabOperationResult.Success(Unit, res.message, res.mode)
            is LabOperationResult.Failure -> res
        }
    }

    suspend fun setMotionSensorsEnabled(context: Context, enabled: Boolean): LabOperationResult<Unit> {
        // `dumpsys sensorservice restrict` requires system/root privileges on most Android versions
        val cmd = if (enabled) "dumpsys sensorservice enable" else "dumpsys sensorservice restrict"
        val res = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.ENFORCE_DOZE,
            action = if (enabled) "Restore Sensors" else "Restrict Motion Sensors",
            target = "sensorservice",
            command = cmd
        )
        return when (res) {
            is LabOperationResult.Success -> LabOperationResult.Success(Unit, res.message, res.mode)
            is LabOperationResult.Failure -> res
        }
    }

    fun isMusicPlaying(context: Context): Boolean {
        val am = context.getSystemService(AudioManager::class.java) ?: return false
        return runCatching { am.isMusicActive }.getOrDefault(false)
    }

    fun isHotspotActive(context: Context): Boolean {
        val wm = context.applicationContext.getSystemService(WifiManager::class.java) ?: return false
        return runCatching {
            val method = wm.javaClass.getMethod("isWifiApEnabled")
            method.invoke(wm) as? Boolean ?: false
        }.getOrDefault(false)
    }

    val RECOMMENDED_EXCLUSIONS = listOf(
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.google.android.apps.messaging",
        "com.whatsapp",
        "org.telegram.messenger",
        "com.krishna.omnishizuku"
    )
}
