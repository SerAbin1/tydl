package io.github.serabin1.tydl.domain

import java.time.LocalDateTime

/** Pure decisions for the optional streak reminder notification. */
object StreakReminder {
    data class Reminder(
        val remainingTasks: Int,
        val text: String,
    )

    /** Returns the reminder when today is still below [threshold], or null when nothing is due. */
    fun decide(
        checkedTasks: Int,
        threshold: Int,
    ): Reminder? {
        if (threshold <= 0) return null
        val remaining = threshold - checkedTasks
        if (remaining <= 0) return null
        return Reminder(
            remainingTasks = remaining,
            text = "Do $remaining more to maintain your streak",
        )
    }

    /** Next clock occurrence of [reminderHour] strictly after [now]. */
    fun nextReminderAt(
        now: LocalDateTime,
        reminderHour: Int,
    ): LocalDateTime {
        val hour = reminderHour.coerceIn(0, 23)
        val candidate = now.toLocalDate().atTime(hour, 0)
        return if (candidate.isAfter(now)) candidate else candidate.plusDays(1)
    }
}
