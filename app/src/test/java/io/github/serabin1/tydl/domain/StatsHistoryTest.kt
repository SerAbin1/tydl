package io.github.serabin1.tydl.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsHistoryTest {

    private fun day(s: String) = DayKey.parse(s)
    private fun stats(date: String, tasks: Int = 0, sleepHrs: Double? = null, minutes: Int = 0, sessions: Int = 0, unlocks: Int = 0, extensions: Int = 0): DailyStats {
        val base = DailyStats.forDate(day(date))
            .copy(tasksDone = tasks, totalMinutes = minutes, sessions = sessions, unlocks = unlocks, extensionsCount = extensions)
        return if (sleepHrs != null) {
            val start = 1_000_000L
            base.withSleep(start, start + (sleepHrs * 60 * 60 * 1000).toLong())
        } else base
    }

    @Test
    fun `window fills missing days with empty stats`() {
        val today = LocalDate.of(2026, 11, 25)
        val history = StatsHistory.window(
            dates = listOf(day("2026-11-25"), day("2026-11-23")),
            lookup = { d ->
                when (d) {
                    day("2026-11-25") -> stats("2026-11-25", tasks = 3)
                    day("2026-11-23") -> stats("2026-11-23", tasks = 1)
                    else -> DailyStats.forDate(d)
                }
            },
            today = today,
            days = 3,
        )

        assertEquals(3, history.size)
        assertEquals(day("2026-11-23"), history[0].date)
        assertEquals(1, history[0].tasksDone)
        assertEquals(day("2026-11-24"), history[1].date)
        assertEquals(0, history[1].tasksDone) // missing filled
        assertEquals(day("2026-11-25"), history[2].date)
        assertEquals(3, history[2].tasksDone)
    }

    @Test
    fun `trend detects increasing decreasing and flat`() {
        assertEquals(Trend.UP, StatsHistory.trend(listOf(1.0, 2.0, 3.0, 4.0)))
        assertEquals(Trend.DOWN, StatsHistory.trend(listOf(4.0, 3.0, 2.0, 1.0)))
        assertEquals(Trend.FLAT, StatsHistory.trend(listOf(2.0, 2.0, 2.0)))
        assertEquals(Trend.FLAT, StatsHistory.trend(listOf(2.0)))
        assertEquals(Trend.FLAT, StatsHistory.trend(emptyList()))
    }

    @Test
    fun `metricSummary computes total avg delta and trend`() {
        val days = listOf(
            stats("2026-11-23", tasks = 1),
            stats("2026-11-24", tasks = 2),
            stats("2026-11-25", tasks = 4),
        )
        val summary = StatsHistory.metricSummary(days) { it.tasksDone.toDouble() }

        assertEquals(7.0, summary.total, 0.001)
        assertEquals(7.0 / 3.0, summary.average, 0.001)
        assertEquals(4.0, summary.latest, 0.001)
        assertEquals(2.0, summary.previous!!, 0.001)
        assertEquals(2.0, summary.delta!!, 0.001)
        assertEquals(Trend.UP, summary.trend)
    }

    @Test
    fun `metricSummary handles missing previous`() {
        val days = listOf(stats("2026-11-25", tasks = 4))
        val summary = StatsHistory.metricSummary(days) { it.tasksDone.toDouble() }

        assertEquals(4.0, summary.latest, 0.001)
        assertNull(summary.previous)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `metricSummary trend follows positive delta`() {
        val days = listOf(
            stats("2026-11-23", tasks = 1),
            stats("2026-11-24", tasks = 2),
            stats("2026-11-25", tasks = 4),
        )
        val summary = StatsHistory.metricSummary(days) { it.tasksDone.toDouble() }

        assertEquals(2.0, summary.delta!!, 0.001)
        assertEquals(Trend.UP, summary.trend)
    }

    @Test
    fun `metricSummary trend follows negative delta`() {
        val days = listOf(
            stats("2026-11-23", tasks = 7),
            stats("2026-11-24", tasks = 7),
            stats("2026-11-25", tasks = 1),
        )
        val summary = StatsHistory.metricSummary(days) { it.tasksDone.toDouble() }

        assertEquals(-6.0, summary.delta!!, 0.001)
        assertEquals(Trend.DOWN, summary.trend)
    }

    @Test
    fun `metricSummary trend is flat when delta is zero`() {
        val days = listOf(
            stats("2026-11-23", tasks = 3),
            stats("2026-11-24", tasks = 3),
            stats("2026-11-25", tasks = 3),
        )
        val summary = StatsHistory.metricSummary(days) { it.tasksDone.toDouble() }

        assertEquals(0.0, summary.delta!!, 0.001)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `metricSummary trend agrees with delta when whole window trend disagrees`() {
        // Regression: a productive mid-window followed by a drop made trend(values) report
        // UP while the displayed day-over-day delta was negative ("up arrow with -6").
        val days = listOf(
            stats("2026-11-19", tasks = 1),
            stats("2026-11-20", tasks = 1),
            stats("2026-11-21", tasks = 1),
            stats("2026-11-22", tasks = 1),
            stats("2026-11-23", tasks = 7),
            stats("2026-11-24", tasks = 7),
            stats("2026-11-25", tasks = 1),
        )
        val summary = StatsHistory.metricSummary(days) { it.tasksDone.toDouble() }

        assertEquals(Trend.UP, StatsHistory.trend(summary.values)) // window direction really does disagree
        assertEquals(-6.0, summary.delta!!, 0.001)
        assertEquals(Trend.DOWN, summary.trend)
    }

    @Test
    fun `sleep summary ignores null sleep days for average but reports latest`() {
        val days = listOf(
            stats("2026-11-23", sleepHrs = 7.0),
            stats("2026-11-24"), // no sleep
            stats("2026-11-25", sleepHrs = 8.0),
        )
        val summary = StatsHistory.metricSummaryNullable(days) { it.sleepDurationHours() }

        assertEquals(8.0, summary.latest!!, 0.001)
        assertEquals(7.0, summary.previous!!, 0.001) // nearest prior day with data
        assertEquals(1.0, summary.delta!!, 0.001)
        assertEquals(7.5, summary.average!!, 0.001) // avg of days with data
        assertEquals(2, summary.countWithData)
        assertEquals(Trend.UP, summary.trend)
    }

    @Test
    fun `sleep summary trend agrees with delta when whole window trend disagrees`() {
        val days = listOf(
            stats("2026-11-21", sleepHrs = 7.0),
            stats("2026-11-22"), // no sleep data
            stats("2026-11-23", sleepHrs = 1.0),
            stats("2026-11-24", sleepHrs = 9.0),
            stats("2026-11-25", sleepHrs = 7.0),
        )
        val summary = StatsHistory.metricSummaryNullable(days) { it.sleepDurationHours() }

        assertEquals(9.0, summary.previous!!, 0.001)
        assertEquals(-2.0, summary.delta!!, 0.001)
        assertEquals(Trend.UP, StatsHistory.trend(summary.values.filterNotNull()))
        assertEquals(Trend.DOWN, summary.trend)
    }

    @Test
    fun `sleep summary trend is flat when previous data is missing`() {
        val days = listOf(stats("2026-11-25", sleepHrs = 8.0))
        val summary = StatsHistory.metricSummaryNullable(days) { it.sleepDurationHours() }

        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `sleep display summary uses yesterday sleep with trend vs day before yesterday`() {
        // history: day-before-yesterday, yesterday, today (today's sleep is null)
        val days = listOf(
            stats("2026-11-23", sleepHrs = 7.0), // day before yesterday
            stats("2026-11-24", sleepHrs = 8.0), // yesterday
            stats("2026-11-25"),                 // today (no sleep yet)
        )
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertEquals(8.0, summary.sleepHours!!, 0.001)
        assertEquals(1.0, summary.delta!!, 0.001)
        assertEquals(Trend.UP, summary.trend)
    }

    @Test
    fun `sleep display summary trend down when yesterday less than day before`() {
        val days = listOf(
            stats("2026-11-23", sleepHrs = 9.0),
            stats("2026-11-24", sleepHrs = 7.0),
            stats("2026-11-25"),
        )
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertEquals(7.0, summary.sleepHours!!, 0.001)
        assertEquals(-2.0, summary.delta!!, 0.001)
        assertEquals(Trend.DOWN, summary.trend)
    }

    @Test
    fun `sleep display summary trend flat when yesterday equals day before`() {
        val days = listOf(
            stats("2026-11-23", sleepHrs = 8.0),
            stats("2026-11-24", sleepHrs = 8.0),
            stats("2026-11-25"),
        )
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertEquals(8.0, summary.sleepHours!!, 0.001)
        assertEquals(0.0, summary.delta!!, 0.001)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `sleep display summary handles missing day before yesterday`() {
        // Only yesterday and today
        val days = listOf(
            stats("2026-11-24", sleepHrs = 8.0),
            stats("2026-11-25"),
        )
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertEquals(8.0, summary.sleepHours!!, 0.001)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `sleep display summary returns null when no yesterday`() {
        // Only today
        val days = listOf(stats("2026-11-25"))
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertNull(summary.sleepHours)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `sleep display summary handles null yesterday sleep`() {
        // Yesterday has no sleep data
        val days = listOf(
            stats("2026-11-23", sleepHrs = 7.0),
            stats("2026-11-24"), // no sleep
            stats("2026-11-25"),
        )
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertNull(summary.sleepHours)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `sleep display summary handles null day before yesterday sleep`() {
        // Day before yesterday has no sleep, yesterday has sleep
        val days = listOf(
            stats("2026-11-23"), // no sleep
            stats("2026-11-24", sleepHrs = 8.0),
            stats("2026-11-25"),
        )
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertEquals(8.0, summary.sleepHours!!, 0.001)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }
}
