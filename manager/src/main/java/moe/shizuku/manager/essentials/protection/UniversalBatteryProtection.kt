// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.essentials.protection

import android.content.Context
import android.os.Build
import com.sameerasw.essentials.utils.DeviceUtils
import com.sameerasw.essentials.utils.battery.ChargingMode
import com.sameerasw.essentials.utils.battery.ChargingModeUtil

/**
 * Truthful battery protection status labels.
 * Never reports active hardware/system protection without successful verification.
 */
enum class ProtectionStatus(val label: String) {
    HARDWARE_PROTECTION_ACTIVE("Hardware Protection Active"),
    SYSTEM_PROTECTION_ACTIVE("System Protection Active"),
    MONITORING_ONLY("Monitoring Only"),
    PERMISSION_REQUIRED("Permission Required"),
    UNSUPPORTED_DEVICE("Unsupported Device"),
    VERIFICATION_FAILED("Verification Failed")
}

/**
 * Supported protection strategies ordered from strongest verified control to safe software fallback.
 */
enum class ProtectionStrategy {
    NATIVE_CHARGING_LIMIT,
    SYSTEM_CHARGING_OPTIMIZATION,
    PRIVILEGED_SHIZUKU_CONTROL,
    ROOT_DEVICE_CONTROL,
    SOFTWARE_MONITORING_FALLBACK
}

data class DeviceBatteryProfile(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val codename: String,
    val androidVersion: String,
    val apiLevel: Int,
    val shizukuAvailable: Boolean,
    val shizukuPermissionGranted: Boolean,
    val rootAvailable: Boolean
) {
    companion object {
        fun fromRuntime(
            shizukuAvailable: Boolean,
            shizukuPermissionGranted: Boolean,
            rootAvailable: Boolean
        ): DeviceBatteryProfile = DeviceBatteryProfile(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            model = Build.MODEL.orEmpty(),
            codename = Build.DEVICE.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            apiLevel = Build.VERSION.SDK_INT,
            shizukuAvailable = shizukuAvailable,
            shizukuPermissionGranted = shizukuPermissionGranted,
            rootAvailable = rootAvailable
        )
    }
}

data class ChargingControlCapability(
    val providerId: String,
    val displayName: String,
    val strategy: ProtectionStrategy,
    val supported: Boolean,
    val supportedModes: Set<ChargingMode>,
    val minLimitPercent: Int,
    val maxLimitPercent: Int,
    val requiredPermissions: List<String>,
    val requiresRoot: Boolean,
    val supportsShizuku: Boolean,
    val verified: Boolean,
    val status: ProtectionStatus,
    val failureReason: String? = null
)

data class OemCompatibilityEntry(
    val id: String,
    val displayName: String,
    val matchTokens: Set<String>,
    val nativeSystemFeatureName: String?,
    val hardwareControlVerified: Boolean,
    val minApiLevel: Int,
    val notes: String
)

/**
 * Extensible OEM compatibility registry covering target Android manufacturers.
 * Only verified interfaces are marked hardwareControlVerified = true.
 */
object OemBatteryCompatibilityRegistry {
    val SUPPORTED_THRESHOLDS: List<Int> = listOf(60, 70, 75, 80, 85, 90, 95, 100)

