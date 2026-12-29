package moe.shizuku.manager.home

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewYearTopBarTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int = 0, min: Int = 0, sec: Int = 0): Long {
        return Calendar.getInstance(utc).apply {
            clear()
            set(year, month, day, hour, min, sec)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun isNewYearSeasonActive_matchesDec25ThroughJan7() {
        assertFalse(isNewYearSeasonActive(utcMillis(2026, Calendar.DECEMBER, 24, 23, 59), utc))
        assertTrue(isNewYearSeasonActive(utcMillis(2026, Calendar.DECEMBER, 25, 0, 0), utc))
        assertTrue(isNewYearSeasonActive(utcMillis(2026, Calendar.DECEMBER, 31, 23, 59), utc))
        assertTrue(isNewYearSeasonActive(utcMillis(2027, Calendar.JANUARY, 1, 0, 0), utc))
        assertTrue(isNewYearSeasonActive(utcMillis(2027, Calendar.JANUARY, 7, 23, 59), utc))
        assertFalse(isNewYearSeasonActive(utcMillis(2027, Calendar.JANUARY, 8, 0, 0), utc))
    }

    @Test
    fun shouldShowNewYearTopBar_respectsSeasonAndToggle() {
        val midYear = utcMillis(2026, Calendar.JUNE, 15, 12, 0)
        val dec30 = utcMillis(2026, Calendar.DECEMBER, 30, 12, 0)
        assertFalse(shouldShowNewYearTopBar(festiveEnabled = false, nowMillis = midYear, timeZone = utc))
        assertTrue(shouldShowNewYearTopBar(festiveEnabled = true, nowMillis = midYear, timeZone = utc))
        assertTrue(shouldShowNewYearTopBar(festiveEnabled = false, nowMillis = dec30, timeZone = utc))
    }

    @Test
    fun computeNewYearCountdown_calculatesExactRemainingTime() {
        val now = utcMillis(2026, Calendar.DECEMBER, 29, 19, 24, 48)
        val cd = computeNewYearCountdown(now, utc)
        assertFalse(cd.isNewYearReached)
        assertEquals(2027, cd.targetYear)
        assertEquals(2, cd.days)
        assertEquals(4, cd.hours)
        assertEquals(35, cd.minutes)
        assertEquals(12, cd.seconds)
    }

    @Test
    fun computeNewYearCountdown_switchesToCelebrationAtMidnightJan1() {
        val jan1 = utcMillis(2027, Calendar.JANUARY, 1, 0, 0, 0)
        val cd = computeNewYearCountdown(jan1, utc)
        assertTrue(cd.isNewYearReached)
        assertEquals(2027, cd.targetYear)
        assertEquals(0, cd.days)
        assertEquals(0, cd.hours)
        assertEquals(0, cd.minutes)
        assertEquals(0, cd.seconds)
    }

    @Test
    fun shouldShowNewYearWishOverlay_showsOncePerYearAfterMidnight() {
        val dec31 = utcMillis(2026, Calendar.DECEMBER, 31, 23, 59, 59)
        val jan1 = utcMillis(2027, Calendar.JANUARY, 1, 0, 0, 0)
        val jan5 = utcMillis(2027, Calendar.JANUARY, 5, 10, 0, 0)
        val jan8 = utcMillis(2027, Calendar.JANUARY, 8, 0, 0, 0)

        assertFalse(shouldShowNewYearWishOverlay(dec31, lastShownYear = 0, timeZone = utc))
        assertTrue(shouldShowNewYearWishOverlay(jan1, lastShownYear = 0, timeZone = utc))
        assertFalse(shouldShowNewYearWishOverlay(jan1, lastShownYear = 2027, timeZone = utc))
        assertTrue(shouldShowNewYearWishOverlay(jan5, lastShownYear = 2026, timeZone = utc))
        assertFalse(shouldShowNewYearWishOverlay(jan8, lastShownYear = 0, timeZone = utc))
    }
}
