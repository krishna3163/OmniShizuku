package moe.shizuku.manager.features

import moe.shizuku.manager.labs.freezer.AppCategory
import moe.shizuku.manager.labs.freezer.FreezeMethod
import moe.shizuku.manager.labs.freezer.FreezerAutoConfig
import moe.shizuku.manager.labs.freezer.FreezerFilter
import moe.shizuku.manager.labs.freezer.FreezerSortOrder
import moe.shizuku.manager.labs.freezer.FreezerStateStore
import moe.shizuku.manager.manage.DeviceInfo
import moe.shizuku.manager.manage.FirewallApi
import moe.shizuku.manager.manage.PermissionKind
import moe.shizuku.manager.optimizer.AxeronAppOpMode
import moe.shizuku.manager.utils.PackageNameValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests covering the 6 zero-test feature areas from the final audit backlog:
 * App Management, App Ops, Firewall, Force Dark Mode, Device Diagnostics, and App Freezer.
 */
class FeatureBacklogContractTests {

    @Test
    fun `appManagement - PackageNameValidator and PermissionKind enforce valid package ids`() {
        assertTrue(PackageNameValidator.isValid("com.krishna.omnishizuku"))
        assertTrue(PackageNameValidator.isValid("moe.shizuku.privileged.api"))
        assertFalse(PackageNameValidator.isValid("com.bad;rm -rf /"))
        assertFalse(PackageNameValidator.isValid(""))
        assertEquals(2, PermissionKind.entries.size)
    }

    @Test
    fun `appOps - AxeronAppOpMode covers allow ignore deny and default states`() {
        val modes = AxeronAppOpMode.entries.map { it.name }.toSet()
        assertTrue("ALLOW" in modes)
        assertTrue("IGNORE" in modes)
        assertTrue("DENY" in modes)
        assertTrue("DEFAULT" in modes)
    }

    @Test
    fun `firewall - FirewallApi rule mapping and chain constants match platform OEM chain 9`() {
        assertEquals(9, FirewallApi.CHAIN)
        assertEquals(FirewallApi.RULE_DENY, FirewallApi.ruleFor(blocked = true))
        assertEquals(FirewallApi.RULE_ALLOW, FirewallApi.ruleFor(blocked = false))
        assertEquals(true, FirewallApi.isBlocked(FirewallApi.RULE_DENY))
        assertEquals(false, FirewallApi.isBlocked(FirewallApi.RULE_ALLOW))
        assertEquals(false, FirewallApi.isBlocked(0))
        assertNull(FirewallApi.isBlocked(999))
    }

    @Test
    fun `forceDark - package validation rejects injection before shell commands`() {
        assertTrue(PackageNameValidator.isValid("com.example.unthemed"))
        assertFalse(PackageNameValidator.isValid("com.example\nsetprop debug.hwui.force_dark true"))
    }

    @Test
    fun `deviceDiagnostics - DeviceInfo parses Samsung battery health and capacity dumps`() {
        val samsungDump = """
            battery FirstUseDate: [20250412]
            mSavedBatteryAsoc: [96]
            mSavedBatteryBsoh: 97.4
            mSavedBatteryUsage: [12345]
            mSavedBatteryMaxTemp: 415
            mSavedBatteryMaxCurrent: 3500
        """.trimIndent()
        val samsung = DeviceInfo.samsung(samsungDump)
        assertEquals(96, samsung.asocPercent)
        assertEquals(97, samsung.bsohPercent)
        assertEquals("2025-04-12", samsung.firstUse)
        assertEquals(123.45, samsung.cycles ?: 0.0, 0.001)
        assertEquals(41.5, samsung.maxTemperatureC ?: 0.0, 0.001)
        assertEquals(3, samsung.maxCurrentMa)

        val capacityDump = """
            Estimated battery capacity: 5020 mAh
            Last learned battery capacity: 4910 mAh
            Capacity: 5000, Rated: 4855, Typical: 5000
        """.trimIndent()
        val cap = DeviceInfo.capacity(capacityDump)
        assertEquals(5020, cap.estimated)
        assertEquals(4910, cap.last)
        assertEquals(4855, cap.rated)
        assertEquals(5000, cap.typical)
    }

    @Test
    fun `appFreezer - FreezerModels defaults and enums preserve safe auto-freeze exclusions`() {
        val store = FreezerStateStore()
        assertEquals(FreezeMethod.DISABLE_USER, store.freezeMethod)
        assertTrue(store.managedFrozenPackages.isEmpty())

        val auto = FreezerAutoConfig()
        assertFalse(auto.enabled)
        assertTrue(auto.excludeSystemApps)
        assertTrue(auto.excludeAlarmApps)
        assertTrue(auto.excludeMessagingApps)
        assertTrue(auto.excludeNavigationApps)
        assertTrue(auto.skipWhileCharging)

        assertEquals(7, AppCategory.entries.size)
        assertEquals(4, FreezerSortOrder.entries.size)
        assertEquals(5, FreezerFilter.entries.size)
    }
}
