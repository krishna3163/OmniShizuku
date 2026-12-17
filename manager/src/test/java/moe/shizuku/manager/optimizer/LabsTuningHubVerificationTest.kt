package moe.shizuku.manager.optimizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabsTuningHubVerificationTest {

    @Test
    fun `extra power specs have unique ids, metadata, and rollback key mappings`() {
        val specs = ExtraPowerOptimizationSpecs.specs()
        assertEquals(3, specs.size)
        val ids = specs.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.containsAll(listOf("sys_app_standby", "sys_disable_netstats", "sys_smart_idle_maint")))

        specs.forEach { spec ->
            assertTrue("expectedImpact blank for ${spec.id}", spec.expectedImpact.isNotBlank())
            assertTrue("potentialDrawbacks blank for ${spec.id}", spec.potentialDrawbacks.isNotBlank())
            assertNotNull("missing rollback mapping for ${spec.id}", ExtraPowerOptimizationSpecs.settingScopeAndKey(spec.id))
            assertNotNull("missing backup key for ${spec.id}", ExtraPowerOptimizationSpecs.backupKeyFor(spec.id))
            assertTrue(
                "third-party branding leaked in ${spec.id}",
                !spec.title.contains("RyTuneX", ignoreCase = true) &&
                    !spec.description.contains("RyTuneX", ignoreCase = true)
            )
        }
    }

    @Test
    fun `parseActiveRefreshRateHz matches supported modes and handles stock null`() {
        val supported = listOf(60, 90, 120)
        assertEquals(120, ExtraPowerOptimizationSpecs.parseActiveRefreshRateHz("120.0", supported))
        assertEquals(60, ExtraPowerOptimizationSpecs.parseActiveRefreshRateHz("60", supported))
        assertEquals(90, ExtraPowerOptimizationSpecs.parseActiveRefreshRateHz("90.00001", supported))
        assertNull(ExtraPowerOptimizationSpecs.parseActiveRefreshRateHz(null, supported))
        assertNull(ExtraPowerOptimizationSpecs.parseActiveRefreshRateHz("null", supported))
        assertNull(ExtraPowerOptimizationSpecs.parseActiveRefreshRateHz("", supported))
        assertNull(ExtraPowerOptimizationSpecs.parseActiveRefreshRateHz("0", supported))
    }

    @Test
    fun `parseActiveDnsPreset and formatDnsStatus sync with Android private dns state`() {
        assertEquals(DnsPresetOption.STOCK, ExtraPowerOptimizationSpecs.parseActiveDnsPreset(null, null))
        assertEquals(DnsPresetOption.STOCK, ExtraPowerOptimizationSpecs.parseActiveDnsPreset("off", null))
        assertEquals(DnsPresetOption.STOCK, ExtraPowerOptimizationSpecs.parseActiveDnsPreset("opportunistic", "one.one.one.one"))
        assertEquals(DnsPresetOption.CLOUDFLARE, ExtraPowerOptimizationSpecs.parseActiveDnsPreset("hostname", "one.one.one.one"))
        assertEquals(DnsPresetOption.ADGUARD, ExtraPowerOptimizationSpecs.parseActiveDnsPreset("hostname", "dns.adguard-dns.com"))
        assertEquals(DnsPresetOption.QUAD9, ExtraPowerOptimizationSpecs.parseActiveDnsPreset("hostname", "dns.quad9.net"))
        assertEquals(DnsPresetOption.GOOGLE, ExtraPowerOptimizationSpecs.parseActiveDnsPreset("hostname", "dns.google"))
        assertEquals(DnsPresetOption.STOCK, ExtraPowerOptimizationSpecs.parseActiveDnsPreset("hostname", "custom.example.dns"))

        assertEquals("Off", ExtraPowerOptimizationSpecs.formatDnsStatus("off", null))
        assertEquals("Custom (custom.example.dns)", ExtraPowerOptimizationSpecs.formatDnsStatus("hostname", "custom.example.dns"))
        assertEquals("Cloudflare (1.1.1.1) (one.one.one.one)", ExtraPowerOptimizationSpecs.formatDnsStatus("hostname", "one.one.one.one"))
        assertEquals("Stock / Automatic", ExtraPowerOptimizationSpecs.formatDnsStatus("opportunistic", null))
    }

    @Test
    fun `parseActiveBatteryTriggerPercent parses valid thresholds and rejects invalid values`() {
        assertEquals(0, ExtraPowerOptimizationSpecs.parseActiveBatteryTriggerPercent("0"))
        assertEquals(15, ExtraPowerOptimizationSpecs.parseActiveBatteryTriggerPercent("15"))
        assertEquals(30, ExtraPowerOptimizationSpecs.parseActiveBatteryTriggerPercent("30"))
        assertEquals(50, ExtraPowerOptimizationSpecs.parseActiveBatteryTriggerPercent("50"))
        assertNull(ExtraPowerOptimizationSpecs.parseActiveBatteryTriggerPercent(null))
        assertNull(ExtraPowerOptimizationSpecs.parseActiveBatteryTriggerPercent("null"))
        assertNull(ExtraPowerOptimizationSpecs.parseActiveBatteryTriggerPercent("150"))
        assertNull(ExtraPowerOptimizationSpecs.parseActiveBatteryTriggerPercent("abc"))
    }

    @Test
    fun `isExtraPowerSpecActive respects inverted expected values for netstats`() {
        val specsById = ExtraPowerOptimizationSpecs.specs().associateBy { it.id }
        val appStandby = specsById.getValue("sys_app_standby")
        val disableNetstats = specsById.getValue("sys_disable_netstats")
        val smartIdle = specsById.getValue("sys_smart_idle_maint")

        assertTrue(ExtraPowerOptimizationSpecs.isExtraPowerSpecActive(appStandby, "1"))
        assertFalse(ExtraPowerOptimizationSpecs.isExtraPowerSpecActive(appStandby, "0"))
        assertFalse(ExtraPowerOptimizationSpecs.isExtraPowerSpecActive(appStandby, null))

        assertTrue(ExtraPowerOptimizationSpecs.isExtraPowerSpecActive(disableNetstats, "0"))
        assertFalse(ExtraPowerOptimizationSpecs.isExtraPowerSpecActive(disableNetstats, "1"))

        assertTrue(ExtraPowerOptimizationSpecs.isExtraPowerSpecActive(smartIdle, "1"))
        assertFalse(ExtraPowerOptimizationSpecs.isExtraPowerSpecActive(smartIdle, "null"))
    }

    @Test
    fun `buildRestoreCommand preserves exact original values and deletes absent keys`() {
        assertEquals(
            "settings put global app_standby_enabled 1",
            ExtraPowerOptimizationSpecs.buildRestoreCommand("global", "app_standby_enabled", "1")
        )
        assertEquals(
            "settings put global netstats_enabled 0",
            ExtraPowerOptimizationSpecs.buildRestoreCommand("global", "netstats_enabled", " 0 ")
        )
        assertEquals(
            "settings delete global smart_idle_maint_enabled",
            ExtraPowerOptimizationSpecs.buildRestoreCommand("global", "smart_idle_maint_enabled", null)
        )
        assertEquals(
            "settings delete global smart_idle_maint_enabled",
            ExtraPowerOptimizationSpecs.buildRestoreCommand("global", "smart_idle_maint_enabled", ExtraPowerOptimizationSpecs.SENTINEL_ABSENT)
        )
        assertEquals(
            "settings delete global app_standby_enabled",
            ExtraPowerOptimizationSpecs.buildRestoreCommand("global", "app_standby_enabled", "null")
        )
    }

    @Test
    fun `resolveDefaultDebloatAction maps persisted preference cleanly`() {
        assertEquals("Disable", ExtraPowerOptimizationSpecs.resolveDefaultDebloatAction(true))
        assertEquals("Uninstall", ExtraPowerOptimizationSpecs.resolveDefaultDebloatAction(false))
    }
}
