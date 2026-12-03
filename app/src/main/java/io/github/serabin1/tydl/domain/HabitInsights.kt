package io.github.serabin1.tydl.domain

/**
 * Habit analysis over a window of [DailyStats] days: which hours of the day get task check-offs,
 * which are dead, and which hour is the peak.
 *
 * Pure: the caller supplies the window (already windowed and gap-filled by [StatsHistory]), so
 * nothing here reads a clock or storage. The window is the habit graph's "window" from the daybook.
 */
object HabitInsights {

    /** Task check-offs per wall-clock hour, aggregated over the window's days. */
    fun taskCheckOffsByHour(days: List<DailyStats>): Map<Int, Int> {
        val totals = HashMap<Int, Int>()
        days.forEach { day ->
            day.taskDoneByHour.forEach { (hour, count) ->
                totals[hour] = (totals[hour] ?: 0) + count
            }
        }
        return totals
    }

    /** Hours with zero task check-offs over the window are dead. */
    fun deadHours(days: List<DailyStats>): Set<Int> {
        val totals = taskCheckOffsByHour(days)
        return (0..23).filter { (totals[it] ?: 0) == 0 }.toSet()
    }

    /** The hour with the most task check-offs over the window; null when nothing was ever checked off. */
    fun peakHour(days: List<DailyStats>): Int? =
        taskCheckOffsByHour(days).entries.filter { it.value > 0 }.maxByOrNull { it.value }?.key

    /**
     * Human label for a set of dead hours: consecutive runs collapse to `a-b` ("5-7"), singletons
     * stand alone ("8").
     */
    fun deadHourRange(deadHours: Set<Int>): String {
        val sorted = deadHours.sorted()
        if (sorted.isEmpty()) return ""
        val runs = mutableListOf<String>()
        var start = sorted.first()
        var prev = sorted.first()
        sorted.drop(1).forEach { hour ->
            if (hour == prev + 1) {
                prev = hour
            } else {
                runs.add(if (start == prev) "$start" else "$start-$prev")
                start = hour
                prev = hour
            }
        }
        runs.add(if (start == prev) "$start" else "$start-$prev")
        return runs.joinToString(", ")
    }
}
