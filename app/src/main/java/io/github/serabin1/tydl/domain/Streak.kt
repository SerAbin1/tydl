package io.github.serabin1.tydl.domain

/**
 * Consecutive-day task streak: counts consecutive days, ending the day before today, where each
 * day has at least as many tasks as the day before it (non-decreasing toward today).
 *
 * [days] is ordered oldest-first and ends with today (see [StatsHistory.window]). Today itself is
 * never counted, since its data is incomplete. Pure: the caller supplies the windowed days, so the
 * streak never depends on a clock. A day with zero tasks does NOT break the streak — zero is a
 * valid count and only a decrease breaks the run.
 */
object Streak {

    fun compute(days: List<DailyStats>): Int {
        if (days.size < 2) return 0 // today (last) is excluded; nothing before it to count
        var streak = 0
        var nextTasks: Int? = null // tasksDone of the day closer to today
        for (i in (days.size - 2) downTo 0) {
            val tasks = days[i].tasksDone
            if (nextTasks == null || tasks <= nextTasks) {
                streak++
                nextTasks = tasks
            } else {
                break
            }
        }
        return streak
    }
}
