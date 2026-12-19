package io.github.serabin1.tydl.domain

/**
 * Consecutive-day task streak: counts consecutive days, ending today, where each day has at least
 * as many tasks as the day before it (non-decreasing toward today).
 *
 * [days] is ordered oldest-first and ends with today (see [StatsHistory.window]). The streak is
 * computed live: today counts when its task count meets/exceeds yesterday's, so the value updates
 * as today's tasks are completed. Pure: the caller supplies the windowed days, so the streak never
 * depends on a clock. A day with zero tasks does NOT break the streak — zero is a valid count and
 * only a decrease breaks the run.
 */
object Streak {

    fun compute(days: List<DailyStats>): Int {
        if (days.isEmpty()) return 0
        var streak = 0
        var nextTasks: Int? = null // checkedTasks of the day closer to today
        for (i in (days.size - 2) downTo 0) {
            val tasks = days[i].checkedTasks
            if (nextTasks == null || tasks <= nextTasks) {
                streak++
                nextTasks = tasks
            } else {
                break
            }
        }
        // Live update: if today's count meets/exceeds yesterday's, today extends the streak.
        if (days.size >= 2) {
            val today = days.last().checkedTasks
            val yesterday = days[days.size - 2].checkedTasks
            if (today >= yesterday) streak++
        }
        return streak
    }
}
