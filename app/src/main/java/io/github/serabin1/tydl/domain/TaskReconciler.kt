package io.github.serabin1.tydl.domain

import java.time.LocalDate

/**
 * A day whose stored tasksDone differs from the checked task count in its daily note.
 */
data class TaskReconcile(
    val date: DayKey,
    val checkedCount: Int,
)

/**
 * Decides which existing days need a tasksDone reconciliation from their daily notes.
 * Pure: callers supply the in-scope days and a lookup of each note's checked task count
 * (null when the day has no note, so it is left alone).
 */
object TaskReconciler {

    /**
     * The given dates that fall inside the window: [windowDays] days ending at [today],
     * counting [today] as one of them. A null window keeps every date, matching the
     * "off keeps all history" retention option.
     */
    fun inWindow(dates: List<DayKey>, windowDays: Int?, today: LocalDate): List<DayKey> {
        if (windowDays == null || windowDays <= 0) return dates
        val oldestKept = today.minusDays(windowDays.toLong() - 1)
        return dates.filter { !it.toLocalDate().isBefore(oldestKept) }
    }

    /**
     * The days to reconcile: only days whose stored tasksDone differs from the note's
     * checked count. Days without a note, or with a matching count, are skipped.
     */
    fun plan(days: List<DailyStats>, checkedCountFor: (DayKey) -> Int?): List<TaskReconcile> {
        val pending = mutableListOf<TaskReconcile>()
        for (day in days) {
            val checkedCount = checkedCountFor(day.date)
            if (checkedCount == null || checkedCount == day.tasksDone) continue
            pending.add(TaskReconcile(date = day.date, checkedCount = checkedCount))
        }
        return pending
    }

    /** The log line for one reconcile, e.g. `reconciled tasksDone=2 for date=2026-12-01`. */
    fun logLine(reconcile: TaskReconcile): String =
        "reconciled tasksDone=${reconcile.checkedCount} for date=${reconcile.date}"
}
