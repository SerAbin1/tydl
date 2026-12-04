package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TaskReconcilerTest {

    private fun day(s: String) = DayKey.parse(s)

    private fun stats(date: DayKey, tasksDone: Int = 0) =
        DailyStats.forDate(date).copy(tasksDone = tasksDone)

    @Test
    fun `inWindow keeps only days inside the window`() {
        val today = LocalDate.of(2026, 12, 4)
        val dates = listOf(
            day("2026-11-01"),
            day("2026-11-27"),
            day("2026-11-28"),
            day("2026-12-04"),
        )

        val inWindow = TaskReconciler.inWindow(dates, windowDays = 7, today = today)

        assertEquals(listOf(day("2026-11-28"), day("2026-12-04")), inWindow)
    }

    @Test
    fun `inWindow with null window keeps all days`() {
        val today = LocalDate.of(2026, 12, 4)
        val dates = listOf(day("2026-11-01"), day("2026-12-04"))

        val inWindow = TaskReconciler.inWindow(dates, windowDays = null, today = today)

        assertEquals(dates, inWindow)
    }

    @Test
    fun `plan returns only days whose stored tasksDone differs from the note count`() {
        val d1 = day("2026-12-01")
        val d2 = day("2026-12-02")
        val d3 = day("2026-12-03")
        val days = listOf(stats(d1, tasksDone = 2), stats(d2, tasksDone = 1), stats(d3, tasksDone = 0))
        val checkedCounts: (DayKey) -> Int? = { date ->
            when (date) {
                d1 -> 2
                d2 -> 3
                else -> null
            }
        }

        val pending = TaskReconciler.plan(days, checkedCounts)

        assertEquals(listOf(TaskReconcile(date = d2, checkedCount = 3)), pending)
    }

    @Test
    fun `plan reports every differing day in order`() {
        val d1 = day("2026-12-01")
        val d2 = day("2026-12-02")
        val d3 = day("2026-12-03")
        val days = listOf(stats(d1, tasksDone = 1), stats(d2, tasksDone = 5), stats(d3, tasksDone = 0))
        val checkedCounts: (DayKey) -> Int? = { date ->
            when (date) {
                d1 -> 4
                d2 -> 2
                else -> 0
            }
        }

        val pending = TaskReconciler.plan(days, checkedCounts)

        assertEquals(
            listOf(TaskReconcile(date = d1, checkedCount = 4), TaskReconcile(date = d2, checkedCount = 2)),
            pending,
        )
    }

    @Test
    fun `plan returns nothing when every stored tasksDone matches the note count`() {
        val d1 = day("2026-12-01")
        val d2 = day("2026-12-02")
        val days = listOf(stats(d1, tasksDone = 1), stats(d2, tasksDone = 0))
        val checkedCounts: (DayKey) -> Int? = { date ->
            when (date) {
                d1 -> 1
                else -> null
            }
        }

        val pending = TaskReconciler.plan(days, checkedCounts)

        assertEquals(emptyList<TaskReconcile>(), pending)
    }

    @Test
    fun `plan skips days without a note`() {
        val d1 = day("2026-12-01")
        val days = listOf(stats(d1, tasksDone = 5))

        val pending = TaskReconciler.plan(days) { date -> null }

        assertEquals(emptyList<TaskReconcile>(), pending)
    }

    @Test
    fun `logLine formats the reconcile message`() {
        val reconcile = TaskReconcile(date = day("2026-12-01"), checkedCount = 2)

        assertEquals("reconciled tasksDone=2 for date=2026-12-01", TaskReconciler.logLine(reconcile))
    }

    @Test
    fun `checkedCountFor is called for each day in order`() {
        val d1 = day("2026-12-01")
        val d2 = day("2026-12-02")
        val days = listOf(stats(d1, tasksDone = 1), stats(d2, tasksDone = 1))
        val seen = mutableListOf<DayKey>()

        TaskReconciler.plan(days) {
            seen.add(it)
            if (it == d1) 2 else 1
        }

        assertEquals(listOf(d1, d2), seen)
    }
}
