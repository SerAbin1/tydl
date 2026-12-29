package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HabitInsightsTest {
    private fun day(
        date: String,
        checkOffs: Map<Int, Int>,
    ) = DailyStats.forDate(DayKey.parse(date)).copy(taskCheckOffsBySessionHour = checkOffs)

    private fun emptyDay(date: String) = DailyStats.forDate(DayKey.parse(date))

    private val week =
        listOf(
            "2026-11-20",
            "2026-11-21",
            "2026-11-22",
            "2026-11-23",
            "2026-11-24",
            "2026-11-25",
            "2026-11-26",
        )

    @Test
    fun `task check offs are aggregated per hour across the window`() {
        val days =
            listOf(
                day("2026-11-20", mapOf(9 to 1, 14 to 2)),
                day("2026-11-21", mapOf(14 to 1)),
            )

        val counts = HabitInsights.taskCheckOffsByHour(days)

        assertEquals(1, counts[9])
        assertEquals(3, counts[14])
        assertNull(counts[15])
    }

    @Test
    fun `habit ranking columns are the supplied days oldest to newest`() {
        val days = week.map { day(it, mapOf(15 to 1)) }

        val ranking = HabitInsights.habitRanking(days)

        assertEquals(week.map { DayKey.parse(it) }, ranking.columns)
    }

    @Test
    fun `habit ranking keeps a count per day and sums the hour total`() {
        val days =
            listOf(
                day(week[0], mapOf(15 to 3)),
                day(week[1], mapOf(15 to 1)),
                emptyDay(week[2]),
                day(week[3], mapOf(15 to 2)),
                day(week[4], mapOf(15 to 4)),
                emptyDay(week[5]),
                day(week[6], mapOf(15 to 1)),
            )

        val ranking = HabitInsights.habitRanking(days)

        val row = ranking.rows.single()
        assertEquals(15, row.hour)
        assertEquals(week.map { DayKey.parse(it) }, row.cells.map { it.date })
        assertEquals(listOf(3, 1, 0, 2, 4, 0, 1), row.cells.map { it.count })
        assertEquals(11, row.total)
    }

    @Test
    fun `habit ranking sorts rows by total highest first`() {
        val days =
            listOf(
                day(week[0], mapOf(9 to 2, 14 to 1, 21 to 5)),
                day(week[1], mapOf(9 to 1, 14 to 3, 21 to 1)),
            )

        val ranking = HabitInsights.habitRanking(days)

        assertEquals(listOf(21, 14, 9), ranking.rows.map { it.hour })
        assertEquals(21, ranking.rows.first().hour)
    }

    @Test
    fun `habit ranking breaks total ties by earliest hour`() {
        val days = listOf(day(week[0], mapOf(9 to 2, 14 to 2, 10 to 1)))

        val ranking = HabitInsights.habitRanking(days)

        assertEquals(listOf(9, 14, 10), ranking.rows.map { it.hour })
    }

    @Test
    fun `habit ranking hides hours with zero task check offs`() {
        val days =
            listOf(
                day(week[0], mapOf(9 to 1)),
                emptyDay(week[1]),
            )

        val ranking = HabitInsights.habitRanking(days)

        assertEquals(listOf(9), ranking.rows.map { it.hour })
    }

    @Test
    fun `habit ranking shades cells by the global max single day count`() {
        val days =
            listOf(
                day(week[0], mapOf(9 to 4, 10 to 2)),
                day(week[1], mapOf(9 to 1, 11 to 3)),
            )

        val ranking = HabitInsights.habitRanking(days)
        val byHour = ranking.rows.associateBy { it.hour }

        assertEquals(1.0f, byHour.getValue(9).cells[0].shade, 0.0001f)
        assertEquals(0.25f, byHour.getValue(9).cells[1].shade, 0.0001f)
        assertEquals(0.5f, byHour.getValue(10).cells[0].shade, 0.0001f)
        assertEquals(0.0f, byHour.getValue(10).cells[1].shade, 0.0001f)
        assertEquals(0.0f, byHour.getValue(11).cells[0].shade, 0.0001f)
        assertEquals(0.75f, byHour.getValue(11).cells[1].shade, 0.0001f)
    }

    @Test
    fun `habit ranking pads single digit hour labels`() {
        val days = listOf(day(week[0], mapOf(5 to 2, 15 to 1)))

        val ranking = HabitInsights.habitRanking(days)

        assertEquals(listOf("05:00", "15:00"), ranking.rows.map { it.label })
    }

    @Test
    fun `habit ranking is empty when the window has no check offs`() {
        val days = week.map { emptyDay(it) }

        val ranking = HabitInsights.habitRanking(days)

        assertEquals(week.map { DayKey.parse(it) }, ranking.columns)
        assertEquals(emptyList<HabitHourRow>(), ranking.rows)
    }

    @Test
    fun `habit ranking for an empty window has no columns and no rows`() {
        val ranking = HabitInsights.habitRanking(emptyList())

        assertEquals(emptyList<DayKey>(), ranking.columns)
        assertEquals(emptyList<HabitHourRow>(), ranking.rows)
    }
}
