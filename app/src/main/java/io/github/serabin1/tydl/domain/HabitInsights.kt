package io.github.serabin1.tydl.domain

/** One day's cell in a ranked hour row. [shade] is `count / maxCellCount` across the window. */
data class HabitCell(
    val date: DayKey,
    val count: Int,
    val shade: Float,
)

/** One hour in the ranked habit table, with its per-day cells and window total. */
data class HabitHourRow(
    val hour: Int,
    val label: String,
    val cells: List<HabitCell>,
    val total: Int,
)

/** The ranked habit table: the window's days oldest-first and only hours with check-offs. */
data class HabitRanking(
    val columns: List<DayKey>,
    val rows: List<HabitHourRow>,
)

/**
 * Habit analysis over a window of [DailyStats] days: how task check-offs are distributed across
 * hours and days of the window.
 *
 * Pure: the caller supplies the window (already windowed and gap-filled by [StatsHistory]), so
 * nothing here reads a clock or storage. The window is always oldest-first, ending with today.
 */
object HabitInsights {
    /** Task check-offs per wall-clock hour, aggregated over the window's days. */
    fun taskCheckOffsByHour(days: List<DailyStats>): Map<Int, Int> {
        val totals = HashMap<Int, Int>()
        days.forEach { day ->
            day.taskCheckOffsBySessionHour.forEach { (hour, count) ->
                totals[hour] = (totals[hour] ?: 0) + count
            }
        }
        return totals
    }

    /**
     * Ranked hour table over the supplied days, oldest-first. Hours with no task check-offs are
     * hidden. Rows are sorted by total descending (the top row is the peak), ties by earliest
     * hour. Cell shading is normalized to the largest single-day count in the whole window.
     */
    fun habitRanking(days: List<DailyStats>): HabitRanking {
        val columns = days.map { it.date }
        val countsByHour = HashMap<Int, IntArray>()
        days.forEachIndexed { index, day ->
            day.taskCheckOffsBySessionHour.forEach { (hour, count) ->
                val counts = countsByHour.getOrPut(hour) { IntArray(days.size) }
                counts[index] += count
            }
        }
        val maxCellCount = countsByHour.values.flatMap { it.toList() }.maxOrNull() ?: 0
        val rows =
            countsByHour.entries
                .filter { (_, counts) -> counts.sum() > 0 }
                .sortedWith(
                    compareByDescending<Map.Entry<Int, IntArray>> { it.value.sum() }
                        .thenBy { it.key },
                ).map { (hour, counts) ->
                    HabitHourRow(
                        hour = hour,
                        label = hour.toString().padStart(2, '0') + ":00",
                        cells =
                            days.mapIndexed { index, day ->
                                val count = counts[index]
                                HabitCell(
                                    date = day.date,
                                    count = count,
                                    shade = if (maxCellCount == 0) 0f else count.toFloat() / maxCellCount,
                                )
                            },
                        total = counts.sum(),
                    )
                }
        return HabitRanking(columns = columns, rows = rows)
    }
}