    val ENTRIES: List<OemCompatibilityEntry> = listOf(
        OemCompatibilityEntry(
            id = "google_pixel",
            displayName = "Google Pixel",
            matchTokens = setOf("google"),
            nativeSystemFeatureName = "Charging Optimization / Adaptive Charging",
            hardwareControlVerified = true,
            minApiLevel = 29,
            notes = "Uses existing verified charge_optimization_mode / adaptive_charging_enabled secure settings when authorized."
        ),
        OemCompatibilityEntry(
            id = "motorola",
            displayName = "Motorola",
            matchTokens = setOf("motorola", "moto"),
            nativeSystemFeatureName = "Optimized Charging / Overcharge Protection (system UI)",
            hardwareControlVerified = false,
            minApiLevel = 29,
            notes = "No public/verified shell interface to stop charging hardware; uses monitoring and threshold alerts."
        ),
        OemCompatibilityEntry(
            id = "samsung",
            displayName = "Samsung",
            matchTokens = setOf("samsung"),
            nativeSystemFeatureName = "Battery Protection (Basic / Adaptive / Maximum)",
            hardwareControlVerified = false,
            minApiLevel = 29,
            notes = "Managed by Samsung Device Care / One UI; unverified shell writes are intentionally avoided."
        ),
        OemCompatibilityEntry(
            id = "xiaomi",
            displayName = "Xiaomi / Redmi / POCO",
            matchTokens = setOf("xiaomi", "redmi", "poco"),
            nativeSystemFeatureName = "Optimized Charging / Battery Protection (HyperOS)",
            hardwareControlVerified = false,
            minApiLevel = 29,
            notes = "No public universal shell API; uses safe threshold monitoring fallback."
        ),
        OemCompatibilityEntry(
            id = "oneplus",
            displayName = "OnePlus",
            matchTokens = setOf("oneplus"),
            nativeSystemFeatureName = "Charging Limit (80%) / Smart Charging",
            hardwareControlVerified = false,
            minApiLevel = 29,
            notes = "Controlled natively in OxygenOS Battery Health; no unsafe sysfs writes."
        ),
        OemCompatibilityEntry(
            id = "oppo",
            displayName = "OPPO",
            matchTokens = setOf("oppo"),
            nativeSystemFeatureName = "Charging Limit / Smart Charging (ColorOS)",
            hardwareControlVerified = false,
            minApiLevel = 29,
            notes = "No verified universal API; uses truthful monitoring fallback."
        ),
        OemCompatibilityEntry(
            id = "vivo_iqoo",
            displayName = "Vivo / iQOO",
            matchTokens = setOf("vivo", "iqoo"),
            nativeSystemFeatureName = "Optimized Battery Charging (OriginOS / Funtouch OS)",
            hardwareControlVerified = false,
            minApiLevel = 29,
            notes = "No verified universal API; uses truthful monitoring fallback."
        ),
        OemCompatibilityEntry(
            id = "realme",
            displayName = "Realme",
            matchTokens = setOf("realme"),
            nativeSystemFeatureName = "Charging Limit (Realme UI)",
            hardwareControlVerified = false,
            minApiLevel = 29,
            notes = "No verified universal API; uses truthful monitoring fallback."
        ),
        OemCompatibilityEntry(
            id = "nothing",
            displayName = "Nothing",
            matchTokens = setOf("nothing"),
            nativeSystemFeatureName = "Custom Charging Mode (70/80/90%)",
            hardwareControlVerified = false,
            minApiLevel = 31,
            notes = "No verified public shell API; uses truthful monitoring fallback."
        ),
        OemCompatibilityEntry(
            id = "asus",
            displayName = "ASUS",
            matchTokens = setOf("asus"),
            nativeSystemFeatureName = "Battery Care / Charging Limit",
            hardwareControlVerified = false,
            minApiLevel = 29,
            notes = "No verified public shell API; uses truthful monitoring fallback."
        ),
        OemCompatibilityEntry(
            id = "sony",
            displayName = "Sony",
            matchTokens = setOf("sony"),
            nativeSystemFeatureName = "Battery Care (Xperia)",
            hardwareControlVerified = false,
            minApiLevel = 29,
            notes = "No verified public shell API; uses truthful monitoring fallback."
        ),
        OemCompatibilityEntry(
            id = "tecno_infinix",
            displayName = "Tecno / Infinix",
            matchTokens = setOf("tecno", "infinix", "transsion"),
            nativeSystemFeatureName = "AI Charging Protection",
            hardwareControlVerified = false,
            minApiLevel = 29,
            notes = "No verified public shell API; uses truthful monitoring fallback."
        ),
        OemCompatibilityEntry(
            id = "lenovo",
            displayName = "Lenovo",
            matchTokens = setOf("lenovo"),
            nativeSystemFeatureName = "Overcharge Protection / Charging Optimization",
            hardwareControlVerified = false,
            minApiLevel = 29,
            notes = "No verified public shell API; uses truthful monitoring fallback."
        )
    )

    fun match(profile: DeviceBatteryProfile): OemCompatibilityEntry {
        val hay = "${profile.manufacturer} ${profile.brand} ${profile.model}".lowercase()
        return ENTRIES.firstOrNull { entry ->
            entry.matchTokens.any { token -> hay.contains(token) }
        } ?: OemCompatibilityEntry(
            id = "generic_android",
            displayName = profile.manufacturer.ifBlank { "Android Device" },
            matchTokens = emptySet(),
            nativeSystemFeatureName = null,
            hardwareControlVerified = false,
            minApiLevel = 29,
            notes = "No verified hardware charging-control interface registered; software monitoring fallback active."
        )
    }
}

interface ChargingControlProvider {
    val id: String
    val displayName: String
    val strategy: ProtectionStrategy

    fun detectCapability(profile: DeviceBatteryProfile): ChargingControlCapability

    fun applyMode(
        mode: ChargingMode,
        targetLimitPercent: Int
    ): Result<ProtectionStatus>

