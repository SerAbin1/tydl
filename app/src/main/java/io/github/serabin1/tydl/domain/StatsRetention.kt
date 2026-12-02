package io.github.serabin1.tydl.domain

import java.time.LocalDate

/**
 * Pure auto-delete rules for [DailyStats] records. One knob:
 *
 * - `weekendDay` ("SATURDAY" / "SUNDAY"): on that weekend day, every record before today is
 *   wiped, so weekly history resets while today's running stats survive.
 *
 * The caller supplies the stored date keys and "today", so the rule is testable without a clock.
 */
object StatsRetention {

    /** The stored date keys that should be removed, in input order. */
    fun datesToDelete(
        dates: List<DayKey>,
        today: LocalDate,
        weekendDay: String?,
    ): List<DayKey> {
        val weeklyWipe = weekendDay != null && today.dayOfWeek.name == weekendDay

        return dates.filter { key ->
            val date = key.toLocalDate()
            when {
                !date.isBefore(today) -> false
                weeklyWipe -> true
                else -> false
            }
        }
    }
}
