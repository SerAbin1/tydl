package io.github.serabin1.tydl.domain.obsidian

import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.FakeContext
import io.github.serabin1.tydl.domain.DailyStats
import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.HabitInsights
import io.github.serabin1.tydl.domain.StatsRetention
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * TDD spec for Obsidian statistics reconciliation.
 *
 * Fixtures are inlined (user preference). Fixture 4 is the anchor case from the issue:
 * - every hour overlapped by a non-break session counts
 * - task text matches non-break session text
 * - a checked task with no matching session note still counts as done but gets no invented hour
 * - break sessions count as completed sessions but do not produce task completion hours
 *
 * Fixtures 1-3 follow the same rule (updated from the original end-time-only draft).
 */
class ObsidianStatsReconciliationTest {
    // ---------------------------------------------------------------------
    // Fixtures (inline)
    // ---------------------------------------------------------------------

    // Fixture 4: anchor. Non-break session texts match checked task texts.
    // 7 checked tasks total; 4 match non-break sessions; 3 checked with no session note.
    private val format = "DD-MM-YYYY"

    private fun day(date: String): DayKey = DayKey.parse(date)

    private fun localDate(date: String): LocalDate = LocalDate.parse(date)

    private fun store(ctx: FakeContext = FakeContext()): DailyStatsStore = DailyStatsStore(ctx) { 4 }

    private fun vault(vararg entries: Pair<String, String>): FakeDailyNoteVault =
        FakeDailyNoteVault(
            configured = true,
            format = format,
            files = linkedMapOf(*entries),
        )

    private fun allFourVault(): FakeDailyNoteVault =
        vault(
            "01-12-2026.md" to note01,
            "02-12-2026.md" to note02,
            "03-12-2026.md" to note03,
            "04-12-2026.md" to note04,
        )

    // ---------------------------------------------------------------------
    // 2/3. Per-day reconstruction (pure parsing)
    // ---------------------------------------------------------------------

    @Test
    fun `aggregate habit insights use actual reconstructed statistics`() {
        val reconstructed =
            listOf(
                dayStats("2026-12-01", note01),
                dayStats("2026-12-02", note02),
                dayStats("2026-12-03", note03),
                dayStats("2026-12-04", note04),
            )

        // Per reconstructed note: 01 -> 8,9,13,14,16 ; 02 -> 10,11 ; 03 -> 8,9,10,16,17 ; 04 -> 15,16,19,20,20,21
        assertEquals(
            mapOf(8 to 2, 9 to 2, 10 to 2, 11 to 1, 13 to 1, 14 to 1, 15 to 1, 16 to 3, 17 to 1, 19 to 1, 20 to 2, 21 to 1),
            HabitInsights.taskCheckOffsByHour(reconstructed),
        )
        assertEquals(
            16,
            HabitInsights
                .habitRanking(reconstructed)
                .rows
                .first()
                .hour,
        )
    }

    // ---------------------------------------------------------------------
    // 5. Complete reconstruction
    // ---------------------------------------------------------------------

    @Test
    fun `reconciliation reconstructs missing days from vault notes`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        val vault =
            vault(
                "01-12-2026.md" to note01,
                "02-12-2026.md" to note02,
                "03-12-2026.md" to note03,
            )

        val result =
            reconcile(
                vault = vault,
                store = dailyStatsStore,
                today = localDate("2026-12-04"),
                windowDays = 14,
            )

        assertTrue(result.isSuccess)
        val summary = result.getOrThrow()
        assertEquals(listOf(day("2026-12-01"), day("2026-12-02"), day("2026-12-03")), summary.reconciledDates)
        assertEquals(3, summary.replaced)
        assertEquals(listOf(day("2026-12-01"), day("2026-12-02"), day("2026-12-03")), dailyStatsStore.dates())

