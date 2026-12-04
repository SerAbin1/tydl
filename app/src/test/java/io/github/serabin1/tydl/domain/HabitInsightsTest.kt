package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HabitInsightsTest {

    private fun day(date: String, checkOffs: Map<Int, Int>) =
        DailyStats.forDate(DayKey.parse(date)).copy(taskDoneByHour = checkOffs)

    @Test
    fun `task check offs are aggregated per hour across the window`() {
        val days = listOf(
            day("2026-11-20", mapOf(9 to 1, 14 to 2)),
            day("2026-11-21", mapOf(14 to 1)),
        )

        val counts = HabitInsights.taskCheckOffsByHour(days)

        assertEquals(1, counts[9])
        assertEquals(3, counts[14])
        assertNull(counts[15])
    }

    @Test
    fun `dead hours are those with no task check off in the window`() {
        val days = listOf(
            day("2026-11-20", mapOf(9 to 1, 14 to 2)),
            day("2026-11-21", mapOf(14 to 1)),
        )

        // Hours without any check-off across the window are dead.
        assertEquals(setOf<Int>(0, 1, 2, 3, 4, 5, 6, 7, 8, 10, 11, 12, 13, 15, 16, 17, 18, 19, 20, 21, 22, 23), HabitInsights.deadHours(days))
    }

    @Test
    fun `no hour is dead when every hour got a task check off`() {
        val days = listOf(day("2026-11-20", (0..23).associate { it to 1 }))

        assertEquals(emptySet<Int>(), HabitInsights.deadHours(days))
    }

    @Test
    fun `all hours are dead when the window has no task check offs`() {
        val days = listOf(
            DailyStats.forDate(DayKey.parse("2026-11-20")),
            DailyStats.forDate(DayKey.parse("2026-11-21")),
        )

        assertEquals((0..23).toSet<Int>(), HabitInsights.deadHours(days))
    }

    @Test
    fun `peak hour is the hour with the most task check offs`() {
        val days = listOf(
            day("2026-11-20", mapOf(9 to 1, 14 to 2)),
            day("2026-11-21", mapOf(14 to 1)),
        )

        assertEquals(14, HabitInsights.peakHour(days))
    }

    @Test
    fun `peak hour is null when nothing was ever checked off`() {
        val days = listOf(DailyStats.forDate(DayKey.parse("2026-11-20")))

        assertNull(HabitInsights.peakHour(days))
    }

    @Test
    fun `dead hour range collapses consecutive hours`() {
        assertEquals("5-7", HabitInsights.deadHourRange(setOf(5, 6, 7)))
    }

    @Test
    fun `dead hour range keeps singletons apart`() {
        assertEquals("5, 7", HabitInsights.deadHourRange(setOf(5, 7)))
    }

    @Test
    fun `dead hour range is empty for no dead hours`() {
        assertEquals("", HabitInsights.deadHourRange(emptySet()))
    }

    @Test
    fun `two bars carry the peak and dead hours as labels`() {
        val days = listOf(
            day("2026-11-20", mapOf(9 to 1, 14 to 3)),
            day("2026-11-21", mapOf(14 to 1)),
        )

        val bars = HabitInsights.habitGraphBars(days)

        assertEquals("14:00", bars.peakLabel)
        assertEquals("0-8, 10-13, 15-23", bars.deadLabel)
        assertEquals(true, bars.hasCheckOffs)
    }

    @Test
    fun `two bars pad a single digit peak hour`() {
        val bars = HabitInsights.habitGraphBars(listOf(day("2026-11-20", mapOf(5 to 2))))

        assertEquals("05:00", bars.peakLabel)
    }

    @Test
    fun `two bars have no peak and all dead hours when nothing was checked off`() {
        val bars = HabitInsights.habitGraphBars(listOf(DailyStats.forDate(DayKey.parse("2026-11-20"))))

        assertEquals("No check-offs yet", bars.peakLabel)
        assertEquals("0-23", bars.deadLabel)
        assertEquals(false, bars.hasCheckOffs)
    }

    @Test
    fun `two bars say none for dead hours when every hour was active`() {
        val bars = HabitInsights.habitGraphBars(listOf(day("2026-11-20", (0..23).associate { it to 1 })))

        assertEquals("None", bars.deadLabel)
    }
}
