package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DaySummaryTest {

    @Test
    fun `summary compares today with yesterday`() {
        val today = DailyStats.forDate(DayKey.parse("2026-11-22")).copy(checkedTasks = 3, focusMinutes = 125)
        val yesterday = DailyStats.forDate(DayKey.parse("2026-11-21")).copy(checkedTasks = 2, focusMinutes = 90)

        assertEquals(
            "Today: 3 tasks, 125 focus minutes. Yesterday: 2 tasks, 90 focus minutes.",
            DaySummary.text(today, yesterday),
        )
    }

    @Test
    fun `summary hides the comparison without yesterday data`() {
        val today = DailyStats.forDate(DayKey.parse("2026-11-22")).copy(checkedTasks = 3, focusMinutes = 125)

        assertNull(DaySummary.text(today, null))
    }
}
