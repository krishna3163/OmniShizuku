package moe.shizuku.manager.labs

import moe.shizuku.manager.labs.systemuituner.AppImmersiveRule
import moe.shizuku.manager.labs.systemuituner.DemoModeConfig
import moe.shizuku.manager.labs.systemuituner.SettingChangeEntry
import moe.shizuku.manager.labs.systemuituner.SettingsTable
import moe.shizuku.manager.labs.systemuituner.SuiteStatusBarIconSlot
import moe.shizuku.manager.labs.systemuituner.SystemUiTunerPresets
import moe.shizuku.manager.labs.systemuituner.SystemUiTunerSuiteEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemUiTunerSuiteLogicTest {

    @Test
    fun blacklist_parseToggleFormatRoundTrip() {
        val initial = "vpn, alarm_clock, , nfc"
        val parsed = SystemUiTunerSuiteEngine.parseBlacklist(initial)
        assertEquals(setOf("vpn", "alarm_clock", "nfc"), parsed)

        val added = SystemUiTunerSuiteEngine.toggleBlacklistSlot(initial, SuiteStatusBarIconSlot.BLUETOOTH.key, hide = true)
        assertEquals("alarm_clock,bluetooth,nfc,vpn", added)

        val removed = SystemUiTunerSuiteEngine.toggleBlacklistSlot(added, "vpn", hide = false)
        assertEquals("alarm_clock,bluetooth,nfc", removed)
    }

    @Test
    fun demoMode_buildCommandsClampsAndFormatsCorrectly() {
        val cmds = DemoModeConfig(
            clockHhmm = "930",
            batteryLevel = 150,
            plugged = true,
            wifiLevel = 9,
            mobileLevel = -1,
            hideNotifications = true
        ).buildCommands()

        assertTrue(cmds.any { it.contains("command enter") })
        assertTrue(cmds.any { it.contains("hhmm 0930") })
        assertTrue(cmds.any { it.contains("level 100 -e plugged true") })
        assertTrue(cmds.any { it.contains("wifi show -e level 4") })
        assertTrue(cmds.any { it.contains("mobile show") && it.contains("level 0") })
        assertTrue(cmds.any { it.contains("notifications -e visible false") })
    }

    @Test
    fun settingsEditor_validatesKeysAndDetectsDangerousKeys() {
        assertTrue(SystemUiTunerSuiteEngine.isValidSettingKey("animator_duration_scale"))
        assertTrue(SystemUiTunerSuiteEngine.isValidSettingKey("lockscreen.disabled"))
        assertFalse(SystemUiTunerSuiteEngine.isValidSettingKey("bad key; rm -rf"))
        assertFalse(SystemUiTunerSuiteEngine.isValidSettingKey(""))

        assertTrue(SystemUiTunerSuiteEngine.isDangerousKey("adb_enabled"))
        assertTrue(SystemUiTunerSuiteEngine.isDangerousKey("policy_control"))
        assertFalse(SystemUiTunerSuiteEngine.isDangerousKey("clock_seconds"))
    }

    @Test
    fun qsTiles_parseAndSerializeRoundTrip() {
        val raw = "wifi, bt, , cell, flashlight"
        val parsed = SystemUiTunerSuiteEngine.parseQsTiles(raw)
        assertEquals(listOf("wifi", "bt", "cell", "flashlight"), parsed)
        assertEquals("wifi,bt,cell,flashlight", SystemUiTunerSuiteEngine.serializeQsTiles(parsed))
    }

    @Test
    fun backupJson_roundTripsBlacklistAndQsTiles() {
        val json = SystemUiTunerSuiteEngine.exportBackupJson(
            blacklist = setOf("vpn", "nfc"),
            qsTiles = listOf("wifi", "bt", "cell"),
            windowScale = 0.5f,
            transitionScale = 0.5f,
            animatorScale = 0.5f,
            history = listOf(
                SettingChangeEntry(SettingsTable.GLOBAL, "animator_duration_scale", "1.0", "0.5", 1000L)
            )
        )
        assertEquals(setOf("nfc", "vpn"), SystemUiTunerSuiteEngine.parseBackupBlacklist(json))
        assertEquals(listOf("wifi", "bt", "cell"), SystemUiTunerSuiteEngine.parseBackupQsTiles(json))
    }

    @Test
    fun immersiveRules_buildsExpectedPolicyString() {
        val rules = listOf(
            AppImmersiveRule("com.example.video", hideStatusBar = true, hideNavigationBar = true),
            AppImmersiveRule("com.example.reader", hideStatusBar = true, hideNavigationBar = false)
        )
        assertEquals(
            "immersive.full=com.example.video:immersive.status=com.example.reader",
            SystemUiTunerSuiteEngine.buildImmersivePolicy(rules)
        )
        assertEquals("null", SystemUiTunerSuiteEngine.buildImmersivePolicy(emptyList()))
    }

    @Test
    fun presets_includeCleanScreenshotAndAllSlots() {
        assertEquals(18, SuiteStatusBarIconSlot.entries.size)
        assertTrue(SuiteStatusBarIconSlot.entries.any { it.key == "volte" })
        assertTrue(SystemUiTunerPresets.STATUS_BAR_PRESETS.any { it.id == "clean_screenshot" })
    }
}