    fun verifyActiveMode(expectedMode: ChargingMode): Boolean
}

interface ChargingStatusVerifier {
    fun verify(provider: ChargingControlProvider, expectedMode: ChargingMode): ProtectionStatus
}

object DefaultChargingStatusVerifier : ChargingStatusVerifier {
    override fun verify(provider: ChargingControlProvider, expectedMode: ChargingMode): ProtectionStatus {
        return try {
            if (provider.strategy == ProtectionStrategy.SOFTWARE_MONITORING_FALLBACK) {
                ProtectionStatus.MONITORING_ONLY
            } else if (provider.verifyActiveMode(expectedMode)) {
                when (provider.strategy) {
                    ProtectionStrategy.NATIVE_CHARGING_LIMIT,
                    ProtectionStrategy.ROOT_DEVICE_CONTROL -> ProtectionStatus.HARDWARE_PROTECTION_ACTIVE
                    ProtectionStrategy.SYSTEM_CHARGING_OPTIMIZATION,
                    ProtectionStrategy.PRIVILEGED_SHIZUKU_CONTROL -> ProtectionStatus.SYSTEM_PROTECTION_ACTIVE
                    ProtectionStrategy.SOFTWARE_MONITORING_FALLBACK -> ProtectionStatus.MONITORING_ONLY
                }
            } else {
                ProtectionStatus.VERIFICATION_FAILED
            }
        } catch (_: Exception) {
            ProtectionStatus.VERIFICATION_FAILED
        }
    }
}

/**
 * Software monitoring fallback: ALWAYS available, NEVER claims to stop charging hardware.
 */
object SoftwareMonitoringFallbackProvider : ChargingControlProvider {
    override val id = "software_monitoring_fallback"
    override val displayName = "Software Threshold Monitoring"
    override val strategy = ProtectionStrategy.SOFTWARE_MONITORING_FALLBACK

    override fun detectCapability(profile: DeviceBatteryProfile): ChargingControlCapability =
        ChargingControlCapability(
            providerId = id,
            displayName = displayName,
            strategy = strategy,
            supported = true,
            supportedModes = emptySet(),
            minLimitPercent = 60,
            maxLimitPercent = 100,
            requiredPermissions = listOf("POST_NOTIFICATIONS"),
            requiresRoot = false,
            supportsShizuku = false,
            verified = true,
            status = ProtectionStatus.MONITORING_ONLY,
            failureReason = "Monitors charge level and temperature and sends alerts. Does not stop charging hardware."
        )

    override fun applyMode(mode: ChargingMode, targetLimitPercent: Int): Result<ProtectionStatus> =
        Result.success(ProtectionStatus.MONITORING_ONLY)

    override fun verifyActiveMode(expectedMode: ChargingMode): Boolean = true
}

/**
 * Preserves existing verified Pixel secure-setting charging control via [ChargingModeUtil].
 */
class PixelSecureSettingsProvider(
    private val context: Context
) : ChargingControlProvider {
    override val id = "pixel_secure_settings"
    override val displayName = "Pixel System Charging Optimization"
    override val strategy = ProtectionStrategy.SYSTEM_CHARGING_OPTIMIZATION

    override fun detectCapability(profile: DeviceBatteryProfile): ChargingControlCapability {
        val isPixel = profile.manufacturer.lowercase().contains("google") ||
            profile.brand.lowercase().contains("google")
        if (!isPixel) {
            return ChargingControlCapability(
                providerId = id,
                displayName = displayName,
                strategy = strategy,
                supported = false,
                supportedModes = emptySet(),
                minLimitPercent = 80,
                maxLimitPercent = 80,
                requiredPermissions = emptyList(),
                requiresRoot = false,
                supportsShizuku = true,
                verified = false,
                status = ProtectionStatus.UNSUPPORTED_DEVICE,
                failureReason = "Pixel secure charging settings are only verified on Google Pixel devices."
            )
        }
        val permitted = profile.shizukuAvailable && profile.shizukuPermissionGranted
        return ChargingControlCapability(
            providerId = id,
            displayName = displayName,
            strategy = strategy,
            supported = true,
            supportedModes = setOf(ChargingMode.OFF, ChargingMode.ADAPTIVE, ChargingMode.LIMITED),
            minLimitPercent = 80,
            maxLimitPercent = 80,
            requiredPermissions = listOf("Shizuku (WRITE_SECURE_SETTINGS)"),
            requiresRoot = false,
            supportsShizuku = true,
            verified = permitted,
            status = if (permitted) ProtectionStatus.SYSTEM_PROTECTION_ACTIVE else ProtectionStatus.PERMISSION_REQUIRED,
            failureReason = if (permitted) null else "Grant Shizuku permission to control Pixel Charging Optimization."
        )
    }

    override fun applyMode(mode: ChargingMode, targetLimitPercent: Int): Result<ProtectionStatus> = runCatching {
        ChargingModeUtil.setMode(context, mode)
        if (ChargingModeUtil.getMode(context) == mode) {
            ProtectionStatus.SYSTEM_PROTECTION_ACTIVE
        } else {
            ProtectionStatus.VERIFICATION_FAILED
        }
    }

    override fun verifyActiveMode(expectedMode: ChargingMode): Boolean =
        runCatching { ChargingModeUtil.getMode(context) == expectedMode }.getOrDefault(false)
}

