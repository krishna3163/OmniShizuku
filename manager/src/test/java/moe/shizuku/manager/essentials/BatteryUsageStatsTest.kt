// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.essentials

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryUsageStatsTest {

    @Test
    fun parsesAndroidBatterystatsDurationsAccurately() {
        assertEquals(24_641_000L, BatteryUsageReader.parseDurationMs("6h 50m 41s"))
        assertEquals(5_536_120L, BatteryUsageReader.parseDurationMs("1h 32m 16s 120ms"))
        assertEquals(1_801_000L, BatteryUsageReader.parseDurationMs("30m 1s"))
        assertEquals(0L, BatteryUsageReader.parseDurationMs("0ms"))
        assertEquals("6h 50m 41s", BatteryUsageReader.formatDurationHms(24_641_000L))
        assertEquals("0s", BatteryUsageReader.formatDurationHms(0L))
    }

    @Test
    fun parsesSinceUnpluggedStatsAndTopApps() {
        val sample = """
            Statistics since last charge:
              Time on battery: 6h 50m 41s 0ms (100.0%) realtime
              Time on battery screen off: 5h 18m 25s 0ms (77.5%) realtime
              Time on plugged: 0ms
              Screen on: 1h 32m 16s 0ms (22.5%) 10x
              Discharge: 567 mAh
              Amount discharged while screen on: 10
              Amount discharged while screen off: 3
              Estimated power use (mAh):
                Capacity: 4500, Computed drain: 567
                Uid u0a123: 245.5 ( cpu=120 screen=125.5 )
                Uid u0a456: 98.2 ( cpu=80 wifi=18.2 )
                Uid 0: 50.0 ( cpu=50 )
            u0a123:
              Proc com.example.video:
            u0a456:
              Proc com.example.chat:
        """.trimIndent()

        val snap = BatteryUsageReader.parseBatterystatsOutput(
            raw = sample,
            capacityMah = 4500,
            fallbackDeepSleepMs = 17_303_000L,
            packageLabelResolver = { pkg ->
                when (pkg) {
                    "com.example.video" -> "Video Player"
                    "com.example.chat" -> "Chat App"
                    else -> pkg
                }
            }
        )

        assertEquals(24_641_000L, snap.timeOnBatteryMs)
        assertEquals(5_536_000L, snap.screenOnMs)
        assertEquals(19_105_000L, snap.screenOffMs)
        assertEquals(17_303_000L, snap.deepSleepMs)
        assertEquals(1_802_000L, snap.heldAwakeMs)
        assertEquals(450, snap.screenOnMah)
        assertEquals(135, snap.screenOffMah)
        assertNotNull(snap.activeDrainPerHour)
        assertTrue(snap.activeDrainPerHour!! > 6f)
        assertEquals(2, snap.topApps.size)
        assertEquals("Video Player", snap.topApps[0].appName)
        assertEquals("Chat App", snap.topApps[1].appName)
    }
}
