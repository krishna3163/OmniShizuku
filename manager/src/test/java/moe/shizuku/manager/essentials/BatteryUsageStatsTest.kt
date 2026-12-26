// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.essentials

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
}
