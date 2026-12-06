package moe.shizuku.plugin.enforcedoze

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DozeAnalyticsTest {

    @Test
    fun summarizesCompletedIdleSessionsAndBatteryDrain() {
        val summary = DozeAnalytics.summarize(
            setOf(
                "160000,77.0,EXIT",
                "100,80.0,ENTER"
            ),
            nowMs = 200_000L
        )

        assertEquals(159_900L, summary.totalDurationMs)
        assertEquals(1, summary.idleEntryCount)
        assertEquals(1, summary.idleExitCount)
        assertEquals(3, summary.batteryDrainPercent)
    }

    @Test
    fun includesCurrentIdleSessionWithoutInventingBatteryDrain() {
        val summary = DozeAnalytics.summarize(
            setOf("5000,0.0,ENTER"),
            nowMs = 65_000L
        )

        assertEquals(60_000L, summary.totalDurationMs)
        assertEquals(1, summary.idleEntryCount)
        assertEquals(0, summary.idleExitCount)
        assertNull(summary.batteryDrainPercent)
    }

    @Test
    fun ignoresDuplicateEntriesAndMalformedRecords() {
        val summary = DozeAnalytics.summarize(
            setOf(
                "1000,90,ENTER",
                "2000,89,ENTER",
                "5000,88,EXIT",
                "broken,record"
            ),
            nowMs = 10_000L
        )

        assertEquals(4_000L, summary.totalDurationMs)
        assertEquals(1, summary.idleEntryCount)
        assertEquals(1, summary.idleExitCount)
        assertEquals(2, summary.batteryDrainPercent)
    }
}
