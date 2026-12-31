package io.github.serabin1.tydl.integration

import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.FakeContext
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.obsidian.FakeDailyNoteVault
import io.github.serabin1.tydl.domain.obsidian.ObsidianStatsReconciliation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class LeisureLedgerTest {
    private val zone = ZoneId.systemDefault()
    private val day1 = LocalDate.of(2026, 12, 1)
    private val day2 = LocalDate.of(2026, 12, 2)
    private val day3 = LocalDate.of(2026, 12, 3)
    private val pruneToday = LocalDate.of(2026, 12, 8)

    private fun at(
        date: LocalDate,
        hour: Int,
        minute: Int = 0,
    ): Long =
        date
            .atTime(hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun noteFor(
        date: LocalDate,
        routine: String,
    ): String =
        listOf(
            "Today, ${date.dayOfMonth.toString().padStart(2, '0')}-${date.monthValue.toString().padStart(2, '0')}-${date.year}",
            "",
            routine,
            "",
            "---",
            "",
            "- [ ] carry over",
            "",
            "---",
            "-",
            "> [!quote] Consistency Before Greatness",
        ).joinToString("\n")

    @Test
    fun `written notes reconcile into a multi-day leisure ledger that pruning folds without changing the balance`() {
        val day1Harness =
            NoteLifecycleHarness(
                noteFor(day1, "- [ ] Long task"),
                settings = TydlSettings.defaults().copy(dailyStatsEnabled = true),
            )
        day1Harness.startSession(
            enteredReason = "Long task",
            minutes = 100,
            at = at(day1, 10, 0),
            pickedTask = "Long task",
            leisureRatePercent = 27,
        )
        day1Harness.sessionDone("Finished long task", at = at(day1, 11, 40))
        val day1Note = day1Harness.store.content

        val day2Harness =
            NoteLifecycleHarness(
                noteFor(day2, "- [ ] Routine task"),
                settings = TydlSettings.defaults().copy(dailyStatsEnabled = true),
            )
        day2Harness.startSession(
            enteredReason = "Tea and reading",
            minutes = 10,
            at = at(day2, 10, 0),
            pickedTask = null,
        )
        day2Harness.sessionDone("Read a bit", at = at(day2, 10, 10))
        val day2Note = day2Harness.store.content

        val ledgerContext = FakeContext()
        val ledger = DailyStatsStore(ledgerContext) { 4 }
        ledger.save(day1Harness.stats.load(DayKey.of(day1)))
        ledger.save(day2Harness.stats.load(DayKey.of(day2)))

        val vault =
            FakeDailyNoteVault(
                files =
                    linkedMapOf(
                        "01-12-2026.md" to day1Note,
                        "02-12-2026.md" to day2Note,
                    ),
            )
        val reconciliation = ObsidianStatsReconciliation(vault, ledger)

        val reconciled = reconciliation.reconcile(pruneToday, windowDays = null)
        assertTrue(reconciled.isSuccess)
        assertEquals(2, reconciled.getOrThrow().replaced)
        assertEquals(27, ledger.load(DayKey.of(day1)).leisureEarnedMinutes)
        assertEquals(10, ledger.load(DayKey.of(day2)).leisureSessionMinutes)
        assertEquals(17, ledger.leisureCarryInto(DayKey.of(day3)))

        val pruned = reconciliation.deleteOlderNotes(pruneToday, retentionDays = 7)
        assertTrue(pruned.isSuccess)
        assertEquals(listOf(DayKey.of(day1)), pruned.getOrThrow().deletedDates)
        assertEquals(1, pruned.getOrThrow().deletedNotes)
        assertEquals(setOf("02-12-2026.md"), vault.files.keys)
        assertEquals(17, ledger.leisureCarryInto(DayKey.of(day3)))

        // Reconciling again can only see day 2, and must not re-fold the pruned day 1 credit.
        val again = reconciliation.reconcile(pruneToday, windowDays = null)
        assertTrue(again.isSuccess)
        assertEquals(listOf(DayKey.of(day2)), again.getOrThrow().reconciledDates)
        assertEquals(17, ledger.leisureCarryInto(DayKey.of(day3)))
    }
}
