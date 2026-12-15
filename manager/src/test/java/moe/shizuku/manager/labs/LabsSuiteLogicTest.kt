package moe.shizuku.manager.labs

import moe.shizuku.manager.labs.enforcedoze.EnforceDozeManager
import moe.shizuku.manager.labs.quicksettings.QuickSettingsCatalog
import moe.shizuku.manager.labs.systemuituner.SystemUiProfile
import moe.shizuku.manager.labs.systemuituner.SystemUiTunerManager
import moe.shizuku.manager.labs.tethering.CarrierTetheringController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabsSuiteLogicTest {

    @Test
    fun enforceDoze_parsesDumpsysDeviceIdleOutput() {
        val sample = """
            mState=IDLE
            mLightState=OVERRIDE
            mNextIdlePendingDelay=300000
            mNextIdleDelay=1800000
        """.trimIndent()
        val parsed = EnforceDozeManager.parseDeviceIdleDump(sample)
        assertEquals("IDLE", parsed.deepState)
        assertEquals("OVERRIDE", parsed.lightState)
        assertTrue(parsed.nextMaintenanceWindow?.contains("300000") == true)
    }

    @Test
    fun systemUiTuner_roundTripsProfileJson() {
        val profile = SystemUiProfile(
            id = "test_profile",
            name = "Test Profile",
            description = "Minimal test",
            hiddenIcons = setOf("bluetooth", "alarm_clock"),
            showClockSeconds = false,
            showBatteryPercent = true,
            windowAnimationScale = 0.5f,
            transitionAnimationScale = 0.5f,
            animatorDurationScale = 0.5f
        )
        val json = SystemUiTunerManager.exportProfileJson(profile)
        val imported = SystemUiTunerManager.importProfileJson(json)
        assertNotNull(imported)
        assertEquals(profile.name, imported!!.name)
        assertEquals(profile.hiddenIcons, imported.hiddenIcons)
        assertEquals(0.5f, imported.windowAnimationScale, 0.01f)
    }

    @Test
    fun carrierTethering_parsesIpNeighClients() {
        val arp = """
            192.168.43.15 dev wlan1 lladdr aa:bb:cc:dd:ee:ff REACHABLE
            192.168.43.22 dev wlan1 lladdr 11:22:33:44:55:66 STALE
            fe80::1 dev wlan1 FAILED
        """.trimIndent()
        val clients = CarrierTetheringController.parseIpNeighOutput(arp)
        assertEquals(2, clients.size)
        assertEquals("192.168.43.15", clients[0].ipAddress)
        assertEquals("REACHABLE", clients[0].state)
    }

    @Test
    fun quickSettingsCatalog_contains12DistinctNativeTiles() {
        assertEquals(12, QuickSettingsCatalog.ALL_LABS_TILES.size)
        assertEquals(12, QuickSettingsCatalog.ALL_LABS_TILES.map { it.id }.toSet().size)
        assertEquals(12, QuickSettingsCatalog.ALL_LABS_TILES.map { it.serviceClassName }.toSet().size)
    }
}
