package io.github.serabin1.tydl.domain

import java.time.LocalDate

/**
 * Pure rolling-retention rules for [DailyStats] records. One knob:
 *
 * - `retentionDays` (7 or 14): keep the current Tydl day plus the previous `retentionDays - 1`
 *   days, deleting anything older. Null/off keeps everything.
 *
 * The caller supplies the stored date keys and "today", so the rule is testable without a clock.
 */
object StatsRetention {

    /** The stored date keys that should be removed, in input order. */
    fun datesToDelete(
        dates: List<DayKey>,
        today: LocalDate,
        retentionDays: Int?,
    ): List<DayKey> {
        if (retentionDays == null || retentionDays <= 0) return emptyList()
        val oldestKept = today.minusDays(retentionDays.toLong() - 1)
        return dates.filter { it.toLocalDate().isBefore(oldestKept) }
    }
}
