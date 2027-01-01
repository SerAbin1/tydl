package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LeisureTimeTest {
    @Test
    fun `earnedPoints multiplies productive minutes by the session's rate`() {
        assertEquals(2700, LeisureTime.earnedPoints(100, 27))
        assertEquals(270, LeisureTime.earnedPoints(10, 27))
        assertEquals(81, LeisureTime.earnedPoints(3, 27))
        assertEquals(0, LeisureTime.earnedPoints(100, 0))
        assertEquals(0, LeisureTime.earnedPoints(0, 27))
        assertEquals(20_000, LeisureTime.earnedPoints(100, 200))
    }

    @Test
    fun `earnedPoints clamps out-of-range inputs`() {
        assertEquals(0, LeisureTime.earnedPoints(-50, 27))
        assertEquals(20_000, LeisureTime.earnedPoints(100, 999))
        assertEquals(0, LeisureTime.earnedPoints(100, -5))
    }

    @Test
    fun `earnedMinutesFromPoints floors minute-percent points`() {
        assertEquals(12, LeisureTime.earnedMinutesFromPoints(1215)) // 45m * 27%
        assertEquals(2, LeisureTime.earnedMinutesFromPoints(270)) // 10m * 27%
        assertEquals(0, LeisureTime.earnedMinutesFromPoints(81)) // 3m * 27%
        assertEquals(0, LeisureTime.earnedMinutesFromPoints(-100))
    }

    @Test
    fun `leisureTime is carried plus already-earned minus spent and may go negative`() {
        assertEquals(17, LeisureTime.leisureTime(0, 27, 10))
        assertEquals(27, LeisureTime.leisureTime(0, 27, 0))
        assertEquals(0, LeisureTime.leisureTime(0, 27, 27))
        assertEquals(-13, LeisureTime.leisureTime(0, 27, 40))
        assertEquals(-48, LeisureTime.leisureTime(0, 18, 66))
        assertEquals(34, LeisureTime.leisureTime(17, 27, 10))
        assertEquals(17, LeisureTime.leisureTime(-10, 27, 0))
        assertEquals(7, LeisureTime.leisureTime(20, 27, 40))
    }

    @Test
    fun `disabled carry over ignores carried credit and debt`() {
        assertEquals(17, LeisureTime.leisureTime(50, 27, 10, carryOverEnabled = false))
        assertEquals(-13, LeisureTime.leisureTime(-50, 27, 40, carryOverEnabled = false))
        assertEquals(0, LeisureTime.leisureTime(50, 0, 0, carryOverEnabled = false))
        assertEquals(34, LeisureTime.leisureTime(17, 27, 10, carryOverEnabled = true))
    }

    @Test
    fun `remainingMinutes is earned minus spent and never negative`() {
        assertEquals(17, LeisureTime.remainingMinutes(27, 10))
        assertEquals(0, LeisureTime.remainingMinutes(27, 40))
    }

    @Test
    fun `leisureTime uses stored daily earned minutes rather than recomputing from focus and rate`() {
        val stats =
            DailyStats
                .forDate(DayKey.parse("2026-11-25"))
                .withSessionStarted(100, leisureRatePercent = 27)
                .withLeisureSessionEnded(10)

        assertEquals(2700, stats.leisureEarnedPoints)
        assertEquals(27, stats.leisureEarnedMinutes)
        assertEquals(10, stats.leisureSessionMinutes)
        assertEquals(17, LeisureTime.leisureTime(0, stats.leisureEarnedMinutes, stats.leisureSessionMinutes))
    }

    @Test
    fun `different session rates accumulate as points before the daily floor`() {
        val stats =
            DailyStats
                .forDate(DayKey.parse("2026-11-25"))
                .withSessionStarted(3, leisureRatePercent = 27) // 81 points
                .withSessionStarted(7, leisureRatePercent = 27) // 189 points => 2m total
                .withSessionStarted(4, leisureRatePercent = 50) // 200 points => 4m total

        assertEquals(470, stats.leisureEarnedPoints)
        assertEquals(4, stats.leisureEarnedMinutes)
    }

    @Test
    fun `canAfford requires a positive request within remaining`() {
        assertTrue(LeisureTime.canAfford(12, 12))
        assertTrue(LeisureTime.canAfford(12, 1))
        assertFalse(LeisureTime.canAfford(12, 13))
        assertFalse(LeisureTime.canAfford(0, 1))
        assertFalse(LeisureTime.canAfford(12, 0))
    }

    @Test
    fun `parseRatioPercent accepts in-range integers only`() {
        assertEquals(27, LeisureTime.parseRatioPercent("27"))
        assertEquals(27, LeisureTime.parseRatioPercent(" 27 "))
        assertEquals(0, LeisureTime.parseRatioPercent("0"))
        assertEquals(200, LeisureTime.parseRatioPercent("200"))
        assertNull(LeisureTime.parseRatioPercent("201"))
        assertNull(LeisureTime.parseRatioPercent("-1"))
        assertNull(LeisureTime.parseRatioPercent(""))
        assertNull(LeisureTime.parseRatioPercent("abc"))
        assertNull(LeisureTime.parseRatioPercent("27.5"))
    }

    @Test
    fun `withLeisureSessionEnded increments sessions and leisure minutes only`() {
        val stats =
            DailyStats
                .forDate(DayKey.parse("2026-11-25"))
                .withLeisureSessionEnded(5)
                .withLeisureSessionEnded(10)

        assertEquals(2, stats.allSessions)
        assertEquals(15, stats.leisureSessionMinutes)
        assertEquals(0, stats.focusMinutes)
        assertEquals(0, stats.leisureEarnedPoints)
    }
}
