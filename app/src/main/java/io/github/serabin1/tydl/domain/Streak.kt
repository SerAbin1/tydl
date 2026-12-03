package io.github.serabin1.tydl.domain

/**
 * Consecutive-day task streak: counts consecutive days starting from the oldest day
 * where each day has at least as many tasks as the preceding day.
 *
 * [days] is ordered oldest-first and ends with the current day (see [StatsHistory.window]).
 * Pure: the caller supplies the windowed days, so the streak never depends on a clock.
 */
object Streak {

    fun compute(days: List<DailyStats>, threshold: Int): Int {
        if (days.isEmpty()) return 0
        var streak = 1 // first day starts the streak
        for (i in 1 until days.size) {
            if (days[i].tasksDone >= days[i - 1].tasksDone) {
                streak++
            } else {
                break
            }
        }
        return streak
    }
}