        assertDay(
            dailyStatsStore.load(day("2026-12-01")),
            checkedTasks = 3,
            allSessions = 3,
            extensionsCount = 0,
            byHour = mapOf(8 to 1, 9 to 1, 13 to 1, 14 to 1, 16 to 1),
        )
        assertDay(
            dailyStatsStore.load(day("2026-12-02")),
            checkedTasks = 1,
            allSessions = 1,
            extensionsCount = 0,
            byHour = mapOf(10 to 1, 11 to 1),
        )
        assertDay(
            dailyStatsStore.load(day("2026-12-03")),
            checkedTasks = 3,
            allSessions = 3,
            extensionsCount = 0,
            byHour = mapOf(8 to 1, 9 to 1, 10 to 1, 16 to 1, 17 to 1),
        )
    }

    // ---------------------------------------------------------------------
    // 6. Reconciliation must actually replace data (idempotent)
    // ---------------------------------------------------------------------

    @Test
    fun `reconciliation replaces incorrect Obsidian-owned data and is idempotent`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        dailyStatsStore.save(
            DailyStats
                .forDate(
                    day("2026-12-01"),
                ).copy(
                    checkedTasks = 8,
                    taskCheckOffsBySessionHour = mapOf(9 to 8),
                    allSessions = 99,
                    extensionsCount = 99,
                    leisureSessionMinutes = 99,
                    focusMinutes = 99,
                ),
        )
        dailyStatsStore.save(
            DailyStats
                .forDate(
                    day("2026-12-02"),
                ).copy(
                    checkedTasks = 7,
                    taskCheckOffsBySessionHour = mapOf(14 to 7),
                    allSessions = 99,
                    extensionsCount = 99,
                    leisureSessionMinutes = 99,
                    focusMinutes = 99,
                ),
        )
        dailyStatsStore.save(
            DailyStats
                .forDate(
                    day("2026-12-03"),
                ).copy(
                    checkedTasks = 12,
                    taskCheckOffsBySessionHour = mapOf(17 to 12),
                    allSessions = 99,
                    extensionsCount = 99,
                    leisureSessionMinutes = 99,
                    focusMinutes = 99,
                ),
        )

        val vault =
            vault(
                "01-12-2026.md" to note01,
                "02-12-2026.md" to note02,
                "03-12-2026.md" to note03,
            )

        val first = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = 14)
        assertTrue(first.isSuccess)
        assertEquals(listOf(day("2026-12-01"), day("2026-12-02"), day("2026-12-03")), first.getOrThrow().reconciledDates)
        assertEquals(3, first.getOrThrow().replaced)

        val afterFirst = snapshot(dailyStatsStore, "2026-12-01", "2026-12-02", "2026-12-03")
        assertDay(
            afterFirst[0],
            checkedTasks = 3,
            allSessions = 3,
            extensionsCount = 0,
            byHour =
                mapOf(
                    8 to 1,
                    9 to 1,
                    13 to 1,
                    14 to 1,
                    16 to 1,
                ),
        )
        assertDay(afterFirst[1], checkedTasks = 1, allSessions = 1, extensionsCount = 0, byHour = mapOf(10 to 1, 11 to 1))
        assertDay(
            afterFirst[2],
            checkedTasks = 3,
            allSessions = 3,
            extensionsCount = 0,
            byHour =
                mapOf(
                    8 to 1,
                    9 to 1,
                    10 to 1,
                    16 to 1,
                    17 to 1,
                ),
        )

        val second = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = 14)
        assertTrue(second.isSuccess)
        assertEquals(afterFirst, snapshot(dailyStatsStore, "2026-12-01", "2026-12-02", "2026-12-03"))
    }

    // ---------------------------------------------------------------------
    // 7. Preserve Tydl-owned statistics
    // ---------------------------------------------------------------------

    @Test
    fun `reconciliation preserves Tydl-owned fields and does not erase out-of-window records`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        dailyStatsStore.save(
            DailyStats.forDate(day("2026-12-01")).copy(
                checkedTasks = 99,
                allSessions = 99,
                extensionsCount = 99,
                taskCheckOffsBySessionHour = mapOf(0 to 99),
                unlocks = 12,
                leisureSessionMinutes = 99,
                focusMinutes = 99,
                sleepStart = 1_700_000_000_000,
                wakeTime = 1_700_028_800_000,
            ),
        )
        // Outside the 7-day window (today=2026-12-04 => oldest included is 2026-11-28).
        dailyStatsStore.save(
            DailyStats.forDate(day("2026-11-20")).copy(
                checkedTasks = 5,
                allSessions = 4,
                unlocks = 77,
                sleepStart = 100L,
                wakeTime = 200L,
                taskCheckOffsBySessionHour = mapOf(6 to 1),
            ),
        )

        val result =
            reconcile(
                vault = vault("01-12-2026.md" to note01),
                store = dailyStatsStore,
                today = localDate("2026-12-04"),
                windowDays = 7,
            )

        assertTrue(result.isSuccess)
        val updated = dailyStatsStore.load(day("2026-12-01"))
        assertEquals(3, updated.checkedTasks)
        assertEquals(3, updated.allSessions)
        assertEquals(0, updated.extensionsCount)
        assertEquals(mapOf(8 to 1, 9 to 1, 13 to 1, 14 to 1, 16 to 1), updated.taskCheckOffsBySessionHour)
        // Obsidian-owned leisure/total are rebuilt from the note (task-only => leisure 0), not preserved.
        assertEquals(0, updated.leisureSessionMinutes)
        assertEquals(130, updated.focusMinutes) // 45 + 55 + 30
        // Tydl-owned fields preserved.
        assertEquals(12, updated.unlocks)
        assertEquals(1_700_000_000_000, updated.sleepStart)
        assertEquals(1_700_028_800_000, updated.wakeTime)

        // Out-of-window record untouched.
        val untouched = dailyStatsStore.load(day("2026-11-20"))
        assertEquals(5, untouched.checkedTasks)
        assertEquals(4, untouched.allSessions)
        assertEquals(77, untouched.unlocks)
        assertEquals(100L, untouched.sleepStart)
        assertEquals(200L, untouched.wakeTime)
        assertEquals(mapOf(6 to 1), untouched.taskCheckOffsBySessionHour)
    }

    // ---------------------------------------------------------------------
    // 7b. Leisure / productive split rebuilt from notes
    // ---------------------------------------------------------------------

    @Test
    fun `reconciliation rebuilds leisureSessionMinutes for a mixed day from fixture 04`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        dailyStatsStore.save(
            DailyStats.forDate(day("2026-12-04")).copy(
                leisureSessionMinutes = 999,
                leisureEarnedPoints = 999,
                focusMinutes = 999,
            ),
        )

        val result =
            reconcile(
                vault = vault("04-12-2026.md" to note04),
                store = dailyStatsStore,
                today = localDate("2026-12-04"),
                windowDays = 7,
            )

        assertTrue(result.isSuccess)
        val updated = dailyStatsStore.load(day("2026-12-04"))
        assertEquals(91, updated.focusMinutes)
        assertEquals(300, updated.leisureSessionMinutes)
        assertEquals(0, updated.leisureEarnedPoints)
        assertEquals(11, updated.allSessions)
        assertEquals(7, updated.checkedTasks)
    }

    @Test
    fun `reconciliation rebuilds leisureEarnedPoints from session rate markers and ignores break markers`() {
        val content =
            listOf(
                "",
                "- [x] Study Rust",
                "",
                "---",
                "",
                "-",
                "",
                "---",
                "",
                "- 08:30 to 09:15 → Study Rust",
                "\t- Finished the parser implementation.",
                "\t- tydl-leisure-rate: 27%",
                "- 09:15 to 09:45 → Break: Rest",
                "\t- tydl-leisure-rate: 50%",
                "- 10:00 to 10:10 → Quick task",
                "\t- tydl-leisure-rate: 50%",
            ).joinToString("\n")
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        dailyStatsStore.save(
            DailyStats.forDate(day("2026-12-02")).copy(
                leisureEarnedPoints = 999,
                leisureSessionMinutes = 999,
                focusMinutes = 999,
            ),
        )

        val result =
            reconcile(
                vault = vault("02-12-2026.md" to content),
                store = dailyStatsStore,
                today = localDate("2026-12-04"),
                windowDays = 7,
            )

        assertTrue(result.isSuccess)
        val updated = dailyStatsStore.load(day("2026-12-02"))
        assertEquals(55, updated.focusMinutes)
        assertEquals(30, updated.leisureSessionMinutes)
        assertEquals(45 * 27 + 10 * 50, updated.leisureEarnedPoints)
        assertEquals(17, updated.leisureEarnedMinutes)
        assertEquals(3, updated.allSessions)
    }

    @Test
    fun `reconciliation rebuilds leisureSessionMinutes for break-only and task-only days`() {
        val breakOnly =
            """
            
            - [ ] Study Rust

            ---

            -

            ---

            - 09:00 to 09:45 → Break: Rest
            - 23:50 to 00:20 → Break: Late scroll
            """.trimIndent()
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        dailyStatsStore.save(DailyStats.forDate(day("2026-12-01")).copy(leisureSessionMinutes = 999, focusMinutes = 999))
        dailyStatsStore.save(DailyStats.forDate(day("2026-12-02")).copy(leisureSessionMinutes = 999, focusMinutes = 999))

        val result =
            reconcile(
                vault =
                    vault(
                        "01-12-2026.md" to breakOnly,
                        "02-12-2026.md" to note02,
                    ),
                store = dailyStatsStore,
                today = localDate("2026-12-04"),
                windowDays = 14,
            )

        assertTrue(result.isSuccess)
        val breakDay = dailyStatsStore.load(day("2026-12-01"))
        assertEquals(0, breakDay.focusMinutes)
        assertEquals(75, breakDay.leisureSessionMinutes) // 45 + 30 across midnight wrap
        assertEquals(2, breakDay.allSessions)

        val taskDay = dailyStatsStore.load(day("2026-12-02"))
        assertEquals(45, taskDay.focusMinutes) // 10:20 to 11:05
        assertEquals(0, taskDay.leisureSessionMinutes)
        assertEquals(1, taskDay.allSessions)
    }

    // ---------------------------------------------------------------------
    // 7c. Optional reasons (real 18-12-2026 note shape)
    // ---------------------------------------------------------------------

    @Test
    fun `fixture 18-12-2026 with optional reasons still reconciles correctly`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)

        val result =
            reconcile(
                vault = vault("18-12-2026.md" to note05),
                store = dailyStatsStore,
                today = localDate("2026-12-18"),
                windowDays = 7,
            )

        assertTrue(result.isSuccess)
        assertEquals(listOf(day("2026-12-18")), result.getOrThrow().reconciledDates)
        assertEquals(1, result.getOrThrow().replaced)

        val stats = dailyStatsStore.load(day("2026-12-18"))
        assertEquals(7, stats.checkedTasks)
        assertEquals(20, stats.allSessions)
        assertEquals(19, stats.extensionsCount)
        assertEquals(278, stats.extensionsMinutes)
        assertEquals(312, stats.focusMinutes)
        assertEquals(283, stats.leisureSessionMinutes)
        assertEquals(
            mapOf(8 to 1, 9 to 2, 10 to 1, 11 to 2, 15 to 2, 16 to 1, 19 to 1, 21 to 3, 22 to 4, 23 to 1),
            stats.taskCheckOffsBySessionHour,
        )
    }

    // ---------------------------------------------------------------------
    // 8. Retention settings
    // ---------------------------------------------------------------------

    @Test
    fun `retention off considers all available daily notes`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        val vault =
            vault(
                "01-11-2026.md" to note01, // old
                "03-12-2026.md" to note03,
                "04-12-2026.md" to note04,
            )

        val result = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = null)

        assertTrue(result.isSuccess)
        assertEquals(
            listOf(day("2026-11-01"), day("2026-12-03"), day("2026-12-04")),
            result.getOrThrow().reconciledDates,
        )
        assertEquals(3, result.getOrThrow().replaced)
        assertEquals(
            listOf(day("2026-11-01"), day("2026-12-03"), day("2026-12-04")),
            dailyStatsStore.dates(),
        )
    }

    @Test
    fun `retention 7 days includes oldest included day and excludes day before it`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        val vault =
            vault(
                "27-11-2026.md" to note01, // day before oldest included
                "28-11-2026.md" to note02, // oldest included (today=04-12, window=7 => 28..04)
                "04-12-2026.md" to note04,
            )

        val result = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = 7)

        assertTrue(result.isSuccess)
        assertEquals(listOf(day("2026-11-28"), day("2026-12-04")), result.getOrThrow().reconciledDates)
        assertEquals(2, result.getOrThrow().replaced)
        assertEquals(listOf(day("2026-11-28"), day("2026-12-04")), dailyStatsStore.dates())
        // excluded day must not be created/replaced
        assertEquals(0, dailyStatsStore.load(day("2026-11-27")).checkedTasks)
        assertTrue(dailyStatsStore.load(day("2026-11-27")).taskCheckOffsBySessionHour.isEmpty())
    }

    @Test
    fun `retention 14 days includes oldest included day and excludes day before it`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        val vault =
            vault(
                "20-11-2026.md" to note01, // day before oldest included
                "21-11-2026.md" to note02, // oldest included (today=04-12, window=14 => 21..04)
                "04-12-2026.md" to note04,
            )

        val result = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = 14)

        assertTrue(result.isSuccess)
        assertEquals(listOf(day("2026-11-21"), day("2026-12-04")), result.getOrThrow().reconciledDates)
        assertEquals(2, result.getOrThrow().replaced)
        assertEquals(listOf(day("2026-11-21"), day("2026-12-04")), dailyStatsStore.dates())
        assertEquals(0, dailyStatsStore.load(day("2026-11-20")).checkedTasks)
    }

    @Test
    fun `the three fixture dates are included in 7 and 14 day windows`() {
        val vault =
            vault(
                "01-12-2026.md" to note01,
                "02-12-2026.md" to note02,
                "03-12-2026.md" to note03,
            )

        val seven = store()
        val fourteen = store()
        val sevenResult = reconcile(vault, seven, today = localDate("2026-12-04"), windowDays = 7)
        val fourteenResult = reconcile(vault, fourteen, today = localDate("2026-12-04"), windowDays = 14)
        assertTrue(sevenResult.isSuccess)
        assertTrue(fourteenResult.isSuccess)
        assertEquals(3, sevenResult.getOrThrow().replaced)
        assertEquals(3, fourteenResult.getOrThrow().replaced)

        val expected = listOf(day("2026-12-01"), day("2026-12-02"), day("2026-12-03"))
        assertEquals(expected, seven.dates())
        assertEquals(expected, fourteen.dates())
    }

    // ---------------------------------------------------------------------
    // 9. Missing and unreadable notes
    // ---------------------------------------------------------------------

    @Test
    fun `non-daily markdown files and non-matching names are ignored`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        val vault =
            vault(
                "README.md" to "# not a daily note",
                "2026-12-01.md" to note01, // wrong format
                "note-01-12-2026.md" to note01, // wrong format
                "01-12-2026.md" to note01, // matching
            )

        val result = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = 14)

        assertTrue(result.isSuccess)
        assertEquals(listOf(day("2026-12-01")), result.getOrThrow().reconciledDates)
        assertEquals(1, result.getOrThrow().replaced)
        assertEquals(listOf(day("2026-12-01")), dailyStatsStore.dates())
    }

    @Test
    fun `a missing daily note does not crash reconciliation`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        // No note exists for 2026-12-01; vault is empty but configured.
        val vault = vault()

        val result = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = 7)

        assertTrue(result.isSuccess)
        assertEquals(emptyList<DayKey>(), result.getOrThrow().reconciledDates)
        assertEquals(0, result.getOrThrow().replaced)
        assertTrue(dailyStatsStore.dates().isEmpty())
    }

    @Test
    fun `an unreadable note is not treated as empty and does not partially rebuild stats`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        dailyStatsStore.save(
            DailyStats.forDate(day("2026-12-01")).copy(
                checkedTasks = 99,
                allSessions = 88,
                extensionsCount = 77,
                taskCheckOffsBySessionHour = mapOf(1 to 1),
                unlocks = 5,
                sleepStart = 10L,
                wakeTime = 20L,
            ),
        )
        val vault =
            FakeDailyNoteVault(
                configured = true,
                format = format,
                files =
                    linkedMapOf(
                        "01-12-2026.md" to note01,
                        "02-12-2026.md" to note02,
                    ),
                unreadable = setOf("02-12-2026.md"),
                unreadableThrows = true,
            )

        val result = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = 14)

        assertTrue(result.isFailure)
        assertEquals("Unreadable daily note: 02-12-2026.md", result.exceptionOrNull()?.message)
        // No partial rebuild: existing record remains exactly as before.
        val unchanged = dailyStatsStore.load(day("2026-12-01"))
        assertEquals(99, unchanged.checkedTasks)
        assertEquals(88, unchanged.allSessions)
        assertEquals(77, unchanged.extensionsCount)
        assertEquals(mapOf(1 to 1), unchanged.taskCheckOffsBySessionHour)
        assertEquals(5, unchanged.unlocks)
        assertEquals(10L, unchanged.sleepStart)
        assertEquals(20L, unchanged.wakeTime)
    }

    @Test
    fun `missing note is not conflated with unreadable note`() {
        val missingVault = vault("01-12-2026.md" to note01) // 02 missing
        val unreadableVault =
            FakeDailyNoteVault(
                configured = true,
                format = format,
                files = linkedMapOf("01-12-2026.md" to note01, "02-12-2026.md" to note02),
                unreadable = setOf("02-12-2026.md"),
                unreadableThrows = true,
            )

        val missingStore = store()
        val unreadableStore = store()
        val missingResult = reconcile(missingVault, missingStore, today = localDate("2026-12-04"), windowDays = 14)
        val unreadableResult = reconcile(unreadableVault, unreadableStore, today = localDate("2026-12-04"), windowDays = 14)

        assertTrue(missingResult.isSuccess)
        assertTrue(unreadableResult.isFailure)
    }

    // ---------------------------------------------------------------------
    // 10. Obsidian write restrictions
    // ---------------------------------------------------------------------

    @Test
    fun `reconciliation never writes to Obsidian`() {
        val vault = allFourVault()

        val result = reconcile(vault, store(), today = localDate("2026-12-04"), windowDays = null)

        assertTrue(result.isSuccess)
        assertEquals(
            listOf(day("2026-12-01"), day("2026-12-02"), day("2026-12-03"), day("2026-12-04")),
            result.getOrThrow().reconciledDates,
        )
        assertEquals(4, result.getOrThrow().replaced)
        assertTrue("writeNote called: ${vault.writtenNotes}", vault.writtenNotes.isEmpty())
        assertTrue("createFromTemplate called: ${vault.createdTemplates}", vault.createdTemplates.isEmpty())
        // source notes unchanged
        assertEquals(note01, vault.notes["01-12-2026.md"])
        assertEquals(note02, vault.notes["02-12-2026.md"])
        assertEquals(note03, vault.notes["03-12-2026.md"])
        assertEquals(note04, vault.notes["04-12-2026.md"])
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private fun reconcile(
        vault: DailyNoteVault,
        store: DailyStatsStore,
        today: LocalDate,
        windowDays: Int?,
    ): Result<ObsidianStatsReconciliation.Summary> =
        ObsidianStatsReconciliation(vault, store).reconcile(today = today, windowDays = windowDays)

    private fun dayStats(
        date: String,
        content: String,
    ): DailyStats {
        val r = ObsidianReconstruction.reconstructDayStats(content)
        return DailyStats.forDate(day(date)).copy(
            checkedTasks = r.checkedTasks,
            allSessions = r.allSessionsCompleted,
            focusMinutes = r.focusMinutes,
            extensionsCount = r.extensionsCount,
            leisureSessionMinutes = r.leisureSessionMinutes,
            leisureEarnedPoints = r.leisureEarnedPoints,
            taskCheckOffsBySessionHour = r.taskCheckOffsBySessionHour,
        )
    }

    private fun assertDay(
        actual: DailyStats,
        checkedTasks: Int,
        allSessions: Int,
        extensionsCount: Int,
        byHour: Map<Int, Int>,
        leisureSessionMinutes: Int = 0,
        focusMinutes: Int? = null,
    ) {
        assertEquals(checkedTasks, actual.checkedTasks)
        assertEquals(allSessions, actual.allSessions)
        assertEquals(extensionsCount, actual.extensionsCount)
        assertEquals(byHour, actual.taskCheckOffsBySessionHour)
        assertEquals(leisureSessionMinutes, actual.leisureSessionMinutes)
        if (focusMinutes != null) assertEquals(focusMinutes, actual.focusMinutes)
    }

    private fun snapshot(
        store: DailyStatsStore,
        vararg dates: String,
    ): List<DailyStats> = dates.map { store.load(day(it)) }

    @Test
    fun `deleteOlderNotes carries leisure net into shared prefs before pruning old stats`() {
        val ctx = FakeContext()
        val store = store(ctx)
        val today = localDate("2026-12-10")
        store.save(
            DailyStats.forDate(day("2026-12-01")).copy(
                leisureEarnedPoints = 2700,
                leisureSessionMinutes = 10,
            ),
        )
        val v =
            FakeDailyNoteVault(
                configured = true,
                format = format,
                files =
                    linkedMapOf(
                        "01-12-2026.md" to "note",
                        "10-12-2026.md" to "note",
                    ),
            )
        val before = store.leisureCarryInto(day("2026-12-10"))

        val res = ObsidianStatsReconciliation(v, store).deleteOlderNotes(today, 7)

        assertTrue(res.isSuccess)
        assertEquals(listOf(day("2026-12-01")), res.getOrThrow().deletedDates)
        assertEquals(emptyList<DayKey>(), store.dates())
        assertEquals(before, store.leisureCarryInto(day("2026-12-10")))
        assertEquals(17, store.leisureCarryInto(day("2026-12-11")))
    }

    @Test
    fun `deleteOlderNotes off deletes nothing`() {
        val ctx = FakeContext()
        val store = store(ctx)
        val today = localDate("2026-12-10")
        val notes = linkedMapOf<String, String>()
        for (i in 0..9) {
            val d = today.minusDays(i.toLong())
            val name =
                d.format(
                    java.time.format.DateTimeFormatter
                        .ofPattern("dd-MM-yyyy"),
                ) + ".md"
            notes[name] = "note"
            store.save(DailyStats(date = DayKey.of(d)))
        }
        val v = FakeDailyNoteVault(true, format, notes)
        val rec = ObsidianStatsReconciliation(v, store)
        val res = rec.deleteOlderNotes(today, null)
        assertTrue(res.isSuccess)
        assertEquals(emptyList<DayKey>(), res.getOrThrow().deletedDates)
        assertEquals(0, res.getOrThrow().deletedNotes)
        val allTen = (1..10).map { day("2026-12-%02d".format(it)) }
        assertEquals(allTen, store.dates())
        assertEquals(allTen.map { "${it.value.substring(8, 10)}-${it.value.substring(5, 7)}-2026.md" }.toSet(), v.notes.keys)
    }

    @Test
    fun `deleteOlderNotes 7d deletes old notes and stats`() {
        val ctx = FakeContext()
        val store = store(ctx)
        val today = localDate("2026-12-10")
        val notes = linkedMapOf<String, String>()
        for (i in 0..9) {
            val d = today.minusDays(i.toLong())
            val name =
                d.format(
                    java.time.format.DateTimeFormatter
                        .ofPattern("dd-MM-yyyy"),
                ) + ".md"
            notes[name] = "note"
            store.save(DailyStats(date = DayKey.of(d)))
        }
        val v = FakeDailyNoteVault(true, format, notes)
        val rec = ObsidianStatsReconciliation(v, store)
        val res = rec.deleteOlderNotes(today, 7)
        assertTrue(res.isSuccess)
        // 7-day window ending 12-10 keeps 12-04..12-10 and deletes 12-01..12-03.
        assertEquals(
            listOf(day("2026-12-01"), day("2026-12-02"), day("2026-12-03")),
            res.getOrThrow().deletedDates,
        )
        assertEquals(3, res.getOrThrow().deletedNotes)
        assertEquals((4..10).map { day("2026-12-%02d".format(it)) }, store.dates())
        assertEquals(
            setOf("04-12-2026.md", "05-12-2026.md", "06-12-2026.md", "07-12-2026.md", "08-12-2026.md", "09-12-2026.md", "10-12-2026.md"),
            v.notes.keys,
        )
    }

    @Test
    fun `deleteOlderNotes 7d deletes old notes even with no stats`() {
        val ctx = FakeContext()
        val store = store(ctx)
        val today = localDate("2026-12-10")
        val notes = linkedMapOf<String, String>()
        for (i in 0..9) {
            val d = today.minusDays(i.toLong())
            val name =
                d.format(
                    java.time.format.DateTimeFormatter
                        .ofPattern("dd-MM-yyyy"),
                ) + ".md"
            notes[name] = "note"
        }
        val v = FakeDailyNoteVault(true, format, notes)
        val rec = ObsidianStatsReconciliation(v, store)
        val res = rec.deleteOlderNotes(today, 7)
        assertTrue(res.isSuccess)
        // 7-day window ending 12-10 keeps 12-04..12-10 and deletes 12-01..12-03,
        // based on the note filenames alone, even though no stats exist for any day.
        assertEquals(emptyList<DayKey>(), res.getOrThrow().deletedDates)
        assertEquals(3, res.getOrThrow().deletedNotes)
        assertEquals(emptyList<DayKey>(), store.dates())
        assertEquals(
            setOf("04-12-2026.md", "05-12-2026.md", "06-12-2026.md", "07-12-2026.md", "08-12-2026.md", "09-12-2026.md", "10-12-2026.md"),
            v.notes.keys,
        )
    }

    @Test
    fun `deleteOlderNotes 7d deletes old stats even with no matching note`() {
        val ctx = FakeContext()
        val store = store(ctx)
        val today = localDate("2026-12-10")
        store.save(DailyStats(date = day("2026-12-01")))
        val notes = linkedMapOf("10-12-2026.md" to "note", "README.md" to "note")
        val v = FakeDailyNoteVault(true, format, notes)
        val rec = ObsidianStatsReconciliation(v, store)
        val res = rec.deleteOlderNotes(today, 7)
        assertTrue(res.isSuccess)
        // The old stat is cleared on its own; the recent note is untouched.
        assertEquals(listOf(day("2026-12-01")), res.getOrThrow().deletedDates)
        assertEquals(0, res.getOrThrow().deletedNotes)
        assertEquals(emptyList<DayKey>(), store.dates())
        assertEquals(setOf("10-12-2026.md", "README.md"), v.notes.keys)
    }

    @Test
    fun `deleteOlderNotes off deletes nothing with asymmetric seeds and ignores non-daily files`() {
        val ctx = FakeContext()
        val store = store(ctx)
        val today = localDate("2026-12-10")
        val notes = linkedMapOf<String, String>()
        for (i in 0..9) {
            val d = today.minusDays(i.toLong())
            val name =
                d.format(
                    java.time.format.DateTimeFormatter
                        .ofPattern("dd-MM-yyyy"),
                ) + ".md"
            notes[name] = "note"
        }
        notes["README.md"] = "note"
        notes["notes.md"] = "note"
        // Stats only for the recent 7 days; the 3 oldest notes have no stat.
        for (i in 0..6) {
            store.save(DailyStats(date = DayKey.of(today.minusDays(i.toLong()))))
        }
        val v = FakeDailyNoteVault(true, format, notes)
        val rec = ObsidianStatsReconciliation(v, store)
        val res = rec.deleteOlderNotes(today, null)
        assertTrue(res.isSuccess)
        assertEquals(emptyList<DayKey>(), res.getOrThrow().deletedDates)
        assertEquals(0, res.getOrThrow().deletedNotes)
        assertEquals((4..10).map { day("2026-12-%02d".format(it)) }, store.dates())
        assertEquals(12, v.notes.size)
    }

    @Test
    fun `deleteOlderNotes fails when vault is not configured`() {
        val ctx = FakeContext()
        val store = store(ctx)
        val today = localDate("2026-12-10")
        store.save(DailyStats(date = day("2026-12-01")))
        val notes = linkedMapOf("01-12-2026.md" to "note", "10-12-2026.md" to "note")
        val v = FakeDailyNoteVault(false, format, notes)
        val rec = ObsidianStatsReconciliation(v, store)
        val res = rec.deleteOlderNotes(today, 7)
        // Distinct from "nothing old": the caller must not report a silent 0/0 success.
        assertTrue(res.isFailure)
        assertEquals(listOf(day("2026-12-01")), store.dates())
        assertEquals(setOf("01-12-2026.md", "10-12-2026.md"), v.notes.keys)
    }

    @Test
    fun `rollover-aware today yields same prune set`() {
        // 03:40 before a 04:00 rollover is still Tydl day 12-10, so retention
        // pruning must delete exactly what it deletes at 23:00 that same day.
        val dates = listOf("2026-12-03", "2026-12-04", "2026-12-10").map(DayKey::parse)
        val beforeRollover =
            io.github.serabin1.tydl.domain.TydlDay
                .of(java.time.LocalDateTime.of(2026, 12, 11, 3, 40), 4)
        val afterRollover =
            io.github.serabin1.tydl.domain.TydlDay
                .of(java.time.LocalDateTime.of(2026, 12, 10, 23, 0), 4)
        val expected = listOf(day("2026-12-03")) // 7-day window keeps 12-04..12-10

        assertEquals(expected, StatsRetention.datesToDelete(dates, beforeRollover, 7))
        assertEquals(expected, StatsRetention.datesToDelete(dates, afterRollover, 7))
    }
}
