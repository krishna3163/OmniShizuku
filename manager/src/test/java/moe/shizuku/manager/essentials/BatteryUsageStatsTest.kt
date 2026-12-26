// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.essentials

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BatteryUsageStatsTest {

    @Test
    fun parsesRangeDischargedAndAverageTemperatures() {
        val sample = """
            Battery History (1% used):
              +1m00s000ms (2) 080 temp=300 volt=4100 -screen
              +5m00s000ms (2) 079 temp=280 volt=4080
              +10m00s000ms (2) 078 +screen temp=340 volt=4020
              +15m00s000ms (2) 076 temp=360 volt=3990
            Statistics since last charge:
              Time on battery: 2h 0m 0s 0ms (100.0%) realtime
              Time on battery screen off: 1h 0m 0s 0ms (50.0%) realtime
              Screen on: 1h 0m 0s 0ms (50.0%) 12x
              Amount discharged while screen on: 12-14
              Amount discharged while screen off: 2-4
        """.trimIndent()

        val snap = BatteryUsageReader.parseBatterystatsOutput(
            raw = sample,
            capacityMah = 5000
        )

        assertEquals(7_200_000L, snap.timeOnBatteryMs)
        assertEquals(3_600_000L, snap.screenOnMs)
        assertEquals(3_600_000L, snap.screenOffMs)
        assertEquals(13f, snap.screenOnDropPercent!!, 0.01f)
        assertEquals(3f, snap.screenOffDropPercent!!, 0.01f)
        assertEquals(650, snap.screenOnMah)
        assertEquals(150, snap.screenOffMah)
        assertNotNull(snap.avgScreenOnTempC)
        assertNotNull(snap.avgScreenOffTempC)
        assertEquals(35.0f, snap.avgScreenOnTempC!!, 0.05f)
        assertEquals(29.0f, snap.avgScreenOffTempC!!, 0.05f)
    }

    @Test
    fun parsesTopAppBatteryUsageAcrossFormatsAndFallbacks() {
        val sample = """
            Statistics since last charge:
              Estimated power use (mAh):
                Capacity: 5000, Computed drain: 240
                Screen: 80.0
                Uid u0a123: 120.5 mAh ( cpu=40.0 screen=80.5 )
                u0a456: 80.0 ( cpu=80.0 )
                Uid 1000: 39.5 ( cpu=39.5 )
            u0a123: (12.0%)
              Apk com.example.video:
                Wakeup alarm *walarm*: 2 times
        """.trimIndent()

        val snap = BatteryUsageReader.parseBatterystatsOutput(
            raw = sample,
            capacityMah = 5000,
            packageLabelResolver = { pkg ->
                when (pkg) {
                    "com.example.video" -> "Video App"
                    "com.example.chat" -> "Chat App"
                    else -> pkg
                }
            },
            uidPackageResolver = { uid ->
                if (uid == "u0a456") "com.example.chat" else null
            }
        )

        assertEquals(3, snap.topApps.size)
        assertEquals("Video App", snap.topApps[0].appName)
        assertEquals("com.example.video", snap.topApps[0].packageName)
        assertEquals("Chat App", snap.topApps[1].appName)
        assertEquals("com.example.chat", snap.topApps[1].packageName)
        assertEquals("Android System", snap.topApps[2].appName)
        assertEquals(10123, BatteryUsageReader.uidTokenToNumericUid("u0a123"))
        assertEquals(10456, BatteryUsageReader.uidTokenToNumericUid("u0a456"))
    }

    @Test
    fun normalizesCapacityFromMicroAmpAndMilliAmpHours() {
        assertEquals(4500, BatteryCenterEngine.normalizeToMah(4_500_000L))
        assertEquals(5000, BatteryCenterEngine.normalizeToMah(5_000L))
        assertNull(BatteryCenterEngine.normalizeToMah(0L))
        assertNull(BatteryCenterEngine.normalizeToMah(100L))
    }
}
