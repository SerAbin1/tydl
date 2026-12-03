package io.github.serabin1.tydl.domain

/**
 * Consecutive-day task streak: runs of days with at least [threshold] task check-offs.
 *
 * [days] is ordered oldest-first and ends with the current day (see [StatsHistory.window]).
 * Pure: the caller supplies the windowed days, so the streak never depends on a clock.
 */
object Streak {

    fun compute(days: List<DailyStats>, threshold: Int): Int {
        var streak = 0
        for (day in days.asReversed()) {
            if (day.tasksDone < threshold) break
            streak++
        }
        return streak
    }
}
