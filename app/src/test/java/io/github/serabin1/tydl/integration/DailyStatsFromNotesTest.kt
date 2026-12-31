package io.github.serabin1.tydl.integration

import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.FakeContext
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.DailyStats
import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.TydlDay
import io.github.serabin1.tydl.domain.obsidian.DailyNoteNames
import io.github.serabin1.tydl.domain.obsidian.FakeDailyNoteVault
import io.github.serabin1.tydl.domain.obsidian.ObsidianStatsReconciliation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class DailyStatsFromNotesTest {
    private val zone = ZoneId.systemDefault()
    private val rolloverHour = 4
    private val today: LocalDate = TydlDay.of(System.currentTimeMillis(), rolloverHour, zone)
    private val dateText: String = DateTimeFormatter.ofPattern("dd-MM-yyyy").format(today)
    private val noteName: String = DailyNoteNames.dailyNoteName("DD-MM-YYYY", today)

    private fun at(
        hour: Int,
        minute: Int = 0,
    ): Long =
        today
            .atTime(hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun initialNote(): String =
        listOf(
            "Today, $dateText",
            "",
            "- [ ] Write parser",
            "",
            "---",
            "",
            "- [ ] carry over",
            "",
            "---",
            "-",
            "> [!quote] Consistency Before Greatness",
        ).joinToString("\n")

    private data class ObsidianOwned(
        val checkedTasks: Int,
        val allSessions: Int,
        val focusMinutes: Int,
        val extensionsCount: Int,
        val extensionsMinutes: Int,
        val leisureSessionMinutes: Int,
        val taskCheckOffsBySessionHour: Map<Int, Int>,
        val leisureEarnedPoints: Int,
    )

    private fun DailyStats.obsidianOwned() =
        ObsidianOwned(
            checkedTasks = checkedTasks,
            allSessions = allSessions,
            focusMinutes = focusMinutes,
            extensionsCount = extensionsCount,
            extensionsMinutes = extensionsMinutes,
            leisureSessionMinutes = leisureSessionMinutes,
            taskCheckOffsBySessionHour = taskCheckOffsBySessionHour,
            leisureEarnedPoints = leisureEarnedPoints,
        )

    private fun expectedProductiveDayNote(): String =
        listOf(
            "Today, $dateText",
            "",
            "- [x] Write parser",
            "",
            "---",
            "",
            "- [ ] carry over",
            "",
            "---",
            "- 10:00 to 10:20 → Write parser",
            "\t- 5m → Need more time now",
            "\t- Pause (3 min): Tea break in between",
            "\t- Finished the parser",
            "\t- tydl-leisure-rate: 27%",
            "- 11:00 to 11:15 → Break: Lunch and walk",
            "\t- Walked outside",
            "> [!quote] Consistency Before Greatness",
        ).joinToString("\n")

    private fun expectedProductiveDayOwned(): ObsidianOwned =
        ObsidianOwned(
            checkedTasks = 1,
            allSessions = 2,
            focusMinutes = 17,
            extensionsCount = 1,
            extensionsMinutes = 5,
            leisureSessionMinutes = 15,
            taskCheckOffsBySessionHour = mapOf(10 to 1),
            leisureEarnedPoints = 459,
        )

    private fun driveProductiveDay(harness: NoteLifecycleHarness) {
        harness.startSession(
            enteredReason = "Write parser",
            minutes = 10,
            at = at(10, 0),
            pickedTask = "Write parser",
            leisureRatePercent = 27,
        )
        harness.extendSession("Need more time now", 5, at = at(10, 5))
        harness.pause("Tea break in between", minutes = 3, at = at(10, 8))
        harness.deadline(at(10, 11))
        harness.completeTask("Write parser", at = at(10, 12))
        harness.sessionDone("Finished the parser", at = at(10, 20))
        harness.startSession(
            enteredReason = "Lunch and walk",
            minutes = 15,
            at = at(11, 0),
            pickedTask = null,
            leisureRatePercent = 27,
        )
        harness.sessionDone("Walked outside", at = at(11, 15))
    }

    @Test
    fun `a days written note and live stats reconcile to the same focus, extension, leisure and task numbers`() {
        val harness =
            NoteLifecycleHarness(
                initialNote(),
                settings = TydlSettings.defaults().copy(dailyStatsEnabled = true),
                rolloverHour = rolloverHour,
            )
        driveProductiveDay(harness)
        assertEquals(expectedProductiveDayNote(), harness.store.content)

        val day = DayKey.of(today)
        assertEquals(expectedProductiveDayOwned(), harness.stats.load(day).obsidianOwned())

        val sleepStart =
            today
                .minusDays(1)
                .atTime(23, 0)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        val wakeTime = at(7, 0)
        val reconciledStore = DailyStatsStore(FakeContext()) { rolloverHour }
        reconciledStore.save(
            DailyStats
                .forDate(day)
                .copy(unlocks = 4, sleepStart = sleepStart, wakeTime = wakeTime),
        )
        val vault = FakeDailyNoteVault(files = linkedMapOf(noteName to harness.store.content))

        val result = ObsidianStatsReconciliation(vault, reconciledStore).reconcile(today, windowDays = null)

        assertTrue(result.isSuccess)
        assertEquals(listOf(day), result.getOrThrow().reconciledDates)
        val reconciled = reconciledStore.load(day)
        assertEquals(expectedProductiveDayOwned(), reconciled.obsidianOwned())
        assertEquals(4, reconciled.unlocks)
        assertEquals(sleepStart, reconciled.sleepStart)
        assertEquals(wakeTime, reconciled.wakeTime)
    }

    @Test
    fun `with daily stats disabled the full note is still written but stats stay empty`() {
        val harness =
            NoteLifecycleHarness(
                initialNote(),
                settings = TydlSettings.defaults().copy(dailyStatsEnabled = false),
                rolloverHour = rolloverHour,
            )
        harness.startSession(
            enteredReason = "post test session",
            minutes = 4,
            at = at(10, 13),
            pickedTask = "Write parser",
            leisureRatePercent = 37,
        )
        harness.extendSession("First extension reason here", 3, at = at(10, 15))
        harness.sessionDone("Finished without stats", at = at(10, 20))

        val expectedNote =
            listOf(
                "Today, $dateText",
                "",
                "- [ ] Write parser",
                "",
                "---",
                "",
                "- [ ] carry over",
                "",
                "---",
                "- 10:13 to 10:20 → post test session",
                "\t- 3m → First extension reason here",
                "\t- Finished without stats",
                "\t- tydl-leisure-rate: 37%",
                "> [!quote] Consistency Before Greatness",
            ).joinToString("\n")
        assertEquals(expectedNote, harness.store.content)
        assertEquals(DailyStats.forDate(DayKey.of(today)), harness.stats.load(DayKey.of(today)))
    }
}