object ChargingCapabilityDetector {
    fun selectBestProvider(
        profile: DeviceBatteryProfile,
        providers: List<ChargingControlProvider>
    ): Pair<ChargingControlProvider, ChargingControlCapability> {
        val evaluated = providers.map { it to it.detectCapability(profile) }
        val activeControl = evaluated.firstOrNull { (_, cap) ->
            cap.supported && cap.verified && cap.strategy != ProtectionStrategy.SOFTWARE_MONITORING_FALLBACK
        }
        if (activeControl != null) return activeControl

        val needsPermission = evaluated.firstOrNull { (_, cap) ->
            cap.supported && cap.status == ProtectionStatus.PERMISSION_REQUIRED
        }
        if (needsPermission != null) return needsPermission

        return SoftwareMonitoringFallbackProvider to SoftwareMonitoringFallbackProvider.detectCapability(profile)
    }
}

data class ThresholdEvaluation(
    val shouldNotifyLimit: Boolean,
    val shouldNotifyTemp: Boolean,
    val shouldNotifyLow: Boolean,
    val shouldApplyLimitAction: Boolean,
    val protectionStatus: ProtectionStatus
)

object BatteryThresholdMonitor {
    fun evaluate(
        levelPercent: Int,
        isCharging: Boolean,
        temperatureC: Float,
        limitPercent: Int,
        maxTempC: Int,
        lowPercent: Int,
        protectionRequested: Boolean,
        capability: ChargingControlCapability
    ): ThresholdEvaluation {
        val hitLimit = isCharging && levelPercent >= limitPercent.coerceIn(60, 100)
        val hitTemp = temperatureC >= maxTempC
        val hitLow = !isCharging && levelPercent in 1..lowPercent
        val canControlHardwareOrSystem = protectionRequested &&
            capability.supported &&
            capability.verified &&
            capability.strategy != ProtectionStrategy.SOFTWARE_MONITORING_FALLBACK

        return ThresholdEvaluation(
            shouldNotifyLimit = hitLimit,
            shouldNotifyTemp = hitTemp,
            shouldNotifyLow = hitLow,
            shouldApplyLimitAction = hitLimit && canControlHardwareOrSystem,
            protectionStatus = capability.status
        )
    }
}

object BatteryProtectionManager {
    fun detectRuntimeCapability(context: Context): Pair<ChargingControlProvider, ChargingControlCapability> {
        val shizukuPermitted = runCatching { ChargingModeUtil.hasPermission(context) }.getOrDefault(false)
        val profile = DeviceBatteryProfile.fromRuntime(
            shizukuAvailable = shizukuPermitted,
            shizukuPermissionGranted = shizukuPermitted,
            rootAvailable = false
        )
        val providers = listOf(
            PixelSecureSettingsProvider(context),
            SoftwareMonitoringFallbackProvider
        )
        return ChargingCapabilityDetector.selectBestProvider(profile, providers)
    }

    fun tryApplyProtectionAndVerify(
        context: Context,
        expectedMode: ChargingMode,
        targetLimitPercent: Int,
        verifier: ChargingStatusVerifier = DefaultChargingStatusVerifier
    ): ProtectionStatus {
        val (provider, cap) = detectRuntimeCapability(context)
        if (!cap.supported || cap.strategy == ProtectionStrategy.SOFTWARE_MONITORING_FALLBACK) {
            return ProtectionStatus.MONITORING_ONLY
        }
        if (cap.status == ProtectionStatus.PERMISSION_REQUIRED) {
            return ProtectionStatus.PERMISSION_REQUIRED
        }
        val applyResult = provider.applyMode(expectedMode, targetLimitPercent)
        if (applyResult.isFailure) return ProtectionStatus.VERIFICATION_FAILED
        return verifier.verify(provider, expectedMode)
    }
}
