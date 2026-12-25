// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.essentials.protection

import com.sameerasw.essentials.utils.battery.ChargingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalBatteryProtectionTest {

    private class FakeProvider(
        override val id: String,
        override val displayName: String,
        override val strategy: ProtectionStrategy,
        private val cap: ChargingControlCapability,
        private val applyOk: Boolean = true,
        private val verifyOk: Boolean = true
    ) : ChargingControlProvider {
        override fun detectCapability(profile: DeviceBatteryProfile) = cap
        override fun applyMode(mode: ChargingMode, targetLimitPercent: Int) =
            if (applyOk) Result.success(ProtectionStatus.SYSTEM_PROTECTION_ACTIVE)
            else Result.failure(IllegalStateException("write failed"))
        override fun verifyActiveMode(expectedMode: ChargingMode) = verifyOk
    }

    @Test
    fun registryMatchesAllTargetOemsWithoutFakeHardwareClaims() {
        val oems = listOf(
            "Motorola" to "motorola",
            "Samsung" to "samsung",
            "Xiaomi" to "xiaomi",
            "OnePlus" to "oneplus",
            "OPPO" to "oppo",
            "Vivo" to "vivo_iqoo",
            "Realme" to "realme",
            "Google" to "google_pixel",
            "Nothing" to "nothing",
            "ASUS" to "asus",
            "Sony" to "sony",
            "Infinix" to "tecno_infinix",
            "Lenovo" to "lenovo"
        )
        for ((name, expectedId) in oems) {
            val profile = DeviceBatteryProfile(name, name, "Model", "codename", "15", 35, false, false, false)
            val entry = OemBatteryCompatibilityRegistry.match(profile)
            assertEquals(expectedId, entry.id)
            if (expectedId != "google_pixel") {
                assertFalse("$name must not be falsely marked hardwareControlVerified", entry.hardwareControlVerified)
            }
        }
    }

    @Test
    fun selectsMonitoringFallbackOnUnsupportedDevice() {
        val moto = DeviceBatteryProfile("Motorola", "motorola", "Moto G57 Power", "moto", "15", 35, true, true, false)
        val unsupported = FakeProvider(
            "pixel", "Pixel", ProtectionStrategy.SYSTEM_CHARGING_OPTIMIZATION,
            ChargingControlCapability(
                "pixel", "Pixel", ProtectionStrategy.SYSTEM_CHARGING_OPTIMIZATION,
                supported = false, supportedModes = emptySet(), minLimitPercent = 80, maxLimitPercent = 80,
                requiredPermissions = emptyList(), requiresRoot = false, supportsShizuku = true,
                verified = false, status = ProtectionStatus.UNSUPPORTED_DEVICE
            )
        )
        val (_, cap) = ChargingCapabilityDetector.selectBestProvider(moto, listOf(unsupported, SoftwareMonitoringFallbackProvider))
        assertEquals(ProtectionStatus.MONITORING_ONLY, cap.status)
        assertEquals(ProtectionStrategy.SOFTWARE_MONITORING_FALLBACK, cap.strategy)
    }

    @Test
    fun reportsPermissionRequiredWhenSupportedProviderLacksPermission() {
        val pixel = DeviceBatteryProfile("Google", "google", "Pixel 9", "tokay", "15", 35, true, false, false)
        val permNeeded = FakeProvider(
            "pixel", "Pixel", ProtectionStrategy.SYSTEM_CHARGING_OPTIMIZATION,
            ChargingControlCapability(
                "pixel", "Pixel", ProtectionStrategy.SYSTEM_CHARGING_OPTIMIZATION,
                supported = true, supportedModes = setOf(ChargingMode.LIMITED), minLimitPercent = 80, maxLimitPercent = 80,
                requiredPermissions = listOf("Shizuku"), requiresRoot = false, supportsShizuku = true,
                verified = false, status = ProtectionStatus.PERMISSION_REQUIRED
            )
        )
        val (_, cap) = ChargingCapabilityDetector.selectBestProvider(pixel, listOf(permNeeded, SoftwareMonitoringFallbackProvider))
        assertEquals(ProtectionStatus.PERMISSION_REQUIRED, cap.status)
    }

    @Test
    fun verifierReturnsVerificationFailedWhenReadBackFails() {
        val provider = FakeProvider(
            "pixel", "Pixel", ProtectionStrategy.SYSTEM_CHARGING_OPTIMIZATION,
            SoftwareMonitoringFallbackProvider.detectCapability(
                DeviceBatteryProfile("Google", "google", "Pixel 9", "tokay", "15", 35, true, true, false)
            ),
            verifyOk = false
        )
        assertEquals(ProtectionStatus.VERIFICATION_FAILED, DefaultChargingStatusVerifier.verify(provider, ChargingMode.LIMITED))
    }

    @Test
    fun thresholdMonitorNeverRequestsHardwareActionForMonitoringFallback() {
        val cap = SoftwareMonitoringFallbackProvider.detectCapability(
            DeviceBatteryProfile("Motorola", "motorola", "Moto", "moto", "15", 35, false, false, false)
        )
        val eval = BatteryThresholdMonitor.evaluate(
            levelPercent = 85,
            isCharging = true,
            temperatureC = 43f,
            limitPercent = 80,
            maxTempC = 42,
            lowPercent = 15,
            protectionRequested = true,
            capability = cap
        )
        assertTrue(eval.shouldNotifyLimit)
        assertTrue(eval.shouldNotifyTemp)
        assertFalse(eval.shouldNotifyLow)
        assertFalse(eval.shouldApplyLimitAction)
        assertEquals(ProtectionStatus.MONITORING_ONLY, eval.protectionStatus)
    }
}
