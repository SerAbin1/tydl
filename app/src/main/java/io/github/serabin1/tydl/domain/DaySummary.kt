package io.github.serabin1.tydl.domain

/**
 * End-of-day summary: the rollover compares today with yesterday. Pure text over the two days,
 * so the notification copy lives in one place.
 */
object DaySummary {

    fun text(today: DailyStats, yesterday: DailyStats?): String? {
        val prior = yesterday ?: return null
        return "Today: ${today.tasksDone} tasks, ${today.totalMinutes} focus minutes. " +
            "Yesterday: ${prior.tasksDone} tasks, ${prior.totalMinutes} focus minutes."
    }
}
