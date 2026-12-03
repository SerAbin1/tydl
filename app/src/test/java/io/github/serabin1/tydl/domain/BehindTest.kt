package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BehindTest {

    private fun day(date: String, checkOffs: Map<Int, Int>) =
        DailyStats.forDate(DayKey.parse(date)).copy(taskDoneByHour = checkOffs)

    @Test
    fun `no behind check when today caught up with yesterday at the hour`() {
        val today = day("2026-11-22", mapOf(14 to 2))
        val yesterday = day("2026-11-21", mapOf(14 to 2))

        assertNull(Behind.check(hour = 14, today = today, yesterday = yesterday))
    }

    @Test
    fun `behind check fires when today did fewer tasks at the hour`() {
        val today = day("2026-11-22", mapOf(14 to 0))
        val yesterday = day("2026-11-21", mapOf(14 to 2))

        val behind = Behind.check(hour = 14, today = today, yesterday = yesterday)

        assertEquals(14, behind?.hour)
        assertEquals(2, behind?.yesterdayTasks)
        assertEquals(0, behind?.todayTasks)
        assertEquals(3, behind?.needed)
    }

    @Test
    fun `no behind check without yesterday data`() {
        val today = day("2026-11-22", mapOf(14 to 1))

        assertNull(Behind.check(hour = 14, today = today, yesterday = null))
    }

    @Test
    fun `behind message names the hour and the catch up count`() {
        val behind = BehindCheck(hour = 14, yesterdayTasks = 2, todayTasks = 0, needed = 3)

        assertEquals(
            "at 14:00 yesterday you did 2 tasks, today 0 - do 3 more to get ahead",
            Behind.message(behind),
        )
    }
}
