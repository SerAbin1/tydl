package io.github.serabin1.tydl.domain

/**
 * Per-hour behind-at-time detection: today's task check-offs at a wall-clock hour are fewer than
 * yesterday's at that hour, so the user was behind at this time.
 */
data class BehindCheck(
    val hour: Int,
    val yesterdayTasks: Int,
    val todayTasks: Int,
    /** Catch-up tasks needed to get ahead: yesterday minus today, plus one. */
    val needed: Int,
)

object Behind {

    fun check(hour: Int, today: DailyStats, yesterday: DailyStats?): BehindCheck? {
        val yesterdayTasks = yesterday?.taskDoneCountAtHour(hour) ?: return null
        val todayTasks = today.taskDoneCountAtHour(hour)
        if (todayTasks >= yesterdayTasks) return null
        return BehindCheck(
            hour = hour,
            yesterdayTasks = yesterdayTasks,
            todayTasks = todayTasks,
            needed = yesterdayTasks - todayTasks + 1,
        )
    }

    fun message(check: BehindCheck): String =
        "at ${check.hour}:00 yesterday you did ${check.yesterdayTasks} tasks, today ${check.todayTasks} - do ${check.needed} more to get ahead"
}
