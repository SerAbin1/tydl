package io.github.serabin1.tydl.domain.obsidian

import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.FakeContext
import io.github.serabin1.tydl.domain.DailyStats
import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.HabitInsights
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
 * - completion hour counts when a non-break session starts or ends in that hour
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

    private fun vault(vararg entries: Pair<String, String>): FakeDailyNoteVault {
        return FakeDailyNoteVault(
            configured = true,
            format = format,
            notes = linkedMapOf(*entries),
        )
    }

    private fun allFourVault(): FakeDailyNoteVault = vault(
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
        val reconstructed = listOf(
            dayStats("2026-12-01", note01),
            dayStats("2026-12-02", note02),
            dayStats("2026-12-03", note03),
            dayStats("2026-12-04", note04),
        )

        // Per reconstructed note: 01 -> 8,9,13,14 ; 02 -> 10,11 ; 03 -> 8,9,9,10,16,17 ; 04 -> 15,16,19,20,20,21
        assertEquals(
            mapOf(8 to 2, 9 to 3, 10 to 2, 11 to 1, 13 to 1, 14 to 1, 15 to 1, 16 to 3, 17 to 1, 19 to 1, 20 to 2, 21 to 1),
            HabitInsights.taskCheckOffsByHour(reconstructed),
        )
        assertEquals(16, HabitInsights.peakHour(reconstructed))
        assertEquals((0..23).toSet() - setOf(8, 9, 10, 11, 13, 14, 15, 16, 17, 19, 20, 21), HabitInsights.deadHours(reconstructed))
    }

    // ---------------------------------------------------------------------
    // 5. Complete reconstruction
    // ---------------------------------------------------------------------

    @Test
    fun `reconciliation reconstructs missing days from vault notes`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        val vault = vault(
            "01-12-2026.md" to note01,
            "02-12-2026.md" to note02,
            "03-12-2026.md" to note03,
        )

        val result = reconcile(
            vault = vault,
            store = dailyStatsStore,
            today = localDate("2026-12-04"),
            windowDays = 14,
        )

        assertTrue(result.isSuccess)
        assertEquals(listOf(day("2026-12-01"), day("2026-12-02"), day("2026-12-03")), dailyStatsStore.dates())

        assertDay(
            dailyStatsStore.load(day("2026-12-01")),
            tasksDone = 3,
            sessions = 3,
            extensionsCount = 0,
            byHour = mapOf(8 to 1, 9 to 1, 13 to 1, 14 to 1, 16 to 1),
        )
        assertDay(
            dailyStatsStore.load(day("2026-12-02")),
            tasksDone = 1,
            sessions = 1,
            extensionsCount = 0,
            byHour = mapOf(10 to 1, 11 to 1),
        )
        assertDay(
            dailyStatsStore.load(day("2026-12-03")),
            tasksDone = 3,
            sessions = 3,
            extensionsCount = 0,
            byHour = mapOf(8 to 1, 9 to 2, 10 to 1, 16 to 1, 17 to 1),
        )
    }

    // ---------------------------------------------------------------------
    // 6. Reconciliation must actually replace data (idempotent)
    // ---------------------------------------------------------------------

    @Test
    fun `reconciliation replaces incorrect Obsidian-owned data and is idempotent`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        dailyStatsStore.save(DailyStats.forDate(day("2026-12-01")).copy(tasksDone = 8, taskDoneByHour = mapOf(9 to 8), sessions = 99, extensionsCount = 99))
        dailyStatsStore.save(DailyStats.forDate(day("2026-12-02")).copy(tasksDone = 7, taskDoneByHour = mapOf(14 to 7), sessions = 99, extensionsCount = 99))
        dailyStatsStore.save(DailyStats.forDate(day("2026-12-03")).copy(tasksDone = 12, taskDoneByHour = mapOf(17 to 12), sessions = 99, extensionsCount = 99))

        val vault = vault(
            "01-12-2026.md" to note01,
            "02-12-2026.md" to note02,
            "03-12-2026.md" to note03,
        )

        val first = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = 14)
        assertTrue(first.isSuccess)

        val afterFirst = snapshot(dailyStatsStore, "2026-12-01", "2026-12-02", "2026-12-03")
        assertDay(afterFirst[0], tasksDone = 3, sessions = 3, extensionsCount = 0, byHour = mapOf(8 to 1, 9 to 1, 13 to 1, 14 to 1, 16 to 1))
        assertDay(afterFirst[1], tasksDone = 1, sessions = 1, extensionsCount = 0, byHour = mapOf(10 to 1, 11 to 1))
        assertDay(afterFirst[2], tasksDone = 3, sessions = 3, extensionsCount = 0, byHour = mapOf(8 to 1, 9 to 2, 10 to 1, 16 to 1, 17 to 1))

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
                tasksDone = 99,
                sessions = 99,
                extensionsCount = 99,
                taskDoneByHour = mapOf(0 to 99),
                unlocks = 12,
                sleepStart = 1_700_000_000_000,
                wakeTime = 1_700_028_800_000,
            ),
        )
        // Outside the 7-day window (today=2026-12-04 => oldest included is 2026-11-28).
        dailyStatsStore.save(
            DailyStats.forDate(day("2026-11-20")).copy(
                tasksDone = 5,
                sessions = 4,
                unlocks = 77,
                sleepStart = 100L,
                wakeTime = 200L,
                taskDoneByHour = mapOf(6 to 1),
            ),
        )

        val result = reconcile(
            vault = vault("01-12-2026.md" to note01),
            store = dailyStatsStore,
            today = localDate("2026-12-04"),
            windowDays = 7,
        )

        assertTrue(result.isSuccess)
        val updated = dailyStatsStore.load(day("2026-12-01"))
        assertEquals(3, updated.tasksDone)
        assertEquals(3, updated.sessions)
        assertEquals(0, updated.extensionsCount)
        assertEquals(mapOf(8 to 1, 9 to 1, 13 to 1, 14 to 1, 16 to 1), updated.taskDoneByHour)
        // Tydl-owned fields preserved.
        assertEquals(12, updated.unlocks)
        assertEquals(1_700_000_000_000, updated.sleepStart)
        assertEquals(1_700_028_800_000, updated.wakeTime)

        // Out-of-window record untouched.
        val untouched = dailyStatsStore.load(day("2026-11-20"))
        assertEquals(5, untouched.tasksDone)
        assertEquals(4, untouched.sessions)
        assertEquals(77, untouched.unlocks)
        assertEquals(100L, untouched.sleepStart)
        assertEquals(200L, untouched.wakeTime)
        assertEquals(mapOf(6 to 1), untouched.taskDoneByHour)
    }

    // ---------------------------------------------------------------------
    // 8. Retention settings
    // ---------------------------------------------------------------------

    @Test
    fun `retention off considers all available daily notes`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        val vault = vault(
            "01-11-2026.md" to note01, // old
            "03-12-2026.md" to note03,
            "04-12-2026.md" to note04,
        )

        val result = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = null)

        assertTrue(result.isSuccess)
        assertEquals(
            listOf(day("2026-11-01"), day("2026-12-03"), day("2026-12-04")),
            dailyStatsStore.dates(),
        )
    }

    @Test
    fun `retention 7 days includes oldest included day and excludes day before it`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        val vault = vault(
            "27-11-2026.md" to note01, // day before oldest included
            "28-11-2026.md" to note02, // oldest included (today=04-12, window=7 => 28..04)
            "04-12-2026.md" to note04,
        )

        val result = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = 7)

        assertTrue(result.isSuccess)
        assertEquals(listOf(day("2026-11-28"), day("2026-12-04")), dailyStatsStore.dates())
        // excluded day must not be created/replaced
        assertEquals(0, dailyStatsStore.load(day("2026-11-27")).tasksDone)
        assertTrue(dailyStatsStore.load(day("2026-11-27")).taskDoneByHour.isEmpty())
    }

    @Test
    fun `retention 14 days includes oldest included day and excludes day before it`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        val vault = vault(
            "20-11-2026.md" to note01, // day before oldest included
            "21-11-2026.md" to note02, // oldest included (today=04-12, window=14 => 21..04)
            "04-12-2026.md" to note04,
        )

        val result = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = 14)

        assertTrue(result.isSuccess)
        assertEquals(listOf(day("2026-11-21"), day("2026-12-04")), dailyStatsStore.dates())
        assertEquals(0, dailyStatsStore.load(day("2026-11-20")).tasksDone)
    }

    @Test
    fun `the three fixture dates are included in 7 and 14 day windows`() {
        val vault = vault(
            "01-12-2026.md" to note01,
            "02-12-2026.md" to note02,
            "03-12-2026.md" to note03,
        )

        val seven = store()
        val fourteen = store()
        assertTrue(reconcile(vault, seven, today = localDate("2026-12-04"), windowDays = 7).isSuccess)
        assertTrue(reconcile(vault, fourteen, today = localDate("2026-12-04"), windowDays = 14).isSuccess)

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
        val vault = vault(
            "README.md" to "# not a daily note",
            "2026-12-01.md" to note01, // wrong format
            "note-01-12-2026.md" to note01, // wrong format
            "01-12-2026.md" to note01, // matching
        )

        val result = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = 14)

        assertTrue(result.isSuccess)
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
        assertTrue(dailyStatsStore.dates().isEmpty())
    }

    @Test
    fun `an unreadable note is not treated as empty and does not partially rebuild stats`() {
        val ctx = FakeContext()
        val dailyStatsStore = store(ctx)
        dailyStatsStore.save(
            DailyStats.forDate(day("2026-12-01")).copy(
                tasksDone = 99,
                sessions = 88,
                extensionsCount = 77,
                taskDoneByHour = mapOf(1 to 1),
                unlocks = 5,
                sleepStart = 10L,
                wakeTime = 20L,
            ),
        )
        val vault = FakeDailyNoteVault(
            configured = true,
            format = format,
            notes = linkedMapOf(
                "01-12-2026.md" to note01,
                "02-12-2026.md" to note02,
            ),
            unreadable = setOf("02-12-2026.md"),
        )

        val result = reconcile(vault, dailyStatsStore, today = localDate("2026-12-04"), windowDays = 14)

        assertTrue(result.isFailure)
        // No partial rebuild: existing record remains exactly as before.
        val unchanged = dailyStatsStore.load(day("2026-12-01"))
        assertEquals(99, unchanged.tasksDone)
        assertEquals(88, unchanged.sessions)
        assertEquals(77, unchanged.extensionsCount)
        assertEquals(mapOf(1 to 1), unchanged.taskDoneByHour)
        assertEquals(5, unchanged.unlocks)
        assertEquals(10L, unchanged.sleepStart)
        assertEquals(20L, unchanged.wakeTime)
    }

    @Test
    fun `missing note is not conflated with unreadable note`() {
        val missingVault = vault("01-12-2026.md" to note01) // 02 missing
        val unreadableVault = FakeDailyNoteVault(
            configured = true,
            format = format,
            notes = linkedMapOf("01-12-2026.md" to note01, "02-12-2026.md" to note02),
            unreadable = setOf("02-12-2026.md"),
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
    ): Result<ObsidianStatsReconciliation.Summary> {
        return ObsidianStatsReconciliation(vault, store).reconcile(today = today, windowDays = windowDays)
    }

    private fun dayStats(date: String, content: String): DailyStats {
        val r = ObsidianReconstruction.reconstructDayStats(content)
        return DailyStats.forDate(day(date)).copy(
            tasksDone = r.tasksDone,
            sessions = r.sessionsCompleted,
            extensionsCount = r.extensionsCount,
            taskDoneByHour = r.taskDoneByHour,
        )
    }

    private fun assertDay(
        actual: DailyStats,
        tasksDone: Int,
        sessions: Int,
        extensionsCount: Int,
        byHour: Map<Int, Int>,
    ) {
        assertEquals(tasksDone, actual.tasksDone)
        assertEquals(sessions, actual.sessions)
        assertEquals(extensionsCount, actual.extensionsCount)
        assertEquals(byHour, actual.taskDoneByHour)
    }

    private fun snapshot(store: DailyStatsStore, vararg dates: String): List<DailyStats> =
        dates.map { store.load(day(it)) }


    @Test
    fun `deleteOlderNotes off deletes nothing`() {
        val ctx = FakeContext()
        val store = store(ctx)
        val today = localDate("2026-12-10")
        val notes = linkedMapOf<String,String>()
        for (i in 0..9) {
            val d = today.minusDays(i.toLong())
            val name = d.format(java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy")) + ".md"
            notes[name] = "note"
            store.save(DailyStats(date = DayKey.of(d)))
        }
        val v = FakeDailyNoteVault(true, format, notes)
        val rec = ObsidianStatsReconciliation(v, store)
        val res = rec.deleteOlderNotes(today, null)
        assertTrue(res.isSuccess)
        assertEquals(10, v.notes.size)
        assertEquals(10, store.dates().size)
    }

    @Test
    fun `deleteOlderNotes 7d deletes old notes and stats`() {
        val ctx = FakeContext()
        val store = store(ctx)
        val today = localDate("2026-12-10")
        val notes = linkedMapOf<String,String>()
        for (i in 0..9) {
            val d = today.minusDays(i.toLong())
            val name = d.format(java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy")) + ".md"
            notes[name] = "note"
            store.save(DailyStats(date = DayKey.of(d)))
        }
        val v = FakeDailyNoteVault(true, format, notes)
        val rec = ObsidianStatsReconciliation(v, store)
        val res = rec.deleteOlderNotes(today, 7)
        assertTrue(res.isSuccess)
        assertEquals(7, v.notes.size)
        assertEquals(7, store.dates().size)
    }

    @Test
    fun `rollover-aware today yields same prune set`() {
        val t1 = io.github.serabin1.tydl.domain.TydlDay.of(
            java.time.LocalDateTime.of(2026,12,11,3,40), 4)
        val t2 = io.github.serabin1.tydl.domain.TydlDay.of(
            java.time.LocalDateTime.of(2026,12,10,23,0), 4)
        assertEquals(t1, t2)
    }

    /**
     * In-memory vault fake. Records writes; can simulate unreadable notes.
     *
     * Unreadable means the name exists in [notes] / [listNoteNames] but reading fails.
     * Missing means the name is not present at all.
     */
    private class FakeDailyNoteVault(
        private val configured: Boolean,
        private val format: String,
        val notes: LinkedHashMap<String, String>,
        private val unreadable: Set<String> = emptySet(),
    ) : DailyNoteVault {
        val writtenNotes: MutableList<Pair<String, String>> = mutableListOf()
        val createdTemplates: MutableList<String> = mutableListOf()

        override fun isConfigured(): Boolean = configured

        override fun noteNameFor(now: LocalDateTime): String = throw UnsupportedOperationException("not needed in reconciliation tests")

        override fun createFromTemplate(name: String): Boolean {
            createdTemplates.add(name)
            notes.putIfAbsent(name, "")
            return true
        }

        override fun readNote(name: String): String? {
            if (name in unreadable) throw java.io.IOException("simulated unreadable: $name")
            return notes[name]
        }

        override fun writeNote(name: String, content: String): Boolean {
            writtenNotes.add(name to content)
            notes[name] = content
            return true
        }

        override fun deleteNote(name: String): Boolean {
            return notes.remove(name) != null
        }

        override fun listNoteNames(): List<String> = notes.keys.toList()

        override fun filenameFormat(): String = format
    }
}
